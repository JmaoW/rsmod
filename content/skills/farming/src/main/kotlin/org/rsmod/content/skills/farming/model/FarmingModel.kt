package org.rsmod.content.skills.farming.model

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.PatchKind
import org.rsmod.content.skills.farming.configs.WEED_VALUES

/**
 * How crops grow, ported from tsps's `Model.Farming.js` (github.com/RSPSApp/tsps, BSD-2, see
 * `tools/farming/TSPS_LICENSE`), which follows the Wiki's Farming page.
 *
 * Crops grow on a fixed clock: a crop with 20-minute stages grows on every 20-minute mark of
 * [FarmingClock], so the first stage after planting can be shorter. Every cycle is divided by the
 * growth multiplier ([FarmingSettings.growthMultiplier]); weeds come back at their normal speed.
 */
object FarmingModel {
    /** Weeds come back one level every five minutes on an empty patch. */
    const val WEED_SECONDS = 5 * 60

    /** The growth cycles, slowest last. A diseased crop waits for the next slower one. */
    private val CYCLES = intArrayOf(5, 10, 20, 40, 80, 160, 320, 640)

    private val COMPOST_DISEASE = doubleArrayOf(1.0, 0.5, 0.2, 0.1)

    /** The length, in seconds, of a [minutes]-long cycle at [multiplier] times the speed. */
    fun period(minutes: Int, multiplier: Double): Double = minutes * 60.0 / multiplier

    /** The first mark of a [minutes]-long cycle after [now]. */
    fun nextGrowth(now: Int, minutes: Int, multiplier: Double): Int {
        val period = period(minutes, multiplier)
        if (period <= 0.0) {
            return now
        }
        return ((floor(now / period) + 1) * period).toInt().coerceAtLeast(now + 1)
    }

    fun diseasedMinutes(crop: Crop): Int = CYCLES.firstOrNull { it > crop.minutes } ?: crop.minutes

    /** Harvests a freshly grown crop has. */
    fun startingLives(crop: Crop, compost: Int): Int =
        if (crop.kind.compostAddsLives) 3 + compost else max(1, crop.lives)

    /** The chance of disease in one growth cycle. */
    fun diseaseChance(crop: Crop, compost: Int, watered: Boolean): Double {
        var rolls = crop.diseaseChance - 1
        if (watered) rolls = floor(rolls * 0.5).toInt()
        rolls = floor(rolls * COMPOST_DISEASE[compost.coerceIn(0, 3)]).toInt()
        return (rolls + 1) / 128.0
    }

    /** The chance that one harvest does not use up a life (the Wiki's variable crop yield). */
    fun saveLifeChance(crop: Crop, level: Int, magicSecateurs: Boolean): Double {
        val bonus = if (magicSecateurs && crop.kind != PatchKind.Cactus) 0.10 else 0.0
        val low = floor(crop.saveLow * (1 + bonus))
        val high = floor(crop.saveHigh * (1 + bonus))
        val lvl = level.coerceIn(1, 99)
        val chance = (1 + floor((low * (99 - lvl) + high * (lvl - 1)) / 98.0 + 0.5)) / 256.0
        return chance.coerceIn(0.0, 255.0 / 256.0)
    }

    /** The result of [advance]: the state now and whether the crop finished growing on the way. */
    data class Advanced(val state: PatchState, val grew: Boolean, val changed: Boolean)

    /**
     * Moves [state] on to [now]: weeds come back on an empty patch, a crop grows a stage at each
     * cycle mark it has passed (rolling for disease on the way unless [canDisease] is false), a
     * diseased crop dies at the next mark, picked produce grows back and a stump grows into a tree.
     */
    fun advance(
        state: PatchState,
        now: Int,
        multiplier: Double,
        random: () -> Double,
        canDisease: Boolean,
    ): Advanced {
        var s = state
        var grew = false
        if (s.empty) {
            if (s.weeds < PatchState.MAX_WEEDS && s.nextAt in 1..now) {
                val steps = 1 + (now - s.nextAt) / WEED_SECONDS
                val weeds = min(PatchState.MAX_WEEDS, s.weeds + steps)
                val next = if (weeds >= PatchState.MAX_WEEDS) 0 else s.nextAt + steps * WEED_SECONDS
                s = s.copy(weeds = weeds, nextAt = next)
            }
            return Advanced(s, grew = false, changed = s != state)
        }
        val crop = s.cropType ?: return Advanced(s.cleared(), grew = false, changed = true)
        var guard = 0
        while (s.nextAt in 1..now && guard++ < MAX_STEPS) {
            val at = s.nextAt
            when (s.status) {
                CropStatus.Dead -> s = s.copy(nextAt = 0)
                // A crop that cannot die (Overgrown) waits, diseased, for its cure.
                CropStatus.Diseased ->
                    s =
                        if (canDisease) s.copy(status = CropStatus.Dead, nextAt = 0)
                        else s.copy(nextAt = 0)
                CropStatus.Grown -> {
                    s =
                        when {
                            s.stump -> s.copy(stump = false, nextAt = 0)
                            crop.regrows -> {
                                val max = startingLives(crop, s.compost)
                                val lives = min(max, s.lives + 1)
                                val next =
                                    if (lives >= max) 0
                                    else nextGrowth(at, crop.regrowMinutes, multiplier)
                                s.copy(lives = lives, nextAt = next)
                            }
                            else -> s.copy(nextAt = 0)
                        }
                }
                CropStatus.Growing -> {
                    val stage = min(crop.stages, s.stage + 1)
                    s =
                        if (stage >= crop.stages) {
                            grew = true
                            s.copy(
                                stage = crop.stages,
                                status = CropStatus.Grown,
                                lives = startingLives(crop, s.compost),
                                watered = false,
                                nextAt = 0,
                            )
                        } else if (canDisease && rollsDisease(crop, s, stage, random)) {
                            s.copy(
                                stage = stage,
                                status = CropStatus.Diseased,
                                watered = false,
                                nextAt = nextGrowth(at, diseasedMinutes(crop), multiplier),
                            )
                        } else {
                            s.copy(
                                stage = stage,
                                watered = false,
                                nextAt = nextGrowth(at, crop.minutes, multiplier),
                            )
                        }
                }
            }
        }
        return Advanced(s, grew, changed = s != state)
    }

    private fun rollsDisease(crop: Crop, s: PatchState, stage: Int, random: () -> Double): Boolean {
        if (s.protected) {
            return false
        }
        if (crop.diseased.getOrElse(stage) { -1 } < 0) {
            return false
        }
        val lastSafe = if (crop.kind == PatchKind.FruitTree) crop.stages - 1 else crop.stages
        if (stage >= lastSafe) {
            return false
        }
        return random() < diseaseChance(crop, s.compost, s.watered)
    }

    /** The transmit varbit value that draws [state]. */
    fun value(state: PatchState): Int {
        val crop = state.cropType ?: return WEED_VALUES[state.weeds.coerceIn(0, 3)]
        val grownValue = crop.growing.getOrElse(crop.stages) { crop.growing.last() }
        return when {
            crop.kind == PatchKind.Hespori && state.status == CropStatus.Grown ->
                crop.harvestable.first()
            // A defeated Hespori: the dead plant that is cleared for its drops.
            crop.kind == PatchKind.Hespori && state.status == CropStatus.Dead ->
                crop.harvestable.last()
            crop.kind == PatchKind.Celastrus && state.stump -> CELASTRUS_STUMP
            state.stump -> if (crop.stump >= 0) crop.stump else grownValue
            state.status == CropStatus.Dead ->
                crop.dead.getOrElse(max(1, state.stage)) { -1 }.takeIf { it >= 0 } ?: grownValue
            state.status == CropStatus.Diseased ->
                crop.diseased.getOrElse(state.stage) { -1 }.takeIf { it >= 0 }
                    ?: crop.growing[state.stage]
            state.status == CropStatus.Grown -> grownPicture(crop, state, grownValue)
            state.watered ->
                crop.watered.getOrElse(state.stage) { -1 }.takeIf { it >= 0 }
                    ?: crop.growing[state.stage]
            else -> crop.growing.getOrElse(state.stage) { grownValue }
        }
    }

    private fun grownPicture(crop: Crop, state: PatchState, grownValue: Int): Int {
        if (crop.needsCheck && !state.checked) {
            return grownValue
        }
        val harvest = crop.harvestable
        if (harvest.isEmpty()) {
            return grownValue
        }
        if (crop.kind == PatchKind.Celastrus) {
            // The cache's bark pictures run from three pieces (14) down to one (16); 17 is bare.
            return if (state.lives <= 0) CELASTRUS_BARE else CELASTRUS_BARE - min(3, state.lives)
        }
        val index =
            if (crop.regrows || crop.kind == PatchKind.Tree) state.lives else state.lives - 1
        return harvest[index.coerceIn(0, harvest.size - 1)]
    }

    private const val CELASTRUS_BARE = 17
    private const val CELASTRUS_STUMP = 28
    private const val MAX_STEPS = 10_000
}
