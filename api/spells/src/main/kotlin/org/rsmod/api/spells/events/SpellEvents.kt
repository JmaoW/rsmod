package org.rsmod.api.spells.events

import org.rsmod.api.combat.commons.magic.MagicSpell
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType

/**
 * Published once a spell has been paid for (level, runes, cast experience) and is being cast,
 * whether it is a combat spell or any other.
 */
public class SpellCast(public val player: Player, public val spell: MagicSpell) : UnboundEvent

/**
 * Published when a combat spell [player] cast has hit [target] (it did not splash), as the hit is
 * queued: it lands [hitDelay] ticks later. [damage] may be 0.
 */
public class SpellHit(
    public val player: Player,
    public val target: PathingEntity,
    public val spell: ObjType,
    public val damage: Int,
    public val hitDelay: Int,
) : UnboundEvent
