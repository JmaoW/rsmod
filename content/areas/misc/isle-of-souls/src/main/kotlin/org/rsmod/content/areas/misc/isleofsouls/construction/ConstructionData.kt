package org.rsmod.content.areas.misc.isleofsouls.construction

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * The Construction tables, read from `construction_data.json`, which
 * `tools/construction/build_data.py` makes from the tsps captures and the rev 233 cache (dbtables
 * 110 `furniture`, 111 `poh_room` and 112 `poh_hotspot`, and the template map squares).
 *
 * See `docs/isle_of_souls_construction_plan.md`.
 */
class ConstructionData
private constructor(
    val styles: List<HouseStyle>,
    val rooms: List<RoomType>,
    val hotspots: Map<String, Hotspot>,
    val furniture: Map<String, Furniture>,
    /** The filler chunk of an empty ground floor slot (grass). */
    val groundFiller: TemplateChunk,
    /** The filler chunk of an empty basement slot (rock). */
    val basementFiller: TemplateChunk,
    /** The blank chunk upstairs, where every tile blocks. */
    val blankFiller: TemplateChunk,
    /**
     * `poh_dynamic_window`: a room's window that turns into wall where an indoor room is next to
     * it.
     */
    val dynamicWindow: Int,
    /** `poh_preview_wall`: a doorway of a room that is being placed. */
    val previewWall: Int,
    /** Every door hotspot loc: a room is built or removed through these. */
    val roomDoorHotspots: Set<Int>,
) {
    val roomsByKey: Map<String, RoomType> = rooms.associateBy { it.key }
    val roomsById: Map<Int, RoomType> = rooms.associateBy { it.id }

    /** Per room type, each hotspot loc id to its hotspot and which of the hotspot's locs it is. */
    private val roomHotspotLocs: Map<String, Map<Int, HotspotPlacementKind>> =
        rooms.associate { room ->
            val map = hashMapOf<Int, HotspotPlacementKind>()
            for (key in room.hotspots) {
                val hotspot = hotspots[key] ?: continue
                hotspot.locs.forEachIndexed { variant, loc ->
                    map.putIfAbsent(loc, HotspotPlacementKind(hotspot, variant))
                }
            }
            room.key to map
        }

    /** Every loc a furniture hotspot of any room is drawn with. */
    val allHotspotLocs: Set<Int> = hotspots.values.flatMap { it.locs }.toSet()

    /** Every loc a piece of furniture is drawn with. */
    val allFurnitureLocs: Set<Int> = furniture.values.flatMap { it.locs }.filter { it >= 0 }.toSet()

    /** The furniture whose loc [loc] is, by loc id (a loc may belong to several pieces). */
    private val furnitureByLoc: Map<Int, List<Furniture>> =
        furniture.values
            .flatMap { piece -> piece.locs.filter { it >= 0 }.map { it to piece } }
            .groupBy({ it.first }, { it.second })

    fun hotspotIn(room: RoomType, loc: Int): HotspotPlacementKind? =
        roomHotspotLocs[room.key]?.get(loc)

    fun furnitureWithLoc(loc: Int): List<Furniture> = furnitureByLoc[loc].orEmpty()

    fun style(index: Int): HouseStyle = styles.firstOrNull { it.index == index } ?: styles.first()

    /** What [hotspot] offers in its build menu, in the menu's order. */
    fun offers(hotspot: Hotspot): List<Furniture> = hotspot.offers.mapNotNull { furniture[it] }

    /** Every door hotspot loc of [style] and of the rooms. */
    fun isDoorHotspot(loc: Int, style: HouseStyle): Boolean =
        loc in roomDoorHotspots || loc in style.doorHotspots

    companion object {
        const val RESOURCE = "construction_data.json"

        fun load(): ConstructionData {
            val stream =
                checkNotNull(ConstructionData::class.java.getResourceAsStream(RESOURCE)) {
                    "Missing construction resource $RESOURCE"
                }
            val root = stream.use { ObjectMapper().readTree(it) }
            return parse(root)
        }

        private fun parse(root: JsonNode): ConstructionData {
            val chunks = root["templateChunks"]
            fun chunk(name: String) =
                TemplateChunk(chunks[name]["chunkX"].intValue(), chunks[name]["chunkZ"].intValue())
            val styles =
                root["styles"].map { node ->
                    HouseStyle(
                        index = node["index"].intValue(),
                        name = node["name"].textValue(),
                        level = node["level"].intValue(),
                        cost = node["cost"].intValue(),
                        wall = node["wall"].intValue(),
                        window = node["window"].intValue(),
                        doorHotspots = node["doorHotspots"].map { it.intValue() },
                        doors = node["doors"].map { it.intValue() },
                        jingle = node["jingle"]?.intValue() ?: -1,
                        available = node["available"].booleanValue(),
                    )
                }
            val rooms =
                root["rooms"].map { node ->
                    RoomType(
                        key = node["key"].textValue(),
                        id = node["id"].intValue(),
                        row = node["row"]?.intValue() ?: 0,
                        name = node["name"].textValue(),
                        chunk = TemplateChunk(node["chunkX"].intValue(), node["chunkZ"].intValue()),
                        level = node["level"].intValue(),
                        cost = node["cost"].intValue(),
                        outdoors = node["outdoors"].booleanValue(),
                        basement = node["basement"].booleanValue(),
                        hotspots = node["hotspots"].map { it.textValue() },
                    )
                }
            val hotspots =
                root["hotspots"]
                    .map { node ->
                        Hotspot(
                            key = node["key"].textValue(),
                            locs = node["locs"].map { it.intValue() },
                            offers = node["offers"].map { it.textValue() },
                        )
                    }
                    .associateBy { it.key }
            val furniture =
                root["furniture"]
                    .map { node ->
                        Furniture(
                            key = node["key"].textValue(),
                            row = node["row"].intValue(),
                            name = node["name"].textValue(),
                            level = node["level"].intValue(),
                            xp = node["xp"].doubleValue(),
                            anim = node["anim"].intValue(),
                            locs = node["locs"].map { if (it.isNull) -1 else it.intValue() },
                            menuObj = node["menuObj"]?.intValue() ?: -1,
                            materials =
                                node["materials"].map {
                                    Material(it["obj"].intValue(), it["count"].intValue())
                                },
                            nails = node["nails"]?.intValue() ?: 0,
                            otherLevels =
                                node["otherLevels"]?.map {
                                    OtherLevel(it["stat"].intValue(), it["level"].intValue())
                                } ?: emptyList(),
                            hidden = node["hidden"]?.booleanValue() ?: false,
                            upgradeFrom = node["upgradeFrom"]?.textValue(),
                            savesAs = node["savesAs"]?.textValue(),
                            tool = node["tool"]?.textValue(),
                            secondSkillXp = node["secondSkillExperience"]?.doubleValue() ?: 0.0,
                            farmingXp = node["farmingExperience"]?.doubleValue() ?: 0.0,
                            silent = node["silent"]?.booleanValue() ?: false,
                        )
                    }
                    .associateBy { it.key }
            return ConstructionData(
                styles = styles,
                rooms = rooms,
                hotspots = hotspots,
                furniture = furniture,
                groundFiller = chunk("groundFloor"),
                basementFiller = chunk("basementFloor"),
                blankFiller = chunk("blank"),
                dynamicWindow = root["dynamicWindow"].intValue(),
                previewWall = root["previewWall"].intValue(),
                roomDoorHotspots = root["roomDoorHotspots"].map { it.intValue() }.toSet(),
            )
        }
    }
}

/** A template chunk (zone) for style 0. Other styles move it, see [HouseStyle.sourceZone]. */
data class TemplateChunk(val chunkX: Int, val chunkZ: Int)

/**
 * A house style. Style `index` draws its rooms from map level `index % 4`, 8 chunks further east
 * for every 4 styles. Styles whose map squares or locs the rev 233 cache lacks are not [available].
 */
data class HouseStyle(
    val index: Int,
    val name: String,
    val level: Int,
    val cost: Int,
    val wall: Int,
    val window: Int,
    /** The style's own door hotspots: left and right leaf of a doorway. */
    val doorHotspots: List<Int>,
    /** Closed left, closed right, open left, open right. */
    val doors: List<Int>,
    val jingle: Int,
    val available: Boolean,
) {
    val sourceLevel: Int
        get() = index % 4

    val chunkOffsetX: Int
        get() = (index / 4) * 8
}

data class RoomType(
    val key: String,
    /** The room's id in the room list (interface 212) and in the cache. */
    val id: Int,
    /** Its row of the cache's room table, which the house viewer draws from. */
    val row: Int,
    val name: String,
    val chunk: TemplateChunk,
    val level: Int,
    val cost: Int,
    val outdoors: Boolean,
    val basement: Boolean,
    val hotspots: List<String>,
)

data class Hotspot(val key: String, val locs: List<Int>, val offers: List<String>)

/** Which [hotspot] a template loc is, and which of its [Hotspot.locs] ([variant]). */
data class HotspotPlacementKind(val hotspot: Hotspot, val variant: Int)

data class Material(val obj: Int, val count: Int)

data class OtherLevel(val stat: Int, val level: Int)

data class Furniture(
    val key: String,
    val row: Int,
    val name: String,
    val level: Int,
    val xp: Double,
    val anim: Int,
    /** The loc drawn for each variant of the hotspot it stands on; `-1` draws nothing there. */
    val locs: List<Int>,
    val menuObj: Int,
    val materials: List<Material>,
    val nails: Int,
    val otherLevels: List<OtherLevel>,
    /** Left out of build menus: only reached by upgrading [upgradeFrom]. */
    val hidden: Boolean,
    /** The piece that has to stand on the hotspot already, and is used up. */
    val upgradeFrom: String?,
    /** Saved as this piece instead (a display's next wood). */
    val savesAs: String?,
    val tool: String?,
    val secondSkillXp: Double,
    val farmingXp: Double,
    /** Built without the hammer sound. */
    val silent: Boolean,
) {
    /** The loc this piece draws for [variant] of its hotspot, or `-1` for none. */
    fun locFor(variant: Int): Int = locs.getOrNull(variant) ?: locs.firstOrNull { it >= 0 } ?: -1
}
