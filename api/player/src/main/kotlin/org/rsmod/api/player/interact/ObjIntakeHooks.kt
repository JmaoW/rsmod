package org.rsmod.api.player.interact

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType

/**
 * Somewhere other than the inventory that objs a player picks up from the ground or makes can go
 * straight into: the rune pouch with "Rune-picking behaviour" on is one.
 */
public interface ObjIntakeHook {
    /** How many of [count] [type] this hook would store for [player] right now: 0 to [count]. */
    public fun room(player: Player, type: ObjType, count: Int): Int

    /** Stores [count] of [type], which [room] allowed just before. */
    public fun store(player: Player, type: ObjType, count: Int)
}

/**
 * The [ObjIntakeHook]s content has registered. Code that hands a player objs (a ground "Take",
 * Telekinetic Grab, the runes an altar makes) asks [plan] how many a hook takes, puts the rest in
 * the inventory, and only then commits the plan, so nothing is stored if the inventory fails.
 */
@Singleton
public class ObjIntakeHooks @Inject constructor() {
    private val hooks = ArrayList<ObjIntakeHook>()

    public fun register(hook: ObjIntakeHook) {
        hooks += hook
    }

    /** What the first hook with room would take of [count] [type], or null if none would. */
    public fun plan(player: Player, type: ObjType, count: Int): ObjIntake? {
        if (count <= 0) {
            return null
        }
        for (hook in hooks) {
            val room = hook.room(player, type, count).coerceAtMost(count)
            if (room > 0) {
                return ObjIntake(hook, player, type, room)
            }
        }
        return null
    }
}

/** [count] of [type] that [ObjIntakeHooks.plan] found a place for; [commit] stores them. */
public class ObjIntake
internal constructor(
    private val hook: ObjIntakeHook,
    private val player: Player,
    private val type: ObjType,
    public val count: Int,
) {
    public fun commit() {
        hook.store(player, type, count)
    }
}

/** How many of [count] the plan leaves for the inventory. */
public fun ObjIntake?.rest(count: Int): Int = count - (this?.count ?: 0)
