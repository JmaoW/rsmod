package org.rsmod.api.player.events

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player

/** The six clue scroll tiers, easiest first. */
public enum class ClueTier {
    Beginner,
    Easy,
    Medium,
    Hard,
    Elite,
    Master,
}

/** Where a [ClueRoll] comes from. The league's Treasure Arbiter relic treats them differently. */
public enum class ClueSource {
    /** Robbing an npc. */
    Pickpocket,

    /** Opening an impling jar (or looting an impling barehanded). */
    Impling,
}

/**
 * Published by a skill when [player] does something the game gives a [tier] clue scroll for with a
 * chance of `1 in [oneIn]` (a pickpocket, an impling jar). The clue scroll module does the roll and
 * hands out the scroll box, so the skill knows nothing about clues. [rolls] repeats the roll that
 * many times (a pickpocket that robs several npcs at once).
 */
public class ClueRoll(
    public val player: Player,
    public val tier: ClueTier,
    public val oneIn: Int,
    public val source: ClueSource,
    public val rolls: Int = 1,
) : UnboundEvent
