package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.content.areas.misc.isleofsouls.cerberus.Cerberus
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_objs
import org.rsmod.content.areas.misc.isleofsouls.cerberus.infernal_objs
import org.rsmod.content.areas.misc.isleofsouls.configs.IsleOfSoulsTaskStructs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes the Cerberus tasks that are not a plain kill count (those are [LeagueKillTasks]):
 * - "Defeat Cerberus Before She Summons Souls" (the isle's own task, after the cache's Leagues
 *   one): for everyone in the chamber when she dies, if her souls never came out in that fight.
 * - "Equip Some Primordial, Pegasian or Eternal Boots" and "Equip an Infernal Tool", checked on
 *   every change of worn gear and at login.
 */
class LeagueCerberusTasks
@Inject
constructor(private val tracker: LeagueTaskTracker, private val cerberus: Cerberus) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDeathEvents.Killed> {
            if (npc.type.id != cerberus_npcs.boss.id) {
                return@onEvent
            }
            for (player in cerberus.killedBeforeSouls(npc)) {
                tracker.complete(player, IsleOfSoulsTaskStructs.CERBERUS_BEFORE_SOULS_TASK)
            }
        }
        onWearposChange { checkGear(player) }
        onPlayerLogin { checkGear(player) }
    }

    private fun checkGear(player: Player) {
        val worn = player.worn.objs.filterNotNull()
        if (worn.any { obj -> BOOTS.any { obj.isType(it) } }) {
            tracker.complete(player, TASK_BOOTS)
        }
        if (worn.any { obj -> TOOLS.any { obj.isType(it) } }) {
            tracker.complete(player, TASK_INFERNAL_TOOL)
        }
    }

    companion object {
        const val TASK_BOOTS = 799
        const val TASK_INFERNAL_TOOL = 767

        val BOOTS =
            listOf(
                cerberus_objs.primordial_boots,
                cerberus_objs.pegasian_boots,
                cerberus_objs.eternal_boots,
            )

        val TOOLS =
            listOf(
                cerberus_objs.infernal_axe,
                cerberus_objs.infernal_pickaxe,
                cerberus_objs.infernal_harpoon,
                infernal_objs.axe_uncharged,
                infernal_objs.pickaxe_uncharged,
                infernal_objs.harpoon_uncharged,
            )
    }
}
