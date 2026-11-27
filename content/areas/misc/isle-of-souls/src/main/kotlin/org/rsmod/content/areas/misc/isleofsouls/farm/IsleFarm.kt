package org.rsmod.content.areas.misc.isleofsouls.farm

import org.rsmod.api.shops.config.ShopParams
import org.rsmod.api.type.editors.inv.InvEditor
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.inv.InvReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.farming_objs
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.type.inv.InvScope
import org.rsmod.game.type.inv.InvStackType
import org.rsmod.game.type.loc.LocType
import org.rsmod.map.CoordGrid

/**
 * Where the isle's farm stands: the clearing north of the Soul Wars arena (x 2182-2214, z
 * 2954-2962), reached on foot from the lobby. Every piece is a copy of the Farming Guild's, so each
 * patch is drawn from a varbit of its own. The layout is a first guess for the user to move about
 * in game; change the coordinates here.
 */
object IsleFarm {
    /** One loc of the farm: [type] at [coords], turned [angle]. */
    data class Piece(val type: LocType, val coords: CoordGrid, val angle: LocAngle)

    /** The south-west corner of the west allotment's L. */
    val WEST_ALLOTMENT = CoordGrid(2183, 2955, 0)

    /** The south-west corner of the east allotment's L. */
    val EAST_ALLOTMENT = CoordGrid(2193, 2955, 0)

    val FLOWER = CoordGrid(2190, 2956, 0)
    val HERB = CoordGrid(2200, 2956, 0)
    val COMPOST_BIN = CoordGrid(2200, 2959, 0)
    val BUSH = CoordGrid(2203, 2956, 0)
    val CACTUS = CoordGrid(2203, 2959, 0)
    val TREE = CoordGrid(2206, 2955, 0)
    val CELASTRUS = CoordGrid(2206, 2959, 0)
    val FRUIT_TREE = CoordGrid(2210, 2956, 0)

    /** A fountain to fill watering cans and buckets at. */
    val FOUNTAIN = CoordGrid(2186, 2961, 0)

    val LEPRECHAUN = CoordGrid(2185, 2954, 0)
    val SARAH = CoordGrid(2197, 2954, 0)
    val GARDENER = CoordGrid(2205, 2954, 0)

    /** How far Sarah strolls about the farm from where she starts. */
    const val SARAH_WANDER = 8

    /**
     * The Farming Guild's allotments are L-shapes of one-tile locs: (dx, dz, angle) from the
     * corner, read from the guild's map (loc 33693 at 1267,3723 and 33694 at 1267,3732).
     */
    private val WEST_SHAPE =
        listOf(
            Triple(0, 0, 1),
            Triple(0, 1, 1),
            Triple(0, 2, 1),
            Triple(0, 3, 1),
            Triple(0, 4, 2),
            Triple(1, 0, 3),
            Triple(1, 1, 3),
            Triple(1, 2, 3),
            Triple(1, 3, 3),
            Triple(1, 4, 2),
            Triple(2, 3, 0),
            Triple(2, 4, 2),
            Triple(3, 3, 0),
            Triple(3, 4, 2),
            Triple(4, 3, 0),
            Triple(4, 4, 2),
            Triple(5, 3, 0),
            Triple(5, 4, 2),
        )
    private val EAST_SHAPE =
        listOf(
            Triple(0, 0, 0),
            Triple(0, 1, 1),
            Triple(0, 2, 1),
            Triple(0, 3, 1),
            Triple(0, 4, 1),
            Triple(1, 0, 0),
            Triple(1, 1, 3),
            Triple(1, 2, 3),
            Triple(1, 3, 3),
            Triple(1, 4, 3),
            Triple(2, 0, 0),
            Triple(2, 1, 2),
            Triple(3, 0, 0),
            Triple(3, 1, 2),
            Triple(4, 0, 0),
            Triple(4, 1, 2),
            Triple(5, 0, 0),
            Triple(5, 1, 2),
        )

    private fun angle(rotation: Int): LocAngle = LocAngle[rotation]

    /** Every loc of the farm except the fountain (which is plain scenery from elsewhere). */
    val pieces: List<Piece> by lazy {
        val l = FarmingLocs
        buildList {
            for ((dx, dz, rot) in WEST_SHAPE) {
                add(Piece(l.allotment_west, WEST_ALLOTMENT.translate(dx, dz), angle(rot)))
            }
            for ((dx, dz, rot) in EAST_SHAPE) {
                add(Piece(l.allotment_east, EAST_ALLOTMENT.translate(dx, dz), angle(rot)))
            }
            add(Piece(l.flower, FLOWER, LocAngle.West))
            add(Piece(l.herb, HERB, LocAngle.West))
            add(Piece(l.compost_bin, COMPOST_BIN, LocAngle.North))
            add(Piece(l.bush, BUSH, LocAngle.West))
            add(Piece(l.cactus, CACTUS, LocAngle.East))
            add(Piece(l.tree, TREE, LocAngle.West))
            add(Piece(l.celastrus, CELASTRUS, LocAngle.South))
            add(Piece(l.fruit_tree, FRUIT_TREE, LocAngle.West))
        }
    }
}

object IsleFarmNpcs : NpcReferences() {
    /** Sarah, of Sarah's Farming Shop south of Falador. */
    val sarah = find("farming_shopkeeper_1")
}

object IsleFarmInvs : InvReferences() {
    val sarahs_shop = find("farming_shop_1")
}

/**
 * Sarah's stock: the Wiki's Sarah's Farming Shop, plus supercompost and volcanic ash so that better
 * compost does not depend on a full compost bin (the isle has no ash to mine). Needs `packCache`.
 */
internal object IsleFarmInvEdits : InvEditor() {
    init {
        val o = farming_objs
        edit(IsleFarmInvs.sarahs_shop) {
            scope = InvScope.Shared
            stack = InvStackType.Always
            autoSize = true
            restock = true
            stock += stock(o.rake, count = 5, restockCycles = 100)
            stock += stock(o.seed_dibber, count = 5, restockCycles = 100)
            stock += stock(o.spade, count = 5, restockCycles = 100)
            stock += stock(o.secateurs, count = 5, restockCycles = 100)
            stock += stock(o.watering_can_8, count = 5, restockCycles = 100)
            stock += stock(o.gardening_trowel, count = 5, restockCycles = 100)
            stock += stock(o.bucket, count = 50, restockCycles = 10)
            stock += stock(o.compost, count = 100, restockCycles = 10)
            stock += stock(o.supercompost, count = 30, restockCycles = 30)
            stock += stock(o.volcanic_ash, count = 200, restockCycles = 5)
            stock += stock(o.plant_cure, count = 30, restockCycles = 20)
            stock += stock(o.plant_pot_empty, count = 100, restockCycles = 5)
        }
    }
}

/**
 * Sarah sells at the item's value and buys at 40%, and strolls about the farm. Needs `packCache`.
 */
internal object IsleFarmNpcEdits : NpcEditor() {
    init {
        edit(IsleFarmNpcs.sarah) {
            wanderRange = IsleFarm.SARAH_WANDER
            param[ShopParams.shop_sell_percentage] = 1000
            param[ShopParams.shop_buy_percentage] = 400
            param[ShopParams.shop_change_percentage] = 10
        }
    }
}
