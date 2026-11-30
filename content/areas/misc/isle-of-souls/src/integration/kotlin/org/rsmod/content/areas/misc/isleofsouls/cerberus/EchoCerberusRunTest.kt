package org.rsmod.content.areas.misc.isleofsouls.cerberus

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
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
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.cerberus.EchoCerberus.EchoMove
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.masteries.LeagueMasteryTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromiseScript
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.seq.SeqTypeList
import org.rsmod.map.CoordGrid

class EchoCerberusRunTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Cerberus::class.java).`in`(Scopes.SINGLETON)
            bind(EchoCerberus::class.java).`in`(Scopes.SINGLETON)
            bind(CerberusScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val cerberus: Cerberus,
        val echo: EchoCerberus,
        val attacks: CerberusAttacks,
        val tracker: LeagueTaskTracker,
        val masteries: LeagueMasteryTasks,
        val dropTables: DropTables,
        val seqTypes: SeqTypeList,
    )

    /** alice and bob, one team, in the Echo's lair before she has sat down. */
    private fun GameTestState.runEchoTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            CerberusScript::class,
            EchoPromiseScript::class,
            LeagueKillTasks::class,
            LeagueEchoTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 401L
            alice.observerUUID = 401L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 402L
            bob.observerUUID = 402L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                deps.echo.enter(alice)
                deps.echo.enter(bob)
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
        timeout: Int = 400,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(*players)
            advance()
        }
    }

    private fun Deps.real(run: CerberusRun, normal: CoordGrid): CoordGrid = echo.real(run, normal)

    private fun GameTestScope.runWithSitter(deps: Deps, alice: Player, bob: Player): CerberusRun {
        val run = checkNotNull(deps.echo.runOf(alice))
        until("she sits down", alice, bob, timeout = 30) { run.sitter != null }
        advance(ticks = 2)
        return run
    }

    private fun GameTestScope.wake(deps: Deps, run: CerberusRun, alice: Player, bob: Player): Npc {
        alice.telejump(deps.real(run, IN_CHAMBER))
        until("she stands up", alice, bob, timeout = 30) {
            run.phase == CerberusPhase.Awake && run.boss != null
        }
        advance(ticks = 1)
        return checkNotNull(run.boss)
    }

    // Her types --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo's types have her name, stats and colours`() =
        runEchoTest(enter = false) { deps, _, _ ->
            val boss = npcTypes[cerberus_npcs.echo_boss]
            assertEquals(EchoCerberusLook.NAME, boss.name)
            assertEquals(EchoCerberusLook.HITPOINTS, boss.hitpoints)
            assertEquals(EchoCerberusLook.COMBAT_LEVEL, boss.vislevel)
            assertEquals(115, boss.defence)
            assertEquals(CerberusArena.SIZE, boss.size)
            assertEquals(listOf(EchoCerberusLook.MODEL), boss.models.toList())
            assertTrue(boss.recolS.isEmpty(), "the model has the colours")
            val sitter = npcTypes[cerberus_npcs.echo_sitting]
            assertEquals(EchoCerberusLook.NAME, sitter.name)
            assertEquals(deps.seqTypes[cerberus_seqs.sit].id, sitter.readyAnim, "she sits")
            assertEquals(listOf(EchoCerberusLook.MODEL), sitter.models.toList())
            assertEquals("Cerberus", npcTypes[cerberus_npcs.boss].name, "Cerberus is unchanged")
        }

    @Test
    fun `her moves come in blocks of eight, one style a block, lava on the 4th and 8th`() {
        val styles = (1..24).map { EchoCerberus.styleOf(it) }
        assertTrue(styles.subList(0, 8).all { it == CerberusStyle.Magic })
        assertTrue(styles.subList(8, 16).all { it == CerberusStyle.Ranged })
        assertTrue(styles.subList(16, 24).all { it == CerberusStyle.Melee })
        assertEquals(CerberusStyle.Magic, EchoCerberus.styleOf(25), "and round again")
        val lava = (1..16).filter { EchoCerberus.moveOf(it) == EchoMove.Lava }
        assertEquals(listOf(4, 8, 12, 16), lava)
    }

    // The lair ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`her lair is her own, apart from the team's Cerberus lair`() =
        runEchoTest(enter = false) { deps, alice, bob ->
            deps.echo.enter(alice)
            deps.cerberus.enter(bob)
            val echoRun = checkNotNull(deps.echo.runOf(alice))
            val run = checkNotNull(deps.cerberus.runOf(bob))
            assertEquals(EchoCerberusInstance.type, echoRun.instance.type)
            assertTrue(echoRun.instance !== run.instance, "two lairs")
            assertNull(deps.cerberus.runOf(alice))
            assertNull(deps.echo.runOf(bob))
            until("both sit down", alice, bob, timeout = 30) {
                echoRun.sitter != null && run.sitter != null
            }
            assertEquals(cerberus_npcs.echo_sitting.id, checkNotNull(echoRun.sitter).type.id)
            assertEquals(cerberus_npcs.sitting.id, checkNotNull(run.sitter).type.id)
        }

    @Test
    fun GameTestState.`walking in wakes the Echo, and leaving goes back to the Key Master`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            assertEquals(cerberus_npcs.echo_boss.id, boss.type.id)
            assertTrue(deps.echo.leave(bob))
            assertEquals(CerberusRoom.keyMasterFront, bob.coords)
        }

    // The fight --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`her first three attacks are magic and the fourth is two lava pools`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            wake(deps, run, alice, bob)
            until("the fourth attack", alice, bob, timeout = 60) { run.attacks >= 4 }
            assertEquals(EchoCerberus.LAVA_POOLS, run.spreads.size, "two pools")
            for (spread in run.spreads) {
                assertTrue(spread.tiles.size >= 2, "a pool spreads")
                for (tile in spread.tiles) {
                    assertTrue(CerberusArena.inChamber(deps.echo.normal(run, tile)), "$tile")
                }
            }
            val goals = run.spreads.map { it.tiles.last() }.toSet()
            assertEquals(1, goals.size, "both pools meet where alice stood")
        }

    @Test
    fun GameTestState.`the lava spreads tile by tile, stays, and burns every tick`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.actionDelay = Int.MAX_VALUE
            val goal = alice.coords
            val line = deps.echo.lavaLine(run, goal, 1, 0)
            assertTrue(line.size >= 2, "room for a pool east of alice: $line")
            assertEquals(goal, line.last())
            run.spreads += EchoLavaSpread(line, mapClock.cycle + 1)
            until("the pool reaches alice", alice, bob, timeout = 20) { goal in run.lava }
            assertTrue(run.spreads.isEmpty(), "done spreading")
            assertEquals(line.toSet(), run.lava.keys, "every tile of the line is lava")
            // One burn is dealt a tick, but the tick it lands on depends on which teammate's
            // timer drives the run that tick (player order is shuffled): two can land together
            // and the next tick none. So count over a longer stretch and allow one either way.
            var burnt = 0
            repeat(BURN_TICKS) {
                topUp(alice)
                advance()
                burnt += 99 - alice.hitpoints
            }
            val damage = CerberusAttacks.ECHO_LAVA_DAMAGE
            assertEquals(0, burnt % damage, "burns of $damage: $burnt")
            assertTrue(burnt / damage in BURN_TICKS - 1..BURN_TICKS + 1, "a burn a tick: $burnt")
            repeat(20) {
                topUp(alice, bob)
                advance()
            }
            assertEquals(line.toSet(), run.lava.keys, "the lava stays")
        }

    @Test
    fun GameTestState.`after her eighth attack three rows of souls rise, front row first`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            wake(deps, run, alice, bob)
            run.attacks = 7
            until("the souls rise", alice, bob, timeout = 60) { run.souls.size == 9 }
            assertTrue(run.souls.none { it.drains }, "the Echo's souls do not drain")
            for (row in EchoCerberus.SOUL_ROWS) {
                val styles =
                    run.souls
                        .filter { deps.echo.normal(run, it.npc.coords).z == row }
                        .map { it.style }
                assertEquals(CerberusStyle.entries.toSet(), styles.toSet(), "row $row")
            }
            val order =
                run.souls.sortedBy { it.attackAt }.map { deps.echo.normal(run, it.npc.coords) }
            assertEquals(
                order.sortedWith(compareBy({ it.z }, { it.x })),
                order,
                "front, west first",
            )
            until("they go", alice, bob, timeout = 60) { run.souls.isEmpty() }
        }

    @Test
    fun GameTestState.`an Echo soul hits for 30, or nothing to the right prayer`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.actionDelay = Int.MAX_VALUE
            topUp(alice)
            deps.attacks.soulLands(boss, alice, protected = true, drains = false)
            advance(ticks = 1)
            assertEquals(99, alice.stat(stats.prayer), "no drain")
            assertEquals(99, alice.hitpoints, "no damage")
            deps.attacks.soulLands(boss, alice, protected = false, drains = false)
            advance(ticks = 1)
            assertEquals(99 - CerberusAttacks.ECHO_SOUL_DAMAGE, alice.hitpoints)
        }

    @Test
    fun GameTestState.`dropping under half her hitpoints brings the souls once`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.actionDelay = Int.MAX_VALUE
            boss.hitpoints = EchoCerberusLook.HITPOINTS / 2 - 1
            until("the souls rise", alice, bob, timeout = 30) { run.souls.isNotEmpty() }
            assertTrue(run.halfSouls)
            until("they go", alice, bob, timeout = 60) { run.souls.isEmpty() }
            repeat(20) {
                topUp(alice, bob)
                advance()
            }
            assertTrue(run.souls.isEmpty(), "only once")
        }

    @Test
    fun GameTestState.`in her melee block she bites only from next to her target`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            run.attacks = 16
            // Wherever she is, the turn waits until she reaches alice.
            boss.actionDelay = 0
            deps.echo.attack(boss, alice)
            if (!Cerberus.isAdjacent(boss, alice.coords)) {
                assertEquals(16, run.attacks, "no attack from range")
            }
            until("she bites", alice, bob, timeout = 60) { run.attacks > 16 }
            assertTrue(run.engagedMelee, "she walked up to fight")
        }

    // Death ------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`killing her counts the echo tasks and the 50th kill gives the dogsword`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(cerberus_npcs.echo_boss.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                echo_cerberus_varps.kills,
                EchoPromises.CERBERUS.promisedKill - 1,
            )
            val centre = boss.coords.translate(2, 2)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, UNIQUE_1)
            }
            assertEquals(EchoPromises.CERBERUS.promisedKill, alice.vars[echo_cerberus_varps.kills])
            assertTrue(deps.tracker.isComplete(bob, UNIQUE_1), "the team's task")
            assertTrue(deps.masteries.isComplete(alice, 7), "Defeat an Echo Boss")
            assertFalse(deps.tracker.isComplete(alice, UNIQUE_2), "only one echo boss so far")
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(cerberus_objs.dogsword.id in dropped, "the promised dogsword: $dropped")
            assertEquals(1, alice.vars[echo_cerberus_varps.dogsword], "and it is remembered")
            until("she sits down again", alice, bob, timeout = 60) {
                run.phase == CerberusPhase.Asleep && run.sitter != null
            }
            assertNotNull(deps.instances.instanceOf(alice))
            assertTrue(run.lava.isEmpty(), "the lava is gone")
        }

    @Test
    fun GameTestState.`the 50th kill gives no dogsword to a player who already had one`() =
        runEchoTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(cerberus_npcs.echo_boss.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                echo_cerberus_varps.kills,
                EchoPromises.CERBERUS.promisedKill - 1,
            )
            VarPlayerIntMapSetter.set(alice, echo_cerberus_varps.dogsword, 1)
            val centre = boss.coords.translate(2, 2)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                alice.vars[echo_cerberus_varps.kills] == EchoPromises.CERBERUS.promisedKill
            }
            advance(ticks = 2)
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertFalse(cerberus_objs.dogsword.id in dropped, "no second dogsword: $dropped")
        }

    private companion object {
        /** A floor tile of the chamber, south of her spot. */
        val IN_CHAMBER = CoordGrid(1240, 1245, 0)

        /** "Kill 1 unique Echo Boss" and "Kill 2 unique Echo Bosses". */
        const val UNIQUE_1 = 1790
        const val UNIQUE_2 = 1791

        /** How long the lava test counts burns for. */
        const val BURN_TICKS = 10
    }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo at the winch`() =
        runEchoTest(enter = false) { deps, alice, bob ->
            val coords = CerberusRoom.winches.first()
            allocZoneCollision(coords)
            val winch =
                placeMapLoc(
                    coords,
                    cerberus_locs.winch,
                    LocShape.CentrepieceStraight,
                    LocAngle.East,
                )
            deps.echo.enter(alice)
            assertFalse(cerberus_objs.echo_orb in bob.inv)
            bob.placeAt(coords.translate(0, -1))
            bob.setBaseLevel(stats.slayer, 91)
            bob.stats[stats.slayer] = 91
            bob.opLoc1(winch)
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 10)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's lair" }
            assertTrue(run === deps.echo.runOf(alice), "the same lair as alice")
            assertNull(deps.cerberus.runOf(bob))
        }
}
