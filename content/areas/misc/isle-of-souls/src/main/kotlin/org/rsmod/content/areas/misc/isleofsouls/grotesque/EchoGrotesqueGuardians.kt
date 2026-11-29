package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropRoller
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBossKilled
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBosses
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/** The Echo's roof: the same copy of the roof as the Guardians', but a roof of its own. */
object EchoGuardianInstance {
    const val NAME = "grotesque_guardians_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = GuardianArena.template,
            entry = GuardianArena.start,
            exit = GuardianArena.exit,
        )
}

/**
 * The Echo's looks. There is no spare npc type for it (the cache has a type per phase of the
 * Guardians and no copies), so each npc is the normal type given the echo's own model from Raging
 * Echoes (still in the cache, found with `tools/echo/echo_models.py`) through its body
 * customisation, a name and a combat level of its own. The wiki's ids for them are "override7888",
 * "override7852" and "override7882": Jagex did the same.
 */
object EchoGuardianLook {
    const val NAME = "Grotesque Guardians (Echo)"

    /** Dusk (Echo): Dusk's last, empowered form (6x6) with the cyan echo Dusk model. */
    const val DUSK_NAME = "Dusk (Echo)"
    const val DUSK_LEVEL = 656
    const val DUSK_HITPOINTS = 1080
    const val DUSK_MODEL = 55708

    const val DAWN_NAME = "Dawn (Echo)"
    const val DAWN_LEVEL = 228
    const val DAWN_MODEL = 55707

    /** Definitely Not Dusk: the second echo Dusk model, lavender where Dusk (Echo) is cyan. */
    const val NOT_DUSK_NAME = "Definitely Not Dusk"
    const val NOT_DUSK_LEVEL = 248
    const val NOT_DUSK_MODEL = 55709
}

/** A blast of Dawn (Echo)'s or a rock of Definitely Not Dusk's, landing on [tile] at [landsAt]. */
class EchoGuardianStrike(val tile: CoordGrid, val landsAt: Int, val stone: Boolean)

/** One tile of a wall of fire: it hurts from [hurtsFrom] until [endsAt]. */
class EchoGuardianFlame(val loc: LocInfo, val hurtsFrom: Int, val endsAt: Int)

/** The Echo's fight, kept on its [GuardianRun.echo]. */
class EchoGuardianFight(val dusk: Npc) {
    var dawn: Npc? = null
    var notDusk: Npc? = null
    var dawnWoke = false
    var notDuskWoke = false

    /** Phase 2 starts at 30%: the slam against the bell, then the walls of fire. */
    var secondPhase = false
    var chargeEndsAt = 0
    var attackAt = 0
    var dawnAt = 0
    var notDuskAt = 0
    var wallAt = 0
    var dead = false

    val strikes = ArrayList<EchoGuardianStrike>()
    val flames = ArrayList<EchoGuardianFlame>()

    /** The tiles of a flame cone, hurting at [coneAt]. */
    var cone: Set<CoordGrid> = emptySet()
    var coneAt = 0

    fun npcs(): List<Npc> = listOfNotNull(dusk.takeIf { !dead }, dawn, notDusk)

    fun clear() {
        dawn = null
        notDusk = null
        strikes.clear()
        cone = emptySet()
    }
}

/**
 * The Grotesque Guardians (Echo), the Morytania echo boss of Raging Echoes (OSRS Wiki, "Grotesque
 * Guardians (Echo)", the page as it stood when the league ended). Players carrying the Morytania
 * echo orb choose it at the roof entrance; it has a roof of its own. Ringing the bell starts it at
 * once (no cutscene). Dusk (Echo) stands in the middle of the roof the whole fight and can be hurt
 * by every style; no rock hammer is needed. Killing him ends the fight, whoever else is alive.
 * - He attacks every [ATTACK_RATE] ticks: next to him, a cone of flames on that side (25-32, no
 *   prayer helps; it is abrupt, so step aside ahead of it); further away, two orbs of 21 each (the
 *   first always its max if it is accurate), 10 each through Protect from Missiles. Whoever stands
 *   under him is trampled for up to 32.
 * - At 90% Dawn (Echo) wakes (450 hitpoints, melee cannot reach her): every [MINION_RATE] ticks,
 *   three stone blasts on single tiles round her target that freeze for 4 ticks and hit up to 12 (1
 *   through Protect from Missiles).
 * - At 60% Definitely Not Dusk wakes (450 hitpoints): every [MINION_RATE] ticks, three rocks on
 *   single tiles round his target that stun for 12 ticks and hit 10-17.
 * - At 30% Dusk slams his target against the bell and charges: from then on, besides his attacks,
 *   every [WALL_RATE] ticks a wall of fire rises round him at his target's distance, through their
 *   tile, and burns whoever stands in it for over 20 a tick; the other two attack every
 *   [MINION_RATE_FAST] ticks.
 */
class EchoGrotesqueGuardians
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
    worldRepo: WorldRepository,
    locRepo: LocRepository,
    locTypes: LocTypeList,
    attacks: NpcAttacks,
    masteries: CombatMasteryEffects,
    npcHitModifier: NpcHitModifier,
    eventBus: EventBus,
    private val rewards: EchoGuardianRewards,
) :
    GrotesqueGuardians(
        instances,
        npcRepo,
        npcTypes,
        interactions,
        collision,
        mapClock,
        players,
        random,
        worldRepo,
        locRepo,
        locTypes,
        attacks,
        masteries,
        npcHitModifier,
        eventBus,
    ) {
    override val instanceType: TeamInstanceType
        get() = EchoGuardianInstance.type

    override fun startPlayer(player: Player) {
        player.softTimer(guardian_timers.tick, 1)
        showStatues(player, true)
        player.mes(ECHO_ENTER_MESSAGE)
    }

    /** No cutscene: the Echo wakes at once. */
    override fun startAwakening(run: GuardianRun, quick: Boolean) {
        super.startAwakening(run, quick = true)
    }

    override fun startFight(run: GuardianRun, inside: List<Player>) {
        val now = mapClock.cycle
        val dusk = spawn(run, guardian_npcs.dusk_enraged, GuardianArena.middle)
        dress(
            dusk,
            EchoGuardianLook.DUSK_MODEL,
            EchoGuardianLook.DUSK_NAME,
            EchoGuardianLook.DUSK_LEVEL,
        )
        dusk.baseHitpointsLvl = EchoGuardianLook.DUSK_HITPOINTS
        dusk.hitpoints = EchoGuardianLook.DUSK_HITPOINTS
        dusk.baseAttackLvl = 345
        dusk.attackLvl = 345
        dusk.baseStrengthLvl = 287
        dusk.strengthLvl = 287
        dusk.baseDefenceLvl = 187
        dusk.defenceLvl = 187
        dusk.baseMagicLvl = 262
        dusk.magicLvl = 262
        dusk.baseRangedLvl = 387
        dusk.rangedLvl = 387
        dusk.anim(guardian_seqs.dusk_enrage)
        val fight = EchoGuardianFight(dusk)
        fight.attackAt = now + FIRST_ATTACK_DELAY
        run.echo = fight
        // Marks the roof busy for the bell.
        run.fight.phase = GuardianPhase.Four
        for (player in inside) {
            player.mes(ECHO_START_MESSAGE)
        }
    }

    private fun dress(npc: Npc, model: Int, name: String, level: Int) {
        npc.customiseBody(models = listOf(model))
        npc.overrideName(name)
        npc.overrideCombatLevel(level)
    }

    override fun onWin(run: GuardianRun, inside: List<Player>) {
        run.echo?.let(::clearEchoGround)
        run.echo = null
        super.onWin(run, inside)
    }

    override fun onRunEnded(run: GuardianRun) {
        run.echo?.let(::clearEchoGround)
        run.echo = null
        super.onRunEnded(run)
    }

    // Damage on them ----------------------------------------------------------------------------

    /** Every style hurts them; Dusk's hitpoints wake the other two and start phase 2. */
    override fun landing(npc: Npc, damage: Int): Int {
        val run = runOf(npc) ?: return damage
        val fight = run.echo ?: return damage
        if (npc !== fight.dusk || fight.dead) {
            return damage
        }
        val after = npc.hitpoints - damage
        val max = npc.baseHitpointsLvl
        val now = mapClock.cycle
        if (!fight.dawnWoke && after <= max * DAWN_PERCENT / 100) {
            wakeDawn(run, fight, now)
        }
        if (!fight.notDuskWoke && after <= max * NOT_DUSK_PERCENT / 100) {
            wakeNotDusk(run, fight, now)
        }
        if (!fight.secondPhase && after > 0 && after <= max * SECOND_PHASE_PERCENT / 100) {
            startSecondPhase(run, fight, now)
        }
        return damage
    }

    fun wakeDawn(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.dawnWoke = true
        val dawn = spawn(run, guardian_npcs.dawn, GuardianArena.dawnStart)
        dress(
            dawn,
            EchoGuardianLook.DAWN_MODEL,
            EchoGuardianLook.DAWN_NAME,
            EchoGuardianLook.DAWN_LEVEL,
        )
        dawn.anim(guardian_seqs.dawn_spawn)
        fight.dawn = dawn
        fight.dawnAt = now + MINION_FIRST_DELAY
        tell(run, DAWN_WAKES)
    }

    fun wakeNotDusk(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.notDuskWoke = true
        val notDusk = spawn(run, guardian_npcs.dusk_attacking, GuardianArena.duskStart)
        dress(
            notDusk,
            EchoGuardianLook.NOT_DUSK_MODEL,
            EchoGuardianLook.NOT_DUSK_NAME,
            EchoGuardianLook.NOT_DUSK_LEVEL,
        )
        notDusk.anim(guardian_seqs.dusk_spawn)
        fight.notDusk = notDusk
        fight.notDuskAt = now + MINION_FIRST_DELAY
        tell(run, NOT_DUSK_WAKES)
    }

    /** At 30% he slams his target against the bell and charges; the walls of fire begin. */
    fun startSecondPhase(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.secondPhase = true
        val dusk = fight.dusk
        val target =
            instances
                .playersIn(run.instance)
                .filter { it.isValidTarget() }
                .minByOrNull { dusk.distanceTo(it) }
        if (target != null) {
            val bell = run.instance.region.normal[GuardianArena.bellFront]
            PathingEntityCommon.telejump(target, collision, bell)
            stun(target, SLAM_STUN_TICKS)
            hurt(dusk, target, random.of(SLAM_MIN..SLAM_MAX))
            target.mes(SLAM_MESSAGE)
        }
        dusk.anim(guardian_seqs.dusk_attack_forcefield)
        fight.chargeEndsAt = now + CHARGE_TICKS
        fight.attackAt = maxOf(fight.attackAt, now + CHARGE_TICKS)
        fight.wallAt = now + CHARGE_TICKS
        fight.dawnAt = minOf(fight.dawnAt, now + CHARGE_TICKS + MINION_RATE_FAST)
        fight.notDuskAt = minOf(fight.notDuskAt, now + CHARGE_TICKS + MINION_RATE_FAST)
        tell(run, SECOND_PHASE_MESSAGE)
    }

    /**
     * One of the Echo's npcs has died (its death script). Dusk's death ends the fight and gives the
     * kill's rewards to whoever did the most damage to him; the others just go.
     */
    fun echoDied(npc: Npc) {
        val run = runOf(npc) ?: return
        val fight = run.echo ?: return
        when {
            npc === fight.dawn -> fight.dawn = null
            npc === fight.notDusk -> fight.notDusk = null
            npc === fight.dusk && !fight.dead -> {
                fight.dead = true
                run.dead = true
                val dropAt = npc.coords.translate(npc.size / 2, npc.size / 2)
                run.dropAt = dropAt
                val hero = npc.findHero(players)
                if (hero != null) {
                    rewards.give(hero, npc, dropAt)
                }
                win(run)
            }
        }
    }

    // The fight ---------------------------------------------------------------------------------

    override fun onWaveTick(run: GuardianRun) {
        val fight = run.echo ?: return
        if (fight.dead || run.state != WaveState.InWave) {
            return
        }
        val now = mapClock.cycle
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        tickFlames(run, fight, inside, now)
        landStrikes(run, fight, inside, now)
        landCone(fight, inside, now)
        if (inside.isEmpty()) {
            return
        }
        val dusk = fight.dusk
        val target = inside.minBy { dusk.distanceTo(it) }
        dusk.facePlayer(target)
        if (now >= fight.attackAt && now >= fight.chargeEndsAt) {
            duskAttack(run, fight, dusk, target, inside, now)
            fight.attackAt = now + ATTACK_RATE
        }
        val minionRate = if (fight.secondPhase) MINION_RATE_FAST else MINION_RATE
        val dawn = fight.dawn
        if (dawn != null && now >= fight.dawnAt) {
            val aim = inside.minBy { dawn.distanceTo(it) }
            stoneBlasts(run, fight, dawn, aim, now)
            fight.dawnAt = now + minionRate
        }
        val notDusk = fight.notDusk
        if (notDusk != null && now >= fight.notDuskAt) {
            val aim = inside.minBy { notDusk.distanceTo(it) }
            rocks(run, fight, notDusk, aim, now)
            fight.notDuskAt = now + minionRate
        }
        if (fight.secondPhase && now >= fight.chargeEndsAt && now >= fight.wallAt) {
            wallOfFire(run, fight, dusk, target, now)
            fight.wallAt = now + WALL_RATE
        }
    }

    private fun duskAttack(
        run: GuardianRun,
        fight: EchoGuardianFight,
        dusk: Npc,
        target: Player,
        inside: List<Player>,
        now: Int,
    ) {
        val under = inside.firstOrNull { dusk.distanceTo(it) == 0 }
        if (under != null) {
            dusk.anim(guardian_seqs.dusk_attack_sweep)
            hurt(dusk, under, random.of(0..TRAMPLE_ECHO_MAX))
            under.mes(TRAMPLE_MESSAGE)
            return
        }
        if (dusk.distanceTo(target) <= 1) {
            dusk.anim(guardian_seqs.dusk_enrage_attack_special)
            fight.cone = coneTiles(dusk, target.coords).toSet()
            fight.coneAt = now + 1
            for (tile in fight.cone) {
                worldRepo.spotanimMap(guardian_spotanims.prison_flame, tile)
            }
            return
        }
        attacks.attack(
            dusk,
            target,
            ECHO_ORB_FIRST,
            onImpact = { player, hit ->
                if (protects(player, varbits.protect_from_missiles)) {
                    hit.damage = minOf(hit.damage, ORB_PRAYED)
                }
            },
        )
        attacks.attack(
            dusk,
            target,
            ECHO_ORB_SECOND,
            playAnim = false,
            onImpact = { player, hit ->
                if (protects(player, varbits.protect_from_missiles)) {
                    hit.damage = minOf(hit.damage, ORB_PRAYED)
                }
            },
        )
    }

    /** The cone hits whoever is still in it, a tick after it was breathed (it is abrupt). */
    private fun landCone(fight: EchoGuardianFight, inside: List<Player>, now: Int) {
        if (fight.cone.isEmpty() || now < fight.coneAt) {
            return
        }
        val tiles = fight.cone
        fight.cone = emptySet()
        for (player in inside.filter { it.coords in tiles }) {
            hurt(fight.dusk, player, random.of(CONE_MIN..CONE_MAX))
        }
    }

    private fun stoneBlasts(
        run: GuardianRun,
        fight: EchoGuardianFight,
        dawn: Npc,
        target: Player,
        now: Int,
    ) {
        dawn.anim(guardian_seqs.dawn_attack_stun)
        for (tile in strikeTiles(target.coords)) {
            val flight =
                maxOf(
                    1,
                    worldRepo
                        .projAnim(dawn, tile, guardian_spotanims.echo_stone, projanims.magic_spell)
                        .durations
                        .serverDelay,
                )
            worldRepo.spotanimMap(guardian_spotanims.debris_shadow, tile)
            fight.strikes += EchoGuardianStrike(tile, now + flight, stone = true)
        }
    }

    private fun rocks(
        run: GuardianRun,
        fight: EchoGuardianFight,
        notDusk: Npc,
        target: Player,
        now: Int,
    ) {
        notDusk.anim(guardian_seqs.dusk_attack_special)
        for (tile in strikeTiles(target.coords)) {
            worldRepo.spotanimMap(guardian_spotanims.debris_shadow, tile)
            worldRepo.spotanimMap(
                guardian_spotanims.debris,
                tile,
                delay = (ROCK_FALL_TICKS - 1) * 30,
            )
            fight.strikes += EchoGuardianStrike(tile, now + ROCK_FALL_TICKS, stone = false)
        }
    }

    /** [centre] and two of the tiles round it (wiki: three, one tile each). */
    private fun strikeTiles(centre: CoordGrid): List<CoordGrid> {
        val round = ringTiles(centre).filter(::isFloor).toMutableList()
        val tiles = arrayListOf(centre)
        repeat(minOf(2, round.size)) { tiles += round.removeAt(random.of(round.size)) }
        return tiles
    }

    private fun landStrikes(
        run: GuardianRun,
        fight: EchoGuardianFight,
        inside: List<Player>,
        now: Int,
    ) {
        if (fight.strikes.isEmpty()) {
            return
        }
        val due = fight.strikes.filter { now >= it.landsAt }
        fight.strikes.removeAll(due.toSet())
        for (strike in due) {
            for (player in inside.filter { it.coords == strike.tile }) {
                if (strike.stone) {
                    val source = fight.dawn ?: fight.dusk
                    val damage =
                        if (protects(player, varbits.protect_from_missiles)) STONE_PRAYED
                        else random.of(0..STONE_MAX)
                    hurt(source, player, damage)
                    player.freeze(STONE_FREEZE_TICKS)
                    player.mes(ENCASED_MESSAGE)
                } else {
                    val source = fight.notDusk ?: fight.dusk
                    hurt(source, player, random.of(ROCK_MIN..ROCK_MAX))
                    stun(player, ROCK_STUN_TICKS)
                    player.mes(KNOCKED_OUT_MESSAGE)
                }
            }
        }
    }

    /**
     * A wall of fire rises round Dusk at [target]'s distance from him, through their tile: the
     * tiles of that ring within [WALL_REACH] of them. It burns from the next tick for [WALL_TICKS].
     */
    private fun wallOfFire(
        run: GuardianRun,
        fight: EchoGuardianFight,
        dusk: Npc,
        target: Player,
        now: Int,
    ) {
        val distance = maxOf(1, dusk.distanceTo(target))
        val type = locTypes[guardian_locs.echo_fire]
        for (tile in wallTiles(dusk, target.coords, distance)) {
            if (!isFloor(tile) || fight.flames.any { it.loc.coords == tile }) {
                continue
            }
            val loc =
                locRepo.add(tile, type, WALL_TICKS + 1, LocAngle.West, LocShape.CentrepieceStraight)
            fight.flames += EchoGuardianFlame(loc, now + 1, now + 1 + WALL_TICKS)
        }
    }

    private fun tickFlames(
        run: GuardianRun,
        fight: EchoGuardianFight,
        inside: List<Player>,
        now: Int,
    ) {
        if (fight.flames.isEmpty()) {
            return
        }
        val ended = fight.flames.filter { now >= it.endsAt }
        for (flame in ended) {
            locRepo.del(flame.loc, Int.MAX_VALUE)
        }
        fight.flames.removeAll(ended.toSet())
        val burning = fight.flames.filter { now >= it.hurtsFrom }.map { it.loc.coords }.toSet()
        for (player in inside.filter { it.coords in burning }) {
            hurt(fight.dusk, player, random.of(WALL_MIN..WALL_MAX))
        }
    }

    private fun clearEchoGround(fight: EchoGuardianFight) {
        for (flame in fight.flames) {
            locRepo.del(flame.loc, Int.MAX_VALUE)
        }
        fight.flames.clear()
        fight.strikes.clear()
        fight.cone = emptySet()
    }

    private fun tell(run: GuardianRun, message: String) {
        for (player in instances.playersIn(run.instance)) {
            player.mes(message)
        }
    }

    companion object {
        /** Wiki: attack speed 6. */
        const val ATTACK_RATE = 6
        const val FIRST_ATTACK_DELAY = 4

        /** Wiki: Dawn and Definitely Not Dusk every 12 ticks, every 6 in phase 2. */
        const val MINION_RATE = 12
        const val MINION_RATE_FAST = 6
        const val MINION_FIRST_DELAY = 4

        /** Wiki: they wake at 90% and 60% of Dusk's hitpoints; phase 2 starts at 30%. */
        const val DAWN_PERCENT = 90
        const val NOT_DUSK_PERCENT = 60
        const val SECOND_PHASE_PERCENT = 30

        const val CONE_MIN = 25
        const val CONE_MAX = 32
        const val ORB_MAX = 21
        const val ORB_PRAYED = 10
        const val TRAMPLE_ECHO_MAX = 32
        const val STONE_MAX = 12
        const val STONE_PRAYED = 1
        const val STONE_FREEZE_TICKS = 4
        const val ROCK_MIN = 10
        const val ROCK_MAX = 17
        const val ROCK_STUN_TICKS = 12
        const val ROCK_FALL_TICKS = 3

        /** The slam against the bell (guesses: the wiki gives no numbers). */
        const val SLAM_MIN = 5
        const val SLAM_MAX = 15
        const val SLAM_STUN_TICKS = 2
        const val CHARGE_TICKS = 4

        /** Wiki: a wall every 4 ticks, 3 or 4 hits of over 20; its reach is a guess. */
        const val WALL_RATE = 4
        const val WALL_TICKS = 4
        const val WALL_REACH = 3
        const val WALL_MIN = 20
        const val WALL_MAX = 24

        const val ECHO_ENTER_MESSAGE =
            "The echo orb hums as you step onto the roof. Something changed waits by the bell."
        const val ECHO_START_MESSAGE =
            "<col=ef1020>Dusk (Echo) wakes in the middle of the roof!</col>"
        const val DAWN_WAKES = "<col=ef1020>Dawn (Echo) awakens!</col>"
        const val NOT_DUSK_WAKES = "<col=ef1020>Definitely Not Dusk awakens!</col>"
        const val SECOND_PHASE_MESSAGE = "<col=ef1020>Dusk (Echo) begins to charge with fire!</col>"
        const val SLAM_MESSAGE = "Dusk (Echo) slams you against the bell!"

        val ECHO_ORB_FIRST =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = guardian_seqs.dusk_enrage_attack_ranged,
                projectile = guardian_spotanims.echo_orb,
                projanim = projanims.magic_spell,
                minHit = ORB_MAX,
                maxHit = ORB_MAX,
                typeless = true,
            )

        val ECHO_ORB_SECOND = ECHO_ORB_FIRST.copy(minHit = 0, minHitDelay = 2)

        /**
         * The cone of flames on [target]'s side of [dusk]: the row next to him across the target's
         * tile and one either side, and the row beyond it two either side (a guess at its shape:
         * the wiki only says it is a cone, and that circling him avoids it).
         */
        fun coneTiles(dusk: Npc, target: CoordGrid): List<CoordGrid> {
            val sw = dusk.coords
            val size = dusk.size
            val dx =
                when {
                    target.x < sw.x -> -1
                    target.x >= sw.x + size -> 1
                    else -> 0
                }
            val dz =
                when {
                    target.z < sw.z -> -1
                    target.z >= sw.z + size -> 1
                    else -> 0
                }
            val tiles = ArrayList<CoordGrid>()
            if (dx != 0 && dz != 0) {
                // Off a corner: the 2x2 out from the target's tile and one more along each side.
                for (i in 0..1) for (j in 0..1) tiles += target.translate(i * dx, j * dz)
                tiles += target.translate(2 * dx, 0)
                tiles += target.translate(0, 2 * dz)
                return tiles
            }
            for (row in 0..1) {
                val spread = row + 1
                for (offset in -spread..spread) {
                    tiles +=
                        if (dx != 0) target.translate(dx * row, offset)
                        else target.translate(offset, dz * row)
                }
            }
            return tiles
        }

        /** The tiles at [distance] from [dusk]'s 6x6 within [WALL_REACH] of [target]. */
        fun wallTiles(dusk: Npc, target: CoordGrid, distance: Int): List<CoordGrid> {
            val sw = dusk.coords
            val size = dusk.size
            val minX = sw.x - distance
            val maxX = sw.x + size - 1 + distance
            val minZ = sw.z - distance
            val maxZ = sw.z + size - 1 + distance
            val tiles = ArrayList<CoordGrid>()
            for (x in minX..maxX) {
                for (z in minZ..maxZ) {
                    val onRing = x == minX || x == maxX || z == minZ || z == maxZ
                    if (!onRing) {
                        continue
                    }
                    if (abs(x - target.x) <= WALL_REACH && abs(z - target.z) <= WALL_REACH) {
                        tiles += CoordGrid(x, z, target.level)
                    }
                }
            }
            return tiles
        }
    }
}

/**
 * What a kill of the Echo gives: one roll of osrs.toml's "Echo Grotesque Guardians" table (the
 * Guardians' drops plus the gloves of the damned at 1 in 25), held by the unused statue npc
 * [guardian_npcs.dawn_spawn] (`isle.toml`) because the Echo's npcs share the Guardians' types, for
 * whoever did the most damage to Dusk (Echo), with the 50th kill's promise, the kill count and the
 * echo tasks. The normal Guardians' kill count, collection log and kill tasks do not move.
 */
class EchoGuardianRewards
@Inject
constructor(
    private val npcTypes: NpcTypeList,
    private val dropTables: DropTables,
    private val dropRoller: DropRoller,
    private val objRepo: ObjRepository,
    private val npcDeath: NpcDeath,
    private val eventBus: EventBus,
) {
    fun give(hero: Player, died: Npc, dropAt: CoordGrid) {
        val promise = EchoPromises.GROTESQUE_GUARDIANS
        EchoPromises.countKill(hero, promise)
        eventBus.publish(EchoBossKilled(hero, EchoBosses.GROTESQUE_GUARDIANS))
        val type = guardian_npcs.dawn_spawn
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
        npcDeath.sendLootTracker(hero, died, drops)
        eventBus.publish(NpcDropEvents.Rolled(source, hero, drops, dropAt))
    }
}
