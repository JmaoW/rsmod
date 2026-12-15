package org.rsmod.server.admin

import java.nio.file.Path
import org.rsmod.content.areas.misc.isleofsouls.admin.TeamMemberView
import org.rsmod.content.areas.misc.isleofsouls.admin.TeamView
import org.rsmod.content.areas.misc.isleofsouls.admin.TeamsView
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueEvent
import org.rsmod.content.areas.misc.isleofsouls.race.RaceAdmin
import org.rsmod.content.areas.misc.isleofsouls.race.RaceAdminReply
import org.rsmod.content.areas.misc.isleofsouls.race.RaceHistory
import org.rsmod.content.areas.misc.isleofsouls.race.RaceHistoryView
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTasksView
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTracker
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeaguePoints
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.PlayerList

/**
 * Team changes while the server is stopped, made with the server's own [LeagueTeams] on the files
 * in `.data/league/` (so they save, and back up progress, exactly as the server would). Every call
 * reads the files fresh. While the server runs, the panel goes through its control API instead.
 */
class OfflineTeams(private val dir: Path) {
    private fun <T> withTeams(block: (LeagueTeams) -> T): T {
        val teams = LeagueTeams(PlayerList(), System::currentTimeMillis)
        teams.load(dir)
        return try {
            block(teams)
        } catch (e: IllegalArgumentException) {
            throw PanelException(e.message ?: "refused")
        } catch (e: IllegalStateException) {
            throw PanelException(e.message ?: "refused")
        }
    }

    private fun race(teams: LeagueTeams): RaceTracker =
        RaceTracker(teams, System::currentTimeMillis).also { it.load(dir) }

    fun view(): TeamsView = withTeams { teams ->
        val frozen = LeagueEvent(System::currentTimeMillis).also { it.load(dir) }.frozen
        val race = race(teams)
        val rows =
            teams.teams.map { team ->
                val done = teams.completed(team).keys
                TeamView(
                    id = team.id,
                    name = team.name,
                    points = LeaguePoints.of(done),
                    tasks = LeaguePoints.taskCount(done),
                    rank = null,
                    racePoints = race.points(team.id),
                    claims = race.claimCount(team.id),
                    members =
                        teams.memberNames(team).zip(team.members).map { (shown, login) ->
                            TeamMemberView(login = login, name = shown.name, online = false)
                        },
                )
            }
        val ranked =
            rows
                .sortedWith(
                    compareByDescending<TeamView> { it.racePoints }.thenByDescending { it.points }
                )
                .mapIndexed { index, row -> row.copy(rank = index + 1) }
        TeamsView(
            frozen = frozen,
            teams = ranked.sortedBy { it.id },
            onlineWithoutTeam = emptyList(),
        )
    }

    fun create(id: Int, name: String): String = withTeams { teams ->
        teams.createTeam(id, name)
        "Created team $id (${teams.team(id)?.name})."
    }

    fun rename(id: Int, name: String): String = withTeams { teams ->
        teams.renameTeam(id, name)
        "Team $id is now called ${teams.team(id)?.name}."
    }

    fun delete(id: Int): String = withTeams { teams ->
        val (team, _) = teams.deleteTeam(id)
        "Deleted team $id (${team.name}); ${team.members.size} member(s) left without a team."
    }

    fun assign(username: String, teamId: Int, displayName: String?): String = withTeams { teams ->
        val team = teams.team(teamId) ?: throw PanelException("there is no team $teamId", 404)
        teams.assign(username, teamId, displayName)
        "${teams.nameOf(username)} is on ${team.name}."
    }

    fun remove(username: String): String = withTeams { teams ->
        val shown = teams.nameOf(username)
        val left = teams.remove(username).previous
        if (left == null) "$shown was not on a team." else "$shown left ${left.name}."
    }

    fun reset(teamId: Int?): String = withTeams { teams ->
        val cleared =
            if (teamId == null) {
                teams.resetAllProgress()
            } else {
                teams.team(teamId) ?: throw PanelException("there is no team $teamId", 404)
                teams.resetProgress(teamId)
            }
        val claims = if (teamId == null) race(teams).resetAll(RaceTracker.BY_PANEL) else 0
        // A full reset is a fresh start, so it lifts a freeze too, as ::teamreset all does.
        val lifted =
            teamId == null &&
                LeagueEvent(System::currentTimeMillis).also { it.load(dir) }.unfreeze()
        val who = if (teamId == null) "every team" else "team $teamId"
        val raceNote = if (teamId == null) " and $claims team task completion(s)" else ""
        "Cleared $cleared completed task(s)$raceNote for $who (backups were kept)." +
            if (lifted) " The standings freeze was lifted." else ""
    }

    // ---- Team tasks ----

    private fun <T> withRace(block: (RaceAdmin) -> T): T = withTeams { teams ->
        block(RaceAdmin(race(teams), teams))
    }

    /** Every team task and who completed it. Whether they are open is not known here. */
    fun raceTasks(): RaceTasksView = withRace { it.tasks().copy(open = null) }

    /**
     * The newest [limit] lines of the team task history, read from the file. Used while the server
     * runs too: only the server writes it, and each line is written whole.
     */
    fun raceHistory(limit: Int = RaceHistory.DEFAULT_LIMIT): List<RaceHistoryView> = withRace {
        it.history(limit)
    }

    fun raceComplete(
        taskId: String,
        teamId: Int,
        username: String?,
        reason: String?,
        at: Long?,
    ): String = withRace {
        it.complete(taskId, teamId, username, RaceTracker.BY_PANEL, reason, at).orThrow()
    }

    fun raceAddTeam(taskId: String, teamId: Int, username: String?, reason: String?): String =
        withRace {
            it.addTeam(taskId, teamId, username, RaceTracker.BY_PANEL, reason).orThrow()
        }

    fun raceReopen(taskId: String, reason: String?): String = withRace {
        it.reopen(taskId, RaceTracker.BY_PANEL, reason).orThrow()
    }

    fun raceRestore(taskId: String, reopenedAt: Long?, reason: String?): String = withRace {
        it.restore(taskId, reopenedAt, RaceTracker.BY_PANEL, reason).orThrow()
    }

    private fun RaceAdminReply.orThrow(): String =
        if (ok) message else throw PanelException(message, 409)
}
