package org.rsmod.content.areas.misc.isleofsouls.farm

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.areas.misc.isleofsouls.dungeons.Dungeon
import org.rsmod.map.CoordGrid

class PatchBordersTest {
    private fun rect(x0: Int, z0: Int, x1: Int, z1: Int): Set<CoordGrid> =
        (x0..x1).flatMap { x -> (z0..z1).map { z -> CoordGrid(x, z, 0) } }.toSet()

    /**
     * The dirt tiles of the farm north of Ardougne: two L allotments, a flower and a herb patch.
     */
    private val ardougne =
        rect(2662, 3370, 2671, 3371) +
            rect(2662, 3372, 2663, 3372) +
            rect(2662, 3377, 2663, 3377) +
            rect(2662, 3378, 2671, 3379) +
            rect(2666, 3374, 2667, 3375) +
            rect(2670, 3374, 2671, 3375)

    /**
     * Every border stone of that farm as the cache has it: `x,z,kind,rotation,shadow rotation`,
     * kind `s` for `farming_border_straight` and `c` for `farming_border_corner`.
     */
    private val cacheStones =
        ("2661,3370,s,3,2 2661,3371,s,3,2 2661,3372,s,3,2 2661,3377,s,3,2 2661,3378,s,3,2 " +
                "2661,3379,s,3,2 2662,3369,s,2,1 2662,3373,s,0,3 2662,3376,s,2,1 2662,3380,s,0,3 " +
                "2663,3369,s,2,1 2663,3373,s,0,3 2663,3376,s,2,1 2663,3380,s,0,3 2664,3369,s,2,1 " +
                "2664,3372,c,1,3 2664,3377,c,2,0 2664,3380,s,0,3 2665,3369,s,2,1 2665,3372,s,0,3 " +
                "2665,3374,s,3,2 2665,3375,s,3,2 2665,3377,s,2,1 2665,3380,s,0,3 2666,3369,s,2,1 " +
                "2666,3372,s,0,3 2666,3373,s,2,1 2666,3376,s,0,3 2666,3377,s,2,1 2666,3380,s,0,3 " +
                "2667,3369,s,2,1 2667,3372,s,0,3 2667,3373,s,2,1 2667,3376,s,0,3 2667,3377,s,2,1 " +
                "2667,3380,s,0,3 2668,3369,s,2,1 2668,3372,s,0,3 2668,3374,s,1,0 2668,3375,s,1,0 " +
                "2668,3377,s,2,1 2668,3380,s,0,3 2669,3369,s,2,1 2669,3372,s,0,3 2669,3374,s,3,2 " +
                "2669,3375,s,3,2 2669,3377,s,2,1 2669,3380,s,0,3 2670,3369,s,2,1 2670,3372,s,0,3 " +
                "2670,3373,s,2,1 2670,3376,s,0,3 2670,3377,s,2,1 2670,3380,s,0,3 2671,3369,s,2,1 " +
                "2671,3372,s,0,3 2671,3373,s,2,1 2671,3376,s,0,3 2671,3377,s,2,1 2671,3380,s,0,3 " +
                "2672,3370,s,1,0 2672,3371,s,1,0 2672,3374,s,1,0 2672,3375,s,1,0 2672,3378,s,1,0 " +
                "2672,3379,s,1,0")
            .split(" ")
            .map { token ->
                val (x, z, kind, rotation, shadow) = token.split(",")
                PatchBorders.Stone(
                    CoordGrid(x.toInt(), z.toInt(), 0),
                    corner = kind == "c",
                    rotation = rotation.toInt(),
                    shadowRotation = shadow.toInt(),
                )
            }
            .toSet()

    @Test
    fun `the stones match the farm north of Ardougne exactly`() {
        assertEquals(52, ardougne.size)
        assertEquals(66, cacheStones.size)
        assertEquals(cacheStones, PatchBorders.of(ardougne).toSet())
        assertTrue(PatchBorders.crowded(ardougne).isEmpty())
    }

    @Test
    fun `two patches a tile apart are crowded`() {
        val patches = rect(10, 10, 11, 11) + rect(13, 10, 14, 11)
        assertEquals(
            listOf(CoordGrid(12, 10, 0), CoordGrid(12, 11, 0)),
            PatchBorders.crowded(patches).sortedBy { it.z },
        )
    }

    @Test
    fun `the isle farm gives every patch a ring of its own`() {
        assertEquals(74, IsleFarm.patchTiles.size)
        assertTrue(IsleFarm.crowdedTiles.isEmpty(), "crowded: ${IsleFarm.crowdedTiles}")
        val pieceTiles = IsleFarm.pieceTiles()
        val onPieces = IsleFarm.borderTiles.filter { it in pieceTiles }
        assertTrue(onPieces.isEmpty(), "border stones under farm pieces: $onPieces")

        // The Hespori cave entrance stands beside the farm, whichever way it faces.
        val caveTiles = IsleFarm.hesporiTiles()
        val clash = caveTiles.filter { it in pieceTiles || it in IsleFarm.borderTiles }
        assertTrue(clash.isEmpty(), "farm under the Hespori cave entrance: $clash")
        assertTrue(Dungeon.HESPORI_CAVE.front !in pieceTiles)
        assertEquals(IsleFarm.HESPORI_FRONT, Dungeon.HESPORI_CAVE.front)
    }

    @Test
    fun `the cave's front tile turns with the cave`() {
        // Turned north (placed with the map editor, 2026-11-30): the 3 x 4 cave at 2213,2960 opens
        // on its west side, one tile in from the north edge.
        assertEquals(CoordGrid(2212, 2962, 0), IsleFarm.HESPORI_FRONT)
    }
}
