package org.rsmod.content.areas.misc.isleofsouls.construction

import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.game.entity.Player

/**
 * The league's Construction tasks (Raging Echoes ids, `docs/raging_echoes_tasks.json`). The plank
 * and nexus tasks are completed where those happen; the rest here, from [HouseBuilding]'s events.
 */
class ConstructionTasks(private val tracker: LeagueTaskTracker) : ConstructionListener {
    override fun onEvent(player: Player, event: ConstructionEvent) {
        when (event) {
            // There is nothing to buy on the isle: a house is had by going in (plan decision 9).
            ConstructionEvent.EnteredHouse -> {
                tracker.complete(player, TASK_ENTER)
                tracker.complete(player, TASK_PURCHASE)
            }
            is ConstructionEvent.RoomBuilt -> tracker.complete(player, TASK_ROOM)
            is ConstructionEvent.FurnitureBuilt ->
                FURNITURE_TASKS[event.piece.key]?.let { tracker.complete(player, it) }
            is ConstructionEvent.RoomRemoved,
            is ConstructionEvent.FurnitureRemoved -> Unit
        }
    }

    companion object {
        const val TASK_ENTER = 649
        const val TASK_PURCHASE = 356
        const val TASK_PLANK = 358
        const val TASK_ROOM = 357
        const val TASK_NEXUS = 581

        private val FURNITURE_TASKS =
            mapOf(
                "MAHOGANY_PORTAL_FRAME" to 359,
                "OAK_LARDER" to 360,
                "GILDED_ALTAR" to 570,
                "DEMONIC_THRONE" to 572,
            )
    }
}
