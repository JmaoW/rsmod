package org.rsmod.content.interfaces.bank.scripts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.bank.BankPeers
import org.rsmod.content.interfaces.bank.BankTab
import org.rsmod.content.interfaces.bank.configs.BankQueues
import org.rsmod.content.interfaces.bank.openBank
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.util.UncheckedType

/**
 * Two players in one bank inventory at the same time (a shared team bank). The test's main player
 * does the clicking; `bob` holds the very same bank and has their screen open, as a teammate would.
 */
/* Obj transaction system is not thread-safe. */
@Execution(ExecutionMode.SAME_THREAD)
@OptIn(UncheckedType::class)
class SharedBankTest {
    /**
     * Opens the main player's bank and gives [name] the very same one, with their screen open too.
     * Both open through the test state's event bus, as the other bank tests do.
     */
    private fun GameTestState.shareBankWith(
        scope: GameTestScope,
        name: String,
    ): Pair<Inventory, Player> =
        with(scope) {
            val bank = openBank(player)
            val other = registerPlayer(player = Player().apply { username = name })
            other.invMap[bank.type] = bank
            other.openBank(this@shareBankWith.eventBus)
            bank to other
        }

    @Test
    fun GameTestState.`a withdraw follows the clicked item to where a teammate moved it`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, _) = shareBankWith(this, "bob")
            // The player's screen still shows `first` in slot 0; a teammate has since swapped them.
            bank[0] = InvObj(second, 10)
            bank[1] = InvObj(first, 10)
            player.bankTabSizeMain = 2
            player.clearInv()

            player.ifButton(
                bank_components.main_inventory,
                comsub = 0,
                op = MAIN_INV_WITHDRAW_ALL,
                obj = first.id,
            )
            advance()

            assertEquals(InvObj(first, 10), player.inv[0])
            assertEquals(InvObj(second, 10), bank[0])
        }

    @Test
    fun GameTestState.`a withdraw of an item a teammate took does nothing`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, _) = shareBankWith(this, "bob")
            bank[0] = InvObj(second, 10)
            player.bankTabSizeMain = 1
            player.clearInv()

            player.ifButton(
                bank_components.main_inventory,
                comsub = 0,
                op = MAIN_INV_WITHDRAW_ALL,
                obj = first.id,
            )
            advance()

            assertMessageSent("That item is no longer in the bank.")
            assertTrue(player.inv.isEmpty())
            assertEquals(InvObj(second, 10), bank[0])
        }

    @Test
    fun GameTestState.`withdraw-x looks the item up again after the amount is typed`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, _) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            bank[1] = InvObj(second, 10)
            player.bankTabSizeMain = 2
            player.clearInv()

            player.ifButton(
                bank_components.main_inventory,
                comsub = 0,
                op = MAIN_INV_WITHDRAW_X,
                obj = first.id,
            )
            advance()

            // While the player types, a teammate swaps the two.
            bank[0] = InvObj(second, 10)
            bank[1] = InvObj(first, 10)

            player.resumeCountDialog(4)
            advance()

            assertEquals(InvObj(first, 4), player.inv[0])
            assertEquals(InvObj(first, 6), bank[1])
            assertEquals(InvObj(second, 10), bank[0])
        }

    @Test
    fun GameTestState.`a drag is refused when the dragged slot no longer holds the item`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, _) = shareBankWith(this, "bob")
            bank[0] = InvObj(second, 10)
            bank[1] = InvObj(first, 10)
            player.bankTabSizeMain = 2

            // The player saw `first` in slot 0 and dragged it onto slot 1. The client swaps its own
            // screen first and reports the result: the dragged obj as the target's.
            player.ifButtonD(
                bank_components.main_inventory,
                fromComsub = 0,
                intoComsub = 1,
                fromObj = second,
                intoObj = first,
            )
            advance()

            assertMessageSent("That item has moved.")
            assertEquals(InvObj(second, 10), bank[0])
            assertEquals(InvObj(first, 10), bank[1])
        }

    @Test
    fun GameTestState.`a drag that still matches goes ahead`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, _) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            bank[1] = InvObj(second, 10)
            player.bankTabSizeMain = 2

            // As the client sends it after swapping its own screen: the objs already swapped.
            player.ifButtonD(
                bank_components.main_inventory,
                fromComsub = 0,
                intoComsub = 1,
                fromObj = second,
                intoObj = first,
            )
            advance()

            assertEquals(InvObj(second, 10), bank[0])
            assertEquals(InvObj(first, 10), bank[1])
        }

    @Test
    fun GameTestState.`an insert-mode drag as the client sends it goes ahead`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val third = firstObjType {
                it.isStackable &&
                    !it.isCert &&
                    !it.isPlaceholder &&
                    it.id != first.id &&
                    it.id != second.id
            }
            val (bank, _) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            bank[1] = InvObj(second, 10)
            bank[2] = InvObj(third, 10)
            player.bankTabSizeMain = 3
            player.insertMode = true

            // Insert mode slides the others left on the client's screen before it sends the drag:
            // slot 0 now shows `second` and the target slot shows the dragged `first`.
            player.ifButtonD(
                bank_components.main_inventory,
                fromComsub = 0,
                intoComsub = 2,
                fromObj = second,
                intoObj = first,
            )
            advance()

            assertEquals(InvObj(second, 10), bank[0])
            assertEquals(InvObj(third, 10), bank[1])
            assertEquals(InvObj(first, 10), bank[2])
        }

    @Test
    fun GameTestState.`a deposit hands the new tab sizes to a teammate in the bank`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, bob) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            player.bankTabSizeMain = 1
            bob.bankTabSizeMain = 1
            player.clearInv()
            player.inv[0] = InvObj(second, 5)

            player.ifButton(bank_components.side_inventory, comsub = 0, op = SIDE_INV_DEPOSIT_ALL)
            advance()

            assertEquals(InvObj(second, 5), bank[1])
            assertEquals(2, player.bankTabSizeMain)
            assertEquals(2, bob.bankTabSizeMain)
        }

    @Test
    fun GameTestState.`moving an item into a new tab gives a teammate that tab`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, bob) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            bank[1] = InvObj(second, 10)
            player.bankTabSizeMain = 2
            bob.bankTabSizeMain = 2

            player.ifButtonD(
                fromComponent = bank_components.main_inventory,
                fromComsub = 1,
                fromObj = second,
                intoComponent = bank_components.tabs,
                intoComsub = bank_comsubs.other_tabs.first,
                intoObj = null,
            )
            advance()

            assertEquals(1, player.bankTabSize1)
            assertEquals(1, bob.bankTabSize1)
            assertEquals(1, bob.bankTabSizeMain)
            assertEquals(InvObj(second, 10), bank[0])
        }

    @Test
    fun GameTestState.`a tab a teammate emptied does not stay selected`() =
        runGameTest(BankInvScript::class) {
            val (bank, bob) = shareBankWith(this, "bob")
            bank[0] = InvObj(twoStackables().first, 10)
            bob.bankTabSize1 = 1
            bob.selectedTab = BankTab.Tab1

            // The teammate's change left every tab empty.
            BankPeers.applyLayout(bob, List(BankTab.entries.size) { 0 })

            assertEquals(0, bob.bankTabSize1)
            assertEquals(BankTab.Main, bob.selectedTab)
        }

    @Test
    fun GameTestState.`a player coming in takes the layout of the teammate already there`() =
        runGameTest(BankInvScript::class) {
            val (_, bob) = shareBankWith(this, "bob")
            bob.bankTabSize1 = 3
            bob.bankTabSizeMain = 4
            player.bankTabSize1 = 0
            player.bankTabSizeMain = 1

            val peers = BankPeers(players, cacheTypes.invs)
            assertTrue(peers.adoptLayout(player))

            assertEquals(3, player.bankTabSize1)
            assertEquals(4, player.bankTabSizeMain)
        }

    @Test
    fun GameTestState.`the closing tidy-up waits while a teammate is in the bank`() =
        runGameTest(BankInvScript::class) {
            val (first, second) = twoStackables()
            val (bank, bob) = shareBankWith(this, "bob")
            bank[0] = InvObj(first, 10)
            bank[2] = InvObj(second, 10)
            player.bankTabSizeMain = 3

            player.ifClose()
            player.queue(BankQueues.bank_compress, 1)
            advance(ticks = 2)

            assertNull(bank[1], "bob is still looking at the bank, so nothing may shift.")
            assertEquals(InvObj(second, 10), bank[2])

            // Once bob has gone too, the tidy-up runs as normal.
            bob.ifClose()
            player.queue(BankQueues.bank_compress, 1)
            advance(ticks = 2)

            assertEquals(InvObj(second, 10), bank[1])
            assertNull(bank[2])
        }

    private fun GameTestScope.twoStackables() =
        firstObjType { it.isStackable && !it.isCert && !it.isPlaceholder }
            .let { first ->
                first to
                    firstObjType {
                        it.isStackable && !it.isCert && !it.isPlaceholder && it.id != first.id
                    }
            }
}
