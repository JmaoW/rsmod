package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.cinematic.Cinematic
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.Camera
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/**
 * The Slayer Tower's roof in ordinary map coordinates (the real map, square 26_71). The instance is
 * a copy of the 4x4 zones x 1680-1711, z 4560-4591 on all levels. The roof is the open floor of x
 * 1689-1704 by z 4567-4582, with an alcove on the north for the Cloister Bell and one on the south
 * for the Roof Exit; the statues stand on plinths outside its west and east edges. Read from the
 * cache with `tools/dungeons/collision.py`.
 */
object GuardianArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 210, copyZoneZ = 570) {
                zoneWidth = 4
                zoneLength = 4
            }
        }

    /** Where players appear: just in from the Roof Exit's alcove. */
    val start = CoordGrid(1696, 4567, 0)

    /** Where players leave to: the tower's top floor, in front of the roof entrance. */
    val exit = SlayerTower.roofFront

    val FLOOR_X = 1689..1704
    val FLOOR_Z = 4567..4582

    /** The south-west tiles the guardians stand on at the start: Dusk west, Dawn east. */
    val duskStart = CoordGrid(1690, 4573, 0)
    val dawnStart = CoordGrid(1700, 4573, 0)

    /** Where they stand for the lightning (wiki: Dusk on the west, Dawn on the east). */
    val duskLightning = CoordGrid(1689, 4573, 0)
    val dawnLightning = CoordGrid(1701, 4573, 0)

    /** The south-west tile of the empowered Dusk (6x6) in the middle of the roof. */
    val middle = CoordGrid(1694, 4572, 0)

    /** The statues' plinths (the cutscene's statues wake up on them). */
    val duskPlinth = CoordGrid(1685, 4573, 0)
    val dawnPlinth = CoordGrid(1705, 4573, 0)

    /** The tile in front of the bell, where the Echo slams its target (its north edge). */
    val bellFront = CoordGrid(1696, 4582, 0)

    /** Where the cutscene's camera stands and looks. */
    val cameraEye = CoordGrid(1696, 4566, 0)
    val cameraLook = CoordGrid(1696, 4575, 0)

    fun onFloor(coords: CoordGrid): Boolean = coords.x in FLOOR_X && coords.z in FLOOR_Z
}

/** The roof as a kind of team instance. Registered with [TeamInstances] by `GuardianScript`. */
object GuardianInstance {
    const val NAME = "grotesque_guardians"

    val type =
        TeamInstanceType(
            name = NAME,
            template = GuardianArena.template,
            entry = GuardianArena.start,
            exit = GuardianArena.exit,
        )
}

/** Where the fight is (wiki, "Grotesque Guardians/Strategies"). */
enum class GuardianPhase {
    /** Nobody has rung the bell yet (or the last pair is dead). */
    Waiting,

    /** The statues are waking up. */
    Awakening,

    /** Dawn in the air, Dusk behind his wing. */
    One,

    /** Dawn has flown off; Dusk fights in the open and Dawn drops rocks. */
    Two,

    /** Both fly to their places and call down lightning; neither can be hurt. */
    Lightning,

    /** Dawn again (with her energy spheres), Dusk behind his wing. */
    Three,

    /** Dawn is dead and Dusk has her essence. */
    Four,
}

/** A rock falling from above: its shadow is shown, and it lands on [tile] at [landsAt]. */
class GuardianDebris(val tile: CoordGrid, val landsAt: Int, val ball: Boolean = false)

/** A circle of lightning on [tile]: it starts hurting at [startsAt]. */
class GuardianVortex(val tile: CoordGrid, val startsAt: Int)

/** An energy sphere on [tile] (stage 0 small, 1 medium, 2 large), growing at [growsAt]. */
class GuardianSphere(var loc: org.rsmod.game.loc.LocInfo, var stage: Int, var growsAt: Int)

/** A sphere flying back to Dawn, healing her when it lands at [landsAt]. */
class GuardianSphereFlight(val landsAt: Int)

/** Dusk's prison of flames round [centre], with the flame missing on [gap], until [endsAt]. */
class GuardianPrison(
    val player: Player,
    val centre: CoordGrid,
    val gap: CoordGrid,
    val endsAt: Int,
    val first: Boolean,
)

/** Dusk's attack style in the last phase. */
enum class DuskStyle {
    Melee,
    Ranged,
}

/** One fight with the pair, kept on its [GuardianRun]. */
class GuardianFight {
    var phase = GuardianPhase.Waiting
    var phaseAt = 0
    var dusk: Npc? = null
    var dawn: Npc? = null

    /** Dawn's hitpoints while she is away (phase 2 and the lightning). */
    var dawnHitpoints = 0

    var target: Player? = null
    var duskAttackAt = 0
    var dawnAttackAt = 0

    /** How many attacks Dusk and Dawn have made in this phase (the specials come every few). */
    var duskAttacks = 0
    var dawnAttacks = 0

    /** Dusk's blast in phase 2: it goes off at [blastAt] (0 when none is charging). */
    var blastAt = 0
    var debrisAt = 0
    val debris = ArrayList<GuardianDebris>()
    val vortices = ArrayList<GuardianVortex>()
    var lightningEndsAt = 0
    var nextVortexAt = 0
    val spheres = ArrayList<GuardianSphere>()
    val sphereFlights = ArrayList<GuardianSphereFlight>()
    var spheresAt = 0
    var prison: GuardianPrison? = null
    var prisonAt = 0
    var style: DuskStyle? = null
    var walkDest: CoordGrid? = null
    var dawnWalkDest: CoordGrid? = null

    /** Set while Dusk shrugs everything off at the start of the last phase (its first prison). */
    var duskShielded = false

    /** Dawn flying up out of sight at the start of phase 2, removed at [leavingGoneAt]. */
    var leaving: Npc? = null
    var leavingGoneAt = 0
}

/** One team's roof. It lives as long as its [instance] has someone on it. */
class GuardianRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    override val waveCount: Int
        get() = 1

    var fight = GuardianFight()

    /** The two statues waking up in the cutscene. */
    val statues = ArrayList<Npc>()

    /** Who is watching the cutscene. */
    val watching = ArrayList<Player>()

    /** Set when Dusk is dying, so the run no longer owns him. */
    var dead = false
    var dropAt: CoordGrid? = null

    /** The Echo's own state, on an Echo's roof. */
    var echo: EchoGuardianFight? = null

    /** An Echo roof's bell, swapped for its form with no options for the whole visit. */
    var echoBell: org.rsmod.game.loc.LocInfo? = null

    init {
        // Nothing happens until someone rings the bell.
        nextWaveAt = Int.MAX_VALUE
    }

    override fun allNpcs(): List<Npc> =
        super.allNpcs() +
            statues +
            listOfNotNull(fight.dusk?.takeIf { !dead }, fight.dawn, fight.leaving) +
            (echo?.npcs() ?: emptyList())

    override fun clearNpcs() {
        super.clearNpcs()
        statues.clear()
        fight.dusk = null
        fight.dawn = null
        fight.leaving = null
        echo?.clear()
    }
}

/**
 * Runs a team's fight with the Grotesque Guardians (OSRS Wiki, "Grotesque Guardians" and its
 * strategy page, as they stood when Raging Echoes ended). The wave loop (enter, leave, the run
 * tick, clean-up) is [WaveDirector]; ringing the bell starts the one wave, and the fight moves and
 * aims the pair itself every tick ([onWaveTick]):
 * - **Phase 1**: Dusk hides behind his wing (nothing hurts him) and swipes at whoever stands next
 *   to him; Dawn flies (melee cannot reach her), throws two stones at a time or kicks a player next
 *   to her, and every few attacks throws a stone ball that encases whoever is within a tile of
 *   where it lands. At 55% she flies off (she never drops below 50%).
 * - **Phase 2**: Dusk fights in the open, hurt only by melee. He tramples whoever stands under him,
 *   and every few attacks glows and blasts everyone next to him away. Dawn drops rocks from above;
 *   each lands a few ticks after its shadow and stuns and hurts whoever is within a tile. At 55% he
 *   flies to the west side.
 * - **Lightning**: Dawn returns on the east; for [LIGHTNING_TICKS] circles of lightning come down
 *   round the roof, one under each player, hurting whoever is within a tile of one every tick.
 * - **Phase 3**: Dusk behind his wing again; Dawn fights as in phase 1 and sends out three energy
 *   spheres now and then, which grow, and fly to her and heal her if nobody absorbs them in time.
 *   Below 10 hitpoints a rock hammer finishes her (`SlayerFinishing`).
 * - **Phase 4**: Dusk takes her essence (a stronger, bigger Dusk), mixes melee and Dawn's stones
 *   (wiki's style switching), tramples, and now and then drags a player into a prison of flames
 *   that burns them, and heals him, unless they get out within 5 ticks. A rock hammer finishes him,
 *   and the drops fall.
 */
open class GrotesqueGuardians
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    protected val players: PlayerList,
    protected val random: GameRandom,
    protected val worldRepo: WorldRepository,
    protected val locRepo: LocRepository,
    protected val locTypes: LocTypeList,
    protected val attacks: NpcAttacks,
    protected val masteries: CombatMasteryEffects,
    protected val npcHitModifier: NpcHitModifier,
    protected val eventBus: EventBus,
) : WaveDirector<GuardianRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = GuardianInstance.type

    override fun createRun(instance: TeamInstance): GuardianRun =
        GuardianRun(instance, mapClock.cycle)

    override fun waveMessage(run: GuardianRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(guardian_timers.tick, 1)
        showStatues(player, true)
        player.mes(ENTER_MESSAGE)
    }

    // The bell and the cutscene ----------------------------------------------------------------

    /**
     * [player] rings the Cloister Bell. Returns what they are told, or `null` when the fight
     * starts. [quick] skips the cutscene (the bell's "Quick-start", once they have 5 kills).
     */
    open fun ring(player: Player, quick: Boolean): String? {
        val run = runOf(player) ?: return null
        if (run.state == WaveState.InWave || run.fight.phase != GuardianPhase.Waiting) {
            return BUSY_MESSAGE
        }
        if (run.state == WaveState.Won) {
            return BUSY_MESSAGE
        }
        startAwakening(run, quick)
        return null
    }

    /** The statues wake (a short cutscene, or none), then the fight starts ([spawnWave]). */
    protected open fun startAwakening(run: GuardianRun, quick: Boolean) {
        val now = mapClock.cycle
        val inside = instances.playersIn(run.instance)
        run.fight = GuardianFight()
        run.fight.phase = GuardianPhase.Awakening
        for (player in inside) {
            showStatues(player, false)
            player.soundSynth(BossSynths.guardians_bell, delay = 20)
        }
        if (quick) {
            run.nextWaveAt = now + 1
            return
        }
        val dusk = spawn(run, guardian_npcs.dusk_spawn, GuardianArena.duskPlinth)
        val dawn = spawn(run, guardian_npcs.dawn_spawn, GuardianArena.dawnPlinth)
        dusk.anim(guardian_seqs.dusk_spawn)
        dawn.anim(guardian_seqs.dawn_spawn)
        run.statues += dusk
        run.statues += dawn
        for (player in inside) {
            player.mes(AWAKEN_MESSAGE)
            player.abortRoute()
            player.delay = now + CUTSCENE_TICKS
            Cinematic.setHideEntityOps(player, true)
            val eye = run.instance.region.normal[GuardianArena.cameraEye]
            val look = run.instance.region.normal[GuardianArena.cameraLook]
            Camera.camMoveTo(player, eye, CAMERA_HEIGHT, CAMERA_RATE, CAMERA_RATE2)
            Camera.camLookAt(player, look, CAMERA_LOOK_HEIGHT, CAMERA_RATE, CAMERA_RATE2)
            run.watching += player
        }
        run.nextWaveAt = now + CUTSCENE_TICKS
    }

    private fun endCutscene(run: GuardianRun) {
        for (player in run.watching) {
            Camera.camReset(player)
            Cinematic.setHideEntityOps(player, false)
        }
        run.watching.clear()
    }

    /** Shows or hides the two statues on the plinths (the cache's varbits) for [player]. */
    fun showStatues(player: Player, show: Boolean) {
        val hidden = if (show) 0 else 1
        VarPlayerIntMapSetter.set(player, guardian_varbits.dusk_statue_hidden, hidden)
        VarPlayerIntMapSetter.set(player, guardian_varbits.dawn_statue_hidden, hidden)
    }

    override fun spawnWave(run: GuardianRun, inside: List<Player>) {
        endCutscene(run)
        for (statue in run.statues) {
            if (statue.isSlotAssigned) {
                npcRepo.del(statue, Int.MAX_VALUE)
            }
        }
        run.statues.clear()
        run.dead = false
        run.dropAt = null
        startFight(run, inside)
    }

    /** The pair are awake: Dawn in the air, Dusk behind his wing. */
    protected open fun startFight(run: GuardianRun, inside: List<Player>) {
        val fight = run.fight
        val now = mapClock.cycle
        fight.dusk = spawn(run, guardian_npcs.dusk_defensive, GuardianArena.duskStart)
        fight.dawn = spawn(run, guardian_npcs.dawn, GuardianArena.dawnStart)
        enterPhase(fight, GuardianPhase.One, now)
        fight.duskAttackAt = now + FIRST_ATTACK_DELAY
        fight.dawnAttackAt = now + FIRST_ATTACK_DELAY
    }

    protected fun enterPhase(fight: GuardianFight, phase: GuardianPhase, now: Int) {
        fight.phase = phase
        fight.phaseAt = now
        fight.duskAttacks = 0
        fight.dawnAttacks = 0
    }

    /** The guardians move and attack by themselves ([onWaveTick]); the engine never aims them. */
    override fun engage(run: GuardianRun, npc: Npc, target: Player): Boolean = false

    override fun retargetExtras(run: GuardianRun, targets: List<Player>) {}

    override fun onWin(run: GuardianRun, inside: List<Player>) {
        endCutscene(run)
        clearGround(run.fight)
        run.fight = GuardianFight()
        // The bell can be rung again for the next pair.
        run.state = WaveState.WaitingForNextWave
        run.nextWaveAt = Int.MAX_VALUE
        for (player in inside) {
            showStatues(player, true)
        }
    }

    override fun onRunEnded(run: GuardianRun) {
        endCutscene(run)
        clearGround(run.fight)
    }

    // The fight ---------------------------------------------------------------------------------

    override fun onWaveTick(run: GuardianRun) {
        val fight = run.fight
        if (run.dead) {
            return
        }
        val now = mapClock.cycle
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        tickGround(run, fight, inside, now)
        if (inside.isEmpty()) {
            fight.target = null
            return
        }
        val target = pickTarget(fight, inside)
        fight.target = target
        when (fight.phase) {
            GuardianPhase.Waiting,
            GuardianPhase.Awakening -> {}
            GuardianPhase.One -> phaseOne(run, fight, target, now)
            GuardianPhase.Two -> phaseTwo(run, fight, target, inside, now)
            GuardianPhase.Lightning -> lightning(run, fight, inside, now)
            GuardianPhase.Three -> phaseThree(run, fight, target, now)
            GuardianPhase.Four -> phaseFour(run, fight, target, inside, now)
        }
    }

    private fun pickTarget(fight: GuardianFight, inside: List<Player>): Player {
        val current = fight.target
        if (current != null && current in inside) {
            return current
        }
        val from = fight.dusk ?: fight.dawn
        return if (from == null) inside.first() else inside.minBy { from.distanceTo(it) }
    }

    private fun phaseOne(run: GuardianRun, fight: GuardianFight, target: Player, now: Int) {
        val dusk = fight.dusk ?: return
        val dawn = fight.dawn ?: return
        defensiveDusk(run, fight, dusk, target, now)
        dawnTurn(run, fight, dawn, target, now)
    }

    /** Dusk behind his wing: he follows slowly and swipes at whoever stands next to him. */
    private fun defensiveDusk(
        run: GuardianRun,
        fight: GuardianFight,
        dusk: Npc,
        target: Player,
        now: Int,
    ) {
        val next =
            instances.playersIn(run.instance).firstOrNull {
                it.isValidTarget() && dusk.distanceTo(it) == 1
            }
        if (next == null) {
            fight.walkDest = approach(dusk, target, 1, fight.walkDest)
            return
        }
        stop(dusk, fight)
        if (now >= fight.duskAttackAt) {
            dusk.facePlayer(next)
            attacks.attack(dusk, next, DUSK_SLASH_DEFENSIVE, onImpact = meleeThroughPrayer)
            fight.duskAttackAt = now + ATTACK_RATE
        }
    }

    /** Dawn's turn in phases 1 and 3: stones, a kick, or every few attacks her stone ball. */
    private fun dawnTurn(
        run: GuardianRun,
        fight: GuardianFight,
        dawn: Npc,
        target: Player,
        now: Int,
    ) {
        val gap = dawn.distanceTo(target)
        if (gap > DAWN_RANGE) {
            fight.dawnWalkDest = approach(dawn, target, DAWN_RANGE, fight.dawnWalkDest)
        } else if (fight.dawnWalkDest != null) {
            dawn.abortRoute()
            fight.dawnWalkDest = null
        }
        if (now < fight.dawnAttackAt || gap > DAWN_RANGE) {
            return
        }
        dawn.facePlayer(target)
        fight.dawnAttacks++
        when {
            fight.dawnAttacks % STONE_BALL_EVERY == 0 -> stoneBall(run, fight, dawn, target, now)
            gap <= 1 && random.of(2) == 0 -> attacks.attack(dawn, target, DAWN_KICK)
            else -> attacks.attack(dawn, target, DAWN_STONES)
        }
        fight.dawnAttackAt = now + ATTACK_RATE
    }

    /**
     * Dawn's stone ball lands on a tile round [target]: whoever is within a tile of it is encased
     * (stunned) and hurt.
     */
    private fun stoneBall(
        run: GuardianRun,
        fight: GuardianFight,
        dawn: Npc,
        target: Player,
        now: Int,
    ) {
        dawn.anim(guardian_seqs.dawn_attack_stun)
        val tile = target.coords.translate(random.of(-1..1), random.of(-1..1))
        val flight =
            maxOf(
                1,
                worldRepo
                    .projAnim(dawn, tile, guardian_spotanims.stone_ball, projanims.magic_spell)
                    .durations
                    .serverDelay,
            )
        fight.debris += GuardianDebris(tile, now + flight - 1, ball = true)
    }

    private fun phaseTwo(
        run: GuardianRun,
        fight: GuardianFight,
        target: Player,
        inside: List<Player>,
        now: Int,
    ) {
        val dusk = fight.dusk ?: return
        if (now >= fight.debrisAt) {
            dropDebris(run, fight, inside, now)
            fight.debrisAt = now + DEBRIS_RATE
        }
        if (fight.blastAt > 0) {
            if (now >= fight.blastAt) {
                blast(run, fight, dusk, inside)
                fight.blastAt = 0
                fight.duskAttackAt = now + ATTACK_RATE
            }
            return
        }
        meleeDusk(run, fight, dusk, target, inside, now, enraged = false)
    }

    /**
     * Dusk out in the open (phases 2 and 4, [enraged] in 4): he walks up to [target] and swipes,
     * tramples whoever is under him, and in phase 2 now and then charges his blast.
     */
    private fun meleeDusk(
        run: GuardianRun,
        fight: GuardianFight,
        dusk: Npc,
        target: Player,
        inside: List<Player>,
        now: Int,
        enraged: Boolean,
    ) {
        val under = inside.firstOrNull { dusk.distanceTo(it) == 0 }
        if (now < fight.duskAttackAt) {
            if (dusk.distanceTo(target) > 1 && fight.style != DuskStyle.Ranged) {
                fight.walkDest = approach(dusk, target, 1, fight.walkDest)
            }
            return
        }
        if (under != null) {
            trample(dusk, under)
            fight.duskAttackAt = now + ATTACK_RATE
            return
        }
        if (enraged) {
            enragedAttack(run, fight, dusk, target, now)
            return
        }
        if (dusk.distanceTo(target) > 1) {
            fight.walkDest = approach(dusk, target, 1, fight.walkDest)
            return
        }
        stop(dusk, fight)
        fight.duskAttacks++
        // Wiki: one attack after Dawn flies off, then the blast; again every few attacks.
        if (fight.duskAttacks == 2 || fight.duskAttacks % BLAST_EVERY == 2) {
            dusk.anim(guardian_seqs.dusk_attack_special)
            fight.blastAt = now + BLAST_CHARGE_TICKS
            return
        }
        dusk.facePlayer(target)
        attacks.attack(dusk, target, DUSK_SLASH, onImpact = meleeThroughPrayer)
        fight.duskAttackAt = now + ATTACK_RATE
    }

    /** Whoever stands under Dusk in phases 2 and 4 is trampled (wiki: 30-40). */
    private fun trample(dusk: Npc, player: Player) {
        dusk.anim(guardian_seqs.dusk_attack_sweep)
        hurt(dusk, player, random.of(TRAMPLE_MIN..TRAMPLE_MAX))
        player.mes(TRAMPLE_MESSAGE)
    }

    /** Dusk's blast: everyone next to him is hurt, knocked back and stunned. */
    private fun blast(run: GuardianRun, fight: GuardianFight, dusk: Npc, inside: List<Player>) {
        dusk.spotanim(guardian_spotanims.blast)
        for (player in inside.filter { dusk.distanceTo(it) <= 1 }) {
            hurt(dusk, player, random.of(BLAST_MIN..BLAST_MAX))
            knockBack(dusk, player)
            stun(player, BLAST_STUN_TICKS)
            player.mes(BLAST_MESSAGE)
        }
    }

    /** Pushes [player] [KNOCKBACK_TILES] away from [npc]'s middle, as far as the floor allows. */
    private fun knockBack(npc: Npc, player: Player) {
        val half = npc.size / 2
        val dx = Integer.signum(player.coords.x - (npc.coords.x + half))
        val dz = Integer.signum(player.coords.z - (npc.coords.z + half))
        var end = player.coords
        for (step in 1..KNOCKBACK_TILES) {
            val next = player.coords.translate(dx * step, dz * step)
            if (!isFloor(next)) {
                break
            }
            end = next
        }
        player.anim(guardian_seqs.knocked_back)
        if (end != player.coords) {
            PathingEntityCommon.exactMove(
                player,
                player.coords,
                end,
                0,
                KNOCKBACK_CYCLES,
                0,
                collision,
            )
        }
    }

    /** Rocks fall: one over each player and the rest at random on the floor (wiki: 9-10). */
    private fun dropDebris(run: GuardianRun, fight: GuardianFight, inside: List<Player>, now: Int) {
        val tiles = LinkedHashSet<CoordGrid>()
        inside.forEach { tiles += it.coords }
        var tries = 0
        while (tiles.size < DEBRIS_COUNT && tries++ < DEBRIS_COUNT * 4) {
            randomFloor(run)?.let { tiles += it }
        }
        for (tile in tiles) {
            val fall = DEBRIS_FALL_TICKS + random.of(0..DEBRIS_FALL_SPREAD)
            worldRepo.spotanimMap(guardian_spotanims.debris_shadow, tile)
            worldRepo.spotanimMap(guardian_spotanims.debris, tile, delay = (fall - 1) * CYCLES)
            worldRepo.soundArea(
                tile,
                BossSynths.guardians_rockfall,
                delay = (fall - 1) * CYCLES,
                radius = 4,
            )
            fight.debris += GuardianDebris(tile, now + fall)
        }
    }

    private fun lightning(run: GuardianRun, fight: GuardianFight, inside: List<Player>, now: Int) {
        if (now >= fight.lightningEndsAt) {
            startPhaseThree(run, fight, now)
            return
        }
        if (now >= fight.nextVortexAt) {
            fight.nextVortexAt = now + VORTEX_RATE
            val tiles = ArrayList<CoordGrid>()
            if (fight.vortices.isEmpty()) {
                // Wiki: one always comes down where each player stands as it begins.
                inside.forEach { tiles += it.coords }
            }
            repeat(VORTICES_PER_WAVE) { randomFloor(run)?.let { tiles += it } }
            for ((index, tile) in tiles.withIndex()) {
                if (fight.vortices.any { it.tile == tile }) {
                    continue
                }
                val spot =
                    if (index % 2 == 0) guardian_spotanims.dawn_lightning
                    else guardian_spotanims.dusk_lightning
                worldRepo.spotanimMap(spot, tile)
                fight.vortices += GuardianVortex(tile, now + VORTEX_WARNING)
            }
        }
    }

    private fun phaseThree(run: GuardianRun, fight: GuardianFight, target: Player, now: Int) {
        val dusk = fight.dusk ?: return
        val dawn = fight.dawn ?: return
        if (now >= fight.spheresAt) {
            sendSpheres(run, fight, dawn, now)
            fight.spheresAt = now + SPHERE_RATE
        }
        defensiveDusk(run, fight, dusk, target, now)
        dawnTurn(run, fight, dawn, target, now)
    }

    private fun phaseFour(
        run: GuardianRun,
        fight: GuardianFight,
        target: Player,
        inside: List<Player>,
        now: Int,
    ) {
        val dusk = fight.dusk ?: return
        val prison = fight.prison
        if (prison != null) {
            if (now >= prison.endsAt) {
                closePrison(run, fight, dusk, prison)
            }
            return
        }
        if (now >= fight.prisonAt) {
            imprison(run, fight, dusk, inside, now, first = false)
            return
        }
        meleeDusk(run, fight, dusk, target, inside, now, enraged = true)
    }

    /**
     * Dusk with Dawn's essence attacks with [GuardianFight.style]: the wiki's rule is a 1/3 chance
     * to switch after an attack the player prayed against, 1/6 after one they did not, and the
     * first attack is twice as likely to be the one their prayer does not cover.
     */
    private fun enragedAttack(
        run: GuardianRun,
        fight: GuardianFight,
        dusk: Npc,
        target: Player,
        now: Int,
    ) {
        val style = fight.style ?: firstStyle(target).also { fight.style = it }
        if (style == DuskStyle.Melee && dusk.distanceTo(target) > 1) {
            fight.walkDest = approach(dusk, target, 1, fight.walkDest)
            return
        }
        stop(dusk, fight)
        dusk.facePlayer(target)
        val prayed =
            when (style) {
                DuskStyle.Melee -> protects(target, varbits.protect_from_melee)
                DuskStyle.Ranged -> protects(target, varbits.protect_from_missiles)
            }
        when (style) {
            DuskStyle.Melee ->
                attacks.attack(dusk, target, DUSK_ENRAGED_SLASH, onImpact = meleeThroughPrayer)
            DuskStyle.Ranged -> enragedStones(dusk, target)
        }
        val switchOdds = if (prayed) 3 else 6
        if (random.of(switchOdds) == 0) {
            fight.style = if (style == DuskStyle.Melee) DuskStyle.Ranged else DuskStyle.Melee
        }
        fight.duskAttackAt = now + ATTACK_RATE
    }

    private fun firstStyle(target: Player): DuskStyle {
        val prayingMelee = protects(target, varbits.protect_from_melee)
        val prayingRanged = protects(target, varbits.protect_from_missiles)
        val bypass =
            when {
                prayingMelee -> DuskStyle.Ranged
                prayingRanged -> DuskStyle.Melee
                else -> return if (random.of(2) == 0) DuskStyle.Melee else DuskStyle.Ranged
            }
        val other = if (bypass == DuskStyle.Melee) DuskStyle.Ranged else DuskStyle.Melee
        return if (random.of(3) < 2) bypass else other
    }

    /**
     * Dawn's two stones from Dusk (wiki): the first, if it is accurate, hits for 60% of his ranged
     * max hit, halved if prayed against; the second rolls up to that and then rolls again up to
     * what it rolled.
     */
    private fun enragedStones(dusk: Npc, target: Player) {
        attacks.attack(
            dusk,
            target,
            DUSK_STONE_FIRST,
            onImpact = { player, hit ->
                if (protects(player, varbits.protect_from_missiles)) hit.damage /= 2
            },
        )
        attacks.attack(
            dusk,
            target,
            DUSK_STONE_SECOND,
            playAnim = false,
            onImpact = { player, hit ->
                hit.damage = random.of(0..hit.damage)
                if (protects(player, varbits.protect_from_missiles)) hit.damage /= 2
            },
        )
    }

    /**
     * Dusk drags a player to a random spot and rings them with flames, one missing. If they are
     * still within the ring and not on the gap after [PRISON_TICKS], they burn and he heals.
     */
    protected fun imprison(
        run: GuardianRun,
        fight: GuardianFight,
        dusk: Npc,
        inside: List<Player>,
        now: Int,
        first: Boolean,
    ) {
        val player = inside[random.of(inside.size)]
        val centre = prisonSpot(run, dusk) ?: return
        dusk.anim(guardian_seqs.dusk_enrage_attack_special)
        stop(dusk, fight)
        PathingEntityCommon.telejump(player, collision, centre)
        val ring = ringTiles(centre)
        val gap = ring[random.of(ring.size)]
        for (tile in ring) {
            if (tile != gap) {
                worldRepo.spotanimMap(guardian_spotanims.prison_flame, tile)
            }
        }
        player.mes(PRISON_MESSAGE)
        fight.prison = GuardianPrison(player, centre, gap, now + PRISON_TICKS, first)
        fight.duskShielded = first
    }

    private fun closePrison(
        run: GuardianRun,
        fight: GuardianFight,
        dusk: Npc,
        prison: GuardianPrison,
    ) {
        fight.prison = null
        fight.duskShielded = false
        fight.prisonAt = mapClock.cycle + PRISON_RATE
        fight.duskAttackAt = mapClock.cycle + 2
        val player = prison.player
        if (!player.isValidTarget() || player !in instances.playersIn(run.instance)) {
            return
        }
        val inside =
            abs(player.coords.x - prison.centre.x) <= 1 &&
                abs(player.coords.z - prison.centre.z) <= 1 &&
                player.coords != prison.gap
        if (!inside) {
            return
        }
        val dealt = hurt(dusk, player, random.of(PRISON_MIN..PRISON_MAX))
        if (dealt > 0) {
            dusk.healHitpoints(dealt)
        }
        player.mes(PRISON_BURN_MESSAGE)
    }

    /** A floor tile with the 3x3 round it all floor, away from Dusk. */
    private fun prisonSpot(run: GuardianRun, dusk: Npc): CoordGrid? {
        repeat(PRISON_TRIES) {
            val x = GuardianArena.FLOOR_X.first + 1 + random.of(GuardianArena.FLOOR_X.count() - 2)
            val z = GuardianArena.FLOOR_Z.first + 1 + random.of(GuardianArena.FLOOR_Z.count() - 2)
            val tile = run.instance.region.normal[CoordGrid(x, z, 0)]
            if (dusk.distanceTo(tile) > 1 && ringTiles(tile).all(::isFloor) && isFloor(tile)) {
                return tile
            }
        }
        return null
    }

    // Damage on them ----------------------------------------------------------------------------

    /**
     * What a hit of [damage] landing on [npc] really does: nothing while it hides or flies; Dawn's
     * first phase stops at half her hitpoints; and the hit that takes either to 55% moves the fight
     * on.
     */
    open fun landing(npc: Npc, damage: Int): Int {
        val run = runOf(npc) ?: return damage
        val fight = run.fight
        val now = mapClock.cycle
        if (npc === fight.dusk) {
            return when (fight.phase) {
                GuardianPhase.Two -> {
                    val left = npc.hitpoints - damage
                    if (left <= npc.baseHitpointsLvl * TRANSITION_PERCENT / 100) {
                        startLightning(run, fight, now)
                    }
                    minOf(damage, maxOf(0, npc.hitpoints - 1))
                }
                GuardianPhase.Four -> if (fight.duskShielded) 0 else damage
                else -> 0
            }
        }
        if (npc === fight.dawn) {
            return when (fight.phase) {
                GuardianPhase.One -> {
                    val half = npc.baseHitpointsLvl / 2
                    val capped = minOf(damage, maxOf(0, npc.hitpoints - half))
                    val left = npc.hitpoints - capped
                    if (left <= npc.baseHitpointsLvl * TRANSITION_PERCENT / 100) {
                        startPhaseTwo(run, fight, now, left)
                    }
                    capped
                }
                GuardianPhase.Three -> damage
                else -> 0
            }
        }
        return damage
    }

    /** Whether [npc] is Dusk out in the open, where only melee hurts him. */
    fun meleeOnly(npc: Npc): Boolean {
        val fight = runOf(npc)?.fight ?: return false
        return npc === fight.dusk &&
            (fight.phase == GuardianPhase.Two || fight.phase == GuardianPhase.Four)
    }

    /** Dawn flies off; Dusk lowers his wing. */
    private fun startPhaseTwo(run: GuardianRun, fight: GuardianFight, now: Int, dawnLeft: Int) {
        if (fight.phase != GuardianPhase.One) {
            return
        }
        val dawn = fight.dawn ?: return
        val dusk = fight.dusk ?: return
        enterPhase(fight, GuardianPhase.Two, now)
        fight.dawnHitpoints = maxOf(dawnLeft, 1)
        dawn.abortRoute()
        dawn.anim(guardian_seqs.dawn_fly_up)
        dawn.transmog(npcTypes[guardian_npcs.dawn_leaving], Int.MAX_VALUE)
        dawn.say(DAWN_LEAVES)
        // She is gone once her flight up has played.
        fight.dawn = null
        fight.leaving = dawn
        fight.leavingGoneAt = now + DAWN_FLY_UP_TICKS
        dusk.anim(guardian_seqs.dusk_retract_wing)
        dusk.transmog(npcTypes[guardian_npcs.dusk_attacking], Int.MAX_VALUE)
        fight.duskAttackAt = now + PHASE_PAUSE
        fight.debrisAt = now + PHASE_PAUSE + DEBRIS_RATE / 2
    }

    /** Dusk flies west and Dawn comes back east; the lightning comes down. */
    private fun startLightning(run: GuardianRun, fight: GuardianFight, now: Int) {
        if (fight.phase != GuardianPhase.Two) {
            return
        }
        val dusk = fight.dusk ?: return
        enterPhase(fight, GuardianPhase.Lightning, now)
        fight.blastAt = 0
        stop(dusk, fight)
        dusk.anim(guardian_seqs.dusk_fall_down)
        dusk.transmog(npcTypes[guardian_npcs.dusk_defensive_3], Int.MAX_VALUE)
        PathingEntityCommon.telejump(
            dusk,
            collision,
            run.instance.region.normal[GuardianArena.duskLightning],
        )
        val dawn = spawn(run, guardian_npcs.dawn_3, GuardianArena.dawnLightning)
        dawn.hitpoints = fight.dawnHitpoints
        dawn.anim(guardian_seqs.dawn_fly_down)
        fight.dawn = dawn
        fight.lightningEndsAt = now + LIGHTNING_TICKS
        fight.nextVortexAt = now + 1
        for (player in instances.playersIn(run.instance)) {
            player.mes(LIGHTNING_MESSAGE)
        }
    }

    private fun startPhaseThree(run: GuardianRun, fight: GuardianFight, now: Int) {
        enterPhase(fight, GuardianPhase.Three, now)
        fight.vortices.clear()
        fight.spheresAt = now + 1
        fight.duskAttackAt = now + ATTACK_RATE
        fight.dawnAttackAt = now + ATTACK_RATE
    }

    /**
     * Dawn has died (her death script calls this): Dusk takes her essence, grows and fights on in
     * the middle of the roof, starting with a prison he cannot be hurt during.
     */
    open fun dawnDied(npc: Npc) {
        val run = runOf(npc) ?: return
        val fight = run.fight
        if (npc !== fight.dawn) {
            return
        }
        fight.dawn = null
        val old = fight.dusk ?: return
        val now = mapClock.cycle
        clearSpheres(fight)
        val hitpoints = maxOf(old.hitpoints, 1)
        npcRepo.del(old, Int.MAX_VALUE)
        val dusk = spawn(run, guardian_npcs.dusk_enraged, GuardianArena.middle)
        dusk.hitpoints = hitpoints
        dusk.anim(guardian_seqs.dusk_enrage)
        fight.dusk = dusk
        enterPhase(fight, GuardianPhase.Four, now)
        fight.style = null
        fight.duskAttackAt = now + PHASE_PAUSE
        for (player in instances.playersIn(run.instance)) {
            player.mes(ESSENCE_MESSAGE)
        }
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (inside.isNotEmpty()) {
            imprison(run, fight, dusk, inside, now, first = true)
        } else {
            fight.prisonAt = now + PRISON_RATE
        }
    }

    /** Dusk has died (his death script, which then drops his table: that publishes the kill). */
    fun duskDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        if (run.fight.dusk !== npc || run.dead) {
            return null
        }
        run.dead = true
        run.dropAt = npc.coords.translate(npc.size / 2, npc.size / 2)
        for (player in instances.playersIn(run.instance)) {
            val kills = player.vars[guardian_varps.total_kills] + 1
            VarPlayerIntMapSetter.set(player, guardian_varps.total_kills, kills)
        }
        win(run)
        return run.dropAt
    }

    // The energy spheres --------------------------------------------------------------------------

    private fun sendSpheres(run: GuardianRun, fight: GuardianFight, dawn: Npc, now: Int) {
        dawn.anim(guardian_seqs.dawn_attack_special)
        val type = locTypes[guardian_locs.sphere_small]
        repeat(SPHERES) {
            val tile = randomFloor(run) ?: return@repeat
            if (fight.spheres.any { it.loc.coords == tile }) {
                return@repeat
            }
            val loc =
                locRepo.add(
                    tile,
                    type,
                    SPHERE_LIFETIME,
                    LocAngle.West,
                    LocShape.CentrepieceStraight,
                )
            fight.spheres += GuardianSphere(loc, 0, now + SPHERE_GROW_TICKS)
        }
    }

    /** [player] absorbs the sphere on [tile]. */
    fun absorb(player: Player, tile: CoordGrid): Boolean {
        val run = runOf(player) ?: return false
        val sphere = run.fight.spheres.firstOrNull { it.loc.coords == tile } ?: return false
        run.fight.spheres -= sphere
        locRepo.del(sphere.loc, Int.MAX_VALUE)
        worldRepo.spotanimMap(guardian_spotanims.sphere_impact, tile)
        player.mes(ABSORB_MESSAGE)
        return true
    }

    private fun tickSpheres(run: GuardianRun, fight: GuardianFight, now: Int) {
        val dawn = fight.dawn
        for (sphere in fight.spheres.toList()) {
            if (now < sphere.growsAt) {
                continue
            }
            locRepo.del(sphere.loc, Int.MAX_VALUE)
            if (sphere.stage < 2) {
                sphere.stage++
                val type =
                    if (sphere.stage == 1) guardian_locs.sphere_medium
                    else guardian_locs.sphere_large
                sphere.loc =
                    locRepo.add(
                        sphere.loc.coords,
                        locTypes[type],
                        SPHERE_LIFETIME,
                        LocAngle.West,
                        LocShape.CentrepieceStraight,
                    )
                sphere.growsAt = now + SPHERE_GROW_TICKS
                continue
            }
            // Fully grown and nobody took it: it flies to Dawn and heals her.
            fight.spheres -= sphere
            if (dawn != null && dawn.isSlotAssigned) {
                worldRepo.spotanimMap(guardian_spotanims.sphere_large, sphere.loc.coords)
                val flight = 1 + dawn.distanceTo(sphere.loc.coords) / SPHERE_TILES_PER_TICK
                fight.sphereFlights += GuardianSphereFlight(now + flight)
            }
        }
        if (fight.sphereFlights.isNotEmpty()) {
            val landed = fight.sphereFlights.filter { now >= it.landsAt }
            fight.sphereFlights.removeAll(landed.toSet())
            if (dawn != null && dawn.isSlotAssigned && fight.phase == GuardianPhase.Three) {
                repeat(landed.size) {
                    dawn.spotanim(guardian_spotanims.sphere_impact)
                    dawn.healHitpoints(SPHERE_HEAL)
                }
            }
        }
    }

    private fun clearSpheres(fight: GuardianFight) {
        for (sphere in fight.spheres) {
            locRepo.del(sphere.loc, Int.MAX_VALUE)
        }
        fight.spheres.clear()
        fight.sphereFlights.clear()
    }

    // The ground --------------------------------------------------------------------------------

    private fun tickGround(run: GuardianRun, fight: GuardianFight, inside: List<Player>, now: Int) {
        val leaving = fight.leaving
        if (leaving != null && now >= fight.leavingGoneAt) {
            fight.leaving = null
            if (leaving.isSlotAssigned) {
                npcRepo.del(leaving, Int.MAX_VALUE)
            }
        }
        tickVortices(run, fight, inside, now)
        landDebris(run, fight, inside, now)
        tickSpheres(run, fight, now)
    }

    private fun tickVortices(
        run: GuardianRun,
        fight: GuardianFight,
        inside: List<Player>,
        now: Int,
    ) {
        if (fight.vortices.isEmpty() || fight.phase != GuardianPhase.Lightning) {
            return
        }
        val source = fight.dusk ?: fight.dawn ?: return
        val live = fight.vortices.filter { now >= it.startsAt }
        for (player in inside) {
            if (live.any { near(it.tile, player.coords) }) {
                hurt(source, player, random.of(VORTEX_MIN..VORTEX_MAX))
            }
        }
    }

    private fun landDebris(run: GuardianRun, fight: GuardianFight, inside: List<Player>, now: Int) {
        if (fight.debris.isEmpty()) {
            return
        }
        val due = fight.debris.filter { now >= it.landsAt }
        fight.debris.removeAll(due.toSet())
        val source = fight.dusk ?: fight.dawn ?: return
        for (rock in due) {
            for (player in inside.filter { near(rock.tile, it.coords) }) {
                if (rock.ball) {
                    hurt(source, player, random.of(0..STONE_BALL_MAX))
                    stun(player, STONE_BALL_STUN_TICKS)
                    player.mes(ENCASED_MESSAGE)
                } else {
                    hurt(source, player, random.of(0..DEBRIS_MAX))
                    stun(player, DEBRIS_STUN_TICKS)
                    player.mes(KNOCKED_OUT_MESSAGE)
                }
            }
        }
    }

    protected fun clearGround(fight: GuardianFight) {
        fight.debris.clear()
        fight.vortices.clear()
        fight.prison = null
        clearSpheres(fight)
    }

    // Helpers -------------------------------------------------------------------------------------

    /**
     * Walks [npc] towards [target] until it is within [range] of them, aiming at a spot beside them
     * rather than on top of them. Returns where it is walking to.
     */
    protected fun approach(npc: Npc, target: Player, range: Int, current: CoordGrid?): CoordGrid? {
        if (npc.distanceTo(target) <= range) {
            return current
        }
        val dest = besideSpot(npc, target) ?: return current
        if (current != dest || !npc.hasMovedPreviousCycle) {
            npc.walk(dest)
        }
        return dest
    }

    private fun stop(npc: Npc, fight: GuardianFight) {
        if (fight.walkDest != null) {
            npc.abortRoute()
            fight.walkDest = null
        }
    }

    /** The nearest spot for [npc]'s south-west tile from which it touches [target]'s tile. */
    private fun besideSpot(npc: Npc, target: Player): CoordGrid? {
        val size = npc.size
        val t = target.coords
        var best: CoordGrid? = null
        var bestGap = Int.MAX_VALUE
        for (x in t.x - size..t.x + 1) {
            for (z in t.z - size..t.z + 1) {
                val inX = t.x in x until x + size
                val inZ = t.z in z until z + size
                if (inX && inZ) {
                    continue
                }
                val touchesX = t.x >= x - 1 && t.x <= x + size
                val touchesZ = t.z >= z - 1 && t.z <= z + size
                if (!touchesX || !touchesZ) {
                    continue
                }
                val spot = CoordGrid(x, z, t.level)
                if (!standable(spot, size)) {
                    continue
                }
                val gap = abs(spot.x - npc.coords.x) + abs(spot.z - npc.coords.z)
                if (gap < bestGap) {
                    bestGap = gap
                    best = spot
                }
            }
        }
        return best
    }

    private fun standable(spot: CoordGrid, size: Int): Boolean {
        for (z in 0 until size) {
            for (x in 0 until size) {
                if ((collision[spot.x + x, spot.z + z, spot.level] and WALK_BLOCKED) != 0) {
                    return false
                }
            }
        }
        return true
    }

    protected fun isFloor(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and WALK_BLOCKED) == 0

    /** A random tile of the roof's floor, inside [run]'s copy. */
    protected fun randomFloor(run: GuardianRun): CoordGrid? {
        repeat(RANDOM_TILE_TRIES) {
            val x = GuardianArena.FLOOR_X.first + random.of(GuardianArena.FLOOR_X.count())
            val z = GuardianArena.FLOOR_Z.first + random.of(GuardianArena.FLOOR_Z.count())
            val tile = run.instance.region.normal[CoordGrid(x, z, 0)]
            if (isFloor(tile)) {
                return tile
            }
        }
        return null
    }

    protected fun protects(player: Player, prayer: org.rsmod.game.type.varbit.VarBitType): Boolean =
        player.vars[prayer] == 1

    /** Dusk's swipes go through Protect from Melee, which only takes 80% off (wiki). */
    protected val meleeThroughPrayer = NpcImpactListener { player, hit ->
        if (protects(player, varbits.protect_from_melee)) {
            hit.damage = hit.damage * MELEE_PRAYER_LEFT / 100
        }
    }

    /**
     * Hits [player] for [damage] that no prayer protects against, a tick from now, from [npc],
     * after the combat mastery that lowers damage taken, and no more than they have.
     */
    protected fun hurt(npc: Npc, player: Player, damage: Int): Int {
        if (damage <= 0 || !player.isValidTarget()) {
            return 0
        }
        val dealt = minOf(masteries.reduceDamageTaken(player, damage), player.hitpoints)
        player.queueImpactHit(npc, 1, HitType.Typeless, dealt)
        return dealt
    }

    protected fun stun(player: Player, ticks: Int) {
        player.freeze(ticks)
        player.actionDelay = maxOf(player.actionDelay, mapClock.cycle + ticks)
        player.spotanim(guardian_spotanims.stunned)
        player.soundSynth(BossSynths.guardians_stun)
    }

    companion object {
        /** Wiki: both attack every 6 ticks. */
        const val ATTACK_RATE = 6
        const val FIRST_ATTACK_DELAY = 4

        /** Ticks between a phase change and the next attack (a guess). */
        const val PHASE_PAUSE = 4

        /** How long Dawn's flight up shows before she is gone (a guess). */
        const val DAWN_FLY_UP_TICKS = 3

        /** The cutscene's length (a guess). */
        const val CUTSCENE_TICKS = 6
        const val CAMERA_HEIGHT = 900
        const val CAMERA_LOOK_HEIGHT = 300
        const val CAMERA_RATE = 4
        const val CAMERA_RATE2 = 10

        /** The share of their hitpoints at which Dawn flies off and Dusk flies west (wiki: 55%). */
        const val TRANSITION_PERCENT = 55

        /** How close Dawn stays to her target (a guess). */
        const val DAWN_RANGE = 4

        /** Every this many of Dawn's attacks is her stone ball (a guess). */
        const val STONE_BALL_EVERY = 4
        const val STONE_BALL_MAX = 15
        const val STONE_BALL_STUN_TICKS = 8

        /** Dusk's blast: one attack after Dawn leaves, then every this many (a guess). */
        const val BLAST_EVERY = 5
        const val BLAST_CHARGE_TICKS = 3
        const val BLAST_MIN = 25
        const val BLAST_MAX = 33
        const val BLAST_STUN_TICKS = 3
        const val KNOCKBACK_TILES = 3
        const val KNOCKBACK_CYCLES = 30

        const val TRAMPLE_MIN = 30
        const val TRAMPLE_MAX = 40

        /** Dawn's rocks in phase 2 (wiki: 9-10 rocks at 3-4 speeds; the rate is a guess). */
        const val DEBRIS_RATE = 12
        const val DEBRIS_COUNT = 10
        const val DEBRIS_FALL_TICKS = 3
        const val DEBRIS_FALL_SPREAD = 2
        const val DEBRIS_MAX = 22
        const val DEBRIS_STUN_TICKS = 4

        /** The lightning (wiki: 5-10 a tick within a tile; the counts and timings are guesses). */
        const val LIGHTNING_TICKS = 14
        const val VORTEX_RATE = 3
        const val VORTICES_PER_WAVE = 4
        const val VORTEX_WARNING = 2
        const val VORTEX_MIN = 5
        const val VORTEX_MAX = 10

        /** Dawn's energy spheres (wiki: three, 90 each; the timings are guesses). */
        const val SPHERES = 3
        const val SPHERE_RATE = 40
        const val SPHERE_GROW_TICKS = 6
        const val SPHERE_LIFETIME = 60
        const val SPHERE_HEAL = 90
        const val SPHERE_TILES_PER_TICK = 4

        /** Dusk's prison (wiki: 5 ticks, up to 65; the rate is a guess). */
        const val PRISON_TICKS = 5
        const val PRISON_RATE = 30
        const val PRISON_MIN = 40
        const val PRISON_MAX = 65
        const val PRISON_TRIES = 20

        /** What Protect from Melee leaves of Dusk's swipes (wiki: it takes 80% off). */
        const val MELEE_PRAYER_LEFT = 20

        private const val CYCLES = 30
        private const val RANDOM_TILE_TRIES = 12
        private const val WALK_BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        const val ENTER_MESSAGE =
            "You step out onto the roof. The Cloister Bell hangs at its northern end."
        const val BUSY_MESSAGE = "Concentrate on your fight!"
        const val AWAKEN_MESSAGE = "<col=ef1020>The bell tolls, and the statues stir...</col>"
        const val DAWN_LEAVES = "Dusk, finish them!"
        const val LIGHTNING_MESSAGE = "<col=ef1020>The Guardians call down the lightning!</col>"
        const val ESSENCE_MESSAGE = "<col=ef1020>Dusk absorbs Dawn's essence!</col>"
        const val PRISON_MESSAGE = "<col=ef1020>Dusk traps you in a prison of flames!</col>"
        const val PRISON_BURN_MESSAGE = "The flames burn you, and Dusk feeds on your pain."
        const val ABSORB_MESSAGE = "You absorb the energy sphere."
        const val TRAMPLE_MESSAGE = "Dusk tramples you!"
        const val BLAST_MESSAGE = "Dusk's blast throws you back!"
        const val ENCASED_MESSAGE = "You have been encased in stone!"
        const val KNOCKED_OUT_MESSAGE = "You have been knocked out!"
        const val IMMUNE_MESSAGE = "Dusk's stone armour absorbs all magic and ranged based attacks."

        /** The south-west tiles' ring of 8 round [centre]. */
        fun ringTiles(centre: CoordGrid): List<CoordGrid> {
            val tiles = ArrayList<CoordGrid>(8)
            for (dz in -1..1) for (dx in -1..1) if (dx != 0 || dz != 0)
                tiles += centre.translate(dx, dz)
            return tiles
        }

        /** Whether [b] is on [a] or one of the 8 tiles round it. */
        fun near(a: CoordGrid, b: CoordGrid): Boolean =
            a.level == b.level && abs(a.x - b.x) <= 1 && abs(a.z - b.z) <= 1

        val DAWN_STONES =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = guardian_seqs.dawn_attack_ranged,
                projectile = guardian_spotanims.ranged,
                projanim = projanims.magic_spell,
                maxHit = 9,
                extraHits = 1,
            )

        val DAWN_KICK =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = guardian_seqs.dawn_attack_slash,
                meleeType = MeleeAttackType.Slash,
                maxHit = 15,
            )

        val DUSK_SLASH_DEFENSIVE =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = guardian_seqs.dusk_attack_slash_defensive,
                meleeType = MeleeAttackType.Slash,
                maxHit = 15,
                typeless = true,
            )

        val DUSK_SLASH = DUSK_SLASH_DEFENSIVE.copy(anim = guardian_seqs.dusk_attack_slash)

        val DUSK_ENRAGED_SLASH =
            DUSK_SLASH_DEFENSIVE.copy(anim = guardian_seqs.dusk_enrage_attack_slash, maxHit = 26)

        val DUSK_STONE_FIRST =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = guardian_seqs.dusk_enrage_attack_ranged,
                projectile = guardian_spotanims.ranged,
                projanim = projanims.magic_spell,
                minHit = 15,
                maxHit = 15,
                typeless = true,
            )

        val DUSK_STONE_SECOND = DUSK_STONE_FIRST.copy(minHit = 0, minHitDelay = 2)
    }
}
