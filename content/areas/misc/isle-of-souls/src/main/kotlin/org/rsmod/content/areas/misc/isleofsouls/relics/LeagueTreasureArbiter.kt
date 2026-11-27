package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.script.onEvent
import org.rsmod.content.other.cluescrolls.ClueEvents
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Treasure Arbiter relic (tier 5), the wiki's effects that apply without treasure trails:
 * - every monster and impling jar that can give a clue of a tier gives it at least 1 time in 15;
 * - geodes, nests and bottles are found ten times as often;
 * - every reward casket rolls its highest number of times (the same item may come more than once).
 *
 * The wiki's other effects (the shortest trails, emote steps without items) have nothing to act on.
 * The clue scroll module asks through [ClueEvents.Modifiers], so it knows nothing of the relic.
 */
class LeagueTreasureArbiter @Inject constructor(private val relics: LeagueRelicTracker) :
    PluginScript() {
    fun isActive(player: Player): Boolean = relics.has(player, TIER, OPTION)

    override fun ScriptContext.startup() {
        onEvent<ClueEvents.Modifiers> {
            if (!isActive(player)) {
                return@onEvent
            }
            creatureFloor = maxOf(creatureFloor, CREATURE_CHANCE)
            vesselMultiplier *= VESSEL_MULTIPLIER
            maxRolls = true
        }
    }

    companion object {
        const val TIER = 4
        const val OPTION = 1

        /** The wiki: clue-dropping creatures and impling jars give clues 1 time in 15. */
        const val CREATURE_CHANCE = 1.0 / 15

        /** The wiki: geodes, nests and bottles are found ten times as often. */
        const val VESSEL_MULTIPLIER = 10.0
    }
}
