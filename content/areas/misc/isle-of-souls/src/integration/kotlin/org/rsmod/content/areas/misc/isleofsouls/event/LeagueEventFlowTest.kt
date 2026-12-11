package org.rsmod.content.areas.misc.isleofsouls.event

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.ResourceLock
import org.rsmod.annotations.InternalApi
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.PlayerDeathEvents
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.giants.giant_objs
import org.rsmod.content.areas.misc.isleofsouls.race.RaceScript
import org.rsmod.content.areas.misc.isleofsouls.race.RaceSettings
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTasks
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTier
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTracker
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTrigger
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTriggers
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeamCommands
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.mod.ModLevelTypeList
import org.rsmod.map.CoordGrid

/**
 * The league event end to end: race claims, announcements, lead changes, freezing and the
 * scoreboard files.
 */
@ResourceLock(EventSettings.TEST_LOCK)
class LeagueEventFlowTest {
    @TempDir lateinit var dir: Path

    private object EventModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueEvent::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueStandings::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueAnnouncer::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueScoreboard::class.java).`in`(Scopes.SINGLETON)
            bind(RaceTracker::class.java).`in`(Scopes.SINGLETON)
            bind(RaceTriggers::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val event: LeagueEvent,
        val standings: LeagueStandings,
        val announcer: LeagueAnnouncer,
        val scoreboard: LeagueScoreboard,
        val tracker: LeagueTaskTracker,
        val race: RaceTracker,
        val commands: CheatCommandMap,
        val modLevels: ModLevelTypeList,
    )

    private fun b(text: Any) = "<col=147194>$text</col>"

    private val league = b("League:")

    private val alpha = "${b("Alice")} of ${b("Alpha")}"

    private val mining99 = RaceTasks.all.first { it.trigger == RaceTrigger.Level("mining", 99) }
    private val otherEasy = RaceTasks.all.first { it.tier == RaceTier.Easy && it != mining99 }
    private val medium = RaceTasks.all.first { it.tier == RaceTier.Medium }
    private val hard = RaceTasks.all.first { it.tier == RaceTier.Hard }

    /** Broadcast chat (type 14) a player has received, oldest first. */
    private fun Player.broadcasts(): List<String> =
        (client as CaptureClient)
            .filterIsInstance<MessageGame>()
            .filter { it.type == 14 }
            .map { it.message }

    private fun Player.levelBroadcasts(): List<String> =
        broadcasts().filter { "has reached level" in it }

    private fun Player.chat(): List<String> =
        (client as CaptureClient).filterIsInstance<MessageGame>().map { it.message }

    private fun Player.clearChat() = (client as CaptureClient).clearOutgoing()

    private fun List<Player>.clearChat() = forEach { it.clearChat() }

    /**
     * alice (admin) and bob are on Alpha, carol is on Beta, dave has no team. The race is open
     * (tests swap [EventSettings.current], hence the lock on the class).
     */
    private fun GameTestState.runEventTest(
        body: GameTestScope.(Deps, Player, Player, Player, Player) -> Unit
    ) =
        runInjectedGameTest(
            Deps::class,
            EventModule,
            LeagueEventScript::class,
            LeagueTeamCommands::class,
            RaceScript::class,
        ) { deps ->
            val settings = EventSettings.current
            EventSettings.current = EventSettings(race = RaceSettings(open = true))
            val alice = player
            alice.username = "alice"
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            val carol = registerPlayer(player = Player().apply { username = "carol" })
            val dave = registerPlayer(player = Player().apply { username = "dave" })
            listOf(alice to "Alice", bob to "Bob", carol to "Carol", dave to "Dave").forEach {
                (member, name) ->
                member.displayName = name
                member.modLevel = deps.modLevels.default()
            }
            alice.modLevel = deps.modLevels.values.first { it.internalName == "admin" }

            deps.teams.createTeam(1, "Alpha")
            deps.teams.createTeam(2, "Beta")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            deps.teams.assign("carol", 2)
            deps.standings.syncLeader()
            listOf(alice, bob, carol, dave).clearChat()
            try {
                body(deps, alice, bob, carol, dave)
            } finally {
                EventSettings.current = settings
            }
        }

    @Test
    fun GameTestState.`a race claim is announced to every player, then the new lead`() =
        runEventTest { deps, alice, bob, carol, dave ->
            deps.race.attempt(alice, mining99)
            advance()

            for (watcher in listOf(alice, bob, carol, dave)) {
                assertEquals(
                    listOf(
                        "$alpha completed ${b("Reach Level 99 Mining")} (+1 point).",
                        "$league ${b("Alpha")} has taken the lead with ${b("1 team point")}.",
                    ),
                    watcher.broadcasts(),
                )
            }
        }

    @Test
    fun GameTestState.`league tasks are not announced by default and do not lead the race`() =
        runEventTest { deps, alice, _, _, dave ->
            deps.tracker.complete(alice, 258) // elite, 200 League Points
            advance()

            assertEquals(emptyList<String>(), dave.broadcasts())
        }

    @Test
    fun GameTestState
        .`a party claiming in the same tick is named together and every team scores`() =
        runEventTest { deps, alice, bob, carol, dave ->
            deps.race.attempt(alice, hard)
            deps.race.attempt(bob, hard)
            deps.race.attempt(carol, hard)
            advance()

            assertEquals(
                "${b("Alice")} & ${b("Bob")} of ${b("Alpha")} and ${b("Carol")} of " +
                    "${b("Beta")} completed ${b(hard.name)} (+5 points each).",
                dave.broadcasts().first(),
            )
            assertEquals(5, deps.race.points(1))
            assertEquals(5, deps.race.points(2))
        }

    @Test
    fun GameTestState.`the lead is announced each time it changes hands`() =
        runEventTest { deps, alice, _, carol, dave ->
            deps.race.attempt(alice, mining99) // Alpha 1
            advance()

            deps.race.attempt(carol, medium) // Beta 3 overtakes
            advance()
            assertEquals(
                "$league ${b("Beta")} has taken the lead with ${b("3 team points")}.",
                dave.broadcasts().last(),
            )

            deps.race.attempt(alice, hard) // Alpha 6 retakes it
            advance()
            assertEquals(
                "$league ${b("Alpha")} has taken the lead with ${b("6 team points")}.",
                dave.broadcasts().last(),
            )

            // Extending a lead is not a change.
            deps.race.attempt(alice, otherEasy)
            advance()
            assertFalse(dave.broadcasts().any { it.contains("has taken the lead") })
        }

    @Test
    fun GameTestState.`freezing tells everyone and the freeze is announced with the top teams`() =
        runEventTest { deps, alice, bob, carol, dave ->
            deps.race.attempt(alice, medium)
            advance()
            listOf(alice, bob, carol, dave).clearChat()

            deps.commands.execute(alice, "leaguefreeze", emptyList())

            assertTrue(deps.event.frozen)
            val expected =
                listOf(
                    "$league The standings are now frozen.",
                    "1. ${b("Alpha")} - ${b("3 team points")}",
                    "2. ${b("Beta")} - ${b("0 team points")}",
                )
            for (watcher in listOf(alice, bob, carol, dave)) {
                assertEquals(expected, watcher.broadcasts())
            }
            assertTrue(alice.chat().last().startsWith("<col=1a6b1a>Frozen:</col>"))
        }

    @Test
    fun GameTestState.`a second freeze and a freeze by a regular player change nothing`() =
        runEventTest { deps, alice, _, _, dave ->
            deps.commands.execute(dave, "leaguefreeze", emptyList())
            assertFalse(deps.event.frozen)

            deps.commands.execute(alice, "leaguefreeze", emptyList())
            alice.clearChat()
            deps.commands.execute(alice, "leaguefreeze", emptyList())

            assertEquals(
                listOf("<col=8b1a1a>Not changed:</col> the standings are already frozen."),
                alice.chat(),
            )
        }

    @Test
    fun GameTestState.`while frozen claims are still announced but the standings stand still`() =
        runEventTest { deps, alice, _, carol, dave ->
            deps.race.attempt(alice, medium) // Alpha 3
            advance()
            deps.commands.execute(alice, "leaguefreeze", emptyList())

            deps.race.attempt(carol, hard) // Beta 5 would lead, but it is frozen
            advance()

            assertEquals(
                listOf("${b("Carol")} of ${b("Beta")} completed ${b(hard.name)} (+5 points)."),
                dave.broadcasts(),
            )
            deps.commands.execute(dave, "teams", emptyList())
            val teamsLines = dave.chat().filterNot { it in dave.broadcasts() }
            assertEquals("${b("League Teams")} <col=8b1a1a>(frozen)</col>", teamsLines.first())
            assertTrue(teamsLines[1].startsWith("1. ${b("Alpha")}"))
            assertTrue(teamsLines[1].contains("${b(3)} team pts"))
            assertTrue(teamsLines[2].startsWith("2. ${b("Beta")}"))
            assertTrue(teamsLines[2].contains("${b(0)} team pts"))
            // The claim itself counts.
            assertEquals(5, deps.race.points(2))
        }

    @Test
    fun GameTestState.`unfreezing announces it and catches up on a lead change made meanwhile`() =
        runEventTest { deps, alice, _, carol, dave ->
            deps.race.attempt(alice, medium)
            advance()
            deps.commands.execute(alice, "leaguefreeze", emptyList())
            deps.race.attempt(carol, hard)
            advance()
            dave.clearChat()

            deps.commands.execute(alice, "leagueunfreeze", emptyList())

            assertFalse(deps.event.frozen)
            assertEquals(
                listOf(
                    "$league The standings are live again.",
                    "$league ${b("Beta")} has taken the lead with ${b("5 team points")}.",
                ),
                dave.broadcasts(),
            )
            alice.clearChat()
            deps.commands.execute(alice, "leagueunfreeze", emptyList())
            assertEquals(
                listOf("<col=8b1a1a>Not changed:</col> the standings are not frozen."),
                alice.chat(),
            )
        }

    @Test
    fun GameTestState.`a full reset lifts a leftover freeze and clears the race`() =
        runEventTest { deps, alice, _, _, _ ->
            deps.race.attempt(alice, mining99)
            deps.commands.execute(alice, "leaguefreeze", emptyList())
            alice.clearChat()

            deps.commands.execute(alice, "teamreset", listOf("all", "confirm"))

            assertFalse(deps.event.frozen)
            assertTrue(deps.race.claims.isEmpty())
            assertTrue(
                alice.chat().contains("The standings were frozen; the freeze was lifted too.")
            )
        }

    @Test
    fun GameTestState.`a death is announced to everyone`() =
        runEventTest { deps, _, bob, carol, _ ->
            deps.standings.syncLeader()
            eventBus.publish(PlayerDeathEvents.Died(bob))
            advance()

            assertEquals(
                listOf("$league ${b("Bob")} of ${b("Alpha")} has died."),
                carol.broadcasts(),
            )
        }

    @OptIn(InternalApi::class)
    @Test
    fun GameTestState
        .`the first 99 is a race claim instead of a level line and later 99s keep it`() =
        runEventTest { deps, alice, _, carol, dave ->
            // The level tasks these 98s and 99s complete would reach relic tier 2 (its own task).
            EventSettings.current =
                EventSettings(
                    race = RaceSettings(open = true),
                    relicPointThresholds = List(8) { if (it == 0) 0 else 1_000_000 },
                )
            alice.stats[stats.mining] = 98
            alice.engineQueueAdvanceStat(stats.mining)
            advance()
            assertEquals(emptyList<String>(), carol.broadcasts())

            alice.stats[stats.mining] = 99
            alice.engineQueueAdvanceStat(stats.mining)
            advance()

            assertEquals(
                listOf(
                    "$alpha completed ${b("Reach Level 99 Mining")} (+1 point).",
                    "$league ${b("Alpha")} has taken the lead with ${b("1 team point")}.",
                ),
                carol.broadcasts(),
            )
            assertEquals("alice", deps.race.claimOf(mining99.id)?.claimants?.single()?.username)

            // Carol is alone on Beta, so her 99 claims nothing (Bob's would claim the team task).
            carol.stats[stats.mining] = 99
            carol.engineQueueAdvanceStat(stats.mining)
            advance()

            assertEquals(
                listOf(
                    "$league ${b("Carol")} of ${b("Beta")} has reached level ${b(99)} in ${b("Mining")}."
                ),
                dave.levelBroadcasts(),
            )
        }

    @OptIn(InternalApi::class)
    @Test
    fun GameTestState.`both teammates at 99 in one skill claim the team task`() =
        runEventTest { deps, alice, bob, _, dave ->
            alice.stats[stats.mining] = 99
            alice.engineQueueAdvanceStat(stats.mining)
            advance()
            val teamTask = RaceTasks.all.first { it.trigger == RaceTrigger.TeamSame99 }
            assertEquals(null, deps.race.claimOf(teamTask.id))

            bob.stats[stats.mining] = 99
            bob.engineQueueAdvanceStat(stats.mining)
            advance()

            assertEquals(listOf(1), deps.race.claimOf(teamTask.id)?.teamIds)
            assertEquals(
                listOf(
                    "${b("Bob")} of ${b("Alpha")} completed ${b(teamTask.name)} " +
                        "(+${teamTask.points} ${if (teamTask.points == 1) "point" else "points"})."
                ),
                dave.broadcasts(),
            )
        }

    @OptIn(InternalApi::class)
    @Test
    fun GameTestState.`nothing is claimed while the race is closed`() =
        runEventTest { deps, alice, _, carol, _ ->
            EventSettings.current = EventSettings(race = RaceSettings(open = false))
            alice.stats[stats.mining] = 99
            alice.engineQueueAdvanceStat(stats.mining)
            advance()

            assertEquals(null, deps.race.claimOf(mining99.id))
            assertEquals(
                listOf("$league $alpha has reached level ${b(99)} in ${b("Mining")}."),
                carol.levelBroadcasts(),
            )
        }

    @Test
    fun GameTestState.`a flood of announcements is capped and folded`() =
        runEventTest { _, _, bob, carol, _ ->
            repeat(8) { eventBus.publish(PlayerDeathEvents.Died(bob)) }
            advance()

            val died = "$league ${b("Bob")} of ${b("Alpha")} has died."
            assertEquals(List(6) { died }, carol.broadcasts())

            advance(100)
            assertEquals(
                listOf("$league ...and ${b(2)} more announcements."),
                carol.broadcasts().filter { "more announcements" in it },
            )
        }

    @OptIn(InternalApi::class)
    @Test
    fun GameTestState.`a level up completes the level tasks for the whole team`() =
        runEventTest { deps, alice, bob, _, _ ->
            assertFalse(deps.tracker.isComplete(bob, 191))

            alice.stats[stats.mining] = 5
            alice.engineQueueAdvanceStat(stats.mining)
            advance()

            // The first level up and "first level 5" are shared with Bob.
            assertTrue(deps.tracker.isComplete(alice, 191))
            assertTrue(deps.tracker.isComplete(alice, 192))
            assertTrue(deps.tracker.isComplete(bob, 191))
            assertTrue(deps.tracker.isComplete(bob, 192))
            assertFalse(deps.tracker.isComplete(bob, 193))
        }

    @Test
    fun GameTestState.`a rare drop is announced only if it is on the list`() =
        runEventTest { deps, alice, _, carol, _ ->
            dir.resolve("announcements.json").writeText("""{ "drops": { "objs": ["logs"] } }""")
            deps.announcer.load(dir)

            deps.announcer.drop(alice, objs.logs, 1)
            deps.announcer.drop(alice, objs.willow_logs, 1)
            advance()

            assertEquals(
                listOf("$league $alpha has received a rare drop: ${b("Logs")}."),
                carol.broadcasts(),
            )
        }

    @Test
    fun GameTestState.`boosted drops are announced and so are pets`() =
        runEventTest { deps, alice, _, carol, _ ->
            deps.announcer.load(dir)

            deps.announcer.drop(alice, objs.logs, 1, boosted = true)
            deps.announcer.drop(alice, objs.willow_logs, 1, boosted = false)
            advance()

            assertEquals(
                listOf("$league $alpha has received a rare drop: ${b("Logs")}."),
                carol.broadcasts(),
            )

            dir.resolve("announcements.json")
                .writeText("""{ "drops": { "boosted": false, "pets": false } }""")
            assertEquals(null, deps.announcer.reload())
            deps.announcer.drop(alice, objs.logs, 1, boosted = true)
            advance()
            assertEquals(emptyList<String>(), carol.broadcasts())
        }

    @Test
    fun GameTestState.`the giants' keys are boosted but not announced`() =
        runEventTest { deps, alice, _, carol, _ ->
            deps.announcer.load(dir)

            deps.announcer.drop(alice, giant_objs.mossy_key, 1, boosted = true)
            deps.announcer.drop(alice, giant_objs.giant_key, 1, boosted = true)
            advance()

            assertEquals(emptyList<String>(), carol.broadcasts())
        }

    @Test
    fun GameTestState.`the drops a monster rolls are announced to everyone`() =
        runEventTest { deps, alice, _, carol, _ ->
            dir.resolve("announcements.json").writeText("""{ "drops": { "objs": ["logs"] } }""")
            deps.announcer.load(dir)
            val type =
                npcTypeFactory.create {
                    name = "Test monster"
                    hitpoints = 10
                    defaultMode = NpcMode.None
                }
            val npc = spawnNpc(CoordGrid(0, 50, 50, 0, 0), type)

            eventBus.publish(
                NpcDropEvents.Rolled(
                    npc,
                    alice,
                    listOf(DropResult(objs.logs, 2), DropResult(objs.willow_logs, 1)),
                )
            )
            advance()

            assertEquals(listOf(AnnouncementMessages.drop(alpha, "Logs", 2)), carol.broadcasts())
        }

    @Test
    fun GameTestState
        .`the announcement settings file is written on first start and can be reloaded`() =
        runEventTest { deps, alice, _, _, dave ->
            deps.announcer.load(dir)
            val file = dir.resolve("announcements.json")
            assertTrue(file.exists())
            assertEquals(AnnouncementConfig(), AnnouncementConfig.parse(file.readText()))

            file.writeText("""{ "deaths": false }""")
            assertEquals(null, deps.announcer.reload())
            assertFalse(deps.announcer.config.deaths)

            file.writeText("""{ "death": false }""")
            assertTrue(deps.announcer.reload()!!.contains("\"death\""))
            assertFalse(deps.announcer.config.deaths)

            alice.clearChat()
            deps.commands.execute(alice, "announcereload", emptyList())
            assertTrue(alice.chat().single().startsWith("<col=8b1a1a>Not reloaded:</col>"))
            deps.commands.execute(dave, "announcereload", emptyList())
        }

    @Test
    fun GameTestState.`the scoreboard files follow the standings`() =
        runEventTest { deps, alice, _, _, _ ->
            deps.scoreboard.start(dir)
            val json = dir.resolve("leaderboard.json")
            val html = dir.resolve("leaderboard.html")
            assertTrue(json.exists() && html.exists())

            deps.tracker.complete(alice, 306)
            deps.race.attempt(alice, medium)

            val text = json.readText()
            assertTrue(text.contains("\"name\" : \"Alpha\""))
            assertTrue(text.contains("\"points\" : 3"))
            assertTrue(text.contains("\"claims\" : 1"))
            assertTrue(text.contains("\"leaguePoints\" : 30"))
            assertTrue(text.contains("\"Alice\"") && text.contains("\"Bob\""))
            assertTrue(html.readText().contains("Alpha"))

            deps.commands.execute(alice, "leaguefreeze", emptyList())
            assertTrue(json.readText().contains("\"frozen\" : true"))
        }
}
