package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.events.SkillingPet
import org.rsmod.api.script.onEvent
import org.rsmod.content.other.cluescrolls.ClueEvents
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes the clue tasks: "N <tier> Clue Scrolls" (open that many reward caskets of the tier,
 * counted by the collection log's clue counters) and "Obtain a Clue Geode While Mining". The "Gain
 * N Unique Items From <tier> Clues" tasks count collection log slots, see
 * [LeagueCollectionLogTasks].
 */
class LeagueClueTasks @Inject constructor(private val tracker: LeagueTaskTracker) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<ClueEvents.CasketOpened> {
            for (task in CASKET_TASKS) {
                if (task.tier == tier && completed >= task.caskets) {
                    tracker.complete(player, task.taskId)
                }
            }
        }
        onEvent<ClueEvents.VesselFound> {
            if (skill == SkillingPet.RockGolem) {
                tracker.complete(player, TASK_GEODE)
            }
        }
    }

    /** "Open [caskets] reward caskets of [tier]". */
    internal data class CasketTask(val taskId: Int, val tier: ClueTier, val caskets: Int)

    internal companion object {
        const val TASK_GEODE = 308

        val CASKET_TASKS =
            listOf(
                CasketTask(148, ClueTier.Easy, 1),
                CasketTask(149, ClueTier.Easy, 25),
                CasketTask(150, ClueTier.Easy, 75),
                CasketTask(152, ClueTier.Medium, 1),
                CasketTask(153, ClueTier.Medium, 25),
                CasketTask(154, ClueTier.Medium, 75),
                CasketTask(156, ClueTier.Hard, 1),
                CasketTask(157, ClueTier.Hard, 25),
                CasketTask(158, ClueTier.Hard, 75),
                CasketTask(160, ClueTier.Elite, 1),
                CasketTask(161, ClueTier.Elite, 25),
                CasketTask(162, ClueTier.Elite, 75),
                CasketTask(164, ClueTier.Master, 1),
                CasketTask(165, ClueTier.Master, 25),
                CasketTask(166, ClueTier.Master, 75),
            )
    }
}
