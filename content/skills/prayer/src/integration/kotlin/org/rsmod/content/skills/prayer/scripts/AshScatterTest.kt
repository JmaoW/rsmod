package org.rsmod.content.skills.prayer.scripts

import org.junit.jupiter.api.Test
import org.rsmod.annotations.InternalApi
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.map.CoordGrid

@OptIn(InternalApi::class)
class AshScatterTest {
    private val coords = CoordGrid(0, 50, 50, 34, 31)

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.prepare(vararg ashes: String) {
        player.teleport(coords)
        player.clearInv()
        ashes.forEachIndexed { slot, name -> player.inv[slot] = InvObj(obj(name)) }
        player.xpRate = 1.0
    }

    /** Scatter is the first inventory option, which is the second button option. */
    private fun GameTestScope.scatter(slot: Int) {
        val type = objTypes[checkNotNull(player.inv[slot])]
        eventBus.publish(IfOverlayButton(player, components.inv_items, slot, type, IfButtonOp.Op2))
    }

    private fun GameTestScope.prayerXp() = player.statMap.getXP(stats.prayer)

    @Test
    fun GameTestState.`scattering abyssal ashes uses them and gives 85 xp`() =
        runGameTest(Burying::class, HeldOpScript::class) {
            prepare("abyssal_ashes")

            scatter(0)
            check(player.count(obj("abyssal_ashes")) == 0) { "Expected the ashes to be used." }
            check(prayerXp() == 85) { "Expected 85 xp, got ${prayerXp()}." }
            assertMessageSent("You scatter the abyssal ashes.")
        }

    @Test
    fun GameTestState.`scattering fiendish ashes gives 10 xp`() =
        runGameTest(Burying::class, HeldOpScript::class) {
            prepare("fiendish_ashes")

            scatter(0)
            check(prayerXp() == 10) { "Expected 10 xp, got ${prayerXp()}." }
        }

    @Test
    fun GameTestState.`generic ashes cannot be scattered`() =
        runGameTest(Burying::class, HeldOpScript::class) {
            prepare("ashes")

            scatter(0)
            check(player.count(obj("ashes")) == 1) { "Expected the ashes to be kept." }
            check(prayerXp() == 0) { "Expected no prayer xp, got ${prayerXp()}." }
        }
}
