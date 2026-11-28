package org.rsmod.api.combat.manager

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player

public class PlayerVenomEvents {
    /**
     * Published when [source] envenoms the player [target] (the toxic blowpipe, for one). A venomed
     * player is venomed the same way whoever did it (immunity, antivenom and curing belong to the
     * player's own venom), so whatever owns that venom listens for this and sets [applied].
     */
    public class Apply(public val source: Player, public val target: Player) : UnboundEvent {
        /** Whether the venom took hold: `false` if the player is immune or already venomed. */
        public var applied: Boolean = false
    }
}
