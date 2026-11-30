package org.rsmod.content.areas.misc.isleofsouls.farm

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.content.areas.misc.isleofsouls.editor.MapEditListener
import org.rsmod.content.areas.misc.isleofsouls.editor.MapEditor
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.CoordGrid

/**
 * Where the farm's pieces stand right now, and the dirt and border stones drawn round them. It
 * starts as [IsleFarm.pieces] plus the fountain; when the map editor moves, turns, removes or
 * copies a piece, the pieces follow and the dressing is drawn again round the new layout. The
 * editor's saved edits are put back after the farm is placed at startup, so a moved patch gets its
 * dirt and borders again after a restart too.
 *
 * Drawing clears the grass and flowers on the ground under every piece and round every patch, and
 * any map scenery under a piece. What it clears is remembered by tile and put back when the tile is
 * no longer needed, so the old spot of a moved patch turns back into grass.
 */
@Singleton
class IsleFarmLayout
@Inject
constructor(
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val editor: MapEditor,
) : MapEditListener {
    /** The farm's pieces where they stand now, fountain included. */
    var pieces: List<IsleFarm.Piece> = IsleFarm.pieces + IsleFarm.fountainPiece
        private set

    private val dressing = mutableListOf<LocInfo>()
    private val cleared = HashMap<CoordGrid, MutableList<LocInfo>>()

    /** Each farm loc type, with the size and border its pieces have. */
    private val templates: Map<Int, IsleFarm.Piece> by lazy {
        (IsleFarm.pieces + IsleFarm.fountainPiece).associateBy { it.type.id }
    }

    /** The farm's own locs, which clearing always leaves alone. */
    private val farmLocIds: Set<Int> by lazy {
        val dressing = IsleFarmLocs
        templates.keys +
            listOf(dressing.dirt, dressing.border, dressing.border_corner, dressing.shadow).map {
                it.id
            }
    }

    /** Back to the layout written in [IsleFarm], with nothing drawn yet (the farm's startup). */
    fun reset() {
        pieces = IsleFarm.pieces + IsleFarm.fountainPiece
        dressing.clear()
        cleared.clear()
        editor.addListener(this)
    }

    /**
     * Takes away the old dressing, clears the ground for the current [pieces] (and puts back what
     * was cleared on tiles they have left), then lays dirt on every patch tile and border stones
     * round every patch.
     */
    fun dress() {
        for (loc in dressing) {
            locRepo.del(loc, Int.MAX_VALUE)
        }
        dressing.clear()

        val patchTiles = IsleFarm.patchTilesOf(pieces)
        val pieceTiles = pieces.flatMap { it.tiles }.toSet()
        val groundTiles = pieceTiles + PatchBorders.ring(patchTiles).keys
        val left = cleared.keys.filter { it !in groundTiles }
        for (tile in left) {
            for (loc in cleared.remove(tile).orEmpty()) {
                locRepo.add(loc, Int.MAX_VALUE)
            }
        }
        for (tile in groundTiles) {
            clear(tile, scenery = tile in pieceTiles)
        }

        for (decor in IsleFarm.decorationsOf(patchTiles)) {
            val loc =
                locRepo.add(
                    decor.coords,
                    locTypes[decor.type],
                    Int.MAX_VALUE,
                    decor.angle,
                    decor.shape,
                )
            dressing += loc
        }
    }

    /** Tiles between two patches too close for a border stone each. */
    fun crowdedTiles(): List<CoordGrid> = PatchBorders.crowded(IsleFarm.patchTilesOf(pieces))

    override fun mapEdited(dels: List<LocInfo>, adds: List<LocInfo>): List<String> {
        val next = pieces.toMutableList()
        var touched = false
        for (loc in dels) {
            val index =
                next.indexOfFirst {
                    it.type.id == loc.id && it.coords == loc.coords && it.angle == loc.angle
                }
            if (index >= 0) {
                next.removeAt(index)
                touched = true
            }
        }
        for (loc in adds) {
            val template = templates[loc.id] ?: continue
            next += template.copy(coords = loc.coords, angle = loc.angle)
            touched = true
        }
        if (!touched) {
            return emptyList()
        }
        pieces = next
        dress()
        val crowded = crowdedTiles()
        if (crowded.isEmpty()) {
            return listOf("Farm: dirt and border stones redrawn.")
        }
        val tiles = crowded.take(4).joinToString(", ") { "${it.x},${it.z}" }
        return listOf(
            "Farm: dirt and border stones redrawn, but two patches are too close: no stone fits " +
                "on $tiles${if (crowded.size > 4) " (and ${crowded.size - 4} more)" else ""}. " +
                "Keep patches two tiles apart."
        )
    }

    /**
     * Takes away the ground decor on [tile] (and, with [scenery], a tree or other centrepiece
     * standing there), remembering it so it can be put back. The farm's own locs and anything the
     * map editor put down stay.
     */
    private fun clear(tile: CoordGrid, scenery: Boolean) {
        val doomed =
            locRepo
                .findAll(tile)
                .filter { it.id !in farmLocIds && !editor.isPlacedByEditor(it) }
                .filter { it.shape == LocShape.GroundDecor || (scenery && it.shape in SCENERY) }
                .toList()
        for (loc in doomed) {
            locRepo.del(loc, Int.MAX_VALUE)
            cleared.getOrPut(tile) { mutableListOf() } += loc
        }
    }

    private companion object {
        val SCENERY = setOf(LocShape.CentrepieceStraight, LocShape.CentrepieceDiagonal)
    }
}
