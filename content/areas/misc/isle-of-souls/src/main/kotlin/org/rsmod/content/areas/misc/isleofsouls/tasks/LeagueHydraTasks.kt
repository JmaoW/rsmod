package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.hydra.hydra_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes the Alchemical Hydra's gear tasks, checked on every change of worn gear and at login:
 * "Equip Boots of Brimstone", "Equip Ferocious Gloves", "Equip a Brimstone Ring", "Equip a Dragon
 * Hunter Lance" and "Equip a Bonecrusher necklace". Its kill counts are [LeagueKillTasks].
 */
class LeagueHydraTasks @Inject constructor(private val tracker: LeagueTaskTracker) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        for ((task, obj) in GEAR) {
            if (worn.any { it.isType(obj) }) {
                tracker.complete(player, task)
            }
        }
    }

    companion object {
        const val TASK_BOOTS = 123
        const val TASK_GLOVES = 128
        const val TASK_LANCE = 129
        const val TASK_RING = 130
        const val TASK_NECKLACE = 1069

        val GEAR: List<Pair<Int, ObjType>> by lazy {
            listOf(
                TASK_BOOTS to hydra_objs.boots_of_brimstone,
                TASK_GLOVES to hydra_objs.ferocious_gloves,
                TASK_LANCE to hydra_objs.dragonhunter_lance,
                TASK_RING to hydra_objs.brimstone_ring,
                TASK_NECKLACE to hydra_objs.bonecrusher_necklace,
            )
        }
    }
}
