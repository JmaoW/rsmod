package org.rsmod.content.other.runepouch

import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isAnyType
import org.rsmod.game.type.varbit.VarBitType

/**
 * The runes a player keeps in their rune pouch. OSRS keeps them on the player, not on the item:
 * slot N is varbit `rune_pouch_type_N` (a compact rune id, the key of enum 982
 * `rune_pouch_index_to_rune`) and varbit `rune_pouch_quantity_N`. The spellbook, the pouch screen
 * (interface 190), the bank's pouch view and `MagicRuneManager` all read these varbits.
 *
 * A slot whose quantity is 0 is empty whatever its type says: spells lower the quantity and leave
 * the type, and the client's `rune_pouch_getslot` treats such a slot as empty too.
 */
object RunePouchSlots {
    /** The most one slot holds (OSRS Wiki, "Rune pouch"). */
    const val MAX_AMOUNT: Int = 16_000

    /** Slots of the rune pouch and its locked form. */
    const val REGULAR_SLOTS: Int = 3

    /** Slots of the divine rune pouch and its locked form. */
    const val DIVINE_SLOTS: Int = 4

    private val types: List<VarBitType> =
        listOf(
            varbits.rune_pouch_type_1,
            varbits.rune_pouch_type_2,
            varbits.rune_pouch_type_3,
            varbits.rune_pouch_type_4,
        )

    private val quantities: List<VarBitType> =
        listOf(
            varbits.rune_pouch_quantity_1,
            varbits.rune_pouch_quantity_2,
            varbits.rune_pouch_quantity_3,
            varbits.rune_pouch_quantity_4,
        )

    val pouches =
        listOf(objs.rune_pouch, objs.rune_pouch_l, objs.divine_rune_pouch, objs.divine_rune_pouch_l)

    /**
     * How many slots the carried pouch has: 4 with a divine pouch, 3 with a regular one, 0 with
     * none. A player owns one pouch, but if more are carried the one with the most slots counts, as
     * `MagicRuneManager` does.
     */
    fun slotCount(player: Player): Int =
        when {
            player.inv.any { it.isAnyType(objs.divine_rune_pouch, objs.divine_rune_pouch_l) } ->
                DIVINE_SLOTS
            player.inv.any { it.isAnyType(objs.rune_pouch, objs.rune_pouch_l) } -> REGULAR_SLOTS
            else -> 0
        }

    /** The compact rune id in [slot] (0-based), or 0 when the slot is empty. */
    fun type(player: Player, slot: Int): Int =
        if (quantity(player, slot) > 0) player.vars[types[slot]] else 0

    fun quantity(player: Player, slot: Int): Int = player.vars[quantities[slot]]

    fun set(player: Player, slot: Int, type: Int, quantity: Int) {
        val empty = quantity <= 0
        VarPlayerIntMapSetter.set(player, quantities[slot], if (empty) 0 else quantity)
        VarPlayerIntMapSetter.set(player, types[slot], if (empty) 0 else type)
    }

    fun isEmpty(player: Player): Boolean = types.indices.none { quantity(player, it) > 0 }

    /** The slot holding [type] among the first [limit] slots, or -1. */
    fun slotOf(player: Player, type: Int, limit: Int): Int =
        (0 until limit).firstOrNull { type(player, it) == type } ?: -1

    /**
     * How many of [type] the pouch can take: what is left of 16,000 in the slot that holds it, or
     * 16,000 in the first empty slot. A rune held in a slot past [limit] (a divine pouch's 4th slot
     * while only a regular pouch is carried) can't be added to.
     */
    fun room(player: Player, type: Int, limit: Int): Int {
        val held = (types.indices).firstOrNull { type(player, it) == type }
        if (held != null) {
            return if (held < limit) MAX_AMOUNT - quantity(player, held) else 0
        }
        val free = (0 until limit).any { quantity(player, it) <= 0 }
        return if (free) MAX_AMOUNT else 0
    }

    /** Adds [count] of [type], which must fit (see [room]). */
    fun add(player: Player, type: Int, count: Int, limit: Int) {
        val held = slotOf(player, type, limit)
        if (held >= 0) {
            set(player, held, type, quantity(player, held) + count)
            return
        }
        val free = (0 until limit).first { quantity(player, it) <= 0 }
        set(player, free, type, count)
    }

    /** Swaps two slots, as the client does when a rune is dragged onto another slot. */
    fun swap(player: Player, first: Int, second: Int) {
        val firstType = type(player, first)
        val firstQuantity = quantity(player, first)
        set(player, first, type(player, second), quantity(player, second))
        set(player, second, firstType, firstQuantity)
    }
}
