package org.rsmod.content.areas.misc.isleofsouls.barrows

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.map.CoordGrid

class BarrowsRulesTest {
    /**
     * Whether the unlocked corridors of [layout] lead from [from] to the room beside the puzzle.
     */
    private fun reaches(layout: BarrowsLayout, from: Int, to: Int): Boolean {
        val seen = mutableSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val room = queue.removeFirst()
            for ((letter, rooms) in BarrowsLayout.EDGES) {
                if (letter !in layout.unlocked || letter in BarrowsLayout.CENTRE_EDGES) {
                    continue
                }
                val other =
                    when (room) {
                        rooms.first -> rooms.second
                        rooms.second -> rooms.first
                        else -> continue
                    }
                if (seen.add(other)) {
                    queue += other
                }
            }
        }
        return to in seen
    }

    @Test
    fun `every layout joins all eight outer rooms`() {
        for (start in BarrowsMap.CORNER_ROOMS) {
            for (seed in 1..200) {
                val layout = BarrowsLayout.generate(seed, start)
                for (room in (0..8).filter { it != BarrowsMap.CENTRE_ROOM }) {
                    assertTrue(reaches(layout, start, room), "seed $seed: $start to $room")
                }
            }
        }
    }

    @Test
    fun `every layout lets the player reach the room beside the puzzle door`() {
        for (start in BarrowsMap.CORNER_ROOMS) {
            for (seed in 1..400) {
                val layout = BarrowsLayout.generate(seed, start)
                val edge = BarrowsLayout.EDGES.getValue(layout.puzzleDoor)
                val gateway = if (edge.first == BarrowsMap.CENTRE_ROOM) edge.second else edge.first
                assertTrue(layout.isUnlocked(layout.puzzleDoor))
                assertTrue(reaches(layout, start, gateway), "seed $seed from room $start")
            }
        }
    }

    @Test
    fun `only the puzzle door of the middle room is ever unlocked`() {
        for (seed in 1..200) {
            val layout = BarrowsLayout.generate(seed, 0)
            val unlockedCentre = layout.unlocked.filter { it in BarrowsLayout.CENTRE_EDGES }
            assertEquals(listOf(layout.puzzleDoor), unlockedCentre)
        }
    }

    @Test
    fun `a layout is the same every time it is generated from the same value`() {
        val encoded = BarrowsLayout.encode(123456, 6)
        assertEquals(6, BarrowsLayout.startRoomOf(encoded))
        assertEquals(123456, BarrowsLayout.seedOf(encoded))
        val first = BarrowsLayout.generate(BarrowsLayout.seedOf(encoded), 6)
        val second = BarrowsLayout.generate(BarrowsLayout.seedOf(encoded), 6)
        assertEquals(first.unlocked, second.unlocked)
        assertEquals(first.puzzleDoor, second.puzzleDoor)
    }

    @Test
    fun `every door letter has two double doors on the map`() {
        for (letter in 'a'..'p') {
            assertEquals(2, BarrowsDoors.sites.count { it.letter == letter }, "door $letter")
        }
        assertNotNull(BarrowsDoors.siteAt(CoordGrid(3534, 9718, 0)))
        assertNull(BarrowsDoors.siteAt(CoordGrid(3000, 3000, 0)))
    }

    @Test
    fun `reward potential counts the monsters up to 1000 and two for each brother`() {
        assertEquals(0, BarrowsLoot.potential(0, 0))
        assertEquals(1012, BarrowsLoot.potential(1000, 6))
        assertEquals(1012, BarrowsLoot.potential(5000, 6))
        assertEquals(514, BarrowsLoot.potential(500, 6) + 2)
    }

    @Test
    fun `the chance of a Barrows item rises with every brother killed`() {
        assertEquals(450, BarrowsLoot.uniqueOdds(0))
        assertEquals(102, BarrowsLoot.uniqueOdds(6))
        assertEquals(1, BarrowsLoot.rolls(0))
        assertEquals(7, BarrowsLoot.rolls(6))
    }

    @Test
    fun `the main table covers every number up to 1012 exactly once`() {
        var next = 1
        for (row in BarrowsLoot.ROWS) {
            assertEquals(next, row.from)
            next = row.to + 1
        }
        assertEquals(1013, next)
        assertEquals(BarrowsLoot.ROWS.first(), BarrowsLoot.rowOf(1))
        assertEquals(BarrowsLoot.ROWS.last(), BarrowsLoot.rowOf(1012))
        assertNull(BarrowsLoot.rowOf(1013))
    }

    @Test
    fun `a reward's quantity grows with how deep into the table the roll lands`() {
        val random = Random(7)
        // tsps: the zero based roll sets the amount (mind runes roll * 2 / 3, and so on).
        assertEquals(380 * 2 / 3, BarrowsLoot.quantity(381, random))
        assertEquals(504 * 2 / 3, BarrowsLoot.quantity(505, random))
        assertEquals(1004 / 25, BarrowsLoot.quantity(1005, random))
        assertEquals(1, BarrowsLoot.quantity(1012, random))
        repeat(50) {
            assertTrue(BarrowsLoot.quantity(1, random) in 2..16)
            assertTrue(BarrowsLoot.quantity(380, random) in 758..774)
        }
        for (value in 1..1012) {
            assertTrue(BarrowsLoot.quantity(value, random) > 0, "roll $value")
        }
    }

    @Test
    fun `each brother's mound digs into his crypt and no mounds overlap`() {
        for (brother in Brother.entries) {
            assertTrue(brother.isMoundTile(brother.surface), "$brother surface")
            assertEquals(brother, Brother.ofMound(brother.surface))
            assertEquals(
                brother.mound(),
                Brother.entries.filter { it.isMoundTile(brother.surface) },
            )
            assertEquals(BarrowsMap.CHAMBER_LEVEL, brother.arrival.level)
            assertEquals(BarrowsMap.CHAMBER_LEVEL, brother.spawn.level)
        }
        assertNull(Brother.ofMound(BarrowsMap.ARRIVAL))
    }

    private fun Brother.mound(): List<Brother> = listOf(this)

    @Test
    fun `the arrival, Cyreg and the spade are on the hill inside the closed gate`() {
        assertTrue(BarrowsMap.isOnHill(BarrowsMap.ARRIVAL))
        assertTrue(BarrowsMap.isOnHill(BarrowsMap.CYREG))
        assertTrue(BarrowsMap.isOnHill(BarrowsMap.SPADE))
        assertEquals(CoordGrid(3565, 3307, 0), BarrowsMap.ARRIVAL)
        assertEquals(CoordGrid(3565, 3308, 0), BarrowsMap.CYREG)
        assertTrue(BarrowsMap.GATE_WALLS.all { it.z == 3312 })
    }

    @Test
    fun `the hill and the crypt are in the Barrows and the isle is not`() {
        assertTrue(BarrowsMap.isInBarrows(BarrowsMap.ARRIVAL))
        assertTrue(BarrowsMap.isInBarrows(BarrowsMap.CHEST))
        assertFalse(BarrowsMap.isInBarrows(BarrowsMap.ISLE_BOAT))
        assertTrue(BarrowsMap.isUnderground(Brother.AHRIM.arrival))
    }

    @Test
    fun `gear wear is kept in ten bits and moves a piece through its stages`() {
        val gear = BarrowsGear()
        assertEquals(0, gear.stateOf(0))
        assertEquals(1, gear.stateOf(1))
        assertEquals(1, gear.stateOf(250))
        assertEquals(2, gear.stateOf(251))
        assertEquals(4, gear.stateOf(1000))
        assertEquals(5, gear.stateOf(1001))
        assertEquals(5, gear.stateOf(BarrowsGear.WEAR_MASK))
        assertFalse(gear.degrading)
    }

    @Test
    fun `repair prices follow the real rates`() {
        assertEquals(60, BarrowsPiece.AHRIM_HEAD.repairRate)
        assertEquals(100, BarrowsPiece.DHAROK_WEAPON.repairRate)
        assertEquals(90, BarrowsPiece.KARIL_BODY.repairRate)
        assertEquals(80, BarrowsPiece.VERAC_LEGS.repairRate)
        assertEquals("barrows_torag_legs", BarrowsPiece.TORAG_LEGS.fresh)
    }
}
