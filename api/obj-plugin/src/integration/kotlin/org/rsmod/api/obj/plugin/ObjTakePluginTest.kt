package org.rsmod.api.obj.plugin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.events.ObjTaken
import org.rsmod.api.player.events.interact.ObjDefaultEvents
import org.rsmod.api.player.events.interact.OpDefaultEvent
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos

class ObjTakePluginTest {
    private val quiver = Wearpos.Quiver.slot

    private fun GameTestState.runTakeTest(body: GameTestScope.() -> Unit) =
        runGameTest(ObjTakePlugin::class) {
            player.clearInv()
            player.observerUUID = player.uuid
            body()
        }

    private fun GameTestScope.obj(internal: String): ObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.ammoPicking(on: Boolean) {
        VarPlayerIntMapSetter.set(player, varbits.take_ammo_toggle, if (on) 1 else 0)
    }

    /** Puts [count] of [type] on the player's tile and takes it with the default Take. */
    private fun GameTestScope.pickUp(type: ObjType, count: Int) {
        val obj = objRepo.add(type, player.coords, 100, player, count)
        val take =
            checkNotNull(
                eventBus.suspend[ObjDefaultEvents.Op3::class.java, OpDefaultEvent.ID.toLong()]
            )
        player.withProtectedAccess { take(ObjDefaultEvents.Op3(obj)) }
    }

    private fun GameTestScope.count(type: ObjType): Int = player.inv.count(objTypes[type])

    @Test
    fun GameTestState.`matching ammo goes into the ammo slot`() = runTakeTest {
        ammoPicking(true)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        pickUp(objs.rune_arrow, 20)
        assertEquals(InvObj(objs.rune_arrow, 120), player.worn[quiver])
        assertEquals(0, count(objs.rune_arrow))
    }

    @Test
    fun GameTestState.`with ammo-picking off it goes into the inventory`() = runTakeTest {
        ammoPicking(false)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        pickUp(objs.rune_arrow, 20)
        assertEquals(InvObj(objs.rune_arrow, 100), player.worn[quiver])
        assertEquals(20, count(objs.rune_arrow))
    }

    @Test
    fun GameTestState.`other ammo goes into the inventory`() = runTakeTest {
        ammoPicking(true)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        pickUp(objs.adamant_arrow, 20)
        assertEquals(InvObj(objs.rune_arrow, 100), player.worn[quiver])
        assertEquals(20, count(objs.adamant_arrow))
    }

    @Test
    fun GameTestState.`bolts go onto the same bolts`() = runTakeTest {
        ammoPicking(true)
        val bolts = obj("xbows_crossbow_bolts_runite")
        player.worn[quiver] = InvObj(bolts, 50)
        pickUp(bolts, 7)
        assertEquals(InvObj(bolts, 57), player.worn[quiver])
    }

    @Test
    fun GameTestState.`ammo for the ammo slot needs no inventory space`() = runTakeTest {
        ammoPicking(true)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        repeat(player.inv.size) { player.inv[it] = InvObj(objs.bones) }
        pickUp(objs.rune_arrow, 20)
        assertEquals(InvObj(objs.rune_arrow, 120), player.worn[quiver])
    }

    @Test
    fun GameTestState.`a full inventory still refuses other things`() = runTakeTest {
        ammoPicking(true)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        repeat(player.inv.size) { player.inv[it] = InvObj(objs.bones) }
        pickUp(objs.adamant_arrow, 20)
        assertEquals(0, count(objs.adamant_arrow))
        assertFalse(objRepo.findAll(player.coords).none { it.type == objs.adamant_arrow.id })
    }

    @Test
    fun GameTestState.`an item that does not stack is not doubled up in the ammo slot`() =
        runTakeTest {
            ammoPicking(true)
            val blessing = obj("blessing_saradomin")
            assertFalse(objTypes[blessing].isStackable, "the test needs a non-stacking item")
            player.worn[quiver] = InvObj(blessing)
            pickUp(blessing, 1)
            assertEquals(InvObj(blessing), player.worn[quiver])
            assertEquals(1, count(blessing))
        }

    @Test
    fun GameTestState.`only inventory takes are announced`() = runTakeTest {
        val taken = mutableListOf<ObjTaken>()
        eventBus.subscribeUnbound(ObjTaken::class.java) { taken += this }
        ammoPicking(true)
        player.worn[quiver] = InvObj(objs.rune_arrow, 100)
        pickUp(objs.rune_arrow, 20)
        assertEquals(0, taken.size, "the ammo slot take is not")
        pickUp(objs.bones, 1)
        assertEquals(1, taken.size)
        assertEquals(objs.bones.id, taken.single().objId)
        assertNull(player.worn[Wearpos.RightHand.slot])
    }
}
