package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.thermy_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes "Equip an Occult Necklace" (the necklace or its ornament kit version), checked on every
 * change of worn gear and at login. The Thermonuclear smoke devil's kill counts are
 * [LeagueKillTasks].
 */
class LeagueThermyTasks @Inject constructor(private val tracker: LeagueTaskTracker) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        if (worn.any { obj -> NECKLACES.any { obj.isType(it) } }) {
            tracker.complete(player, TASK_OCCULT)
        }
    }

    companion object {
        const val TASK_OCCULT = 723

        val NECKLACES = listOf(thermy_objs.occult_necklace, thermy_objs.occult_necklace_ornament)
    }
}
