package org.rsmod.content.areas.misc.isleofsouls.farm

import org.rsmod.api.shops.config.ShopParams
import org.rsmod.api.type.editors.inv.InvEditor
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.inv.InvReferences
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.farming_objs
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.inv.InvScope
import org.rsmod.game.type.inv.InvStackType
import org.rsmod.game.type.loc.LocType
import org.rsmod.map.CoordGrid

/**
 * Where the isle's farm stands: the clearing north of the Soul Wars arena (x 2182-2214, z
 * 2954-2962), reached on foot from the lobby. Each patch uses a Farming Guild loc, so each is drawn
 * from a varbit of its own. Only the Falador farm's allotments, flower and herb patch stand for now
 * (the other patches were taken out to be built again).
 *
 * Every patch sits on dirt inside a ring of border stones, laid out the way Jagex lays them in the
 * farm north of Ardougne (see [decorations]). Each patch needs a ring of its own, so patches stand
 * at least two tiles apart (the bare corner tiles of two rings may meet).
 */
object IsleFarm {
    /**
     * One loc of the farm: [type] at [coords], turned [angle], covering [size] x [size] tiles.
     * [bordered] pieces are patches and get dirt and border stones.
     */
    data class Piece(
        val type: LocType,
        val coords: CoordGrid,
        val angle: LocAngle,
        val size: Int = 1,
        val bordered: Boolean = true,
    ) {
        val tiles: List<CoordGrid>
            get() = (0 until size).flatMap { dx -> (0 until size).map { coords.translate(dx, it) } }
    }

    /** One piece of patch dressing: dirt, a border stone or a border's shadow. */
    data class Decor(
        val type: LocType,
        val coords: CoordGrid,
        val angle: LocAngle,
        val shape: LocShape,
    )

    /**
     * The Falador farm's block (patches read from the cache at 3050-3059, 3303-3312), moved so its
     * south-west corner is here: two L-shaped allotments, a flower patch between them and a herb
     * patch at the north-east. Everything else is an offset from this tile.
     */
    val FALADOR_BLOCK = CoordGrid(2200, 2955, 0)

    /** The south-west corner of the north-west allotment (Falador's patch 1). */
    val WEST_ALLOTMENT = FALADOR_BLOCK.translate(0, 4)

    /** The south-west corner of the south-east allotment (Falador's patch 2). */
    val EAST_ALLOTMENT = FALADOR_BLOCK.translate(5, 0)

    val FLOWER = FALADOR_BLOCK.translate(4, 4)
    val HERB = FALADOR_BLOCK.translate(8, 8)

    /** The other patches, put in the open ground west and north of the block (to be fine-tuned). */
    val TREE = CoordGrid(2189, 2956, 0)
    val FRUIT_TREE = CoordGrid(2191, 2961, 0)
    val BUSH = CoordGrid(2194, 2956, 0)
    val CELASTRUS = CoordGrid(2198, 2967, 0)
    val CACTUS = CoordGrid(2199, 2972, 0)

    /** The big compost bin (2 x 2, so only its corner and the way it faces can change). */
    val COMPOST_BIN = CoordGrid(2211, 2955, 0)
    val COMPOST_BIN_ANGLE = LocAngle.North

    /**
     * The Hespori cave entrance (4 x 3 when turned west or east, 3 x 4 when turned north or south):
     * its south-west corner and the way it faces. [HESPORI_FRONT], the tile players arrive on, and
     * [hesporiTiles] follow from these two; `Dungeon.HESPORI_CAVE` reads all three.
     */
    val HESPORI_ENTRANCE = CoordGrid(2213, 2960, 0)
    val HESPORI_ANGLE = LocAngle.North

    /**
     * The open tile in front of the cave. Turned west the cave is open on its south side, one tile
     * in from the west edge (offset 1,-1 from the corner of a 4 x 3 footprint); each turn clockwise
     * carries that tile round with the footprint.
     */
    val HESPORI_FRONT: CoordGrid
        get() {
            var dx = 1
            var dz = -1
            var width = 4
            var length = 3
            repeat((HESPORI_ANGLE.id - LocAngle.West.id) and 3) {
                val turnedDx = dz
                dz = width - 1 - dx
                dx = turnedDx
                width = length.also { length = width }
            }
            return HESPORI_ENTRANCE.translate(dx, dz)
        }

    /** Every tile under the Hespori cave entrance. */
    fun hesporiTiles(): List<CoordGrid> {
        val sideways = HESPORI_ANGLE == LocAngle.North || HESPORI_ANGLE == LocAngle.South
        val (width, length) = if (sideways) 3 to 4 else 4 to 3
        return (0 until width).flatMap { dx ->
            (0 until length).map { dz -> HESPORI_ENTRANCE.translate(dx, dz) }
        }
    }

    /** A fountain to fill watering cans and buckets at. */
    val FOUNTAIN = CoordGrid(2186, 2961, 0)

    val LEPRECHAUN = CoordGrid(2185, 2954, 0)
    val SARAH = CoordGrid(2197, 2954, 0)
    val GARDENER = CoordGrid(2195, 2954, 0)

    /** How far Sarah strolls about the farm from where she starts. */
    const val SARAH_WANDER = 8

    /**
     * The Falador farm's allotments are L-shapes of one-tile locs: (dx, dz, angle) from the corner,
     * read from the map (veg patch 1 from 3050,3307 and veg patch 2 from 3055,3303). The north-west
     * one is 5 wide and 6 tall with its bar along the top, the south-east one the same turned about
     * (bar along the bottom, column on the right).
     */
    private val WEST_SHAPE =
        listOf(
            Triple(0, 0, 2),
            Triple(1, 0, 1),
            Triple(0, 1, 3),
            Triple(1, 1, 0),
            Triple(0, 2, 1),
            Triple(1, 2, 0),
            Triple(0, 3, 1),
            Triple(1, 3, 3),
            Triple(0, 4, 0),
            Triple(1, 4, 1),
            Triple(2, 4, 0),
            Triple(3, 4, 1),
            Triple(4, 4, 3),
            Triple(0, 5, 3),
            Triple(1, 5, 2),
            Triple(2, 5, 3),
            Triple(3, 5, 2),
            Triple(4, 5, 2),
        )
    private val EAST_SHAPE =
        listOf(
            Triple(0, 0, 1),
            Triple(1, 0, 3),
            Triple(2, 0, 2),
            Triple(3, 0, 0),
            Triple(4, 0, 1),
            Triple(0, 1, 0),
            Triple(1, 1, 0),
            Triple(2, 1, 1),
            Triple(3, 1, 3),
            Triple(4, 1, 2),
            Triple(3, 2, 1),
            Triple(4, 2, 2),
            Triple(3, 3, 1),
            Triple(4, 3, 3),
            Triple(3, 4, 2),
            Triple(4, 4, 3),
            Triple(3, 5, 2),
            Triple(4, 5, 0),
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
            add(Piece(l.flower, FLOWER, LocAngle.West, size = 2))
            add(Piece(l.herb, HERB, LocAngle.West, size = 2))
            add(Piece(l.bush, BUSH, LocAngle.West, size = 2))
            add(Piece(l.cactus, CACTUS, LocAngle.East, size = 2))
            add(Piece(l.tree, TREE, LocAngle.West, size = 3))
            add(Piece(l.celastrus, CELASTRUS, LocAngle.South, size = 3))
            add(Piece(l.fruit_tree, FRUIT_TREE, LocAngle.West, size = 2))
            add(Piece(l.compost_bin, COMPOST_BIN, COMPOST_BIN_ANGLE, size = 2, bordered = false))
        }
    }

    /** The fountain, as a piece without a border (it is scenery, not a patch). */
    val fountainPiece: Piece
        get() = Piece(FarmingLocs.fountain, FOUNTAIN, LocAngle.West, size = 2, bordered = false)

    /** Every tile a farm piece or the (2 x 2) fountain stands on. */
    fun pieceTiles(): Set<CoordGrid> = (pieces + fountainPiece).flatMap { it.tiles }.toSet()

    /** Every tile under a patch. */
    val patchTiles: Set<CoordGrid> by lazy { patchTilesOf(pieces) }

    /** Every tile under the patches among [pieces]. */
    fun patchTilesOf(pieces: List<Piece>): Set<CoordGrid> =
        pieces.filter { it.bordered }.flatMap { it.tiles }.toSet()

    /** The border stones around every patch (see [PatchBorders]). */
    val borders: List<PatchBorders.Stone> by lazy { PatchBorders.of(patchTiles) }

    /** Every tile beside a patch: where the border stones go. */
    val borderTiles: Set<CoordGrid> by lazy { PatchBorders.ring(patchTiles).keys }

    /** Tiles between two patches too close together for a ring each; a test keeps it empty. */
    val crowdedTiles: List<CoordGrid> by lazy { PatchBorders.crowded(patchTiles) }

    /** The dirt on every patch tile and the border stones and shadows around every patch. */
    val decorations: List<Decor> by lazy { decorationsOf(patchTiles) }

    /**
     * The dirt and border stones for patches on [patchTiles]. The farm redraws them from here when
     * the map editor moves a patch.
     */
    fun decorationsOf(patchTiles: Set<CoordGrid>): List<Decor> {
        val l = IsleFarmLocs
        return buildList {
            for (tile in patchTiles) {
                // Turned "at random", but the same way every time the server starts.
                val angle = LocAngle[(tile.x * 31 + tile.z * 17) and 3]
                add(Decor(l.dirt, tile, angle, LocShape.GroundDecor))
            }
            for (stone in PatchBorders.of(patchTiles)) {
                val type = if (stone.corner) l.border_corner else l.border
                val shadow = if (stone.corner) LocShape.WallL else LocShape.WallStraight
                add(Decor(type, stone.coords, LocAngle[stone.rotation], LocShape.GroundDecor))
                add(Decor(l.shadow, stone.coords, LocAngle[stone.shadowRotation], shadow))
            }
        }
    }
}

/**
 * Where a patch's border stones go, by the rules of the farm north of Ardougne (its allotments at
 * 2662-2671, 3370-3379, read from the cache):
 * - a straight stone on each tile beside a patch, turned to face away from it, with a shadow (a
 *   wall on the tile's side next to the patch);
 * - a corner stone on the inside corner of an L, facing away from both patch sides, with an
 *   L-shaped shadow on those two sides;
 * - nothing on tiles that touch a patch only at a corner.
 *
 * Rotations are the cache's: a stone turned `r` faces side `r` (0 north, 1 east, 2 south, 3 west).
 */
object PatchBorders {
    /** One border stone and its shadow. */
    data class Stone(
        val coords: CoordGrid,
        val corner: Boolean,
        val rotation: Int,
        val shadowRotation: Int,
    )

    /** The four sides, in rotation order: north, east, south, west. */
    private val SIDES = listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0)

    /** Every border stone around the patch tiles in [patch] (one patch or several). */
    fun of(patch: Set<CoordGrid>): List<Stone> =
        ring(patch).mapNotNull { (tile, sides) ->
            val rotation = rotationOf(sides) ?: return@mapNotNull null
            if (sides.size == 1) {
                Stone(tile, corner = false, rotation, shadowRotation = (rotation + 3) and 3)
            } else {
                Stone(tile, corner = true, rotation, shadowRotation = (rotation + 2) and 3)
            }
        }

    /**
     * Tiles beside a patch on opposite sides, or on three or four: two patches (or two arms of one)
     * only a tile apart. A tile holds one stone, so these get none.
     */
    fun crowded(patch: Set<CoordGrid>): List<CoordGrid> =
        ring(patch).filterValues { rotationOf(it) == null }.keys.toList()

    /** Each tile beside (not diagonal to) a patch tile, with the sides its patch tiles lie on. */
    fun ring(patch: Set<CoordGrid>): Map<CoordGrid, List<Int>> {
        val around = linkedSetOf<CoordGrid>()
        for (tile in patch) {
            for ((dx, dz) in SIDES) {
                val next = tile.translate(dx, dz)
                if (next !in patch) around += next
            }
        }
        return around.associateWith { tile ->
            SIDES.indices.filter { side ->
                val (dx, dz) = SIDES[side]
                tile.translate(dx, dz) in patch
            }
        }
    }

    /**
     * A straight stone faces the side opposite its patch. A corner stone turned `r` faces sides
     * `r - 1` and `r`, so with patch on neighbouring sides `s` and `s + 1` it is turned `s + 3`.
     */
    private fun rotationOf(sides: List<Int>): Int? =
        when (sides.size) {
            1 -> (sides[0] + 2) and 3
            2 -> {
                val (a, b) = sides
                when ((b - a) and 3) {
                    1 -> (a + 3) and 3
                    3 -> (b + 3) and 3
                    else -> null
                }
            }
            else -> null
        }
}

/** The patch dressing Jagex uses around the farm north of Ardougne. */
object IsleFarmLocs : LocReferences() {
    val dirt = find("farming_dirtpatch")
    val border = find("farming_border_straight")
    val border_corner = find("farming_border_corner")
    val shadow = find("farming_patch_shadow")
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
