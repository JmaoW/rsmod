package org.rsmod.content.other.runepouch

import jakarta.inject.Inject
import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.config.refs.objs
import org.rsmod.api.market.MarketPrices
import org.rsmod.api.player.output.objExamine
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.ui.IfModalDrag
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onIfModalDrag
import org.rsmod.api.script.onProtectedEvent
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.content.interfaces.bank.BankMaterials
import org.rsmod.content.interfaces.bank.BankObjEvents
import org.rsmod.content.interfaces.bank.BankStock
import org.rsmod.content.interfaces.bank.QuantityMode
import org.rsmod.content.interfaces.bank.configs.BankVarBits
import org.rsmod.content.interfaces.bank.configs.BankVarps
import org.rsmod.content.interfaces.bank.lastQtyInput
import org.rsmod.content.interfaces.bank.leftClickQtyMode
import org.rsmod.content.other.runepouch.configs.rune_pouch_bank_components
import org.rsmod.content.other.runepouch.configs.rune_pouch_enums
import org.rsmod.content.other.runepouch.configs.rune_pouch_objs
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The rune pouch in the bank: its panel in the bank's side panel, the four loadouts, filling it
 * from the bank, and the pouch's own "Empty" in the bank.
 *
 * The contract, decoded from the rev 233 cache and checked against TSPS's rsprox captures (rev 241,
 * which has ten loadouts with names; rev 233 has four, a to d, without names):
 * - "Configure" (op 1) on the pouch in the bank's inventory panel switches the side panel on the
 *   client (cs2 `bankside_switchview` sets varbit `bank_viewcontainer` to 3, or 4 for the divine
 *   pouch, and varp `bank_viewcontainer_obj` to the pouch). The server sets the same and enables
 *   the panel's ops, which are not in the cache.
 * - `bankside:runepouch_top` comsub N is pouch slot N (1-based, cs2 4881): op 1 deposits the bank's
 *   quantity, 2 one, 3 five, 4 ten, 5 the bank's X, 6 asks for X, 7 all, 10 examines. Dragging one
 *   rune onto another swaps the slots on the client (cs2 4882), so the server must too.
 * - "Deposit runes" banks every slot; "Dismiss" goes back to the inventory (client-side too).
 * - While the panel shows, a rune withdrawn from the bank goes into the pouch (Wiki).
 * - `runepouch_loadout_X` comsub N is loadout slot N (cs2 4885). Clicking it opens the client's own
 *   rune picker, which answers with RESUME_OBJDIALOG (cs2 4877); its "Empty slot" answers with
 *   `pattern_lime_dummy`. The server then asks for a limit. "Load" (`runepouch_load_X`) banks the
 *   pouch and fills each slot up to its limit (16,000 with none), from the inventory first and then
 *   the bank.
 */
class RunePouchBankScript
@Inject
constructor(
    private val compact: CompactRuneRepository,
    private val enumResolver: EnumTypeMapResolver,
    private val objTypes: ObjTypeList,
    private val marketPrices: MarketPrices,
    private val bankStock: BankStock,
) : PluginScript() {
    /** Compact rune id -> rune, from enum 982 (the same map the client draws the pouch with). */
    private lateinit var runesByType: Map<Int, ObjType>

    override fun ScriptContext.startup() {
        runesByType =
            HashMap(enumResolver[rune_pouch_enums.index_to_rune].filterValuesNotNull().backing)

        for (pouch in RunePouchSlots.pouches) {
            onProtectedEvent<BankObjEvents.SideView>(pouch.id) { openView(it.type) }
            onProtectedEvent<BankObjEvents.SideExtraOp>(pouch.id) {
                it.handled = true
                bankAll()
            }
        }
        for (rune in runesByType.values.distinctBy { it.id }) {
            onProtectedEvent<BankObjEvents.ViewWithdraw>(rune.id) { withdrawIntoPouch(it) }
        }

        val comps = rune_pouch_bank_components
        onIfModalButton(comps.top) { topOp(it.comsub, it.op) }
        onIfModalDrag(comps.top) { dragTop(it) }
        onIfModalButton(comps.bank_all) {
            if (viewing()) {
                bankAll()
            }
        }
        onIfModalButton(comps.dismiss) { dismiss() }
        comps.loadouts.forEachIndexed { loadout, component ->
            onIfModalButton(component) { setLoadoutSlot(loadout, it.comsub) }
        }
        comps.loads.forEachIndexed { loadout, component ->
            onIfModalButton(component) { load(loadout) }
        }
    }

    // The panel -----------------------------------------------------------------------------------

    private fun ProtectedAccess.openView(pouch: UnpackedObjType) {
        val slots = slotsOf(pouch.id)
        vars[BankVarBits.view_container] = slots
        vars[BankVarps.view_container_obj] = pouch.id
        val comps = rune_pouch_bank_components
        player.ifSetEvents(
            comps.top,
            1..slots,
            IfEvent.Op1,
            IfEvent.Op2,
            IfEvent.Op3,
            IfEvent.Op4,
            IfEvent.Op5,
            IfEvent.Op6,
            IfEvent.Op7,
            IfEvent.Op10,
            IfEvent.Depth1,
            IfEvent.DragTarget,
        )
        for (loadout in comps.loadouts) {
            player.ifSetEvents(loadout, 1..slots, IfEvent.Op1)
        }
    }

    private fun ProtectedAccess.dismiss() {
        vars[BankVarBits.view_container] = 0
        vars[BankVarps.view_container_obj] = -1
    }

    /** The panel shows a pouch the player still carries. */
    private fun ProtectedAccess.viewing(): Boolean {
        val view = vars[BankVarBits.view_container]
        if (view != VIEW_RUNE_POUCH && view != VIEW_DIVINE_POUCH) {
            return false
        }
        val pouch = vars[BankVarps.view_container_obj]
        return pouch in POUCH_IDS && inv.any { it?.id == pouch }
    }

    /** The slots of the pouch the panel shows (3, or 4 for the divine pouch). */
    private fun ProtectedAccess.viewSlots(): Int = slotsOf(vars[BankVarps.view_container_obj])

    private fun slotsOf(pouch: Int): Int =
        if (pouch == objs.divine_rune_pouch.id || pouch == objs.divine_rune_pouch_l.id) {
            RunePouchSlots.DIVINE_SLOTS
        } else {
            RunePouchSlots.REGULAR_SLOTS
        }

    // Banking the pouch's runes -------------------------------------------------------------------

    private suspend fun ProtectedAccess.topOp(comsub: Int, op: IfButtonOp) {
        if (!viewing()) {
            return
        }
        val slot = comsub - 1
        if (slot !in 0 until viewSlots()) {
            return
        }
        val rune = runesByType[RunePouchSlots.type(player, slot)] ?: return
        if (op == IfButtonOp.Op10) {
            val unpacked = objTypes[rune]
            val count = RunePouchSlots.quantity(player, slot)
            player.objExamine(unpacked, count, marketPrices[unpacked] ?: 0)
            return
        }
        val amount =
            when (op) {
                IfButtonOp.Op1 -> leftClickQuantity()
                IfButtonOp.Op2 -> 1
                IfButtonOp.Op3 -> 5
                IfButtonOp.Op4 -> 10
                IfButtonOp.Op5 -> max(1, lastQtyInput)
                IfButtonOp.Op6 -> {
                    val input = countDialog()
                    if (input > 0) {
                        lastQtyInput = input
                    }
                    input
                }
                IfButtonOp.Op7 -> Int.MAX_VALUE
                else -> 0
            }
        if (amount <= 0 || !viewing()) {
            return
        }
        if (bankSlot(bankStock.of(this), slot, amount) == 0) {
            mes(BANK_FULL)
        }
    }

    /** The bank's own left-click quantity, as its withdraw and deposit ops use it. */
    private fun ProtectedAccess.leftClickQuantity(): Int =
        when (leftClickQtyMode) {
            QuantityMode.One -> 1
            QuantityMode.Five -> 5
            QuantityMode.Ten -> 10
            QuantityMode.X -> max(1, lastQtyInput)
            QuantityMode.All -> Int.MAX_VALUE
        }

    /** Moves up to [amount] of [slot]'s rune into the bank; returns how many went in. */
    private fun ProtectedAccess.bankSlot(bank: BankMaterials, slot: Int, amount: Int): Int {
        val type = RunePouchSlots.type(player, slot)
        val rune = runesByType[type] ?: return 0
        val held = RunePouchSlots.quantity(player, slot)
        val added = bank.add(rune, min(amount, held))
        if (added > 0) {
            RunePouchSlots.set(player, slot, type, held - added)
        }
        return added
    }

    /** Every slot into the bank: "Deposit runes" in the panel, and the pouch's "Empty" (op 9). */
    private fun ProtectedAccess.bankAll() {
        if (RunePouchSlots.isEmpty(player)) {
            mes(EMPTY)
            return
        }
        if (!bankAllSlots(bankStock.of(this))) {
            mes(CANT_EMPTY)
        }
    }

    /** Banks every slot; false if the bank could not take all of them. */
    private fun ProtectedAccess.bankAllSlots(bank: BankMaterials): Boolean {
        var all = true
        for (slot in 0 until RunePouchSlots.DIVINE_SLOTS) {
            val held = RunePouchSlots.quantity(player, slot)
            if (held > 0 && bankSlot(bank, slot, held) < held) {
                all = false
            }
        }
        return all
    }

    private fun ProtectedAccess.dragTop(drag: IfModalDrag) {
        if (!viewing()) {
            return
        }
        val from = (drag.selectedSlot ?: return) - 1
        val into = (drag.targetSlot ?: return) - 1
        val slots = viewSlots()
        if (from == into || from !in 0 until slots || into !in 0 until slots) {
            return
        }
        if (RunePouchSlots.quantity(player, from) <= 0) {
            return
        }
        RunePouchSlots.swap(player, from, into)
    }

    // Filling it from the bank --------------------------------------------------------------------

    /** A rune withdrawn while the panel shows goes into the pouch, never past 16,000 a slot. */
    private fun ProtectedAccess.withdrawIntoPouch(event: BankObjEvents.ViewWithdraw) {
        if (!viewing()) {
            return
        }
        val compactId = compact[event.type] ?: return
        if (compactId !in runesByType) {
            return
        }
        event.handled = true
        val limit = min(viewSlots(), RunePouchSlots.slotCount(player))
        val room = RunePouchSlots.room(player, compactId, limit)
        val count = minOf(event.count, event.materials.count(event.type), room)
        if (count <= 0) {
            mes(CANT_HOLD)
            return
        }
        if (event.materials.take(event.type, count)) {
            RunePouchSlots.add(player, compactId, count, limit)
        }
    }

    // Loadouts ------------------------------------------------------------------------------------

    /**
     * A loadout slot: the client shows its rune picker and answers with the pick. A rune clears the
     * slot's limit, then the player is asked for one; "Empty slot" clears the slot.
     */
    private suspend fun ProtectedAccess.setLoadoutSlot(loadout: Int, comsub: Int) {
        if (!viewing()) {
            return
        }
        val slot = comsub - 1
        if (slot !in 0 until viewSlots()) {
            return
        }
        val picked = awaitObjDialog()
        if (!viewing()) {
            return
        }
        if (picked.id == rune_pouch_objs.empty_slot.id) {
            RunePouchLoadouts.set(player, loadout, slot, rune = 0, limit = 0)
            return
        }
        val compactId = compact[picked] ?: return
        if (compactId !in runesByType) {
            return
        }
        RunePouchLoadouts.set(player, loadout, slot, compactId, limit = 0)
        val input = countDialog("${picked.name}: $LIMIT_PROMPT")
        if (RunePouchLoadouts.rune(player, loadout, slot) != compactId) {
            return
        }
        RunePouchLoadouts.setLimit(player, loadout, slot, input.coerceIn(0, MAX_LIMIT))
    }

    /**
     * "Load": the pouch's runes go to the bank, then each loadout slot fills up to its limit
     * (16,000 with none) from the inventory first and then the bank. A slot that finds fewer than
     * its limit (or, with no limit, none at all) makes the load short.
     */
    private fun ProtectedAccess.load(loadout: Int) {
        if (!viewing()) {
            return
        }
        val bank = bankStock.of(this)
        if (!bankAllSlots(bank)) {
            mes(CANT_EMPTY)
            return
        }
        val slots = min(viewSlots(), RunePouchSlots.slotCount(player))
        var short = false
        for (slot in 0 until slots) {
            val type = RunePouchLoadouts.rune(player, loadout, slot)
            val rune = runesByType[type] ?: continue
            val limit = RunePouchLoadouts.limit(player, loadout, slot)
            val wanted = if (limit > 0) limit else RunePouchSlots.MAX_AMOUNT
            val got = gather(bank, rune, wanted)
            if (got < wanted && (limit > 0 || got == 0)) {
                short = true
            }
            if (got > 0) {
                RunePouchSlots.set(player, slot, type, got)
            }
        }
        mes(if (short) INSUFFICIENT else "Loading pouch load-out ${loadout + 1}...")
    }

    /** Takes up to [wanted] of [rune] from the inventory, then the bank; returns how many. */
    private fun ProtectedAccess.gather(bank: BankMaterials, rune: ObjType, wanted: Int): Int {
        val carried = min(wanted, inv.count(objTypes[rune]))
        var got = 0
        if (carried > 0 && invDel(inv, rune, carried).success) {
            got = carried
        }
        val banked = min(wanted - got, bank.count(rune))
        if (banked > 0 && bank.take(rune, banked)) {
            got += banked
        }
        return got
    }

    private companion object {
        const val VIEW_RUNE_POUCH = 3
        const val VIEW_DIVINE_POUCH = 4

        const val MAX_LIMIT = RunePouchLoadouts.MAX_LIMIT

        val POUCH_IDS: Set<Int> by lazy { RunePouchSlots.pouches.map { it.id }.toSet() }

        // Captured by TSPS (rsprox), except BANK_FULL, which is ours.
        const val LIMIT_PROMPT = "Set a quantity limit? (1 - 15,999, or 0 for no limit)"
        const val INSUFFICIENT = "Your pouch could not find sufficient runes."
        const val CANT_HOLD = "The pouch can't hold that."
        const val EMPTY = "Your pouch is empty."
        const val CANT_EMPTY = "It was not possible to empty the pouch."
        const val BANK_FULL = "You don't have enough space in your bank account."
    }
}
