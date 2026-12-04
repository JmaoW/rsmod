package org.rsmod.content.areas.misc.isleofsouls.barrows

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.components
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocType
import org.rsmod.map.CoordGrid

class BarrowsTest {
    private object BarrowsModule : AbstractModule() {
        override fun configure() {
            // The accuracy formulas read weapon styles that these scripts load.
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps @Inject constructor(val script: BarrowsScript, val barrows: Barrows)

    private fun GameTestState.runBarrowsTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            BarrowsModule,
            BarrowsScript::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
        ) { deps ->
            body(deps)
        }

    private fun GameTestScope.place(
        coords: CoordGrid,
        type: LocType,
        shape: LocShape = LocShape.CentrepieceStraight,
        angle: LocAngle = LocAngle.West,
    ): BoundLocInfo {
        allocZoneCollision(coords)
        return placeMapLoc(coords, type, shape, angle)
    }

    /** Both leaves of [site], as the map has them: corridor [letter]'s multilocs, south edge. */
    private fun GameTestScope.placeDoor(site: BarrowsDoors.Site, letter: Char): BoundLocInfo {
        val index = letter - 'a'
        val door = place(site.a, barrows_locs.doors_r[index], LocShape.WallStraight, LocAngle.South)
        place(site.b, barrows_locs.doors_l[index], LocShape.WallStraight, LocAngle.South)
        return door
    }

    @Test
    fun GameTestState.`the isle's boat sails to the hill`() = runBarrowsTest { _ ->
        val boat = place(BarrowsMap.ISLE_BOAT, barrows_locs.boat)
        allocZoneCollision(BarrowsMap.ARRIVAL)
        player.placeAt(BarrowsMap.ISLE_BOAT.translateX(-1))

        player.opLoc1(boat)
        advance(ticks = 2)

        assertEquals(BarrowsMap.ARRIVAL, player.coords)
    }

    @Test
    fun GameTestState.`being on the hill puts the progress overlay up and leaving takes it down`() =
        runBarrowsTest { deps ->
            allocZoneCollision(BarrowsMap.ARRIVAL)
            allocZoneCollision(BarrowsMap.ISLE_RETURN)
            player.placeAt(BarrowsMap.ISLE_RETURN)
            advance(ticks = 2)
            assertFalse(deps.barrows.isInBarrowsOverlay(player))

            player.placeAt(BarrowsMap.ARRIVAL)
            advance(ticks = 2)
            assertTrue(deps.barrows.isInBarrowsOverlay(player))

            player.placeAt(BarrowsMap.ISLE_RETURN)
            advance(ticks = 2)
            assertFalse(deps.barrows.isInBarrowsOverlay(player))
        }

    @Test
    fun GameTestState.`a brother belongs to the player he came for and killing him counts`() =
        runBarrowsTest { deps ->
            val brother = Brother.GUTHAN
            allocZoneCollision(brother.spawn)
            player.placeAt(brother.arrival)
            val npc = deps.barrows.summonBrother(player, brother, brother.spawn)
            assertNotNull(npc)
            npc!!
            assertEquals(brother.spawn, npc.coords)
            assertEquals(player.accountId, deps.barrows.ownerOf(npc))
            assertEquals(listOf(brother), deps.barrows.livingBrothers(player))
            assertFalse(deps.barrows.hasKilled(player, brother))

            assertFalse(npc.respawns, "a summoned brother is not a respawning spawn")

            npc.queueHit(player, delay = 1, HitType.Melee, damage = 9999)
            advance(ticks = 12)

            assertFalse(npc.isSlotAssigned, "the dead brother is gone for good")
            assertTrue(deps.barrows.hasKilled(player, brother))
            assertEquals(1, deps.barrows.killedCount(player))
            assertEquals(brother.combatLevel, deps.barrows.points(player))
            assertEquals(2 + brother.combatLevel, deps.barrows.potential(player))
        }

    @Test
    fun GameTestState.`the doors of a layout open for the player and let them through`() =
        runBarrowsTest { deps ->
            // Find a layout whose corridor `a` is unlocked, so its door has the open option.
            val seed = (1..500).first { BarrowsLayout.generate(it, 0).isUnlocked('a') }
            player.setVarp(barrows_varps.layout, BarrowsLayout.encode(seed, 0))
            player.setVarp(barrows_varps.tunnel, Brother.AHRIM.ordinal + 1)
            deps.barrows.sync(player)
            val site = BarrowsDoors.sites.first { it.letter == 'a' }
            // As the map has them: the corridor's multilocs (which show as unlocked through the
            // door varbit), both leaves on the south edge of their tiles, their walls blocking.
            val door = placeDoor(site, 'a')
            allocZoneCollision(site.a.translateZ(3))
            player.placeAt(site.a.translateZ(-1))

            val start = player.coords
            player.opLoc1(door)
            advance(ticks = 1)

            assertEquals(site.a, player.coords, "one step through the doorway, on the click's tick")

            // A click straight after cannot pull them back: they are already through.
            player.walk(start)
            advance(ticks = 3)
            assertEquals(site.a, player.coords, "the door is shut again behind them")

            // And back again from the other side, by the other leaf: a diagonal step.
            player.placeAt(site.b)
            player.opLoc1(door)
            advance(ticks = 4)
            assertEquals(site.a.translateZ(-1), player.coords)

            // A plain walk still meets the shut door.
            player.walk(site.a)
            advance(ticks = 3)
            assertEquals(site.a.translateZ(-1), player.coords, "the wall still blocks walking")
        }

    @Test
    fun GameTestState
        .`the door into the chest room asks its puzzle and a right answer unlocks it`() =
        runBarrowsTest { deps ->
            val seed =
                (1..5000).first {
                    val layout = BarrowsLayout.generate(it, 0)
                    layout.puzzleDoor == 'e' && layout.isUnlocked('e')
                }
            player.setVarp(barrows_varps.layout, BarrowsLayout.encode(seed, 0))
            player.setVarp(barrows_varps.tunnel, Brother.AHRIM.ordinal + 1)
            deps.barrows.sync(player)
            val site = BarrowsDoors.sites.first { it.letter == 'e' }
            val door = placeDoor(site, 'e')
            allocZoneCollision(site.a.translateZ(3))
            allocZoneCollision(site.a.translateZ(-3))
            val outside =
                listOf(site.a, site.a.translateZ(-1)).first {
                    BarrowsMap.roomOf(it) != BarrowsMap.CENTRE_ROOM
                }
            player.placeAt(outside)

            player.opLoc1(door)
            advance(ticks = 2)

            assertTrue(player.ui.containsModal(barrows_interfaces.puzzle), "the puzzle is up")
            assertEquals(outside, player.coords, "the door did not let them through")
            val puzzle = deps.barrows.puzzleOf(player)
            assertNotNull(puzzle)
            puzzle!!

            player.ifButton(BarrowsComponents.puzzle_buttons[puzzle.order.indexOf(0)])
            advance(ticks = 1)

            assertTrue(deps.barrows.isPuzzleSolved(player))
            assertFalse(player.ui.containsModal(barrows_interfaces.puzzle))
            assertEquals(outside, player.coords, "a solve only unlocks the door")

            player.opLoc1(door)
            advance(ticks = 4)
            assertTrue(player.coords != outside, "the next click crosses")
        }

    @Test
    fun GameTestState.`searching the open chest gives rewards once and counts as looted`() =
        runBarrowsTest { deps ->
            val chest = place(BarrowsMap.CHEST, barrows_locs.chest_open)
            player.placeAt(BarrowsMap.CHEST.translateZ(-1))
            player.setVarp(barrows_varps.killed, 0b111111)
            player.setVarp(barrows_varps.points, 600)
            player.clearInv()

            player.opLoc1(chest)
            advance(ticks = 4)

            assertTrue(deps.barrows.isLooted(player))
            assertTrue(player.inv.count { it != null } > 0, "the chest gave something")
            assertTrue(player.ui.containsModal(barrows_interfaces.reward), "the reward screen")
            val shown = player.invMap.getValue(BarrowsInvs.reward)
            assertTrue(shown.count { it != null } > 0, "the screen shows the rewards")
            player.ifClose()
            advance(ticks = 1)

            val before = player.inv.count { it != null }
            player.opLoc1(chest)
            advance(ticks = 4)
            assertEquals(before, player.inv.count { it != null })
        }

    @Test
    fun GameTestState.`the tunnel brother's sarcophagus offers the tunnel and wakes nobody`() =
        runBarrowsTest { deps ->
            val brother = Brother.AHRIM
            player.setVarp(barrows_varps.tunnel, brother.ordinal + 1)
            val coffin = place(brother.sarcophagus.copy(level = 3), brother.sarcophagusLoc)
            for (arrival in BarrowsMap.CORNER_ARRIVALS) {
                allocZoneCollision(arrival)
            }
            allocZoneCollision(brother.spawn)
            player.placeAt(brother.sarcophagus.translateX(1))

            player.opLoc1(coffin)
            advance(ticks = 2)
            assertTrue(deps.barrows.livingBrothers(player).isEmpty(), "no brother rose")

            // Statement, then the menu's first option: "Yeah I'm fearless!".
            player.resumePauseButton(components.messagebox_pbutton)
            advance(ticks = 1)
            player.resumePauseButton(components.chatmenu_pbutton, 1)
            advance(ticks = 2)

            assertTrue(
                player.coords in BarrowsMap.CORNER_ARRIVALS,
                "in the tunnels: ${player.coords}",
            )
            assertNotNull(deps.barrows.layoutOf(player))
        }

    @Test
    fun GameTestState.`another brother's sarcophagus wakes him on his spawn tile`() =
        runBarrowsTest { deps ->
            player.setVarp(barrows_varps.tunnel, Brother.AHRIM.ordinal + 1)
            val brother = Brother.DHAROK
            val coffin = place(brother.sarcophagus, brother.sarcophagusLoc)
            allocZoneCollision(brother.spawn)
            player.placeAt(brother.sarcophagus.translateX(1))

            player.opLoc1(coffin)
            advance(ticks = 2)

            assertEquals(listOf(brother), deps.barrows.livingBrothers(player))

            player.opLoc1(coffin)
            advance(ticks = 2)
            assertEquals(1, deps.barrows.livingBrothers(player).size)
        }

    @Test
    fun GameTestState.`ending a run clears the brothers, the points and the layout`() =
        runBarrowsTest { deps ->
            player.setVarp(barrows_varps.killed, 0b101)
            player.setVarp(barrows_varps.points, 321)
            player.setVarp(barrows_varps.layout, BarrowsLayout.encode(9, 2))
            deps.barrows.resetRun(player)

            assertEquals(0, deps.barrows.killedMask(player))
            assertEquals(0, deps.barrows.points(player))
            assertEquals(null, deps.barrows.layoutOf(player))
        }
}
