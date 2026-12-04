package org.rsmod.content.skills.herblore.scripts

import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.inv.HeldUOpScript
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.ui.Component
import org.rsmod.map.CoordGrid

/** Using two potions of different doses on each other pours them together. */
class PotionCombiningTest {
    private val coords = CoordGrid(0, 50, 50, 34, 31)

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.prepare(vararg potions: String) {
        player.teleport(coords)
        player.clearInv()
        potions.forEachIndexed { slot, name -> player.inv[slot] = InvObj(obj(name)) }
    }

    private fun GameTestScope.useOn(firstSlot: Int, secondSlot: Int) {
        val comp = Component(components.inv_items.packed)
        val first = objTypes[checkNotNull(player.inv[firstSlot])]
        val second = objTypes[checkNotNull(player.inv[secondSlot])]
        eventBus.publish(IfOverlayButtonT(player, firstSlot, first, secondSlot, second, comp, comp))
    }

    private fun GameTestScope.expectSlot(slot: Int, internal: String) {
        val found = player.inv[slot]?.let { objTypes[it].internalName }
        check(found == internal) { "Expected $internal in slot $slot, got $found." }
    }

    @Test
    fun GameTestState.`two potions that fit in one bottle empty the other`() =
        runGameTest(PotionCombining::class, HeldUOpScript::class) {
            prepare("1dose1attack", "2dose1attack")

            useOn(0, 1)
            advance(ticks = 1)

            expectSlot(1, "3dose1attack")
            expectSlot(0, "vial_empty")
        }

    @Test
    fun GameTestState.`what does not fit stays in the other bottle`() =
        runGameTest(PotionCombining::class, HeldUOpScript::class) {
            prepare("3dose1attack", "2dose1attack")

            // Used the other way round, the fuller bottle still takes the doses.
            useOn(1, 0)
            advance(ticks = 1)

            expectSlot(0, "4dose1attack")
            expectSlot(1, "1dose1attack")
        }

    @Test
    fun GameTestState.`equal doses combine`() =
        runGameTest(PotionCombining::class, HeldUOpScript::class) {
            prepare("1dose1attack", "1dose1attack")

            useOn(0, 1)
            advance(ticks = 1)

            expectSlot(0, "2dose1attack")
            expectSlot(1, "vial_empty")
        }

    @Test
    fun GameTestState.`different potions are not combined`() =
        runGameTest(PotionCombining::class, HeldUOpScript::class) {
            prepare("1dose1attack", "2dose1strength")

            useOn(0, 1)
            advance(ticks = 1)

            expectSlot(0, "1dose1attack")
            expectSlot(1, "2dose1strength")
        }
}
