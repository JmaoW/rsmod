package org.rsmod.content.skills.farming.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.skills.farming.configs.PatchKind

class FarmingModelTest {
    private val never: () -> Double = { 0.99 }
    private val always: () -> Double = { 0.0 }

    private fun crop(key: String) = FarmingCrops.byKey(key) ?: error("No crop $key")

    private fun planted(key: String, at: Int, multiplier: Double = 20.0, compost: Int = 0) =
        PatchState(
            crop = FarmingCrops.index(crop(key)),
            compost = compost,
            weeds = 0,
            plantXpPending = true,
            nextAt = FarmingModel.nextGrowth(at, crop(key).minutes, multiplier),
        )

    @Test
    fun `the crop table covers every patch kind`() {
        for (kind in PatchKind.entries) {
            assertTrue(FarmingCrops.of(kind).isNotEmpty(), "No crops for $kind")
        }
        assertEquals(15, FarmingCrops.of(PatchKind.Herb).size)
    }

    @Test
    fun `growth lands on the cycle grid`() {
        // A herb stage is 20 minutes, a minute at 20x: planted 10 seconds past a mark, it grows
        // 50 seconds later.
        assertEquals(60, FarmingModel.nextGrowth(10, 20, 20.0))
        assertEquals(120, FarmingModel.nextGrowth(60, 20, 20.0))
        // A fruit tree stage is 160 minutes, 8 minutes at 20x.
        assertEquals(480, FarmingModel.nextGrowth(1, 160, 20.0))
    }

    @Test
    fun `a herb grows in four cycles and has three lives plus its compost`() {
        val start = planted("ranarr", at = 0, compost = 2)
        val early =
            FarmingModel.advance(
                start,
                now = 179,
                multiplier = 20.0,
                random = never,
                canDisease = true,
            )
        assertEquals(2, early.state.stage)
        assertFalse(early.grew)
        val done =
            FarmingModel.advance(
                start,
                now = 240,
                multiplier = 20.0,
                random = never,
                canDisease = true,
            )
        assertTrue(done.grew)
        assertEquals(CropStatus.Grown, done.state.status)
        assertEquals(5, done.state.lives)
        assertEquals(0, done.state.nextAt)
    }

    @Test
    fun `a diseased crop dies at the next cycle unless it cannot sicken`() {
        val start = planted("guam", at = 0)
        val sick =
            FarmingModel.advance(
                start,
                now = 60,
                multiplier = 20.0,
                random = always,
                canDisease = true,
            )
        assertEquals(CropStatus.Diseased, sick.state.status)
        val dead =
            FarmingModel.advance(
                sick.state,
                now = sick.state.nextAt,
                multiplier = 20.0,
                random = always,
                canDisease = true,
            )
        assertEquals(CropStatus.Dead, dead.state.status)

        val safe =
            FarmingModel.advance(
                start,
                now = 240,
                multiplier = 20.0,
                random = always,
                canDisease = false,
            )
        assertEquals(CropStatus.Grown, safe.state.status)
    }

    @Test
    fun `a protected crop never sickens`() {
        val start = planted("potato", at = 0).copy(protected = true)
        val grown =
            FarmingModel.advance(
                start,
                now = 10_000,
                multiplier = 20.0,
                random = always,
                canDisease = true,
            )
        assertEquals(CropStatus.Grown, grown.state.status)
    }

    @Test
    fun `picked berries grow back one at a time`() {
        val bush = crop("redberries")
        val picked =
            PatchState(
                crop = FarmingCrops.index(bush),
                stage = bush.stages,
                status = CropStatus.Grown,
                checked = true,
                lives = 2,
                weeds = 0,
                nextAt = 60,
            )
        val later =
            FarmingModel.advance(
                picked,
                now = 120,
                multiplier = 20.0,
                random = never,
                canDisease = true,
            )
        assertEquals(4, later.state.lives)
        assertEquals(0, later.state.nextAt)
    }

    @Test
    fun `weeds come back on an empty patch at their normal speed`() {
        val raked = PatchState(weeds = 0, nextAt = 300)
        val one =
            FarmingModel.advance(
                raked,
                now = 300,
                multiplier = 20.0,
                random = never,
                canDisease = true,
            )
        assertEquals(1, one.state.weeds)
        val all =
            FarmingModel.advance(
                raked,
                now = 5_000,
                multiplier = 20.0,
                random = never,
                canDisease = true,
            )
        assertEquals(PatchState.MAX_WEEDS, all.state.weeds)
        assertEquals(0, all.state.nextAt)
    }

    @Test
    fun `the state survives being saved`() {
        val state =
            PatchState(
                crop = 12,
                stage = 3,
                status = CropStatus.Diseased,
                lives = 5,
                compost = 3,
                watered = true,
                protected = true,
                checked = true,
                stump = true,
                plantXpPending = true,
                weeds = 0,
                nextAt = 123_456,
            )
        assertEquals(state, PatchState.decode(state.encode(), 123_456))
        assertEquals(PatchState(), PatchState.decode(0, 0))
    }

    @Test
    fun `patches are drawn with the cache's pictures`() {
        assertEquals(0, FarmingModel.value(PatchState()))
        assertEquals(3, FarmingModel.value(PatchState(weeds = 0)))
        val guam = planted("guam", at = 0)
        assertEquals(4, FarmingModel.value(guam))
        val grown = FarmingModel.advance(guam, 240, 20.0, never, true).state
        assertEquals(10, FarmingModel.value(grown.copy(lives = 1)))

        val bush = crop("redberries")
        val unchecked =
            PatchState(
                crop = FarmingCrops.index(bush),
                stage = bush.stages,
                status = CropStatus.Grown,
                lives = 4,
            )
        assertEquals(250, FarmingModel.value(unchecked))
        assertEquals(14, FarmingModel.value(unchecked.copy(checked = true)))
        assertEquals(10, FarmingModel.value(unchecked.copy(checked = true, lives = 0)))

        val celastrus = crop("celastrus")
        val bark =
            PatchState(
                crop = FarmingCrops.index(celastrus),
                stage = celastrus.stages,
                status = CropStatus.Grown,
                checked = true,
                lives = 3,
            )
        assertEquals(14, FarmingModel.value(bark))
        assertEquals(16, FarmingModel.value(bark.copy(lives = 1)))
        assertEquals(17, FarmingModel.value(bark.copy(lives = 0)))
        assertEquals(28, FarmingModel.value(bark.copy(stump = true)))

        val oak = crop("oak")
        val tree =
            PatchState(
                crop = FarmingCrops.index(oak),
                stage = oak.stages,
                status = CropStatus.Grown,
            )
        assertEquals(12, FarmingModel.value(tree))
        assertEquals(13, FarmingModel.value(tree.copy(checked = true)))
        assertEquals(14, FarmingModel.value(tree.copy(checked = true, stump = true)))
    }

    @Test
    fun `compost lowers disease and level raises the chance to save a life`() {
        val herb = crop("ranarr")
        assertEquals(27 / 128.0, FarmingModel.diseaseChance(herb, 0, false))
        assertTrue(
            FarmingModel.diseaseChance(herb, 3, false) < FarmingModel.diseaseChance(herb, 1, false)
        )
        assertTrue(
            FarmingModel.saveLifeChance(herb, 99, false) >
                FarmingModel.saveLifeChance(herb, 32, false)
        )
    }

    @Test
    fun `the big compost bin is drawn like the Farming Guild's`() {
        assertEquals(0, CompostBin().value())
        assertEquals(15, CompostBin(1, CompostBin.Phase.Filling, 15).value())
        assertEquals(63, CompostBin(1, CompostBin.Phase.Filling, 16).value())
        assertEquals(31, CompostBin(1, CompostBin.Phase.Rotting, 30).value())
        assertEquals(92, CompostBin(1, CompostBin.Phase.Open, 30).value())
        assertEquals(114, CompostBin(2, CompostBin.Phase.Open, 30).value())
        assertEquals(205, CompostBin(3, CompostBin.Phase.Open, 30).value())
        val bin = CompostBin(1, CompostBin.Phase.Filling, 30)
        assertEquals(bin.copy(tier = 2), CompostBin.decode(bin.copy(tier = 2).encode(), 0))
    }
}
