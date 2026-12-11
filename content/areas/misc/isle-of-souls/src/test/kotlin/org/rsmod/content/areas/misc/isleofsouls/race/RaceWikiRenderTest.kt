package org.rsmod.content.areas.misc.isleofsouls.race

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.areas.misc.isleofsouls.event.TeamScore
import org.rsmod.content.areas.misc.isleofsouls.event.TeamStanding
import org.rsmod.content.areas.misc.isleofsouls.teams.teamJson

class RaceWikiRenderTest {
    private val feed =
        RaceFeed(
            updatedAt = 5_000L,
            open = true,
            frozenAt = null,
            settings = RaceSettings(open = true, medium = 4),
            standings =
                listOf(
                    TeamStanding(
                        TeamScore(
                            1,
                            "Alpha",
                            9,
                            12,
                            reachedAt = 4_000L,
                            leaguePoints = 340,
                            claims = 3,
                        ),
                        rank = 1,
                    ) to listOf("Alice", "Bob")
                ),
            claims =
                listOf(
                    RaceClaim(
                        "B38",
                        4_000L,
                        listOf(RaceClaimant(1, "alice", "Alice"), RaceClaimant(2, "carl", "Carl")),
                    )
                ),
            teamNames = mapOf(1 to "Alpha"),
        )

    @Test
    fun `the feed has the points, standings and claims with shown names only`() {
        val json = RaceWikiRender.json(feed)
        val root = teamJson.readTree(json)

        assertTrue(root.get("open").booleanValue())
        assertFalse(root.get("frozen").booleanValue())
        assertEquals(4, root.get("points").get("medium").intValue())
        val alpha = root.get("standings")[0]
        assertEquals("Alpha", alpha.get("name").asText())
        assertEquals(9, alpha.get("points").intValue())
        assertEquals(3, alpha.get("claims").intValue())
        assertEquals(340, alpha.get("leaguePoints").intValue())
        val claimants = root.get("claims").get("B38").get("claimants")
        assertEquals("Alpha", claimants[0].get("teamName").asText())
        assertEquals("Team 2", claimants[1].get("teamName").asText())
        assertFalse(json.contains("\"alice\""))
    }

    @Test
    fun `the script assigns the feed to a window global`() {
        val script = RaceWikiRender.script("{}")

        assertTrue(script.contains("window.ISLE_RACE_CLAIMS = {};"))
    }
}
