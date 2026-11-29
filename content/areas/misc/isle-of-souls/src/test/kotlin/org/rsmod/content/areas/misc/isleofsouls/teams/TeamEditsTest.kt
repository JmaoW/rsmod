package org.rsmod.content.areas.misc.isleofsouls.teams

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.rsmod.game.entity.PlayerList

/** Renaming and deleting teams, added for the admin panel. */
class TeamEditsTest {
    @TempDir lateinit var dir: Path

    @Test
    fun `a roster team can be renamed, and a blank name falls back to its number`() {
        val roster = TeamRoster()
        roster.create(1, "Alpha")
        roster.assign("alice", 1)

        roster.rename(1, "  Miners ")
        assertEquals("Miners", roster[1]?.name)
        roster.rename(1, " ")
        assertEquals("Team 1", roster[1]?.name)
        assertEquals(setOf("alice"), roster[1]?.members)
        assertThrows(IllegalArgumentException::class.java) { roster.rename(9, "x") }
    }

    @Test
    fun `deleting a roster team frees its members and forgets their display names`() {
        val roster = TeamRoster()
        roster.create(1, "Alpha")
        roster.create(2, "Beta")
        roster.assign("alice", 1, "AlIcE")
        roster.assign("bob", 2)

        val deleted = roster.delete(1)

        assertEquals(setOf("alice"), deleted.members)
        assertNull(roster[1])
        assertNull(roster.teamOf("alice"))
        assertNull(roster.displayName("alice"))
        assertEquals(2, roster.teamOf("bob")?.id)
        assertFalse("AlIcE" in roster.toJson())
        assertThrows(IllegalArgumentException::class.java) { roster.delete(1) }
    }

    @Test
    fun `renaming saves the roster`() {
        val teams = LeagueTeams(PlayerList()) { 1L }.also { it.load(dir) }
        teams.createTeam(1, "Alpha")

        val change = teams.renameTeam(1, "Gamma")

        assertTrue(change.saved)
        assertTrue(dir.resolve("teams.json").readText().contains("Gamma"))
    }

    @Test
    fun `deleting a team clears its progress after a backup, so a new team with its id starts fresh`() {
        dir.resolve("teams.json")
            .writeText("""{"teams":[{"id":1,"name":"Alpha","players":["alice"]}]}""")
        val teams = LeagueTeams(PlayerList()) { 5L }.also { it.load(dir) }
        teams.complete(checkNotNull(teams.team(1)), 303)

        val (team, change) = teams.deleteTeam(1)

        assertEquals("Alpha", team.name)
        assertTrue(change.saved)
        assertNull(teams.team(1))
        assertNull(teams.teamOf("alice"))
        assertTrue(dir.listDirectoryEntries("team-progress.*.bak.json").isNotEmpty())
        val again = teams.createTeam(1, "New")
        assertTrue(again.saved)
        assertTrue(teams.completed(checkNotNull(teams.team(1))).isEmpty())
        assertFalse(Files.readString(dir.resolve("team-progress.json")).contains("303"))
    }
}
