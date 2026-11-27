package org.rsmod.content.other.cluescrolls

import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.events.SkillingPet
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType

public object ClueEvents {
    /**
     * Asked each time the clue module works out a chance or a casket for [player], so a relic can
     * change them (the league's Treasure Arbiter) without this module knowing about relics.
     */
    public class Modifiers(public val player: Player) : UnboundEvent {
        /**
         * The lowest chance a monster or an impling jar has of giving a clue of a tier it can give
         * at all (`0` leaves the game's chances alone).
         */
        public var creatureFloor: Double = 0.0

        /** Makes geodes, nests and bottles that many times as likely. */
        public var vesselMultiplier: Double = 1.0

        /** Caskets always roll their highest number of times. */
        public var maxRolls: Boolean = false
    }

    /** Published when a skill hands [player] a geode, nest or bottle ([vessel]) of [tier]. */
    public class VesselFound(
        public val player: Player,
        public val tier: ClueTier,
        public val vessel: ObjType,
        public val skill: SkillingPet,
    ) : UnboundEvent

    /** Published when [player] reads a clue scroll of [tier] and gets its casket. */
    public class TrailCompleted(public val player: Player, public val tier: ClueTier) :
        UnboundEvent

    /**
     * Published after [player] opened a reward casket of [tier], with what it gave. [completed] is
     * the player's count of [tier] caskets opened, this one included.
     */
    public class CasketOpened(
        public val player: Player,
        public val tier: ClueTier,
        public val rewards: List<ClueCasketTables.Reward>,
        public val completed: Int,
    ) : UnboundEvent
}
