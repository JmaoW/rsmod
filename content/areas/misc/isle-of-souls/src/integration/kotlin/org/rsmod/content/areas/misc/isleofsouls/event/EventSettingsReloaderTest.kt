package org.rsmod.content.areas.misc.isleofsouls.event

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.rsmod.api.game.process.player.AutosaveSettings
import org.rsmod.api.repo.RespawnSpeed
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.colosseum.Colosseum
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumMode
import org.rsmod.content.areas.misc.isleofsouls.dungeons.GodWarsCrossingItems
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveMode
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaves
import org.rsmod.content.areas.misc.isleofsouls.gauntlet.GauntletNode
import org.rsmod.content.areas.misc.isleofsouls.inferno.Inferno
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoMode
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskVars
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.skills.farming.FarmingSettings

/** Swaps the global [EventSettings.current], so it runs apart from other tests that do. */
@ResourceLock(EventSettings.TEST_LOCK)
class EventSettingsReloaderTest {
    private object Singletons : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueEvent::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueStandings::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueScoreboard::class.java).`in`(Scopes.SINGLETON)
            bind(FightCaves::class.java).`in`(Scopes.SINGLETON)
            bind(Inferno::class.java).`in`(Scopes.SINGLETON)
            bind(Colosseum::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val reloader: EventSettingsReloader,
        val caves: FightCaves,
        val inferno: Inferno,
        val colosseum: Colosseum,
        val respawn: RespawnSpeed,
        val autosave: AutosaveSettings,
        val teams: LeagueTeams,
        val tracker: LeagueTaskTracker,
    )

    /** Runs [body] with a scratch league folder, restoring every static setting afterwards. */
    private fun GameTestState.withReloader(body: GameTestScope.(Deps, Path) -> Unit) =
        runInjectedGameTest(Deps::class, Singletons) { deps ->
            val dir = Files.createTempDirectory("event-reload")
            val current = EventSettings.current
            val tree = EventSettings.appliedTree
            val godWars = GodWarsCrossingItems.required
            val nodes = GauntletNode.NODES_DEPLETE
            val farming = FarmingSettings.growthMultiplier
            try {
                body(this, deps, dir)
            } finally {
                EventSettings.current = current
                EventSettings.appliedTree = tree
                GodWarsCrossingItems.required = godWars
                GauntletNode.NODES_DEPLETE = nodes
                FarmingSettings.growthMultiplier = farming
                dir.toFile().deleteRecursively()
            }
        }

    private fun Path.write(json: String) {
        Files.writeString(resolve("event-settings.json"), json)
    }

    @Test
    fun GameTestState.`a reload pushes the values that are copied at startup`() =
        withReloader { deps, dir ->
            EventSettings.appliedTree = EventSettingsKeys.parseTree("{}")
            dir.write(
                """
                {
                  "fightCaveMode": "shortened",
                  "infernoMode": "shortened",
                  "colosseum": { "mode": "shortened", "ringGlory": 5 },
                  "respawnSpeed": 3,
                  "godWarsCrossingItems": true,
                  "gauntletNodesDeplete": true,
                  "farmingGrowthMultiplier": 4,
                  "autosave": { "intervalTicks": 120 },
                  "petOdds": 2,
                  "baseXpRate": 7
                }
                """
            )

            val result = deps.reloader.reload(dir)

            assertNull(result.error)
            assertEquals(FightCaveMode.Shortened, deps.caves.settings.mode)
            assertEquals(InfernoMode.Shortened, deps.inferno.settings.mode)
            assertEquals(ColosseumMode.Shortened, deps.colosseum.settings.mode)
            assertEquals(5, deps.colosseum.settings.ringGlory)
            assertEquals(3.0, deps.respawn.speed)
            assertTrue(GodWarsCrossingItems.required)
            assertTrue(GauntletNode.NODES_DEPLETE)
            assertEquals(4.0, FarmingSettings.growthMultiplier)
            assertEquals(120, deps.autosave.interval)
            assertEquals(2.0, EventSettings.current.petOdds)
            assertEquals(7.0, player.xpRate)
            val paths = result.changes.map { it.path }.toSet()
            assertTrue(
                "fightCaveMode" in paths && "baseXpRate" in paths && "colosseum.ringGlory" in paths
            )
            assertEquals(
                SettingTiming.NewRuns,
                result.changes.first { it.path == "colosseum.mode" }.timing,
            )
            assertTrue(result.notes.any { it.contains("Base XP rate") })
            assertTrue(result.broadcasts.any { it.contains("Pets are now 2x as likely (was 1x).") })
        }

    @Test
    fun GameTestState.`a bad file is refused and changes nothing`() = withReloader { deps, dir ->
        dir.write("""{ "petOdds": 3, "respawnSpeed": 2 }""")
        assertNull(deps.reloader.reload(dir).error)
        dir.write("""{ "petOdds": -1, "respawnSpeed": 9 }""")

        val result = deps.reloader.reload(dir)

        assertNotNull(result.error)
        assertFalse(result.applied)
        assertEquals(3.0, EventSettings.current.petOdds)
        assertEquals(2.0, deps.respawn.speed)
    }

    @Test
    fun GameTestState.`reloading the same file reports no changes`() = withReloader { deps, dir ->
        dir.write("""{ "petOdds": 3 }""")
        deps.reloader.reload(dir)

        val again = deps.reloader.reload(dir)

        assertNull(again.error)
        assertTrue(again.changes.isEmpty())
        assertTrue(again.broadcasts.isEmpty())
    }

    @Test
    fun GameTestState.`changing task points recalculates the points team members see`() =
        withReloader { deps, dir ->
            player.username = "alice"
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            dir.write("""{ "taskPoints": { "easy": 10 } }""")
            deps.reloader.reload(dir)
            deps.tracker.complete(player, 303)
            assertEquals(10, player.vars[LeagueTaskVars.points_completed])

            dir.write("""{ "taskPoints": { "easy": 25 } }""")
            val result = deps.reloader.reload(dir)

            assertNull(result.error)
            assertTrue(EventSettingsKeys.rescales(result.changes))
            assertEquals(25, deps.tracker.points(checkNotNull(deps.teams.team(1))))
            assertEquals(25, player.vars[LeagueTaskVars.points_completed])
            assertEquals(25, player.vars[LeagueTaskVars.points_claimed])
            assertTrue(result.notes.any { it.contains("recalculated") })
        }
}
