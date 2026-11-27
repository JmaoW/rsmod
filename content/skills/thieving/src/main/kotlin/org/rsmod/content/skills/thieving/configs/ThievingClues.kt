package org.rsmod.content.skills.thieving.configs

import org.rsmod.api.player.events.ClueTier

/**
 * The clue scrolls a pickpocket can find (the wiki's npc pages): the tier and the "1 in" chance of
 * each successful pickpocket, keyed by [PickpocketTarget.key]. The clue scroll module hands out the
 * scroll box.
 */
object ThievingClues {
    class Clue(val tier: ClueTier, val oneIn: Int)

    private val byTarget =
        mapOf(
            "ham" to Clue(ClueTier.Easy, 50),
            "wealthy_citizen" to Clue(ClueTier.Easy, 85),
            "gnome" to Clue(ClueTier.Medium, 150),
            "paladin" to Clue(ClueTier.Hard, 500),
            "hero" to Clue(ClueTier.Elite, 900),
        )

    fun of(targetKey: String): Clue? = byTarget[targetKey]
}
