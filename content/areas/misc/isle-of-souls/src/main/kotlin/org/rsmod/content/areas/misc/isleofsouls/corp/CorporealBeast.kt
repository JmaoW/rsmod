package org.rsmod.content.areas.misc.isleofsouls.corp

import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.content.skills.magic.spell.attacks.ancients.NpcPoison
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.map.Direction
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Corporeal Beast's lair in ordinary map coordinates: the normal (southern) copy of the two in
 * the map, on level 2, read from the cache with `tools/dungeons/collision.py`. The lobby is the
 * west end (the cave exit at (2963, 4254)); the passage at x 2971-2973 leads east into the Beast's
 * room (x 2974-2998, z 4243-4268). The instance is a copy of the 5x4 zones x 2960-2999, z
 * 4240-4271, all levels (map square 46_66, which has its xtea key).
 */
object CorpArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 370, copyZoneZ = 530) {
                zoneWidth = 5
                zoneLength = 4
            }
        }

    const val LEVEL = 2

    /** Where players appear: beside the cave exit (tsps, from Offline_Scape). */
    val start = CoordGrid(2964, 4254, LEVEL)

    /** Where players leave to: in the Revenant Caves, in front of the cave that took them in. */
    val exit: CoordGrid
        get() = CorpCave.front

    /** The Beast's south-west tile (the map's spawn; tsps' capture has it facing south). */
    val bossSpot = CoordGrid(2993, 4254, LEVEL)

    /** The Beast's room: everything east of the passage (tsps' room area). */
    const val ROOM_MIN_X = 2974
    const val ROOM_MAX_X = 3007
    const val ROOM_MIN_Z = 4224
    const val ROOM_MAX_Z = 4287

    /** The passage loc's west edge and width: go-through moves you from x 2970 to x 2974. */
    const val PASSAGE_WIDTH = 3

    /** Whether [coords] (ordinary map coordinates) is in the Beast's room. */
    fun inRoom(coords: CoordGrid): Boolean =
        coords.level == LEVEL &&
            coords.x in ROOM_MIN_X..ROOM_MAX_X &&
            coords.z in ROOM_MIN_Z..ROOM_MAX_Z
}

/**
 * The cave in the Revenant Caves: a copy of the real Wilderness cave (5x5), its back to the south
 * wall of the big cavern west of Spindel's door, its mouth open to the north (block flags 27 open
 * the south side at angle 0; turned twice, the north). [sw] is its south-west tile and [front] the
 * tile in front of the mouth where players land when they leave the lair. Picked by a collision
 * search for a free 5x5 against a wall, clear of the other boss entrances.
 */
object CorpCave {
    val sw = CoordGrid(3213, 10091, 0)
    val angle = LocAngle.East
    val front = CoordGrid(3215, 10096, 0)
}

/** The lair as a kind of team instance. Registered with [TeamInstances] by `CorpScript`. */
object CorpInstance {
    const val NAME = "corporeal_beast"

    val type =
        TeamInstanceType(
            name = NAME,
            template = CorpArena.template,
            entry = CorpArena.start,
            exit = CorpArena.exit,
        )
}

/** A dark energy core that is out. */
class DarkCore(val npc: Npc) {
    /** Whether it is on the ground; while it flies it waits out of sight until [landsAt]. */
    var landed = true
    var landsAt = -1
    var target: CoordGrid? = null

    /** When it next leeches, while someone is beside it. */
    var leechAt = -1

    /** Poisoned: it leeches very slowly until it next hops, and only once. */
    var stunned = false
    var canBeStunned = true

    var ticks = 0
}

/** Something the fight does a few ticks from now (a split landing). */
class CorpPending(val at: Int, val action: () -> Unit)

/** One team's lair. It lives as long as its [instance] has someone. */
class CorpRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    override val waveCount: Int
        get() = 1

    var boss: Npc? = null

    /** Set when the Beast is dying, so the run no longer owns it. */
    var dead = false
    var dropAt: CoordGrid? = null

    var core: DarkCore? = null

    /** The damage each player has dealt to this Beast (the overlay's count). */
    val damage = WeakHashMap<Player, Int>()

    /** The 7-tick timer of the stomp and the heal, the empty-room heals in a row, stat restore. */
    var timerTicks = 0
    var emptyHeals = 0
    var restoreTicks = 0

    val pending = ArrayList<CorpPending>()

    var lastUpkeep = -1

    override fun allNpcs(): List<Npc> =
        super.allNpcs() + listOfNotNull(boss?.takeIf { !dead }, core?.npc)

    override fun clearNpcs() {
        super.clearNpcs()
        boss = null
        core = null
        pending.clear()
    }
}

/**
 * Runs a team's fight with the Corporeal Beast (OSRS Wiki, "Corporeal Beast" and its Strategies
 * page; tsps `server/plugins/bosses/corporealbeast`). The wave loop (enter, leave, the run tick,
 * clean-up) is [WaveDirector]; the fight is one wave, the Beast standing in its room when the team
 * arrives, and back [RESPAWN_TICKS] after each kill for whoever is still in the lair.
 * - It fights only the players in its room (east of the passage), with [CorpAttacks].
 * - Every [TIMER_TICKS] ticks it stomps everyone under it for [STOMP_MIN]-[STOMP_MAX] (no prayer
 *   stops it), and heals: with nobody in the room 75, then 10 more each time in a row, wiping
 *   everyone's damage count; with [CROWD] or more in the room 5 a player.
 * - Drained stats come back a level every [RESTORE_TICKS] ticks (the engine's own regeneration
 *   still heals a hitpoint now and then, as for any npc).
 * - A hit of [CORE_MIN_HIT] or more, and each attack it makes below [CORE_LOW_HITPOINTS] hitpoints,
 *   has a 1 in [CORE_ODDS] chance to send out a dark energy core (see [tendCore]).
 */
class CorporealBeast
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    private val players: PlayerList,
    private val attacks: CorpAttacks,
    private val worldRepo: WorldRepository,
    private val projAnimTypes: ProjAnimTypeList,
    private val npcPoison: NpcPoison,
    private val random: GameRandom,
) : WaveDirector<CorpRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = CorpInstance.type

    override fun createRun(instance: TeamInstance): CorpRun {
        val run = CorpRun(instance, mapClock.cycle)
        // The Beast is already in its room when the first player arrives.
        run.nextWaveAt = mapClock.cycle + 1
        return run
    }

    override fun waveMessage(run: CorpRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(corp_timers.tick, 1)
    }

    override fun spawnWave(run: CorpRun, inside: List<Player>) {
        run.dead = false
        run.dropAt = null
        run.timerTicks = 0
        run.emptyHeals = 0
        run.restoreTicks = 0
        run.damage.clear()
        val boss = spawn(run, corp_npcs.beast, CorpArena.bossSpot)
        boss.standFacing(Direction.South)
        run.boss = boss
    }

    /** The Beast walks to casting range of its target and fights from there. */
    override fun engage(run: CorpRun, npc: Npc, target: Player): Boolean {
        if (npc !== run.boss) {
            return false
        }
        engage(npc, target, ranged = true)
        return true
    }

    /** Keeps the Beast on a player in its room, and idle while the room is empty. */
    override fun retargetExtras(run: CorpRun, targets: List<Player>) {
        val boss = run.boss?.takeIf { !run.dead && it.isSlotAssigned } ?: return
        val inRoom = targets.filter { inRoom(run, it.coords) }
        if (inRoom.isEmpty()) {
            if (boss.interaction != null) {
                boss.noneMode()
            }
            return
        }
        retarget(run, boss, inRoom)
    }

    override fun onWaveTick(run: CorpRun) {
        val now = mapClock.cycle
        if (run.lastUpkeep == now) {
            return
        }
        run.lastUpkeep = now
        runPending(run, now)
        val boss = run.boss?.takeIf { !run.dead && it.isSlotAssigned && it.hitpoints > 0 }
        if (boss != null) {
            tendBeast(run, boss)
        }
        tendCore(run, now)
    }

    override fun onWin(run: CorpRun, inside: List<Player>) {
        run.state = WaveState.WaitingForNextWave
        run.nextWaveAt = mapClock.cycle + npcRepo.respawnSpeed.scale(RESPAWN_TICKS)
    }

    override fun onRunEnded(run: CorpRun) {
        run.pending.clear()
    }

    /** Whether [coords] (a coordinate in [run]'s instance) is in the Beast's room. */
    fun inRoom(run: CorpRun, coords: CoordGrid): Boolean = CorpArena.inRoom(toArena(run, coords))

    /** [coords] in [run]'s instance as ordinary map coordinates of the real lair. */
    fun toArena(run: CorpRun, coords: CoordGrid): CoordGrid {
        val origin = run.instance.region.normal[CorpArena.start]
        return CoordGrid(
            coords.x - origin.x + CorpArena.start.x,
            coords.z - origin.z + CorpArena.start.z,
            coords.level,
        )
    }

    /** The players of [run] standing in the Beast's room. */
    fun roomPlayers(run: CorpRun): List<Player> =
        instances.playersIn(run.instance).filter { it.isValidTarget() && inRoom(run, it.coords) }

    /** The Beast [npc] is within range of [target]: it attacks if it is ready. */
    fun attack(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        if (npc !== run.boss || run.dead) {
            return
        }
        val now = mapClock.cycle
        if (npc.actionDelay > now) {
            return
        }
        if (!target.isValidTarget() || !inRoom(run, target.coords)) {
            return
        }
        if (npc.hitpoints < CORE_LOW_HITPOINTS && run.core == null && random.of(CORE_ODDS) == 0) {
            sendOutCore(run, npc)
        }
        npc.actionDelay = now + CorpAttacks.ATTACK_RATE
        when (attacks.choose(npc.coords, target.coords)) {
            CorpAttack.Melee -> attacks.melee(npc, target)
            CorpAttack.Magic -> attacks.cast(npc, target, drain = false)
            CorpAttack.Drain -> attacks.cast(npc, target, drain = true)
            CorpAttack.Split ->
                attacks.split(npc, target.coords, victims = { roomPlayers(run) }) { ticks, action ->
                    schedule(run, ticks, action)
                }
        }
    }

    /**
     * A hit of [damage] has landed on the Beast [npc] from [source]: it counts towards [source]'s
     * overlay and may send out a core.
     */
    fun beastHit(npc: Npc, source: Player?, damage: Int) {
        val run = runOf(npc) ?: return
        if (npc !== run.boss || run.dead) {
            return
        }
        if (source != null && damage > 0) {
            val dealt = minOf(damage, npc.hitpoints)
            val total = (run.damage[source] ?: 0) + dealt
            run.damage[source] = total
            showDamage(source, total)
        }
        if (damage >= CORE_MIN_HIT && run.core == null && random.of(CORE_ODDS) == 0) {
            sendOutCore(run, npc)
        }
    }

    /**
     * The Beast [npc] has died (called by the death script, which then spawns its drops: that
     * publishes the kill). Everyone's count starts again and the core goes. Returns where the drops
     * fall: the middle of its 5x5.
     */
    fun bossDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        if (run.boss !== npc || run.dead) {
            return null
        }
        run.dead = true
        resetCounts(run)
        removeCore(run)
        run.dropAt = CorpAttacks.centreOf(npc.coords)
        val dropAt = run.dropAt
        win(run)
        return dropAt
    }

    /** The dark core [npc] has died. */
    fun coreDied(npc: Npc) {
        val run = runOf(npc) ?: return
        if (run.core?.npc === npc) {
            run.core = null
        }
    }

    /** Whether [player] stands in the Beast's room of their team's lair. */
    fun inRoom(player: Player): Boolean {
        val run = runOf(player) ?: return false
        return inRoom(run, player.coords)
    }

    /** The damage [player] has dealt to the Beast of the lair they are in (the overlay's count). */
    fun damageOf(player: Player): Int = runOf(player)?.damage?.get(player) ?: 0

    /** How many of [player]'s team are in the Beast's room now (the passage's "Peek"). */
    fun teammatesInRoom(player: Player): Int {
        val instance = instances.teamInstance(player, instanceType) ?: return 0
        val run = runs[instance] ?: return 0
        return roomPlayers(run).size
    }

    private fun schedule(run: CorpRun, ticks: Int, action: () -> Unit) {
        val at = mapClock.cycle + ticks
        if (ticks <= 0) {
            action()
            return
        }
        run.pending += CorpPending(at, action)
    }

    private fun runPending(run: CorpRun, now: Int) {
        if (run.pending.isEmpty()) {
            return
        }
        val due = run.pending.filter { it.at <= now }
        run.pending.removeAll(due.toSet())
        for (entry in due) {
            entry.action()
        }
    }

    private fun tendBeast(run: CorpRun, boss: Npc) {
        if (++run.restoreTicks >= RESTORE_TICKS) {
            run.restoreTicks = 0
            restoreStats(boss)
        }
        if (++run.timerTicks % TIMER_TICKS != 0) {
            return
        }
        val inRoom = roomPlayers(run)
        stomp(boss, inRoom)
        if (inRoom.isEmpty()) {
            boss.healHitpoints(EMPTY_HEAL_FIRST + run.emptyHeals * EMPTY_HEAL_STEP)
            run.emptyHeals++
            resetCounts(run)
            boss.heroPoints.clear()
            return
        }
        run.emptyHeals = 0
        if (inRoom.size >= CROWD) {
            boss.healHitpoints(CROWD_HEAL * inRoom.size)
        }
    }

    /** Everyone under the Beast is trampled; no prayer stops it. */
    private fun stomp(boss: Npc, inRoom: List<Player>) {
        val victims = inRoom.filter { CorpAttacks.underneath(boss.coords, it.coords) }
        if (victims.isEmpty()) {
            return
        }
        boss.anim(corp_seqs.stomp)
        for (victim in victims) {
            victim.mes("You get trampled under the Beast's massive legs.")
            val damage = random.of(STOMP_MIN..STOMP_MAX)
            victim.queueImpactHit(
                boss,
                1,
                HitType.Typeless,
                minOf(damage, victim.hitpoints),
                modifier = attacks.beastModifier(magic = false),
            )
        }
    }

    /** A drained stat comes back a level (hitpoints are the 7-tick heal's alone). */
    private fun restoreStats(boss: Npc) {
        boss.attackLvl = step(boss.attackLvl, boss.baseAttackLvl)
        boss.strengthLvl = step(boss.strengthLvl, boss.baseStrengthLvl)
        boss.defenceLvl = step(boss.defenceLvl, boss.baseDefenceLvl)
        boss.rangedLvl = step(boss.rangedLvl, boss.baseRangedLvl)
        boss.magicLvl = step(boss.magicLvl, boss.baseMagicLvl)
    }

    private fun step(level: Int, base: Int): Int =
        when {
            level < base -> level + 1
            level > base -> level - 1
            else -> level
        }

    private fun resetCounts(run: CorpRun) {
        for (player in run.damage.keys.toList()) {
            showDamage(player, 0)
        }
        run.damage.clear()
    }

    // The dark energy core -------------------------------------------------------------------

    /**
     * Sends a core out of the Beast's middle, straight at a player in the room (wiki; the jump
     * rhythm is tsps'/Offline_Scape's). The Beast's next attack waits [CORE_ATTACK_DELAY] ticks.
     */
    private fun sendOutCore(run: CorpRun, boss: Npc) {
        if (run.core != null) {
            return
        }
        val inRoom = roomPlayers(run)
        val target = pickCoreTarget(inRoom) ?: return
        val origin = CorpAttacks.centreOf(boss.coords)
        val npc = Npc(npcTypes[corp_npcs.dark_core], origin)
        npc.noneMode()
        npc.wanderRangeOverride = 0
        npcRepo.add(npc, WaveDirector.LIFETIME)
        val core = DarkCore(npc)
        run.core = core
        boss.actionDelay = mapClock.cycle + CORE_ATTACK_DELAY
        jump(core, origin, target.coords)
    }

    /**
     * Each tick: a core in flight lands when it is due; a core with players beside it leeches every
     * [LEECH_TICKS] ticks ([STUNNED_LEECH_TICKS] while stunned by poison); with nobody beside it,
     * it jumps every other tick to the player furthest north (east as the tie-break). It goes when
     * the room empties.
     */
    private fun tendCore(run: CorpRun, now: Int) {
        val core = run.core ?: return
        val boss = run.boss
        val npc = core.npc
        if (
            boss == null ||
                run.dead ||
                !boss.isSlotAssigned ||
                !npc.isSlotAssigned ||
                npc.hitpoints <= 0
        ) {
            removeCore(run)
            return
        }
        val inRoom = roomPlayers(run)
        if (inRoom.isEmpty()) {
            removeCore(run)
            return
        }
        core.ticks++
        if (!core.landed) {
            if (now < core.landsAt) {
                return
            }
            core.target?.let { npc.teleport(collision, it) }
            core.landed = true
            core.leechAt = now + LEECH_TICKS
            return
        }
        if (core.canBeStunned && !core.stunned && npcPoison.isPoisoned(npc)) {
            core.stunned = true
        }
        val beside = inRoom.filter { CorpAttacks.chebyshev(it.coords, npc.coords) <= 1 }
        if (beside.isNotEmpty()) {
            if (now < core.leechAt) {
                return
            }
            core.leechAt = now + if (core.stunned) STUNNED_LEECH_TICKS else LEECH_TICKS
            leech(boss, beside)
            return
        }
        if (core.ticks % 2 == 0) {
            val target = pickCoreTarget(inRoom) ?: return
            jump(core, npc.coords, target.coords)
        }
    }

    private fun leech(boss: Npc, beside: List<Player>) {
        for (player in beside) {
            val amount = minOf(player.hitpoints, random.of(LEECH_MIN..LEECH_MAX))
            if (amount <= 0) {
                continue
            }
            player.queueImpactHit(1, HitType.Typeless, amount)
            boss.healHitpoints(amount)
            player.mes("The dark core creature steals some life from you for its master.")
        }
    }

    /** Off it flies to [to], out of sight (a level up) until it lands. */
    private fun jump(core: DarkCore, from: CoordGrid, to: CoordGrid) {
        val end = CORE_JUMP_BASE + (CorpAttacks.chebyshev(from, to) + 2) / 3 * CORE_JUMP_PER_3
        val proj =
            ProjAnim.fromCoordToCoord(
                    from,
                    to,
                    corp_spotanims.core_jump.id,
                    projAnimTypes[projanims.magic_spell],
                )
                .copy(startTime = 0, endTime = end, startHeight = 0, endHeight = 0)
        worldRepo.projAnim(proj)
        core.npc.teleport(collision, CoordGrid(from.x, from.z, (from.level + 1) and 3))
        core.landed = false
        core.landsAt = mapClock.cycle + CorpAttacks.ticksFor(end) + 1
        core.target = to
        if (core.stunned) {
            core.stunned = false
            core.canBeStunned = false
        }
    }

    private fun removeCore(run: CorpRun) {
        val core = run.core ?: return
        run.core = null
        if (core.npc.isSlotAssigned) {
            npcRepo.del(core.npc, Int.MAX_VALUE)
        }
    }

    companion object {
        /**
         * Shows [damage] on [player]'s overlay (varbit 999). The overlay reads "Lots!" from 4,000,
         * so anything past what the varbit holds is shown as its largest value.
         */
        fun showDamage(player: Player, damage: Int) {
            val varbit = corp_varbits.damage
            val max = (1 shl (varbit.msb - varbit.lsb + 1)) - 1
            VarPlayerIntMapSetter.set(player, varbit, damage.coerceIn(0, max))
        }

        /** The wiki: it respawns 50 ticks after dying (scaled by the event's respawn speed). */
        const val RESPAWN_TICKS = 50

        const val TIMER_TICKS = 7
        const val STOMP_MIN = 30
        const val STOMP_MAX = 51
        const val EMPTY_HEAL_FIRST = 75
        const val EMPTY_HEAL_STEP = 10
        const val CROWD = 8
        const val CROWD_HEAL = 5
        const val RESTORE_TICKS = 20

        const val CORE_ODDS = 8
        const val CORE_MIN_HIT = 32
        const val CORE_LOW_HITPOINTS = 1000
        const val CORE_ATTACK_DELAY = 4
        const val LEECH_MIN = 5
        const val LEECH_MAX = 13
        const val LEECH_TICKS = 2

        /** An estimate: the wiki only says a poisoned core leeches "very slowly". */
        const val STUNNED_LEECH_TICKS = 10

        /** Offline_Scape: 30 cycles plus 30 more every 3 tiles. */
        const val CORE_JUMP_BASE = 30
        const val CORE_JUMP_PER_3 = 30

        /** The player a core goes for: furthest north, then furthest east (wiki). */
        fun pickCoreTarget(players: List<Player>): Player? =
            players.maxWithOrNull(compareBy<Player>({ it.coords.z }, { it.coords.x }))
    }
}
