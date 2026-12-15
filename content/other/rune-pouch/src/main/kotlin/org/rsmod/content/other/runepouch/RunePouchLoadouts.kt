package org.rsmod.content.other.runepouch

import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.content.other.runepouch.configs.rune_pouch_loadout_varbits as v
import org.rsmod.game.entity.Player
import org.rsmod.game.type.varbit.VarBitType

/**
 * The bank's rune pouch loadouts, kept in the client's own varbits ([v]) so the bank draws them and
 * they save with the player. Loadout `0..3` is a to d; slot `0..3` is pouch slot 1 to 4.
 */
object RunePouchLoadouts {
    const val COUNT: Int = 4

    /** The largest limit the prompt takes; 16,000 is a full slot, the same as no limit (0). */
    const val MAX_LIMIT: Int = 15_999

    private val runes: List<List<List<VarBitType>>> by lazy {
        listOf(
            listOf(
                listOf(v.a_rune1_bitsa, v.a_rune1_bitsb),
                listOf(v.a_rune2_bitsa, v.a_rune2_bitsb),
                listOf(v.a_rune3),
                listOf(v.a_rune4),
            ),
            listOf(listOf(v.b_rune1), listOf(v.b_rune2), listOf(v.b_rune3), listOf(v.b_rune4)),
            listOf(listOf(v.c_rune1), listOf(v.c_rune2), listOf(v.c_rune3), listOf(v.c_rune4)),
            listOf(listOf(v.d_rune1), listOf(v.d_rune2), listOf(v.d_rune3), listOf(v.d_rune4)),
        )
    }

    private val limits: List<List<List<VarBitType>>> by lazy {
        listOf(
            listOf(listOf(v.a_cap1), listOf(v.a_cap2), listOf(v.a_cap3), listOf(v.a_cap4)),
            listOf(listOf(v.b_cap1), listOf(v.b_cap2), listOf(v.b_cap3), listOf(v.b_cap4)),
            listOf(listOf(v.c_cap1), listOf(v.c_cap2), listOf(v.c_cap3), listOf(v.c_cap4)),
            listOf(
                listOf(v.d_cap1),
                listOf(v.d_cap2),
                listOf(v.d_cap3_bitsa, v.d_cap3_bitsb, v.d_cap3_bitsc),
                listOf(v.d_cap4),
            ),
        )
    }

    /** The rune (an enum 982 key) in [slot] of [loadout], or 0 for none. */
    fun rune(player: Player, loadout: Int, slot: Int): Int = read(player, runes[loadout][slot])

    /** The limit in [slot] of [loadout]; 0 means none (fill to 16,000). */
    fun limit(player: Player, loadout: Int, slot: Int): Int = read(player, limits[loadout][slot])

    fun set(player: Player, loadout: Int, slot: Int, rune: Int, limit: Int) {
        write(player, limits[loadout][slot], if (rune == 0) 0 else limit)
        write(player, runes[loadout][slot], rune)
    }

    fun setLimit(player: Player, loadout: Int, slot: Int, limit: Int) {
        write(player, limits[loadout][slot], limit)
    }

    private fun read(player: Player, parts: List<VarBitType>): Int {
        var value = 0
        var shift = 0
        for (part in parts) {
            value = value or (player.vars[part] shl shift)
            shift += part.width
        }
        return value
    }

    private fun write(player: Player, parts: List<VarBitType>, value: Int) {
        var shift = 0
        for (part in parts) {
            val mask = (1 shl part.width) - 1
            VarPlayerIntMapSetter.set(player, part, (value ushr shift) and mask)
            shift += part.width
        }
    }

    private val VarBitType.width: Int
        get() = msb - lsb + 1
}
