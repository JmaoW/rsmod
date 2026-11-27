package org.rsmod.content.skills.hunter.configs

import org.rsmod.api.player.events.ClueTier

/**
 * The clue scrolls an impling jar can hold (the wiki's jar pages), each rolled on its own when the
 * jar is opened (or the impling looted barehanded), keyed by [Impling.key]. The lucky impling has
 * none: its loot is a roll on a casket table. The clue scroll module hands out the scroll box.
 */
object HunterClues {
    class Clue(val tier: ClueTier, val oneIn: Int)

    private val byImpling =
        mapOf(
            "baby" to listOf(Clue(ClueTier.Beginner, 50), Clue(ClueTier.Easy, 100)),
            "young" to listOf(Clue(ClueTier.Beginner, 25), Clue(ClueTier.Easy, 50)),
            "gourmet" to listOf(Clue(ClueTier.Easy, 25)),
            "earth" to listOf(Clue(ClueTier.Medium, 100)),
            "essence" to listOf(Clue(ClueTier.Medium, 50)),
            "eclectic" to listOf(Clue(ClueTier.Medium, 25)),
            "nature" to listOf(Clue(ClueTier.Hard, 100)),
            "magpie" to listOf(Clue(ClueTier.Hard, 50)),
            "ninja" to listOf(Clue(ClueTier.Hard, 25)),
            "crystal" to listOf(Clue(ClueTier.Elite, 50)),
            "dragon" to listOf(Clue(ClueTier.Elite, 50)),
        )

    fun of(implingKey: String): List<Clue> = byImpling[implingKey.lowercase()].orEmpty()
}
