package org.rsmod.content.areas.misc.isleofsouls.clues

import jakarta.inject.Inject
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.pets.Pets
import org.rsmod.content.other.cluescrolls.ClueEvents
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The league's side of opening a reward casket:
 * - a reward rarer than [RARE_WEIGHT] on its roll is announced as a rare drop (the third age and
 *   gilded pieces, the rarest master items), if the announcement settings announce rare drops;
 * - a master casket rolls for the Bloodhound pet (the wiki: 1 in 1,000, scaled by the event's pet
 *   odds like every other pet).
 */
class LeagueClueRewards
@Inject
constructor(private val announcer: LeagueAnnouncer, private val pets: Pets) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<ClueEvents.CasketOpened> {
            for (reward in rewards) {
                if (reward.weight < RARE_WEIGHT) {
                    announcer.drop(player, reward.obj, reward.count, boosted = true)
                }
            }
            if (tier == ClueTier.Master && pets.roll(BLOODHOUND_ODDS)) {
                pets.award(player, pets.pet("bloodhound"))
            }
        }
    }

    companion object {
        /** Rewards whose chance on one roll is below this are announced. */
        const val RARE_WEIGHT = 1.0 / 10_000

        const val BLOODHOUND_ODDS = 1_000
    }
}
