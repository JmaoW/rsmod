package org.rsmod.content.areas.misc.isleofsouls.barrows

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType

/**
 * Every state of every piece of Barrows gear: fresh, then degraded to 100, 75, 50, 25 and broken
 * (the real game's names).
 */
object BarrowsGearObjs : ObjReferences() {
    val states: Map<BarrowsPiece, List<ObjType>> =
        BarrowsPiece.entries.associateWith { piece ->
            listOf(find(piece.fresh)) +
                listOf("100", "75", "50", "25", "broken").map { find("${piece.fresh}_$it") }
        }
}

/**
 * Barrows gear wears out in combat and is repaired for coins. Each piece's wear is kept per player,
 * 10 bits of it in the `isle_barrows_wear_*` varps (3 pieces to a varp). Every 6 ticks of combat
 * add 1: 250 of them are one stage, and a piece is broken once it passes 1000.
 *
 * Degrading is **off** ([degrading]), as the event wants, until it is switched on with
 * `::barrowsdegrade on`; repair works either way.
 */
@Singleton
class BarrowsGear @Inject constructor() {
    @Volatile var degrading = false

    fun wearOf(player: Player, piece: BarrowsPiece): Int {
        val varp = barrows_varps.wear[piece.ordinal / PIECES_PER_VARP]
        return (player.vars[varp] ushr shiftOf(piece)) and WEAR_MASK
    }

    fun setWear(player: Player, piece: BarrowsPiece, wear: Int) {
        val varp = barrows_varps.wear[piece.ordinal / PIECES_PER_VARP]
        val shift = shiftOf(piece)
        val cleared = player.vars[varp] and (WEAR_MASK shl shift).inv()
        VarPlayerIntMapSetter.set(player, varp, cleared or (wear.coerceIn(0, WEAR_MASK) shl shift))
    }

    private fun shiftOf(piece: BarrowsPiece) = (piece.ordinal % PIECES_PER_VARP) * WEAR_BITS

    /** The state a piece with [wear] is in: 0 fresh, 1 to 4 the degraded stages, 5 broken. */
    fun stateOf(wear: Int): Int =
        when {
            wear <= 0 -> 0
            wear > STAGE * 4 -> 5
            else -> 1 + (wear - 1) / STAGE
        }

    /** Which piece and state [obj] is, or `null` if it is not Barrows gear. */
    fun identify(obj: InvObj?): Pair<BarrowsPiece, Int>? {
        if (obj == null) {
            return null
        }
        for ((piece, list) in BarrowsGearObjs.states) {
            for ((state, type) in list.withIndex()) {
                if (obj.isType(type)) {
                    return piece to state
                }
            }
        }
        return null
    }

    /** What repairing a piece costs: its rate for every point of wear. */
    fun repairCost(player: Player, piece: BarrowsPiece): Int =
        piece.repairRate * wearOf(player, piece)

    /**
     * Called every game tick while [player] is in the Barrows or anywhere else it matters: while
     * degrading is on and the player fought within the last 10 ticks, every 6th tick wears every
     * piece they wear.
     */
    fun tick(player: Player, now: Int) {
        if (!degrading || now % WEAR_INTERVAL != 0) {
            return
        }
        if (now - player.vars[varps.lastcombat] > COMBAT_WINDOW) {
            return
        }
        val worn = player.worn
        for (slot in worn.indices) {
            val (piece, state) = identify(worn[slot]) ?: continue
            if (state == BROKEN) {
                continue
            }
            val wear = wearOf(player, piece) + 1
            setWear(player, piece, wear)
            val next = stateOf(wear)
            if (next != state) {
                worn[slot] = InvObj(BarrowsGearObjs.states.getValue(piece)[next], 1)
                player.mes("Your ${piece.slot} piece of ${piece.brother.gear} degrades.")
            }
        }
    }

    companion object {
        const val PIECES_PER_VARP = 3
        const val WEAR_BITS = 10
        const val WEAR_MASK = (1 shl WEAR_BITS) - 1
        const val STAGE = 250
        const val BROKEN = 5
        const val WEAR_INTERVAL = 6
        const val COMBAT_WINDOW = 10
    }
}
