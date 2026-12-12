package org.rsmod.content.areas.misc.isleofsouls.construction

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode

/** A room's place in a house: [level] 0 is the basement, 1 the ground floor and 2 upstairs. */
data class RoomPos(val level: Int, val x: Int, val z: Int) {
    val inGrid: Boolean
        get() =
            level in 0 until HouseGrid.LEVELS &&
                x in 0 until HouseGrid.SIZE &&
                z in 0 until HouseGrid.SIZE

    fun offset(dx: Int, dz: Int): RoomPos = RoomPos(level, x + dx, z + dz)

    fun above(): RoomPos = RoomPos(level + 1, x, z)

    fun below(): RoomPos = RoomPos(level - 1, x, z)

    override fun toString(): String = "$level/$x/$z"
}

/**
 * A built room: its type, its turn (quarters clockwise) and the furniture on each of its hotspots,
 * by hotspot key.
 */
class PlacedRoom(val type: String, var rotation: Int, val furniture: MutableMap<String, String>) {
    fun copy(): PlacedRoom = PlacedRoom(type, rotation, LinkedHashMap(furniture))
}

/** A team's house: its style and its rooms. Doors open or closed is a house option. */
class TeamHouse(var style: Int, val rooms: MutableMap<RoomPos, PlacedRoom>) {
    /** `poh_doors_option`: 0 closed, 1 open, 2 none. */
    var doors: Int = 0

    /** Where each portal chamber portal leads: [portalKey] to a teleport place's key. */
    val portals: MutableMap<String, String> = linkedMapOf()

    /** The portal nexus's last destination (its "Teleport" op), a teleport place's key. */
    var nexusLast: String? = null

    /** Bumped on every change, so the live copies know they are out of date. */
    var revision: Int = 0

    fun room(pos: RoomPos): PlacedRoom? = rooms[pos]

    fun roomCount(): Int = rooms.size

    fun portalKey(pos: RoomPos, hotspot: String): String = "$pos/$hotspot"

    fun exitPortals(): Int =
        rooms.values.count { room -> room.furniture.containsValue(EXIT_PORTAL) }

    /**
     * Moves the room at [from] to [to], turned [rotation], with its furniture and where its portals
     * lead. [from] and [to] may be the same slot (the room only turns).
     */
    fun moveRoom(from: RoomPos, to: RoomPos, rotation: Int) {
        val room = rooms.remove(from) ?: return
        rooms[to] = PlacedRoom(room.type, rotation and 3, room.furniture)
        if (from == to) {
            return
        }
        val prefix = "$from/"
        val moved = portals.filterKeys { it.startsWith(prefix) }
        for ((key, place) in moved) {
            portals.remove(key)
            portals["$to/" + key.removePrefix(prefix)] = place
        }
    }

    /** Takes out the room at [pos] and where its portals led. */
    fun removeRoom(pos: RoomPos): PlacedRoom? {
        val room = rooms.remove(pos) ?: return null
        portals.keys.removeAll { it.startsWith("$pos/") }
        return room
    }

    companion object {
        const val EXIT_PORTAL = "EXIT_PORTAL"

        /** A new house: the garden, with its exit portal, in the middle of the grid. */
        fun starter(): TeamHouse {
            val garden =
                PlacedRoom(
                    "GARDEN",
                    rotation = 0,
                    furniture = linkedMapOf("CENTERPIECE" to EXIT_PORTAL),
                )
            return TeamHouse(style = 0, rooms = linkedMapOf(HouseGrid.START to garden))
        }
    }
}

/** Every team's house, as saved in `team-houses.json`. */
class TeamHouseStore(val houses: MutableMap<Int, TeamHouse> = linkedMapOf()) {
    fun toJson(): String {
        val root = mapper.createObjectNode()
        val teams = root.putObject("teams")
        for ((teamId, house) in houses) {
            val node = teams.putObject(teamId.toString())
            node.put("style", house.style)
            node.put("doors", house.doors)
            house.nexusLast?.let { node.put("nexusLast", it) }
            val portals = node.putObject("portals")
            for ((key, place) in house.portals) {
                portals.put(key, place)
            }
            val rooms = node.putArray("rooms")
            for ((pos, room) in house.rooms) {
                val entry = rooms.addObject()
                entry.put("level", pos.level)
                entry.put("x", pos.x)
                entry.put("z", pos.z)
                entry.put("room", room.type)
                entry.put("rotation", room.rotation)
                val furniture = entry.putObject("furniture")
                for ((hotspot, piece) in room.furniture) {
                    furniture.put(hotspot, piece)
                }
            }
        }
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root)
    }

    companion object {
        private val mapper = ObjectMapper()

        fun parse(json: String): TeamHouseStore {
            val root = mapper.readTree(json)
            val store = TeamHouseStore()
            val teams = root["teams"] as? ObjectNode ?: return store
            for ((key, node) in teams.properties()) {
                val rooms = linkedMapOf<RoomPos, PlacedRoom>()
                for (entry in node["rooms"] ?: emptyList()) {
                    val pos =
                        RoomPos(
                            entry["level"].intValue(),
                            entry["x"].intValue(),
                            entry["z"].intValue(),
                        )
                    val furniture = linkedMapOf<String, String>()
                    entry["furniture"]?.properties()?.forEach { (hotspot, piece) ->
                        furniture[hotspot] = piece.textValue()
                    }
                    rooms[pos] =
                        PlacedRoom(
                            entry["room"].textValue(),
                            entry["rotation"].intValue() and 3,
                            furniture,
                        )
                }
                val house = TeamHouse(node["style"]?.intValue() ?: 0, rooms)
                house.doors = node["doors"]?.intValue() ?: 0
                house.nexusLast = node["nexusLast"]?.textValue()
                node["portals"]?.properties()?.forEach { (key, place) ->
                    house.portals[key] = place.textValue()
                }
                store.houses[key.toInt()] = house
            }
            return store
        }
    }
}
