package org.rsmod.content.other.runepouch

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.config.refs.invs
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.input.ResumePObjDialogInput
import org.rsmod.api.player.vars.intVarBit
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneScript
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.bank.BankTab
import org.rsmod.content.interfaces.bank.configs.BankComponents
import org.rsmod.content.interfaces.bank.configs.BankVarBits
import org.rsmod.content.interfaces.bank.configs.BankVarps
import org.rsmod.content.interfaces.bank.openBank
import org.rsmod.content.interfaces.bank.scripts.BankInvScript
import org.rsmod.content.interfaces.bank.scripts.BankOpenScript
import org.rsmod.content.other.runepouch.configs.rune_pouch_bank_components
import org.rsmod.content.other.runepouch.configs.rune_pouch_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.map.CoordGrid

/** The rune pouch in the bank: its side panel, filling it from the bank, and the loadouts. */
@Execution(ExecutionMode.SAME_THREAD)
class RunePouchBankTest {
    /**
     * Compact rune ids are filled by their script and read by the pouch; attack styles are loaded
     * by theirs and read when the bank opens (its worn bonuses).
     */
    private object CompactModule : AbstractModule() {
        override fun configure() {
            bind(CompactRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
        }
    }

    private var Player.bankTabSizeMain by intVarBit(BankTab.Main.sizeVarBit)

    private fun GameTestState.runBankTest(body: GameTestScope.(Inventory) -> Unit) =
        runInjectedGameTest(
            CompactRuneRepository::class,
            CompactModule,
            BankInvScript::class,
            BankOpenScript::class,
            RunePouchScript::class,
            RunePouchBankScript::class,
            CompactRuneScript::class,
            WeaponAttackStylesScript::class,
        ) { repository ->
            compactRunes = repository
            player.teleport(CoordGrid(0, 50, 50, 34, 31))
            player.clearInv()
            val bank = player.invMap.getOrPut(cacheTypes.invs[invs.bank])
            player.openBank(eventBus)
            advance()
            body(bank)
        }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private val GameTestScope.fire: UnpackedObjType
        get() = obj("firerune")

    private val GameTestScope.law: UnpackedObjType
        get() = obj("lawrune")

    /** Set by [runBankTest]; JUnit makes a new instance of this class per test. */
    private lateinit var compactRunes: CompactRuneRepository

    private val compact: CompactRuneRepository
        get() = compactRunes

    private fun GameTestScope.slotType(slot: Int): Int = RunePouchSlots.type(player, slot)

    private fun GameTestScope.slotCount(slot: Int): Int = RunePouchSlots.quantity(player, slot)

    private fun GameTestScope.fill(slot: Int, rune: ObjType, count: Int) {
        RunePouchSlots.set(player, slot, checkNotNull(compact[rune]), count)
    }

    /** "Configure" on the pouch in inventory slot [invSlot] of the bank's side panel. */
    private fun GameTestScope.configure(invSlot: Int) {
        player.ifButton(BankComponents.side_inventory, comsub = invSlot, op = IfButtonOp.Op1)
        advance()
    }

    private fun GameTestScope.click(
        component: org.rsmod.game.type.comp.ComponentType,
        comsub: Int? = null,
        op: IfButtonOp = IfButtonOp.Op1,
    ) {
        player.ifButton(component, comsub, op)
        advance()
    }

    /** Advances a tick at a time until [text] is sent (messages last one tick). */
    private fun GameTestScope.untilMessage(text: String) {
        repeat(4) {
            if (runCatching { assertMessageSent(text) }.isSuccess) {
                return
            }
            advance()
        }
        assertMessageSent(text)
    }

    @Test
    fun GameTestState.`Configure shows the pouch in the bank's side panel`() = runBankTest {
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(objs.divine_rune_pouch)

        configure(0)
        assertEquals(3, player.vars[BankVarBits.view_container])
        assertEquals(objs.rune_pouch.id, player.vars[BankVarps.view_container_obj])

        click(rune_pouch_bank_components.dismiss)
        assertEquals(0, player.vars[BankVarBits.view_container])
        assertEquals(-1, player.vars[BankVarps.view_container_obj])

        configure(1)
        assertEquals(4, player.vars[BankVarBits.view_container])
        assertEquals(objs.divine_rune_pouch.id, player.vars[BankVarps.view_container_obj])
    }

    @Test
    fun GameTestState.`a rune withdrawn while the pouch shows goes into it`() =
        runBankTest { bank ->
            player.inv[0] = InvObj(objs.rune_pouch)
            bank[0] = InvObj(fire, 20_000)
            bank[1] = InvObj(obj("gold_ring"), 1)
            player.bankTabSizeMain = 2
            configure(0)

            click(BankComponents.main_inventory, comsub = 0, op = IfButtonOp.Op7)
            assertEquals(compact[fire], slotType(0))
            assertEquals(16_000, slotCount(0))
            assertEquals(InvObj(fire, 4_000), bank[0])
            assertEquals(0, player.inv.count(fire))

            // A full slot takes no more; anything but a rune is withdrawn as usual.
            click(BankComponents.main_inventory, comsub = 0, op = IfButtonOp.Op2)
            untilMessage("The pouch can't hold that.")
            assertEquals(InvObj(fire, 4_000), bank[0])
            click(BankComponents.main_inventory, comsub = 1, op = IfButtonOp.Op2)
            assertEquals(1, player.inv.count(obj("gold_ring")))

            // Once dismissed, runes come out into the inventory again.
            click(rune_pouch_bank_components.dismiss)
            click(BankComponents.main_inventory, comsub = 0, op = IfButtonOp.Op3)
            assertEquals(5, player.inv.count(fire))
        }

    @Test
    fun GameTestState.`the panel's ops bank the pouch's runes`() = runBankTest { bank ->
        player.inv[0] = InvObj(objs.rune_pouch)
        bank[0] = InvObj(fire, 10)
        player.bankTabSizeMain = 1
        fill(0, fire, 100)
        fill(1, law, 30)
        configure(0)

        val top = rune_pouch_bank_components.top
        click(top, comsub = 1, op = IfButtonOp.Op3)
        assertEquals(95, slotCount(0))
        assertEquals(InvObj(fire, 15), bank[0])

        click(top, comsub = 2, op = IfButtonOp.Op7)
        assertEquals(0, slotCount(1))
        assertEquals(30, bank.count(law))
        assertEquals(2, player.bankTabSizeMain)

        click(rune_pouch_bank_components.bank_all)
        assertTrue(RunePouchSlots.isEmpty(player))
        assertEquals(InvObj(fire, 110), bank[0])

        click(rune_pouch_bank_components.bank_all)
        untilMessage("Your pouch is empty.")
    }

    @Test
    fun GameTestState.`dragging a rune onto another swaps the slots`() = runBankTest {
        player.inv[0] = InvObj(objs.rune_pouch)
        fill(0, fire, 100)
        fill(1, law, 30)
        configure(0)

        player.ifButtonD(rune_pouch_bank_components.top, fromComsub = 1, intoComsub = 2)
        advance()

        assertEquals(compact[law], slotType(0))
        assertEquals(30, slotCount(0))
        assertEquals(compact[fire], slotType(1))
        assertEquals(100, slotCount(1))
    }

    @Test
    fun GameTestState.`a loadout is set from the picker and loaded`() = runBankTest { bank ->
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(fire, 50)
        bank[0] = InvObj(fire, 1_000)
        bank[1] = InvObj(law, 40)
        player.bankTabSizeMain = 2
        player.stats[stats.magic] = 99
        fill(0, obj("naturerune"), 7)
        configure(0)

        // Loadout b, slot 1: fire runes, limit 300.
        val loadout = rune_pouch_bank_components.loadout_b
        click(loadout, comsub = 1)
        player.resumeActiveCoroutine(ResumePObjDialogInput(fire))
        advance()
        player.resumeCountDialog(300)
        advance()
        assertEquals(compact[fire], RunePouchLoadouts.rune(player, 1, 0))
        assertEquals(300, RunePouchLoadouts.limit(player, 1, 0))

        // Slot 2: law runes, no limit.
        click(loadout, comsub = 2)
        player.resumeActiveCoroutine(ResumePObjDialogInput(law))
        advance()
        player.resumeCountDialog(0)
        advance()
        assertEquals(compact[law], RunePouchLoadouts.rune(player, 1, 1))
        assertEquals(0, RunePouchLoadouts.limit(player, 1, 1))

        click(rune_pouch_bank_components.load_b)
        untilMessage("Loading pouch load-out 2...")
        // The nature runes went back to the bank; fire came from the inventory first.
        assertEquals(7, bank.count(obj("naturerune")))
        assertEquals(compact[fire], slotType(0))
        assertEquals(300, slotCount(0))
        assertEquals(0, player.inv.count(fire))
        assertEquals(InvObj(fire, 750), bank[0])
        assertEquals(compact[law], slotType(1))
        assertEquals(40, slotCount(1))

        // "Empty slot" clears a loadout slot.
        click(loadout, comsub = 2)
        player.resumeActiveCoroutine(ResumePObjDialogInput(objTypes[rune_pouch_objs.empty_slot]))
        advance()
        assertEquals(0, RunePouchLoadouts.rune(player, 1, 1))
    }

    @Test
    fun GameTestState.`a loadout short of its limit says so`() = runBankTest { bank ->
        player.inv[0] = InvObj(objs.rune_pouch)
        bank[0] = InvObj(fire, 100)
        player.bankTabSizeMain = 1
        RunePouchLoadouts.set(player, 0, 0, checkNotNull(compact[fire]), limit = 500)
        configure(0)

        click(rune_pouch_bank_components.load_a)
        untilMessage("Your pouch could not find sufficient runes.")
        assertEquals(100, slotCount(0))
        assertNull(bank[0]?.takeIf { it.id == fire.id && it.count > 0 })
    }

    @Test
    fun GameTestState.`Empty on the pouch in the bank banks its runes`() = runBankTest { bank ->
        player.inv[0] = InvObj(objs.rune_pouch)
        fill(0, fire, 25)
        player.ifButton(BankComponents.side_inventory, comsub = 0, op = IfButtonOp.Op9)
        advance()
        assertTrue(RunePouchSlots.isEmpty(player))
        assertEquals(25, bank.count(fire))
    }

    private fun Inventory.count(type: ObjType): Int = sumOf {
        if (it != null && it.id == type.id) it.count else 0
    }
}
