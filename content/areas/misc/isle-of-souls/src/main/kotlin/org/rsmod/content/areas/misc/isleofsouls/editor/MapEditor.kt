package org.rsmod.content.areas.misc.isleofsouls.editor

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.io.IOException
import org.rsmod.api.player.output.mes
import org.rsmod.api.registry.region.RegionRegistry
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.loc.LocLayerConstants

/**
 * Places, turns, moves and removes locs while the game runs, and keeps the result in [MapEditsFile]
 * so it comes back after a restart. Every change shows straight away (it goes through
 * [LocRepository]) and is saved at once; each player has their own selection and undo list, the
 * edits themselves are shared.
 *
 * A change is a set of locs taken away and a set put down. Taking away a loc the editor put down
 * forgets it; taking away any other loc (from the map, or placed by another script) records it as
 * removed. Putting down a loc the editor had removed forgets the removal. So moving a loc back to
 * where it started leaves nothing in the file, and an undo is the same change the other way round.
 */
/**
 * Told about every change the map editor makes (and the saved edits put back at startup), so a
 * script that draws locs round other locs can follow them: the farm redraws its dirt and border
 * stones when a patch moves. Returns lines to tell the player who made the change.
 */
fun interface MapEditListener {
    fun mapEdited(dels: List<LocInfo>, adds: List<LocInfo>): List<String>
}

@Singleton
class MapEditor
@Inject
constructor(private val locRepo: LocRepository, private val locTypes: LocTypeList) {
    private val logger = InlineLogger()

    private val added = mutableListOf<LocInfo>()
    private val removed = mutableListOf<LocInfo>()
    private val selections = HashMap<String, LocInfo>()
    private val undoLists = HashMap<String, ArrayDeque<Change>>()
    private val nearbyLists = HashMap<String, List<LocInfo>>()
    private val listeners = mutableListOf<MapEditListener>()

    /** Set once the saved edits have been put on the map, so a reload never applies them twice. */
    var applied: Boolean = false
        private set

    private data class Change(val dels: List<LocInfo>, val adds: List<LocInfo>) {
        fun reversed(): Change = Change(adds, dels)
    }

    fun edits(): MapEdits = MapEdits(added.toList(), removed.toList())

    fun selection(player: Player): LocInfo? = selections[player.key]

    fun addListener(listener: MapEditListener) {
        if (listener !in listeners) {
            listeners += listener
        }
    }

    /** Whether the editor put [loc] down, so other scripts can leave it alone. */
    fun isPlacedByEditor(loc: LocInfo): Boolean = loc in added

    /**
     * Puts [edits] on the map: the removed locs are taken away first, then the added ones are
     * placed. Runs once, after the other scripts have placed their own locs.
     *
     * `packCache` bakes most edits into the map files (`MapEditBake`), so a removed loc may already
     * be gone and an added one already there; both are left as they are. Spawning a loc over the
     * same map loc would only send it to players again when they get close.
     */
    fun applySaved(edits: MapEdits = MapEditsFile.load()) {
        applied = true
        added.clear()
        removed.clear()
        var missing = 0
        var baked = 0
        for (loc in edits.removed) {
            if (isLive(loc)) {
                locRepo.del(loc, Int.MAX_VALUE)
            } else {
                missing++
                logger.debug { "Map editor: removed loc is not on the map (baked?): $loc" }
            }
            removed += loc
        }
        for (loc in edits.added) {
            if (isLive(loc)) {
                baked++
            } else if (!locRepo.add(loc, Int.MAX_VALUE)) {
                logger.warn { "Map editor: could not place $loc" }
            }
            added += loc
        }
        for (line in notify(Change(edits.removed, edits.added))) {
            logger.info { "Map editor: $line" }
        }
        logger.info {
            "Map editor: placed ${edits.added.size} and removed ${edits.removed.size} locs " +
                "($baked placed and $missing removed were already so in the map files) from " +
                "${MapEditsFile.path}"
        }
    }

    fun select(player: Player, loc: LocInfo) {
        if (RegionRegistry.inWorkingArea(loc.coords)) {
            player.mes("That loc is in an instance; the map editor only edits the main map.")
            return
        }
        selections[player.key] = loc
        player.mes("Selected ${describe(loc)}.")
    }

    /** The locs on and next to [player]'s tile, nearest first, numbered for [selectNearby]. */
    fun listNearby(player: Player): List<LocInfo> {
        val centre = player.coords
        val locs =
            (-1..1)
                .flatMap { dx -> (-1..1).map { dz -> centre.translate(dx, dz) } }
                .flatMap { locRepo.findAll(it).toList() }
                .sortedBy { it.coords.chebyshevDistance(centre) }
        nearbyLists[player.key] = locs
        if (locs.isEmpty()) {
            player.mes("There are no locs on or next to your tile.")
        }
        locs.forEachIndexed { index, loc -> player.mes("${index + 1}: ${describe(loc)}") }
        return locs
    }

    fun selectNearby(player: Player, number: Int) {
        val loc = nearbyLists[player.key]?.getOrNull(number - 1)
        if (loc == null) {
            player.mes("Use ::sel first, then ::sel and a number from its list.")
            return
        }
        select(player, loc)
    }

    /** Puts a new [id] loc on [coords] and selects it. */
    fun place(player: Player, id: Int, coords: CoordGrid, shape: Int?, angle: Int) {
        val type = locTypes[id]
        if (type == null) {
            player.mes("There is no loc with id $id.")
            return
        }
        val shapeId = shape ?: defaultShape(type.shapes)
        if (LocShape.entries.none { it.id == shapeId }) {
            player.mes("$shapeId is not a loc shape (0-22).")
            return
        }
        change(player, null, loc(id, coords, shapeId, angle and 3), "Placed")
    }

    /** Turns the selection [quarterTurns] times clockwise (west, north, east, south). */
    fun rotate(player: Player, quarterTurns: Int = 1) {
        val from = current(player) ?: return
        val angle = from.angle.turn(quarterTurns)
        change(player, from, loc(from.id, from.coords, from.shapeId, angle.id), "Turned")
    }

    /** Moves the selection so its south-west tile is [coords]. */
    fun moveTo(player: Player, coords: CoordGrid) {
        val from = current(player) ?: return
        change(player, from, loc(from.id, coords, from.shapeId, from.angleId), "Moved")
    }

    fun nudge(player: Player, dx: Int, dz: Int, dLevel: Int) {
        val from = current(player) ?: return
        val coords = from.coords.translate(dx, dz, dLevel)
        if (coords.level !in 0..3) {
            player.mes("Levels go from 0 to 3.")
            return
        }
        change(player, from, loc(from.id, coords, from.shapeId, from.angleId), "Moved")
    }

    fun setShape(player: Player, shape: Int) {
        val from = current(player) ?: return
        if (LocShape.entries.none { it.id == shape }) {
            player.mes("$shape is not a loc shape (0-22).")
            return
        }
        change(player, from, loc(from.id, from.coords, shape, from.angleId), "Changed")
    }

    /** Puts a copy of the selection on [coords] and selects the copy. */
    fun clone(player: Player, coords: CoordGrid) {
        val from = current(player) ?: return
        change(player, null, loc(from.id, coords, from.shapeId, from.angleId), "Copied")
    }

    fun delete(player: Player) {
        val from = current(player) ?: return
        change(player, from, null, "Removed")
    }

    fun undo(player: Player) {
        val list = undoLists[player.key]
        val last = list?.lastOrNull()
        if (last == null) {
            player.mes("There is nothing to undo.")
            return
        }
        // Someone may have edited the same locs since; only undo what is still as it was left.
        if (!last.adds.all(::isLive)) {
            list.removeLast()
            player.mes("That change was edited again since, so it cannot be undone.")
            return
        }
        list.removeLast()
        val notes = perform(last.reversed())
        val restored = last.dels.firstOrNull()
        if (restored != null) {
            selections[player.key] = restored
        } else {
            selections.remove(player.key)
        }
        save(player)
        player.mes("Undone. ${restored?.let { "Selected ${describe(it)}." } ?: ""}".trim())
        notes.forEach(player::mes)
    }

    fun summary(player: Player) {
        player.mes(
            "Map edits: ${added.size} placed, ${removed.size} removed. " +
                "Saved to ${MapEditsFile.path}."
        )
        selection(player)?.let { player.mes("Selected ${describe(it)}.") }
    }

    /** The id of the loc whose debug name is [name] (`-` may stand for `_`). */
    fun locIdOf(name: String): Int? {
        val wanted = name.replace("-", "_")
        return locTypes.values.firstOrNull { it.internalName == wanted }?.id
    }

    fun describe(loc: LocInfo): String {
        val name = locTypes[loc.id]?.internalName ?: "loc"
        val coords = loc.coords
        return "$name (${loc.id}) at ${coords.x},${coords.z},${coords.level}, " +
            "shape ${loc.shapeId} (${loc.shape}), facing ${loc.angle.name.lowercase()}"
    }

    private fun current(player: Player): LocInfo? {
        val loc = selections[player.key]
        if (loc == null) {
            player.mes("Select a loc first: use the wand on it, or ::sel.")
            return null
        }
        if (!isLive(loc)) {
            selections.remove(player.key)
            player.mes("The selected loc is not there any more; select it again.")
            return null
        }
        return loc
    }

    private fun change(player: Player, from: LocInfo?, to: LocInfo?, verb: String) {
        if (to != null && RegionRegistry.inWorkingArea(to.coords)) {
            player.mes("That tile is in an instance; the map editor only edits the main map.")
            return
        }
        if (to != null && to == from) {
            player.mes("Nothing changed.")
            return
        }
        // A tile holds one loc per layer: whatever is already in the way is taken away too, so an
        // undo brings it back.
        val displaced =
            to?.let { target ->
                locRepo.findAll(target.coords).filter { it.layer == target.layer && it != from }
            }
        val dels = listOfNotNull(from) + displaced.orEmpty()
        val change = Change(dels, listOfNotNull(to))
        val notes = perform(change)
        val list = undoLists.getOrPut(player.key) { ArrayDeque() }
        list.addLast(change)
        while (list.size > UNDO_LIMIT) {
            list.removeFirst()
        }
        if (to != null) {
            selections[player.key] = to
        } else {
            selections.remove(player.key)
        }
        save(player)
        val shown = to ?: from
        player.mes("$verb ${shown?.let(::describe)}.")
        for (loc in displaced.orEmpty()) {
            player.mes("Also removed ${describe(loc)} (it was in the way; ::undo brings it back).")
        }
        notes.forEach(player::mes)
    }

    /** Makes [change] on the map and in the edit lists; returns what the listeners had to say. */
    private fun perform(change: Change): List<String> {
        for (loc in change.dels) {
            locRepo.del(loc, Int.MAX_VALUE)
            if (!added.remove(loc)) {
                removed += loc
            }
        }
        for (loc in change.adds) {
            locRepo.add(loc, Int.MAX_VALUE)
            if (!removed.remove(loc)) {
                added += loc
            }
        }
        return notify(change)
    }

    private fun notify(change: Change): List<String> =
        listeners.flatMap { it.mapEdited(change.dels, change.adds) }

    private fun save(player: Player) {
        try {
            MapEditsFile.save(edits(), names = { locTypes[it]?.internalName })
        } catch (e: IOException) {
            logger.error(e) { "Map editor: could not save ${MapEditsFile.path}" }
            player.mes("Could not save the map edits: ${e.message}")
        }
    }

    private fun isLive(loc: LocInfo): Boolean = locRepo.findAll(loc.coords).any { it == loc }

    private val Player.key: String
        get() = username

    companion object {
        private const val UNDO_LIMIT = 100

        fun loc(id: Int, coords: CoordGrid, shape: Int, angle: Int): LocInfo =
            LocInfo(LocLayerConstants.of(shape), coords, LocEntity(id, shape, angle))

        /** A loc type's own shape when it has exactly one model shape, else a centrepiece. */
        fun defaultShape(shapes: ByteArray): Int {
            val centrepiece = LocShape.CentrepieceStraight.id
            if (shapes.isEmpty() || shapes.any { it.toInt() == centrepiece }) {
                return centrepiece
            }
            return shapes.first().toInt()
        }

        fun angleOf(arg: String): Int? =
            arg.toIntOrNull()?.let { it and 3 }
                ?: LocAngle.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }?.id
    }
}
