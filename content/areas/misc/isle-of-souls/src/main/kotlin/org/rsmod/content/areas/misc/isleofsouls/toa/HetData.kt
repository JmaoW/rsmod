package org.rsmod.content.areas.misc.isleofsouls.toa

/**
 * Het's puzzle room data, from TSPS's reading of every rise in its recordings (96 rises, solo to 8
 * players): three wall layouts that rise in a fixed cycle, each with four sets of fixed mirrors
 * drawn at random, the three loose mirrors that never move, and every tile an orb of darkness was
 * seen to start from. All are real tombs coordinates; the walls and mirrors are spawned by the
 * server, not part of the map.
 */
enum class HetPiece {
    BreakInner,
    BreakEnd,
    SolidInner,
    SolidEnd,
    MirrorMovable,
    MirrorFixed,
}

/**
 * One wall or mirror of a layout: [shape] is the loc shape (10 for walls, 11 for mirrors) and
 * [angle] its turn.
 */
class HetTile(val piece: HetPiece, val shape: Int, val angle: Int, val x: Int, val z: Int)

/** An orb of darkness: the tile it appears on and the way it rolls (a compass point). */
class HetOrb(val x: Int, val z: Int, val dx: Int, val dz: Int)

/** A wall running from ([x], [z]) along ([dx], [dz]) for [length] tiles. */
class HetWall(val x: Int, val z: Int, val dx: Int, val dz: Int, val length: Int)

/** A fixed or loose mirror and its turn. */
class HetMirror(val x: Int, val z: Int, val angle: Int)

/**
 * One of the three wall layouts: [breakable] walls always can be mined through, [others] only
 * sometimes; [mirrorSets] are the four sets of fixed mirrors one of which comes with it.
 */
class HetLayout(
    val breakable: List<HetWall>,
    val others: List<HetWall>,
    val mirrorSets: List<List<HetMirror>>,
)

object HetData {
    private fun orb(x: Int, z: Int, dx: Int, dz: Int) = HetOrb(x, z, dx, dz)

    private fun wall(x: Int, z: Int, dx: Int, dz: Int, length: Int) = HetWall(x, z, dx, dz, length)

    private fun mirror(x: Int, z: Int, angle: Int) = HetMirror(x, z, angle)

    val orbs: List<HetOrb> =
        listOf(
            orb(3670, 5277, 1, 0),
            orb(3670, 5278, 1, 0),
            orb(3670, 5279, 1, 0),
            orb(3670, 5280, 1, 0),
            orb(3670, 5281, 1, 0),
            orb(3670, 5282, 1, 0),
            orb(3670, 5283, 1, 0),
            orb(3671, 5274, 1, 0),
            orb(3671, 5275, 1, 0),
            orb(3671, 5276, 1, 0),
            orb(3671, 5284, 1, 0),
            orb(3671, 5285, 1, 0),
            orb(3671, 5286, 1, 0),
            orb(3672, 5272, 1, 0),
            orb(3672, 5273, 1, 0),
            orb(3672, 5287, 1, 0),
            orb(3672, 5288, 1, 0),
            orb(3674, 5271, 1, 0),
            orb(3674, 5289, 1, 0),
            orb(3677, 5270, 1, 0),
            orb(3677, 5290, 1, 0),
            orb(3683, 5270, -1, 0),
            orb(3683, 5272, -1, 0),
            orb(3686, 5271, -1, 0),
            orb(3686, 5289, -1, 0),
            orb(3688, 5272, -1, 0),
            orb(3688, 5273, -1, 0),
            orb(3688, 5288, -1, 0),
            orb(3689, 5274, -1, 0),
            orb(3689, 5275, -1, 0),
            orb(3689, 5276, -1, 0),
            orb(3689, 5284, -1, 0),
            orb(3689, 5285, -1, 0),
            orb(3689, 5286, -1, 0),
            orb(3690, 5277, -1, 0),
            orb(3690, 5278, -1, 0),
            orb(3690, 5279, -1, 0),
            orb(3690, 5280, -1, 0),
            orb(3690, 5281, -1, 0),
            orb(3690, 5282, -1, 0),
            orb(3690, 5283, -1, 0),
            orb(3670, 5277, 0, 1),
            orb(3671, 5274, 0, 1),
            orb(3672, 5272, 0, 1),
            orb(3673, 5272, 0, 1),
            orb(3674, 5271, 0, 1),
            orb(3675, 5271, 0, 1),
            orb(3676, 5271, 0, 1),
            orb(3677, 5270, 0, 1),
            orb(3678, 5270, 0, 1),
            orb(3679, 5270, 0, 1),
            orb(3680, 5270, 0, 1),
            orb(3681, 5270, 0, 1),
            orb(3682, 5270, 0, 1),
            orb(3683, 5270, 0, 1),
            orb(3684, 5271, 0, 1),
            orb(3685, 5271, 0, 1),
            orb(3686, 5271, 0, 1),
            orb(3687, 5272, 0, 1),
            orb(3688, 5272, 0, 1),
            orb(3689, 5274, 0, 1),
            orb(3690, 5277, 0, 1),
            orb(3670, 5283, 0, -1),
            orb(3671, 5286, 0, -1),
            orb(3672, 5288, 0, -1),
            orb(3673, 5288, 0, -1),
            orb(3674, 5289, 0, -1),
            orb(3675, 5289, 0, -1),
            orb(3676, 5289, 0, -1),
            orb(3677, 5290, 0, -1),
            orb(3678, 5290, 0, -1),
            orb(3679, 5290, 0, -1),
            orb(3680, 5290, 0, -1),
            orb(3681, 5290, 0, -1),
            orb(3682, 5290, 0, -1),
            orb(3683, 5290, 0, -1),
            orb(3684, 5289, 0, -1),
            orb(3685, 5289, 0, -1),
            orb(3686, 5289, 0, -1),
            orb(3687, 5288, 0, -1),
            orb(3688, 5288, 0, -1),
            orb(3689, 5286, 0, -1),
            orb(3690, 5283, 0, -1),
        )

    /** The mirrors that can be picked up: the same in every layout. */
    val looseMirrors: List<HetMirror> =
        listOf(mirror(3675, 5271, 1), mirror(3675, 5289, 3), mirror(3689, 5285, 2))

    val layouts: List<HetLayout> =
        listOf(
            HetLayout(
                breakable = listOf(wall(3671, 5277, 1, 0, 5), wall(3685, 5284, 1, 0, 5)),
                others =
                    listOf(
                        wall(3678, 5274, 0, 1, 5),
                        wall(3674, 5282, 1, 0, 5),
                        wall(3676, 5285, 1, 0, 5),
                        wall(3680, 5275, 1, 0, 5),
                        wall(3682, 5282, 0, 1, 5),
                        wall(3682, 5278, 1, 0, 5),
                    ),
                mirrorSets =
                    listOf(
                        listOf(
                            mirror(3673, 5280, 1),
                            mirror(3675, 5273, 1),
                            mirror(3684, 5277, 2),
                            mirror(3687, 5281, 2),
                        ),
                        listOf(
                            mirror(3673, 5286, 1),
                            mirror(3674, 5273, 0),
                            mirror(3684, 5273, 3),
                            mirror(3685, 5285, 2),
                        ),
                        listOf(
                            mirror(3673, 5280, 0),
                            mirror(3679, 5272, 3),
                            mirror(3684, 5287, 2),
                            mirror(3688, 5276, 3),
                        ),
                        listOf(
                            mirror(3674, 5276, 0),
                            mirror(3685, 5286, 2),
                            mirror(3687, 5281, 2),
                            mirror(3687, 5283, 0),
                        ),
                    ),
            ),
            HetLayout(
                breakable =
                    listOf(
                        wall(3675, 5276, 1, 0, 5),
                        wall(3679, 5282, 0, 1, 5),
                        wall(3683, 5274, 1, 0, 5),
                        wall(3686, 5278, 0, 1, 5),
                    ),
                others =
                    listOf(
                        wall(3671, 5281, 1, 0, 5),
                        wall(3682, 5275, 0, 1, 4),
                        wall(3682, 5283, 1, 0, 5),
                        wall(3675, 5283, 0, 1, 5),
                        wall(3682, 5284, 0, 1, 5),
                    ),
                mirrorSets =
                    listOf(
                        listOf(
                            mirror(3674, 5280, 1),
                            mirror(3677, 5289, 1),
                            mirror(3680, 5277, 2),
                            mirror(3684, 5289, 2),
                        ),
                        listOf(
                            mirror(3675, 5273, 0),
                            mirror(3684, 5276, 1),
                            mirror(3688, 5276, 3),
                            mirror(3688, 5286, 2),
                        ),
                        listOf(
                            mirror(3673, 5277, 0),
                            mirror(3677, 5282, 1),
                            mirror(3683, 5272, 3),
                            mirror(3689, 5280, 3),
                        ),
                        listOf(
                            mirror(3677, 5289, 1),
                            mirror(3680, 5272, 1),
                            mirror(3680, 5277, 2),
                            mirror(3687, 5285, 2),
                        ),
                    ),
            ),
            HetLayout(
                breakable = listOf(wall(3680, 5282, 1, 0, 6), wall(3685, 5286, 1, 0, 4)),
                others =
                    listOf(
                        wall(3674, 5281, 0, 1, 5),
                        wall(3687, 5279, 0, 1, 5),
                        wall(3681, 5284, 0, 1, 4),
                        wall(3676, 5285, 1, 0, 5),
                        wall(3683, 5284, 0, 1, 4),
                        wall(3682, 5272, 0, 1, 4),
                        wall(3678, 5278, 1, 0, 10),
                    ),
                mirrorSets =
                    listOf(
                        listOf(
                            mirror(3673, 5277, 0),
                            mirror(3686, 5279, 3),
                            mirror(3688, 5282, 1),
                            mirror(3689, 5284, 2),
                        ),
                        listOf(
                            mirror(3674, 5277, 0),
                            mirror(3675, 5288, 1),
                            mirror(3677, 5276, 0),
                            mirror(3689, 5285, 2),
                        ),
                        listOf(
                            mirror(3673, 5280, 1),
                            mirror(3676, 5275, 3),
                            mirror(3682, 5283, 1),
                            mirror(3682, 5289, 2),
                        ),
                        listOf(
                            mirror(3672, 5280, 1),
                            mirror(3675, 5276, 3),
                            mirror(3675, 5283, 1),
                            mirror(3689, 5277, 3),
                        ),
                    ),
            ),
        )

    /**
     * Of 94 rises, how many of a layout's other walls could be mined: 48 none, 42 one, 4 two
     * (TSPS). [roll] is 0 until 93.
     */
    fun extraBreakable(roll: Int): Int =
        when {
            roll < 48 -> 0
            roll < 90 -> 1
            else -> 2
        }

    /**
     * The pieces of [layout] with fixed mirror set [mirrorSet], the [extra] other walls breakable
     * too. A wall's ends face outwards; [innerTurn] picks either turn for each tile between.
     */
    fun tiles(
        layout: HetLayout,
        mirrorSet: Int,
        extra: Set<Int>,
        innerTurn: () -> Boolean = { false },
    ): List<HetTile> {
        val tiles = ArrayList<HetTile>()
        fun place(wall: HetWall, breakable: Boolean) {
            val first = if (wall.dx != 0) 2 else 1
            val last = if (wall.dx != 0) 0 else 3
            for (i in 0 until wall.length) {
                val end = i == 0 || i == wall.length - 1
                val piece =
                    when {
                        breakable && end -> HetPiece.BreakEnd
                        breakable -> HetPiece.BreakInner
                        end -> HetPiece.SolidEnd
                        else -> HetPiece.SolidInner
                    }
                val angle =
                    when {
                        i == 0 -> first
                        i == wall.length - 1 -> last
                        innerTurn() -> last
                        else -> first
                    }
                tiles += HetTile(piece, 10, angle, wall.x + wall.dx * i, wall.z + wall.dz * i)
            }
        }
        for (wall in layout.breakable) place(wall, true)
        layout.others.forEachIndexed { index, wall -> place(wall, index in extra) }
        for (m in layout.mirrorSets[mirrorSet]) {
            tiles += HetTile(HetPiece.MirrorFixed, 11, m.angle, m.x, m.z)
        }
        for (m in looseMirrors) tiles += HetTile(HetPiece.MirrorMovable, 11, m.angle, m.x, m.z)
        // A later piece on the same tile wins (one fixed set shares a tile with a loose mirror).
        return tiles.associateBy { it.x to it.z }.values.toList()
    }

    /** Every tile any layout can stand on (for clearing and tests). */
    val allTiles: Set<Pair<Int, Int>> by lazy {
        layouts
            .flatMap { layout ->
                layout.mirrorSets.indices.flatMap { set ->
                    tiles(layout, set, layout.others.indices.toSet()).map { it.x to it.z }
                }
            }
            .toSet()
    }
}
