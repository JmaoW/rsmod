package org.rsmod.content.other.special.attacks.magic

import jakarta.inject.Inject
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.spells.runes.combo.ComboRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.content.interfaces.bank.BankMaterials
import org.rsmod.content.other.special.attacks.configs.trident_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.isAnyType
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.isType
import org.rsmod.game.type.varbit.VarBitType

/**
 * What a trident's charges are paid with (OSRS Wiki, "Trident of the Seas"): a death rune, a chaos
 * rune, five fire runes and the extra resource ([TridentForm.extra]) per charge. Combination runes
 * made with fire (lava, smoke, steam) count as fire runes, one for one, and runes in a rune pouch
 * count when charging by hand. Rune substitutes (elemental staves, the Fountain of Rune) do not.
 *
 * Runes are taken from the plain stack first, then the pouch, then the combination runes.
 */
class TridentMaterials
@Inject
constructor(private val combos: ComboRuneRepository, private val compact: CompactRuneRepository) {
    /** Where the materials come from. */
    interface Stock {
        fun count(type: ObjType): Int

        /** Takes [count] of [type]; only called after [count] said there was enough. */
        fun take(type: ObjType, count: Int)
    }

    /** The runes that pay for fire runes, in the order they are used. */
    private val fireRunes: List<ObjType> by lazy {
        val fire = trident_objs.fire_rune
        val withFire =
            combos.comboRunes
                .filter { it.first.isType(fire) || it.second.isType(fire) }
                .map { it.rune }
        listOf(fire) + withFire
    }

    /** How many charges [stock] pays for. */
    fun affordable(stock: Stock, form: TridentForm): Int =
        minOf(
            stock.count(trident_objs.death_rune),
            stock.count(trident_objs.chaos_rune),
            fireRunes.sumOf(stock::count) / TridentForm.FIRE_PER_CHARGE,
            stock.count(form.extra) / form.extraPerCharge,
        )

    /** Takes what [charges] charges cost from [stock]: false, taking nothing, if it can't pay. */
    fun take(stock: Stock, form: TridentForm, charges: Int): Boolean {
        if (charges <= 0 || affordable(stock, form) < charges) {
            return false
        }
        stock.take(trident_objs.death_rune, charges)
        stock.take(trident_objs.chaos_rune, charges)
        var fire = charges * TridentForm.FIRE_PER_CHARGE
        for (rune in fireRunes) {
            val used = minOf(fire, stock.count(rune))
            if (used > 0) {
                stock.take(rune, used)
                fire -= used
            }
        }
        stock.take(form.extra, charges * form.extraPerCharge)
        return true
    }

    /** [player]'s inventory and, if they carry one, their rune pouch. */
    fun held(player: Player): Stock = HeldStock(player, pouchSlots(player))

    /** The bank that is open; nothing is taken from the inventory. */
    fun bank(materials: BankMaterials): Stock =
        object : Stock {
            override fun count(type: ObjType): Int = materials.count(type)

            override fun take(type: ObjType, count: Int) {
                check(materials.take(type, count)) { "Bank lost $count of $type mid-charge." }
            }
        }

    /** The pouch's rune type and count varbits (the divine pouch has a fourth slot). */
    private fun pouchSlots(player: Player): List<Pair<VarBitType, VarBitType>> {
        val inv = player.inv
        val divine = inv.any { it.isAnyType(objs.divine_rune_pouch, objs.divine_rune_pouch_l) }
        val regular = inv.any { it.isAnyType(objs.rune_pouch, objs.rune_pouch_l) }
        if (!divine && !regular) {
            return emptyList()
        }
        val slots =
            mutableListOf(
                varbits.rune_pouch_type_1 to varbits.rune_pouch_quantity_1,
                varbits.rune_pouch_type_2 to varbits.rune_pouch_quantity_2,
                varbits.rune_pouch_type_3 to varbits.rune_pouch_quantity_3,
            )
        if (divine) {
            slots += varbits.rune_pouch_type_4 to varbits.rune_pouch_quantity_4
        }
        return slots
    }

    private inner class HeldStock(
        private val player: Player,
        private val pouch: List<Pair<VarBitType, VarBitType>>,
    ) : Stock {
        override fun count(type: ObjType): Int = invCount(type) + pouchCount(type)

        override fun take(type: ObjType, count: Int) {
            val fromInv = minOf(count, invCount(type))
            if (fromInv > 0) {
                val deleted = player.invDel(player.inv, type, fromInv, strict = true)
                check(deleted.success) { "Could not take $fromInv of $type from the inventory." }
            }
            var left = count - fromInv
            val id = compact[type] ?: return
            for ((typeBit, countBit) in pouch) {
                if (left == 0) {
                    return
                }
                if (player.vars[typeBit] != id) {
                    continue
                }
                val used = minOf(left, player.vars[countBit])
                // As spells do (MagicRuneManager), only the count changes.
                VarPlayerIntMapSetter.set(player, countBit, player.vars[countBit] - used)
                left -= used
            }
        }

        private fun invCount(type: ObjType): Int =
            player.inv.sumOf { if (it.isType(type)) it!!.count else 0 }

        private fun pouchCount(type: ObjType): Int {
            val id = compact[type] ?: return 0
            return pouch.sumOf { (typeBit, countBit) ->
                if (player.vars[typeBit] == id) player.vars[countBit] else 0
            }
        }
    }
}
