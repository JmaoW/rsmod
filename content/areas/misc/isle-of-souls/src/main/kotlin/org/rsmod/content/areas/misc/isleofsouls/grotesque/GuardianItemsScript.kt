package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.random.GameRandom
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpHeldU
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Guardians' items that need more than their cache stats:
 * - The **brittle key**: a gargoyle drops it 1 in [KEY_CHANCE] (wiki), to a player who has not yet
 *   unlocked the roof and is not carrying one. In OSRS it needs a gargoyle Slayer task; the isle,
 *   as Raging Echoes, does not ask for one. Not boosted by the drop relics.
 * - The **black tourmaline core** used on Bandos boots makes guardian boots (wiki: no level, the
 *   core is used up).
 *
 * The granite hammer works as a rock hammer (`SlayerFinishing`) and has its special attack in the
 * special attacks module; the granite ring and gloves, the maul and the jar of stone need nothing
 * more; Noon is a pet of the pets module.
 */
class GuardianItemsScript @Inject constructor(private val random: GameRandom) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDropEvents.Modify> {
            if (npc.visType.name.equals(GARGOYLE, ignoreCase = true) && wantsKey(hero)) {
                if (random.of(KEY_CHANCE) == 0) {
                    guaranteed += DropResult(guardian_objs.brittle_key, 1)
                }
            }
        }
        onOpHeldU(guardian_objs.tourmaline_core, guardian_objs.bandos_boots) { makeBoots() }
    }

    private fun wantsKey(player: Player): Boolean =
        player.vars[guardian_varbits.roof_unlocked] == 0 && guardian_objs.brittle_key !in player.inv

    private fun ProtectedAccess.makeBoots() {
        if (invDel(inv, guardian_objs.tourmaline_core, 1).failure) {
            return
        }
        if (invReplace(inv, guardian_objs.bandos_boots, 1, guardian_objs.guardian_boots).failure) {
            return
        }
        mes(BOOTS_MESSAGE)
    }

    companion object {
        const val GARGOYLE = "Gargoyle"
        const val KEY_CHANCE = 150
        const val BOOTS_MESSAGE =
            "The second you hold your tourmaline core by the Bandos boots, the core is absorbed " +
                "rapidly."
    }
}
