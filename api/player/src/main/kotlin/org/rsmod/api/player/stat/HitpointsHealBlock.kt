package org.rsmod.api.player.stat

import org.rsmod.game.entity.Player

/**
 * Stops a player's hitpoints from rising while [rule] says so, such as during a league relic's
 * effect. [statAdd] and [statHeal] check it for hitpoints, so food, potions, regeneration and the
 * heals of prayers and masteries all stop, while damage still goes through.
 *
 * A heal that must still work (a teleport that restores saved hitpoints, say) goes through
 * [bypass].
 */
public object HitpointsHealBlock {
    /** Whether [Player]'s hitpoints may not rise right now. `null` when nothing blocks heals. */
    @Volatile public var rule: ((Player) -> Boolean)? = null

    private var bypassing = 0

    /** Whether a heal on [player] made now is stopped. */
    public fun blocks(player: Player): Boolean {
        if (bypassing > 0) {
            return false
        }
        return rule?.invoke(player) == true
    }

    /** Runs [block] with every heal in it allowed, whatever [rule] says. */
    public fun <T> bypass(block: () -> T): T {
        bypassing++
        try {
            return block()
        } finally {
            bypassing--
        }
    }
}
