package org.rsmod.api.cache.enricher.map.loc

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import org.openrs2.cache.Cache
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.xtea.XteaMap
import org.rsmod.map.CoordGrid
import org.rsmod.map.square.MapSquareKey

/**
 * Writes the Isle of Souls map editor's saved changes (`map-edits.json`) into the map files, so a
 * placed loc is drawn from as far away as the trees round it instead of appearing when the player
 * gets close, and a removed map loc is not drawn from afar and then taken away.
 *
 * The server still applies the same file at startup; it skips a placement the map already holds and
 * a removal that is already gone, so the file works the same before and after a cache pack.
 *
 * Left to the server (not baked):
 * - removals of locs that are not in the map files: those were placed by a script (the farm's
 *   patches, compost bin and fountain), so the map has nothing to take out;
 * - placements of the same loc types as those, since they are that script's locs moved and the
 *   script keeps track of them at runtime;
 * - anything in a map square the xtea keys do not cover.
 */
public object MapEditBake {
    /** Where the map editor keeps its changes, relative to the repo root the packer runs from. */
    public val DEFAULT_PATH: Path = Path.of("content/areas/misc/isle-of-souls/map-edits.json")

    public data class Plan(val adds: List<MapLocSpawn>, val removals: List<MapLocSpawn>) {
        public val isEmpty: Boolean
            get() = adds.isEmpty() && removals.isEmpty()
    }

    /**
     * Works out what to bake into [cache], which must still hold the unedited map files (it is read
     * to tell map locs from script-placed ones).
     */
    public fun plan(cache: Cache, xteaMap: XteaMap, path: Path = DEFAULT_PATH): Plan {
        if (!path.exists()) {
            return Plan(emptyList(), emptyList())
        }
        val root = ObjectMapper().readTree(path.readText())
        val removed = root.locs("removed").filter { xteaMap[it.square] != null }
        val added = root.locs("added").filter { xteaMap[it.square] != null }
        val (mapLocs, scriptLocs) =
            removed.partition { MapLocEnricher.contains(cache, it, xteaMap) }
        val scriptTypes = scriptLocs.map { it.id }.toSet()
        return Plan(adds = added.filter { it.id !in scriptTypes }, removals = mapLocs)
    }

    private val MapLocSpawn.square: MapSquareKey
        get() = MapSquareKey.from(coords)

    private fun JsonNode.locs(field: String): List<MapLocSpawn> =
        get(field)?.map { node ->
            MapLocSpawn(
                id = node["id"].asInt(),
                coords =
                    CoordGrid(node["x"].asInt(), node["z"].asInt(), node.path("level").asInt()),
                shape = LocShape[node["shape"].asInt()],
                angle = LocAngle[node["angle"].asInt()],
            )
        } ?: emptyList()
}
