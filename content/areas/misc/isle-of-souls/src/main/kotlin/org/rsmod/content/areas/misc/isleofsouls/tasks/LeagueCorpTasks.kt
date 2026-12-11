package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.corp.corp_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes "Equip a Blessed Spirit Shield" (1010), "Equip a Spectral or Arcane Spirit Shield"
 * (1008) and "Equip an Elysian Spirit Shield" (1009), checked on every change of worn gear and at
 * login. The Beast's kill tasks (1004-1007) are [LeagueKillTasks].
 */
class LeagueCorpTasks @Inject constructor(private val tracker: LeagueTaskTracker) : PluginScript() {
    override fun ScriptContext.startup() {
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        if (worn.any { it.isType(corp_objs.blessed_spirit_shield) }) {
            tracker.complete(player, TASK_BLESSED)
        }
        if (
            worn.any {
                it.isType(corp_objs.spectral_spirit_shield) ||
                    it.isType(corp_objs.arcane_spirit_shield)
            }
        ) {
            tracker.complete(player, TASK_SPECTRAL_OR_ARCANE)
        }
        if (worn.any { it.isType(corp_objs.elysian_spirit_shield) }) {
            tracker.complete(player, TASK_ELYSIAN)
        }
    }

    companion object {
        const val TASK_BLESSED = 1010
        const val TASK_SPECTRAL_OR_ARCANE = 1008
        const val TASK_ELYSIAN = 1009
    }
}
