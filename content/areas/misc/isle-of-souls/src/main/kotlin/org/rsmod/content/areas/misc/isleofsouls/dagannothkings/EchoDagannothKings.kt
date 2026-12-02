package org.rsmod.content.areas.misc.isleofsouls.dagannothkings

import jakarta.inject.Inject
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropRoller
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.Camera
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.dungeons.PlayerPoison
import org.rsmod.content.areas.misc.isleofsouls.event.DkExtraSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBossKilled
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBosses
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoParticipantRewards
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.HitType
import org.rsmod.game.interact.InteractionPlayerOp
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** A lob of poison from a spinolyp, thrown at [thrownAt]: it lands on [tile] at [landsAt]. */
class EchoDkSpine(val tile: CoordGrid, val thrownAt: Int, val landsAt: Int)

/**
 * One kill of the Echo kings, kept on its [DkRun.echo] from the moment they appear until the next
 * three appear. [pool] is their shared hitpoints.
 */
class EchoDkFight(val spawnedAt: Int, val cycleStart: Int, val rexFreeAt: Int) {

    var pool = EchoDkLook.HITPOINTS

    /** The damage dealt to the three so far. */
    val dealt: Int
        get() = EchoDkLook.HITPOINTS - pool

    /** `false` once the pool is empty: the three are dying, or dead and waiting to come back. */
    var alive = true

    /** When the next three appear, once all three are dead. */
    var respawnAt = Int.MAX_VALUE

    /** [dealt] when the prayers last moved on: the next change counts from there. */
    var dealtAtRotation = 0

    /** 250 have been dealt since the last change: the prayers move on at Prime's next tick. */
    var rotationDue = false

    /** How many volleys the spinolyps have thrown (the first is bigger). */
    var volleys = 0

    /** The tick of the volley that follows a change of prayers. */
    var volleyAt = Int.MAX_VALUE

    /** Enraged, the tick of the next volley. */
    var nextEnragedVolley = Int.MAX_VALUE

    /** The tick the camera shake of a change of prayers stops. */
    var cameraResetAt = Int.MAX_VALUE

    /** The king that does not pray (wiki: Supreme first, then Rex, then Prime, round again). */
    var unprotected: DkKing? = DkKing.Supreme

    var enraged = false

    /** The player all three kings are on. */
    var target: Player? = null

    /** Set once the kill's rewards are given, as the first of the three dies. */
    var rewarded = false

    /** Where the uniques fall: the middle of the king that took the last of the pool. */
    var killedAt: CoordGrid? = null

    /** How many times the prayers have moved on (the cave rumbling), and the tick of the last. */
    var rumbles = 0
    var rumbledAt = -1

    /** The tick each king last attacked (for the tests and the debug of the cycle). */
    val lastAttack = HashMap<DkKing, Int>()

    val spines = ArrayList<EchoDkSpine>()

    /** Tiles with a pool of poison on them. They stay until the three die. */
    val pools = HashSet<CoordGrid>()

    fun isProtected(king: DkKing): Boolean = !enraged && unprotected != king
}

/**
 * The Dagannoth Kings (Echo), the Fremennik echo boss of Raging Echoes. Players carrying the
 * Fremennik echo orb choose them at the Kings' ladder; they have a lair of their own, the same lair
 * as the kings'. The fight follows the Raging Echoes recordings (rsprox 89 and 86 and private
 * captures, 155 kills, read from tsps `docs/dagannoth-kings.md`, "Echo Dagannoth Kings", and the
 * `echo` block of its `dagannoth-kings.json`), and the wiki's "Dagannoth Kings (Echo)" page as the
 * league ended where they are silent:
 * - The three share one pool of [EchoDkLook.HITPOINTS] hitpoints (every hit on any of them comes
 *   off the pool: [landing]), and die together when it is empty.
 * - They are all aggressive at once and all go for the same player ([EchoDkFight.target], the
 *   user's call for a team: the player who has done the most damage to them, or the nearest).
 * - They attack on a [CYCLE]-tick cycle from [FIRST_ATTACK_DELAY] ticks after they appear: Prime
 *   (magic) on its first tick, Supreme (ranged) on the second, Rex (melee) on the third, then two
 *   quiet ticks. A king that cannot reach its target on its tick (Rex still walking) waits for its
 *   tick of the next cycle. Rex stands for [REX_WAIT] ticks before he walks up (at once when they
 *   come back). The protection prayer that counts is the one up on each king's attack tick
 *   ([DkAttacks.echoKing]).
 * - Prime and Rex pray against every style; Supreme does not. Once [RUMBLE_EVERY] damage has been
 *   dealt since the prayers last moved, they move on at Prime's next tick ([rumble]), at most
 *   [MAX_ROTATIONS] times: the king who was open prays again and passes the prayer off to the next
 *   (Rex, then Prime, then Supreme, and round again), the cave shakes, and a tick later the
 *   spinolyps spit a volley of poison ([volley]): one glob at each player's tile, the rest at
 *   random floor tiles, [FIRST_VOLLEY] globs the first time and [LATER_VOLLEY] after.
 * - At [ENRAGE_AT] hitpoints they enrage: all three stop praying; the spinolyps spit the tick after
 *   and then every cycle on Supreme's tick.
 * - A glob lands [LOB_FLIGHT] ticks after it is spat, as a pool of poison that stays until the pool
 *   of hitpoints runs out: whoever stands in one takes [POOL_DAMAGE] each tick and is poisoned
 *   (starting at [POISON_DAMAGE]).
 *
 * When they die each king drops its own table to whoever did the most damage to it (a king nobody
 * hit drops nothing, the wiki's rule), and the whole kill's uniques, kill count and echo tasks go
 * to whoever did the most damage to the three ([EchoDkRewards]). The next three come back
 * [RESPAWN_TICKS] ticks after the kill (scaled by the event's respawn speed), for whoever is still
 * there.
 */
class EchoDagannothKings
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    players: PlayerList,
    random: GameRandom,
    attacks: DkAttacks,
    private val worldRepo: WorldRepository,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val poison: PlayerPoison,
    private val masteries: CombatMasteryEffects,
    private val rewards: EchoDkRewards,
    private val projAnimTypes: ProjAnimTypeList,
) :
    DagannothKings(
        instances,
        npcRepo,
        npcTypes,
        interactions,
        collision,
        mapClock,
        players,
        random,
        attacks,
    ) {
    override val instanceType: TeamInstanceType
        get() = EchoDkInstance.type

    override fun startPlayer(player: Player) {
        player.softTimer(dk_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
    }

    override fun spawnWave(run: DkRun, inside: List<Player>) {
        spawnKings(run, respawned = false)
        // Recorded: thirteen spinolyps round the edge of the room, some under the water.
        for (home in SPINOLYP_HOMES) {
            val type =
                if (random.of(100) < SUBMERGED_PERCENT) echo_dk_npcs.submerged
                else echo_dk_npcs.spinolyp
            run.echoSpinolyps += spawn(run, type, home)
        }
    }

    override fun onWaveTick(run: DkRun) {
        val fight = run.echo ?: return
        val now = mapClock.cycle
        // The old poison first, so that a lob landing now does its first tick only once.
        tickPools(run, fight)
        landSpines(run, fight, now)
        if (now >= fight.cameraResetAt) {
            fight.cameraResetAt = Int.MAX_VALUE
            for (player in instances.playersIn(run.instance)) {
                Camera.camReset(player)
            }
        }

        if (!fight.alive) {
            if (now >= fight.respawnAt) {
                spawnKings(run, respawned = true)
            }
            return
        }
        syncHitpoints(run, fight)

        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (inside.isEmpty()) {
            fight.target = null
            return
        }
        val target = pickTarget(run, fight, inside)
        fight.target = target
        for (slot in run.kings.values) {
            val npc = slot.npc ?: continue
            if (slot.king == DkKing.Rex && now < fight.rexFreeAt) {
                continue
            }
            aim(npc, slot.king, target)
        }
        val started = now >= fight.cycleStart
        if (started && fight.rotationDue && offset(fight, now) == turnOf(DkKing.Prime)) {
            rumble(run, fight)
        }
        if (now >= fight.volleyAt) {
            fight.volleyAt = Int.MAX_VALUE
            volley(run, fight, inside)
        }
        if (fight.enraged && now >= fight.nextEnragedVolley) {
            volley(run, fight, inside)
            fight.nextEnragedVolley = nextTurn(fight, DkKing.Supreme, now)
        }
    }

    /** The first tick after [now] that is [king]'s tick of the cycle. */
    private fun nextTurn(fight: EchoDkFight, king: DkKing, now: Int): Int {
        var tick = maxOf(now + 1, fight.cycleStart)
        while (offset(fight, tick) != turnOf(king)) {
            tick++
        }
        return tick
    }

    override fun onRunEnded(run: DkRun) {
        run.echo?.let(::clearGround)
        run.echo = null
    }

    // The three kings -------------------------------------------------------------------------

    /** The three appear; back after a kill ([respawned]), Rex walks up at once. */
    private fun spawnKings(run: DkRun, respawned: Boolean) {
        val now = mapClock.cycle
        run.echo?.let(::clearGround)
        val fight =
            EchoDkFight(
                spawnedAt = now,
                cycleStart = now + FIRST_ATTACK_DELAY,
                rexFreeAt = if (respawned) now else now + REX_WAIT,
            )
        run.echo = fight
        for (slot in run.kings.values) {
            val echo = EchoDkKing.of(slot.king)
            val npc = spawn(run, echo.type, slot.king.home)
            npc.hitpoints = fight.pool
            slot.npc = npc
        }
        showPrayers(run, fight)
    }

    /** The king of [npc] in an Echo lair's run, or `null`. */
    fun kingOf(run: DkRun, npc: Npc): DkKing? = run.kingOf(npc)?.king

    /** Keeps every king's own hitpoints at the pool (nothing heals one of them alone). */
    private fun syncHitpoints(run: DkRun, fight: EchoDkFight) {
        for (slot in run.kings.values) {
            val npc = slot.npc ?: continue
            if (npc.hitpoints != fight.pool && npc.hitpoints > 0) {
                npc.hitpoints = fight.pool
                showHeadbar(npc)
            }
        }
    }

    /**
     * Keeps the player all three are on while they can still be fought; otherwise the one who has
     * done the most damage to the three, or the nearest to Prime.
     */
    private fun pickTarget(run: DkRun, fight: EchoDkFight, inside: List<Player>): Player {
        val current = fight.target
        if (current != null && current in inside) {
            return current
        }
        val damage = damageByPlayer(run)
        val top = inside.filter { (damage[it.uuid] ?: 0) > 0 }.maxByOrNull { damage[it.uuid] ?: 0 }
        if (top != null) {
            return top
        }
        val prime = run.kings[DkKing.Prime]?.npc
        return if (prime != null) inside.minBy { prime.distanceTo(it) } else inside.first()
    }

    /** The damage each player has done to the living kings (their hero points), by uuid. */
    fun damageByPlayer(run: DkRun): Map<Long?, Int> {
        val totals = HashMap<Long?, Int>()
        for (slot in run.kings.values) {
            val npc = slot.npc ?: continue
            for (hero in npc.heroPoints.toMutableList()) {
                totals.merge(hero.uuid, hero.points, Int::plus)
            }
        }
        return totals
    }

    /** Points [npc] at [target]: Rex walks up, Prime and Supreme shoot from where they are. */
    private fun aim(npc: Npc, king: DkKing, target: Player) {
        if (!npc.isSlotAssigned || npc.hitpoints <= 0 || npc.isDelayed) {
            return
        }
        val current = (npc.interaction as? InteractionPlayerOp)?.target
        val hunting = npc.mode == NpcMode.OpPlayer2 || npc.mode == NpcMode.ApPlayer2
        if (current === target && hunting) {
            return
        }
        engage(npc, target, ranged = king.ranged)
    }

    /** Where in the cycle tick [now] falls (0: Prime's tick). */
    private fun offset(fight: EchoDkFight, now: Int): Int =
        Math.floorMod(now - fight.cycleStart, CYCLE)

    /**
     * Called each tick a king's interaction has [target] in reach (its attack handler): it attacks
     * only on its own tick of the cycle, and only the fight's target.
     */
    fun kingTurn(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        val fight = run.echo ?: return
        val king = run.kingOf(npc)?.king ?: return
        val now = mapClock.cycle
        if (!fight.alive || target !== fight.target || !target.isValidTarget()) {
            return
        }
        if (now < fight.cycleStart || offset(fight, now) != turnOf(king)) {
            return
        }
        if (fight.lastAttack[king] == now) {
            return
        }
        attack(fight, king, npc, target)
    }

    /** [npc], the Echo of [king], attacks [target] now. */
    fun attack(fight: EchoDkFight, king: DkKing, npc: Npc, target: Player) {
        npc.facePlayer(target)
        attacks.echoKing(npc, king, target)
        fight.lastAttack[king] = mapClock.cycle
    }

    // Damage, prayers, the rumble ---------------------------------------------------------------

    /** Whether [npc] is an Echo king that prays against every style right now. */
    fun isProtected(npc: Npc): Boolean {
        val run = runOf(npc) ?: return false
        val fight = run.echo ?: return false
        val king = run.kingOf(npc)?.king ?: return false
        return fight.isProtected(king)
    }

    /**
     * What a hit of [damage] landing on the king [npc] really does: it comes off the shared pool,
     * which every king's hitpoints follow. [RUMBLE_EVERY] of it since the last change of prayers
     * makes the next one due, they enrage at [ENRAGE_AT], and when the pool is empty all three die
     * and the poison goes.
     */
    fun landing(npc: Npc, damage: Int): Int {
        val run = runOf(npc) ?: return damage
        val fight = run.echo ?: return damage
        run.kingOf(npc) ?: return damage
        if (!fight.alive) {
            return 0
        }
        val dealt = minOf(damage, fight.pool)
        // The king that takes the hit loses it from the pool as it was.
        npc.hitpoints = fight.pool
        fight.pool -= dealt
        for (slot in run.kings.values) {
            val other = slot.npc ?: continue
            if (other !== npc) {
                other.hitpoints = fight.pool
                showHeadbar(other)
            }
        }
        if (fight.pool <= 0) {
            fight.alive = false
            fight.killedAt = npc.coords.translate(DkKing.SIZE / 2, DkKing.SIZE / 2)
            // Recorded: the poison clears on the killing tick.
            clearGround(fight)
            for (slot in run.kings.values) {
                val other = slot.npc ?: continue
                if (other !== npc) {
                    other.queueDeath()
                }
            }
            return dealt
        }
        if (!fight.enraged && fight.pool <= ENRAGE_AT) {
            enrage(run, fight)
        } else if (
            !fight.enraged &&
                fight.rumbles < MAX_ROTATIONS &&
                fight.dealt - fight.dealtAtRotation >= RUMBLE_EVERY
        ) {
            fight.rotationDue = true
        }
        return dealt
    }

    /**
     * The prayers move on (on Prime's tick, once [RUMBLE_EVERY] has been dealt since the last
     * change): the king who was open prays again and passes the prayer off to the next, the cave
     * shakes, and the spinolyps spit a volley the tick after. Damage past the [RUMBLE_EVERY] does
     * not count towards the next change.
     */
    fun rumble(run: DkRun, fight: EchoDkFight) {
        fight.rotationDue = false
        fight.dealtAtRotation = fight.dealt
        fight.rumbles++
        fight.rumbledAt = mapClock.cycle
        val from = fight.unprotected
        val to = nextUnprotected(from)
        fight.unprotected = to
        showPrayers(run, fight)
        if (from != null) {
            passPrayer(run, from, listOf(to))
        }
        shake(run, fight)
        for (player in instances.playersIn(run.instance).filter { it.isValidTarget() }) {
            player.mes(RUMBLE_MESSAGE)
            player.soundSynth(DkExtraSynths.prayers_a)
            player.soundSynth(DkExtraSynths.prayers_b)
        }
        fight.volleyAt = mapClock.cycle + VOLLEY_AFTER_ROTATION
    }

    /**
     * At [ENRAGE_AT]: all three stop praying (the open king takes the other two's prayers off), and
     * the spinolyps spit the tick after and then every cycle on Supreme's tick.
     */
    fun enrage(run: DkRun, fight: EchoDkFight) {
        if (fight.enraged) {
            return
        }
        val open = fight.unprotected ?: DkKing.Supreme
        val praying = DkKing.entries.filter { fight.isProtected(it) }
        fight.enraged = true
        fight.rotationDue = false
        showPrayers(run, fight)
        passPrayer(run, open, praying)
        shake(run, fight)
        run.kings[DkKing.Rex]?.npc?.say(ENRAGE_SHOUT)
        for (player in instances.playersIn(run.instance)) {
            player.mes(ENRAGE_MESSAGE)
        }
        fight.nextEnragedVolley = mapClock.cycle + 1
    }

    /** The prayer passing between kings: a sphere from [from] to each of [to]. */
    private fun passPrayer(run: DkRun, from: DkKing, to: List<DkKing>) {
        val source = run.kings[from]?.npc ?: return
        for (king in to) {
            val target = run.kings[king]?.npc ?: continue
            val proj =
                ProjAnim.fromBoundsToNpc(
                        source.bounds(),
                        target,
                        echo_dk_spotanims.prayer_sphere.id,
                        projAnimTypes[projanims.magic_spell],
                    )
                    .copy(startTime = 0, endTime = SPHERE_CLIENT_CYCLES)
            worldRepo.projAnim(proj)
        }
    }

    /** Recorded: the camera shakes 2-5 on each of three axes, and stops the tick after. */
    private fun shake(run: DkRun, fight: EchoDkFight) {
        for (player in instances.playersIn(run.instance)) {
            for (axis in 0 until SHAKE_AXES) {
                Camera.camShake(player, axis, random.of(SHAKE_AMOUNT), 0, 0)
            }
        }
        fight.cameraResetAt = mapClock.cycle + 1
    }

    private fun showPrayers(run: DkRun, fight: EchoDkFight) {
        for (slot in run.kings.values) {
            val npc = slot.npc ?: continue
            if (fight.isProtected(slot.king)) {
                npc.infoProtocol.setHeadIcon(0, HEAD_ICONS_PRAYER, ICON_ALL_THREE)
            } else {
                npc.infoProtocol.setHeadIcon(0, -1, -1)
            }
        }
    }

    /** The king's health bar redrawn at its hitpoints, without a hitsplat. */
    private fun showHeadbar(npc: Npc) {
        if (!npc.isSlotAssigned) {
            return
        }
        val headbar = npc.visHeadbar(params.headbar)
        val maxHp = npc.baseHitpointsLvl.coerceAtLeast(1)
        val fill = (npc.hitpoints.coerceIn(0, maxHp) * headbar.segments) / maxHp
        npc.showHeadbar(
            Headbar.fromNoSource(
                self = headbar.id,
                public = headbar.id,
                startFill = fill,
                endFill = fill,
                startTime = 0,
                endTime = 0,
            )
        )
    }

    // The poison --------------------------------------------------------------------------------

    /** How many globs the next volley has (recorded): more the first time. */
    private fun volleySize(fight: EchoDkFight): Int =
        random.of(if (fight.volleys == 0) FIRST_VOLLEY else LATER_VOLLEY)

    /**
     * The spinolyps spit [total] globs of poison, each from a spinolyp picked at random: one at the
     * tile each of [inside] stands on (always, even past [total]), the rest at different random
     * floor tiles of the lair's main area. A shadow marks each tile until the glob lands
     * [LOB_FLIGHT] ticks later; a spinolyp under the water comes up to spit.
     */
    fun volley(
        run: DkRun,
        fight: EchoDkFight,
        inside: List<Player>,
        total: Int = volleySize(fight),
    ) {
        val spinolyps = run.echoSpinolyps.filter { it.isSlotAssigned }
        if (spinolyps.isEmpty()) {
            return
        }
        fight.volleys++
        val tiles = LinkedHashSet<CoordGrid>()
        inside.mapTo(tiles) { it.coords }
        var tries = 0
        while (tiles.size < total && tries++ < total * RANDOM_TILE_TRIES) {
            randomFloor(run)?.let(tiles::add)
        }
        val now = mapClock.cycle
        for (tile in tiles) {
            val spinolyp = spinolyps[random.of(spinolyps.size)]
            if (spinolyp.visType.id == echo_dk_npcs.submerged.id) {
                spinolyp.transmog(npcTypes[echo_dk_npcs.spinolyp], Int.MAX_VALUE)
                worldRepo.spotanimMap(echo_dk_spotanims.surface, spinolyp.coords, delay = 3)
                worldRepo.soundArea(spinolyp.coords, DkExtraSynths.surface, 0, 1, 10)
            }
            spinolyp.faceSquare(tile)
            spinolyp.anim(dk_seqs.spinolyp_attack)
            worldRepo.soundArea(spinolyp.coords, DkExtraSynths.volley, 0, 1, 10)
            val proj =
                ProjAnim.fromBoundsToCoord(
                        spinolyp.bounds(),
                        tile,
                        echo_dk_spotanims.poison_travel.id,
                        projAnimTypes[echo_dk_projanims.poison],
                    )
                    .copy(startTime = 0, endTime = LOB_CLIENT_CYCLES)
            worldRepo.projAnim(proj)
            worldRepo.spotanimMap(echo_dk_spotanims.poison_shadow, tile)
            fight.spines += EchoDkSpine(tile, now, now + LOB_FLIGHT)
        }
    }

    private fun landSpines(run: DkRun, fight: EchoDkFight, now: Int) {
        if (fight.spines.isEmpty()) {
            return
        }
        val due = fight.spines.filter { now >= it.landsAt }
        fight.spines.removeAll(due.toSet())
        for (spine in due) {
            land(run, fight, spine.tile, now)
        }
    }

    /** A lob lands on [tile]: a pool of poison that stays until the three die. */
    fun land(run: DkRun, fight: EchoDkFight, tile: CoordGrid, now: Int) {
        worldRepo.spotanimMap(echo_dk_spotanims.poison_splash, tile)
        if (!isFloor(tile) || !fight.pools.add(tile)) {
            return
        }
        val loc = locTypes[echo_dk_locs.poison]
        locRepo.add(tile, loc, Int.MAX_VALUE, LocAngle.West, LocShape.CentrepieceStraight)
    }

    /** Whoever stands in a pool of poison is hurt and poisoned, every tick. */
    private fun tickPools(run: DkRun, fight: EchoDkFight) {
        if (fight.pools.isEmpty()) {
            return
        }
        val source = run.echoSpinolyps.firstOrNull { it.isSlotAssigned } ?: return
        for (player in instances.playersIn(run.instance)) {
            if (!player.isValidTarget() || player.coords !in fight.pools) {
                continue
            }
            val rolled = random.of(POOL_DAMAGE)
            val damage = minOf(masteries.reduceDamageTaken(player, rolled), player.hitpoints)
            player.queueImpactHit(source, 1, HitType.Typeless, damage)
            poison.poison(player, POISON_DAMAGE)
        }
    }

    private fun clearGround(fight: EchoDkFight) {
        fight.spines.clear()
        for (tile in fight.pools) {
            locRepo.findExact(tile, echo_dk_locs.poison)?.let { locRepo.del(it, Int.MAX_VALUE) }
        }
        fight.pools.clear()
    }

    private fun randomFloor(run: DkRun): CoordGrid? {
        repeat(RANDOM_TILE_TRIES) {
            val x = FLOOR_X.first + random.of(FLOOR_X.last - FLOOR_X.first + 1)
            val z = FLOOR_Z.first + random.of(FLOOR_Z.last - FLOOR_Z.first + 1)
            val tile = run.instance.region.normal[CoordGrid(x, z, 0)]
            if (isFloor(tile)) {
                return tile
            }
        }
        return null
    }

    private fun isFloor(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and WALK_BLOCKED) == 0

    // Death -------------------------------------------------------------------------------------

    /**
     * An Echo king has died (its death script, which then drops its own table to whoever did the
     * most damage to it). The first of the three to die gives the kill's rewards; the last sets
     * when the next three appear. Returns where its drops fall (the middle of its 3x3).
     */
    fun echoKingDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        val slot = run.kingOf(npc) ?: return null
        val fight = run.echo
        val dropAt = npc.coords.translate(DkKing.SIZE / 2, DkKing.SIZE / 2)
        if (fight != null) {
            if (fight.alive) {
                // Something took one of them to nothing without the pool: they die together.
                fight.alive = false
                fight.pool = 0
                for (other in run.kings.values) {
                    other.npc
                        ?.takeIf { it !== npc }
                        ?.let {
                            it.hitpoints = 0
                            it.queueDeath()
                        }
                }
            }
            if (!fight.rewarded) {
                fight.rewarded = true
                val inside = instances.playersIn(run.instance)
                rewards.give(run, damageByPlayer(run), inside, npc, fight.killedAt ?: dropAt)
            }
        }
        slot.npc = null
        if (fight != null && run.kings.values.all { it.npc == null }) {
            clearGround(fight)
            fight.respawnAt = mapClock.cycle + npcRepo.respawnSpeed.scale(RESPAWN_TICKS)
            fight.target = null
        }
        return dropAt
    }

    companion object {
        /**
         * Wiki: a 5-tick cycle, every king attacking once in it, then two ticks of rest (enraged,
         * the poison is lobbed on the first and lands on the second).
         */
        const val CYCLE = 5

        /** Recorded: Prime's first cast comes 4 ticks after they appear. */
        const val FIRST_ATTACK_DELAY = 4

        /** Recorded: Rex stands this long after they first appear, then walks up. */
        const val REX_WAIT = 5

        /**
         * Recorded: the prayers move on once 250 have been dealt since the last change, at most 6
         * times (4-6 before the enrage); at 350 hitpoints they enrage.
         */
        const val RUMBLE_EVERY = 250
        const val MAX_ROTATIONS = 6
        const val ENRAGE_AT = 350

        /** Recorded: the volley comes the tick after the prayers move on. */
        const val VOLLEY_AFTER_ROTATION = 1

        /** Recorded: a glob lands 4 ticks after it is spat, 110 client cycles on screen. */
        const val LOB_FLIGHT = 4
        private const val LOB_CLIENT_CYCLES = 110

        /** Recorded: globs a volley, the first time and after (one is always at the player). */
        val FIRST_VOLLEY = 12..28
        val LATER_VOLLEY = 4..26

        /** Recorded: thirteen spinolyps round the room's edge (ordinary map coordinates). */
        val SPINOLYP_HOMES =
            listOf(
                CoordGrid(2897, 4441, 0),
                CoordGrid(2899, 4438, 0),
                CoordGrid(2901, 4436, 0),
                CoordGrid(2918, 4433, 0),
                CoordGrid(2925, 4436, 0),
                CoordGrid(2930, 4453, 0),
                CoordGrid(2926, 4459, 0),
                CoordGrid(2919, 4463, 0),
                CoordGrid(2916, 4464, 0),
                CoordGrid(2912, 4465, 0),
                CoordGrid(2908, 4464, 0),
                CoordGrid(2904, 4463, 0),
                CoordGrid(2901, 4461, 0),
            )

        /** Some of them start under the water (tsps's 30%; live's share was not counted). */
        const val SUBMERGED_PERCENT = 30

        /** Recorded: the kings come back 50 ticks after a kill while a player stays. */
        const val RESPAWN_TICKS = 50

        /** Recorded: the prayer sphere's flight, and the camera shake on three axes. */
        private const val SPHERE_CLIENT_CYCLES = 30
        private const val SHAKE_AXES = 3
        private val SHAKE_AMOUNT = 2..5

        /** Wiki: 6-7 a tick, and poison starting at 2. */
        val POOL_DAMAGE = 6..7
        const val POISON_DAMAGE = 2

        const val HEAD_ICONS_PRAYER = 440

        /** The head icon of all three protection prayers. */
        const val ICON_ALL_THREE = 9

        /** The lair's floor (ordinary map coordinates), for the random lobs. */
        val FLOOR_X = 2899..2929
        val FLOOR_Z = 4435..4463
        private const val RANDOM_TILE_TRIES = 12

        const val ENTER_MESSAGE =
            "The echo orb hums as you climb down. The kings below have changed."
        const val RUMBLE_MESSAGE = "<col=ef1020>The cave rumbles as the kings shift their prayers!"
        const val ENRAGE_MESSAGE =
            "<col=ef1020>The Dagannoth Kings (Echo) enrage and drop their prayers!"
        const val ENRAGE_SHOUT = "Enough!"

        private const val WALK_BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        /** The tick of the cycle each king attacks on (wiki): Prime, then Supreme, then Rex. */
        fun turnOf(king: DkKing): Int =
            when (king) {
                DkKing.Prime -> 0
                DkKing.Supreme -> 1
                DkKing.Rex -> 2
            }

        /** Who stops praying next (wiki): after Supreme comes Rex, then Prime, then Supreme. */
        fun nextUnprotected(current: DkKing?): DkKing =
            when (current) {
                DkKing.Supreme -> DkKing.Rex
                DkKing.Rex -> DkKing.Prime
                DkKing.Prime,
                null -> DkKing.Supreme
            }
    }
}

/**
 * What a kill of the Echo kings gives besides each king's own drops: one roll of their uniques'
 * table (`isle.toml`: the amulet of the monarchs and the emperor ring, 1 in 25 each, held by
 * [echo_dk_npcs.uniques]) for the player who did the most damage to the three, with the 50th kill's
 * promise, the kill count and the echo tasks. The uniques fall at the middle of the king that took
 * the last of the pool, for that player.
 */
class EchoDkRewards
@Inject
constructor(
    private val players: PlayerList,
    private val npcTypes: NpcTypeList,
    private val dropTables: DropTables,
    private val dropRoller: DropRoller,
    private val objRepo: ObjRepository,
    private val npcDeath: NpcDeath,
    private val eventBus: EventBus,
    private val participants: EchoParticipantRewards,
) {
    fun give(
        run: DkRun,
        damage: Map<Long?, Int>,
        inside: List<Player>,
        died: Npc,
        dropAt: CoordGrid,
    ) {
        val hero = heroOf(damage, inside) ?: return
        val promise = EchoPromises.DAGANNOTH_KINGS
        EchoPromises.countKill(hero, promise)
        eventBus.publish(EchoBossKilled(hero, EchoBosses.DAGANNOTH_KINGS))
        // Everyone else who hit the kings gets their uniques too (the hero's come from the roll).
        for (uuid in damage.keys) {
            val player = playerOf(uuid, inside) ?: continue
            if (player !== hero) {
                participants.giveMissing(player, promise, died, dropAt)
            }
        }
        val type = echo_dk_npcs.uniques
        val table = dropTables[type] ?: return
        // The holder stands for the source of the roll (boosts and the promise know it).
        val source = Npc(npcTypes[type], dropAt)
        val modify = NpcDropEvents.Modify(source, hero)
        eventBus.publish(modify)
        val uniques = promise.uniques.map { it.first().id }.toSet()
        val roll =
            dropRoller
                .roll(table, modify.multiplier, modify.chanceMultipliers, modify.chanceFloors)
                .map { it.copy(count = modify.countOf(it)) }
        val drops =
            roll +
                modify.guaranteed.filter { extra ->
                    extra.obj.id in uniques && roll.none { it.obj.id == extra.obj.id }
                }
        val claim = NpcDropEvents.Claim(source, hero, drops.toMutableList())
        eventBus.publish(claim)
        val duration = hero.lootDropDuration ?: constants.lootdrop_duration
        for (drop in claim.drops) {
            objRepo.add(drop.obj, dropAt, duration, hero, count = drop.count)
        }
        // The tracker shows them under the king that died first.
        npcDeath.sendLootTracker(hero, died, drops)
        eventBus.publish(NpcDropEvents.Rolled(source, hero, drops, dropAt))
    }

    /** The player who did the most damage to the three, if they are still about. */
    private fun heroOf(damage: Map<Long?, Int>, inside: List<Player>): Player? {
        for ((uuid, _) in damage.entries.sortedByDescending { it.value }) {
            val player = playerOf(uuid, inside)
            if (player != null) {
                return player
            }
        }
        return null
    }

    private fun playerOf(uuid: Long?, inside: List<Player>): Player? =
        inside.firstOrNull { it.uuid == uuid } ?: players.firstOrNull { it.uuid == uuid }
}
