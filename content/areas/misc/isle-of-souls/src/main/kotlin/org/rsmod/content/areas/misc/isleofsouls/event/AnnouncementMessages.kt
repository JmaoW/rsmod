package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat.blue
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat.number
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat.racePoints

/**
 * The server-wide announcement lines. Every one starts with a blue `League:` so players can tell
 * them from ordinary game messages, except race claims, which start with who completed the task.
 * Plain text in, finished (colour-tagged) text out.
 */
object AnnouncementMessages {
    private val prefix = blue("League:")

    /** `Alice of Alpha`, or just `Alice` for a player with no team. */
    fun who(name: String, team: String?): String =
        if (team == null) blue(name) else "${blue(name)} of ${blue(team)}"

    fun taskCompleted(who: String, tier: String, task: String): String =
        "$prefix $who has completed the $tier task: ${blue(task)}."

    fun firstToComplete(who: String, tier: String, task: String): String =
        "$prefix $who is the first to complete the $tier task: ${blue(task)}."

    fun levelReached(who: String, level: Int, skill: String): String =
        "$prefix $who has reached level ${number(level)} in ${blue(skill)}."

    fun death(who: String): String = "$prefix $who has died."

    fun drop(who: String, item: String, count: Int): String {
        val received = if (count == 1) blue(item) else "${number(count)} x ${blue(item)}"
        return "$prefix $who has received a rare drop: $received."
    }

    fun pet(who: String, pet: String): String =
        "$prefix $who has a funny feeling like they are being followed: ${blue(pet)}."

    fun petBackpack(who: String, pet: String): String =
        "$prefix $who feels something weird sneaking into their backpack: ${blue(pet)}."

    fun petDuplicate(who: String, pet: String): String =
        "$prefix $who has a funny feeling like they would have been followed: ${blue(pet)}."

    /**
     * One race broadcast: [who] (from [raceWho]) completed [tasks] worth [points] in all.
     * [eachTeam] adds "each" when several teams share the claim.
     */
    fun raceClaimed(who: String, tasks: List<String>, points: Int, eachTeam: Boolean): String {
        val each = if (eachTeam) " each" else ""
        val earned = "(+${points(points)}$each)"
        return if (tasks.size == 1) {
            "$who completed ${blue(tasks.single())} $earned."
        } else {
            val list = tasks.joinToString(", ") { blue(it) }
            "$who completed ${number(tasks.size)} tasks: $list $earned."
        }
    }

    /**
     * The players named on a claim, grouped by team: `Alice of Alpha`, `Alice & Bob of Alpha`,
     * `Alice of Alpha and Carl of Bravo`. [teams] is team name to its players, in claim order.
     */
    fun raceWho(teams: List<Pair<String, List<String>>>): String {
        val parts =
            teams.map { (team, players) ->
                "${players.joinToString(" & ") { blue(it) }} of ${blue(team)}"
            }
        return when (parts.size) {
            0 -> ""
            1 -> parts.single()
            else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
        }
    }

    /** The safety valve's closing line for announcements that were held back. */
    fun held(count: Int): String =
        "$prefix ...and ${number(count)} more ${if (count == 1) "announcement" else "announcements"}."

    private fun points(value: Int): String = if (value == 1) "1 point" else "$value points"

    fun leadTaken(team: String, points: Int): String =
        "$prefix ${blue(team)} has taken the lead with ${racePoints(points)}."

    /** The announcement for a freeze: one line, then the top of the standings. */
    fun frozen(top: List<TeamStanding>): List<String> =
        listOf("$prefix The standings are now frozen.") + top.map(::standingLine)

    fun unfrozen(): String = "$prefix The standings are live again."

    fun standingLine(standing: TeamStanding): String =
        "${standing.rank}. ${blue(standing.name)} - ${racePoints(standing.points)}"
}
