package org.rsmod.content.other.runepouch

import jakarta.inject.Inject
import kotlin.math.min
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.varps
import org.rsmod.api.market.MarketPrices
import org.rsmod.api.player.interact.ObjIntakeHooks
import org.rsmod.api.player.output.ClientScripts
import org.rsmod.api.player.output.objExamine
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.ui.IfModalDrag
import org.rsmod.api.player.ui.ifOpenSub
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.script.onIfClose
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onIfModalDrag
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.content.other.runepouch.configs.rune_pouch_components
import org.rsmod.content.other.runepouch.configs.rune_pouch_enums
import org.rsmod.content.other.runepouch.configs.rune_pouch_interfaces
import org.rsmod.content.other.runepouch.configs.rune_pouch_varbits
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.interf.IfSubType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The rune pouch and divine rune pouch: "Open" (the rune_pouch screen, interface 190), "Empty", and
 * using a rune on the pouch. The runes live in the varbits [RunePouchSlots] describes.
 *
 * The screen's contract, decoded from the rev 233 cache (cs2 `rune_pouch_init`, 453) and checked
 * against TSPS's rsprox captures:
 * - varp `if1` holds the slot count (cs2 7869 shows slots 1..if1, 7871 titles it "Divine Rune
 *   Pouch" at 4);
 * - `rune_pouch:pouch` comsub 0-5 are the pouch slots, `rune_pouch:inventory` comsub 0-27 the
 *   inventory (inv 93); both have ops 1-6 and 10, which the server must enable;
 * - op 1 moves the amount the quantity buttons pick (`rune_pouch_selectedquantity`: 0 = 1, 1 = 5, 2
 *   = All, 3 = X), op 2 moves 1, op 3 moves 5, op 4 the remembered X (`rune_pouch_customquantity`),
 *   op 5 asks for an amount, op 6 moves all, op 10 examines;
 * - dragging swaps two pouch slots (cs2 `rune_pouch_pouchreorder` swaps the varbits client-side, so
 *   the server must do the same) or two inventory slots.
 */
class RunePouchScript
@Inject
constructor(
    private val compact: CompactRuneRepository,
    private val enumResolver: EnumTypeMapResolver,
    private val objTypes: ObjTypeList,
    private val marketPrices: MarketPrices,
    private val eventBus: EventBus,
    private val intake: ObjIntakeHooks,
) : PluginScript() {
    /** Compact rune id -> rune, from enum 982 (the same map the client draws the pouch with). */
    private lateinit var runesByType: Map<Int, ObjType>

    override fun ScriptContext.startup() {
        runesByType =
            HashMap(enumResolver[rune_pouch_enums.index_to_rune].filterValuesNotNull().backing)
        intake.register(RunePouchPicking(compact, runesByType.keys))

        for (pouch in RunePouchSlots.pouches) {
            onOpHeld1(pouch) { openPouch() }
            onOpHeld4(pouch) { emptyPouch() }
            for (rune in runesByType.values.distinctBy { it.id }) {
                onOpHeldU(rune, pouch) { useRuneOnPouch(it.first, it.firstSlot) }
            }
        }

        onIfModalButton(rune_pouch_components.pouch) { pouchOp(it.comsub, it.op) }
        onIfModalButton(rune_pouch_components.inventory) { inventoryOp(it.comsub, it.op) }
        onIfModalButton(rune_pouch_components.quantity_1) { selectQuantity(QUANTITY_1) }
        onIfModalButton(rune_pouch_components.quantity_5) { selectQuantity(QUANTITY_5) }
        onIfModalButton(rune_pouch_components.quantity_all) { selectQuantity(QUANTITY_ALL) }
        onIfModalButton(rune_pouch_components.quantity_x) { clickX(it.op) }
        onIfModalDrag(rune_pouch_components.pouch) { dragPouch(it) }
        onIfModalDrag(rune_pouch_components.inventory) { dragInventory(it) }
        onIfClose(rune_pouch_interfaces.rune_pouch) { player.restoreInventoryTab() }
    }

    // Open and close ------------------------------------------------------------------------------

    private fun ProtectedAccess.openPouch() {
        val slots = RunePouchSlots.slotCount(player)
        if (slots == 0) {
            return
        }
        ifClose()
        vars[varps.if1] = slots
        player.ifOpenSub(
            rune_pouch_interfaces.invoverlay_noops,
            components.toplevel_target_side3,
            IfSubType.Overlay,
            eventBus,
        )
        ifOpenMainModal(rune_pouch_interfaces.rune_pouch)
        val ops =
            arrayOf(
                IfEvent.Op1,
                IfEvent.Op2,
                IfEvent.Op3,
                IfEvent.Op4,
                IfEvent.Op5,
                IfEvent.Op6,
                IfEvent.Op10,
                IfEvent.DragTarget,
            )
        player.ifSetEvents(
            rune_pouch_components.pouch,
            0 until POUCH_LIST_SLOTS,
            IfEvent.Depth3,
            *ops,
        )
        player.ifSetEvents(rune_pouch_components.inventory, inv.indices, IfEvent.Depth2, *ops)
        for (button in QUANTITY_BUTTONS) {
            player.ifSetEvents(button, -1..-1, IfEvent.Op1, IfEvent.Op2)
        }
    }

    /** Closing the screen puts the inventory back on its tab and shows that tab. */
    private fun Player.restoreInventoryTab() {
        ifOpenSub(
            interfaces.inventory,
            components.toplevel_target_side3,
            IfSubType.Overlay,
            eventBus,
        )
        ClientScripts.toplevelSidebuttonSwitch(this, TOPLEVEL_INVENTORY)
    }

    private fun ProtectedAccess.pouchOpen(): Boolean =
        player.ui.containsModal(rune_pouch_interfaces.rune_pouch) &&
            RunePouchSlots.slotCount(player) > 0

    // Quantity buttons ----------------------------------------------------------------------------

    private fun ProtectedAccess.selectQuantity(mode: Int) {
        if (!pouchOpen()) {
            return
        }
        vars[rune_pouch_varbits.selected_quantity] = mode
    }

    /**
     * The X button: op 1 picks it once an amount is remembered, otherwise (and with op 2, "Set
     * custom quantity") it asks for one. Answering 0 forgets the amount and picks 1 again.
     */
    private suspend fun ProtectedAccess.clickX(op: IfButtonOp) {
        if (!pouchOpen()) {
            return
        }
        if (op == IfButtonOp.Op1 && vars[rune_pouch_varbits.custom_quantity] > 0) {
            vars[rune_pouch_varbits.selected_quantity] = QUANTITY_X
            return
        }
        val input = countDialog(CUSTOM_QUANTITY_PROMPT)
        val amount = min(input, RunePouchSlots.MAX_AMOUNT)
        vars[rune_pouch_varbits.custom_quantity] = amount
        vars[rune_pouch_varbits.selected_quantity] = if (amount > 0) QUANTITY_X else QUANTITY_1
    }

    /** How many an op moves, asking when it is op 5 (or op 1 with X picked and none remembered). */
    private suspend fun ProtectedAccess.opAmount(op: IfButtonOp): Int {
        val custom = vars[rune_pouch_varbits.custom_quantity]
        return when (op) {
            IfButtonOp.Op1 ->
                when (vars[rune_pouch_varbits.selected_quantity]) {
                    QUANTITY_5 -> 5
                    QUANTITY_ALL -> Int.MAX_VALUE
                    QUANTITY_X -> if (custom > 0) custom else askAmount()
                    else -> 1
                }
            IfButtonOp.Op2 -> 1
            IfButtonOp.Op3 -> 5
            IfButtonOp.Op4 -> custom
            IfButtonOp.Op5 -> askAmount()
            IfButtonOp.Op6 -> Int.MAX_VALUE
            else -> 0
        }
    }

    /** "Withdraw-X" / "Store-X": the amount also becomes the remembered X. */
    private suspend fun ProtectedAccess.askAmount(): Int {
        val input = countDialog(AMOUNT_PROMPT)
        if (input > 0) {
            vars[rune_pouch_varbits.custom_quantity] = min(input, RunePouchSlots.MAX_AMOUNT)
        }
        return input
    }

    // The pouch side: withdraw --------------------------------------------------------------------

    private suspend fun ProtectedAccess.pouchOp(slot: Int, op: IfButtonOp) {
        if (!pouchOpen()) {
            return
        }
        val limit = RunePouchSlots.slotCount(player)
        if (slot !in 0 until limit) {
            return
        }
        val type = RunePouchSlots.type(player, slot)
        val rune = runesByType[type] ?: return
        if (op == IfButtonOp.Op10) {
            val unpacked = objTypes[rune]
            val count = RunePouchSlots.quantity(player, slot)
            player.objExamine(unpacked, count, marketPrices[unpacked] ?: 0)
            return
        }
        val amount = opAmount(op)
        if (amount <= 0 || !pouchOpen()) {
            return
        }
        withdraw(slot, amount)
    }

    /** Moves up to [amount] of [slot]'s rune into the inventory. */
    private fun ProtectedAccess.withdraw(slot: Int, amount: Int) {
        val type = RunePouchSlots.type(player, slot)
        val rune = runesByType[type] ?: return
        val held = RunePouchSlots.quantity(player, slot)
        val count = min(amount, held)
        if (count <= 0) {
            return
        }
        val added = invAdd(inv, rune, count)
        if (added.failure) {
            mes(NO_SPACE)
            return
        }
        RunePouchSlots.set(player, slot, type, held - count)
    }

    // The inventory side: store -------------------------------------------------------------------

    private suspend fun ProtectedAccess.inventoryOp(slot: Int, op: IfButtonOp) {
        if (!pouchOpen()) {
            return
        }
        val obj = inv[slot] ?: return
        if (op == IfButtonOp.Op10) {
            objExamine(inv, slot)
            return
        }
        val type = objTypes[obj]
        if (type.id in POUCH_IDS) {
            mes(DONT_BE_SILLY)
            return
        }
        val compactId = compact[type]
        if (compactId == null || compactId !in runesByType) {
            mes(NOT_A_RUNE)
            return
        }
        val amount = opAmount(op)
        if (amount <= 0 || !pouchOpen()) {
            return
        }
        store(type, compactId, amount)
    }

    /**
     * Moves up to [amount] of [rune] from the inventory into the pouch: onto the slot that holds
     * it, or into the first empty slot, never past 16,000.
     */
    private fun ProtectedAccess.store(rune: ObjType, compactId: Int, amount: Int): Boolean {
        val limit = RunePouchSlots.slotCount(player)
        val held = inv.count(objTypes[rune])
        if (held <= 0 || limit == 0) {
            return false
        }
        val room = RunePouchSlots.room(player, compactId, limit)
        val count = minOf(amount, held, room)
        if (count <= 0) {
            mes(CANT_HOLD)
            return false
        }
        val removed = invDel(inv, rune, count)
        if (removed.failure) {
            return false
        }
        RunePouchSlots.add(player, compactId, count, limit)
        return true
    }

    // Use a rune on the pouch, and Empty
    // -----------------------------------------------------------

    /** Captured (TSPS): no prompt; the whole stack that fits goes in at once. */
    private fun ProtectedAccess.useRuneOnPouch(rune: ObjType, runeSlot: Int) {
        val compactId = compact[rune] ?: return
        if (inv[runeSlot]?.id != rune.id) {
            return
        }
        store(rune, compactId, Int.MAX_VALUE)
    }

    /**
     * Every slot goes back to the inventory. A rune with no room (a full inventory without its
     * stack) stays in the pouch, and the player is told the pouch could not be emptied.
     */
    private fun ProtectedAccess.emptyPouch() {
        if (RunePouchSlots.isEmpty(player)) {
            mes(EMPTY)
            return
        }
        var stuck = false
        for (slot in 0 until RunePouchSlots.DIVINE_SLOTS) {
            val type = RunePouchSlots.type(player, slot)
            val rune = runesByType[type] ?: continue
            val count = RunePouchSlots.quantity(player, slot)
            if (invAdd(inv, rune, count).failure) {
                stuck = true
                continue
            }
            RunePouchSlots.set(player, slot, type, 0)
        }
        if (stuck) {
            mes(CANT_EMPTY)
        }
    }

    // Dragging ------------------------------------------------------------------------------------

    private fun ProtectedAccess.dragPouch(drag: IfModalDrag) {
        if (!pouchOpen()) {
            return
        }
        val from = drag.selectedSlot ?: return
        val into = drag.targetSlot ?: return
        val limit = RunePouchSlots.slotCount(player)
        if (from == into || from !in 0 until limit || into !in 0 until limit) {
            return
        }
        if (RunePouchSlots.quantity(player, from) <= 0) {
            return
        }
        RunePouchSlots.swap(player, from, into)
    }

    private fun ProtectedAccess.dragInventory(drag: IfModalDrag) {
        if (!pouchOpen()) {
            return
        }
        val from = drag.selectedSlot ?: return
        val into = drag.targetSlot ?: return
        if (from == into || from !in inv.indices || into !in inv.indices) {
            return
        }
        invMoveToSlot(inv, inv, from, into)
    }

    private companion object {
        /** The pouch screen draws six slots (the 5th and 6th only with a Leagues relic). */
        const val POUCH_LIST_SLOTS = 6

        /** The inventory side tab, for `toplevel_sidebutton_switch`. */
        const val TOPLEVEL_INVENTORY = 3

        const val QUANTITY_1 = 0
        const val QUANTITY_5 = 1
        const val QUANTITY_ALL = 2
        const val QUANTITY_X = 3

        val QUANTITY_BUTTONS =
            listOf(
                rune_pouch_components.quantity_1,
                rune_pouch_components.quantity_5,
                rune_pouch_components.quantity_x,
                rune_pouch_components.quantity_all,
            )

        val POUCH_IDS: Set<Int> by lazy { RunePouchSlots.pouches.map { it.id }.toSet() }

        const val AMOUNT_PROMPT = "Enter amount:"
        const val CUSTOM_QUANTITY_PROMPT = "Enter amount: (1 - 16,000)"

        // Messages captured by TSPS (rsprox), except NO_SPACE, which is ours.
        const val CANT_HOLD = "The pouch can't hold that."
        const val EMPTY = "Your pouch is empty."
        const val CANT_EMPTY = "It was not possible to empty the pouch."
        const val NOT_A_RUNE = "You can't store that in the rune pouch."
        const val DONT_BE_SILLY = "Don't be silly."
        const val NO_SPACE = "You don't have enough inventory space."
    }
}
