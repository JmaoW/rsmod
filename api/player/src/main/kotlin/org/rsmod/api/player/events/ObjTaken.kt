package org.rsmod.api.player.events

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player

/**
 * Published after [player] picks up [count] of the obj [objId] from the ground and it is in their
 * inventory (the default "Take"). Content that moves picked-up items somewhere else, such as
 * Zulrah's scales into a toxic blowpipe, listens for this.
 */
public class ObjTaken(public val player: Player, public val objId: Int, public val count: Int) :
    UnboundEvent
