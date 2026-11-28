package org.rsmod.content.other.special.weapons.scripts.charge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.inv.HeldUOpScript
import org.rsmod.api.inv.WornOpScript
import org.rsmod.api.obj.plugin.ObjTakePlugin
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.player.events.interact.ObjDefaultEvents
import org.rsmod.api.player.events.interact.OpDefaultEvent
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.ui.Component
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

internal object BlowpipeTestComponents : ComponentReferences() {
    val weapon_slot = find("wornitems:slot3")
}

class ToxicBlowpipeChargingTest {
    private fun GameTestState.runBlowpipeTest(body: GameTestScope.() -> Unit) =
        runGameTest(
            ToxicBlowpipeCharging::class,
            HeldUOpScript::class,
            HeldOpScript::class,
            WornOpScript::class,
            ObjTakePlugin::class,
        ) {
            player.clearInv()
            body()
        }

    private fun GameTestScope.useOn(first: Int, second: Int) {
        val comp = Component(components.inv_items.packed)
        val firstObj = objTypes[player.inv[first]!!]
        val secondObj = objTypes[player.inv[second]!!]
        eventBus.publish(IfOverlayButtonT(player, first, firstObj, second, secondObj, comp, comp))
    }

    /** Clicks option [op] (3 Check, 4 Unload or 5 Uncharge) of the item in [slot]. */
    private fun GameTestScope.option(slot: Int, op: Int) {
        val obj = objTypes[player.inv[slot]!!]
        val button =
            when (op) {
                3 -> IfButtonOp.Op4
                4 -> IfButtonOp.Op6
                else -> IfButtonOp.Op7
            }
        eventBus.publish(IfOverlayButton(player, components.inv_items, slot, obj, button))
    }

    /** Clicks Wield, Dismantle or the other option [op] (1-5) of the item in [slot]. */
    private fun GameTestScope.heldOp(slot: Int, op: Int) {
        val obj = objTypes[player.inv[slot]!!]
        val button =
            when (op) {
                1 -> IfButtonOp.Op2
                2 -> IfButtonOp.Op3
                3 -> IfButtonOp.Op4
                4 -> IfButtonOp.Op6
                else -> IfButtonOp.Op7
            }
        eventBus.publish(IfOverlayButton(player, components.inv_items, slot, obj, button))
    }

    /** Picks the nth (1-based) option of the chat menu that is open. */
    private fun GameTestScope.answerChoice(option: Int) {
        advance(ticks = 2)
        player.resumePauseButton(components.chatmenu_pbutton, option)
        advance(ticks = 2)
    }

    private fun GameTestScope.count(type: ObjType): Int = player.inv.count(objTypes[type])

    private fun blowpipe(dart: ObjType?, darts: Int, scales: Int = 0): InvObj {
        val vars = BlowpipeDarts.vars(0, dart, darts)
        return InvObj(
            objs.toxic_blowpipe_loaded,
            1,
            vars.withBits(varobjs.snakeboss_blowpipe_flakes.bits, scales),
        )
    }

    private fun scales(obj: InvObj?): Int =
        obj?.vars?.getBits(varobjs.snakeboss_blowpipe_flakes.bits) ?: 0

    @Test
    fun GameTestState.`darts on the empty blowpipe load the whole stack`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.adamant_dart, 500)
        player.inv[1] = InvObj(objs.toxic_blowpipe)
        useOn(0, 1)
        val loaded = player.inv[1]
        assertEquals(objs.toxic_blowpipe_loaded.id, loaded?.id)
        assertEquals(500, BlowpipeDarts.darts(loaded))
        assertEquals(objs.adamant_dart.id, BlowpipeDarts.dartType(loaded)?.id)
        assertNull(player.inv[0], "the darts are used up")
        assertMessageSent("You load your blowpipe with 500 Adamant darts.")
    }

    @Test
    fun GameTestState.`the blazing blowpipe loads into its own form`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe_ornament)
        player.inv[1] = InvObj(objs.dragon_dart, 20)
        useOn(1, 0)
        assertEquals(objs.toxic_blowpipe_loaded_ornament.id, player.inv[0]?.id)
        assertEquals(20, BlowpipeDarts.darts(player.inv[0]))
    }

    @Test
    fun GameTestState.`more of the same kind adds up and keeps the scales`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 3000)
        player.inv[1] = InvObj(objs.rune_dart, 50)
        useOn(1, 0)
        assertEquals(150, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(3000, scales(player.inv[0]))
    }

    @Test
    fun GameTestState.`it holds up to 16383 darts`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 16_000)
        player.inv[1] = InvObj(objs.rune_dart, 1000)
        useOn(1, 0)
        assertEquals(16_383, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(617, count(objs.rune_dart))

        useOn(1, 0)
        assertMessageSent("Your blowpipe cannot hold any more darts.")
        assertEquals(617, count(objs.rune_dart))
    }

    @Test
    fun GameTestState.`a different kind swaps the darts it held`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.mithril_dart, 300, scales = 10)
        player.inv[1] = InvObj(objs.dragon_dart, 40)
        useOn(1, 0)
        assertEquals(objs.dragon_dart.id, BlowpipeDarts.dartType(player.inv[0])?.id)
        assertEquals(40, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(10, scales(player.inv[0]))
        assertEquals(300, count(objs.mithril_dart))
        assertEquals(0, count(objs.dragon_dart))
    }

    @Test
    fun GameTestState.`check tells the darts and scales, held and worn`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.adamant_dart, 1234, scales = 8192)
        option(0, 3)
        assertMessageSent("Darts: Adamant dart x 1,234. Scales: 8,192 (50.0%).")

        player.inv[0] = null
        player.worn[Wearpos.RightHand.slot] = InvObj(objs.toxic_blowpipe_loaded)
        val obj = objTypes[objs.toxic_blowpipe_loaded]
        eventBus.publish(
            IfOverlayButton(player, BlowpipeTestComponents.weapon_slot, 0, obj, IfButtonOp.Op2)
        )
        assertMessageSent("Darts: None. Scales: 0 (0.0%).")
    }

    @Test
    fun GameTestState.`unload gives the darts back and keeps the scales`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.steel_dart, 250, scales = 77)
        option(0, 4)
        assertEquals(objs.toxic_blowpipe_loaded.id, player.inv[0]?.id)
        assertNull(BlowpipeDarts.loadedDart(player.inv[0]))
        assertEquals(77, scales(player.inv[0]))
        assertEquals(250, count(objs.steel_dart))
        assertMessageSent("You unload your blowpipe.")
    }

    @Test
    fun GameTestState.`unloading with no scales leaves it empty`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.iron_dart, 5)
        option(0, 4)
        assertEquals(InvObj(objs.toxic_blowpipe), player.inv[0])
        assertEquals(5, count(objs.iron_dart))
    }

    @Test
    fun GameTestState.`unload needs room for the darts`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.iron_dart, 5)
        for (slot in 1 until player.inv.size) {
            player.inv[slot] = InvObj(objs.bones)
        }
        option(0, 4)
        assertMessageSent("You need more inventory space to unload your blowpipe.")
        assertEquals(5, BlowpipeDarts.darts(player.inv[0]))
    }

    @Test
    fun GameTestState.`scales charge the empty blowpipe into the loaded one`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe)
        player.inv[1] = InvObj(objs.zulrahs_scales, 2_500)
        useOn(1, 0)
        assertEquals(objs.toxic_blowpipe_loaded.id, player.inv[0]?.id)
        assertEquals(2_500, scales(player.inv[0]))
        assertNull(BlowpipeDarts.loadedDart(player.inv[0]))
        assertEquals(0, count(objs.zulrahs_scales))
        assertMessageSent("You charge your blowpipe with 2,500 Zulrah's scales.")
    }

    @Test
    fun GameTestState.`scales add up, keep the darts and stop at 16383`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 300, scales = 16_000)
        player.inv[1] = InvObj(objs.zulrahs_scales, 1_000)
        useOn(1, 0)
        assertEquals(16_383, scales(player.inv[0]))
        assertEquals(300, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(objs.rune_dart.id, BlowpipeDarts.dartType(player.inv[0])?.id)
        assertEquals(617, count(objs.zulrahs_scales))

        useOn(1, 0)
        assertMessageSent("Your blowpipe cannot hold any more scales.")
        assertEquals(617, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`the blazing blowpipe charges into its own form`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe_ornament)
        player.inv[1] = InvObj(objs.zulrahs_scales, 10)
        useOn(1, 0)
        assertEquals(objs.toxic_blowpipe_loaded_ornament.id, player.inv[0]?.id)
        assertEquals(10, scales(player.inv[0]))
    }

    @Test
    fun GameTestState.`uncharge gives back the darts and scales and leaves it empty`() =
        runBlowpipeTest {
            player.inv[0] = blowpipe(objs.dragon_dart, 120, scales = 4_000)
            option(0, 5)
            answerChoice(1)
            assertEquals(InvObj(objs.toxic_blowpipe), player.inv[0])
            assertEquals(120, count(objs.dragon_dart))
            assertEquals(4_000, count(objs.zulrahs_scales))
        }

    @Test
    fun GameTestState.`saying no to uncharge keeps everything`() = runBlowpipeTest {
        val loaded = blowpipe(objs.dragon_dart, 120, scales = 4_000)
        player.inv[0] = loaded
        option(0, 5)
        answerChoice(2)
        assertEquals(loaded, player.inv[0])
        assertEquals(0, count(objs.dragon_dart))
        assertEquals(0, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`uncharge needs a slot for each new stack`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.dragon_dart, 120, scales = 4_000)
        player.inv[1] = InvObj(objs.zulrahs_scales, 5)
        for (slot in 3 until player.inv.size) {
            player.inv[slot] = InvObj(objs.bones)
        }
        player.inv[2] = InvObj(objs.bones)
        option(0, 5)
        assertMessageSent("You need more inventory space to uncharge your blowpipe.")
        assertEquals(120, BlowpipeDarts.darts(player.inv[0]))

        // The scales join the stack already held, so one free slot is enough for the darts.
        player.inv[2] = null
        option(0, 5)
        answerChoice(1)
        assertEquals(InvObj(objs.toxic_blowpipe), player.inv[0])
        assertEquals(4_005, count(objs.zulrahs_scales))
        assertEquals(120, count(objs.dragon_dart))
    }

    // Wield, the ornament kit and Dismantle
    // --------------------------------------------------------

    @Test
    fun GameTestState.`it cannot be wielded without scales`() = runBlowpipeTest {
        player.stats[stats.ranged] = 99
        player.inv[0] = blowpipe(objs.rune_dart, 100)
        heldOp(0, 2)
        assertMessageSent("Your blowpipe needs to be charged with Zulrah's scales.")
        assertEquals(objs.toxic_blowpipe_loaded.id, player.inv[0]?.id)
        assertNull(player.worn[Wearpos.RightHand.slot])

        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 10)
        heldOp(0, 2)
        assertNull(player.inv[0])
        assertEquals(objs.toxic_blowpipe_loaded.id, player.worn[Wearpos.RightHand.slot]?.id)
    }

    @Test
    fun GameTestState.`the kit makes the empty blowpipe blazing and comes off again`() =
        runBlowpipeTest {
            player.inv[0] = InvObj(objs.toxic_blowpipe_ornament_kit)
            player.inv[1] = InvObj(objs.toxic_blowpipe)
            useOn(0, 1)
            assertNull(player.inv[0])
            assertEquals(InvObj(objs.toxic_blowpipe_ornament), player.inv[1])

            heldOp(1, 4)
            assertEquals(InvObj(objs.toxic_blowpipe), player.inv[1])
            assertEquals(1, count(objs.toxic_blowpipe_ornament_kit))
        }

    @Test
    fun GameTestState.`the kit needs the blowpipe empty`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe_ornament_kit)
        player.inv[1] = blowpipe(objs.rune_dart, 10, scales = 10)
        useOn(0, 1)
        assertMessageSent(
            "Your blowpipe must be empty of darts and scales before you can attach the kit."
        )
        assertEquals(1, count(objs.toxic_blowpipe_ornament_kit))
    }

    @Test
    fun GameTestState.`dismantling the empty blowpipe gives 20000 scales`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe)
        player.inv[1] = InvObj(objs.zulrahs_scales, 5)
        heldOp(0, 4)
        answerChoice(1)
        assertNull(player.inv[0])
        assertEquals(20_005, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`saying no keeps the blowpipe`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe)
        heldOp(0, 4)
        answerChoice(2)
        assertEquals(InvObj(objs.toxic_blowpipe), player.inv[0])
        assertEquals(0, count(objs.zulrahs_scales))
    }

    // Picked-up scales --------------------------------------------------------------------------

    /** Puts [count] of [type] on the player's tile and takes it with the default Take. */
    private fun GameTestScope.pickUp(type: ObjType, count: Int) {
        player.observerUUID = player.uuid
        val obj = objRepo.add(type, player.coords, 100, player, count)
        val take =
            checkNotNull(
                eventBus.suspend[ObjDefaultEvents.Op3::class.java, OpDefaultEvent.ID.toLong()]
            )
        player.withProtectedAccess { take(ObjDefaultEvents.Op3(obj)) }
    }

    private fun GameTestScope.pickUpScales(count: Int) = pickUp(objs.zulrahs_scales, count)

    private fun GameTestScope.ammoPicking(on: Boolean) {
        VarPlayerIntMapSetter.set(player, varbits.take_ammo_toggle, if (on) 1 else 0)
    }

    @Test
    fun GameTestState.`picked up scales go into the blowpipe`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
        player.inv[1] = InvObj(objs.zulrahs_scales, 7)
        pickUpScales(500)
        assertEquals(550, scales(player.inv[0]))
        assertEquals(7, count(objs.zulrahs_scales), "the scales already carried stay")
    }

    @Test
    fun GameTestState.`picked up scales charge the empty blowpipe`() = runBlowpipeTest {
        player.inv[0] = InvObj(objs.toxic_blowpipe_ornament)
        pickUpScales(40)
        assertEquals(objs.toxic_blowpipe_loaded_ornament.id, player.inv[0]?.id)
        assertEquals(40, scales(player.inv[0]))
        assertEquals(0, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`what does not fit stays in the inventory`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 16_000)
        pickUpScales(1_000)
        assertEquals(16_383, scales(player.inv[0]))
        assertEquals(617, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`another scale-using item keeps the scales in the inventory`() =
        runBlowpipeTest {
            player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
            player.inv[1] = InvObj(objs.serpentine_helm_charged)
            pickUpScales(500)
            assertEquals(50, scales(player.inv[0]))
            assertEquals(500, count(objs.zulrahs_scales))
        }

    @Test
    fun GameTestState.`two blowpipes keep the scales in the inventory`() = runBlowpipeTest {
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
        player.inv[1] = InvObj(objs.toxic_blowpipe)
        pickUpScales(500)
        assertEquals(50, scales(player.inv[0]))
        assertEquals(500, count(objs.zulrahs_scales))
    }

    @Test
    fun GameTestState.`a wielded blowpipe does not take them`() = runBlowpipeTest {
        player.worn[Wearpos.RightHand.slot] = blowpipe(objs.rune_dart, 100, scales = 50)
        pickUpScales(500)
        assertEquals(50, scales(player.worn[Wearpos.RightHand.slot]))
        assertEquals(500, count(objs.zulrahs_scales))
    }

    // Picked-up darts ---------------------------------------------------------------------------

    @Test
    fun GameTestState.`picked up darts go into a blowpipe holding the same darts`() =
        runBlowpipeTest {
            ammoPicking(true)
            player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
            pickUp(objs.rune_dart, 30)
            assertEquals(130, BlowpipeDarts.darts(player.inv[0]))
            assertEquals(0, count(objs.rune_dart))
            assertEquals(50, scales(player.inv[0]))
        }

    @Test
    fun GameTestState.`with ammo-picking off the darts stay in the inventory`() = runBlowpipeTest {
        ammoPicking(false)
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
        pickUp(objs.rune_dart, 30)
        assertEquals(100, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(30, count(objs.rune_dart))
    }

    @Test
    fun GameTestState.`another kind of dart stays in the inventory`() = runBlowpipeTest {
        ammoPicking(true)
        player.inv[0] = blowpipe(objs.rune_dart, 100, scales = 50)
        player.inv[1] = blowpipe(null, 0, scales = 50)
        pickUp(objs.adamant_dart, 30)
        assertEquals(100, BlowpipeDarts.darts(player.inv[0]))
        assertNull(BlowpipeDarts.loadedDart(player.inv[1]), "an unloaded blowpipe takes none")
        assertEquals(30, count(objs.adamant_dart))
    }

    @Test
    fun GameTestState.`the wielded blowpipe fills first, then the rest`() = runBlowpipeTest {
        ammoPicking(true)
        player.worn[Wearpos.RightHand.slot] = blowpipe(objs.dragon_dart, 16_380, scales = 50)
        player.inv[0] = blowpipe(objs.dragon_dart, 100, scales = 50)
        pickUp(objs.dragon_dart, 10)
        assertEquals(16_383, BlowpipeDarts.darts(player.worn[Wearpos.RightHand.slot]))
        assertEquals(107, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(0, count(objs.dragon_dart))
    }

    @Test
    fun GameTestState.`darts that fit nowhere stay in the inventory`() = runBlowpipeTest {
        ammoPicking(true)
        player.worn[Wearpos.RightHand.slot] = blowpipe(objs.dragon_dart, 16_380, scales = 50)
        pickUp(objs.dragon_dart, 10)
        assertEquals(16_383, BlowpipeDarts.darts(player.worn[Wearpos.RightHand.slot]))
        assertEquals(7, count(objs.dragon_dart))
    }

    @Test
    fun GameTestState.`the drygore blowpipe takes its darts back too`() = runBlowpipeTest {
        ammoPicking(true)
        player.inv[0] =
            InvObj(objs.drygore_blowpipe_loaded, 1, BlowpipeDarts.vars(0, objs.amethyst_dart, 5))
        pickUp(objs.amethyst_dart, 4)
        assertEquals(9, BlowpipeDarts.darts(player.inv[0]))
        assertEquals(0, count(objs.amethyst_dart))
    }
}
