package org.rsmod.content.other.special.attacks.magic

import jakarta.inject.Inject
import kotlin.math.min
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.obj.charges.ObjChargeManager
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.righthand
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.script.onProtectedEvent
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.content.interfaces.bank.BankMaterials
import org.rsmod.content.interfaces.bank.BankObjEvents
import org.rsmod.content.other.special.attacks.configs.trident_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Charging, checking and uncharging the tridents (OSRS Wiki, "Trident of the Seas" and "Trident of
 * the Swamp"). Using a death rune, chaos rune, fire rune, combination rune or the extra resource
 * (coins for the seas, Zulrah's scales for the swamp) on a trident asks how many charges to add, up
 * to what the inventory and rune pouch pay for and what the trident still holds. A charge is one
 * death rune, one chaos rune, five fire runes and 10 coins or a scale ([TridentMaterials]);
 * charging needs 75 Magic (78 for the swamp). Uncharging gives the runes and scales back, never the
 * coins, and always as fire runes, whatever paid for them.
 *
 * In the bank, "Configure-Charges" (with the "Bank item options" setting on) sets how many charges
 * that kind of trident should hold as it is withdrawn; withdrawing a charged one then tops it up to
 * that, paid from the bank. It never takes charges off. 0 turns it off.
 *
 * The Kraken's fully charged trident counts as 2,500 charges and turns into an ordinary charged one
 * when it is uncharged.
 */
class TridentCharging
@Inject
constructor(
    private val charges: ObjChargeManager,
    private val objRepo: ObjRepository,
    private val materials: TridentMaterials,
) : PluginScript() {
    override fun ScriptContext.startup() {
        for (form in TridentForm.all) {
            onOpHeld3(form.charged) { check(inv[it.slot]) }
            onOpHeld3(form.uncharged) { check(inv[it.slot]) }
            onOpWorn2(form.charged) { check(player.righthand) }
            onOpHeld4(form.charged) { uncharge(inv, it.slot) }
            for (resource in resources(form)) {
                onOpHeldU(form.charged, resource) { charge(inv, it.firstSlot, form) }
                onOpHeldU(form.uncharged, resource) { charge(inv, it.firstSlot, form) }
            }
            onProtectedEvent<BankObjEvents.ConfigureCharges>(form.charged.id) {
                configureBankCharges(form)
            }
            onProtectedEvent<BankObjEvents.Withdrawn>(form.charged.id) {
                chargeFromBank(form, it.invSlot, it.materials)
            }
        }
        val seas = TridentForm.all.first()
        onOpHeld3(TridentForm.FULL) { check(inv[it.slot]) }
        onOpWorn2(TridentForm.FULL) { check(player.righthand) }
        onOpHeld4(TridentForm.FULL) { uncharge(inv, it.slot) }
        for (resource in resources(seas)) {
            onOpHeldU(TridentForm.FULL, resource) { mes("Your ${seas.name} is fully charged.") }
        }
    }

    /** What can be used on a trident to charge it: the runes, combination runes and the extra. */
    private fun resources(form: TridentForm): List<ObjType> =
        listOf(trident_objs.death_rune, trident_objs.chaos_rune, trident_objs.fire_rune) +
            trident_objs.fire_combination_runes +
            form.extra

    private fun ProtectedAccess.check(obj: InvObj?) {
        val form = TridentForm.of(obj) ?: return
        mes("Your ${form.name} has ${TridentForm.charges(obj).formatAmount} charges.")
    }

    /** How many charges what [player][ProtectedAccess] carries (rune pouch included) pays for. */
    private fun ProtectedAccess.affordable(form: TridentForm): Int =
        materials.affordable(materials.held(player), form)

    private suspend fun ProtectedAccess.charge(inventory: Inventory, slot: Int, form: TridentForm) {
        if (player.statBase(stats.magic) < form.magicLevel) {
            mes("You need a Magic level of ${form.magicLevel} to charge the ${form.name}.")
            return
        }
        val current = TridentForm.charges(inventory[slot])
        if (current >= form.maxCharges) {
            mes("Your ${form.name} is fully charged.")
            return
        }
        val most = min(form.maxCharges - current, affordable(form))
        if (most <= 0) {
            mes(form.chargeCost)
            return
        }
        val requested =
            min(countDialog("How many charges do you want to apply? (Up to $most)"), most)
        if (requested <= 0) {
            return
        }
        // The dialogue gave the player time: count again before anything is taken.
        if (requested > affordable(form) || !form.owns(inventory[slot])) {
            return
        }
        if (!materials.take(materials.held(player), form, requested)) {
            return
        }
        charges.addCharges(inventory, slot, requested, varobjs.trident_charges, form.maxCharges)
        val total = TridentForm.charges(inventory[slot])
        mes("You add $requested charges to your ${form.name}. It now has ${total.formatAmount}.")
    }

    /** "Configure-Charges" on a charged trident in the bank. */
    private suspend fun ProtectedAccess.configureBankCharges(form: TridentForm) {
        val current = vars[form.bankCharges]
        val now = if (current > 0) "now ${current.formatAmount}" else "now off"
        val input =
            countDialog(
                "Charges to give your ${form.name} as you withdraw it ($now; 0 turns it off):"
            )
        val target = input.coerceIn(0, form.maxCharges)
        vars[form.bankCharges] = target
        if (target == 0) {
            mes("Your ${form.name} will no longer be charged as you withdraw it.")
        } else {
            mes(
                "Your ${form.name} will be charged up to ${target.formatAmount} charges, from " +
                    "your bank, as you withdraw it."
            )
        }
    }

    /** A charged trident just left the bank into [slot]: top it up to the configured charges. */
    private fun ProtectedAccess.chargeFromBank(form: TridentForm, slot: Int, bank: BankMaterials) {
        val target = minOf(vars[form.bankCharges], form.maxCharges)
        val obj = inv[slot]
        if (target <= 0 || obj == null || !obj.isType(form.charged)) {
            return
        }
        val current = TridentForm.charges(obj)
        if (current >= target) {
            return
        }
        if (player.statBase(stats.magic) < form.magicLevel) {
            mes("You need a Magic level of ${form.magicLevel} to charge the ${form.name}.")
            return
        }
        val stock = materials.bank(bank)
        val wanted = target - current
        val added = min(wanted, materials.affordable(stock, form))
        if (added > 0 && materials.take(stock, form, added)) {
            charges.addCharges(inv, slot, added, varobjs.trident_charges, form.maxCharges)
        }
        val total = TridentForm.charges(inv[slot]).formatAmount
        if (added < wanted) {
            mes(
                "You don't have enough in your bank to charge your ${form.name} to " +
                    "${target.formatAmount}. It has $total charges."
            )
        } else {
            mes("Your ${form.name} is charged from your bank. It has $total charges.")
        }
    }

    private suspend fun ProtectedAccess.uncharge(inventory: Inventory, slot: Int) {
        val obj = inventory[slot] ?: return
        val form = TridentForm.of(obj) ?: return
        val held = TridentForm.charges(obj)
        if (held == 0) {
            return
        }
        val returned = buildList {
            add(trident_objs.death_rune)
            add(trident_objs.chaos_rune)
            add(trident_objs.fire_rune)
            if (form.swamp) {
                add(trident_objs.zulrahs_scales)
            }
        }
        val space = returned.count { it !in inv }
        if (inv.freeSpace() < space) {
            mes("You don't have enough inventory space to uncharge your ${form.name}.")
            return
        }
        val coinsLost = if (form.swamp) "" else " The coins you charged it with are lost."
        val confirmed =
            choice2(
                "Proceed.",
                true,
                "Cancel.",
                false,
                title = "Uncharge your ${form.name}?$coinsLost",
            )
        if (!confirmed || inventory[slot] !== obj) {
            return
        }
        inventory[slot] = TridentForm.opened(obj)
        val removed = charges.removeAllCharges(inventory, slot, varobjs.trident_charges)
        invAddOrDrop(objRepo, trident_objs.death_rune, removed)
        invAddOrDrop(objRepo, trident_objs.chaos_rune, removed)
        invAddOrDrop(objRepo, trident_objs.fire_rune, removed * TridentForm.FIRE_PER_CHARGE)
        if (form.swamp) {
            invAddOrDrop(objRepo, trident_objs.zulrahs_scales, removed)
        }
        mes(
            "You uncharge your ${form.name}, regaining the runes of ${removed.formatAmount} charges."
        )
    }
}
