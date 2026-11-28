package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.configs.IsleOfSoulsTaskStructs
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_npcs
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_objs
import org.rsmod.content.interfaces.collectionlog.CollectionLogSlotFilled
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Completes the isle's own Hespori tasks (the cache's Leagues has none):
 * - "Defeat the Hespori" and "Defeat the Hespori (Echo)" on the kill (the hero's);
 * - "Obtain a Bottomless Compost Bucket" and "Obtain Nature's Reprisal" when the cleared Hespori
 *   (or Echo) gives one;
 * - "Obtain the Tangleroot Pet" when the pet first fills its collection log slot, from anywhere.
 */
class LeagueHesporiTasks @Inject constructor(private val tracker: LeagueTaskTracker) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDeathEvents.Killed> {
            val hero = hero ?: return@onEvent
            when (npc.type.id) {
                hespori_npcs.boss.id -> tracker.complete(hero, TASK_KILL)
                hespori_npcs.echo_boss.id -> tracker.complete(hero, TASK_ECHO_KILL)
            }
        }
        onEvent<NpcDropEvents.Rolled> {
            val type = npc.type.id
            if (type != hespori_npcs.boss.id && type != hespori_npcs.echo_boss.id) {
                return@onEvent
            }
            if (drops.any { it.obj.id == hespori_objs.bottomless_bucket.id }) {
                tracker.complete(hero, TASK_BUCKET)
            }
            if (drops.any { it.obj.id == hespori_objs.reprisal_uncharged.id }) {
                tracker.complete(hero, TASK_REPRISAL)
            }
        }
        onEvent<CollectionLogSlotFilled> {
            if (obj == hespori_objs.tangleroot.id) {
                tracker.complete(player, TASK_TANGLEROOT)
            }
        }
    }

    companion object {
        const val TASK_KILL = IsleOfSoulsTaskStructs.HESPORI_KILL_TASK
        const val TASK_BUCKET = IsleOfSoulsTaskStructs.HESPORI_BUCKET_TASK
        const val TASK_TANGLEROOT = IsleOfSoulsTaskStructs.HESPORI_TANGLEROOT_TASK
        const val TASK_ECHO_KILL = IsleOfSoulsTaskStructs.HESPORI_ECHO_KILL_TASK
        const val TASK_REPRISAL = IsleOfSoulsTaskStructs.HESPORI_REPRISAL_TASK
    }
}
