package org.rsmod.content.interfaces.bank.scripts

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.bank.BankObjEvents
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.util.UncheckedType

/**
 * The rev 233 ops of an obj in the bank (cs2 script 669): 9 is "Configure-Charges", 10 is
 * "Placeholder", 11 is "Examine". Configure-Charges and withdrawals are passed on to the content
 * that owns the obj ([BankObjEvents]).
 */
@Execution(ExecutionMode.SAME_THREAD)
@OptIn(UncheckedType::class)
class BankObjOpsTest {
    /** Reacts to obj [CHARGED] in the bank as a charged item's module would. */
    private fun GameTestScope.handleCharged() {
        eventBus.subscribeSuspend(BankObjEvents.ConfigureCharges::class.java, CHARGED.toLong()) {
            event: BankObjEvents.ConfigureCharges ->
            mes("Configuring slot ${event.slot}.")
        }
        val material = checkNotNull(objTypes[MATERIAL])
        eventBus.subscribeSuspend(BankObjEvents.Withdrawn::class.java, CHARGED.toLong()) {
            event: BankObjEvents.Withdrawn ->
            val paid = event.materials.take(material, 3)
            mes("Withdrawn into ${event.invSlot}, paid: $paid.")
        }
    }

    @Test
    fun GameTestState.`op 10 withdraws all and leaves a placeholder`() =
        runGameTest(BankInvScript::class) {
            val type = objTypes.values.first { it.hasPlaceholder && !it.isStackable }
            val bank = openBank(player)
            bank[0] = InvObj(type, 3)
            bank[1] = InvObj(4, 1)
            player.bankTabSizeMain = 2

            player.ifButton(bank_components.main_inventory, comsub = 0, op = IfButtonOp.Op10)
            advance()

            assertEquals(3, player.inv.count(type))
            val left = checkNotNull(bank[0]) { "a placeholder stays in the slot" }
            assertTrue(objTypes[left].isPlaceholder)
        }

    @Test
    fun GameTestState.`op 11 examines and withdraws nothing`() =
        runGameTest(BankInvScript::class) {
            val bank = openBank(player)
            bank[0] = InvObj(4, 5)
            player.bankTabSizeMain = 1

            player.ifButton(bank_components.main_inventory, comsub = 0, op = IfButtonOp.Op11)
            advance()

            assertEquals(InvObj(4, 5), bank[0])
            assertNull(player.inv[0])
        }

    @Test
    fun GameTestState.`op 9 asks the obj's owner to configure its charges`() =
        runGameTest(BankInvScript::class) {
            handleCharged()
            val bank = openBank(player)
            bank[0] = InvObj(4, 1)
            bank[1] = InvObj(CHARGED, 1)
            player.bankTabSizeMain = 2

            player.ifButton(bank_components.main_inventory, comsub = 1, op = IfButtonOp.Op9)
            advance()
            assertMessageSent("Configuring slot 1.")
            assertEquals(InvObj(CHARGED, 1), bank[1])

            player.ifButton(bank_components.main_inventory, comsub = 0, op = IfButtonOp.Op9)
            advance()
            assertMessageSent("Nothing interesting happens.")
        }

    @Test
    fun GameTestState.`a withdrawal is passed on with the bank's stock`() =
        runGameTest(BankInvScript::class) {
            handleCharged()
            val bank = openBank(player)
            bank[0] = InvObj(CHARGED, 1)
            bank[1] = InvObj(MATERIAL, 3)
            bank[2] = InvObj(4, 1)
            player.bankTabSizeMain = 3

            player.ifButton(bank_components.main_inventory, comsub = 0, op = MAIN_INV_WITHDRAW_1)
            advance()

            assertMessageSent("Withdrawn into 0, paid: true.")
            assertEquals(CHARGED, player.inv[0]?.id)
            // Both emptied slots close up: the last obj moves to the front.
            assertEquals(InvObj(4, 1), bank[0])
            assertNull(bank[1])
            assertEquals(1, player.bankTabSizeMain)
        }

    @Test
    fun GameTestState.`op 1 on a rune pouch beside the bank is left to the client`() =
        runGameTest(BankInvScript::class) {
            val bank = openBank(player)
            player.bankTabSizeMain = 0
            player.inv[0] = InvObj(RUNE_POUCH, 1)

            // "Configure": the client swaps the side panel itself; nothing is deposited.
            player.ifButton(bank_components.side_inventory, comsub = 0, op = IfButtonOp.Op1)
            advance()

            assertEquals(InvObj(RUNE_POUCH, 1), player.inv[0])
            assertNull(bank[0])
        }

    private companion object {
        /** Any two unstackable objs with no notes: only their ids matter here. */
        const val CHARGED = 11907

        const val MATERIAL = 560

        /** `bh_rune_pouch`. */
        const val RUNE_POUCH = 12791
    }
}
