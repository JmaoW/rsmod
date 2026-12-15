package org.rsmod.content.areas.misc.isleofsouls.race

import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.writeText
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.ResourceLock
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList

/** Every test swaps [EventSettings.current], so they run one at a time. */
@ResourceLock(EventSettings.TEST_LOCK)
class RaceTrackerTest {
    @TempDir lateinit var dir: Path

    private var now = 1_000L
    private val players = PlayerList()
    private lateinit var teams: LeagueTeams
    private val before = EventSettings.current

    private val attack99 = checkNotNull(RaceTasks.byId["S01"])
    private val zulrah = RaceTasks.all.first { it.tier == RaceTier.Medium }
    private val hard = RaceTasks.all.first { it.tier == RaceTier.Hard }

    @BeforeEach
    fun setUp() {
        open(true)
        dir.resolve("teams.json")
            .writeText(
                """{"teams":[{"id":1,"name":"Alpha","players":["alice","bob"]},""" +
                    """{"id":2,"name":"Bravo","players":["carl"]}]}"""
            )
        teams = LeagueTeams(players) { now }.also { it.load(dir) }
    }

    @AfterEach
    fun tearDown() {
        EventSettings.current = before
    }

    private fun open(value: Boolean) {
        EventSettings.current = EventSettings(race = RaceSettings(open = value))
    }

    private fun tracker(): RaceTracker = RaceTracker(teams) { now }

    private fun login(name: String): Player {
        val player = Player()
        player.username = name
        players[checkNotNull(players.nextFreeSlot())] = player
        return player
    }

    @Test
    fun `the first claim wins and a later one changes nothing`() {
        val race = tracker()
        val alice = login("alice")
        val carl = login("carl")
        race.newCycle()

        assertTrue(race.attempt(alice, attack99))
        race.newCycle()
        assertFalse(race.attempt(carl, attack99))

        val claim = checkNotNull(race.claimOf(attack99.id))
        assertEquals(listOf("alice"), claim.claimants.map { it.username })
        assertEquals(1, race.points(1))
        assertEquals(0, race.points(2))
        assertEquals(1, race.takeClaimed().size)
    }

    @Test
    fun `claims in the same tick are shared and every team earns the points`() {
        val race = tracker()
        val alice = login("alice")
        val bob = login("bob")
        val carl = login("carl")
        race.newCycle()

        assertTrue(race.attempt(alice, hard))
        assertTrue(race.attempt(bob, hard))
        assertTrue(race.attempt(carl, hard))
        assertFalse(race.attempt(alice, hard))

        val claim = checkNotNull(race.claimOf(hard.id))
        assertEquals(listOf(1, 2), claim.teamIds)
        assertEquals(RaceTier.Hard.points, race.points(1))
        assertEquals(RaceTier.Hard.points, race.points(2))
        assertEquals(1, race.claimCount(1))
        assertEquals(3, race.takeClaimed().size)
        assertTrue(race.takeClaimed().isEmpty())
    }

    @Test
    fun `nothing is claimed while the race is closed or without a team`() {
        val race = tracker()
        val nobody = login("nobody")
        val alice = login("alice")

        assertFalse(race.attempt(nobody, attack99))
        open(false)
        assertFalse(race.attempt(alice, attack99))
        assertEquals(0, race.trigger(alice) { true })
        assertNull(race.claimOf(attack99.id))
    }

    @Test
    fun `trigger tries every matching task`() {
        val race = tracker()
        val alice = login("alice")

        val claimed = race.trigger(alice) { it is RaceTrigger.Level && it.stat == "attack" }

        assertEquals(1, claimed)
        assertTrue(race.claimOf(attack99.id) != null)
    }

    @Test
    fun `changing a tier's points rescales totals already earned`() {
        val race = tracker()
        race.attempt(login("alice"), zulrah)

        EventSettings.current = EventSettings(race = RaceSettings(open = true, medium = 10))

        assertEquals(10, race.points(1))
    }

    @Test
    fun `the tie-break time is the team's latest claim`() {
        val race = tracker()
        val alice = login("alice")
        race.newCycle()
        race.attempt(alice, attack99)
        now = 5_000L
        race.newCycle()
        race.attempt(alice, zulrah)

        assertEquals(5_000L, race.reachedAt(1))
        assertNull(race.reachedAt(2))
    }

    @Test
    fun `claims and counters survive a restart`() {
        val first = tracker().also { it.load(dir) }
        first.attempt(login("alice"), attack99)
        first.addTeamCounter(checkNotNull(teams.team(1)), RaceTriggers.BOSS_KILLS, 3)

        val second = tracker().also { it.load(dir) }

        assertEquals("alice", second.claimOf(attack99.id)?.claimants?.single()?.username)
        assertEquals(3, second.teamCounter(1, RaceTriggers.BOSS_KILLS))
    }

    @Test
    fun `an unreadable file stops the load`() {
        dir.resolve(RaceTracker.FILE).writeText("{ not json")

        assertThrows(IllegalStateException::class.java) { tracker().load(dir) }
    }

    @Test
    fun `admins can claim and unclaim`() {
        val race = tracker().also { it.load(dir) }
        var changes = 0
        race.onChange { changes++ }

        assertEquals(RaceAdminResult.Done, race.adminClaim("s01", 2, null))
        assertEquals(RaceAdminResult.AlreadyClaimed, race.adminClaim("S01", 1, "alice"))
        assertEquals(RaceAdminResult.NoSuchTask, race.adminClaim("ZZ9", 1, null))
        assertEquals(RaceAdminResult.NoSuchTeam, race.adminClaim("S02", 9, null))
        assertEquals("carl", race.claimOf("S01")?.claimants?.single()?.username)

        assertEquals(RaceAdminResult.Done, race.adminUnclaim("S01"))
        assertEquals(RaceAdminResult.NotClaimed, race.adminUnclaim("S01"))
        assertNull(race.claimOf("S01"))
        assertEquals(2, changes)
    }

    @Test
    fun `every change goes to the history, newest first`() {
        val race = tracker().also { it.load(dir) }
        val alice = login("alice")
        val bob = login("bob")
        race.newCycle()
        race.attempt(alice, attack99)
        race.attempt(bob, attack99)
        race.adminUnclaim("S01", "panel", "wrong trigger")
        race.adminClaim("S02", 2, "carl", "jamie", null)

        val history = race.history.recent()
        assertEquals(
            listOf(
                RaceHistoryKind.AdminCompleted,
                RaceHistoryKind.Reopened,
                RaceHistoryKind.Joined,
                RaceHistoryKind.Completed,
            ),
            history.map { it.kind },
        )
        val reopen = history[1]
        assertEquals("panel", reopen.by)
        assertEquals("wrong trigger", reopen.reason)
        assertEquals(listOf("alice", "bob"), reopen.claim?.claimants?.map { it.username })
        assertEquals("game", history[3].by)
        assertEquals(listOf(RaceHistoryKind.Reopened, RaceHistoryKind.Joined, RaceHistoryKind.Completed), race.history.recent(taskId = "s01").map { it.kind })

        // The file is read back by a new tracker (and by the admin panel).
        assertTrue(dir.resolve(RaceHistory.FILE).exists())
        assertEquals(history, tracker().also { it.load(dir) }.history.recent())
    }

    @Test
    fun `a reopened completion can be restored with its players and time`() {
        val race = tracker().also { it.load(dir) }
        race.newCycle()
        race.attempt(login("alice"), attack99)
        val original = checkNotNull(race.claimOf("S01"))
        now = 5_000L
        race.adminUnclaim("S01")

        assertEquals(RaceAdminResult.Done, race.adminRestore("S01", null))
        assertEquals(original, race.claimOf("S01"))
        assertEquals(RaceAdminResult.AlreadyClaimed, race.adminRestore("S01", null))
        assertEquals(RaceAdminResult.NoSuchReopen, race.adminRestore("S02", null))
        assertEquals(RaceAdminResult.NoSuchReopen, tracker().adminRestore("S01", 123L))
        assertEquals(RaceHistoryKind.Restored, race.history.recent().first().kind)
    }

    @Test
    fun `an admin can add a missed team and backdate a completion`() {
        val race = tracker().also { it.load(dir) }
        now = 9_000L
        assertEquals(RaceAdminResult.FutureTime, race.adminClaim("S01", 1, "alice", at = 10_000L))
        assertEquals(RaceAdminResult.Done, race.adminClaim("S01", 1, "alice", at = 2_000L))
        assertEquals(2_000L, race.claimOf("S01")?.at)

        assertEquals(RaceAdminResult.TeamAlreadyOnTask, race.adminAddTeam("S01", 1, "bob"))
        assertEquals(RaceAdminResult.NotClaimed, race.adminAddTeam("S02", 2, null))
        assertEquals(RaceAdminResult.Done, race.adminAddTeam("S01", 2, null))
        assertEquals(listOf(1, 2), race.claimOf("S01")?.teamIds)
        assertEquals(2_000L, race.claimOf("S01")?.at)
        assertEquals(1, race.points(2))

        val announced = race.takeAdminClaimed()
        assertEquals(listOf(listOf("alice"), listOf("carl")), announced.map { a -> a.claimants.map { it.username } })
        assertTrue(race.takeAdminClaimed().isEmpty())
    }

    @Test
    fun `admin replies say what happened`() {
        val race = tracker().also { it.load(dir) }
        val admin = RaceAdmin(race, teams)
        val done = admin.complete("s01", 1, "bob", "panel", "  ")
        assertTrue(done.ok)
        assertTrue(done.message.contains("Alpha"), done.message)
        assertNull(race.history.recent().first().reason)

        assertFalse(admin.complete("S01", 2, null, "panel", null).ok)
        val reopened = admin.reopen("S01", "panel", "dispute")
        assertTrue(reopened.ok)
        assertTrue(reopened.message.contains("Alpha lost"), reopened.message)
        assertTrue(admin.restore("S01", null, "panel", null).ok)

        val view = admin.tasks().tasks.first { it.id == "S01" }
        assertEquals("Alpha", view.claim?.claimants?.single()?.teamName)
        assertEquals(listOf("restored", "reopened", "admin-completed"), admin.history().map { it.kind })
        assertTrue(admin.historyLine(race.history.recent()[1]).contains("\"dispute\""))
    }

    @Test
    fun `a reason follows a lone dash in a command`() {
        assertEquals(listOf("B07", "2") to "trigger missed", RaceScript.splitReason(listOf("B07", "2", "-", "trigger", "missed")))
        assertEquals(listOf("B07") to null, RaceScript.splitReason(listOf("B07")))
        assertEquals(listOf("B07", "2", "x-y") to null, RaceScript.splitReason(listOf("B07", "2", "x-y", "-")))
    }

    @Test
    fun `a bad history line is skipped`() {
        dir.resolve(RaceHistory.FILE).writeText("not json\n" + """{"at":1,"kind":"reset","by":"panel","note":"0 cleared"}""" + "\n")
        val history = RaceHistory(dir.resolve(RaceHistory.FILE)).recent()
        assertEquals(listOf(RaceHistoryKind.Reset), history.map { it.kind })
    }

    @Test
    fun `a full reset clears everything and keeps a backup`() {
        val race = tracker().also { it.load(dir) }
        race.attempt(login("alice"), attack99)

        assertEquals(1, race.resetAll())

        assertTrue(race.claims.isEmpty())
        assertTrue(dir.resolve(RaceTracker.FILE).exists())
        assertEquals(1, dir.listDirectoryEntries("race-claims.*.bak.json").size)
        val reset = race.history.recent().first()
        assertEquals(RaceHistoryKind.Reset, reset.kind)
        assertTrue(reset.note!!.startsWith("1 completion(s) cleared, backup race-claims."), reset.note)
    }
}
