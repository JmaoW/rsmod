package org.rsmod.content.areas.misc.isleofsouls.race

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueStandings
import org.rsmod.content.areas.misc.isleofsouls.event.TeamStanding
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.teamJson

/**
 * Keeps the event wiki's Leaderboards page live: after every claim, team change or freeze it
 * rewrites `wiki/data/race-claims.js` (loaded by `wiki/leaderboards.html`, which reloads it every
 * half a minute) and `race-claims.json` beside it. The wiki is served from the server PC, so it is
 * the same folder. Nothing is written when there is no `wiki/data` folder (a server started from
 * somewhere else).
 *
 * Only shown names go in, never login names.
 */
class RaceWikiFeed
@Inject
constructor(
    private val race: RaceTracker,
    private val teams: LeagueTeams,
    private val standings: LeagueStandings,
    private val event: LeagueEvent,
) {
    private var dir: Path? = null

    fun start(dir: Path = DEFAULT_DIR) {
        if (!Files.isDirectory(dir)) {
            logger.info {
                "No ${dir.toAbsolutePath()} folder: the wiki's team task completions are not written."
            }
            return
        }
        this.dir = dir
        race.onChange(::refresh)
        teams.onChange(::refresh)
        event.onChange(::refresh)
        refresh()
    }

    fun refresh() {
        val folder = dir ?: return
        val json = RaceWikiRender.json(current())
        try {
            LeagueFiles.writeAtomically(folder.resolve(JSON_FILE), json)
            LeagueFiles.writeAtomically(folder.resolve(JS_FILE), RaceWikiRender.script(json))
        } catch (e: IOException) {
            logger.error(e) { "Could not write the wiki's team task completions to $folder." }
        }
    }

    fun current(): RaceFeed {
        val names = teams.teams.associate { it.id to it.name }
        return RaceFeed(
            updatedAt = System.currentTimeMillis(),
            open = race.open,
            frozenAt = event.frozenAt,
            settings = EventSettings.current.race,
            standings =
                standings.official().map { standing ->
                    val players =
                        teams.team(standing.teamId)?.let(teams::memberNames).orEmpty().map {
                            it.name
                        }
                    standing to players
                },
            claims = race.claims.sortedBy { it.at },
            teamNames = names,
        )
    }

    private companion object {
        val DEFAULT_DIR: Path = Paths.get("wiki", "data")
        const val JSON_FILE = "race-claims.json"
        const val JS_FILE = "race-claims.js"
        private val logger = InlineLogger()
    }
}

/** Everything the wiki's Leaderboards page shows that changes during the event. */
data class RaceFeed(
    val updatedAt: Long,
    val open: Boolean,
    val frozenAt: Long?,
    val settings: RaceSettings,
    val standings: List<Pair<TeamStanding, List<String>>>,
    val claims: List<RaceClaim>,
    val teamNames: Map<Int, String>,
)

/** Turns a [RaceFeed] into the wiki's files. Pure, so it can be tested without a server. */
object RaceWikiRender {
    fun json(feed: RaceFeed): String {
        val root = teamJson.createObjectNode()
        root.put("updatedAt", feed.updatedAt)
        root.put("open", feed.open)
        root.put("frozen", feed.frozenAt != null)
        feed.frozenAt?.let { root.put("frozenAt", it) }
        val points = root.putObject("points")
        for (tier in RaceTier.entries) {
            points.put(tier.key, feed.settings.pointsFor(tier))
        }
        val teams = root.putArray("standings")
        for ((standing, players) in feed.standings) {
            val node = teams.addObject()
            node.put("rank", standing.rank)
            node.put("team", standing.teamId)
            node.put("name", standing.name)
            node.put("points", standing.points)
            node.put("claims", standing.claims)
            node.put("leaguePoints", standing.leaguePoints)
            val names = node.putArray("players")
            players.forEach(names::add)
        }
        val claims = root.putObject("claims")
        for (claim in feed.claims) {
            val node = claims.putObject(claim.taskId)
            node.put("at", claim.at)
            val array = node.putArray("claimants")
            for (claimant in claim.claimants) {
                val entry = array.addObject()
                entry.put("team", claimant.teamId)
                entry.put("teamName", feed.teamNames[claimant.teamId] ?: "Team ${claimant.teamId}")
                entry.put("name", claimant.name)
            }
        }
        return teamJson.writerWithDefaultPrettyPrinter().writeValueAsString(root)
    }

    /** The page loads this as a script, so it works from disk as well as over http. */
    fun script(json: String): String =
        "// Written by the game server; do not edit.\nwindow.ISLE_RACE_CLAIMS = $json;\n"
}
