package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import java.text.NumberFormat
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.ClientScripts.chatDefaultRestoreInput
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.Inventory
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.seq.SeqTypeList
import org.rsmod.game.type.stat.StatTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.loc.LocLayerConstants

/** Something built or taken out, for the league tasks and the rest of the isle. */
fun interface ConstructionListener {
    fun onEvent(player: Player, event: ConstructionEvent)
}

sealed class ConstructionEvent {
    data class FurnitureBuilt(val piece: Furniture, val hotspot: String, val room: String) :
        ConstructionEvent()

    data class RoomBuilt(val room: RoomType) : ConstructionEvent()

    data object EnteredHouse : ConstructionEvent()
}

/**
 * Building in a team's house: furniture on hotspots (the build menu, interface 458), rooms through
 * door hotspots (the room list, interface 212, and the turn-and-build menu), taking either out, and
 * stairs that lead to a room above or below.
 *
 * Any teammate builds, with their own level, tools and materials (plan decisions 1, 2 and 10).
 * Refusals use the captured wording from tsps's `docs/construction.md` where it has one.
 */
class HouseBuilding
@Inject
constructor(
    private val houses: TeamHouses,
    private val objTypes: ObjTypeList,
    private val statTypes: StatTypeList,
    private val xpMods: XpModifiers,
    private val locRepo: LocRepository,
    private val seqTypes: SeqTypeList,
) {
    private val data: ConstructionData
        get() = houses.data

    private val listeners = mutableListOf<ConstructionListener>()

    fun addListener(listener: ConstructionListener) {
        listeners += listener
    }

    fun notify(player: Player, event: ConstructionEvent) {
        for (listener in listeners) {
            listener.onEvent(player, event)
        }
    }

    /** Where [player] builds: their own team's house, in building mode. `null` says why not. */
    private fun ProtectedAccess.buildingCopy(coords: CoordGrid): HouseCopy? {
        val copy = houses.copyAt(coords) ?: return null
        if (copy.owner != houses.ownerOf(player)) {
            mes("You can only build in your own team's house.")
            return null
        }
        if (copy.mode != HouseMode.Building) {
            mes("You can only do that in building mode.")
            return null
        }
        return copy
    }

    // ---- Hotspots ----

    /** "Build" on a hotspot: furniture, or a room through a door hotspot. */
    suspend fun ProtectedAccess.build(loc: BoundLocInfo) {
        val copy = buildingCopy(loc.coords) ?: return
        val house = houses.house(copy.owner)
        val pos = copy.slotAt(loc.coords)
        val room = house.room(pos) ?: return
        val type = data.roomsByKey[room.type] ?: return
        if (data.isDoorHotspot(loc.id, houses.styleOf(house))) {
            doorway(copy, pos, loc.coords)
            return
        }
        val kind = data.hotspotIn(type, loc.id)
        if (kind == null) {
            mes("Nothing can be built there on the isle.")
            return
        }
        buildFurniture(copy, pos, kind.hotspot)
    }

    /** "Upgrade" on a piece of furniture, in building mode: the pieces it can become. */
    suspend fun ProtectedAccess.upgrade(loc: BoundLocInfo) {
        val copy = buildingCopy(loc.coords) ?: return
        val house = houses.house(copy.owner)
        val pos = copy.slotAt(loc.coords)
        val key = furnitureHotspotAt(copy, house, pos, loc) ?: return
        val hotspot = data.hotspots[key] ?: return
        buildFurniture(copy, pos, hotspot, onlyUpgrades = true)
    }

    private suspend fun ProtectedAccess.buildFurniture(
        copy: HouseCopy,
        pos: RoomPos,
        hotspot: Hotspot,
        onlyUpgrades: Boolean = false,
    ) {
        val house = houses.house(copy.owner)
        val existing = house.room(pos)?.furniture?.get(hotspot.key)
        val choices =
            data.offers(hotspot).filter {
                val upgrade = existing != null && it.upgradeFrom == existing
                if (onlyUpgrades) upgrade else !it.hidden || upgrade
            }
        if (choices.isEmpty()) {
            mes("Nothing can be built there on the isle.")
            return
        }
        val piece = buildMenu(choices, existing) ?: return
        val refusal = buildRefusal(player, existing, piece)
        if (refusal != null) {
            refuse(refusal)
            return
        }
        anim(seqTypes[piece.anim] ?: seqTypes.getValue(SEQ_BUILD))
        if (!piece.silent) {
            soundSynth(poh_synths.build)
        }
        // Real builds hammer one nail a tick; a few ticks here, whatever the count.
        val ticks = if (piece.nails() > 0) piece.nails().coerceIn(1, MAX_NAIL_TICKS) else 1
        repeat(ticks) {
            delay(1)
            if (piece.nails() > 0 && it % 2 == 1) {
                soundSynth(poh_synths.build)
            }
        }
        // The house may have changed while hammering (a teammate, a room taken out).
        val now = houses.house(copy.owner)
        val nowRoom = now.room(pos)
        if (!copy.registered || nowRoom == null || nowRoom.furniture[hotspot.key] != existing) {
            mes("You stop building: something changed in the room.")
            return
        }
        val again = buildRefusal(player, existing, piece)
        if (again != null) {
            refuse(again)
            return
        }
        val flatpack = flatpackHeld(player, piece)
        if (flatpack != null) {
            // A flatpack is the piece ready-made: no materials, and no experience (Wiki).
            invDel(inv, flatpack, 1)
        } else {
            takeMaterials(piece)
            rewardBuild(piece)
        }
        nowRoom.furniture[hotspot.key] = piece.savesAs ?: piece.key
        houses.changed(copy.owner)
        houses.refreshRoom(copy.owner, pos)
        notify(player, ConstructionEvent.FurnitureBuilt(piece, hotspot.key, nowRoom.type))
    }

    /** Opens the build menu with [choices]; the pick, or `null` if it closed. */
    private suspend fun ProtectedAccess.buildMenu(
        choices: List<Furniture>,
        existing: String?,
    ): Furniture? {
        ifOpenMainModal(poh_interfaces.furniture_creation)
        choices.forEachIndexed { index, piece ->
            val canBuild = buildRefusal(player, existing, piece) == null
            runClientScript(
                FURNITURE_ENTRY_SCRIPT,
                index + 1,
                piece.row,
                piece.level,
                menuText(piece),
                if (canBuild) 1 else 0,
            )
        }
        runClientScript(FURNITURE_LIST_SCRIPT, choices.size, 0)
        ifSetEvents(poh_components.furniture_contents, 1..choices.size, IfEvent.PauseButton)
        val input = pauseButton()
        chatDefaultRestoreInput(player)
        ifClose()
        return choices.getOrNull(input.subcomponent - 1)
    }

    /**
     * "Crude wooden chair|Plank: 2<br>Nails: 2<br><br>": four material lines, whatever the count.
     */
    private fun menuText(piece: Furniture): String {
        val name = piece.name.lowercase().replaceFirstChar { it.uppercase() }
        val lines =
            piece.materials.take(4).map { "${materialName(it.obj)}: ${number.format(it.count)}" }
        return name + "|" + (lines + List(4) { "" }).take(4).joinToString("<br>")
    }

    private fun materialName(obj: Int): String =
        if (obj == NAILS_ANY) "Nails" else objTypes[obj]?.name ?: "Unknown"

    /** Why [player] can't build [piece] where [existing] stands, or `null` if they can. */
    fun buildRefusal(player: Player, existing: String?, piece: Furniture): Refusal? {
        if (player.stat(stats.construction) < piece.level) {
            return Refusal.Chat("You need Construction level ${piece.level} to build that.")
        }
        for (other in piece.otherLevels) {
            val stat = statTypes[other.stat] ?: continue
            if (player.stat(stat) < other.level) {
                return Refusal.Chat(
                    "You need ${stat.displayName} level ${other.level} to build that."
                )
            }
        }
        if (existing != null && existing != piece.upgradeFrom) {
            return Refusal.Chat("That can only be built if the hotspot is empty.")
        }
        if (flatpackHeld(player, piece) != null) {
            return if (holds(player, HAMMERS)) null
            else Refusal.Chat("You need a hammer to build that.")
        }
        if (piece.tool != WATERING_CAN && (!holds(player, HAMMERS) || !holds(player, SAWS))) {
            return Refusal.Chat("You need a saw and a hammer in order to make furniture.")
        }
        if (piece.upgradeFrom != null && existing != piece.upgradeFrom) {
            return Refusal.Chat(
                "That can only be built by upgrading the previous piece of furniture."
            )
        }
        val missing = piece.materials.map { it to (count(player.inv, it.obj) < it.count) }
        if (missing.any { it.second }) {
            val listed =
                missing.joinToString(", ") { (material, short) ->
                    val label = "${material.count} x ${materialName(material.obj)}"
                    if (short) "<col=ef1020>$label</col>" else label
                }
            return Refusal.Box("You don't have the right materials:<br>$listed")
        }
        return null
    }

    /** The flatpacks the workbench makes, by the furniture's key (`workbench.json`). */
    val workbench: Workbench by lazy { Workbench.load() }

    /** [piece]'s flatpack, if [player] carries one. */
    fun flatpackHeld(player: Player, piece: Furniture): ObjType? {
        val id = workbench.flatpackOf[piece.key] ?: return null
        val type = objTypes[id] ?: return null
        return type.takeIf { player.inv.count(it) > 0 }
    }

    /** How many of [obj] [inv] has; any nails count as the nails a piece takes. */
    private fun count(inv: Inventory, obj: Int): Int {
        if (obj == NAILS_ANY) {
            return nailTypes().sumOf { type -> inv.count(type) }
        }
        val type = objTypes[obj] ?: return 0
        return inv.count(type)
    }

    /**
     * The XP of building [piece]: Construction, and Farming or another skill where it gives some.
     */
    fun ProtectedAccess.rewardBuild(piece: Furniture) {
        statAdvance(stats.construction, piece.xp * xpMods.get(player, stats.construction))
        if (piece.farmingXp > 0) {
            statAdvance(stats.farming, piece.farmingXp * xpMods.get(player, stats.farming))
        }
        if (piece.secondSkillXp > 0) {
            for (other in piece.otherLevels) {
                val stat = statTypes[other.stat] ?: continue
                statAdvance(stat, piece.secondSkillXp * xpMods.get(player, stat))
            }
        }
    }

    fun ProtectedAccess.takeMaterials(piece: Furniture) {
        for (material in piece.materials) {
            if (material.obj == NAILS_ANY) {
                var left = material.count
                // The best nails go first (Wiki: Nails).
                for (type in nailTypes().reversed()) {
                    if (left == 0) {
                        break
                    }
                    val take = minOf(left, inv.count(type))
                    if (take > 0) {
                        invDel(inv, type, take)
                        left -= take
                    }
                }
                continue
            }
            val type = objTypes[material.obj] ?: continue
            invDel(inv, type, material.count)
        }
    }

    private fun nailTypes() =
        listOf(
                poh_objs.nails_bronze,
                poh_objs.nails_iron,
                poh_objs.nails,
                poh_objs.nails_black,
                poh_objs.nails_mithril,
                poh_objs.nails_adamant,
                poh_objs.nails_rune,
            )
            .map { objTypes[it] }

    private fun holds(player: Player, names: Set<String>): Boolean =
        (player.inv.objs.asSequence() + player.worn.objs.asSequence()).filterNotNull().any {
            objTypes[it].name.lowercase() in names
        }

    private fun Furniture.nails(): Int = materials.firstOrNull { it.obj == NAILS_ANY }?.count ?: 0

    /** "Remove" on a piece of furniture, in building mode: "Really remove it?" */
    suspend fun ProtectedAccess.remove(loc: BoundLocInfo) {
        val copy = buildingCopy(loc.coords) ?: return
        val house = houses.house(copy.owner)
        val pos = copy.slotAt(loc.coords)
        val room = house.room(pos) ?: return
        val hotspotKey = furnitureHotspotAt(copy, house, pos, loc) ?: return
        val pieceKey = room.furniture[hotspotKey] ?: return
        if (pieceKey == TeamHouse.EXIT_PORTAL && house.exitPortals() <= 1) {
            mesbox("Your house must have at least one exit portal.")
            return
        }
        val sure = choice2("Yes", true, "No", false, title = "Really remove it?")
        if (!sure) {
            return
        }
        val nowRoom = houses.house(copy.owner).room(pos)
        if (nowRoom == null || nowRoom.furniture[hotspotKey] != pieceKey) {
            return
        }
        anim(poh_seqs.remove)
        nowRoom.furniture.remove(hotspotKey)
        houses.house(copy.owner).portals.remove(house.portalKey(pos, hotspotKey))
        houses.changed(copy.owner)
        houses.resetRoom(copy.owner, pos)
    }

    /** The hotspot whose furniture [loc] is part of, in the room at [pos]. */
    fun furnitureHotspotAt(
        copy: HouseCopy,
        house: TeamHouse,
        pos: RoomPos,
        loc: BoundLocInfo,
    ): String? {
        val room = house.room(pos) ?: return null
        val candidates =
            room.furniture.filter { (_, pieceKey) ->
                loc.id in data.furniture[pieceKey]?.locs.orEmpty()
            }
        if (candidates.isEmpty()) {
            // Drawn as another loc than its own (a lit burner, a directed portal): by where it is.
            return room.furniture.keys.firstOrNull { key ->
                loc.coords in houses.hotspotPlacements(copy, house, pos, key)
            }
        }
        if (candidates.size == 1) {
            return candidates.keys.first()
        }
        return candidates.keys.firstOrNull { key ->
            loc.coords in houses.hotspotPlacements(copy, house, pos, key)
        } ?: candidates.keys.first()
    }

    // ---- Rooms ----

    /** "Build" on a door hotspot: a room through an empty doorway, else taking the room out. */
    private suspend fun ProtectedAccess.doorway(copy: HouseCopy, pos: RoomPos, coords: CoordGrid) {
        val target = houses.edgeNeighbour(pos, coords)
        if (target == null) {
            mesbox("That room location is outside your house.")
            return
        }
        val house = houses.house(copy.owner)
        if (house.room(target) == null) {
            chooseRoom(copy, target)
            return
        }
        // A shared doorway belongs to two rooms: take out the one the player isn't in.
        val inTarget = copy.slotAt(player.coords) == target
        removeRoom(copy, if (inTarget) pos else target)
    }

    private suspend fun ProtectedAccess.chooseRoom(copy: HouseCopy, target: RoomPos) {
        ifOpenMainModal(poh_interfaces.add_room)
        ifSetEvents(poh_components.add_room_list, 1..ROOM_LIST_SIZE, IfEvent.PauseButton)
        val input = pauseButton()
        ifClose()
        var id = input.subcomponent
        // Upstairs, the halls are their top floor halves.
        if (target.level == HouseGrid.UPSTAIRS && (id == SKILL_HALL_UP || id == QUEST_HALL_UP)) {
            id++
        }
        val type = data.roomsById[id]
        if (type == null) {
            mes("That room is not available on the isle.")
            return
        }
        placeRoom(copy, target, type, rotation = null)
    }

    /**
     * Shows [type] at [target], to be turned and built from the chat ("Select an option"), then
     * builds it. [rotation] `null` starts it turned so one of its doorways meets a neighbour's.
     */
    suspend fun ProtectedAccess.placeRoom(
        copy: HouseCopy,
        target: RoomPos,
        type: RoomType,
        rotation: Int?,
    ) {
        val house = houses.house(copy.owner)
        val refusal = roomRefusal(player, house, type, target)
        if (refusal != null) {
            refuse(refusal)
            return
        }
        var turn = rotation ?: startingRotation(house, type, target)
        val doors = templateDoorMask(house, type)
        val oneDoor = doors != 0 && (doors and (doors - 1)) == 0
        while (true) {
            val preview = showPreview(copy, house, type, target, turn)
            val choice =
                try {
                    if (oneDoor) {
                        choice2("Build", BUILD, "Cancel", CANCEL, title = "Select an option")
                    } else {
                        choice4(
                            "Rotate clockwise",
                            CLOCKWISE,
                            "Rotate anticlockwise",
                            ANTICLOCKWISE,
                            "Build",
                            BUILD,
                            "Cancel",
                            CANCEL,
                            title = "Select an option",
                        )
                    }
                } finally {
                    clearPreview(preview)
                }
            when (choice) {
                CLOCKWISE -> turn = (turn + 1) and 3
                ANTICLOCKWISE -> turn = (turn + 3) and 3
                BUILD -> break
                else -> return
            }
        }
        val now = houses.house(copy.owner)
        val again = roomRefusal(player, now, type, target)
        if (again != null) {
            refuse(again)
            return
        }
        if (type.cost > 0 && !invTakeFee(type.cost)) {
            mes(CANT_AFFORD_ROOM)
            return
        }
        now.rooms[target] = PlacedRoom(type.key, turn, linkedMapOf())
        houses.changed(copy.owner)
        houses.rebuildRooms(copy.owner)
        notify(player, ConstructionEvent.RoomBuilt(type))
    }

    /** Why [type] can't go at [target] for [player], or `null`. Coins are checked too. */
    fun roomRefusal(player: Player, house: TeamHouse, type: RoomType, target: RoomPos): Refusal? {
        val level = player.stat(stats.construction)
        if (!target.inGrid) {
            return Refusal.Chat("That room location is outside your house.")
        }
        if (house.room(target) != null) {
            return Refusal.Chat("There is already a room there.")
        }
        if (!fitsSize(house, target, level)) {
            return Refusal.Box("Your house is already the maximum length.")
        }
        if (level < type.level) {
            return Refusal.Chat(
                "You need Construction level ${type.level} to build a ${type.name}."
            )
        }
        val max = maxRooms(level)
        if (house.roomCount() >= max) {
            return Refusal.Box("You can only build $max rooms with your Construction level.")
        }
        if (type.basement && target.level != HouseGrid.BASEMENT) {
            return Refusal.Box("That room can only be built underground.")
        }
        if (!type.basement && target.level == HouseGrid.BASEMENT) {
            return Refusal.Box("Only dungeon rooms can be built underground.")
        }
        if (type.outdoors && target.level != HouseGrid.GROUND) {
            return Refusal.Box("That room can only be built on ground level.")
        }
        if (target.level == HouseGrid.UPSTAIRS) {
            val below = house.room(target.below())?.let { data.roomsByKey[it.type] }
            if (below == null || below.outdoors) {
                return Refusal.Box("You can't build a room that would have no room to support it.")
            }
        }
        val only = onlyOne(type)
        if (only.isNotEmpty() && house.rooms.values.any { it.type in only }) {
            return Refusal.Box("You can only build one of those rooms.")
        }
        if (player.inv.count(objTypes[objs.coins]) < type.cost) {
            return Refusal.Chat(CANT_AFFORD_ROOM)
        }
        return null
    }

    private fun onlyOne(type: RoomType): Set<String> =
        when (type.key) {
            "MENAGERIE_INDOORS",
            "MENAGERIE_OUTDOORS" -> setOf("MENAGERIE_INDOORS", "MENAGERIE_OUTDOORS")
            "COSTUME_ROOM",
            "PORTAL_NEXUS" -> setOf(type.key)
            else -> emptySet()
        }

    /** Rooms a level allows (Wiki: Construction, "Number of rooms"). */
    fun maxRooms(level: Int): Int =
        when {
            level >= 99 -> 38
            level >= 96 -> 37
            level >= 26 -> 25 + (level - 26) / 6
            else -> 24
        }

    /** Whether the house still fits its level's length with a room at [target]. */
    private fun fitsSize(house: TeamHouse, target: RoomPos, level: Int): Boolean {
        val slots = house.rooms.keys + target
        val size = minOf(7, 3 + level / 15)
        return slots.maxOf { it.x } - slots.minOf { it.x } < size &&
            slots.maxOf { it.z } - slots.minOf { it.z } < size
    }

    /** A room type's doorways before it turns: a bit per edge, north 0, east 1, south 2, west 3. */
    fun templateDoorMask(house: TeamHouse, type: RoomType): Int {
        if (type.outdoors) {
            return 15
        }
        val style = houses.styleOf(house)
        var mask = 0
        for (t in houses.templateLocs(style, type)) {
            if (!data.isDoorHotspot(t.id, style)) {
                continue
            }
            val edge =
                when {
                    t.x == 0 -> 3
                    t.z == 7 -> 0
                    t.x == 7 -> 1
                    else -> 2
                }
            mask = mask or (1 shl edge)
        }
        return mask
    }

    private fun turnedDoors(doors: Int, rotation: Int): Int =
        ((doors shl rotation) or (doors shr (4 - rotation))) and 15

    /** Turned so one of the room's doorways meets a neighbour's. */
    private fun startingRotation(house: TeamHouse, type: RoomType, target: RoomPos): Int {
        val doors = templateDoorMask(house, type)
        val adjacent = adjacentDoorMask(house, target)
        return (0..3).firstOrNull { turnedDoors(doors, it) and adjacent != 0 } ?: 0
    }

    private fun adjacentDoorMask(house: TeamHouse, target: RoomPos): Int {
        val offsets =
            arrayOf(intArrayOf(0, 1), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(-1, 0))
        var mask = 0
        offsets.forEachIndexed { edge, (dx, dz) ->
            val next = target.offset(dx, dz)
            val room = house.room(next) ?: return@forEachIndexed
            val type = data.roomsByKey[room.type] ?: return@forEachIndexed
            val turned = turnedDoors(templateDoorMask(house, type), room.rotation)
            if (turned and (1 shl ((edge + 2) and 3)) != 0) {
                mask = mask or (1 shl edge)
            }
        }
        return mask
    }

    /**
     * The room on show where it would go (tsps rsprox captures): its doorways as preview walls
     * facing their edge (west 0, north 1, east 2, south 3), its furniture spaces as their hotspots,
     * turned with it. Floor spaces are left out.
     */
    private fun showPreview(
        copy: HouseCopy,
        house: TeamHouse,
        type: RoomType,
        target: RoomPos,
        turn: Int,
    ): List<LocInfo> {
        val style = houses.styleOf(house)
        val base = copy.zone(target).toCoords()
        val shown = mutableListOf<LocInfo>()
        for (t in houses.templateLocs(style, type)) {
            if (t.shape == FLOOR_DECOR_SHAPE) {
                continue
            }
            val width = org.rsmod.routefinder.util.Rotations.rotate(t.angle, t.width, t.length)
            val length = org.rsmod.routefinder.util.Rotations.rotate(t.angle, t.length, t.width)
            val grid = org.rsmod.map.zone.ZoneGrid(t.x, t.z, 0)
            val move =
                org.rsmod.game.region.util.RegionRotations.translateLoc(turn, grid, width, length)
            val coords = CoordGrid(base.x + move.x, base.z + move.z, base.level)
            val loc =
                if (data.isDoorHotspot(t.id, style)) {
                    val lx = coords.x and 7
                    val lz = coords.z and 7
                    val edge =
                        when {
                            lx == 0 -> 0
                            lz == 7 -> 1
                            lx == 7 -> 2
                            else -> 3
                        }
                    LocInfo(LocLayerConstants.of(0), coords, LocEntity(data.previewWall, 0, edge))
                } else if (data.hotspotIn(type, t.id) != null) {
                    LocInfo(t.layer, coords, LocEntity(t.id, t.shape, (t.angle + turn) and 3))
                } else {
                    continue
                }
            if (locRepo.add(loc, Int.MAX_VALUE)) {
                shown += loc
            }
        }
        return shown
    }

    private fun clearPreview(shown: List<LocInfo>) {
        for (loc in shown) {
            locRepo.del(loc, Int.MAX_VALUE)
        }
    }

    /** "Remove the parlour?" through a doorway or a staircase. */
    suspend fun ProtectedAccess.removeRoom(copy: HouseCopy, target: RoomPos) {
        val house = houses.house(copy.owner)
        val room = house.room(target) ?: return
        val type = data.roomsByKey[room.type] ?: return
        val refusal = removeRefusal(house, target)
        if (refusal != null) {
            refuse(refusal)
            return
        }
        val sure = choice2("Yes", true, "No", false, title = "Remove the ${type.name}?")
        if (!sure) {
            return
        }
        val now = houses.house(copy.owner)
        if (now.room(target) !== room || removeRefusal(now, target) != null) {
            return
        }
        now.rooms.remove(target)
        mes("Room deleted!")
        houses.changed(copy.owner)
        houses.rebuildRooms(copy.owner)
    }

    fun removeRefusal(house: TeamHouse, target: RoomPos): Refusal? {
        val room = house.room(target) ?: return Refusal.Chat("There is no room there.")
        if (target.level != HouseGrid.UPSTAIRS && house.room(target.above()) != null) {
            return Refusal.Box("You can't remove a room that is supporting another room.")
        }
        if (room.furniture.containsValue(TeamHouse.EXIT_PORTAL) && house.exitPortals() <= 1) {
            return Refusal.Box("Your house must have at least one exit portal.")
        }
        if (house.roomCount() <= 1) {
            return Refusal.Box("Your house must have at least one room.")
        }
        return null
    }

    suspend fun ProtectedAccess.refuse(refusal: Refusal) {
        when (refusal) {
            is Refusal.Chat -> mes(refusal.text)
            is Refusal.Box -> mesbox(refusal.text)
        }
    }

    /** Why something can't be done: a chat line, or a message box. */
    sealed class Refusal {
        abstract val text: String

        data class Chat(override val text: String) : Refusal()

        data class Box(override val text: String) : Refusal()
    }

    companion object {
        const val FURNITURE_ENTRY_SCRIPT = 1404
        const val FURNITURE_LIST_SCRIPT = 1406

        /** The rooms of the room list: its pause buttons' subs. */
        const val ROOM_LIST_SIZE = 29

        const val SKILL_HALL_UP = 7
        const val QUEST_HALL_UP = 9

        /** The cache's materials name steel nails (1539) for "any nails". */
        const val NAILS_ANY = 1539

        const val WATERING_CAN = "watering-can"
        const val MAX_NAIL_TICKS = 4
        const val FLOOR_DECOR_SHAPE = 22

        /** human_poh_build: the hammer. */
        const val SEQ_BUILD = 3676

        const val CANT_AFFORD_ROOM = "You can't afford to build that room."

        private const val CLOCKWISE = 1
        private const val ANTICLOCKWISE = 2
        private const val BUILD = 3
        private const val CANCEL = 4

        private val HAMMERS = setOf("hammer", "imcando hammer", "imcando hammer (offhand)")
        private val SAWS = setOf("saw", "crystal saw", "amy's saw", "amy's saw (offhand)")

        private val number: NumberFormat = NumberFormat.getIntegerInstance(java.util.Locale.UK)
    }
}
