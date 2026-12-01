package org.rsmod.content.areas.misc.isleofsouls.makeover

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.entity.Player
import org.rsmod.map.CoordGrid

/** `./gradlew packCache` has to have run for the new `isle_look_*` varps to be in the cache. */
class PlayerDesignTest {
    private fun GameTestState.runDesignTest(body: GameTestScope.() -> Unit) =
        runGameTest(PlayerDesignScript::class) { body() }

    private fun GameTestScope.newPlayer(): Player {
        val coords = CoordGrid(0, 50, 50, 10, 10)
        allocZoneCollision(coords)
        return registerPlayer(coords).also { it.processedMapClock = 1 }
    }

    private fun Player.creatorOpen(): Boolean = ui.containsModal(MakeoverInterfaces.player_design)

    private fun Player.kit(slot: Int): Int = appearance.identKitSnapshot()[slot].toInt()

    @Test
    fun GameTestState.`a new account gets the locked creator and only Confirm closes it`() =
        runDesignTest {
            val p = newPlayer()
            assertTrue(p.creatorOpen(), "opened at login")
            assertTrue(p.modalLock)

            p.ifClose()
            advance()
            assertTrue(p.creatorOpen(), "escape / ifClose leaves it open")

            val start = p.coords
            p.moveGameClick(start.translate(3, 0))
            advance(3)
            assertEquals(start, p.coords, "clicking the world does not walk")
            assertTrue(p.creatorOpen())

            p.ifButton(MakeoverComponents.confirm)
            advance()
            assertFalse(p.creatorOpen())
            assertFalse(p.modalLock)
            assertEquals(1, p.vars[MakeoverVarps.designed])
        }

    @Test
    fun GameTestState.`a new account starts as the game's default character`() = runDesignTest {
        val p = newPlayer()
        assertEquals(listOf(0, 10, 18, 26, 33, 36, 42), (0..6).map { p.kit(it) })
        assertEquals(listOf(0, 0, 0, 0, 0), p.appearance.coloursSnapshot().map { it.toInt() })
    }

    @Test
    fun GameTestState.`the buttons change the look and Confirm saves it`() = runDesignTest {
        val p = newPlayer()
        val head = p.kit(0)
        p.ifButton(MakeoverComponents.head_right)
        advance()
        assertNotEquals(head, p.kit(0))
        p.ifButton(MakeoverComponents.head_left)
        advance()
        assertEquals(head, p.kit(0), "left undoes right")

        p.ifButton(MakeoverComponents.body_b)
        advance()
        assertEquals(1, p.appearance.bodyType)
        assertEquals(45, p.kit(0), "type B default is bald")
        assertEquals(-1, p.kit(1), "type B default has no jaw")
        assertEquals(1, p.vars[MakeoverVarBits.design_bodytype])

        p.ifButton(MakeoverComponents.jaw_right)
        advance()
        assertEquals(292, p.kit(1))

        p.ifButton(MakeoverComponents.skin_left)
        advance()
        assertEquals(12, p.appearance.coloursSnapshot()[4].toInt(), "skin wraps 0 -> 12")

        p.ifButton(MakeoverComponents.pronouns_buttons, comsub = 3)
        advance()
        assertEquals(2, p.appearance.pronoun)
        assertEquals(2, p.vars[MakeoverVarBits.pronouns])

        p.ifButton(MakeoverComponents.confirm)
        advance()
        assertEquals(292 + 1, (p.vars[MakeoverVarps.kits_a] ushr 16) and 0xFFFF)
        val d = p.vars[MakeoverVarps.kits_d]
        assertEquals(1, (d ushr 16) and 0x3, "body type saved")
        assertEquals(2, (d ushr 18) and 0x3, "pronoun saved")
        assertEquals(12, (p.vars[MakeoverVarps.colours] ushr 24) and 0x3F, "skin saved")
    }

    @Test
    fun GameTestState.`the mage starts from the current look and closing puts it back`() =
        runDesignTest {
            val p = newPlayer()
            p.ifButton(MakeoverComponents.torso_right)
            advance()
            p.ifButton(MakeoverComponents.confirm)
            advance()
            val saved = p.kit(2)

            val mage = spawnNpc(p.coords.translate(1, 0), npcTypes[MakeoverNpcs.makeover_mage])
            p.opNpc4(mage)
            advance(3)
            assertTrue(p.creatorOpen())
            assertFalse(p.modalLock, "the mage's creator can be closed")
            assertEquals(saved, p.kit(2), "not reset")

            p.ifButton(MakeoverComponents.torso_right)
            advance()
            assertNotEquals(saved, p.kit(2))
            p.ifClose()
            advance()
            assertFalse(p.creatorOpen())
            assertEquals(saved, p.kit(2), "closing without Confirm puts the look back")
        }
}
