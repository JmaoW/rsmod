package org.rsmod.content.other.runepouch

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.events.interact.HeldObjEvents
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.spells.MagicSpellModule
import org.rsmod.api.spells.MagicSpellRegistry
import org.rsmod.api.spells.runes.combo.ComboRuneRepository
import org.rsmod.api.spells.runes.combo.ComboRuneScript
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneScript
import org.rsmod.api.spells.runes.fake.FakeRuneRepository
import org.rsmod.api.spells.runes.fake.FakeRuneScript
import org.rsmod.api.spells.runes.staves.StaffSubstituteRepository
import org.rsmod.api.spells.runes.staves.StaffSubstituteScript
import org.rsmod.api.spells.runes.subs.RuneSubstituteRepository
import org.rsmod.api.spells.runes.subs.RuneSubstituteScript
import org.rsmod.api.spells.runes.unlimited.UnlimitedRuneRepository
import org.rsmod.api.spells.runes.unlimited.UnlimitedRuneScript
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.other.runepouch.configs.rune_pouch_components
import org.rsmod.content.other.runepouch.configs.rune_pouch_interfaces
import org.rsmod.content.other.runepouch.configs.rune_pouch_varbits
import org.rsmod.content.skills.magic.utility.scripts.Alchemy
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.ui.Component
import org.rsmod.map.CoordGrid

class RunePouchTest {
    class Deps
    @Inject
    constructor(val compact: CompactRuneRepository, val spells: MagicSpellRegistry)

    /** The rune repositories are filled by their scripts and read by the rune manager. */
    private object PouchModule : AbstractModule() {
        override fun configure() {
            install(MagicSpellModule())
            for (repository in RUNE_REPOSITORIES) {
                bind(repository.java).`in`(Scopes.SINGLETON)
            }
        }
    }

    private companion object {
        val RUNE_REPOSITORIES =
            listOf(
                ComboRuneRepository::class,
                CompactRuneRepository::class,
                FakeRuneRepository::class,
                RuneSubstituteRepository::class,
                StaffSubstituteRepository::class,
                UnlimitedRuneRepository::class,
            )
    }

    private fun GameTestState.runPouchTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            PouchModule,
            RunePouchScript::class,
            Alchemy::class,
            ComboRuneScript::class,
            CompactRuneScript::class,
            FakeRuneScript::class,
            RuneSubstituteScript::class,
            StaffSubstituteScript::class,
            UnlimitedRuneScript::class,
        ) { deps ->
            player.teleport(CoordGrid(0, 50, 50, 34, 31))
            player.clearInv()
            player.observerUUID = player.uuid
            body(deps)
        }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private val GameTestScope.fire: UnpackedObjType
        get() = obj("firerune")

    private val GameTestScope.nature: UnpackedObjType
        get() = obj("naturerune")

    private val GameTestScope.law: UnpackedObjType
        get() = obj("lawrune")

    private val GameTestScope.death: UnpackedObjType
        get() = obj("deathrune")

    private fun GameTestScope.slotType(slot: Int): Int =
        player.vars[
                listOf(
                    varbits.rune_pouch_type_1,
                    varbits.rune_pouch_type_2,
                    varbits.rune_pouch_type_3,
                    varbits.rune_pouch_type_4,
                )[slot]]

    private fun GameTestScope.slotCount(slot: Int): Int =
        player.vars[
                listOf(
                    varbits.rune_pouch_quantity_1,
                    varbits.rune_pouch_quantity_2,
                    varbits.rune_pouch_quantity_3,
                    varbits.rune_pouch_quantity_4,
                )[slot]]

    private fun GameTestScope.slotIndex(obj: ObjType): Int =
        player.inv.indexOfFirst { it?.id == obj.id }

    /** Clicks "Open" on the pouch in [slot], as the client's OPHELD1 would. */
    private fun GameTestScope.openPouch(slot: Int) {
        val obj = checkNotNull(player.inv[slot])
        val event = HeldObjEvents.Op1(slot, obj, objTypes[obj], player.inv)
        player.withProtectedAccess { eventBus.publish(this, event) }
        advance()
    }

    private fun GameTestScope.emptyPouch(slot: Int) {
        val obj = checkNotNull(player.inv[slot])
        val event = HeldObjEvents.Op4(slot, obj, objTypes[obj], player.inv)
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    private fun GameTestScope.useOn(first: ObjType, second: ObjType) {
        val firstSlot = slotIndex(first)
        val secondSlot = slotIndex(second)
        val event = HeldUEvents.Type(objTypes[first], firstSlot, objTypes[second], secondSlot)
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    /** A click on the pouch screen, sent through the real IF_BUTTON handler. */
    private fun GameTestScope.click(
        component: org.rsmod.game.type.comp.ComponentType,
        comsub: Int,
        op: IfButtonOp,
        obj: Int? = null,
    ) {
        player.ifButton(component, comsub, op, obj)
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
    fun GameTestState.`runes go in and come out through the pouch screen`() = runPouchTest { deps ->
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(fire, 100)
        player.inv[2] = InvObj(nature, 10)
        player.inv[3] = InvObj(obj("gold_ring"))

        openPouch(0)
        assertTrue(player.ui.containsModal(rune_pouch_interfaces.rune_pouch))
        assertEquals(3, player.vars[varps.if1])

        // Store-All the fire runes, then Store-5 nature runes.
        click(rune_pouch_components.inventory, 1, IfButtonOp.Op6, fire.id)
        assertEquals(deps.compact[fire], slotType(0))
        assertEquals(100, slotCount(0))
        assertEquals(0, player.count(fire))
        click(rune_pouch_components.inventory, 2, IfButtonOp.Op3, nature.id)
        assertEquals(deps.compact[nature], slotType(1))
        assertEquals(5, slotCount(1))
        assertEquals(5, player.count(nature))

        // Something that isn't a rune.
        click(rune_pouch_components.inventory, 3, IfButtonOp.Op1, obj("gold_ring").id)
        untilMessage("You can't store that in the rune pouch.")

        // Withdraw-1, then Withdraw-X 10, which is remembered as the custom amount.
        click(rune_pouch_components.pouch, 0, IfButtonOp.Op2, fire.id)
        assertEquals(99, slotCount(0))
        assertEquals(1, player.count(fire))
        click(rune_pouch_components.pouch, 0, IfButtonOp.Op5, fire.id)
        player.resumeCountDialog(10)
        advance()
        assertEquals(89, slotCount(0))
        assertEquals(11, player.count(fire))
        assertEquals(10, player.vars[rune_pouch_varbits.custom_quantity])

        // Store-<custom> with only 5 nature runes left stores all 5.
        val natureSlot = slotIndex(nature)
        click(rune_pouch_components.inventory, natureSlot, IfButtonOp.Op4, nature.id)
        assertEquals(10, slotCount(1))
        assertEquals(0, player.count(nature))

        // The All button makes op 1 move the whole slot.
        click(rune_pouch_components.quantity_all, -1, IfButtonOp.Op1)
        assertEquals(2, player.vars[rune_pouch_varbits.selected_quantity])
        click(rune_pouch_components.pouch, 1, IfButtonOp.Op1, nature.id)
        assertEquals(0, slotCount(1))
        assertEquals(0, slotType(1))
        assertEquals(10, player.count(nature))

        // Dragging a rune onto the empty slot moves it there.
        player.ifButtonD(rune_pouch_components.pouch, 0, 2, fire, null)
        advance()
        assertEquals(0, slotCount(0))
        assertEquals(89, slotCount(2))
        assertEquals(deps.compact[fire], slotType(2))

        // Closing the screen puts the inventory back on its tab.
        player.ifClose()
        advance()
        assertFalse(player.ui.containsModal(rune_pouch_interfaces.rune_pouch))
        assertTrue(player.ui.containsOverlay(interfaces.inventory))
    }

    @Test
    fun GameTestState.`using a rune on the pouch stores the stack up to 16,000`() =
        runPouchTest { deps ->
            player.inv[0] = InvObj(objs.rune_pouch)
            player.inv[1] = InvObj(fire, 20_000)
            player.inv[2] = InvObj(nature, 50)
            player.inv[3] = InvObj(law, 50)
            player.inv[4] = InvObj(death, 50)

            useOn(fire, objs.rune_pouch)
            assertEquals(16_000, slotCount(0))
            assertEquals(4_000, player.count(fire))
            useOn(fire, objs.rune_pouch)
            untilMessage("The pouch can't hold that.")
            assertEquals(4_000, player.count(fire))

            useOn(nature, objs.rune_pouch)
            useOn(law, objs.rune_pouch)
            assertEquals(deps.compact[law], slotType(2))
            // A regular pouch has three slots.
            useOn(death, objs.rune_pouch)
            untilMessage("The pouch can't hold that.")
            assertEquals(50, player.count(death))

            // A divine pouch has a fourth.
            player.inv[0] = InvObj(objs.divine_rune_pouch)
            useOn(death, objs.divine_rune_pouch)
            assertEquals(deps.compact[death], slotType(3))
            assertEquals(50, slotCount(3))
            assertEquals(0, player.count(death))
        }

    @Test
    fun GameTestState.`empty puts every rune back in the inventory`() = runPouchTest { _ ->
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(fire, 300)
        player.inv[2] = InvObj(nature, 20)
        useOn(fire, objs.rune_pouch)
        useOn(nature, objs.rune_pouch)
        assertEquals(1, player.inv.occupiedSpace())

        emptyPouch(0)
        assertEquals(300, player.count(fire))
        assertEquals(20, player.count(nature))
        assertEquals(0, slotCount(0))
        assertEquals(0, slotCount(1))

        emptyPouch(0)
        untilMessage("Your pouch is empty.")
    }

    /** The fire runes come from the pouch and the nature rune from the inventory. */
    @Test
    fun GameTestState.`a spell cast draws its runes from the pouch`() = runPouchTest { deps ->
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(fire, 7)
        player.inv[2] = InvObj(nature, 1)
        player.inv[3] = InvObj(obj("gold_ring"))
        useOn(fire, objs.rune_pouch)
        assertEquals(0, player.count(fire))
        assertEquals(7, slotCount(0))
        player.stats[stats.magic] = 55

        // High Level Alchemy: 5 fire runes and 1 nature rune.
        val spell = Component(deps.spells.getObjSpell(objs.spell_high_alchemy)!!.component.packed)
        val inv = Component(components.inv_items.packed)
        val ring = obj("gold_ring")
        eventBus.publish(IfOverlayButtonT(player, -1, null, slotIndex(ring), ring, spell, inv))
        repeat(4) { advance() }

        assertEquals(0, player.count(ring))
        assertTrue(player.count(obj("coins")) > 0)
        assertEquals(0, player.count(nature))
        assertEquals(2, slotCount(0))
        assertEquals(deps.compact[fire], slotType(0))
    }

    /**
     * Every rune comes from the pouch, so nothing is taken from the inventory. This used to fail
     * silently: `MagicRuneManager.delAll` ran an empty inventory transaction, which never succeeds.
     */
    @Test
    fun GameTestState.`a spell the pouch pays in full is cast`() = runPouchTest { deps ->
        player.inv[0] = InvObj(objs.rune_pouch)
        player.inv[1] = InvObj(fire, 7)
        player.inv[2] = InvObj(nature, 3)
        player.inv[3] = InvObj(obj("gold_ring"))
        useOn(fire, objs.rune_pouch)
        advance()
        useOn(nature, objs.rune_pouch)
        advance()
        assertEquals(0, player.count(fire))
        assertEquals(0, player.count(nature))
        player.stats[stats.magic] = 55

        val spell = Component(deps.spells.getObjSpell(objs.spell_high_alchemy)!!.component.packed)
        val inv = Component(components.inv_items.packed)
        val ring = obj("gold_ring")
        eventBus.publish(IfOverlayButtonT(player, -1, null, slotIndex(ring), ring, spell, inv))
        repeat(4) { advance() }

        assertEquals(0, player.count(ring))
        assertTrue(player.count(obj("coins")) > 0)
        assertEquals(2, slotCount(0))
        assertEquals(2, slotCount(1))
    }
}
