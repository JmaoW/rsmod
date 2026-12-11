package org.rsmod.content.areas.misc.isleofsouls.race

import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat.gold
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat.racePoints

/** The chat lines of `::teamtasks` and the team task admin commands. */
object RaceMessages {
    const val CLOSED = "Team tasks are not open yet: they cannot be completed."
    const val WIKI =
        "Every team task, and who completed it first, is on the event wiki's Leaderboards page."

    fun progress(claimed: Int, total: Int): String =
        "$claimed of $total team tasks completed so far."

    fun recentHeader(): String = gold("Your team's latest completed tasks:")

    fun recent(task: RaceTask, names: List<String>): String =
        "${task.name} (${task.tier.label}, ${racePoints(task.points)}) - ${names.joinToString(", ")}"

    fun admin(result: RaceAdminResult, taskId: String, what: String): String =
        when (result) {
            RaceAdminResult.Done -> "$what team task ${taskId.uppercase()}."
            RaceAdminResult.NoSuchTask -> "There is no team task \"$taskId\"."
            RaceAdminResult.NoSuchTeam -> "There is no team with that id."
            RaceAdminResult.AlreadyClaimed ->
                "Team task ${taskId.uppercase()} is already completed: ::teamtaskreopen it first."
            RaceAdminResult.NotClaimed -> "Team task ${taskId.uppercase()} is not completed."
        }
}
