package org.rsmod.content.areas.misc.isleofsouls.tasks

/**
 * League points worked out from completed task ids, the same way team members' points are
 * ([LeagueTaskTracker.points]). For tools outside the game, such as the admin panel's view of the
 * teams while the server is down.
 */
object LeaguePoints {
    /** The points [taskIds] are worth with the current task points; unknown ids count nothing. */
    fun of(taskIds: Collection<Int>): Int =
        taskIds.sumOf { LeagueTaskList.byId[it]?.tier?.points ?: 0 }

    /** How many of [taskIds] are real league tasks. */
    fun taskCount(taskIds: Collection<Int>): Int = taskIds.count { it in LeagueTaskList.byId }
}
