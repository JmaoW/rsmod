package org.rsmod.content.skills.farming.model

import org.rsmod.content.skills.farming.FarmingSettings

/**
 * A player's big compost bin (30 items). [tier] is 1 compost, 2 supercompost, 3 ultracompost;
 * [phase] says whether it is being filled, rotting, rotted (closed) or open with [count] buckets'
 * worth inside. [readyAt] is the [FarmingClock] second a rotting bin is done (0 otherwise).
 */
data class CompostBin(
    val tier: Int = 0,
    val phase: Phase = Phase.Empty,
    val count: Int = 0,
    val readyAt: Int = 0,
) {
    enum class Phase {
        Empty,
        Filling,
        Rotting,
        Rotted,
        Open,
    }

    fun encode(): Int = (tier and 0x3) or (phase.ordinal shl 2) or ((count and 0x3F) shl 5)

    /** A rotting bin that is done by [now] becomes a rotted one. */
    fun rot(now: Int): CompostBin =
        if (phase == Phase.Rotting && readyAt in 1..now) copy(phase = Phase.Rotted, readyAt = 0)
        else this

    /** Closes a full bin to rot. */
    fun close(now: Int): CompostBin {
        val seconds = FarmingSettings.COMPOST_MINUTES * 60.0 / FarmingSettings.growthMultiplier
        return copy(phase = Phase.Rotting, readyAt = now + seconds.toInt().coerceAtLeast(1))
    }

    /** The transmit varbit value of the Farming Guild's big bin (read from its multiloc). */
    fun value(): Int =
        when (phase) {
            Phase.Empty -> 0
            Phase.Filling ->
                if (tier == SUPER) {
                    if (count <= 15) 32 + count else 145 + count
                } else {
                    if (count <= 15) count else 47 + count
                }
            Phase.Rotting -> if (tier == SUPER) 96 else 31
            Phase.Rotted -> if (tier == SUPER) 99 else 93
            Phase.Open ->
                when (tier) {
                    SUPER -> if (count <= 15) 47 + count else 84 + count
                    ULTRA -> 175 + count
                    else -> if (count <= 15) 15 + count else 62 + count
                }
        }

    companion object {
        const val CAPACITY = 30
        const val COMPOST = 1
        const val SUPER = 2
        const val ULTRA = 3

        fun decode(packed: Int, readyAt: Int): CompostBin {
            val phase = Phase.entries.getOrElse((packed shr 2) and 0x7) { Phase.Empty }
            return CompostBin(
                tier = packed and 0x3,
                phase = phase,
                count = (packed shr 5) and 0x3F,
                readyAt = readyAt,
            )
        }
    }
}
