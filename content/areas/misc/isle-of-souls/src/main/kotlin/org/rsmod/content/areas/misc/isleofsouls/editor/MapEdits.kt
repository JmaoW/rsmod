package org.rsmod.content.areas.misc.isleofsouls.editor

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.node.ObjectNode
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.exists
import kotlin.io.path.readText
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.loc.LocLayerConstants

/**
 * The map editor's changes to the world: locs it [added] and locs it [removed] (from the map, or
 * ones another script placed). A moved or turned loc is one of each. The lists are applied once,
 * after every script has placed its own locs, each time the server starts.
 */
data class MapEdits(
    val added: List<LocInfo> = emptyList(),
    val removed: List<LocInfo> = emptyList(),
)

/**
 * Reads and writes [MapEdits] as JSON. The file lives in the repo (not `.data`) so the edits can be
 * committed with the code; the server runs from the repo root, so [path] is relative to it.
 */
object MapEditsFile {
    /** Where the edits are read from and saved to. Tests point this at a temporary file. */
    @Volatile var path: Path = Path.of("content/areas/misc/isle-of-souls/map-edits.json")

    private val mapper = ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)

    fun load(path: Path = this.path): MapEdits {
        if (!path.exists()) {
            return MapEdits()
        }
        val root = mapper.readTree(path.readText())
        return MapEdits(added = root.locs("added"), removed = root.locs("removed"))
    }

    /** Writes [edits], with each loc's debug name beside its id so the file can be read. */
    fun save(edits: MapEdits, names: (Int) -> String?, path: Path = this.path) {
        val root = mapper.createObjectNode()
        root.put(
            "about",
            "Isle of Souls map editor changes (::editor in game). Removed locs are taken away " +
                "first, then added ones are placed, every time the server starts.",
        )
        root.putArray("removed").apply { edits.removed.forEach { add(it.toNode(names)) } }
        root.putArray("added").apply { edits.added.forEach { add(it.toNode(names)) } }
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        // Written beside the real file and moved over it, so a crash never leaves half a file.
        val temp = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(temp, mapper.writeValueAsString(root) + "\n")
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun JsonNode.locs(field: String): List<LocInfo> =
        get(field)?.map { node ->
            val coords =
                CoordGrid(node["x"].asInt(), node["z"].asInt(), node.path("level").asInt(0))
            val shape = node["shape"].asInt()
            LocInfo(
                LocLayerConstants.of(shape),
                coords,
                LocEntity(node["id"].asInt(), shape, node["angle"].asInt()),
            )
        } ?: emptyList()

    private fun LocInfo.toNode(names: (Int) -> String?): ObjectNode =
        mapper.createObjectNode().apply {
            names(id)?.let { put("loc", it) }
            put("id", id)
            put("x", coords.x)
            put("z", coords.z)
            put("level", coords.level)
            put("shape", shapeId)
            put("angle", angleId)
        }
}
