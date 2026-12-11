package org.rsmod.content.interfaces.collectionlog

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.events.EventBus
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.type.varp.VarpType

/**
 * Published after [CollectionKillCounts.add] raised [counter] for [player] to [total]. Every kill
 * count and completion count goes through `add`, so content can follow any of them here.
 */
data class CollectionKillCountAdded(
    val player: Player,
    val counter: VarpType,
    val amount: Int,
    val total: Int,
) : UnboundEvent

/**
 * The kill counts (and completion counts) the collection log shows under a category. Each line the
 * client can show has its own saved counter, see [CollectionKillCountData]. The client reads the
 * three varps `collection_category_count`, `_count2` and `_count3` for whichever category is on
 * screen, so [show] copies the category's counters across before it is drawn.
 */
@Singleton
class CollectionKillCounts @Inject constructor(private val eventBus: EventBus) {
    /** Adds [amount] to [counter] for [player]. The count stops at the largest int. */
    fun add(player: Player, counter: VarpType, amount: Int = 1) {
        if (amount <= 0) {
            return
        }
        val total = (player.vars[counter].toLong() + amount).coerceAtMost(Int.MAX_VALUE.toLong())
        VarPlayerIntMapSetter.set(player, counter, total.toInt())
        eventBus.publish(CollectionKillCountAdded(player, counter, amount, total.toInt()))
    }

    fun get(player: Player, counter: VarpType): Int = player.vars[counter]

    /**
     * [player]'s kill count of [npcName] (any letter case), the counter [addKill] adds to. `0` for
     * a name with no counter. A name with more than one counter gives the highest.
     */
    fun killsOf(player: Player, npcName: String): Int =
        CollectionKillSources.countersFor(npcName).maxOfOrNull { player.vars[it] } ?: 0

    /**
     * Adds one to every counter that [npcName] (any letter case) is a kill of, such as Zulrah
     * kills. Returns whether any counter matched.
     */
    fun addKill(player: Player, npcName: String): Boolean {
        val counters = CollectionKillSources.countersFor(npcName)
        for (counter in counters) {
            add(player, counter)
        }
        return counters.isNotEmpty()
    }

    /**
     * Puts the counters of the category [struct] into the client's three kill-count varps. A line
     * the category does not have is set to `0`.
     */
    fun show(player: Player, struct: Int) {
        val counters = CollectionKillCountData.byCategory[struct]
        for (slot in clog_varps.kill_lines.indices) {
            val counter = counters?.getOrNull(slot)
            val value = if (counter == null) 0 else player.vars[counter]
            VarPlayerIntMapSetter.set(player, clog_varps.kill_lines[slot], value)
        }
    }
}
