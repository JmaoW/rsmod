package org.rsmod.content.areas.misc.isleofsouls.colosseum

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.stats
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.masteries.LeagueMasteryTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj

class EchoSolTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Colosseum::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val colosseum: Colosseum,
        val sol: SolHeredit,
        val hazards: ColosseumHazards,
        val tracker: LeagueTaskTracker,
        val masteries: LeagueMasteryTasks,
    )

    /** alice alone in the arena: an echo run, or a normal one. */
    private fun GameTestState.runEchoTest(
        echo: Boolean = true,
        body: GameTestScope.(Deps, Player, ColosseumRun) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            ColosseumScript::class,
            ColosseumItemsScript::class,
            LeagueEchoTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 501L
            alice.observerUUID = 501L
            deps.colosseum.settings = ColosseumSettings()
            topUp(alice)
            alice.telejump(ColosseumArena.lobbyRespawn)
            advance()
            assertEquals(ColosseumEntry.Entered, deps.colosseum.enter(alice, echo))
            advance(ticks = 2)
            body(deps, alice, checkNotNull(deps.colosseum.runOf(alice)))
        }

    private fun GameTestScope.topUp(player: Player) {
        player.stats[stats.hitpoints] = 99
        player.stats[stats.prayer] = 99
    }

    private fun GameTestScope.until(
        what: String,
        alice: Player,
        timeout: Int = 80,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(alice)
            advance()
        }
    }

    /** Minimus's Start-wave, then waits for Sol to land. */
    private fun GameTestScope.toSol(deps: Deps, alice: Player, run: ColosseumRun): SolFight {
        if (!run.echo) {
            assertTrue(deps.colosseum.setNextWave(alice, ColosseumWaves.FINAL_WAVE))
        }
        deps.colosseum.startWaveRequested(alice)
        if (!run.echo) {
            deps.colosseum.selectModifier(alice, 1)
            deps.colosseum.confirm(alice)
        }
        until("he lands", alice) { run.stage == ColosseumStage.Wave && run.sol != null }
        return checkNotNull(run.sol)
    }

    private fun GameTestScope.kill(alice: Player, run: ColosseumRun, fight: SolFight) {
        fight.npc.heroPoints(alice, 5)
        fight.npc.hitpoints = 0
        fight.npc.queueDeath()
        until("the chest comes out", alice) { run.stage == ColosseumStage.Finished }
    }

    // His looks ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`Sol's types keep their own looks, and the Echo keeps his extra parts`() =
        runEchoTest(echo = false) { _, _, _ ->
            val sol = npcTypes[colosseum_npcs.sol]
            val seated = npcTypes[colosseum_npcs.sol_seated]
            assertTrue(sol.recolS.isEmpty(), "no recolours on Sol")
            assertTrue(seated.recolS.isEmpty(), "no recolours on the seated Sol")
            assertTrue(EchoSolLook.MODELS[1] in sol.models, "Sol's fourth part")
            assertTrue(EchoSolLook.SEATED_MODELS[1] in seated.models, "Sol's throne")
        }

    // The echo run ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`an echo run is his wave alone, with no modifier to pick`() =
        runEchoTest { deps, alice, run ->
            assertTrue(run.echo)
            assertEquals(listOf(ColosseumWaves.FINAL_WAVE), run.waves)
            val seated = checkNotNull(run.seatedSol)
            assertEquals(EchoSolLook.SEATED_MODELS, seated.bodyModels, "the seated Sol is the Echo")
            assertEquals(EchoSolLook.NAME, seated.nameOverride)
            deps.colosseum.startWaveRequested(alice)
            assertEquals(ColosseumStage.Starting, run.stage, "no intermission screen")
            assertTrue(run.offered.isEmpty())
            val fight = toSol(deps, alice, run)
            assertTrue(fight.echo)
            val npc = fight.npc
            assertEquals(EchoSolLook.HITPOINTS, npc.hitpoints)
            assertEquals(EchoSolLook.HITPOINTS, npc.baseHitpointsLvl)
            assertEquals(EchoSolLook.DEFENCE, npc.defenceLvl)
            assertEquals(EchoSolLook.COMBAT_LEVEL, npc.combatLevelOverride)
            assertEquals(EchoSolLook.MODELS, npc.bodyModels)
            assertEquals(EchoSolLook.NAME, npc.nameOverride)
        }

    @Test
    fun GameTestState.`a normal run's Sol keeps his own looks`() =
        runEchoTest(echo = false) { deps, alice, run ->
            assertNull(checkNotNull(run.seatedSol).bodyModels)
            val fight = toSol(deps, alice, run)
            assertFalse(fight.echo)
            assertNull(fight.npc.bodyModels)
            assertNull(fight.npc.nameOverride)
            assertEquals(SolHeredit.NORMAL_HITPOINTS, fight.npc.baseHitpointsLvl)
        }

    @Test
    fun GameTestState.`his phases come at the normal fight's share of his hitpoints`() =
        runEchoTest { deps, alice, run ->
            val fight = toSol(deps, alice, run)
            // 1350 of 1500 is 90%: 1552 of 1725.
            assertEquals(1552, deps.sol.phaseAt(fight.npc, 1))
            assertEquals(172, deps.sol.phaseAt(fight.npc, SolHeredit.ENRAGED))
        }

    @Test
    fun GameTestState.`molten sand falls from the start of his fight`() =
        runEchoTest { deps, alice, run ->
            val fight = toSol(deps, alice, run)
            assertEquals(0, fight.phase)
            until("sand falls", alice, timeout = 30) { run.sand.isNotEmpty() }
            assertEquals(0, fight.phase, "before any phase change")
        }

    @Test
    fun GameTestState.`a phase change brings four totems that heal him 17 each`() =
        runEchoTest { deps, alice, run ->
            val fight = toSol(deps, alice, run)
            val npc = fight.npc
            npc.hitpoints = deps.sol.phaseAt(npc, 1) - 100
            until("the phase changes", alice, timeout = 10) { fight.phase == 1 }
            assertEquals(SolHeredit.ECHO_TOTEMS, fight.totems.size, "four totems")
            val before = npc.hitpoints
            until("a totem heals him", alice, timeout = 30) { npc.hitpoints > before }
            assertEquals(0, (npc.hitpoints - before) % SolHeredit.ECHO_TOTEM_HEAL)
            // A killed totem goes, and the rest stay.
            val totem = fight.totems.first().npc
            totem.hitpoints = 0
            totem.queueDeath()
            until("the totem goes", alice, timeout = 10) { fight.totems.size == 3 }
        }

    @Test
    fun GameTestState.`his first crystal walks along its edge to line up with his target`() =
        runEchoTest { deps, alice, run ->
            val fight = toSol(deps, alice, run)
            val npc = fight.npc
            npc.hitpoints = deps.sol.phaseAt(npc, 1) - 100
            until("a crystal comes", alice, timeout = 10) { fight.crystals.isNotEmpty() }
            val crystal = fight.crystals.first()
            // The first edge is the north one: the crystal walks east and west.
            assertTrue(crystal.edge.dz != 0)
            until("it lines up with alice", alice, timeout = 120) {
                run.real(crystal.npc.coords).x == run.real(alice.coords).x
            }
        }

    // His end -----------------------------------------------------------------------------------

    @Test
    fun GameTestState.`his 10th kill gives the spear, and counts the echo tasks not Sol's`() =
        runEchoTest { deps, alice, run ->
            VarPlayerIntMapSetter.set(alice, echo_sol_varps.kills, 9)
            val fight = toSol(deps, alice, run)
            kill(alice, run, fight)
            val member = checkNotNull(run.memberOf(alice))
            assertEquals(10, alice.vars[echo_sol_varps.kills])
            assertTrue(member.rewards.any { it.obj.id == echo_sol_objs.spear.id }, "the spear")
            assertEquals(1, alice.vars[echo_sol_varps.uniques] and 1, "remembered")
            assertTrue(member.rewards.isNotEmpty(), "and wave 12's loot")
            assertEquals(0, alice.vars[colosseum_varps.sol_kills], "not a Sol Heredit kill")
            assertTrue(deps.tracker.isComplete(alice, 1790), "Kill 1 unique Echo Boss")
            assertTrue(deps.masteries.isComplete(alice, 7), "Defeat an Echo Boss")
            assertFalse(
                member.rewards.any { it.obj.id == echo_sol_objs.orb.id },
                "no orb from the Echo",
            )
        }

    @Test
    fun GameTestState.`beating the normal Sol puts a Varlamore echo orb in the chest`() =
        runEchoTest(echo = false) { deps, alice, run ->
            val fight = toSol(deps, alice, run)
            kill(alice, run, fight)
            val member = checkNotNull(run.memberOf(alice))
            assertTrue(member.rewards.any { it.obj.id == echo_sol_objs.orb.id }, "the orb")
        }

    @Test
    fun GameTestState.`no second orb for a player carrying one`() =
        runEchoTest(echo = false) { deps, alice, run ->
            alice.inv[0] = InvObj(echo_sol_objs.orb)
            val fight = toSol(deps, alice, run)
            kill(alice, run, fight)
            val member = checkNotNull(run.memberOf(alice))
            assertFalse(member.rewards.any { it.obj.id == echo_sol_objs.orb.id })
        }
}
