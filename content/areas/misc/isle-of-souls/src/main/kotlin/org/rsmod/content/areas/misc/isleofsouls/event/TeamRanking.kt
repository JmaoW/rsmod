package org.rsmod.content.areas.misc.isleofsouls.event

/**
 * A team's score at one moment. [points] are race points (the ranking), from [claims] race tasks;
 * [leaguePoints] and [tasks] are its League Points and completed league tasks. [reachedAt] is when
 * the team made its latest race claim (epoch milliseconds), or `null` if it has none yet.
 */
data class TeamScore(
    val teamId: Int,
    val name: String,
    val points: Int,
    val tasks: Int,
    val reachedAt: Long?,
    val leaguePoints: Int = 0,
    val claims: Int = 0,
)

/** A [score] with its [rank]. Teams with identical scores share a rank. */
data class TeamStanding(val score: TeamScore, val rank: Int) {
    val teamId: Int
        get() = score.teamId

    val name: String
        get() = score.name

    val points: Int
        get() = score.points

    val tasks: Int
        get() = score.tasks

    val leaguePoints: Int
        get() = score.leaguePoints

    val claims: Int
        get() = score.claims
}

/**
 * The ranking rules for the event.
 * 1. More race points ranks higher.
 * 2. On equal race points, more League Points ranks higher.
 * 3. Still level, the team that reached its race total first ranks higher.
 * 4. Teams still level (for example everyone on zero) are listed by name and share a rank.
 */
object TeamRanking {
    private val order =
        compareByDescending<TeamScore> { it.points }
            .thenByDescending { it.leaguePoints }
            .thenBy(nullsLast()) { it.reachedAt }
            .thenBy { it.name.lowercase() }
            .thenBy { it.teamId }

    fun rank(scores: List<TeamScore>): List<TeamStanding> {
        val sorted = scores.sortedWith(order)
        val standings = ArrayList<TeamStanding>(sorted.size)
        for ((index, score) in sorted.withIndex()) {
            val previous = standings.lastOrNull()
            val level =
                previous != null &&
                    previous.points == score.points &&
                    previous.leaguePoints == score.leaguePoints &&
                    previous.score.reachedAt == score.reachedAt
            standings += TeamStanding(score, if (level) previous!!.rank else index + 1)
        }
        return standings
    }

    /** The team in front, or `null` while nobody has any points. */
    fun leader(standings: List<TeamStanding>): TeamStanding? =
        standings.firstOrNull()?.takeIf { it.points > 0 }
}
