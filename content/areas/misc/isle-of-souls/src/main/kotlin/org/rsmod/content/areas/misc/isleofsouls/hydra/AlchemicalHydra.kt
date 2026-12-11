package org.rsmod.content.areas.misc.isleofsouls.hydra

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.config.refs.hitmark_groups
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.spam
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.dungeons.PlayerPoison
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.game.type.seq.SeqType
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.game.type.synth.SynthType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.routefinder.loc.LocLayerConstants

/**
 * The Alchemical Hydra's chamber in ordinary map coordinates, at the east end of the Karuulm Slayer
 * Dungeon on level 0 (read from the cache with `tools/dungeons/census.py`; tsps' room data). The
 * instance is a copy of the 4x5 zones x 1352-1383, z 10248-10287 (map square 21_160), so the
 * Alchemical door at x 1355 and the chamber's walls come with it.
 */
object HydraArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 169, copyZoneZ = 1281) {
                zoneWidth = 4
                zoneLength = 5
            }
        }

    /** The chamber's floor (tsps' room bounds). */
    const val MIN_X = 1356
    const val MAX_X = 1379
    const val MIN_Z = 10251
    const val MAX_Z = 10279

    /** The door's two tiles share this x; players step through on the door's own row. */
    const val DOOR_X = 1355
    val doorRows = listOf(10258, 10259)

    /** Where players appear: a tile through the door (tsps). */
    val entry = CoordGrid(1356, 10259, 0)

    /** Where players leave to: back in the observation room, in front of the door. */
    val exit = CoordGrid(1354, 10259, 0)

    /** The Hydra's south-west tile as it spawns, also where it breathes fire from. */
    val spawn = CoordGrid(1364, 10265, 0)

    /** Every lightning caster lands here (rsprox, 152 of 152). */
    val lightningCentre = CoordGrid(1367, 10267, 0)

    /** The 3x3 blocks the four currents start in, one a quadrant (rsprox). */
    val currentQuadrants =
        listOf(
            (1360..1362) to (10261..10263),
            (1360..1362) to (10272..10274),
            (1371..1373) to (10261..10263),
            (1371..1373) to (10272..10274),
        )

    val vents: Map<HydraVent, CoordGrid> =
        mapOf(
            HydraVent.Red to CoordGrid(1371, 10263, 0),
            HydraVent.Green to CoordGrid(1371, 10272, 0),
            HydraVent.Blue to CoordGrid(1362, 10272, 0),
        )

    fun inRoom(coords: CoordGrid): Boolean =
        coords.level == 0 && coords.x in MIN_X..MAX_X && coords.z in MIN_Z..MAX_Z
}

/** The chamber as a kind of team instance. Registered with [TeamInstances] by `HydraScript`. */
object HydraInstance {
    const val NAME = "alchemical_hydra"

    val type =
        TeamInstanceType(
            name = NAME,
            template = HydraArena.template,
            entry = HydraArena.entry,
            exit = HydraArena.exit,
        )
}

/** Something the fight does a few ticks from now. */
class HydraPending(val at: Int, val action: () -> Unit)

/** One team's chamber. It lives as long as its [instance] has someone. */
class HydraRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    override val waveCount: Int
        get() = 1

    var fight: HydraFight? = null

    /** Set when the Hydra is dying, so the run no longer owns it. */
    var dead = false
    var dropAt: CoordGrid? = null

    val pending = ArrayList<HydraPending>()
    var lastUpkeep = -1

    val boss: Npc?
        get() = fight?.boss

    override fun allNpcs(): List<Npc> = super.allNpcs() + listOfNotNull(boss?.takeIf { !dead })

    override fun clearNpcs() {
        super.clearNpcs()
        fight?.stopped = true
        fight = null
        pending.clear()
    }
}

/**
 * Runs a team's fight with the Alchemical Hydra (OSRS Wiki, "Alchemical Hydra" and its Strategies
 * page; tsps `server/plugins/bosses/alchemicalhydra` and `docs/alchemical-hydra.md` for the rsprox
 * timings). The wave loop (enter, leave, the run tick, clean-up) is [WaveDirector]; the fight is
 * one wave, the Hydra waiting in its chamber when the team comes through the door and back
 * [RESPAWN_TICKS] after each kill for whoever is still inside.
 * - It aims at one player in the chamber (keeping them while it can), stays put while they are
 *   within [CLOSE_IN] tiles of its 6x6 and walks toward them otherwise, and attacks from up to
 *   [ATTACK_DISTANCE] tiles every 6 ticks (4 enraged) with ranged and magic, three a style; see
 *   [HydraFight.nextAttack] for the count and its specials.
 * - Four phases: at 75%, 50% and 25% hitpoints a head falls off and it changes form; each of the
 *   first three starts shielded (a quarter of the damage) until a vent of its phase's colour is
 *   under it as the vents erupt; any other vent empowers it (higher max hits) every eruption.
 * - The vents erupt every 8 ticks of the map's clock, are judged 2 ticks later, and go off at 5.
 * - Poison (serpentine and enraged): five blobs of acid, the first on the target, each a 3x3 splash
 *   that poisons and a pool that burns for 13 ticks. Enraged, one blob while the flame phase's
 *   fires still stand.
 * - Lightning (electric): a ball onto the room's centre, then four currents that close in on the
 *   target for 12 ticks; one reaching them hits and binds them.
 * - Fire (flame): it walks to its spawn tile, turns solid, stuns everyone, breathes a 4x8 wall to
 *   either side of the target's diagonal and a tracking fire down it; the fires stand 56 ticks.
 *
 * Every special's hit is typeless, so prayers do not stop it (as in the real game).
 */
class AlchemicalHydra
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    private val attacks: NpcAttacks,
    private val worldRepo: WorldRepository,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val projAnimTypes: ProjAnimTypeList,
    private val poison: PlayerPoison,
    private val random: GameRandom,
) : WaveDirector<HydraRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = HydraInstance.type

    override fun createRun(instance: TeamInstance): HydraRun {
        val run = HydraRun(instance, mapClock.cycle)
        // The Hydra is already in its chamber when the first player comes through the door.
        run.nextWaveAt = mapClock.cycle + 1
        return run
    }

    override fun waveMessage(run: HydraRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(hydra_timers.tick, 1)
    }

    override fun spawnWave(run: HydraRun, inside: List<Player>) {
        run.dead = false
        run.dropAt = null
        run.pending.clear()
        val boss = spawn(run, hydra_npcs.serpentine, HydraArena.spawn)
        boss.standFacing(Direction.West)
        // The Wiki: "It can start off with either attack style."
        val style = if (random.of(2) == 0) HydraStyle.Ranged else HydraStyle.Magic
        val fight = HydraFight(boss, style)
        fight.attackAt = mapClock.cycle + FIRST_ATTACK_DELAY
        run.fight = fight
    }

    /** The run moves the Hydra itself: the engine never sets it on anyone. */
    override fun engage(run: HydraRun, npc: Npc, target: Player): Boolean = false

    override fun onWaveTick(run: HydraRun) {
        val now = mapClock.cycle
        if (run.lastUpkeep == now) {
            return
        }
        run.lastUpkeep = now
        runPending(run, now)
        val inside = roomPlayers(run)
        tendVents(run, inside, now)
        val fight = run.fight?.takeIf { !run.dead && !it.stopped } ?: return
        val boss = fight.boss
        if (!boss.isSlotAssigned || boss.hitpoints <= 0) {
            return
        }
        fight.tick++
        checkPhase(run, fight)
        act(run, fight, inside, now)
        tickPools(fight, inside)
        tickCurrents(run, fight, inside)
        tickFire(run, fight, inside)
    }

    override fun onWin(run: HydraRun, inside: List<Player>) {
        run.state = WaveState.WaitingForNextWave
        run.nextWaveAt = mapClock.cycle + npcRepo.respawnSpeed.scale(RESPAWN_TICKS)
    }

    override fun onRunEnded(run: HydraRun) {
        run.fight?.let { endFight(run, it) }
        run.pending.clear()
    }

    // Lookups ---------------------------------------------------------------------------------

    /** [coords] (a coordinate of [run]'s instance) as ordinary map coordinates. */
    fun toArena(run: HydraRun, coords: CoordGrid): CoordGrid {
        val origin = run.instance.region.normal[HydraArena.entry]
        return CoordGrid(
            coords.x - origin.x + HydraArena.entry.x,
            coords.z - origin.z + HydraArena.entry.z,
            coords.level,
        )
    }

    /** An ordinary map coordinate of the chamber as the matching spot in [run]'s instance. */
    fun real(run: HydraRun, coords: CoordGrid): CoordGrid = run.instance.region.normal[coords]

    fun inRoom(run: HydraRun, coords: CoordGrid): Boolean = HydraArena.inRoom(toArena(run, coords))

    fun roomPlayers(run: HydraRun): List<Player> =
        instances.playersIn(run.instance).filter { it.isValidTarget() && inRoom(run, it.coords) }

    /** The fight [npc] is the Hydra of, if it is one of a run's. */
    fun fightOf(npc: Npc): HydraFight? {
        val run = runOf(npc) ?: return null
        return run.fight?.takeIf { it.boss === npc && !run.dead }
    }

    /** Whether [player]'s chamber still has a living Hydra (the door is jammed meanwhile). */
    fun hydraAlive(player: Player): Boolean {
        val run = runOf(player) ?: return false
        val boss = run.boss ?: return false
        return !run.dead && boss.isSlotAssigned && boss.hitpoints > 0
    }

    // Phases ----------------------------------------------------------------------------------

    private fun checkPhase(run: HydraRun, fight: HydraFight) {
        if (fight.enraged || fight.transitioning) {
            return
        }
        val boss = fight.boss
        if (boss.hitpoints > fight.phase.threshold(boss.baseHitpointsLvl)) {
            return
        }
        changePhase(run, fight)
    }

    /** A head falls off: it shows its change of form, then comes back as the next. */
    private fun changePhase(run: HydraRun, fight: HydraFight) {
        val from = fight.phase
        val next = from.next ?: return
        val boss = fight.boss
        endFireSpecial(fight)
        boss.transmog(npcTypes[transitionOf(from)], Int.MAX_VALUE)
        boss.anim(hydra_seqs.phase_out[from.ordinal])
        boss.abortRoute()
        fight.transitionUntil = fight.tick + from.transitionTicks
        // The Wiki: the lightning dissipates and a fire special in progress ends; its fires stay.
        fight.currents.clear()
        fight.waitingCurrents.clear()
        fight.lightningSpreadsAt = HydraFight.NONE
        fight.phase = next
        fight.attacks = 0
        fight.shielded = next != HydraPhase.Enraged
        fight.empowered = false
        schedule(run, from.transitionTicks) {
            if (fight.stopped || run.dead || !boss.isSlotAssigned) {
                return@schedule
            }
            boss.transmog(npcTypes[formOf(next)], Int.MAX_VALUE)
            boss.anim(hydra_seqs.phase_in[from.ordinal])
            val wait = if (next == HydraPhase.Enraged) FIRST_ENRAGED_ATTACK else FIRST_ATTACK
            fight.attackAt = mapClock.cycle + wait
            if (next == HydraPhase.Enraged) {
                roomPlayers(run).forEach { it.mes(ENRAGED) }
            }
        }
    }

    // The vents -------------------------------------------------------------------------------

    private fun tendVents(run: HydraRun, inside: List<Player>, now: Int) {
        when (Math.floorMod(now, VENT_EVERY)) {
            0 -> animateVents(run, hydra_seqs.geyser, erupting = true)
            VENT_OFF_AFTER -> animateVents(run, hydra_seqs.geyser_off, erupting = false)
            VENT_CHECK_AFTER -> {
                val fight = run.fight ?: return
                if (!run.dead && !fight.stopped && fight.boss.hitpoints > 0) {
                    judgeVents(run, fight, inside)
                }
            }
        }
    }

    private fun animateVents(run: HydraRun, seq: SeqType, erupting: Boolean) {
        for ((vent, at) in HydraArena.vents) {
            val tile = real(run, at)
            val loc = LocInfo(LocLayerConstants.of(CENTREPIECE), tile, ventEntity(vent))
            worldRepo.locAnim(loc, seq)
            if (erupting) {
                sound(tile, hydra_synths.geyser, delay = GEYSER_SOUND_DELAY, radius = 10)
            }
        }
    }

    private fun ventEntity(vent: HydraVent): LocEntity {
        val type: LocType =
            when (vent) {
                HydraVent.Red -> hydra_locs.vent_red
                HydraVent.Green -> hydra_locs.vent_green
                HydraVent.Blue -> hydra_locs.vent_blue
            }
        return LocEntity(type.id, CENTREPIECE, LocAngle.West.id)
    }

    /**
     * Two ticks after an eruption: a vent of its phase's colour under its 6x6 takes its shield
     * (once a phase); any other vent under it empowers it, every eruption (rsprox, 934 of 934).
     */
    fun judgeVents(run: HydraRun, fight: HydraFight, inside: List<Player>) {
        val sw = fight.boss.coords
        for ((vent, at) in HydraArena.vents) {
            if (HydraFight.distanceToFootprint(sw, real(run, at)) != 0) {
                continue
            }
            if (vent == fight.phase.vent) {
                if (!fight.shielded) {
                    continue
                }
                fight.shielded = false
                fight.empowered = false
                fight.boss.say(ROAR)
                sound(fight.boss.coords, hydra_synths.roar, radius = 15)
                inside.forEach { it.spam(WEAKENED) }
            } else {
                fight.empowered = true
                inside.forEach { it.spam(EMPOWERED) }
            }
        }
    }

    // Targeting, moving and attacking ---------------------------------------------------------

    private fun act(run: HydraRun, fight: HydraFight, inside: List<Player>, now: Int) {
        if (fight.transitioning) {
            return
        }
        if (fight.fire?.stage == FireStage.Walk) {
            walkToCentre(run, fight)
            return
        }
        val target = pickTarget(fight, inside)
        fight.target = target
        if (target == null) {
            return
        }
        val boss = fight.boss
        if (fight.fire == null) {
            boss.faceSquare(target.coords)
            if (HydraFight.distanceToFootprint(boss.coords, target.coords) > CLOSE_IN) {
                stepToward(boss, target.coords)
            }
        }
        if (fight.fire != null || now < fight.attackAt) {
            return
        }
        if (HydraFight.distanceToFootprint(boss.coords, target.coords) >= ATTACK_DISTANCE) {
            return
        }
        attack(run, fight, target, now)
    }

    /** Keeps its target while they are in the chamber, else the nearest player. */
    private fun pickTarget(fight: HydraFight, inside: List<Player>): Player? {
        val current = fight.target
        if (current != null && current in inside) {
            return current
        }
        val sw = fight.boss.coords
        return inside.minByOrNull { HydraFight.distanceToFootprint(sw, it.coords) }
    }

    /** One tile toward [tile], if the 6x6 fits there. */
    private fun stepToward(boss: Npc, tile: CoordGrid) {
        val centreX = boss.coords.x + HydraFight.SIZE / 2
        val centreZ = boss.coords.z + HydraFight.SIZE / 2
        val dx = HydraFight.step(centreX, tile.x)
        val dz = HydraFight.step(centreZ, tile.z)
        for ((sx, sz) in listOf(dx to dz, dx to 0, 0 to dz)) {
            if (sx == 0 && sz == 0) {
                continue
            }
            val dest = boss.coords.translate(sx, sz)
            if (fits(boss.coords, dest)) {
                boss.walk(dest)
                return
            }
        }
    }

    /** Whether a 6x6 moving from [from] to [dest] finds the tiles it newly covers free. */
    private fun fits(from: CoordGrid, dest: CoordGrid): Boolean {
        for (z in 0 until HydraFight.SIZE) {
            for (x in 0 until HydraFight.SIZE) {
                val tile = dest.translate(x, z)
                if (HydraFight.distanceToFootprint(from, tile) == 0) {
                    continue
                }
                if ((collision[tile.x, tile.z, tile.level] and BLOCKED) != 0) {
                    return false
                }
            }
        }
        return true
    }

    private fun attack(run: HydraRun, fight: HydraFight, target: Player, now: Int) {
        val kind = fight.nextAttack()
        val sway = fight.counted(kind)
        if (fight.firstAttackClock < 0) {
            fight.firstAttackClock = now
        }
        fight.attackAt = now + if (fight.enraged) ENRAGED_ATTACK_RATE else ATTACK_RATE
        if (sway) {
            schedule(run, HydraFight.SWITCH_ANIM_DELAY) { swayHeads(run, fight) }
        }
        if (kind == null) {
            special(run, fight, target)
            return
        }
        basicAttack(fight, target, kind)
    }

    /** The heads sway back to show the next three are the other style (Wiki). */
    private fun swayHeads(run: HydraRun, fight: HydraFight) {
        if (fight.stopped || run.dead || fight.transitioning || fight.enraged) {
            return
        }
        if (fight.fire?.stage == FireStage.Walk) {
            return
        }
        val seq = hydra_seqs.switch.getOrNull(fight.phase.ordinal) ?: return
        fight.boss.anim(seq)
        sound(fight.boss.coords, hydra_synths.switch, delay = SWITCH_SOUND_DELAY, radius = 15)
    }

    /** A ranged or magic attack: one projectile a head, each its own hit (rsprox). */
    fun basicAttack(fight: HydraFight, target: Player, style: HydraStyle) {
        val boss = fight.boss
        val hits = fight.hitsOf(style)
        val end = HydraFight.flightEnd(boss.coords, target.coords)
        val delay = HydraFight.hitDelay(end)
        val spot = if (style == HydraStyle.Magic) hydra_spotanims.magic else hydra_spotanims.ranged
        val seqs = if (style == HydraStyle.Magic) hydra_seqs.magic else hydra_seqs.ranged
        val launches = HydraFight.launchTiles(boss.coords, style, target.coords, hits.heads)
        for ((index, from) in launches.withIndex()) {
            val proj =
                ProjAnim.fromCoordToPlayer(
                        from,
                        target,
                        spot.id,
                        projAnimTypes[projanims.magic_spell],
                    )
                    .copy(
                        startTime = PROJ_START,
                        endTime = end,
                        startHeight = HEAD_HEIGHTS.getOrElse(index) { HEAD_HEIGHTS[0] },
                        endHeight = PROJ_END_HEIGHT,
                    )
            worldRepo.projAnim(proj)
            val attack =
                NpcAttack(
                    style =
                        if (style == HydraStyle.Magic) NpcAttackStyle.Magic
                        else NpcAttackStyle.Ranged,
                    anim = seqs[fight.phase.ordinal],
                    sound =
                        if (index == 0) {
                            if (style == HydraStyle.Magic) hydra_synths.magic
                            else hydra_synths.ranged
                        } else {
                            null
                        },
                    maxHit = hits.max,
                    hitDelay = delay,
                )
            attacks.attack(boss, target, attack, playAnim = index == 0)
        }
    }

    private fun special(run: HydraRun, fight: HydraFight, target: Player) {
        val boss = fight.boss
        when (fight.phase.special) {
            HydraSpecial.Poison -> {
                boss.anim(hydra_seqs.special[fight.phase.ordinal])
                spitPoison(run, fight, target)
            }
            HydraSpecial.Lightning -> {
                boss.anim(hydra_seqs.special[fight.phase.ordinal])
                castLightning(run, fight, target)
            }
            HydraSpecial.Fire -> startFire(fight, target)
        }
    }

    // Poison ----------------------------------------------------------------------------------

    fun spitPoison(run: HydraRun, fight: HydraFight, target: Player) {
        val count = if (fight.enraged && fight.firesBurning) ENRAGED_BLOBS_WHILE_FIRE else BLOBS
        val base = target.coords
        val tiles = arrayListOf(base)
        var tries = 0
        while (tiles.size < count && tries++ < BLOB_TRIES) {
            val tile =
                base.translate(
                    random.of(-POISON_SPREAD..POISON_SPREAD),
                    random.of(-POISON_SPREAD..POISON_SPREAD),
                )
            if (!inRoom(run, tile) || tile in tiles) {
                continue
            }
            tiles += tile
        }
        val from = HydraFight.launchTiles(fight.boss.coords, HydraStyle.Ranged, base, 1).first()
        for ((index, tile) in tiles.withIndex()) {
            val end = POISON_END_BASE + POISON_END_PER_TILE * HydraFight.chebyshev(from, tile)
            shoot(from, tile, hydra_spotanims.poison_flight, PROJ_START, end, 40, 31)
            worldRepo.spotanimMap(hydra_spotanims.poison_splash, tile, delay = end)
            sound(tile, hydra_synths.poison, delay = end, radius = 5)
            val aimed = if (index == 0) target else null
            schedule(run, POISON_LAND_DELAY) { landPoison(run, fight, tile, aimed) }
        }
    }

    private fun landPoison(run: HydraRun, fight: HydraFight, centre: CoordGrid, aimed: Player?) {
        if (fight.stopped || run.dead) {
            return
        }
        val angle = random.of(0..7)
        worldRepo.spotanimMap(hydra_spotanims.poison_landing[angle], centre)
        if (aimed != null) {
            sound(centre, hydra_synths.poison_land, radius = 2)
        }
        for (player in roomPlayers(run)) {
            if (HydraFight.chebyshev(player.coords, centre) > 1) {
                continue
            }
            hurt(fight.boss, player, random.of(0..SPLASH_MAX), poisoned = true)
            poison.poison(player, if (player === aimed) POISON_TARGETED else POISON_NEAR)
        }
        // The pool is the blob's own tile (rsprox: 363 of 376 ticks beside one took nothing).
        if (inRoom(run, centre)) {
            fight.pools += HydraPool(centre, fight.tick + 1, fight.tick + POOL_TICKS)
        }
        schedule(run, 1) {
            if (!fight.stopped && !run.dead) {
                worldRepo.spotanimMap(hydra_spotanims.poison_landed[angle], centre)
            }
        }
    }

    private fun tickPools(fight: HydraFight, inside: List<Player>) {
        if (fight.pools.isEmpty()) {
            return
        }
        for (player in inside) {
            val standing = fight.pools.any { fight.tick >= it.from && it.tile == player.coords }
            if (standing) {
                hurt(fight.boss, player, random.of(1..POOL_MAX), poisoned = true)
            }
        }
        fight.pools.removeAll { fight.tick >= it.until }
    }

    // Lightning -------------------------------------------------------------------------------

    fun castLightning(run: HydraRun, fight: HydraFight, target: Player) {
        val centre = real(run, HydraArena.lightningCentre)
        val from = HydraFight.launchTiles(fight.boss.coords, HydraStyle.Magic, centre, 1).first()
        val end = CASTER_END_BASE + CASTER_END_PER_TILE * HydraFight.chebyshev(from, centre)
        shoot(from, centre, hydra_spotanims.lightning_caster, PROJ_START, end, 40, 63)
        worldRepo.spotanimMap(hydra_spotanims.lightning_caster, centre, height = 255, delay = end)
        fight.lightningSpreadsAt = fight.tick + LIGHTNING_SPREAD_AFTER
        fight.target = target
    }

    /** The ball splits: one current to a random tile of each quadrant's block (rsprox). */
    private fun spreadLightning(run: HydraRun, fight: HydraFight) {
        val centre = real(run, HydraArena.lightningCentre)
        val quadrants = HydraArena.currentQuadrants.toMutableList()
        for (i in quadrants.indices.reversed()) {
            val j = random.of(i + 1)
            quadrants[i] = quadrants[j].also { quadrants[j] = quadrants[i] }
        }
        for ((index, quadrant) in quadrants.withIndex()) {
            val (xs, zs) = quadrant
            val tile = real(run, CoordGrid(random.of(xs), random.of(zs), 0))
            shoot(
                centre,
                tile,
                hydra_spotanims.lightning,
                CURRENT_START + CURRENT_STEP * index,
                CURRENT_END + CURRENT_STEP * index,
                63,
                0,
            )
            fight.waitingCurrents +=
                HydraCurrent(tile.x, tile.z, tile.level, fight.tick + 1 + index, fight.target)
        }
    }

    private fun tickCurrents(run: HydraRun, fight: HydraFight, inside: List<Player>) {
        if (fight.lightningSpreadsAt != HydraFight.NONE && fight.tick >= fight.lightningSpreadsAt) {
            fight.lightningSpreadsAt = HydraFight.NONE
            spreadLightning(run, fight)
        }
        if (fight.waitingCurrents.isNotEmpty()) {
            val due = fight.waitingCurrents.filter { it.at <= fight.tick }
            fight.waitingCurrents.removeAll(due.toSet())
            fight.currents += due
        }
        if (fight.currents.isEmpty()) {
            return
        }
        val left = ArrayList<HydraCurrent>()
        for (current in fight.currents) {
            val target =
                current.target?.takeIf { it in inside } ?: fight.target?.takeIf { it in inside }
            if (target != null && current.shown > 0) {
                current.x += HydraFight.step(current.x, target.coords.x)
                current.z += HydraFight.step(current.z, target.coords.z)
            }
            current.shown++
            val tile = CoordGrid(current.x, current.z, current.level)
            worldRepo.spotanimMap(hydra_spotanims.shock, tile)
            sound(tile, hydra_synths.shock, radius = 3)
            val struck = inside.firstOrNull { it.coords == tile }
            if (struck != null) {
                hurt(fight.boss, struck, random.of(0..LIGHTNING_MAX))
                struck.mes(PARALYSED)
                bind(struck, LIGHTNING_BIND)
                continue
            }
            if (current.shown < CURRENT_LIFETIME) {
                left += current
            }
        }
        fight.currents.clear()
        fight.currents += left
    }

    // Fire ------------------------------------------------------------------------------------

    /** The flame special: it walks to the centre first (Wiki), holding its attacks. */
    fun startFire(fight: HydraFight, target: Player) {
        fight.fire = HydraFireSpecial(FireStage.Walk, target, fight.tick)
    }

    private fun walkToCentre(run: HydraRun, fight: HydraFight) {
        val special = fight.fire ?: return
        val boss = fight.boss
        val centre = real(run, HydraArena.spawn)
        val there = boss.coords.x == centre.x && boss.coords.z == centre.z
        if (!there && fight.tick - special.since < FIRE_WALK_MAX) {
            if (!boss.hasMovedPreviousCycle) {
                boss.walk(centre)
            }
            return
        }
        breatheFire(run, fight, special.target)
    }

    /** From the moment it stands in the centre: solid, then the stun and the three breaths. */
    fun breatheFire(run: HydraRun, fight: HydraFight, target: Player) {
        val special = fight.fire ?: HydraFireSpecial(FireStage.Breath, target, fight.tick)
        special.stage = FireStage.Breath
        special.since = fight.tick
        special.diagonal = HydraFight.diagonalTo(fight.boss.coords, target.coords)
        fight.fire = special
        block(run, fight)
    }

    /** Solid while its fires stand: blockers over its 6x6, and anyone under it is pushed out. */
    private fun block(run: HydraRun, fight: HydraFight) {
        val boss = fight.boss
        boss.abortRoute()
        fight.blockedUntil = fight.tick + FIRE_TICKS
        fight.blockedAt = boss.coords
        val blocker = locTypes[hydra_locs.blocking]
        for (z in 0 until HydraFight.SIZE) {
            for (x in 0 until HydraFight.SIZE) {
                locRepo.add(
                    boss.coords.translate(x, z),
                    blocker,
                    FIRE_TICKS,
                    LocAngle.West,
                    LocShape.CentrepieceStraight,
                )
            }
        }
        pushOut(run, boss)
    }

    /** The Wiki: "If the player is underneath, they are forced out in a random direction". */
    private fun pushOut(run: HydraRun, boss: Npc) {
        val sw = boss.coords
        val size = HydraFight.SIZE
        for (player in roomPlayers(run)) {
            val at = player.coords
            if (HydraFight.distanceToFootprint(sw, at) != 0) {
                continue
            }
            val sides =
                listOf(
                        CoordGrid(at.x, sw.z + size, at.level),
                        CoordGrid(at.x, sw.z - 1, at.level),
                        CoordGrid(sw.x + size, at.z, at.level),
                        CoordGrid(sw.x - 1, at.z, at.level),
                    )
                    .filter { inRoom(run, it) }
            if (sides.isEmpty()) {
                continue
            }
            player.abortRoute()
            PathingEntityCommon.telejump(player, collision, sides[random.of(sides.size)])
        }
    }

    private fun endFireSpecial(fight: HydraFight) {
        fight.fire = null
        fight.trackers.clear()
    }

    private fun tickFire(run: HydraRun, fight: HydraFight, inside: List<Player>) {
        tickSpecial(fight, inside)
        activateFlames(fight, inside)
        moveTrackers(fight, inside)
        // Ours (tsps): stepping onto a burning tile scorches too.
        if (fight.flames.isNotEmpty()) {
            for (player in inside) {
                val tile = player.coords
                val before = fight.lastTiles.put(player, tile)
                if (before == null || before == tile) {
                    continue
                }
                val burning = fight.flames.any { it.activeAt <= fight.tick && it.tile == tile }
                val tracked = fight.trackers.any { it.x == tile.x && it.z == tile.z }
                if (burning && !tracked) {
                    scorch(fight, player)
                }
            }
        }
        val burnt = fight.burns.entries.toList()
        for ((player, burn) in burnt) {
            val since = fight.tick - burn.since
            if (since <= 0 || since % BURN_EVERY != 0) {
                continue
            }
            hurt(fight.boss, player, BURN_DAMAGE)
            burn.hits++
            player.spam(if (burn.hits >= BURN_HITS) BURN_CLEARED else BURNING)
            if (burn.hits >= BURN_HITS) {
                fight.burns.remove(player)
            }
        }
        if (fight.blockedUntil > 0 && fight.tick >= fight.blockedUntil) {
            fight.blockedUntil = 0
            fight.blockedAt = null
            fight.flames.clear()
        }
    }

    /** The special's own clock: the stun, the three breaths and the attack after. */
    private fun tickSpecial(fight: HydraFight, inside: List<Player>) {
        val special = fight.fire ?: return
        if (special.stage != FireStage.Breath) {
            return
        }
        val k = fight.tick - special.since
        val (first, second) = HydraFight.SIDES.getValue(special.diagonal)
        when {
            k == 1 -> inside.forEach { stun(it) }
            k == FIRE_EVERY -> breath(fight, first)
            k == FIRE_EVERY * 2 -> breath(fight, second)
            k == FIRE_EVERY * 3 -> trackingFire(fight, special.diagonal, special.target)
            k >= FIRE_EVERY * 3 + FIRE_NEXT_ATTACK - 1 -> {
                fight.fire = null
                fight.attackAt = mapClock.cycle + 1
            }
        }
    }

    /** A wall of fire 4 wide and 8 long out of one side of it. */
    private fun breath(fight: HydraFight, direction: String) {
        val boss = fight.boss
        val sw = boss.coords
        val (dx, dz) = HydraFight.STEPS.getValue(direction)
        boss.anim(hydra_seqs.special[HydraPhase.Flame.ordinal])
        val middle = sw.translate(HydraFight.SIZE / 2, HydraFight.SIZE / 2)
        boss.faceSquare(middle.translate(dx * FACE_OUT, dz * FACE_OUT))
        val from = sw.translate(1, HydraFight.SIZE - 2)
        for ((k, row) in HydraFight.wallRows(sw, direction).withIndex()) {
            val delay = FIRE_FIRST_DELAY + FIRE_DELAY_PER_TILE * k
            val tiles = row.filter { runOfFight(fight)?.let { run -> inRoom(run, it) } ?: false }
            for (tile in tiles) {
                if (k == 0) {
                    shoot(
                        from,
                        tile,
                        hydra_spotanims.fire_travel,
                        PROJ_START,
                        FIRE_FIRST_DELAY,
                        35,
                        0,
                    )
                }
                flame(fight, tile, delay)
            }
            tiles.firstOrNull()?.let { sound(it, hydra_synths.fire, delay, if (k == 0) 15 else 10) }
        }
    }

    /** The last breath: a fire down the diagonal that follows the player. */
    private fun trackingFire(fight: HydraFight, direction: String, target: Player) {
        val boss = fight.boss
        val sw = boss.coords
        val (dx, dz) = HydraFight.STEPS.getValue(direction)
        boss.anim(hydra_seqs.special[HydraPhase.Flame.ordinal])
        val middle = sw.translate(HydraFight.SIZE / 2, HydraFight.SIZE / 2)
        boss.faceSquare(middle.translate(dx * FACE_OUT, dz * FACE_OUT))
        val start = HydraFight.trackerStart(sw, direction)
        shoot(
            sw.translate(1, HydraFight.SIZE - 2),
            start,
            hydra_spotanims.fire_travel,
            PROJ_START,
            FIRE_FIRST_DELAY,
            35,
            0,
        )
        flame(fight, start, FIRE_FIRST_DELAY)
        sound(start, hydra_synths.fire_track, FIRE_FIRST_DELAY, 15)
        fight.trackers +=
            HydraTracker(start.x, start.z, start.level, fight.tick + TRACK_TICKS, target)
    }

    /** A tile catches fire as its graphic arrives. */
    private fun flame(fight: HydraFight, tile: CoordGrid, delay: Int) {
        worldRepo.spotanimMap(hydra_spotanims.fire, tile, delay = delay)
        val ticks = maxOf(1, (delay + HydraFight.CYCLES_PER_TICK - 1) / HydraFight.CYCLES_PER_TICK)
        fight.flames += HydraFlame(tile, fight.tick + ticks)
    }

    /** Flames whose graphic arrives this tick scorch whoever stands on them. */
    private fun activateFlames(fight: HydraFight, inside: List<Player>) {
        for (flame in fight.flames) {
            if (flame.activeAt != fight.tick) {
                continue
            }
            for (player in inside) {
                if (player.coords == flame.tile) {
                    fight.lastTiles[player] = player.coords
                    scorch(fight, player)
                }
            }
        }
    }

    /**
     * The tracking fire: a tile a tick toward its target, two when they are further than two off
     * (Wiki: "faster the further away they are"; the steps are tsps').
     */
    private fun moveTrackers(fight: HydraFight, inside: List<Player>) {
        val left = ArrayList<HydraTracker>()
        for (tracker in fight.trackers) {
            val target = tracker.target
            if (fight.tick > tracker.until || target !in inside) {
                continue
            }
            val at = target.coords
            val here = CoordGrid(tracker.x, tracker.z, tracker.level)
            val steps = if (HydraFight.chebyshev(at, here) > 2) 2 else 1
            for (s in 0 until steps) {
                if (tracker.x == at.x && tracker.z == at.z) {
                    break
                }
                tracker.x += HydraFight.step(tracker.x, at.x)
                tracker.z += HydraFight.step(tracker.z, at.z)
                val tile = CoordGrid(tracker.x, tracker.z, tracker.level)
                val delay = TRACK_DELAY + TRACK_DELAY_STEP * s
                flame(fight, tile, delay)
                sound(tile, hydra_synths.fire_track, delay, 15)
            }
            left += tracker
        }
        fight.trackers.clear()
        fight.trackers += left
    }

    /** The fire's hit (up to 25), then its burn: 5 every 5 ticks, five times (Wiki). */
    private fun scorch(fight: HydraFight, player: Player) {
        hurt(fight.boss, player, random.of(0..TRACK_MAX))
        player.spam(SCORCHED)
        fight.burns[player] = HydraBurn(fight.tick)
    }

    private fun stun(player: Player) {
        player.mes(STUNNED)
        bind(player, STUN_TICKS)
    }

    // The end ---------------------------------------------------------------------------------

    /**
     * The Hydra [npc] has fallen for good (called by its death script). Its hazards go, the run is
     * won and it comes back after a while. Returns where the drops fall: the middle of its 6x6.
     */
    fun bossDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        val fight = run.fight ?: return null
        if (fight.boss !== npc || run.dead) {
            return null
        }
        run.dead = true
        endFight(run, fight)
        run.dropAt = npc.coords.translate(HydraFight.SIZE / 2, HydraFight.SIZE / 2)
        val dropAt = run.dropAt
        win(run)
        return dropAt
    }

    /** The fight [npc] was in, while it dies (after [bossDied]); for its kill messages. */
    fun deadFight(npc: Npc): HydraFight? = runOf(npc)?.fight?.takeIf { it.boss === npc }

    private fun endFight(run: HydraRun, fight: HydraFight) {
        fight.clearHazards()
        fight.blockedUntil = 0
        fight.blockedAt = null
        run.pending.clear()
    }

    private fun runOfFight(fight: HydraFight): HydraRun? =
        runs.values.firstOrNull { it.fight === fight }

    // Helpers ---------------------------------------------------------------------------------

    /** Typeless damage now (the specials' hits); [poisoned] paints it green. */
    private fun hurt(source: Npc, player: Player, damage: Int, poisoned: Boolean = false) {
        player.queueImpactHit(
            source,
            1,
            HitType.Typeless,
            minOf(maxOf(0, damage), player.hitpoints),
            hitmark = if (poisoned) hitmark_groups.poison_damage else hitmark_groups.regular_damage,
        )
    }

    /**
     * Binds [player] for [ticks] (the Wiki: they can still attack, and teleports still work). A
     * later bind lengthens one still running, never shortens it.
     */
    private fun bind(player: Player, ticks: Int) {
        val until = mapClock.cycle + ticks
        if (player.frozenUntil < until) {
            player.freeze(ticks)
        }
        player.abortRoute()
    }

    private fun shoot(
        from: CoordGrid,
        to: CoordGrid,
        spot: SpotanimType,
        start: Int,
        end: Int,
        startHeight: Int,
        endHeight: Int,
    ) {
        val proj =
            ProjAnim.fromCoordToCoord(from, to, spot.id, projAnimTypes[projanims.magic_spell])
                .copy(
                    startTime = start,
                    endTime = end,
                    startHeight = startHeight,
                    endHeight = endHeight,
                )
        worldRepo.projAnim(proj)
    }

    private fun sound(at: CoordGrid, synth: SynthType, delay: Int = 0, radius: Int = 5) {
        worldRepo.soundArea(at, synth, delay = delay, radius = radius)
    }

    private fun schedule(run: HydraRun, ticks: Int, action: () -> Unit) {
        if (ticks <= 0) {
            action()
            return
        }
        run.pending += HydraPending(mapClock.cycle + ticks, action)
    }

    private fun runPending(run: HydraRun, now: Int) {
        if (run.pending.isEmpty()) {
            return
        }
        val due = run.pending.filter { it.at <= now }
        run.pending.removeAll(due.toSet())
        due.forEach { it.action() }
    }

    companion object {
        /** The forms in phase order. */
        fun formOf(phase: HydraPhase): NpcType =
            when (phase) {
                HydraPhase.Serpentine -> hydra_npcs.serpentine
                HydraPhase.Electric -> hydra_npcs.electric
                HydraPhase.Flame -> hydra_npcs.flame
                HydraPhase.Enraged -> hydra_npcs.enraged
            }

        /** The form it shows while it changes out of [phase]. */
        fun transitionOf(phase: HydraPhase): NpcType =
            when (phase) {
                HydraPhase.Serpentine -> hydra_npcs.to_electric
                HydraPhase.Electric -> hydra_npcs.to_flame
                else -> hydra_npcs.to_enraged
            }

        /** Every form of it, by id. */
        val FORM_IDS: Set<Int> by lazy {
            setOf(
                hydra_npcs.serpentine.id,
                hydra_npcs.electric.id,
                hydra_npcs.flame.id,
                hydra_npcs.enraged.id,
                hydra_npcs.to_electric.id,
                hydra_npcs.to_flame.id,
                hydra_npcs.to_enraged.id,
                hydra_npcs.dead.id,
            )
        }

        /** The Wiki infobox's respawn (rsprox has 22 ticks; the Wiki is used, tsps). */
        const val RESPAWN_TICKS = 43

        const val FIRST_ATTACK_DELAY = 2
        const val ATTACK_RATE = 6
        const val ENRAGED_ATTACK_RATE = 4
        const val FIRST_ATTACK = 6
        const val FIRST_ENRAGED_ATTACK = 4

        /** It attacks from up to 9 tiles of its 6x6 and walks in to 4 (rsprox, tsps issue 6284). */
        const val ATTACK_DISTANCE = 10
        const val CLOSE_IN = 4

        const val VENT_EVERY = 8
        const val VENT_OFF_AFTER = 5
        const val VENT_CHECK_AFTER = 2
        const val GEYSER_SOUND_DELAY = 38
        const val SWITCH_SOUND_DELAY = 5

        const val PROJ_START = 30
        val HEAD_HEIGHTS = listOf(30, 35)
        const val PROJ_END_HEIGHT = 16

        const val BLOBS = 5
        const val ENRAGED_BLOBS_WHILE_FIRE = 1
        const val POISON_SPREAD = 4
        const val BLOB_TRIES = 40
        const val POISON_END_BASE = 60
        const val POISON_END_PER_TILE = 10
        const val POISON_LAND_DELAY = 3
        const val SPLASH_MAX = 7
        const val POOL_MAX = 12
        const val POOL_TICKS = 13
        const val POISON_TARGETED = 6
        const val POISON_NEAR = 4

        const val CASTER_END_BASE = 40
        const val CASTER_END_PER_TILE = 5
        const val LIGHTNING_SPREAD_AFTER = 3
        const val CURRENT_START = 15
        const val CURRENT_END = 30
        const val CURRENT_STEP = 30
        const val CURRENT_LIFETIME = 12
        const val LIGHTNING_MAX = 22
        const val LIGHTNING_BIND = 3

        const val FIRE_WALK_MAX = 15
        const val FIRE_TICKS = 56
        const val FIRE_EVERY = 3
        const val FIRE_NEXT_ATTACK = 12
        const val FIRE_FIRST_DELAY = 45
        const val FIRE_DELAY_PER_TILE = 5
        const val FACE_OUT = 15
        const val STUN_TICKS = 7
        const val TRACK_TICKS = 11
        const val TRACK_DELAY = 60
        const val TRACK_DELAY_STEP = 15
        const val TRACK_MAX = 25
        const val BURN_DAMAGE = 5
        const val BURN_EVERY = 5
        const val BURN_HITS = 5

        private const val CENTREPIECE = 10

        private const val BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        const val ROAR = "Roaaaaaaaaaaar!"
        const val WEAKENED = "The chemicals neutralise the Alchemical Hydra's defences!"
        const val EMPOWERED =
            "The chemicals are absorbed by the Alchemical Hydra, empowering it further!"
        const val ABSORBED = "The Alchemical Hydra's defences partially absorb your attack!"
        const val ENRAGED = "The Alchemical Hydra becomes enraged!"
        const val CHANGING_FORM = "You cannot attack the Alchemical Hydra as it changes form!"
        const val STUNNED = "The Alchemical Hydra temporarily stuns you."
        const val PARALYSED = "<col=ff0000>The electricity temporarily paralyzes you!</col>"
        const val SCORCHED = "The fire scorches you leaving a lingering burn..."
        const val BURNING = "You continue to suffer from the burn."
        const val BURN_CLEARED = "The burn clears up."
    }
}
