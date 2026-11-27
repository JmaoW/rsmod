package org.rsmod.content.other.cluescrolls

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.player.events.ClueTier
import org.rsmod.content.other.cluescrolls.ClueScrollScript.VesselKind

class ClueOddsTest {
    @Test
    fun `a geode cuts the base chance to 70 percent before the level`() {
        // Copper rocks (741,600) at level 99: floor(519,120 / 199 * 1.7).
        assertEquals(
            4434.0,
            ClueScrollScript.vesselOneIn(741_600, 99, ClueTier.Easy, VesselKind.Geode),
        )
        // Level 1, beginner: floor(519,120 / 101 * 0.2).
        assertEquals(
            1027.0,
            ClueScrollScript.vesselOneIn(741_600, 1, ClueTier.Beginner, VesselKind.Geode),
        )
    }

    @Test
    fun `nests and bottles use the base chance as it is`() {
        // Normal trees (317,647) at level 99: floor(317,647 / 199 * 1.7).
        assertEquals(
            2713.0,
            ClueScrollScript.vesselOneIn(317_647, 99, ClueTier.Easy, VesselKind.Nest),
        )
        // Elite is ten times rarer than the tier-free chance.
        assertEquals(
            15962.0,
            ClueScrollScript.vesselOneIn(317_647, 99, ClueTier.Elite, VesselKind.Bottle),
        )
    }

    @Test
    fun `master has no geode, nest or bottle`() {
        assertEquals(
            Double.POSITIVE_INFINITY,
            ClueScrollScript.vesselOneIn(317_647, 99, ClueTier.Master, VesselKind.Nest),
        )
    }

    @Test
    fun `caskets roll the wiki's numbers of times`() {
        assertEquals(1..3, ClueCasketTables.rollCount(ClueTier.Beginner))
        assertEquals(2..4, ClueCasketTables.rollCount(ClueTier.Easy))
        assertEquals(3..5, ClueCasketTables.rollCount(ClueTier.Medium))
        assertEquals(4..6, ClueCasketTables.rollCount(ClueTier.Hard))
        assertEquals(4..6, ClueCasketTables.rollCount(ClueTier.Elite))
        assertEquals(5..7, ClueCasketTables.rollCount(ClueTier.Master))
    }
}
