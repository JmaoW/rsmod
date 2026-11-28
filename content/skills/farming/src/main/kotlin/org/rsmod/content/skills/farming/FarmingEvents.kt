package org.rsmod.content.skills.farming

import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType

/**
 * What farming tells the rest of the server (league tasks, relics, pets). The mutable ones are
 * asked before farming acts and can change what happens.
 */
object FarmingEvents {
    /** Asked before a seed or sapling is used up when planting; set [consume] to keep it. */
    class SeedUse(val player: Player, val crop: Crop) : UnboundEvent {
        var consume: Boolean = true
    }

    /**
     * Asked whenever the player's crops grow; set [canDisease] false for crops that never sicken.
     */
    class GrowthRules(val player: Player) : UnboundEvent {
        var canDisease: Boolean = true
    }

    /**
     * Asked when a crop finishes growing. Set [autoReplant] to have it harvested into the bank and
     * planted again from a seed or sapling in the bank, with ultracompost.
     */
    class Grown(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent {
        var autoReplant: Boolean = false
    }

    class Raked(val player: Player, val patch: FarmingPatch) : UnboundEvent

    class Planted(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    /** Compost of [tier] (1 compost, 2 super, 3 ultra) was put on a patch. */
    class Composted(val player: Player, val patch: FarmingPatch, val tier: Int) : UnboundEvent

    class Watered(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    class Cured(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    /** A gardener was paid to look after the crop. */
    class Protected(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    class Checked(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    /** [count] of [produce] were picked, harvested or chopped from a crop. */
    class Harvested(
        val player: Player,
        val patch: FarmingPatch,
        val crop: Crop,
        val produce: ObjType,
        val count: Int,
    ) : UnboundEvent

    /**
     * A harvest of a patch has ended, [picked] items in all (one event per harvest, however much
     * was picked; [Harvested] comes for each pick).
     */
    class HarvestDone(
        val player: Player,
        val patch: FarmingPatch,
        val crop: Crop,
        val picked: Int,
    ) : UnboundEvent

    /**
     * The player dug at their grown Hespori to wake it. Whoever runs the fight sets [woken];
     * otherwise the player is told it is not ready.
     */
    class HesporiWake(val player: Player) : UnboundEvent {
        var woken: Boolean = false
    }

    /**
     * The player cleared their defeated Hespori with a spade and had its Farming experience; its
     * drops are for whoever ran the fight to give.
     */
    class HesporiCleared(val player: Player) : UnboundEvent

    /** A grown crop was harvested and planted again by itself (see [Grown.autoReplant]). */
    class Replanted(val player: Player, val patch: FarmingPatch, val crop: Crop) : UnboundEvent

    /** A bucket of compost of [tier] was taken out of the compost bin. */
    class CompostTaken(val player: Player, val tier: Int) : UnboundEvent

    /** A seed was sown in a plant pot, or a seedling watered into a sapling. */
    class Sapling(val player: Player, val crop: Crop, val grown: Boolean) : UnboundEvent
}
