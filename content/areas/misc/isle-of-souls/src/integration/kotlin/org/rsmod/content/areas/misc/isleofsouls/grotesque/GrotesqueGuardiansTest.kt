package org.rsmod.content.areas.misc.isleofsouls.grotesque

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.hit.queueHit
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromiseScript
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.content.skills.slayer.scripts.SlayerFinishing
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

class GrotesqueGuardiansTest {
    private object GuardianModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(GrotesqueGuardians::class.java).`in`(Scopes.SINGLETON)
            bind(EchoGrotesqueGuardians::class.java).`in`(Scopes.SINGLETON)
            bind(GuardianScript::class.java).`in`(Scopes.SINGLETON)
            bind(SlayerTowerScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val guardians: GrotesqueGuardians,
        val echo: EchoGrotesqueGuardians,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val collision: CollisionFlagMap,
        val hitModifier: NpcHitModifier,
        val locRepo: LocRepository,
        val eventBus: EventBus,
    )

    /** alice and bob, one team, on a roof (the normal one, or the Echo's) before the bell. */
    private fun GameTestState.runGuardianTest(
        enter: Boolean = true,
        echo: Boolean = false,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            GuardianModule,
            GuardianScript::class,
            SlayerTowerScript::class,
            GuardianItemsScript::class,
            SlayerFinishing::class,
            EchoPromiseScript::class,
            LeagueEchoTasks::class,
            LeagueKillTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            NpcDeathScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 951L
            alice.observerUUID = 951L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 952L
            bob.observerUUID = 952L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                val director = if (echo) deps.echo else deps.guardians
                director.enter(alice)
                director.enter(bob)
            }
            body(deps, alice, bob)
        }

    private fun GameTestScope.topUp(vararg players: Player) {
        for (each in players) {
            each.stats[stats.hitpoints] = 99
            each.stats[stats.prayer] = 99
        }
    }

    private fun GameTestScope.until(
        what: String,
        vararg players: Player,
        timeout: Int = 60,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(*players)
            advance()
        }
    }

    private fun GuardianRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    /** Rings the bell (quick start) and waits for the pair. */
    private fun GameTestScope.fight(deps: Deps, alice: Player, bob: Player): GuardianRun {
        val run = checkNotNull(deps.guardians.runOf(alice))
        assertNull(deps.guardians.ring(alice, quick = true))
        until("the pair wake", alice, bob) { run.fight.phase == GuardianPhase.One }
        advance(ticks = 2)
        return run
    }

    private fun Deps.hit(npc: Npc, player: Player, damage: Int, type: HitType = HitType.Typeless) {
        npc.queueHit(player, 1, type, damage, hitModifier)
    }

    private fun GuardianRun.dusk(): Npc = checkNotNull(fight.dusk)

    private fun GuardianRun.dawn(): Npc = checkNotNull(fight.dawn)

    /** Takes the fight to phase 2: Dawn to half. */
    private fun GameTestScope.toPhaseTwo(deps: Deps, run: GuardianRun, alice: Player, bob: Player) {
        deps.hit(run.dawn(), alice, 400)
        until("Dawn flies off", alice, bob) { run.fight.phase == GuardianPhase.Two }
    }

    /** Takes the fight to phase 3: Dusk to 55%, then the lightning. */
    private fun GameTestScope.toPhaseThree(
        deps: Deps,
        run: GuardianRun,
        alice: Player,
        bob: Player,
    ) {
        toPhaseTwo(deps, run, alice, bob)
        deps.hit(run.dusk(), alice, 250, HitType.Melee)
        until("the lightning", alice, bob) { run.fight.phase == GuardianPhase.Lightning }
        until("phase 3", alice, bob, timeout = 40) { run.fight.phase == GuardianPhase.Three }
    }

    // The roof ----------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the start and the guardians' spots are open floor`() =
        runGuardianTest { deps, alice, _ ->
            val run = checkNotNull(deps.guardians.runOf(alice))
            assertEquals(run.real(GuardianArena.start), alice.coords)
            val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
            fun open(spot: CoordGrid, size: Int, what: String) {
                val real = run.real(spot)
                for (dz in 0 until size) {
                    for (dx in 0 until size) {
                        val flags = deps.collision[real.x + dx, real.z + dz, real.level]
                        assertEquals(0, flags and blocked, "$what is blocked at +$dx,+$dz")
                    }
                }
            }
            open(GuardianArena.start, 1, "the start")
            open(GuardianArena.duskStart, 4, "Dusk's start")
            open(GuardianArena.dawnStart, 4, "Dawn's start")
            open(GuardianArena.duskLightning, 4, "Dusk's lightning spot")
            open(GuardianArena.dawnLightning, 4, "Dawn's lightning spot")
            open(GuardianArena.middle, 6, "the middle")
            open(GuardianArena.bellFront, 1, "the bell's front")
        }

    @Test
    fun GameTestState.`two teams get roofs of their own, and the Echo's is another`() =
        runGuardianTest { deps, alice, bob ->
            val carol = registerPlayer(player = Player().apply { username = "carol" })
            carol.uuid = 953L
            carol.observerUUID = 953L
            deps.echo.enter(carol)
            val first = checkNotNull(deps.guardians.runOf(alice))
            assertEquals(first, deps.guardians.runOf(bob))
            assertNull(deps.guardians.runOf(carol))
            assertNotNull(deps.echo.runOf(carol))
            assertEquals(EchoGuardianInstance.type, deps.echo.runOf(carol)?.instance?.type)
        }

    // The bell ----------------------------------------------------------------------------------

    @Test
    fun GameTestState
        .`the bell wakes the statues, then the pair fight, and cannot be rung again`() =
        runGuardianTest { deps, alice, bob ->
            val run = checkNotNull(deps.guardians.runOf(alice))
            assertEquals(GuardianPhase.Waiting, run.fight.phase)
            assertNull(deps.guardians.ring(alice, quick = false))
            assertEquals(2, run.statues.size)
            assertEquals(1, alice.vars[guardian_varbits.dusk_statue_hidden])
            until("the pair wake", alice, bob, timeout = GrotesqueGuardians.CUTSCENE_TICKS + 4) {
                run.fight.phase == GuardianPhase.One
            }
            assertTrue(run.statues.isEmpty())
            assertEquals(guardian_npcs.dusk_defensive.id, run.dusk().type.id)
            assertEquals(guardian_npcs.dawn.id, run.dawn().type.id)
            assertEquals(GrotesqueGuardians.BUSY_MESSAGE, deps.guardians.ring(bob, quick = false))
        }

    // Phases ------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`Dusk behind his wing takes nothing, Dawn stops at half and flies off`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            val dusk = run.dusk()
            deps.hit(dusk, alice, 50, HitType.Melee)
            advance(ticks = 2)
            assertEquals(450, dusk.hitpoints, "Dusk is behind his wing")

            val dawn = run.dawn()
            deps.hit(dawn, alice, 400, HitType.Ranged)
            until("Dawn flies off", alice, bob) { run.fight.phase == GuardianPhase.Two }
            assertEquals(225, run.fight.dawnHitpoints, "Dawn never drops below half in phase 1")
            assertNull(run.fight.dawn)
            assertEquals(guardian_npcs.dusk_attacking.id, dusk.visType.id)
            advance(ticks = GrotesqueGuardians.DAWN_FLY_UP_TICKS + 1)
            assertFalse(dawn.isSlotAssigned, "she is gone once she has flown up")
        }

    @Test
    fun GameTestState.`out in the open Dusk is hurt by melee only`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            toPhaseTwo(deps, run, alice, bob)
            val dusk = run.dusk()
            assertTrue(deps.guardians.meleeOnly(dusk))
            deps.hit(dusk, alice, 30, HitType.Ranged)
            deps.hit(dusk, alice, 30, HitType.Magic)
            advance(ticks = 2)
            assertEquals(450, dusk.hitpoints)
            deps.hit(dusk, alice, 30, HitType.Melee)
            advance(ticks = 2)
            assertEquals(420, dusk.hitpoints)
        }

    @Test
    fun GameTestState.`at 55% Dusk flies west, Dawn comes back and the lightning hurts`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            toPhaseTwo(deps, run, alice, bob)
            deps.hit(run.dusk(), alice, 250, HitType.Melee)
            until("the lightning", alice, bob) { run.fight.phase == GuardianPhase.Lightning }
            assertEquals(run.real(GuardianArena.duskLightning), run.dusk().coords)
            // Dawn comes back with what she had (she may have healed a point since).
            assertTrue(run.dawn().hitpoints in 225..227, "${run.dawn().hitpoints}")
            assertEquals(guardian_npcs.dusk_defensive_3.id, run.dusk().visType.id)
            // One circle always comes down under each player.
            val before = alice.stats[stats.hitpoints]
            until("alice is hurt by the lightning", bob, timeout = 10) {
                alice.stats[stats.hitpoints] < before
            }
            topUp(alice)
            until("phase 3", alice, bob, timeout = 40) { run.fight.phase == GuardianPhase.Three }
            assertTrue(run.fight.vortices.isEmpty())
        }

    @Test
    fun GameTestState.`phase 3 sends three spheres, absorbed ones go and the rest heal Dawn 90`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            toPhaseThree(deps, run, alice, bob)
            until("the spheres", alice, bob, timeout = 5) { run.fight.spheres.isNotEmpty() }
            val spheres = run.fight.spheres.toList()
            assertTrue(spheres.size in 1..GrotesqueGuardians.SPHERES)
            val taken = spheres.first().loc.coords
            assertTrue(deps.guardians.absorb(alice, taken))
            assertTrue(run.fight.spheres.none { it.loc.coords == taken })
            val dawn = run.dawn()
            val before = dawn.hitpoints
            val left = spheres.size - 1
            until("the rest reach Dawn", alice, bob, timeout = 60) {
                run.fight.spheres.isEmpty() && run.fight.sphereFlights.isEmpty()
            }
            advance()
            assertEquals(minOf(450, before + left * GrotesqueGuardians.SPHERE_HEAL), dawn.hitpoints)
        }

    @Test
    fun GameTestState.`a granite hammer finishes Dawn, and Dusk takes her essence and imprisons`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            toPhaseThree(deps, run, alice, bob)
            val dusk = run.dusk()
            val dawn = run.dawn()
            dawn.hitpoints = 20
            // Without a hammer she stops at 1.
            deps.hit(dawn, alice, 30, HitType.Ranged)
            advance(ticks = 2)
            assertEquals(1, dawn.hitpoints)
            alice.inv[0] = InvObj(guardian_objs.granite_hammer)
            val duskHp = dusk.hitpoints
            deps.hit(dawn, alice, 5, HitType.Ranged)
            until("Dusk takes her essence", alice, bob, timeout = 20) {
                run.fight.phase == GuardianPhase.Four
            }
            val enraged = run.dusk()
            assertEquals(guardian_npcs.dusk_enraged.id, enraged.type.id)
            // He keeps his hitpoints (and may have healed one back meanwhile).
            assertTrue(enraged.hitpoints in duskHp..duskHp + 2, "${enraged.hitpoints} vs $duskHp")
            val shieldedHp = enraged.hitpoints
            assertEquals(run.real(GuardianArena.middle), enraged.coords)
            val prison = checkNotNull(run.fight.prison) { "the first prison" }
            assertTrue(prison.first)
            assertEquals(prison.centre, prison.player.coords)
            deps.hit(enraged, alice, 40, HitType.Melee)
            advance(ticks = 2)
            assertTrue(enraged.hitpoints >= shieldedHp, "shielded during the first prison")
        }

    @Test
    fun GameTestState.`a player left in the prison burns and Dusk heals`() =
        runGuardianTest { deps, alice, bob ->
            val run = fight(deps, alice, bob)
            toPhaseThree(deps, run, alice, bob)
            alice.inv[0] = InvObj(guardian_objs.granite_hammer)
            run.dawn().hitpoints = 5
            deps.hit(run.dawn(), alice, 5, HitType.Ranged)
            until("phase 4", alice, bob, timeout = 20) { run.fight.phase == GuardianPhase.Four }
            val dusk = run.dusk()
            dusk.hitpoints = 100
            val prison = checkNotNull(run.fight.prison)
            val victim = prison.player
            val before = victim.stats[stats.hitpoints]
            // Nobody tops them up: they stand still in the cell.
            advance(ticks = GrotesqueGuardians.PRISON_TICKS + 2)
            assertNull(run.fight.prison)
            assertTrue(victim.stats[stats.hitpoints] < before, "burned")
            assertTrue(dusk.hitpoints > 100, "Dusk fed on it")
        }

    @Test
    fun GameTestState.`killing Dusk drops his table, counts the kill, and the bell works again`() =
        runGuardianTest { deps, alice, bob ->
            val dust =
                DropTable(
                    "test",
                    always = listOf(DropStack(objTypes[guardian_objs.granite_dust], 50, 50)),
                )
            deps.dropTables.replaceAll(mapOf(guardian_npcs.dusk_enraged.id to dust))
            val run = fight(deps, alice, bob)
            toPhaseThree(deps, run, alice, bob)
            alice.inv[0] = InvObj(guardian_objs.granite_hammer)
            run.dawn().hitpoints = 5
            deps.hit(run.dawn(), alice, 5, HitType.Ranged)
            until("phase 4", alice, bob, timeout = 20) { run.fight.phase == GuardianPhase.Four }
            until("the first prison ends", alice, bob, timeout = 10) { run.fight.prison == null }
            val dusk = run.dusk()
            val centre = dusk.coords.translate(dusk.size / 2, dusk.size / 2)
            dusk.heroPoints(alice, 500)
            dusk.hitpoints = 8
            deps.hit(dusk, alice, 5, HitType.Melee)
            until("the drops", alice, bob, timeout = 20) {
                objRepo.findAll(centre).toList().isNotEmpty()
            }
            assertTrue(objRepo.findAll(centre).any { it.type == guardian_objs.granite_dust.id })
            assertEquals(1, alice.vars[guardian_varps.total_kills])
            assertEquals(1, bob.vars[guardian_varps.total_kills])
            assertTrue(deps.tracker.isComplete(alice, 949), "Defeat the Grotesque Guardians")
            assertEquals(GuardianPhase.Waiting, run.fight.phase)
            assertEquals(WaveState.WaitingForNextWave, run.state)
            assertEquals(0, alice.vars[guardian_varbits.dusk_statue_hidden], "statues are back")
            assertNull(deps.guardians.ring(alice, quick = true))
        }

    // The Echo ----------------------------------------------------------------------------------

    /** The Echo's roof: Dusk (Echo) is already there as alice arrives (no bell). */
    private fun GameTestScope.echoFight(deps: Deps, alice: Player): GuardianRun {
        val run = checkNotNull(deps.echo.runOf(alice))
        checkNotNull(run.echo) { "Dusk (Echo) waits on arrival" }
        return run
    }

    /** Lets a fight tick record where everyone stands, then makes Dusk attack on the next one. */
    private fun GameTestScope.duskAttacksNext(fight: EchoGuardianFight) {
        advance()
        fight.attackAt = 0
    }

    private fun GameTestScope.hitpointsOf(vararg players: Player): List<Int> =
        players.map { it.stats[stats.hitpoints] }

    @Test
    fun GameTestState
        .`Dusk (Echo) waits north of the middle on arrival, with his look, and the bell is silent`() =
        runGuardianTest(echo = true) { deps, alice, _ ->
            val run = echoFight(deps, alice)
            val fight = checkNotNull(run.echo)
            val dusk = fight.dusk
            assertEquals(run.real(EchoGuardianInstance.arrival), alice.coords)
            assertEquals(run.real(EchoGuardianSpots.dusk), dusk.coords)
            assertEquals(EchoGuardianLook.DUSK_HITPOINTS, dusk.hitpoints)
            assertEquals(EchoGuardianLook.DUSK_NAME, dusk.nameOverride)
            assertEquals(listOf(EchoGuardianLook.DUSK_MODEL), dusk.bodyModels)
            assertEquals(EchoGuardianLook.DUSK_LEVEL, dusk.combatLevelOverride)
            assertEquals(EchoGrotesqueGuardians.ECHO_BELL_MESSAGE, deps.echo.ring(alice, false))
            val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
            val sw = run.real(EchoGuardianSpots.dusk)
            for (dz in 0 until 6) for (dx in 0 until 6) {
                val flags = deps.collision[sw.x + dx, sw.z + dz, sw.level]
                assertEquals(0, flags and blocked, "Dusk (Echo)'s spot is blocked at +$dx,+$dz")
            }
            // Every style hurts him.
            deps.hit(dusk, alice, 20, HitType.Ranged)
            advance(ticks = 2)
            assertTrue(dusk.hitpoints in 1055..1061, "20 off: ${dusk.hitpoints}")
        }

    @Test
    fun GameTestState
        .`his first attack is 6 ticks in, and the cone hits only whoever stays on it`() =
        runGuardianTest(echo = true) { deps, alice, bob ->
            val run = echoFight(deps, alice)
            val fight = checkNotNull(run.echo)
            assertEquals(
                mapClock.cycle + EchoGrotesqueGuardians.FIRST_ATTACK_TICKS,
                fight.attackAt,
                "6 ticks after the arrival",
            )
            // Both beside his south side: whichever he aims at, the row of 3 covers both.
            val sw = fight.dusk.coords
            alice.placeAt(CoordGrid(sw.x + 2, sw.z - 1, sw.level))
            bob.placeAt(CoordGrid(sw.x + 3, sw.z - 1, sw.level))
            duskAttacksNext(fight)
            advance()
            // Bob steps off before the next tick; alice stays.
            bob.placeAt(CoordGrid(sw.x + 3, sw.z - 4, sw.level))
            val (aliceBefore, bobBefore) = hitpointsOf(alice, bob)
            advance(ticks = 3)
            val (aliceAfter, bobAfter) = hitpointsOf(alice, bob)
            val taken = aliceBefore - aliceAfter
            assertTrue(taken in EchoGrotesqueGuardians.CONE_MIN..EchoGrotesqueGuardians.CONE_MAX) {
                "the cone: $taken"
            }
            assertEquals(bobBefore, bobAfter, "stepped off in time")
        }

    @Test
    fun `the cone is a row of 3 then 5 off a side, and a fan of 2, 3 and 4 off a corner`() {
        val sw = CoordGrid(100, 100, 0)
        val side = EchoGrotesqueGuardians.coneTiles(sw, 6, CoordGrid(102, 99, 0))
        assertEquals(
            (101..103).map { CoordGrid(it, 99, 0) },
            side.filter { it.delay == 10 }.map { it.coords },
        )
        assertEquals(
            (100..104).map { CoordGrid(it, 98, 0) },
            side.filter { it.delay == 20 }.map { it.coords },
        )
        val corner = EchoGrotesqueGuardians.coneTiles(sw, 6, CoordGrid(100, 99, 0))
        assertEquals(
            listOf(2, 3, 4),
            listOf(10, 20, 30).map { d -> corner.count { it.delay == d } },
        )
        assertTrue(corner.any { it.coords == CoordGrid(100, 99, 0) }, "the player's own tile")
        assertTrue(EchoGrotesqueGuardians.besideSide(sw, 6, CoordGrid(102, 99, 0)))
        assertFalse(EchoGrotesqueGuardians.besideSide(sw, 6, CoordGrid(99, 99, 0)), "diagonal")
        assertFalse(EchoGrotesqueGuardians.besideSide(sw, 6, CoordGrid(102, 98, 0)), "2 away")
    }

    @Test
    fun `the line of fire runs 8 steps from his middle and is wider on a diagonal`() {
        val sw = CoordGrid(100, 100, 0)
        val south = EchoGrotesqueGuardians.lineTiles(sw, 6, CoordGrid(102, 95, 0))
        assertEquals((0..7).map { CoordGrid(102, 102 - it, 0) }, south.map { it.coords })
        assertEquals((0..7).map { it * 10 }, south.map { it.delay })
        val diagonal = EchoGrotesqueGuardians.lineTiles(sw, 6, CoordGrid(108, 108, 0))
        for (step in 0..7) {
            assertTrue(diagonal.any { it.coords == CoordGrid(103 + step, 103 + step, 0) })
        }
        assertTrue(diagonal.size > 8, "two or three wide: ${diagonal.size}")
        assertTrue(diagonal.all { abs(it.coords.x - it.coords.z) <= 1 })
    }

    @Test
    fun GameTestState
        .`Dawn comes below 90%, perches and joins 8 ticks later, Not Dusk below 65%`() =
        runGuardianTest(echo = true) { deps, alice, bob ->
            val run = echoFight(deps, alice)
            val fight = checkNotNull(run.echo)
            val dusk = fight.dusk
            deps.hit(dusk, alice, 100, HitType.Melee)
            advance(ticks = 2)
            assertNull(fight.dawn, "still at 90% or more")
            deps.hit(dusk, alice, 20, HitType.Melee)
            until("Dawn (Echo) appears", alice, bob, timeout = 5) { fight.dawn != null }
            val dawn = checkNotNull(fight.dawn)
            val plinth = run.real(EchoGuardianSpots.dawnAppears)
            assertEquals(plinth, dawn.coords)
            assertEquals(guardian_npcs.dawn_spawn.id, dawn.visType.id, "not attackable yet")
            assertEquals(EchoGuardianLook.DAWN_NAME, dawn.nameOverride)
            assertEquals(1, alice.vars[guardian_varbits.dawn_statue_hidden])
            assertNull(fight.notDusk)
            until("Dawn perches", alice, bob, timeout = 6) { dawn.coords != plinth }
            assertEquals(plinth.translate(-4, 0), dawn.coords)
            until("Dawn joins", alice, bob, timeout = 6) { fight.dawnActive }
            assertEquals(guardian_npcs.dawn.id, dawn.visType.id)
            assertEquals(listOf(EchoGuardianLook.DAWN_MODEL), dawn.bodyModels)

            deps.hit(dusk, alice, 280, HitType.Melee)
            until("Definitely Not Dusk appears", alice, bob, timeout = 5) { fight.notDusk != null }
            val notDusk = checkNotNull(fight.notDusk)
            assertEquals(run.real(EchoGuardianSpots.notDuskAppears), notDusk.coords)
            assertEquals(EchoGuardianLook.NOT_DUSK_NAME, notDusk.nameOverride)
            assertEquals(listOf(EchoGuardianLook.NOT_DUSK_MODEL), notDusk.bodyModels)
            assertEquals(1, alice.vars[guardian_varbits.dusk_statue_hidden])
            assertFalse(fight.secondPhase)
            until("Definitely Not Dusk joins", alice, bob, timeout = 10) { fight.notDuskActive }
            assertEquals(guardian_npcs.dusk_attacking.id, notDusk.visType.id)
            assertEquals(EchoGuardianLook.NOT_DUSK_STATS.hitpoints, notDusk.hitpoints)
        }

    @Test
    fun GameTestState
        .`below a third Dusk leaps south, flings his target to the bell, and sends lines of fire`() =
        runGuardianTest(echo = true) { deps, alice, bob ->
            val run = echoFight(deps, alice)
            val fight = checkNotNull(run.echo)
            val dusk = fight.dusk
            dusk.hitpoints = 400
            deps.hit(dusk, alice, 60, HitType.Melee)
            until("phase 2", alice, bob, timeout = 5) { fight.secondPhase }
            assertEquals(run.real(EchoGuardianSpots.duskSecondPhase), dusk.coords)
            val bell = run.real(EchoGuardianSpots.flungTo)
            assertTrue(alice.coords == bell || bob.coords == bell, "one is flung to the bell")

            // Alice south of him, in line with his middle; bob far off by the bell.
            val sw = dusk.coords
            alice.placeAt(CoordGrid(sw.x + 2, sw.z - 3, sw.level))
            bob.placeAt(bell)
            advance(ticks = EchoGrotesqueGuardians.FLUNG_TICKS)
            duskAttacksNext(fight)
            val (before) = hitpointsOf(alice)
            advance(ticks = 3)
            val (after) = hitpointsOf(alice)
            val least = EchoGrotesqueGuardians.LINE_HITS * EchoGrotesqueGuardians.LINE_MIN
            assertTrue(before - after >= least, "two flame hits: ${before - after}")
            until("the fire rises", alice, bob, timeout = 4) { fight.flames.isNotEmpty() }
            assertTrue(fight.flames.keys.all { it.x == sw.x + 2 }, "a straight line south")
        }

    @Test
    fun GameTestState
        .`killing Dusk (Echo) takes the others, and 7 ticks later counts an echo kill with the gloves`() =
        runGuardianTest(echo = true) { deps, alice, bob ->
            val nothing = DropTable("echo")
            deps.dropTables.replaceAll(mapOf(guardian_npcs.dawn_spawn.id to nothing))
            VarPlayerIntMapSetter.set(
                alice,
                guardian_varps.echo_kills,
                EchoPromises.GROTESQUE_GUARDIANS.promisedKill - 1,
            )
            val run = echoFight(deps, alice)
            val fight = checkNotNull(run.echo)
            val dusk = fight.dusk
            deps.hit(dusk, alice, 120, HitType.Melee)
            until("Dawn (Echo) joins", alice, bob, timeout = 12) { fight.dawnActive }
            val centre = dusk.coords.translate(dusk.size / 2, dusk.size / 2)
            dusk.heroPoints(alice, 900)
            deps.hit(dusk, alice, EchoGuardianLook.DUSK_HITPOINTS, HitType.Melee)
            until("Dusk (Echo) goes down", alice, bob, timeout = 4) { fight.dead }
            assertTrue(fight.dawnDown, "Dawn dies with him")
            assertNull(fight.notDusk, "the killing hit wakes nobody")
            var ticks = 0
            until("the kill is counted", alice, bob, timeout = 12) {
                ticks++
                alice.vars[guardian_varps.echo_kills] == 50
            }
            assertTrue(ticks >= EchoGrotesqueGuardians.DUSK_GONE_TICKS - 1, "after $ticks ticks")
            assertNull(fight.dawn, "Dawn is gone")
            advance(ticks = 2)
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(guardian_objs.damned_gloves.id in dropped, "the gloves: $dropped")
            assertEquals(1, alice.vars[guardian_varps.echo_gloves])
            assertEquals(0, alice.vars[guardian_varps.total_kills], "not a Guardians kill")
            assertFalse(deps.tracker.isComplete(alice, 949))
            assertTrue(deps.tracker.isComplete(alice, 1790), "an echo boss killed")
            assertNull(run.echo, "the Echo is over until the next arrival")
        }

    // Items -------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`gargoyles drop the brittle key until the roof is unlocked`() =
        runGuardianTest(enter = false) { deps, alice, _ ->
            val gargoyle = npcTypes.values.first { it.name == GuardianItemsScript.GARGOYLE }
            val npc = Npc(gargoyle, alice.coords)
            fun keys(times: Int): Int {
                var count = 0
                repeat(times) {
                    val event = NpcDropEvents.Modify(npc, alice)
                    deps.eventBus.publish(event)
                    count += event.guaranteed.count { it.obj.id == guardian_objs.brittle_key.id }
                }
                return count
            }
            assertTrue(keys(3000) > 0, "1 in 150")
            VarPlayerIntMapSetter.set(alice, guardian_varbits.roof_unlocked, 1)
            assertEquals(0, keys(3000), "not once the roof is unlocked")
        }

    @Test
    fun GameTestState.`the brittle key unlocks the roof for good and the roof asks 75 Slayer`() =
        runGuardianTest(enter = false) { deps, alice, _ ->
            val front = SlayerTower.roofFront
            allocZoneCollision(front)
            alice.placeAt(front)
            val locked = placeMapLoc(CoordGrid(3426, 3542, 2), guardian_locs.roof_entrance_locked)
            alice.opLoc2(locked)
            advance(ticks = 4)
            assertEquals(0, alice.vars[guardian_varbits.roof_unlocked], "no key")

            alice.inv[0] = InvObj(guardian_objs.brittle_key)
            alice.opLoc2(locked)
            advance(ticks = 4)
            assertEquals(1, alice.vars[guardian_varbits.roof_unlocked])
            assertEquals(0, alice.inv.count(guardian_objs.brittle_key), "the key crumbles")

            // The open entrance stands on a spot of its own: a map loc put back where one was
            // removed counts as removed.
            val openAt = CoordGrid(3426, 3547, 2)
            allocZoneCollision(openAt)
            alice.placeAt(CoordGrid(3427, 3546, 2))
            val open = placeMapLoc(openAt, guardian_locs.roof_entrance_unlocked)
            alice.setBaseLevel(stats.slayer, 74)
            alice.stats[stats.slayer] = 74
            alice.opLoc1(open)
            advance(ticks = 4)
            assertNull(deps.guardians.runOf(alice), "74 Slayer")
            alice.setBaseLevel(stats.slayer, 75)
            alice.stats[stats.slayer] = 75
            alice.opLoc1(open)
            advance(ticks = 4)
            assertNotNull(deps.guardians.runOf(alice), "75 Slayer")
        }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo on the roof`() =
        runGuardianTest(enter = false) { deps, alice, bob ->
            val openAt = CoordGrid(3426, 3547, 2)
            allocZoneCollision(openAt)
            val open = placeMapLoc(openAt, guardian_locs.roof_entrance_unlocked)
            deps.echo.enter(alice)
            assertFalse(guardian_objs.orb in bob.inv)
            VarPlayerIntMapSetter.set(bob, guardian_varbits.roof_unlocked, 1)
            bob.setBaseLevel(stats.slayer, 75)
            bob.stats[stats.slayer] = 75
            bob.placeAt(CoordGrid(3427, 3546, 2))
            bob.opLoc1(open)
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 10)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's roof" }
            assertTrue(run === deps.echo.runOf(alice), "the same roof as alice")
            assertNull(deps.guardians.runOf(bob))
        }
}
