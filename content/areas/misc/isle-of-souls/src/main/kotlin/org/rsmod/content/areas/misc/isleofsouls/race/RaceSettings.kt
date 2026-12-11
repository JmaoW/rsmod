package org.rsmod.content.areas.misc.isleofsouls.race

/**
 * The `race` object of `event-settings.json`:
 * ```json
 * "race": { "open": false, "points": { "easy": 1, "medium": 3, "hard": 5 } }
 * ```
 *
 * Nothing can be claimed until [open] is `true`, so the race starts when an admin opens it (a live
 * reload). Team totals are worked out from claims, so changing the points changes points already
 * earned.
 */
data class RaceSettings(
    val open: Boolean = false,
    val easy: Int = DEFAULT_EASY,
    val medium: Int = DEFAULT_MEDIUM,
    val hard: Int = DEFAULT_HARD,
) {
    fun pointsFor(tier: RaceTier): Int =
        when (tier) {
            RaceTier.Easy -> easy
            RaceTier.Medium -> medium
            RaceTier.Hard -> hard
        }

    companion object {
        const val DEFAULT_EASY = 1
        const val DEFAULT_MEDIUM = 3
        const val DEFAULT_HARD = 5

        val KEYS = setOf("open", "points")
        val POINT_KEYS = setOf("easy", "medium", "hard")
    }
}
