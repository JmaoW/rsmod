package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.script.onEvent
import org.rsmod.content.skills.thieving.configs.ThievingObjs
import org.rsmod.content.skills.thieving.scripts.Pickpocketing
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Makes monster drops more likely for players whose relics boost the drop rate. The blood shard
 * (pickpocketed from Vyres) gets the same boost, as it is a race task.
 */
class LeagueDropMod @Inject constructor(private val relics: LeagueRelicTracker) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDropEvents.Modify> { multiplier *= relics.dropMultiplier(hero) }

        onEvent<Pickpocketing.Modifiers> {
            val boost = relics.dropMultiplier(player)
            if (boost != 1.0) {
                rareMultipliers.merge(ThievingObjs.blood_shard.id, boost, Double::times)
            }
        }
    }
}
