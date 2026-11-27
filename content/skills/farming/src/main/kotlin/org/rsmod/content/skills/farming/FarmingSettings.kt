package org.rsmod.content.skills.farming

/**
 * Event-wide farming settings. The isle's event settings file sets them at startup
 * (`farmingGrowthMultiplier`); everything else reads them here.
 */
object FarmingSettings {
    /** The Wiki's growth times are divided by this. */
    const val DEFAULT_GROWTH_MULTIPLIER = 20.0

    @Volatile var growthMultiplier: Double = DEFAULT_GROWTH_MULTIPLIER

    /** How long a closed compost bin takes to rot, in the Wiki's minutes (divided like crops). */
    const val COMPOST_MINUTES = 90
}
