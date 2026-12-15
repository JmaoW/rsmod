package org.rsmod.content.areas.misc.isleofsouls.race

import jakarta.inject.Inject
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams

/** The answer to an admin change: whether it was made, and a line saying what happened. */
data class RaceAdminReply(val ok: Boolean, val message: String)

data class RaceClaimantView(
    val teamId: Int,
    val teamName: String,
    val username: String,
    val name: String,
)

data class RaceClaimView(val at: Long, val claimants: List<RaceClaimantView>)

data class RaceTaskView(
    val id: String,
    val name: String,
    val tier: String,
    val category: String,
    val points: Int,
    val description: String,
    val claim: RaceClaimView?,
)

data class RaceMemberRef(val login: String, val name: String)

data class RaceTeamRef(val id: Int, val name: String, val members: List<RaceMemberRef>)

/** Every team task and who completed it, for the admin panel. [open] is `null` when unknown. */
data class RaceTasksView(
    val open: Boolean?,
    val tasks: List<RaceTaskView>,
    val teams: List<RaceTeamRef>,
)

data class RaceHistoryView(
    val at: Long,
    val kind: String,
    val label: String,
    val taskId: String?,
    val taskName: String?,
    val by: String,
    val reason: String?,
    val claim: RaceClaimView?,
    val note: String?,
)

/**
 * The admin side of team tasks, shared by the in-game commands, the control API and the admin
 * panel while the server is stopped: each change goes to [RaceTracker] (which saves it and writes
 * the history) and comes back as a line to show the admin.
 */
class RaceAdmin @Inject constructor(private val race: RaceTracker, private val teams: LeagueTeams) {
    fun complete(
        taskId: String,
        teamId: Int,
        username: String?,
        by: String,
        reason: String?,
        at: Long? = null,
    ): RaceAdminReply {
        val result = race.adminClaim(taskId, teamId, username, by, clean(reason), at)
        val task = RaceTasks.byId[taskId.uppercase()]
        if (result != RaceAdminResult.Done || task == null) {
            return refused(result, taskId)
        }
        val claimant = race.claimOf(task.id)?.claimants?.single()
        val who = claimant?.let { " (${it.name})" }.orEmpty()
        return RaceAdminReply(
            true,
            "Completed ${label(task)} for ${teamName(teamId)}$who: +${task.points} point(s).",
        )
    }

    fun addTeam(
        taskId: String,
        teamId: Int,
        username: String?,
        by: String,
        reason: String?,
    ): RaceAdminReply {
        val result = race.adminAddTeam(taskId, teamId, username, by, clean(reason))
        val task = RaceTasks.byId[taskId.uppercase()]
        if (result != RaceAdminResult.Done || task == null) {
            return refused(result, taskId)
        }
        val claimant = race.claimOf(task.id)?.claimants?.lastOrNull()
        val who = claimant?.let { " (${it.name})" }.orEmpty()
        return RaceAdminReply(
            true,
            "Added ${teamName(teamId)}$who to ${label(task)}: +${task.points} point(s).",
        )
    }

    fun reopen(taskId: String, by: String, reason: String?): RaceAdminReply {
        val before = RaceTasks.byId[taskId.uppercase()]?.let { race.claimOf(it.id) }
        val result = race.adminUnclaim(taskId, by, clean(reason))
        val task = RaceTasks.byId[taskId.uppercase()]
        if (result != RaceAdminResult.Done || task == null || before == null) {
            return refused(result, taskId)
        }
        val lost = before.teamIds.joinToString(", ") { teamName(it) }
        return RaceAdminReply(
            true,
            "Reopened ${label(task)}: $lost lost ${task.points} point(s). " +
                "It can be restored from the history.",
        )
    }

    fun restore(taskId: String, reopenedAt: Long?, by: String, reason: String?): RaceAdminReply {
        val result = race.adminRestore(taskId, reopenedAt, by, clean(reason))
        val task = RaceTasks.byId[taskId.uppercase()]
        if (result != RaceAdminResult.Done || task == null) {
            return refused(result, taskId)
        }
        val back = race.claimOf(task.id)?.teamIds.orEmpty().joinToString(", ") { teamName(it) }
        return RaceAdminReply(true, "Restored ${label(task)} to $back.")
    }

    fun tasks(): RaceTasksView =
        RaceTasksView(
            open = EventSettings.current.race.open,
            tasks =
                RaceTasks.all.map { task ->
                    RaceTaskView(
                        id = task.id,
                        name = task.name,
                        tier = task.tier.label,
                        category = task.category,
                        points = task.points,
                        description = task.description,
                        claim = race.claimOf(task.id)?.let(::claimView),
                    )
                },
            teams =
                teams.teams
                    .sortedBy { it.id }
                    .map { team ->
                        RaceTeamRef(
                            id = team.id,
                            name = team.name,
                            members =
                                team.members.map { login ->
                                    RaceMemberRef(login, teams.nameOf(login))
                                },
                        )
                    },
        )

    fun history(limit: Int = RaceHistory.DEFAULT_LIMIT, taskId: String? = null): List<RaceHistoryView> =
        race.history.recent(limit, taskId).map(::historyView)

    fun historyView(entry: RaceHistoryEntry): RaceHistoryView =
        RaceHistoryView(
            at = entry.at,
            kind = entry.kind.key,
            label = entry.kind.label,
            taskId = entry.taskId,
            taskName = entry.taskId?.let { RaceTasks.byId[it]?.name },
            by = entry.by,
            reason = entry.reason,
            claim = entry.claim?.let(::claimView),
            note = entry.note,
        )

    /** A history line as one chat line, for `::teamtaskhistory`. */
    fun historyLine(entry: RaceHistoryEntry): String {
        val task = entry.taskId?.let { id -> RaceTasks.byId[id]?.let(::label) ?: id }
        val who =
            entry.claim?.claimants?.joinToString(", ") { "${it.name} (${teamName(it.teamId)})" }
        return buildString {
            append(entry.kind.label)
            task?.let { append(" $it") }
            who?.let { append(": $it") }
            entry.note?.let { append(": $it") }
            append(" - by ${entry.by}")
            entry.reason?.let { append(" - \"$it\"") }
        }
    }

    private fun claimView(claim: RaceClaim): RaceClaimView =
        RaceClaimView(
            at = claim.at,
            claimants =
                claim.claimants.map {
                    RaceClaimantView(it.teamId, teamName(it.teamId), it.username, it.name)
                },
        )

    private fun teamName(id: Int): String = teams.team(id)?.name ?: "Team $id"

    private fun label(task: RaceTask): String = "${task.id} (${task.name})"

    private fun refused(result: RaceAdminResult, taskId: String): RaceAdminReply =
        RaceAdminReply(false, RaceMessages.admin(result, taskId, "Changed"))

    private fun clean(reason: String?): String? = reason?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_REASON)

    private companion object {
        const val MAX_REASON = 200
    }
}
