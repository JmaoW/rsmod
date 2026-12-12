package org.rsmod.api.player.stat

import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid

/** One action's worth of a material: [count] of any one of [options] (the usual one first). */
public class StationMaterial(public val options: List<ObjType>, public val count: Int) {
    public constructor(obj: ObjType, count: Int = 1) : this(listOf(obj), count)
}

/**
 * Content that changes how particular work stations (furnaces, anvils, ranges...) behave, such as
 * the league's Pocket Workshop relic. A station is named by its loc's coordinates.
 */
public interface WorkStationRule {
    /** Why [player] may not use the station at [station], or `null` if they may. */
    public fun refusal(player: Player, station: CoordGrid): String?

    /** Whether actions at [station] take half the usual ticks for [player]. */
    public fun fast(player: Player, station: CoordGrid): Boolean

    /** Whether [station] takes [player]'s materials from the bank and banks what they make. */
    public fun bankLinked(player: Player, station: CoordGrid): Boolean
}

/**
 * The hooks the station skills (smelting, smithing, cooking, spinning, molten glass) call. Without
 * a [rule] every station behaves normally.
 */
public object WorkStations {
    /** Installed by content at startup. */
    @Volatile public var rule: WorkStationRule? = null

    /** Why [player] may not use the loc at [station], or `null`; checked when it is clicked. */
    public fun refusal(player: Player, station: CoordGrid): String? = rule?.refusal(player, station)

    /**
     * The wait before the next action of a loop that waits [delay] ticks and then spends one more
     * between actions (an interval of `delay + 1`). A fast station halves the interval, rounding
     * up.
     */
    public fun delay(player: Player, station: CoordGrid?, delay: Int): Int {
        if (!isFast(player, station)) {
            return delay
        }
        val interval = delay + 1
        return maxOf(0, (interval + 1) / 2 - 1)
    }

    /** The [ticks] between the actions of a queued loop: halved (rounding up) at a fast station. */
    public fun ticks(player: Player, station: CoordGrid?, ticks: Int): Int =
        if (isFast(player, station)) maxOf(1, (ticks + 1) / 2) else ticks

    private fun isFast(player: Player, station: CoordGrid?): Boolean =
        station != null && rule?.fast(player, station) == true

    /** Whether [station] is bank-linked for [player]; see [restock]. */
    public fun bankLinked(player: Player, station: CoordGrid?): Boolean =
        station != null && rule?.bankLinked(player, station) == true

    /**
     * At a bank-linked [station]: banks every one of [products] the player carries, then takes as
     * many sets of [materials] from the bank as the bank holds and the inventory fits.
     *
     * @return `true` if materials were taken, so the job can carry on.
     */
    public fun restock(
        access: ProtectedAccess,
        station: CoordGrid?,
        materials: List<StationMaterial>,
        products: Collection<ObjType> = emptyList(),
    ): Boolean {
        if (!bankLinked(access.player, station)) {
            return false
        }
        with(access) {
            for (product in products.distinctBy { it.id }) {
                val carried = invTotal(inv, product)
                if (carried > 0 && invAdd(bank, product, carried).success) {
                    invDel(inv, product, carried)
                }
            }
            return withdraw(materials)
        }
    }

    private fun ProtectedAccess.withdraw(materials: List<StationMaterial>): Boolean {
        if (materials.isEmpty()) {
            return false
        }
        val picks =
            materials.map { material ->
                val obj =
                    material.options.firstOrNull { invTotal(bank, it) >= material.count }
                        ?: return false
                obj to material.count
            }
        var sets = picks.minOf { (obj, count) -> invTotal(bank, obj) / count }
        val slotsPerSet = picks.filterNot { ocStackable(it.first) }.sumOf { it.second }
        val newStacks = picks.count { (obj, _) -> ocStackable(obj) && invTotal(inv, obj) == 0 }
        if (slotsPerSet > 0) {
            sets = minOf(sets, (inv.freeSpace() - newStacks) / slotsPerSet)
        } else if (inv.freeSpace() < newStacks) {
            sets = 0
        }
        if (sets <= 0) {
            return false
        }
        for ((obj, count) in picks) {
            val amount = sets * count
            if (!invDel(bank, obj, amount).success) {
                continue
            }
            if (!invAdd(inv, obj, amount).success) {
                invAdd(bank, obj, amount)
            }
        }
        return true
    }
}
