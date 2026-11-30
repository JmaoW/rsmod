package org.rsmod.content.areas.misc.isleofsouls

import org.rsmod.game.entity.Npc
import org.rsmod.game.map.Direction

/**
 * Makes this npc face [facing] when it appears and keeps it on its spawn tile (it never wanders;
 * after a player moves it, it walks back). Only this npc changes, not every spawn of its type.
 */
fun Npc.standFacing(facing: Direction): Npc {
    respawnDir = facing
    wanderRangeOverride = 0
    return this
}
