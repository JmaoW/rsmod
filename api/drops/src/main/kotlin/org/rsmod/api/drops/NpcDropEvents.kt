package org.rsmod.api.drops

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid

public class NpcDropEvents {
    /**
     * Published before a monster's drop table is rolled for [hero]. Subscribers may raise or lower
     * [multiplier], which makes every chance-based drop that many times as likely, and may set
     * [countMultipliers] to give more (or fewer) of an item than its table rolled.
     */
    public data class Modify(val npc: Npc, val hero: Player, var multiplier: Double = 1.0) :
        UnboundEvent {
        /**
         * Items to multiply the rolled count of, keyed by item. Items not listed are unchanged. An
         * item is matched by its id (see [countOf]), so a config reference such as `objs.bones` and
         * the cache's own type of that item, which the drop tables hold, are the same key.
         */
        public val countMultipliers: MutableMap<ObjType, Double> = HashMap()

        /**
         * Items whose chance to be rolled is multiplied by their own factor, keyed by obj id. A
         * listed item ignores [multiplier] (the league's pets have their own odds setting and are
         * never boosted by the relics). Items not listed are unchanged.
         */
        public val chanceMultipliers: MutableMap<Int, Double> = HashMap()

        /**
         * Items whose chance to be rolled is never lower than their floor, keyed by obj id (the
         * league's Treasure Arbiter makes every clue a monster drops at least 1 in 15). It applies
         * after [chanceMultipliers] and [multiplier]. Items not listed are unchanged.
         */
        public val chanceFloors: MutableMap<Int, Double> = HashMap()

        /**
         * The variant of the monster's table to roll for [hero], if it has one. `null` rolls the
         * usual table.
         */
        public var variant: DropVariant? = null

        /**
         * Drops [hero] gets on top of the roll, such as a boss's reward for a kill count. One is
         * left out when the roll already gave that item, so the two never stack.
         */
        public val guaranteed: MutableList<DropResult> = ArrayList()

        /** How many of [drop] to give after [countMultipliers] has been applied. */
        public fun countOf(drop: DropResult): Int {
            // A reference and an unpacked type of the same item are never `equals`, so the map
            // cannot be looked up directly: subscribers key it by reference, tables hold unpacked.
            val id = drop.obj.id
            val factor =
                countMultipliers.entries.firstOrNull { it.key.id == id }?.value ?: return drop.count
            return (drop.count * factor).toInt()
        }
    }

    /**
     * Published after a monster's drop table was rolled and before it is dropped. A subscriber that
     * takes drops for [hero] (the bracelet of ethereum absorbing revenant ether) removes them from
     * [drops]: only what is left is put on the ground. [Rolled] and the loot tracker still list the
     * whole roll.
     */
    public class Claim(
        public val npc: Npc,
        public val hero: Player,
        public val drops: MutableList<DropResult>,
    ) : UnboundEvent

    /**
     * Published after a monster's drop table was rolled, with what it dropped for [hero]. [dropAt]
     * is the tile the drops were put on, or `null` if they were not put on the ground (handed
     * straight to the player).
     */
    public data class Rolled(
        val npc: Npc,
        val hero: Player,
        val drops: List<DropResult>,
        val dropAt: CoordGrid? = null,
    ) : UnboundEvent
}
