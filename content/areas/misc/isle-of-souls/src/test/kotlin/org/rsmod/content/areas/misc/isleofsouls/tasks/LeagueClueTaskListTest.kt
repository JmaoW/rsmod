package org.rsmod.content.areas.misc.isleofsouls.tasks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LeagueClueTaskListTest {
    private val caskets = LeagueClueTasks.CASKET_TASKS.map { it.taskId }
    private val uniques = (41..59).toList()

    @Test
    fun `every clue task is in the list once`() {
        for (id in caskets + uniques + LeagueClueTasks.TASK_GEODE) {
            assertNotNull(LeagueTaskList.byId[id], "task $id is not in the list")
        }
        assertEquals(LeagueTaskList.all.size, LeagueTaskList.byId.size, "a task id is listed twice")
    }

    @Test
    fun `every unique-items task is counted by the collection log tasks`() {
        val counted = LeagueCollectionLogTasks.tierTasks.map { it.taskId }.toSet()
        for (id in uniques) {
            assertTrue(id in counted, "task $id is not counted")
        }
    }

    @Test
    fun `the new clue tasks are worth 2030 points`() {
        val ids = caskets + uniques
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(2030, ids.sumOf { LeagueTaskList.byId.getValue(it).tier.points })
    }
}
