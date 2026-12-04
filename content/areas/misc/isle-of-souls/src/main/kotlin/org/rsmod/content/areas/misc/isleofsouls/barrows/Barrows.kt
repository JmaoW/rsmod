package org.rsmod.content.areas.misc.isleofsouls.barrows

import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlin.math.abs
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.npc.apPlayer2
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.opPlayer2
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.output.HintArrows
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/**
 * The Barrows run of every player: which brothers they have killed, the reward potential they have
 * built, the tunnels' layout, and the monsters that were summoned for them.
 *
 * The run is kept in the player's own varps, so it survives logging out and teleporting away (the
 * real game's does), and is put back on the client's varbits (the overlay, the doors, the ladders
 * and the chest) whenever it changes. It ends when the chest has been looted and the player leaves.
 *
 * The brothers and the crypt creatures are summoned for one player: only they can fight them and
 * they only fight them, because the Barrows is one shared map, not an instance.
 */
@Singleton
class Barrows
@Inject
constructor(
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val collision: CollisionFlagMap,
    private val random: GameRandom,
    private val clock: MapClock,
    private val eventBus: EventBus,
    private val interactions: AiPlayerInteractions,
    private val players: PlayerList,
    private val world: WorldRepository,
) {
    /** Who each summoned monster belongs to, by account id. */
    private val owners = HashMap<Npc, Int>()
    private val brothers = HashMap<Npc, Brother>()

    /** Where each brother rose: he gives up once his player is [BROTHER_LEASH] tiles from it. */
    private val rose = HashMap<Npc, CoordGrid>()

    /** The players whose overlay is open. */
    private val overlays = HashSet<Int>()

    /** Ticks to each player's next prayer drain, restarted on every way down (tsps). */
    private val drainTicks = HashMap<Int, Int>()

    /** Where each player was last tick: 0 outside, 1 the hill, 2 a crypt, 3 the tunnels. */
    private val phases = HashMap<Int, Int>()

    /** The doorway each player is stepping through, whose leaves show open to them alone. */
    private val crossings = HashMap<Int, Crossing>()

    /** The puzzle each player has up, waiting for an answer. */
    private val puzzles = HashMap<Int, Puzzle>()

    /**
     * A crossing as tsps has it: for two ticks each [leaves] is an invisible wall to the player and
     * its open leaf ([opened]) stands beyond it; then the doors are back. Only that player sees it.
     */
    class Crossing(val leaves: List<LocInfo>, val opened: List<LocInfo>, var ticks: Int)

    /**
     * The puzzle shown to a player: which of [BarrowsPuzzles] it is, the order its three answers
     * stand in (0 is the right one), and where the player and the run were when it came up.
     */
    class Puzzle(val index: Int, val order: List<Int>, val from: CoordGrid, val layout: Int)

    // ---------------------------------------------------------------------------------------
    // The doors and the puzzle
    // ---------------------------------------------------------------------------------------

    /** Shows [player] the open doorway; an earlier one still open shuts first. */
    fun startCrossing(
        player: Player,
        leaves: List<LocInfo>,
        opened: List<LocInfo>,
        inviswall: Int,
    ) {
        endCrossing(player)
        for ((leaf, open) in leaves.zip(opened)) {
            world.locAddFor(player, LocInfo(leaf.layer, leaf.coords, leafAs(leaf, inviswall)))
            world.locAddFor(player, open)
        }
        crossings[player.accountId] = Crossing(leaves, opened, DOOR_OPEN_TICKS)
    }

    private fun leafAs(leaf: LocInfo, id: Int) = LocEntity(id, leaf.shapeId, leaf.angleId)

    /** Puts [player]'s doorway back as everyone else sees it. */
    fun endCrossing(player: Player) {
        val crossing = crossings.remove(player.accountId) ?: return
        for ((leaf, open) in crossing.leaves.zip(crossing.opened)) {
            world.locAddFor(player, leaf)
            world.locDelFor(player, open)
        }
    }

    fun isCrossing(player: Player): Boolean = player.accountId in crossings

    fun setPuzzle(player: Player, puzzle: Puzzle) {
        puzzles[player.accountId] = puzzle
    }

    /** The puzzle [player] has up, if any. */
    fun puzzleOf(player: Player): Puzzle? = puzzles[player.accountId]

    /** The puzzle [player] has up, which is answered (and gone) once taken. */
    fun takePuzzle(player: Player): Puzzle? = puzzles.remove(player.accountId)

    // ---------------------------------------------------------------------------------------
    // The run's state
    // ---------------------------------------------------------------------------------------

    /** Whether [player]'s progress overlay is up. */
    fun isInBarrowsOverlay(player: Player): Boolean = player.accountId in overlays

    /** The current game tick. */
    val now: Int
        get() = clock.cycle

    fun killedMask(player: Player): Int = player.vars[barrows_varps.killed]

    fun hasKilled(player: Player, brother: Brother): Boolean =
        killedMask(player) and brother.bit != 0

    fun killedCount(player: Player): Int = Integer.bitCount(killedMask(player))

    fun points(player: Player): Int = player.vars[barrows_varps.points]

    fun potential(player: Player): Int = BarrowsLoot.potential(points(player), killedCount(player))

    /** The brother whose crypt leads to the tunnels, or `null` before the run's first dig. */
    fun tunnelBrother(player: Player): Brother? =
        Brother.entries.getOrNull(player.vars[barrows_varps.tunnel] - 1)

    fun isPuzzleSolved(player: Player): Boolean = player.vars[barrows_varps.flags] and SOLVED != 0

    fun isLooted(player: Player): Boolean = player.vars[barrows_varps.flags] and LOOTED != 0

    fun isChestOpen(player: Player): Boolean = player.vars[barrows_varps.flags] and CHEST_OPEN != 0

    fun layoutOf(player: Player): BarrowsLayout? {
        val encoded = player.vars[barrows_varps.layout]
        if (encoded == 0) {
            return null
        }
        return BarrowsLayout.generate(
            BarrowsLayout.seedOf(encoded),
            BarrowsLayout.startRoomOf(encoded),
        )
    }

    private fun setFlag(player: Player, flag: Int, on: Boolean) {
        val flags = player.vars[barrows_varps.flags]
        VarPlayerIntMapSetter.set(
            player,
            barrows_varps.flags,
            if (on) flags or flag else flags and flag.inv(),
        )
    }

    fun markPuzzleSolved(player: Player) {
        setFlag(player, SOLVED, true)
    }

    fun markChestOpen(player: Player, open: Boolean) {
        setFlag(player, CHEST_OPEN, open)
        sync(player)
    }

    /** Rolls the tunnel's crypt for a new run, on its first dig. */
    fun ensureTunnelBrother(player: Player): Brother {
        tunnelBrother(player)?.let {
            return it
        }
        val chosen = Brother.entries[random.of(Brother.entries.size)]
        VarPlayerIntMapSetter.set(player, barrows_varps.tunnel, chosen.ordinal + 1)
        return chosen
    }

    /** Ends the run: the brothers are back in their crypts and the tunnels are new. */
    fun resetRun(player: Player) {
        despawnOwned(player)
        for (varp in
            listOf(
                barrows_varps.killed,
                barrows_varps.tunnel,
                barrows_varps.points,
                barrows_varps.layout,
                barrows_varps.flags,
            )) {
            VarPlayerIntMapSetter.set(player, varp, 0)
        }
        sync(player)
    }

    /** Gives [player] a new layout that leads away from [startRoom] and shuts the puzzle again. */
    fun reshuffle(player: Player, startRoom: Int) {
        val seed = 1 + random.of(SEED_RANGE)
        VarPlayerIntMapSetter.set(
            player,
            barrows_varps.layout,
            BarrowsLayout.encode(seed, startRoom),
        )
        setFlag(player, SOLVED, false)
        sync(player)
    }

    /** Puts the run's state on the client's varbits: the overlay, the doors, ladders and chest. */
    fun sync(player: Player) {
        val killed = killedMask(player)
        for (brother in Brother.entries) {
            VarPlayerIntMapSetter.set(
                player,
                brotherVarbit(brother),
                if (killed and brother.bit != 0) 1 else 0,
            )
        }
        VarPlayerIntMapSetter.set(player, barrows_varbits.points, points(player))
        VarPlayerIntMapSetter.set(player, barrows_varbits.killed_count, killedCount(player))
        val layout = layoutOf(player)
        for ((index, varbit) in barrows_varbits.doors.withIndex()) {
            val open = layout != null && layout.isUnlocked('a' + index)
            VarPlayerIntMapSetter.set(player, varbit, if (open) 0 else 1)
        }
        VarPlayerIntMapSetter.set(
            player,
            barrows_varbits.ladder_visible,
            if (layout != null) 1 else 0,
        )
        VarPlayerIntMapSetter.set(
            player,
            barrows_varbits.chest_open,
            if (isChestOpen(player)) 1 else 0,
        )
    }

    private fun brotherVarbit(brother: Brother) =
        when (brother) {
            Brother.AHRIM -> barrows_varbits.killed_ahrim
            Brother.DHAROK -> barrows_varbits.killed_dharok
            Brother.GUTHAN -> barrows_varbits.killed_guthan
            Brother.KARIL -> barrows_varbits.killed_karil
            Brother.TORAG -> barrows_varbits.killed_torag
            Brother.VERAC -> barrows_varbits.killed_verac
        }

    // ---------------------------------------------------------------------------------------
    // Summoned monsters
    // ---------------------------------------------------------------------------------------

    fun ownerOf(npc: Npc): Int? = owners[npc]

    fun brotherOf(npc: Npc): Brother? = brothers[npc]

    /** The brothers of [player] that are alive right now. */
    fun livingBrothers(player: Player): List<Brother> =
        brothers.entries
            .filter {
                owners[it.key] == player.accountId && it.key.isSlotAssigned && it.key.hitpoints > 0
            }
            .map { it.value }

    fun ownedNear(player: Player, around: CoordGrid, radius: Int): Int =
        owners.entries.count {
            it.value == player.accountId &&
                it.key.isSlotAssigned &&
                it.key.coords.chebyshevDistance(around) <= radius
        }

    /**
     * Summons [brother] on [at] (or beside it, if something stands there) to fight [player]. He
     * says [line] as he rises, and his first attack comes three ticks later (tsps, from
     * recordings).
     */
    fun summonBrother(player: Player, brother: Brother, at: CoordGrid, line: String? = null): Npc? {
        val tile = if (at != player.coords && isFree(at)) at else freeTileNear(at, player.coords)
        tile ?: return null
        val npc = Npc(npcTypes[brother.type], tile)
        addSummoned(npc)
        owners[npc] = player.accountId
        brothers[npc] = brother
        rose[npc] = tile
        // The arrow above a risen brother, as live shows it, until he dies or goes.
        HintArrows.npc(player, npc)
        npc.facePlayer(player)
        npc.actionDelay = clock.cycle + FIRST_ATTACK_DELAY
        line?.let(npc::say)
        engage(npc, player, ranged = brother.ranged)
        return npc
    }

    /** How many monsters of [player] are in the tunnel room [room]. */
    fun ownedInRoom(player: Player, room: Int): Int =
        owners.entries.count {
            it.value == player.accountId &&
                it.key.isSlotAssigned &&
                it.key.coords.level == 0 &&
                BarrowsMap.isUnderground(it.key.coords) &&
                BarrowsMap.roomOf(it.key.coords) == room
        }

    /** Summons one of the crypt's creatures on [at] (or beside it) to fight [player]. */
    fun summonCreature(player: Player, type: NpcType, at: CoordGrid): Npc? {
        val tile = if (at != player.coords && isFree(at)) at else freeTileNear(at, player.coords)
        tile ?: return null
        val npc = Npc(npcTypes[type], tile)
        addSummoned(npc)
        owners[npc] = player.accountId
        npc.facePlayer(player)
        engage(npc, player, ranged = false)
        return npc
    }

    /**
     * Puts a summoned monster in the world for good, but not as a respawning spawn: an npc added
     * for [Int.MAX_VALUE] is marked to respawn, which brought a killed brother back where he died.
     */
    private fun addSummoned(npc: Npc) {
        npcRepo.add(npc, Int.MAX_VALUE)
        npc.respawns = false
    }

    private fun engage(npc: Npc, player: Player, ranged: Boolean) {
        if (ranged) {
            npc.apPlayer2(player, interactions)
        } else {
            npc.opPlayer2(player, interactions)
        }
    }

    /**
     * Takes every monster summoned for [player] out of the world. With [farewell], a brother still
     * fighting says goodbye in the chat ("We'll finish this later...").
     */
    fun despawnOwned(player: Player, farewell: Boolean = false) {
        if (farewell && livingBrothers(player).isNotEmpty()) {
            player.mes(FAREWELL)
        }
        val mine = owners.entries.filter { it.value == player.accountId }.map { it.key }
        for (npc in mine) {
            remove(npc)
        }
    }

    private fun remove(npc: Npc) {
        val accountId = owners.remove(npc)
        if (brothers.remove(npc) != null) {
            clearArrow(accountId)
        }
        rose.remove(npc)
        if (npc.isSlotAssigned) {
            npcRepo.del(npc, Int.MAX_VALUE)
        }
    }

    /** A monster of [player] died: the kill counts towards the run. Returns who it was. */
    fun died(npc: Npc): Brother? {
        val accountId = owners.remove(npc) ?: return null
        val brother = brothers.remove(npc)
        rose.remove(npc)
        if (brother != null) {
            clearArrow(accountId)
        }
        val owner = players.firstOrNull { it.accountId == accountId } ?: return brother
        // A looted run counts nothing more until the next one starts (tsps).
        if (isLooted(owner)) {
            return brother
        }
        if (brother != null) {
            VarPlayerIntMapSetter.set(owner, barrows_varps.killed, killedMask(owner) or brother.bit)
            addPoints(owner, brother.combatLevel)
            owner.mes("You have defeated ${brother.title}.")
        } else {
            addPoints(owner, combatLevelOf(npc.type.id))
        }
        sync(owner)
        return brother
    }

    /** Takes the brother's arrow away from his player, if they are still here. */
    private fun clearArrow(accountId: Int?) {
        accountId ?: return
        players.firstOrNull { it.accountId == accountId }?.let(HintArrows::reset)
    }

    private fun addPoints(player: Player, level: Int) {
        val total = minOf(points(player) + level, BarrowsLoot.MAX_POINTS)
        VarPlayerIntMapSetter.set(player, barrows_varps.points, total)
    }

    /** The combat levels the crypt's creatures are worth in reward potential (wiki). */
    private fun combatLevelOf(type: Int): Int =
        when (type) {
            barrows_npcs.rat.id -> 43
            barrows_npcs.bloodworm.id -> 52
            barrows_npcs.spider.id -> 56
            barrows_npcs.giant_rat.id,
            barrows_npcs.giant_rat_2.id,
            barrows_npcs.giant_rat_3.id -> 76
            barrows_npcs.skeleton_armed.id,
            barrows_npcs.skeleton_armed_2.id,
            barrows_npcs.skeleton_unarmed.id,
            barrows_npcs.skeleton_unarmed_2.id -> 77
            barrows_npcs.giant_spider.id -> 79
            else -> 0
        }

    /** Which creature comes out of a door (wiki: 52/128 skeleton, 32 bloodworm, 32 crypt rat). */
    fun randomCreature(): NpcType {
        val roll = random.of(CREATURE_ODDS)
        return when {
            roll < 52 ->
                listOf(
                        barrows_npcs.skeleton_armed,
                        barrows_npcs.skeleton_armed_2,
                        barrows_npcs.skeleton_unarmed,
                        barrows_npcs.skeleton_unarmed_2,
                    )
                    .let { it[random.of(it.size)] }
            roll < 84 -> barrows_npcs.bloodworm
            else ->
                listOf(
                        barrows_npcs.rat,
                        barrows_npcs.giant_rat,
                        barrows_npcs.giant_rat_2,
                        barrows_npcs.giant_rat_3,
                        barrows_npcs.spider,
                        barrows_npcs.giant_spider,
                    )
                    .let { it[random.of(it.size)] }
        }
    }

    /**
     * What comes out of a door the player opens, as tsps rolls it: a brother 12 times in 128 (one
     * not yet killed, and only when none is up), a skeleton up to 64, a bloodworm up to 96 and a
     * crypt rat after that. After the chest is looted only brothers come, so most doors give
     * nothing. `null` for nothing; a [Brother] or an [NpcType] otherwise.
     */
    fun rollDoorMonster(player: Player): Any? {
        val remaining = Brother.entries.filter { !hasKilled(player, it) }
        val roll = random.of(CREATURE_ODDS)
        val brotherUp = livingBrothers(player).isNotEmpty()
        if (!brotherUp && remaining.isNotEmpty() && (isLooted(player) || roll < BROTHER_ODDS)) {
            return remaining[random.of(remaining.size)]
        }
        if (isLooted(player)) {
            return null
        }
        return when {
            roll < 64 ->
                if (random.of(2) == 0) barrows_npcs.skeleton_armed
                else barrows_npcs.skeleton_unarmed
            roll < 96 -> barrows_npcs.bloodworm
            else -> barrows_npcs.rat
        }
    }

    /** A tile next to [around] that nothing blocks and [avoid] is not on. */
    fun freeTileNear(around: CoordGrid, avoid: CoordGrid): CoordGrid? {
        for (radius in 1..3) {
            val ring = ArrayList<CoordGrid>()
            for (dx in -radius..radius) {
                for (dz in -radius..radius) {
                    if (maxOf(abs(dx), abs(dz)) != radius) {
                        continue
                    }
                    val tile = CoordGrid(around.x + dx, around.z + dz, around.level)
                    if (tile != avoid && isFree(tile)) {
                        ring += tile
                    }
                }
            }
            if (ring.isNotEmpty()) {
                return ring[random.of(ring.size)]
            }
        }
        return null
    }

    fun isFree(tile: CoordGrid): Boolean = collision[tile.x, tile.z, tile.level] and BLOCKED == 0

    // ---------------------------------------------------------------------------------------
    // Being in the Barrows
    // ---------------------------------------------------------------------------------------

    /** Runs every game tick for every player; most of the time it does nothing. */
    fun tick(player: Player) {
        crossings[player.accountId]?.let { crossing ->
            crossing.ticks--
            if (crossing.ticks <= 0) {
                endCrossing(player)
            }
        }
        val inside = BarrowsMap.isInBarrows(player.coords)
        val shown = player.accountId in overlays
        if (inside && !shown) {
            enter(player)
        } else if (!inside && shown) {
            leave(player)
        }
        val phase = phaseOf(player.coords)
        val previous = phases.put(player.accountId, phase) ?: PHASE_OUTSIDE
        if (!inside) {
            phases.remove(player.accountId)
            drainTicks.remove(player.accountId)
            return
        }
        // Every way into a crypt, or into the tunnels from above, restarts the drain (tsps).
        val enteredCrypt = phase == PHASE_CRYPT && previous != PHASE_CRYPT
        val enteredTunnels = phase == PHASE_TUNNELS && previous < PHASE_CRYPT
        if (enteredCrypt || enteredTunnels) {
            drainTicks[player.accountId] = DRAIN_INTERVAL
        }
        if (phase >= PHASE_CRYPT) {
            val left = (drainTicks[player.accountId] ?: DRAIN_INTERVAL) - 1
            if (left <= 0) {
                drainPrayer(player)
                drainTicks[player.accountId] = DRAIN_INTERVAL
            } else {
                drainTicks[player.accountId] = left
            }
        }
        if (phase == PHASE_TUNNELS && isLooted(player) && clock.cycle % COLLAPSE_INTERVAL == 0) {
            collapseDamage(player)
        }
        leash(player)
    }

    /**
     * A brother gives up once his player is more than [BROTHER_LEASH] tiles from where he rose; in
     * a crypt he says so (tsps, from recordings).
     */
    private fun leash(player: Player) {
        val npc =
            brothers.keys.firstOrNull { owners[it] == player.accountId && it.isSlotAssigned }
                ?: return
        if (npc.hitpoints <= 0) {
            return
        }
        val from = rose[npc] ?: return
        val away =
            from.level != player.coords.level ||
                from.chebyshevDistance(player.coords) > BROTHER_LEASH
        if (!away) {
            return
        }
        if (player.coords.level == BarrowsMap.CHAMBER_LEVEL) {
            player.mes(FAREWELL)
        }
        remove(npc)
    }

    private fun phaseOf(coords: CoordGrid): Int =
        when {
            BarrowsMap.isUnderground(coords) && coords.level == BarrowsMap.CHAMBER_LEVEL ->
                PHASE_CRYPT
            BarrowsMap.isUnderground(coords) -> PHASE_TUNNELS
            BarrowsMap.isOnHill(coords) -> PHASE_HILL
            else -> PHASE_OUTSIDE
        }

    private fun enter(player: Player) {
        overlays += player.accountId
        sync(player)
        player.ifOpenOverlay(
            barrows_interfaces.overlay,
            components.toplevel_target_overlay_atmosphere,
            eventBus,
        )
    }

    private fun leave(player: Player) {
        overlays -= player.accountId
        player.ifCloseOverlay(barrows_interfaces.overlay, eventBus)
        despawnOwned(player)
        if (isLooted(player)) {
            resetRun(player)
        }
    }

    /** Forgets [player]'s open overlay when they log out. */
    fun loggedOut(player: Player) {
        overlays -= player.accountId
        phases.remove(player.accountId)
        drainTicks.remove(player.accountId)
        crossings.remove(player.accountId)
        puzzles.remove(player.accountId)
        despawnOwned(player)
    }

    /**
     * Every 30 ticks in the crypts and tunnels Prayer drops by 8, and 1 more for each brother
     * killed (wiki), with the chat line live has sent since the 2025 interface update (tsps).
     */
    private fun drainPrayer(player: Player) {
        if (player.statBase(stats.prayer) <= 0) {
            return
        }
        player.mes(PRAYER_DRAINED)
        player.statSub(stats.prayer, DRAIN_BASE + killedCount(player), 0)
    }

    /** After the chest is looted the tunnels collapse: 1 to 4 damage every 10 ticks (tsps). */
    private fun collapseDamage(player: Player) {
        player.queueHit(1, HitType.Typeless, 1 + random.of(COLLAPSE_DAMAGE))
    }

    /** Sends [player] to [dest] without a protected action (a timer or a collapse). */
    fun jump(player: Player, dest: CoordGrid) {
        PathingEntityCommon.telejump(player, collision, dest)
    }

    companion object {
        const val SOLVED = 1
        const val LOOTED = 2
        const val CHEST_OPEN = 4

        const val SEED_RANGE = 1 shl 26
        const val CREATURE_ODDS = 128
        const val BROTHER_ODDS = 12
        const val DRAIN_INTERVAL = 30
        const val DRAIN_BASE = 8
        const val COLLAPSE_INTERVAL = 10
        const val COLLAPSE_DAMAGE = 4
        const val FIRST_ATTACK_DELAY = 3
        const val BROTHER_LEASH = 8

        /** How long a crossing's leaves stay open (tsps, from recordings). */
        const val DOOR_OPEN_TICKS = 2

        /** How many monsters a room may hold before no more come out of its doors. */
        const val ROOM_CAP = 11

        const val FAREWELL = "We'll finish this later..."
        const val PRAYER_DRAINED = "<col=ff3045>Your prayers have been drained!</col>"

        private const val PHASE_OUTSIDE = 0
        private const val PHASE_HILL = 1
        private const val PHASE_CRYPT = 2
        private const val PHASE_TUNNELS = 3

        val BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
    }
}
