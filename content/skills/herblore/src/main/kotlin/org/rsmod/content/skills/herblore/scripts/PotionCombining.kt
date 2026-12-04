package org.rsmod.content.skills.herblore.scripts

import jakarta.inject.Inject
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onOpHeldU
import org.rsmod.content.skills.herblore.configs.Potion
import org.rsmod.content.skills.herblore.configs.Potions
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

// Using two part-full bottles of the same potion on each other pours them together: the doses go
// into the fuller bottle until it has four, and what is left stays in the other, which becomes an
// empty vial if nothing is. A bottle that is already full is left alone, as nothing could move.
class PotionCombining @Inject constructor() : PluginScript() {
    override fun ScriptContext.startup() {
        val registered = HashSet<Pair<Int, Int>>()
        for (potion in Potions.drinkable) {
            val size = potion.doses.size
            for (first in 1 until size) {
                for (second in first until size) {
                    val a = potion.dose(first)
                    val b = potion.dose(second)
                    if ((b.id to a.id) in registered || !registered.add(a.id to b.id)) {
                        continue
                    }
                    onOpHeldU(a, b) { combine(it, potion, first, second) }
                }
            }
        }
    }

    private fun ProtectedAccess.combine(
        event: HeldUEvents.Type,
        potion: Potion,
        firstDoses: Int,
        secondDoses: Int,
    ) {
        val total = firstDoses + secondDoses
        val full = minOf(total, potion.doses.size)
        val rest = total - full

        // The fuller bottle stays in its slot and takes the doses.
        val firstIsFuller = firstDoses >= secondDoses
        val fullSlot = if (firstIsFuller) event.firstSlot else event.secondSlot
        val restSlot = if (firstIsFuller) event.secondSlot else event.firstSlot
        val restDoses = minOf(firstDoses, secondDoses)

        if (invReplaceSlot(inv, fullSlot, 1, potion.dose(full)).failure) {
            return
        }
        val empty = potion.empty
        val poured =
            when {
                rest > 0 -> invReplaceSlot(inv, restSlot, 1, potion.dose(rest))
                empty != null -> invReplaceSlot(inv, restSlot, 1, empty)
                else -> invDel(inv, potion.dose(restDoses), 1, slot = restSlot)
            }
        if (poured.failure) {
            return
        }
        mes("You have combined the liquid into $full doses.")
    }
}
