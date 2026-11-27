package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.random.GameRandom
import org.rsmod.api.script.onEvent
import org.rsmod.content.skills.farming.FarmingEvents
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Farming side of two relics.
 *
 * Overgrown (tier 7), reworked for the isle, which has no seed vault: crops never get diseased or
 * die; a planted seed or sapling has a 75% chance not to be used up; and when a crop finishes
 * growing and the team bank holds another of what it is planted from, the patch harvests itself
 * into the bank and is planted again, with ultracompost added for free (the farming skill does the
 * harvesting, see [FarmingEvents.Grown]).
 *
 * Friendly Forager (tier 2): every harvest finds a grimy herb (see [LeagueForager]).
 */
class LeagueFarmingRelics
@Inject
constructor(
    private val relics: LeagueRelicTracker,
    private val forager: LeagueForager,
    private val random: GameRandom,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<FarmingEvents.SeedUse> {
            if (overgrown(player) && random.randomDouble() < SEED_SAVE_CHANCE) {
                consume = false
            }
        }
        onEvent<FarmingEvents.GrowthRules> {
            if (overgrown(player)) {
                canDisease = false
            }
        }
        onEvent<FarmingEvents.Grown> {
            if (overgrown(player)) {
                autoReplant = true
            }
        }
        onEvent<FarmingEvents.Harvested> { forager.onGather(player) }
    }

    private fun overgrown(player: Player): Boolean =
        relics.has(player, OVERGROWN_TIER, OVERGROWN_OPTION)

    companion object {
        /** Overgrown is the third relic of tier 7 (tiers count from 0 here). */
        const val OVERGROWN_TIER = 6
        const val OVERGROWN_OPTION = 3

        const val SEED_SAVE_CHANCE = 0.75
    }
}
