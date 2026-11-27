package org.rsmod.content.skills.farming.model

import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FARMING_CROPS
import org.rsmod.content.skills.farming.configs.PatchKind

/** Every crop the isle grows, in the order their index is saved in. */
object FarmingCrops {
    val all: List<Crop> = FARMING_CROPS

    fun byKey(key: String): Crop? = all.firstOrNull { it.key == key }

    fun of(kind: PatchKind): List<Crop> = all.filter { it.kind == kind }

    fun index(crop: Crop): Int = all.indexOf(crop)
}

enum class CropStatus {
    Growing,
    Diseased,
    Dead,
    Grown,
}

/**
 * One player's crop in one patch.
 *
 * Saved in two varps: [encode] packs everything but [nextAt] into one, and [nextAt] (the second of
 * [FarmingClock] when the patch next changes, 0 for never) is the other. An empty patch keeps the
 * weeds on it in [weeds] (3 = overgrown, 0 = raked clear); a varp of 0 is a patch nobody has
 * touched, which is overgrown.
 */
data class PatchState(
    /** Index in [FarmingCrops.all], or -1 for an empty patch. */
    val crop: Int = -1,
    val stage: Int = 0,
    val status: CropStatus = CropStatus.Growing,
    /** Harvests left, or produce on a bush, tree or cactus. */
    val lives: Int = 0,
    /** 0 none, 1 compost, 2 supercompost, 3 ultracompost. */
    val compost: Int = 0,
    val watered: Boolean = false,
    /** Whether a gardener was paid to look after the crop. */
    val protected: Boolean = false,
    /** Whether the grown crop's health was checked. */
    val checked: Boolean = false,
    /** Whether the tree was chopped down to a stump. */
    val stump: Boolean = false,
    /**
     * Whether the planting experience is still to come (at the health check or the last harvest).
     */
    val plantXpPending: Boolean = false,
    val weeds: Int = MAX_WEEDS,
    val nextAt: Int = 0,
) {
    val empty: Boolean
        get() = crop < 0

    val cropType: Crop?
        get() = if (crop < 0) null else FarmingCrops.all.getOrNull(crop)

    fun encode(): Int {
        var v = INITIALISED
        v = v or ((crop + 1) and 0x3F)
        v = v or ((stage and 0xF) shl 6)
        v = v or ((status.ordinal and 0x7) shl 10)
        v = v or ((lives and 0x7) shl 13)
        v = v or ((compost and 0x3) shl 16)
        if (watered) v = v or (1 shl 18)
        if (protected) v = v or (1 shl 19)
        if (checked) v = v or (1 shl 20)
        if (stump) v = v or (1 shl 21)
        if (plantXpPending) v = v or (1 shl 22)
        v = v or ((weeds and 0x3) shl 23)
        return v
    }

    /** The patch emptied of its crop: raked clear, with no compost. */
    fun cleared(): PatchState = PatchState(weeds = 0, nextAt = 0)

    companion object {
        const val MAX_WEEDS = 3
        private const val INITIALISED = 1 shl 25

        fun decode(packed: Int, nextAt: Int): PatchState {
            if (packed and INITIALISED == 0) {
                return PatchState(nextAt = 0)
            }
            return PatchState(
                crop = (packed and 0x3F) - 1,
                stage = (packed shr 6) and 0xF,
                status = CropStatus.entries[((packed shr 10) and 0x7).coerceAtMost(3)],
                lives = (packed shr 13) and 0x7,
                compost = (packed shr 16) and 0x3,
                watered = packed and (1 shl 18) != 0,
                protected = packed and (1 shl 19) != 0,
                checked = packed and (1 shl 20) != 0,
                stump = packed and (1 shl 21) != 0,
                plantXpPending = packed and (1 shl 22) != 0,
                weeds = (packed shr 23) and 0x3,
                nextAt = nextAt,
            )
        }
    }
}

/** Seconds since 1 October 2026, the clock every patch's [PatchState.nextAt] is on. */
object FarmingClock {
    /** 1 October 2026 00:00 UTC, in epoch seconds. */
    const val EPOCH_SECONDS = 1_790_812_800L

    /** Replaced by tests to move time on. */
    @Volatile var source: () -> Long = { System.currentTimeMillis() / 1000L }

    fun now(): Int = (source() - EPOCH_SECONDS).toInt()
}
