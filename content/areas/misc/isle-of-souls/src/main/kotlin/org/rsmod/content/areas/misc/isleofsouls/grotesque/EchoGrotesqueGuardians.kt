package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropRoller
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.GuardiansExtraSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBossKilled
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBosses
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoParticipantRewards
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
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.game.type.varbit.VarBitType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/** The Echo's roof: the same copy of the roof as the Guardians', but a roof of its own. */
object EchoGuardianInstance {
    const val NAME = "grotesque_guardians_echo"

    /** Recorded (Leagues VI): the player lands at (1697, 4567), a tile east of the normal start. */
    val arrival = CoordGrid(1697, 4567, 0)

    val type =
        TeamInstanceType(
            name = NAME,
            template = GuardianArena.template,
            entry = arrival,
            exit = GuardianArena.exit,
        )
}

/** The Echo's spots on the roof (ordinary map coordinates), all recorded in Leagues VI. */
object EchoGuardianSpots {
    /** Dusk (Echo)'s south-west tile on arrival: north of the middle, facing south. */
    val dusk = CoordGrid(1694, 4575, 0)

    /** Where his leap at phase 2 puts him: 3 tiles south, the roof's middle. */
    val duskSecondPhase = GuardianArena.middle

    /** Dawn appears on her plinth and flies 4 tiles west; Definitely Not Dusk jumps 4 east. */
    val dawnAppears = GuardianArena.dawnPlinth
    val notDuskAppears = GuardianArena.duskPlinth

    /** Where the leap flings the player: in front of the bell. */
    val flungTo = GuardianArena.bellFront

    /** The bell's south-west tile, and the area searched for it. */
    val bell = CoordGrid(1695, 4583, 0)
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

    /**
     * The echo death models (unused in the cache, matched by vertex and face counts): 55710 is
     * `gargboss_dusk_death`'s shape (Dusk (Echo) and Definitely Not Dusk), 55706
     * `gargboss_dawn_death`'s.
     */
    const val DUSK_DEATH_MODEL = 55710
    const val DAWN_DEATH_MODEL = 55706

    /**
     * The Raging Echoes wiki's levels (revision 14841214): hitpoints, Att, Str, Def, Magic, Ranged.
     */
    val DUSK_STATS = EchoGuardianStats(1080, 345, 287, 187, 262, 387)
    val DAWN_STATS = EchoGuardianStats(450, 140, 140, 100, 100, 140)
    val NOT_DUSK_STATS = EchoGuardianStats(450, 200, 140, 100, 140, 140)
}

class EchoGuardianStats(
    val hitpoints: Int,
    val attack: Int,
    val strength: Int,
    val defence: Int,
    val magic: Int,
    val ranged: Int,
)

/** A tile of a cone or a line of flames, lit [delay] client cycles after the attack. */
data class EchoGuardianTile(val coords: CoordGrid, val delay: Int)

/** A blast of Dawn (Echo)'s or a rock of Definitely Not Dusk's, landing on [tile] at [landsAt]. */
class EchoGuardianStrike(val tile: CoordGrid, val landsAt: Int, val stone: Boolean)

/** One tile of Dusk (Echo)'s fire, risen at [rose]. */
class EchoGuardianFlame(val loc: LocInfo, val rose: Int)

/** The Echo's fight, kept on its [GuardianRun.echo]. */
class EchoGuardianFight(val dusk: Npc) {
    var dawn: Npc? = null
    var notDusk: Npc? = null
    var dawnWoke = false
    var notDuskWoke = false

    /** Whether each can be hurt and attacks (8 ticks after it appears), and when it next does. */
    var dawnActive = false
    var notDuskActive = false
    var dawnAt = Int.MAX_VALUE
    var notDuskAt = Int.MAX_VALUE
    var dawnDown = false
    var notDuskDown = false

    /** Phase 2 starts on the hit that takes Dusk below a third: the leap, then the fire. */
    var secondPhase = false
    var attackAt = 0
    var trampleAt = Int.MIN_VALUE / 2

    /** Dusk is down: no more attacks, only the deaths and the reward to come. */
    var dead = false
    var duskGone = false
    var hero: Player? = null

    val strikes = ArrayList<EchoGuardianStrike>()
    val flames = HashMap<CoordGrid, EchoGuardianFlame>()

    /** Each player's tile at the end of the last fight tick: what the attacks are decided from. */
    val lastTiles = HashMap<Player, CoordGrid>()

    private val events = ArrayList<Pair<Int, () -> Unit>>()

    /** Runs [action] on the fight's tick [cycle] (or the first one after it). */
    fun at(cycle: Int, action: () -> Unit) {
        events += cycle to action
    }

    /** Takes out the actions due by [now], in the order they were queued. */
    fun due(now: Int): List<() -> Unit> {
        val due = events.filter { it.first <= now }
        if (due.isEmpty()) {
            return emptyList()
        }
        events.removeAll(due.toSet())
        return due.map { it.second }
    }

    fun clearEvents() {
        events.clear()
    }

    fun npcs(): List<Npc> = listOfNotNull(dusk.takeIf { !duskGone }, dawn, notDusk)

    fun clear() {
        dawn = null
        notDusk = null
        duskGone = true
        strikes.clear()
        events.clear()
    }
}

/**
 * The Grotesque Guardians (Echo), the Morytania echo boss of Raging Echoes. Players carrying the
 * Morytania echo orb choose it at the roof entrance; it has a roof of its own, where Dusk (Echo) is
 * already waiting as they arrive (the bell is its form with no options for the whole visit). Every
 * style hurts all three; killing Dusk ends the fight, whoever else is alive.
 *
 * The fight follows tsps's measurements of the Leagues VI recordings
 * (`docs/echo-grotesque-guardians.md`, `grotesque-guardians.json` `echo`; the user's call,
 * 2026-11-30, as no Raging Echoes recording has been read), its thresholds and phase-2 damage
 * included; the Raging Echoes wiki gives the rest.
 * - Dusk never walks. He attacks [FIRST_ATTACK_TICKS] after the arrival and then every
 *   [ATTACK_RATE]: with his target beside one of his sides, a cone of flames (a row of 3 then a row
 *   of 5; off a corner, a fan of 2, 3 and 4) that hits 25-32 whoever is still on it the tick after,
 *   whatever their prayer; otherwise two orbs of up to 21 (10 through Protect from Missiles), the
 *   first at its max when accurate. Whoever stands under him is trampled now and then.
 * - Below 90% Dawn (Echo) appears on her plinth and flies to her perch; 8 ticks later she can be
 *   hurt, and 8 after that she sends three stone blasts every [MINION_RATE] ticks: one on her
 *   target's tile, two near it. A blast traps whoever was on its tile the tick before and still is
 *   as it lands: up to 12 (1 through Protect from Missiles) and frozen 4 ticks.
 * - Below 65% Definitely Not Dusk jumps in from the west the same way and, 4 ticks after he can be
 *   hurt, drops 9-11 rocks every [MINION_RATE] ticks, three near his target: 10-17 and knocked out
 *   for 12 ticks for whoever was on a rock's tile the tick before it lands.
 * - Below a third Dusk leaps 3 tiles south and flings his target against the bell, which swings.
 *   From then on each of his attacks also sends a line of fire 8 steps towards his target: whoever
 *   is still on it the tick after takes two hits of 15-20; the fire rises behind it and blocks the
 *   way for 15 ticks. The other two attack every [MINION_RATE_FAST].
 * - Dusk's death takes the others with him a tick later; 7 ticks after it the kill is counted and
 *   the loot falls on his middle tile.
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
    private val projAnimTypes: ProjAnimTypeList,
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

    /**
     * A player arrives on the roof. With no Echo under way, Dusk (Echo) is there as they land; a
     * teammate arriving during a fight joins it. After a kill the next Echo starts with the next
     * arrival from the entrance.
     */
    override fun startPlayer(player: Player) {
        player.softTimer(guardian_timers.tick, 1)
        showStatues(player, true)
        player.mes(ECHO_ENTER_MESSAGE)
        val run = runOf(player) ?: return
        silenceBell(run)
        val fight = run.echo
        if (fight == null) {
            if (run.state != WaveState.InWave) {
                run.waveNumber++
                run.state = WaveState.InWave
                spawnWave(run, listOf(player))
            }
            return
        }
        if (fight.dawnWoke) {
            VarPlayerIntMapSetter.set(player, guardian_varbits.dawn_statue_hidden, 1)
        }
        if (fight.notDuskWoke) {
            VarPlayerIntMapSetter.set(player, guardian_varbits.dusk_statue_hidden, 1)
        }
    }

    /** The bell is its form with no options on an Echo roof. */
    override fun ring(player: Player, quick: Boolean): String? = ECHO_BELL_MESSAGE

    /** Swaps the roof's bell for its form with no options, for as long as the roof lasts. */
    private fun silenceBell(run: GuardianRun) {
        if (run.echoBell != null) {
            return
        }
        val bells =
            setOf(
                guardian_locs.bell_base.id,
                guardian_locs.bell.id,
                guardian_locs.bell_quickstart.id,
            )
        val near = run.real(EchoGuardianSpots.bell)
        for (dz in -1..1) for (dx in -1..1) {
            val tile = near.translate(dx, dz)
            val bell = locRepo.findAll(tile).firstOrNull { it.id in bells } ?: continue
            locRepo.change(bell, guardian_locs.bell_noop, Int.MAX_VALUE)
            run.echoBell = locRepo.findExact(tile, guardian_locs.bell_noop)
            return
        }
    }

    override fun startFight(run: GuardianRun, inside: List<Player>) {
        val now = mapClock.cycle
        val dusk = spawn(run, guardian_npcs.dusk_enraged, EchoGuardianSpots.dusk)
        dress(
            dusk,
            EchoGuardianLook.DUSK_MODEL,
            EchoGuardianLook.DUSK_NAME,
            EchoGuardianLook.DUSK_LEVEL,
        )
        setStats(dusk, EchoGuardianLook.DUSK_STATS)
        val fight = EchoGuardianFight(dusk)
        fight.attackAt = now + FIRST_ATTACK_TICKS
        run.echo = fight
        // Marks the roof busy.
        run.fight.phase = GuardianPhase.Four
    }

    private fun dress(npc: Npc, model: Int, name: String, level: Int) {
        npc.customiseBody(models = listOf(model))
        npc.overrideName(name)
        npc.overrideCombatLevel(level)
    }

    private fun setStats(npc: Npc, stats: EchoGuardianStats) {
        npc.baseHitpointsLvl = stats.hitpoints
        npc.hitpoints = stats.hitpoints
        npc.baseAttackLvl = stats.attack
        npc.attackLvl = stats.attack
        npc.baseStrengthLvl = stats.strength
        npc.strengthLvl = stats.strength
        npc.baseDefenceLvl = stats.defence
        npc.defenceLvl = stats.defence
        npc.baseMagicLvl = stats.magic
        npc.magicLvl = stats.magic
        npc.baseRangedLvl = stats.ranged
        npc.rangedLvl = stats.ranged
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

    /** Every style hurts them; the hit that takes Dusk below each mark brings the next part. */
    override fun landing(npc: Npc, damage: Int): Int {
        val run = runOf(npc) ?: return damage
        val fight = run.echo ?: return damage
        if (npc !== fight.dusk || fight.dead) {
            return damage
        }
        val after = npc.hitpoints - damage
        if (after <= 0) {
            // The killing hit: his death takes it from here.
            return damage
        }
        val max = npc.baseHitpointsLvl
        val now = mapClock.cycle
        if (!fight.dawnWoke && after * 100 < max * DAWN_BELOW_PERCENT) {
            wakeDawn(run, fight, now)
        }
        if (!fight.notDuskWoke && after * 100 < max * NOT_DUSK_BELOW_PERCENT) {
            wakeNotDusk(run, fight, now)
        }
        if (!fight.secondPhase && after * SECOND_PHASE_BELOW < max) {
            startSecondPhase(run, fight, now)
        }
        return damage
    }

    /** Dawn appears on her plinth, flies to her perch, and joins in 8 ticks after she appeared. */
    fun wakeDawn(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.dawnWoke = true
        val dawn = spawn(run, guardian_npcs.dawn_spawn, EchoGuardianSpots.dawnAppears)
        dress(
            dawn,
            EchoGuardianLook.DAWN_MODEL,
            EchoGuardianLook.DAWN_NAME,
            EchoGuardianLook.DAWN_LEVEL,
        )
        setStats(dawn, EchoGuardianLook.DAWN_STATS)
        dawn.anim(guardian_seqs.dawn_spawn)
        fight.dawn = dawn
        hideStatue(run, guardian_varbits.dawn_statue_hidden)
        fight.at(now + PERCH_MOVE_TICKS) {
            if (!fight.dawnDown) {
                perch(dawn, -PERCH_STEPS, DAWN_ANGLE)
                dawn.anim(guardian_seqs.dawn_spawn_fly)
            }
        }
        fight.at(now + ACTIVE_TICKS) {
            if (!fight.dawnDown) {
                dawn.transmog(npcTypes[guardian_npcs.dawn], Int.MAX_VALUE)
                dress(
                    dawn,
                    EchoGuardianLook.DAWN_MODEL,
                    EchoGuardianLook.DAWN_NAME,
                    EchoGuardianLook.DAWN_LEVEL,
                )
                fight.dawnActive = true
                fight.dawnAt = mapClock.cycle + DAWN_FIRST_ATTACK_TICKS
            }
        }
    }

    /** Definitely Not Dusk the same way, from the west, attacking 4 ticks after he can be hurt. */
    fun wakeNotDusk(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.notDuskWoke = true
        val notDusk = spawn(run, guardian_npcs.dusk_spawn, EchoGuardianSpots.notDuskAppears)
        dress(
            notDusk,
            EchoGuardianLook.NOT_DUSK_MODEL,
            EchoGuardianLook.NOT_DUSK_NAME,
            EchoGuardianLook.NOT_DUSK_LEVEL,
        )
        setStats(notDusk, EchoGuardianLook.NOT_DUSK_STATS)
        notDusk.anim(guardian_seqs.dusk_spawn)
        fight.notDusk = notDusk
        hideStatue(run, guardian_varbits.dusk_statue_hidden)
        fight.at(now + PERCH_MOVE_TICKS) {
            if (!fight.notDuskDown) {
                perch(notDusk, PERCH_STEPS, NOT_DUSK_ANGLE)
                notDusk.anim(guardian_seqs.dusk_spawn_jump)
            }
        }
        fight.at(now + ACTIVE_TICKS) {
            if (!fight.notDuskDown) {
                notDusk.transmog(npcTypes[guardian_npcs.dusk_attacking], Int.MAX_VALUE)
                dress(
                    notDusk,
                    EchoGuardianLook.NOT_DUSK_MODEL,
                    EchoGuardianLook.NOT_DUSK_NAME,
                    EchoGuardianLook.NOT_DUSK_LEVEL,
                )
                fight.notDuskActive = true
                fight.notDuskAt = mapClock.cycle + NOT_DUSK_FIRST_ATTACK_TICKS
            }
        }
    }

    /**
     * Off the plinth onto the roof, [dx] tiles over [PERCH_STEPS] ticks. Live moves them a tile a
     * tick, but their flight and jump hold back a walk in the client, so (as tsps) it is one exact
     * move over the same ticks.
     */
    private fun perch(npc: Npc, dx: Int, angle: Int) {
        val to = npc.coords.translate(dx, 0)
        PathingEntityCommon.exactMove(
            npc,
            npc.coords,
            to,
            0,
            PERCH_STEPS * CYCLES,
            angle,
            collision,
        )
    }

    private fun hideStatue(run: GuardianRun, statue: VarBitType) {
        for (player in instances.playersIn(run.instance)) {
            VarPlayerIntMapSetter.set(player, statue, 1)
        }
    }

    /** Below a third: Dusk leaps south, flings his target against the bell, and it swings. */
    fun startSecondPhase(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        fight.secondPhase = true
        val dusk = fight.dusk
        dusk.anim(guardian_seqs.dusk_enrage_attack_special)
        val to = run.real(EchoGuardianSpots.duskSecondPhase)
        PathingEntityCommon.exactMove(dusk, dusk.coords, to, 0, LEAP_CYCLES, SOUTH, collision)
        fight.attackAt = now + AFTER_LEAP_TICKS
        // No trample while the player is in the air.
        fight.trampleAt = now + FLUNG_TICKS - TRAMPLE_EVERY
        val target =
            instances
                .playersIn(run.instance)
                .filter { it.isValidTarget() }
                .minByOrNull { dusk.distanceTo(it) }
        if (target != null) {
            fling(run, target)
        }
        fight.at(now + BELL_AFTER_TICKS) {
            run.echoBell?.let { worldRepo.locAnim(it, guardian_seqs.bell_swinging) }
        }
    }

    private fun fling(run: GuardianRun, player: Player) {
        val to = run.real(EchoGuardianSpots.flungTo)
        player.anim(guardian_seqs.flyback)
        player.say(FLUNG_SAY)
        player.soundSynth(GuardiansExtraSynths.fling_a)
        player.soundSynth(GuardiansExtraSynths.fling_b, delay = 81)
        if (to != player.coords) {
            PathingEntityCommon.exactMove(
                player,
                player.coords,
                to,
                0,
                FLUNG_CYCLES,
                SOUTH,
                collision,
            )
        }
        player.freeze(FLUNG_TICKS)
        player.actionDelay = maxOf(player.actionDelay, mapClock.cycle + FLUNG_TICKS)
    }

    // The deaths --------------------------------------------------------------------------------

    /**
     * One of the Echo's npcs is at 0 hitpoints (its death queue). Its death is the fight's: Dusk's
     * takes the others with him a tick later and ends the fight 7 ticks on; Dawn's or Definitely
     * Not Dusk's alone just takes them out of it.
     */
    fun echoDied(npc: Npc) {
        val run = runOf(npc) ?: return
        val fight = run.echo ?: return
        val now = mapClock.cycle
        when {
            npc === fight.dusk -> duskDown(run, fight, now)
            npc === fight.dawn && !fight.dawnDown && !fight.dead -> dawnDies(fight, npc, now, 0)
            npc === fight.notDusk && !fight.notDuskDown && !fight.dead ->
                notDuskDies(fight, npc, now, 0)
        }
    }

    private fun duskDown(run: GuardianRun, fight: EchoGuardianFight, now: Int) {
        if (fight.dead) {
            return
        }
        val dusk = fight.dusk
        fight.dead = true
        fight.hero = dusk.findHero(players)
        fight.clearEvents()
        fight.strikes.clear()
        silence(dusk)
        dusk.anim(guardian_seqs.dusk_death)
        fight.at(now + DUSK_SMASH_TICKS) {
            dusk.anim(guardian_seqs.dusk_death_smash)
            dusk.transmog(npcTypes[guardian_npcs.dusk_death], Int.MAX_VALUE)
            dusk.customiseBody(models = listOf(EchoGuardianLook.DUSK_DEATH_MODEL))
        }
        fight.dawn?.takeIf { !fight.dawnDown }?.let { dawnDies(fight, it, now, OTHERS_AFTER_TICKS) }
        fight.notDusk
            ?.takeIf { !fight.notDuskDown }
            ?.let { notDuskDies(fight, it, now, OTHERS_AFTER_TICKS) }
        // Removed a tick early: the world drains removals at the start of the next tick.
        fight.at(now + DUSK_GONE_TICKS - 1) {
            remove(dusk)
            fight.duskGone = true
        }
        fight.at(now + DUSK_GONE_TICKS) { complete(run, fight) }
    }

    /** Dawn's death in her dying form, then her smash in her death form, then gone. */
    private fun dawnDies(fight: EchoGuardianFight, dawn: Npc, now: Int, lead: Int) {
        fight.dawnDown = true
        fight.dawnActive = false
        silence(dawn)
        fight.at(now + lead) {
            dawn.anim(guardian_seqs.dawn_death)
            dawn.transmog(npcTypes[guardian_npcs.dawn_3], Int.MAX_VALUE)
            dawn.customiseBody(models = listOf(EchoGuardianLook.DAWN_MODEL))
        }
        fight.at(now + lead + DAWN_SMASH_AFTER_TICKS) {
            dawn.anim(guardian_seqs.dawn_death_smash)
            dawn.transmog(npcTypes[guardian_npcs.dawn_death], Int.MAX_VALUE)
            dawn.customiseBody(models = listOf(EchoGuardianLook.DAWN_DEATH_MODEL))
        }
        fight.at(now + lead + DAWN_GONE_AFTER_TICKS - 1) {
            remove(dawn)
            if (fight.dawn === dawn) {
                fight.dawn = null
            }
        }
    }

    /** Definitely Not Dusk's smash in his death form, then gone. */
    private fun notDuskDies(fight: EchoGuardianFight, notDusk: Npc, now: Int, lead: Int) {
        fight.notDuskDown = true
        fight.notDuskActive = false
        silence(notDusk)
        fight.at(now + lead) {
            notDusk.anim(guardian_seqs.dusk_death_smash)
            notDusk.transmog(npcTypes[guardian_npcs.dusk_death], Int.MAX_VALUE)
            notDusk.customiseBody(models = listOf(EchoGuardianLook.DUSK_DEATH_MODEL))
        }
        fight.at(now + lead + NOT_DUSK_GONE_AFTER_TICKS - 1) {
            remove(notDusk)
            if (fight.notDusk === notDusk) {
                fight.notDusk = null
            }
        }
    }

    /** A dying gargoyle: out of the fight, nothing more to click. */
    private fun silence(npc: Npc) {
        npc.hideAllOps()
        npc.noneMode()
    }

    private fun remove(npc: Npc) {
        if (npc.isSlotAssigned) {
            npcRepo.del(npc, Int.MAX_VALUE)
        }
    }

    /**
     * 7 ticks after Dusk's death: the kill for whoever did the most damage to him, on his middle.
     */
    private fun complete(run: GuardianRun, fight: EchoGuardianFight) {
        val dusk = fight.dusk
        val dropAt = dusk.coords.translate(dusk.size / 2, dusk.size / 2)
        run.dropAt = dropAt
        fight.hero?.let { rewards.give(it, dusk, dropAt) }
        win(run)
    }

    // The fight ---------------------------------------------------------------------------------

    override fun onWaveTick(run: GuardianRun) {
        val fight = run.echo ?: return
        if (run.state != WaveState.InWave) {
            return
        }
        val now = mapClock.cycle
        var due = fight.due(now)
        while (due.isNotEmpty()) {
            due.forEach { it() }
            if (run.echo !== fight) {
                return
            }
            due = fight.due(now)
        }
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        landStrikes(fight, inside, now)
        if (!fight.dead && inside.isNotEmpty()) {
            val dusk = fight.dusk
            val target = inside.minBy { dusk.distanceTo(it) }
            dusk.facePlayer(target)
            if (now >= fight.attackAt) {
                fight.attackAt = now + ATTACK_RATE
                duskAttack(run, fight, target, now)
            }
            minions(run, fight, inside, now)
            trample(fight, inside, now)
        }
        fight.lastTiles.clear()
        for (player in inside) {
            fight.lastTiles[player] = player.coords
        }
    }

    private fun duskAttack(run: GuardianRun, fight: EchoGuardianFight, target: Player, now: Int) {
        val dusk = fight.dusk
        val tile = fight.lastTiles[target] ?: target.coords
        if (besideSide(dusk.coords, dusk.size, tile)) {
            cone(run, fight, tile, now)
        } else {
            orbs(dusk, target)
        }
        if (fight.secondPhase) {
            line(run, fight, tile, now)
        }
    }

    /** The cone: hits 25-32 whoever is still on it the tick after; prayer does not help. */
    private fun cone(run: GuardianRun, fight: EchoGuardianFight, tile: CoordGrid, now: Int) {
        val dusk = fight.dusk
        dusk.anim(guardian_seqs.dusk_enrage_attack_slash, CONE_SEQ_DELAY)
        for (player in instances.playersIn(run.instance)) {
            player.soundSynth(GuardiansExtraSynths.cone_a, delay = 15)
            player.soundSynth(GuardiansExtraSynths.cone_b, delay = 15)
        }
        val tiles = coneTiles(dusk.coords, dusk.size, tile).filter { onRoof(run, it.coords) }
        for (lit in tiles) {
            worldRepo.spotanimMap(guardian_spotanims.echo_cone, lit.coords, delay = lit.delay)
        }
        hitIfStill(run, fight, tiles, now) { player ->
            hurt(dusk, player, random.of(CONE_MIN..CONE_MAX))
        }
    }

    private fun orbs(dusk: Npc, target: Player) {
        val cap = NpcImpactListener { player, hit ->
            if (protects(player, varbits.protect_from_missiles)) {
                hit.damage = minOf(hit.damage, ORB_PRAYED)
            }
        }
        attacks.attack(dusk, target, ECHO_ORB_FIRST, onImpact = cap)
        attacks.attack(dusk, target, ECHO_ORB_SECOND, playAnim = false, onImpact = cap)
    }

    /**
     * Phase 2's line of flames towards the player: whoever is still on it the tick after takes two
     * hits of 15-20; the fire rises behind it tile by tile and stays [FIRE_TICKS].
     */
    private fun line(run: GuardianRun, fight: EchoGuardianFight, tile: CoordGrid, now: Int) {
        val dusk = fight.dusk
        val tiles = lineTiles(dusk.coords, dusk.size, tile).filter { onRoof(run, it.coords) }
        tiles.getOrNull(tiles.size / 2)?.let {
            worldRepo.soundArea(it.coords, GuardiansExtraSynths.cone_b, it.delay, 1, 10)
        }
        hitIfStill(run, fight, tiles, now) { player ->
            repeat(LINE_HITS) { hurt(dusk, player, random.of(LINE_MIN..LINE_MAX)) }
        }
        for (lit in tiles) {
            worldRepo.spotanimMap(guardian_spotanims.echo_line, lit.coords, delay = lit.delay)
            fight.at(now + 1 + lit.delay / CYCLES) { raiseFire(fight, lit.coords) }
        }
    }

    private fun raiseFire(fight: EchoGuardianFight, tile: CoordGrid) {
        val now = mapClock.cycle
        fight.flames.remove(tile)?.let { locRepo.del(it.loc, Int.MAX_VALUE) }
        val type = locTypes[guardian_locs.echo_fire]
        val loc =
            locRepo.add(tile, type, FIRE_TICKS + 1, LocAngle.West, LocShape.CentrepieceStraight)
        val flame = EchoGuardianFlame(loc, now)
        fight.flames[tile] = flame
        fight.at(now + FIRE_TICKS - 1) {
            if (fight.flames[tile] === flame) {
                worldRepo.locAnim(loc, guardian_seqs.echo_fire_end)
            }
        }
        fight.at(now + FIRE_TICKS) {
            if (fight.flames[tile] === flame) {
                fight.flames.remove(tile)
                locRepo.del(loc, Int.MAX_VALUE)
            }
        }
    }

    /** Whoever is still on one of [tiles] at the next fight tick is hit (shown the tick after). */
    private fun hitIfStill(
        run: GuardianRun,
        fight: EchoGuardianFight,
        tiles: List<EchoGuardianTile>,
        now: Int,
        hit: (Player) -> Unit,
    ) {
        val lit = tiles.map { it.coords }.toSet()
        fight.at(now + 1) {
            if (fight.dead) {
                return@at
            }
            for (player in instances.playersIn(run.instance)) {
                if (player.isValidTarget() && player.coords in lit) {
                    hit(player)
                }
            }
        }
    }

    /** Under Dusk's body: trampled, at most every [TRAMPLE_EVERY] ticks. */
    private fun trample(fight: EchoGuardianFight, inside: List<Player>, now: Int) {
        if (now - fight.trampleAt < TRAMPLE_EVERY) {
            return
        }
        val dusk = fight.dusk
        val under = inside.filter { offset(dusk.coords, dusk.size, it.coords).distance == 0 }
        if (under.isEmpty()) {
            return
        }
        fight.trampleAt = now
        for (player in under) {
            hurt(dusk, player, random.of(TRAMPLE_MIN..TRAMPLE_MAX))
            player.mes(TRAMPLE_MESSAGE)
        }
    }

    private fun minions(
        run: GuardianRun,
        fight: EchoGuardianFight,
        inside: List<Player>,
        now: Int,
    ) {
        val rate = if (fight.secondPhase) MINION_RATE_FAST else MINION_RATE
        val dawn = fight.dawn
        if (dawn != null && fight.dawnActive) {
            val aim = inside.minBy { dawn.distanceTo(it) }
            dawn.facePlayer(aim)
            if (now >= fight.dawnAt) {
                fight.dawnAt = now + rate
                stoneBlasts(run, fight, dawn, aim, now)
            }
        }
        val notDusk = fight.notDusk
        if (notDusk != null && fight.notDuskActive) {
            val aim = inside.minBy { notDusk.distanceTo(it) }
            notDusk.facePlayer(aim)
            if (now >= fight.notDuskAt) {
                fight.notDuskAt = now + rate
                rocks(run, fight, notDusk, aim, now)
            }
        }
    }

    /** Three blasts: one on [target]'s tile at the end of the last tick, two within 2 tiles. */
    private fun stoneBlasts(
        run: GuardianRun,
        fight: EchoGuardianFight,
        dawn: Npc,
        target: Player,
        now: Int,
    ) {
        dawn.anim(guardian_seqs.dawn_attack_stun)
        val centre = fight.lastTiles[target] ?: target.coords
        val tiles = arrayListOf(centre)
        var tries = 0
        while (tiles.size < BLASTS && tries++ < RANDOM_TRIES) {
            val dx = random.of(-BLAST_RANGE..BLAST_RANGE)
            val dz = random.of(-BLAST_RANGE..BLAST_RANGE)
            val tile = centre.translate(dx, dz)
            if (onRoof(run, tile) && tile !in tiles) {
                tiles += tile
            }
        }
        for (tile in tiles) {
            val flight =
                worldRepo.projAnim(
                    dawn,
                    tile,
                    guardian_spotanims.echo_stone,
                    guardian_projanims.echo_blast,
                )
            val end = flight.clientCycles
            worldRepo.spotanimMap(blastShadow(end), tile)
            worldRepo.soundArea(tile, GuardiansExtraSynths.stone_blast, end, 1, 10)
            worldRepo.spotanimMap(
                guardian_spotanims.windwave_impact,
                tile,
                height = BLAST_IMPACT_HEIGHT,
                delay = end,
            )
            fight.strikes += EchoGuardianStrike(tile, now + maxOf(1, end / CYCLES), stone = true)
        }
    }

    /** The shortest recorded shadow that lasts until a blast landing at [end] cycles. */
    private fun blastShadow(end: Int) =
        when {
            end <= 90 -> guardian_spotanims.shadow_90
            end <= 120 -> guardian_spotanims.shadow_120
            else -> guardian_spotanims.debris_shadow
        }

    /**
     * 9-11 rocks as the normal rockfall falls: three within 3 tiles of [target], the rest anywhere.
     */
    private fun rocks(
        run: GuardianRun,
        fight: EchoGuardianFight,
        notDusk: Npc,
        target: Player,
        now: Int,
    ) {
        notDusk.anim(guardian_seqs.dusk_attack_forcefield)
        val base = target.coords
        val tiles = LinkedHashSet<CoordGrid>()
        var tries = 0
        while (tiles.size < ROCKS_AIMED && tries++ < RANDOM_TRIES) {
            val dx = random.of(-ROCKS_AIMED_RANGE..ROCKS_AIMED_RANGE)
            val dz = random.of(-ROCKS_AIMED_RANGE..ROCKS_AIMED_RANGE)
            val tile = base.translate(dx, dz)
            if (onRoof(run, tile)) {
                tiles += tile
            }
        }
        val count = random.of(ROCKS_MIN..ROCKS_MAX)
        tries = 0
        while (tiles.size < count && tries++ < RANDOM_TRIES) {
            randomFloor(run)?.let { tiles += it }
        }
        for (tile in tiles) {
            val speed = ROCK_SPEEDS[random.of(ROCK_SPEEDS.size)]
            worldRepo.spotanimMap(speed.shadow, tile)
            worldRepo.soundArea(tile, GuardiansExtraSynths.rockfall, speed.ticks * CYCLES, 1, 4)
            val flight =
                ProjAnim.fromCoordToCoord(
                    tile.translate(-1, -1),
                    tile,
                    guardian_spotanims.debris.id,
                    projAnimTypes[speed.flight],
                )
            worldRepo.projAnim(flight)
            fight.strikes += EchoGuardianStrike(tile, now + speed.ticks, stone = false)
        }
    }

    /**
     * Blasts and rocks landing. A blast traps whoever was on its tile at the end of the tick before
     * and still is; a rock hits whoever was on its tile at the end of the tick before.
     */
    private fun landStrikes(fight: EchoGuardianFight, inside: List<Player>, now: Int) {
        if (fight.strikes.isEmpty()) {
            return
        }
        val due = fight.strikes.filter { now >= it.landsAt }
        fight.strikes.removeAll(due.toSet())
        for (strike in due) {
            for (player in inside) {
                val before = fight.lastTiles[player] ?: player.coords
                if (before != strike.tile) {
                    continue
                }
                if (strike.stone) {
                    if (player.coords != strike.tile) {
                        continue
                    }
                    val source = fight.dawn ?: fight.dusk
                    val damage =
                        if (protects(player, varbits.protect_from_missiles)) STONE_PRAYED
                        else random.of(0..STONE_MAX)
                    hurt(source, player, damage)
                    player.freeze(STONE_FREEZE_TICKS)
                    player.spotanim(guardian_spotanims.stoning_impact)
                    player.mes(TRAPPED_MESSAGE)
                } else {
                    val source = fight.notDusk ?: fight.dusk
                    hurt(source, player, random.of(ROCK_MIN..ROCK_MAX))
                    stun(player, ROCK_STUN_TICKS)
                    player.mes(KNOCKED_OUT_MESSAGE)
                }
            }
        }
    }

    /** Whether [tile] (inside [run]'s copy) is on the roof's open floor. */
    private fun onRoof(run: GuardianRun, tile: CoordGrid): Boolean {
        val sw = run.real(CoordGrid(GuardianArena.FLOOR_X.first, GuardianArena.FLOOR_Z.first, 0))
        return tile.level == sw.level &&
            tile.x - sw.x in 0 until GuardianArena.FLOOR_X.count() &&
            tile.z - sw.z in 0 until GuardianArena.FLOOR_Z.count()
    }

    private fun GuardianRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    private fun clearEchoGround(fight: EchoGuardianFight) {
        for (flame in fight.flames.values) {
            locRepo.del(flame.loc, Int.MAX_VALUE)
        }
        fight.flames.clear()
        fight.strikes.clear()
        fight.clearEvents()
    }

    /** One of the rockfall's four speeds: its flight, the ticks it takes, and its shadow. */
    class RockSpeed(
        val ticks: Int,
        val flight: org.rsmod.game.type.proj.ProjAnimType,
        val shadow: org.rsmod.game.type.spot.SpotanimType,
    )

    companion object {
        private const val CYCLES = 30
        private const val RANDOM_TRIES = 80
        private const val SOUTH = 0

        /** Recorded: his first attack 6 ticks after the arrival, then one every 6. */
        const val FIRST_ATTACK_TICKS = 6
        const val ATTACK_RATE = 6

        /** Recorded: his first attack after the leap 9-14 ticks on (11 in 8 of 19). */
        const val AFTER_LEAP_TICKS = 11

        /**
         * Recorded: Dawn on the hit that takes Dusk below 90%, Definitely Not Dusk below about 65%
         * (the Raging Echoes wiki: 60%), phase 2 below a third (the wiki: 30%).
         */
        const val DAWN_BELOW_PERCENT = 90
        const val NOT_DUSK_BELOW_PERCENT = 65
        const val SECOND_PHASE_BELOW = 3

        /**
         * Recorded: each moves off its plinth 4 ticks after it appears (4 tiles, a tile a tick),
         * can be hurt 8 ticks after it appears, and first attacks 8 (Dawn) or 4 (Definitely Not
         * Dusk) ticks after that. Wiki: every 12 ticks, every 6 from phase 2.
         */
        const val PERCH_MOVE_TICKS = 4
        const val PERCH_STEPS = 4
        const val ACTIVE_TICKS = 8
        const val DAWN_FIRST_ATTACK_TICKS = 8
        const val NOT_DUSK_FIRST_ATTACK_TICKS = 4
        const val MINION_RATE = 12
        const val MINION_RATE_FAST = 6

        /** Recorded: the angles they hold on their perches. */
        const val DAWN_ANGLE = 469
        const val NOT_DUSK_ANGLE = 1593

        /** The cone (recorded shape and timing; wiki damage, no prayer). */
        const val CONE_SEQ_DELAY = 15
        const val CONE_ROW_DELAY = 10
        const val CONE_MIN = 25
        const val CONE_MAX = 32

        /** Wiki (Raging Echoes): 21 each, 10 through Protect from Missiles. */
        const val ORB_MAX = 21
        const val ORB_PRAYED = 10

        /**
         * Phase 2's line (recorded): 8 steps, every tile within 0.71 of the ray, 10 cycles a step;
         * the fire rises 1 + delay/30 ticks on and stays 15; two hits of 15-20 (the user's call:
         * the recordings, not the wiki's "20 x 4").
         */
        const val LINE_LENGTH = 8
        const val LINE_WIDTH = 0.71
        const val LINE_STEP_DELAY = 10
        const val LINE_HITS = 2
        const val LINE_MIN = 15
        const val LINE_MAX = 20
        const val FIRE_TICKS = 15

        /** Wiki: up to 32. tsps's guesses: at least 20, at most every 4 ticks. */
        const val TRAMPLE_MIN = 20
        const val TRAMPLE_MAX = 32
        const val TRAMPLE_EVERY = 4

        /** Wiki: three blasts, up to 12 (1 through Protect from Missiles), frozen 4 ticks. */
        const val BLASTS = 3
        const val BLAST_RANGE = 2
        const val BLAST_IMPACT_HEIGHT = 124
        const val STONE_MAX = 12
        const val STONE_PRAYED = 1
        const val STONE_FREEZE_TICKS = 4

        /** Recorded: 9-11 rocks, three near the player. Wiki: 10-17 and a 12-tick stun. */
        const val ROCKS_AIMED = 3
        const val ROCKS_AIMED_RANGE = 3
        const val ROCKS_MIN = 9
        const val ROCKS_MAX = 11
        const val ROCK_MIN = 10
        const val ROCK_MAX = 17
        const val ROCK_STUN_TICKS = 12

        /** Recorded: the leap (90 cycles), the fling (81 cycles, 3 ticks), the bell 2 ticks on. */
        const val LEAP_CYCLES = 90
        const val FLUNG_CYCLES = 81
        const val FLUNG_TICKS = 3
        const val BELL_AFTER_TICKS = 2
        const val FLUNG_SAY = "Arghhh!"

        /**
         * Recorded: Dusk's smash 3 ticks into his death and gone at 7, with the kill; the others a
         * tick after him, Dawn's smash a tick after her death, Dawn gone 5 ticks after it starts,
         * Definitely Not Dusk 4.
         */
        const val DUSK_SMASH_TICKS = 3
        const val DUSK_GONE_TICKS = 7
        const val OTHERS_AFTER_TICKS = 1
        const val DAWN_SMASH_AFTER_TICKS = 1
        const val DAWN_GONE_AFTER_TICKS = 5
        const val NOT_DUSK_GONE_AFTER_TICKS = 4

        const val ECHO_ENTER_MESSAGE =
            "The echo orb hums as you step onto the roof. Something changed waits in the middle."
        const val ECHO_BELL_MESSAGE = "The bell hangs silent while the Echo walks the roof."
        const val TRAMPLE_MESSAGE = "You get trampled under Dusk's massive body."
        const val TRAPPED_MESSAGE = "You have been trapped in stone!"

        val ROCK_SPEEDS =
            listOf(
                RockSpeed(6, guardian_projanims.echo_rock_6, guardian_spotanims.shadow_180),
                RockSpeed(7, guardian_projanims.echo_rock_7, guardian_spotanims.shadow_210),
                RockSpeed(8, guardian_projanims.echo_rock_8, guardian_spotanims.shadow_240),
                RockSpeed(9, guardian_projanims.echo_rock_9, guardian_spotanims.shadow_270),
            )

        val ECHO_ORB_FIRST =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = guardian_seqs.dusk_enrage_attack_ranged,
                projectile = guardian_spotanims.echo_orb,
                projanim = guardian_projanims.echo_orb_first,
                minHit = ORB_MAX,
                maxHit = ORB_MAX,
                typeless = true,
            )

        val ECHO_ORB_SECOND =
            ECHO_ORB_FIRST.copy(minHit = 0, projanim = guardian_projanims.echo_orb_second)

        /** How far [tile] is outside a footprint on each axis (0 within its span). */
        class Offset(val dx: Int, val dz: Int) {
            val distance: Int
                get() = max(abs(dx), abs(dz))
        }

        fun offset(sw: CoordGrid, size: Int, tile: CoordGrid): Offset {
            fun along(value: Int, low: Int): Int =
                when {
                    value < low -> value - low
                    value > low + size - 1 -> value - (low + size - 1)
                    else -> 0
                }
            return Offset(along(tile.x, sw.x), along(tile.z, sw.z))
        }

        /** Beside one of the footprint's sides (not diagonal): where Dusk uses the cone. */
        fun besideSide(sw: CoordGrid, size: Int, tile: CoordGrid): Boolean {
            val off = offset(sw, size, tile)
            return off.distance == 1 && (off.dx == 0 || off.dz == 0)
        }

        /**
         * The cone's tiles for a player beside a side at [tile] (recorded): a row of 3 then a row
         * of 5 centred on them, 10 cycles apart; beside a corner tile, a fan of 2, 3 and 4 tiles
         * out of that corner.
         */
        fun coneTiles(sw: CoordGrid, size: Int, tile: CoordGrid): List<EchoGuardianTile> {
            val off = offset(sw, size, tile)
            val nx = off.dx.sign
            val nz = off.dz.sign
            val horizontal = nz != 0
            val along = if (horizontal) tile.x else tile.z
            val low = if (horizontal) sw.x else sw.z
            val high = low + size - 1
            fun outside(side: Int, base: Int, out: Int): Int =
                if (side < 0) base - out else base + size - 1 + out
            val tiles = ArrayList<EchoGuardianTile>()
            if (along in (low + 1) until high) {
                for (out in 1..2) {
                    for (a in along - out..along + out) {
                        val coords =
                            if (horizontal) CoordGrid(a, outside(nz, sw.z, out), tile.level)
                            else CoordGrid(outside(nx, sw.x, out), a, tile.level)
                        tiles += EchoGuardianTile(coords, CONE_ROW_DELAY * out)
                    }
                }
                return tiles
            }
            val cornerX = if (horizontal) along else if (nx < 0) sw.x else sw.x + size - 1
            val cornerZ = if (horizontal) (if (nz < 0) sw.z else sw.z + size - 1) else along
            val sx = if (horizontal) (if (along == low) -1 else 1) else nx
            val sz = if (horizontal) nz else if (along == low) -1 else 1
            for (ring in 1..3) {
                for (i in 0..ring) {
                    val coords = CoordGrid(cornerX + sx * i, cornerZ + sz * (ring - i), tile.level)
                    tiles += EchoGuardianTile(coords, CONE_ROW_DELAY * ring)
                }
            }
            return tiles
        }

        /**
         * Phase 2's line (recorded): from the middle tile of Dusk nearest the player towards them,
         * every tile within [LINE_WIDTH] of that ray up to [LINE_LENGTH] steps out, each timed by
         * its Chebyshev distance from the start, so a diagonal line is two or three tiles wide.
         */
        fun lineTiles(sw: CoordGrid, size: Int, tile: CoordGrid): List<EchoGuardianTile> {
            val middle = (size - 1) / 2
            val sx = sw.x + if (tile.x - sw.x <= middle) middle else middle + 1
            val sz = sw.z + if (tile.z - sw.z <= middle) middle else middle + 1
            val dx = (tile.x - sx).toDouble()
            val dz = (tile.z - sz).toDouble()
            val span = hypot(dx, dz).takeIf { it > 0.0 } ?: 1.0
            val ux = dx / span
            val uz = dz / span
            val tiles = ArrayList<EchoGuardianTile>()
            for (rx in -LINE_LENGTH..LINE_LENGTH) {
                for (rz in -LINE_LENGTH..LINE_LENGTH) {
                    val steps = max(abs(rx), abs(rz))
                    if (steps >= LINE_LENGTH || rx * ux + rz * uz < 0) {
                        continue
                    }
                    if (abs(rz * ux - rx * uz) > LINE_WIDTH) {
                        continue
                    }
                    val coords = CoordGrid(sx + rx, sz + rz, tile.level)
                    tiles += EchoGuardianTile(coords, LINE_STEP_DELAY * steps)
                }
            }
            return tiles.sortedBy { it.delay }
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
    private val players: PlayerList,
    private val participants: EchoParticipantRewards,
) {
    fun give(hero: Player, died: Npc, dropAt: CoordGrid) {
        val promise = EchoPromises.GROTESQUE_GUARDIANS
        EchoPromises.countKill(hero, promise)
        eventBus.publish(EchoBossKilled(hero, EchoBosses.GROTESQUE_GUARDIANS))
        // Everyone else who damaged Dusk (Echo) gets its uniques too (the hero's come from the
        // roll).
        for (entry in died.heroPoints.toMutableList()) {
            val player = players.firstOrNull { it.uuid == entry.uuid } ?: continue
            if (player !== hero) {
                participants.giveMissing(player, promise, died, dropAt)
            }
        }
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
