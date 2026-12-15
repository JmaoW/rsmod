package org.rsmod.content.other.runepouch

import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.interact.ObjIntakeHook
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType

/**
 * "Rune-picking behaviour" (all-settings 306, varbit `take_runes_toggle`): "When enabled, runes you
 * pick up from the ground or make during Runecrafting will attempt to go into your rune pouch, if
 * it contains matching runes."
 *
 * Only a rune already in one of the carried pouch's slots goes in, up to 16,000 in that slot; the
 * rest goes to the inventory as usual. An empty slot is never filled this way. The ground "Take",
 * Telekinetic Grab and the runecraft altars ask through `ObjIntakeHooks`.
 *
 * [pouchable] is the set of compact ids the pouch can hold (the keys of enum 982).
 */
class RunePouchPicking(
    private val compact: CompactRuneRepository,
    private val pouchable: Set<Int>,
) : ObjIntakeHook {
    override fun room(player: Player, type: ObjType, count: Int): Int {
        if (player.vars[varbits.take_runes_toggle] != 1) {
            return 0
        }
        val compactId = compact[type] ?: return 0
        if (compactId !in pouchable) {
            return 0
        }
        val limit = RunePouchSlots.slotCount(player)
        if (limit == 0) {
            return 0
        }
        val slot = RunePouchSlots.slotOf(player, compactId, limit)
        if (slot < 0) {
            return 0
        }
        val room = RunePouchSlots.MAX_AMOUNT - RunePouchSlots.quantity(player, slot)
        return minOf(count, room).coerceAtLeast(0)
    }

    override fun store(player: Player, type: ObjType, count: Int) {
        val compactId = compact[type] ?: return
        val limit = RunePouchSlots.slotCount(player)
        RunePouchSlots.add(player, compactId, count, limit)
    }
}
