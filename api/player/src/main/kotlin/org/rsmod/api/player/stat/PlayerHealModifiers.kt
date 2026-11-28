package org.rsmod.api.player.stat

import java.util.concurrent.ConcurrentHashMap
import org.rsmod.game.entity.Player

/**
 * Changes the hitpoints a heal restores: receives the player and the heal, returns the new heal.
 */
public fun interface PlayerHealModifier {
    public fun modify(player: Player, heal: Int): Int
}

/**
 * Heal modifiers that content adds to heals made by engine code that cannot be injected (such as
 * the Redemption prayer in `StandardPlayerHitProcessor`). Heals made by injectable code (food,
 * potions, regeneration) ask the effect that changes them directly instead.
 */
public object PlayerHealModifiers {
    private val modifiers = ConcurrentHashMap<String, PlayerHealModifier>()

    /**
     * Adds [modifier] to every heal that goes through [apply] from now on. A modifier registered
     * under the same [key] as an earlier one replaces it, so registering again does not apply it
     * twice.
     */
    public fun register(key: String, modifier: PlayerHealModifier) {
        modifiers[key] = modifier
    }

    /** Returns [heal] for [player] after every registered modifier. */
    public fun apply(player: Player, heal: Int): Int {
        var result = heal
        for (modifier in modifiers.values) {
            result = modifier.modify(player, result)
        }
        return result
    }
}
