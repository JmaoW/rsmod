package org.rsmod.content.areas.misc.isleofsouls.admin

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.colosseum.Colosseum
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueScoreboard
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueStandings
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaves
import org.rsmod.content.areas.misc.isleofsouls.inferno.Inferno
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.GameUpdate
import org.rsmod.game.entity.Player

/**
 * The control API's game-side actions. Nothing here calls [AdminActions.checkCountdown]: after a
 * shutdown request it would end the test JVM.
 */
class AdminActionsTest {
    private object Singletons : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueEvent::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueStandings::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueScoreboard::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueAnnouncer::class.java).`in`(Scopes.SINGLETON)
            bind(FightCaves::class.java).`in`(Scopes.SINGLETON)
            bind(Inferno::class.java).`in`(Scopes.SINGLETON)
            bind(Colosseum::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val actions: AdminActions,
        val teams: LeagueTeams,
        val tracker: LeagueTaskTracker,
        val update: GameUpdate,
        val event: LeagueEvent,
    )

    private fun GameTestState.runAdminTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(Deps::class, Singletons) { deps ->
            player.username = "alice"
            player.displayName = "Alice"
            body(deps)
        }

    @Test
    fun GameTestState.`teams can be created, renamed, filled and deleted`() = runAdminTest { deps ->
        val a = deps.actions
        a.createTeam(1, "Alpha")
        a.renameTeam(1, "Miners")
        a.assign("alice", 1, null)
        val bob = registerPlayer(player = Player().apply { username = "bob" })
        a.assign("bob", 1, "Bobby")

        val view = a.teams()
        val team = view.teams.single()
        assertEquals("Miners", team.name)
        assertEquals(listOf("alice", "bob"), team.members.map { it.login })
        assertEquals("Bobby", team.members[1].name)
        assertTrue(team.members.all { it.online })
        assertTrue(view.onlineWithoutTeam.isEmpty())

        a.removeFromTeam("bob")
        assertEquals(listOf("bob"), a.teams().onlineWithoutTeam)
        assertNull(deps.teams.teamOf(bob))

        a.deleteTeam(1)
        assertTrue(a.teams().teams.isEmpty())
        assertNull(deps.teams.teamOf(player))
    }

    @Test
    fun GameTestState.`assigning to a missing team is refused`() = runAdminTest { deps ->
        val error =
            assertThrows(AdminApiException::class.java) { deps.actions.assign("alice", 9, null) }
        assertEquals(404, error.status)
    }

    @Test
    fun GameTestState.`resetting a team clears its points`() = runAdminTest { deps ->
        deps.actions.createTeam(1, "Alpha")
        deps.actions.assign("alice", 1, null)
        deps.tracker.complete(player, 303)
        assertEquals(1, deps.actions.teams().teams.single().tasks)

        deps.actions.resetProgress(1)

        val team = deps.actions.teams().teams.single()
        assertEquals(0, team.tasks)
        assertEquals(0, team.points)
    }

    @Test
    fun GameTestState.`freezing and unfreezing the standings`() = runAdminTest { deps ->
        deps.actions.createTeam(1, "Alpha")
        assertEquals("Standings frozen.", deps.actions.freeze())
        assertTrue(deps.event.frozen)
        assertTrue(deps.actions.teams().frozen)
        assertEquals("The standings are already frozen.", deps.actions.freeze())
        assertEquals("Standings are live again.", deps.actions.unfreeze())
        assertFalse(deps.event.frozen)
    }

    @Test
    fun GameTestState.`players are listed and can be kicked`() = runAdminTest { deps ->
        val online = deps.actions.players().single()
        assertEquals("alice", online.username)
        assertEquals("Alice", online.displayName)
        assertNull(online.team)

        deps.actions.kick("ALICE")
        assertTrue(player.forceDisconnect)
        assertThrows(AdminApiException::class.java) { deps.actions.kick("nobody") }
    }

    @Test
    fun GameTestState.`a countdown shutdown starts the update timer and can be called off`() =
        runAdminTest { deps ->
            val answer = deps.actions.shutdown(seconds = 60, reason = null)

            assertTrue(answer.startsWith("Countdown started"))
            assertTrue(deps.update.state is GameUpdate.State.Countdown)
            assertEquals(100, deps.actions.countdownTicksLeft())
            assertTrue(deps.actions.exitWhenUpdating)
            assertMessageSent("<col=147194>Server:</col> The server will restart in 1 minute.")

            deps.actions.cancelShutdown()
            assertFalse(deps.actions.exitWhenUpdating)
            assertNull(deps.actions.countdownTicksLeft())
        }

    @Test
    fun GameTestState.`a broadcast reaches everyone without chat tags`() = runAdminTest { deps ->
        deps.actions.broadcast("Event <col=ff0000>starts</col> now")
        assertMessageSent("<col=147194>Server:</col> Event col=ff0000starts/col now")
    }
}
