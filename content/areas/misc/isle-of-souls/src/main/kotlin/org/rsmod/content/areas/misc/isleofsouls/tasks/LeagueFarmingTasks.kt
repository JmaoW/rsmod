package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.configs.PatchKind
import org.rsmod.content.skills.farming.model.CompostBin
import org.rsmod.game.entity.Player

/**
 * Completes the league's Farming tasks from the events the farming skill publishes. The level and
 * experience tasks are with the other skills' in [LeagueSkillTasks].
 *
 * Tasks that named a place (Prifddinas, the Troll Stronghold, Weiss, Al Kharid, Catherby) complete
 * at the isle's farm now (see `IsleOfSoulsTaskEdits`). Tasks for content the isle does not have
 * (the Farming Guild and its contracts, Tithe Farm, anima and redwood, grapes, hardwood trees) are
 * not in the list, and nor is "Create a Compost Potion" (Herblore has no compost potion yet).
 */
class LeagueFarmingTasks @Inject constructor(private val tracker: LeagueTaskTracker) {
    fun onRaked(player: Player) {
        tracker.complete(player, TASK_RAKE)
    }

    fun onPlanted(player: Player, patch: FarmingPatch) {
        if (patch.kind == PatchKind.Allotment) {
            tracker.complete(player, TASK_PLANT_ALLOTMENT)
        }
    }

    fun onProtected(player: Player) {
        tracker.complete(player, TASK_PROTECT)
    }

    fun onHarvested(player: Player, crop: Crop) {
        when (crop.key) {
            "irit" -> tracker.complete(player, TASK_HARVEST_IRIT)
            "sweetcorn" -> tracker.complete(player, TASK_HARVEST_SWEETCORN)
            "snapdragon" -> tracker.complete(player, TASK_HARVEST_SNAPDRAGON)
        }
        if (crop.kind == PatchKind.Herb) {
            tracker.complete(player, TASK_HARVEST_ANY_HERB)
        }
    }

    fun onChecked(player: Player, crop: Crop) {
        if (crop.kind == PatchKind.FruitTree) {
            tracker.complete(player, TASK_CHECK_FRUIT_TREE)
        }
        when (crop.key) {
            "potato_cactus" -> tracker.complete(player, TASK_CHECK_POTATO_CACTUS)
            "dragonfruit" -> tracker.complete(player, TASK_CHECK_DRAGONFRUIT)
        }
    }

    fun onCompostTaken(player: Player, tier: Int) {
        if (tier == CompostBin.SUPER) {
            tracker.complete(player, TASK_SUPERCOMPOST)
        }
    }

    companion object {
        const val TASK_RAKE = 280
        const val TASK_PLANT_ALLOTMENT = 281
        const val TASK_PROTECT = 282
        const val TASK_HARVEST_IRIT = 283
        const val TASK_SUPERCOMPOST = 284
        const val TASK_CHECK_FRUIT_TREE = 285
        const val TASK_HARVEST_SWEETCORN = 516
        const val TASK_HARVEST_ANY_HERB = 779
        const val TASK_HARVEST_SNAPDRAGON = 576
        const val TASK_CHECK_POTATO_CACTUS = 858
        const val TASK_CHECK_DRAGONFRUIT = 703
    }
}
