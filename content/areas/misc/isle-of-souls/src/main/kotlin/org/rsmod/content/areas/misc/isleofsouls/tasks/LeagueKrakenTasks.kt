package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.kraken.kraken_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes "Equip a Trident of the Seas" (any form of it: charged, the Kraken's full one,
 * uncharged or enhanced) and "Equip an Abyssal Tentacle", checked on every change of worn gear and
 * at login. The Kraken's kill counts and "Defeat a Cave Kraken" are [LeagueKillTasks]; enhancing a
 * trident and crafting a toxic one are completed by `KrakenItemsScript`.
 */
class LeagueKrakenTasks @Inject constructor(private val tracker: LeagueTaskTracker) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        if (worn.any { obj -> TRIDENTS.any { obj.isType(it) } }) {
            tracker.complete(player, TASK_TRIDENT)
        }
        if (worn.any { it.isType(kraken_objs.abyssal_tentacle) }) {
            tracker.complete(player, TASK_TENTACLE)
        }
    }

    companion object {
        const val TASK_TRIDENT = 722
        const val TASK_TENTACLE = 716

        val TRIDENTS by lazy {
            listOf(
                kraken_objs.trident,
                kraken_objs.trident_full,
                kraken_objs.trident_uncharged,
                kraken_objs.trident_e,
                kraken_objs.trident_e_uncharged,
            )
        }
    }
}
