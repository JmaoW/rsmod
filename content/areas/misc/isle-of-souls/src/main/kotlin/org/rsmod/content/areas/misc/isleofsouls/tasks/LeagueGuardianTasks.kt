package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes "Equip a Granite Hammer or Granite Ring", checked on every change of worn gear and at
 * login. The Grotesque Guardians' kill tasks are plain kill counts ([LeagueKillTasks], by Dusk).
 */
class LeagueGuardianTasks @Inject constructor(private val tracker: LeagueTaskTracker) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        val granite = listOf(guardian_objs.granite_hammer, guardian_objs.granite_ring)
        if (worn.any { obj -> granite.any { obj.isType(it) } }) {
            tracker.complete(player, TASK_GRANITE)
        }
    }

    companion object {
        const val TASK_GRANITE = 934
    }
}
