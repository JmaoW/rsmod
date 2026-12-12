package org.rsmod.content.areas.misc.isleofsouls.construction

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.rsmod.api.registry.region.RegionRegistry
import org.rsmod.api.registry.zone.ZonePlayerActivityBitSet
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.region.RegionRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.map.collision.isZoneValid
import org.rsmod.game.region.Region
import org.rsmod.game.region.util.RegionRotations
import org.rsmod.game.region.zone.RegionZoneCopy
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneGrid
import org.rsmod.map.zone.ZoneKey
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.routefinder.loc.LocLayerConstants
import org.rsmod.routefinder.util.Rotations

/** The house grid: 8 by 8 rooms on three floors, drawn 2 zones in from a region's corner. */
object HouseGrid {
    const val SIZE = 8
    const val LEVELS = 3

    /** Zones between the region's south-west corner and the grid's. */
    const val OFFSET = 2

    const val BASEMENT = 0
    const val GROUND = 1
    const val UPSTAIRS = 2

    /** Where a new house's garden goes. */
    val START = RoomPos(GROUND, 3, 3)
}

/** The two live copies of a house: as it is lived in, and in building mode. */
enum class HouseMode {
    Normal,
    Building,
}

/** A room moved or turned: players standing in it go with it. */
data class RoomMove(val from: RoomPos, val to: RoomPos, val oldRotation: Int, val newRotation: Int)

/** A loc of a room's template chunk, as the map has it (before the room turns). */
class TemplateLoc(
    val id: Int,
    val x: Int,
    val z: Int,
    val shape: Int,
    val angle: Int,
    val width: Int,
    val length: Int,
) {
    val layer: Int
        get() = LocLayerConstants.of(shape)
}

/** One leaf of a doorway's door, drawn in a [HouseMode.Normal] copy. */
class DoorLeaf(
    val origin: CoordGrid,
    /** The turned angle of the doorway's wall. */
    val face: Int,
    /** 0 for the left leaf, 1 for the right. */
    val side: Int,
    val shape: Int,
    var open: Boolean,
) {
    var drawn: LocInfo? = null
}

/** A live copy of a team's house in a region. [owner] is the team id (negative: a lone player). */
class HouseCopy internal constructor(val owner: Int, val mode: HouseMode, val region: Region) {
    /** The [TeamHouse.revision] this copy shows. */
    var revision: Int = -1
    val doors: MutableList<DoorLeaf> = mutableListOf()

    val registered: Boolean
        get() = region.slot != Region.INVALID_SLOT

    fun contains(coords: CoordGrid): Boolean =
        coords.x >= region.southWest.x &&
            coords.x < region.northEast.x &&
            coords.z >= region.southWest.z &&
            coords.z < region.northEast.z

    /** The region zone of grid slot [pos]; slots past the grid (the upstairs ring) work too. */
    fun zone(pos: RoomPos): ZoneKey {
        val sw = region.southWestZone
        return ZoneKey(sw.x + HouseGrid.OFFSET + pos.x, sw.z + HouseGrid.OFFSET + pos.z, pos.level)
    }

    /** The grid slot [coords] is in, even past the grid. */
    fun slotAt(coords: CoordGrid): RoomPos {
        val zone = ZoneKey.from(coords)
        val sw = region.southWestZone
        return RoomPos(
            coords.level,
            zone.x - sw.x - HouseGrid.OFFSET,
            zone.z - sw.z - HouseGrid.OFFSET,
        )
    }
}

/**
 * Every team's player-owned house: the saved layout ([TeamHouseStore], `team-houses.json`) and its
 * live copies.
 *
 * A house is drawn in a small region (8 by 8 room slots, three floors) built from the rooms'
 * template chunks, turned with each room and moved to the house's style. Each team has up to two
 * live copies: one as it is lived in (no hotspots, doors in the doorways, windows turned into wall
 * where indoor rooms meet) and one in building mode (hotspots, no doors). A copy lives while anyone
 * is in it; the engine reclaims it once it is empty and another region is wanted.
 *
 * A piece of furniture is drawn into the live copies straight away. A room change swaps the zones
 * of every live copy in place and sends them to the players inside again; taking furniture out
 * redraws its room the same way, as the template's hotspots have to come back.
 *
 * Everything here runs on the game thread.
 */
class TeamHouses
@Inject
constructor(
    private val teams: LeagueTeams,
    private val players: PlayerList,
    private val regionRepo: RegionRepository,
    private val regionReg: RegionRegistry,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val collision: CollisionFlagMap,
    private val zoneActivity: ZonePlayerActivityBitSet,
    private val mapClock: MapClock,
) {
    val data: ConstructionData by lazy { ConstructionData.load() }

    private var store = TeamHouseStore()
    private var file: Path? = null
    private var lastText: String? = null
    private var lastBackupAt = 0L

    private val copies = hashMapOf<Pair<Int, HouseMode>, HouseCopy>()

    /** Lit incense burners: [litKey] to the cycle each goes out. Not saved. */
    private val lit = hashMapOf<String, Int>()
    private val templates = hashMapOf<Pair<Int, TemplateChunk>, List<TemplateLoc>>()

    // ---- Saving ----

    /**
     * Starts saving to `team-houses.json` in [dir] and reads whatever is there. A file that exists
     * but cannot be read stops the server: carrying on would overwrite every house on the next
     * save.
     */
    fun load(dir: Path) {
        Files.createDirectories(dir)
        val path = dir.resolve(FILE)
        file = path
        if (!Files.exists(path)) {
            return
        }
        try {
            val text = Files.readString(path)
            store = TeamHouseStore.parse(text)
            lastText = text
        } catch (e: Exception) {
            throw IllegalStateException(
                "Could not read ${path.toAbsolutePath()}: ${e.message}. " +
                    "Fix or move the file and start the server again.",
                e,
            )
        }
        logger.info { "Loaded ${store.houses.size} league team houses." }
    }

    /** Writes the houses if anything changed. A failed write is logged and tried again later. */
    fun save(): Boolean {
        val path = file ?: return false
        val text = store.toJson()
        if (text == lastText) {
            return false
        }
        return try {
            backupIfDue(path)
            LeagueFiles.writeAtomically(path, text)
            lastText = text
            true
        } catch (e: IOException) {
            logger.error(e) { "Could not save the team houses to $path." }
            false
        }
    }

    private fun backupIfDue(path: Path) {
        val now = System.currentTimeMillis()
        if (!Files.exists(path) || now - lastBackupAt < BACKUP_MILLIS) {
            return
        }
        Files.copy(path, path.resolveSibling(BACKUP_FILE), REPLACE_EXISTING)
        lastBackupAt = now
    }

    // ---- Owners and houses ----

    /** Whose house [player] builds and enters: their team's, or their own off a team. */
    fun ownerOf(player: Player): Int = teams.teamOf(player)?.id ?: -player.accountId

    /** The house of [owner], a new one (the garden) if it has none yet. */
    fun house(owner: Int): TeamHouse =
        store.houses.getOrPut(owner) {
            val house = TeamHouse.starter()
            save()
            house
        }

    fun houseOf(player: Player): TeamHouse = house(ownerOf(player))

    fun styleOf(house: TeamHouse): HouseStyle {
        val style = data.style(house.style)
        return if (style.available) style else data.style(0)
    }

    /** Marks [owner]'s house as changed and saves it. */
    fun changed(owner: Int) {
        house(owner).revision++
        save()
    }

    // ---- Lit burners ----

    /** A burner's key: one per placement, as each lamp space of a pair lights on its own. */
    private fun litKey(owner: Int, pos: RoomPos, hotspot: String, placement: Int) =
        "$owner/$pos/$hotspot/$placement"

    fun isLit(owner: Int, pos: RoomPos, hotspot: String, placement: Int): Boolean =
        (lit[litKey(owner, pos, hotspot, placement)] ?: 0) > mapClock.cycle

    /** How many placements of [hotspot]'s burners are lit. */
    fun litCount(owner: Int, pos: RoomPos, hotspot: String): Int {
        val prefix = "$owner/$pos/$hotspot/"
        val now = mapClock.cycle
        return lit.count { (key, until) -> key.startsWith(prefix) && until > now }
    }

    fun light(owner: Int, pos: RoomPos, hotspot: String, placement: Int, until: Int) {
        lit[litKey(owner, pos, hotspot, placement)] = until
        refreshRoom(owner, pos)
    }

    /** Puts out every burner of the room at [pos] (the room moved, turned or went). */
    fun forgetLit(owner: Int, pos: RoomPos) {
        val prefix = "$owner/$pos/"
        lit.keys.removeAll { it.startsWith(prefix) }
    }

    /** Puts out every burner whose time is up, and draws it unlit. */
    fun expireBurners() {
        if (lit.isEmpty()) {
            return
        }
        val now = mapClock.cycle
        val out = lit.filterValues { it <= now }.keys
        for (key in out) {
            lit.remove(key)
            val parts = key.split("/")
            val owner = parts[0].toInt()
            val pos = RoomPos(parts[1].toInt(), parts[2].toInt(), parts[3].toInt())
            refreshRoom(owner, pos)
        }
    }

    // ---- Copies ----

    /** The live copy whose region [coords] is in. */
    fun copyAt(coords: CoordGrid): HouseCopy? {
        if (!RegionRegistry.inWorkingArea(coords)) {
            return null
        }
        return copies.values.firstOrNull { it.registered && it.contains(coords) }
    }

    fun copyOf(player: Player): HouseCopy? = copyAt(player.coords)

    fun liveCopies(owner: Int): List<HouseCopy> {
        copies.values.removeAll { !it.registered }
        return copies.values.filter { it.owner == owner }
    }

    fun playersIn(copy: HouseCopy): List<Player> = players.filter { copy.contains(it.coords) }

    /** Every player in any copy of [owner]'s house. */
    fun occupants(owner: Int): List<Player> = liveCopies(owner).flatMap(::playersIn)

    /**
     * Puts [player] in [owner]'s house, in [mode], at [dest] if given (the same spot in the other
     * copy) or else in front of the exit portal. `false` if no region was free.
     */
    fun enter(player: Player, owner: Int, mode: HouseMode, dest: CoordGrid? = null): Boolean {
        val copy = liveCopy(owner, mode) ?: return false
        val house = house(owner)
        val target =
            dest?.let { translate(it, copy) }?.takeIf { walkable(it) } ?: entry(copy, house)
        if (!collision.isZoneValid(target)) {
            return false
        }
        PathingEntityCommon.telejump(player, collision, target)
        // A region that looks empty is reclaimed as soon as another is made: mark it in use now.
        zoneActivity.flag(ZoneKey.from(target))
        return true
    }

    /** Takes [player] out of a house to [dest]. */
    fun leave(player: Player, dest: CoordGrid) {
        PathingEntityCommon.telejump(player, collision, dest)
    }

    /** Puts [owner]'s house back to the starting garden (a dev command). */
    fun reset(owner: Int) {
        val house = house(owner)
        house.rooms.clear()
        house.rooms.putAll(TeamHouse.starter().rooms)
        changed(owner)
    }

    /**
     * Where someone climbing to [coords] lands: there if it can be walked on, else the walkable
     * tile of its room nearest to it, else the entry.
     */
    fun landing(copy: HouseCopy, coords: CoordGrid): CoordGrid {
        if (walkable(coords)) {
            return coords
        }
        val base = ZoneKey.from(coords).toCoords()
        var best: CoordGrid? = null
        var bestDistance = Int.MAX_VALUE
        for (dx in 0 until 8) {
            for (dz in 0 until 8) {
                val tile = CoordGrid(base.x + dx, base.z + dz, coords.level)
                val distance = Math.abs(tile.x - coords.x) + Math.abs(tile.z - coords.z)
                if (distance < bestDistance && walkable(tile)) {
                    best = tile
                    bestDistance = distance
                }
            }
        }
        return best ?: entry(copy, house(copy.owner))
    }

    /** Moves [coords] from whichever copy it is in to the same tile of [copy]. */
    private fun translate(coords: CoordGrid, copy: HouseCopy): CoordGrid? {
        val from = copyAt(coords) ?: return null
        val dx = coords.x - from.region.southWest.x
        val dz = coords.z - from.region.southWest.z
        return CoordGrid(copy.region.southWest.x + dx, copy.region.southWest.z + dz, coords.level)
    }

    private fun walkable(coords: CoordGrid): Boolean =
        collision.isZoneValid(coords) &&
            collision[coords.x, coords.z, coords.level] and BLOCKED == 0

    /** [owner]'s copy in [mode], made (and drawn) if it has none that is up to date. */
    fun liveCopy(owner: Int, mode: HouseMode): HouseCopy? {
        val key = owner to mode
        val existing = copies[key]
        val house = house(owner)
        if (existing != null && existing.registered) {
            if (existing.revision != house.revision) {
                redraw(existing, house)
                playersIn(existing).forEach(Player::requestRegionRebuild)
            }
            return existing
        }
        val region = regionRepo.add(template(house)) ?: return null
        val copy = HouseCopy(owner, mode, region)
        copies[key] = copy
        decorate(copy, house)
        return copy
    }

    /** The region template of [house]: every room's chunk, the floors' fillers elsewhere. */
    private fun template(house: TeamHouse): RegionTemplate {
        val style = styleOf(house)
        return RegionTemplate.create {
            forEachSlot { pos ->
                val copy = zoneCopy(house, style, pos) ?: return@forEachSlot
                this[pos.x + HouseGrid.OFFSET, pos.z + HouseGrid.OFFSET, pos.level] = copy
            }
        }
    }

    /**
     * Every slot that a house draws something in: the grid on every floor, and the ring round it
     * upstairs (and on the level above), where the blank chunk keeps a doorway into nothing shut.
     */
    private inline fun forEachSlot(action: (RoomPos) -> Unit) {
        for (level in 0 until 4) {
            for (x in -1..HouseGrid.SIZE) {
                for (z in -1..HouseGrid.SIZE) {
                    action(RoomPos(level, x, z))
                }
            }
        }
    }

    private fun zoneCopy(house: TeamHouse, style: HouseStyle, pos: RoomPos): RegionZoneCopy? {
        val inGrid = pos.x in 0 until HouseGrid.SIZE && pos.z in 0 until HouseGrid.SIZE
        val room = if (inGrid && pos.level < HouseGrid.LEVELS) house.room(pos) else null
        val type = room?.let { data.roomsByKey[it.type] }
        val chunk =
            when {
                type != null -> type.chunk
                pos.level >= HouseGrid.UPSTAIRS -> data.blankFiller
                !inGrid -> null
                pos.level == HouseGrid.BASEMENT -> data.basementFiller
                else -> data.groundFiller
            } ?: return null
        val normal = ZoneKey(chunk.chunkX + style.chunkOffsetX, chunk.chunkZ, style.sourceLevel)
        return RegionZoneCopy(normal, room?.rotation ?: 0, flag = null)
    }

    /**
     * Draws [owner]'s rooms again in every live copy (a room built, removed or turned, a new
     * style), and sends the region again to everyone inside. Players standing in a room of [moves]
     * go with it, to the same spot in the room as it is turned now. Anyone left where a room went
     * is put in front of the exit portal.
     *
     * Returns everyone who was inside, for the loading screen.
     */
    fun rebuildRooms(owner: Int, moves: List<RoomMove> = emptyList()): List<Player> {
        val house = house(owner)
        val everyone = mutableListOf<Player>()
        for (copy in liveCopies(owner)) {
            val inside = playersIn(copy)
            // Where each player goes, worked out on the old layout.
            val targets =
                inside.associateWith { player ->
                    val slot = copy.slotAt(player.coords)
                    moves.firstOrNull { it.from == slot }?.let { move -> moved(copy, player, move) }
                }
            redraw(copy, house)
            for (player in inside) {
                val target = targets[player]
                if (target != null) {
                    PathingEntityCommon.telejump(player, collision, target)
                }
                val slot = copy.slotAt(player.coords)
                val lost = slot.inGrid && slot.level != HouseGrid.GROUND && house.room(slot) == null
                if (lost || !walkable(player.coords)) {
                    PathingEntityCommon.telejump(player, collision, entry(copy, house))
                }
                player.requestRegionRebuild()
                everyone += player
            }
        }
        return everyone
    }

    /** Where [player], standing in the room [move] takes away, stands in the room afterwards. */
    private fun moved(copy: HouseCopy, player: Player, move: RoomMove): CoordGrid {
        val local = ZoneGrid(player.coords.x and 7, player.coords.z and 7, 0)
        // Back to the template's way round, then turned as the room is now.
        val unturned = RegionRotations.translateCoords((4 - move.oldRotation) and 3, local)
        val turned =
            RegionRotations.translateCoords(move.newRotation, ZoneGrid(unturned.x, unturned.z, 0))
        val base = copy.zone(move.to).toCoords()
        return CoordGrid(base.x + turned.x, base.z + turned.z, base.level)
    }

    /** Swaps every zone of [copy] for what [house] has there now, and draws its furniture. */
    private fun redraw(copy: HouseCopy, house: TeamHouse) {
        val style = styleOf(house)
        forEachSlot { pos ->
            val zoneCopy = zoneCopy(house, style, pos) ?: return@forEachSlot
            regionReg.replaceZone(copy.region, copy.zone(pos), zoneCopy)
        }
        copy.doors.clear()
        decorate(copy, house)
    }

    /**
     * Draws the room at [pos] again from its template in every live copy, and sends the region
     * again to everyone inside (furniture taken out, so its hotspots come back).
     */
    fun resetRoom(owner: Int, pos: RoomPos) {
        val house = house(owner)
        val style = styleOf(house)
        for (copy in liveCopies(owner)) {
            if (copy.revision != house.revision - 1 && copy.revision != house.revision) {
                redraw(copy, house)
            } else {
                val zoneCopy = zoneCopy(house, style, pos) ?: continue
                val zone = copy.zone(pos)
                // An open leaf stands past its doorway, maybe in the next room: take it down first.
                val leaves = copy.doors.filter { ZoneKey.from(it.origin) == zone }
                for (leaf in leaves) {
                    leaf.drawn
                        ?.takeIf { ZoneKey.from(it.coords) != zone }
                        ?.let { locRepo.del(it, Int.MAX_VALUE) }
                }
                copy.doors.removeAll(leaves)
                // Replacing the zone wipes what is drawn in it, open leaves of the next room's
                // doorways included: draw those again afterwards.
                copy.doors
                    .filter { it.drawn?.let { drawn -> ZoneKey.from(drawn.coords) } == zone }
                    .forEach { it.drawn = null }
                regionReg.replaceZone(copy.region, zone, zoneCopy)
                decorateRoom(copy, house, pos)
                drawDoors(copy, house)
            }
            copy.revision = house.revision
            playersIn(copy).forEach(Player::requestRegionRebuild)
        }
    }

    /** Draws the furniture of the room at [pos] into every live copy, where it stands. */
    fun refreshRoom(owner: Int, pos: RoomPos) {
        val house = house(owner)
        for (copy in liveCopies(owner)) {
            if (copy.revision != house.revision - 1 && copy.revision != house.revision) {
                redraw(copy, house)
                playersIn(copy).forEach(Player::requestRegionRebuild)
                continue
            }
            decorateRoom(copy, house, pos)
            copy.revision = house.revision
        }
    }

    // ---- Drawing ----

    private fun decorate(copy: HouseCopy, house: TeamHouse) {
        for (pos in house.rooms.keys) {
            decorateRoom(copy, house, pos)
        }
        drawDoors(copy, house)
        copy.revision = house.revision
    }

    /**
     * Makes the room at [pos] in [copy] show what it should: furniture on its hotspots, the other
     * hotspots only in building mode, doors in the doorways out of building mode, and each window a
     * wall where an indoor room is next to it.
     */
    fun decorateRoom(copy: HouseCopy, house: TeamHouse, pos: RoomPos) {
        val room = house.room(pos) ?: return
        val type = data.roomsByKey[room.type] ?: return
        val style = styleOf(house)
        val zone = copy.zone(pos)
        val zoneBase = zone.toCoords()
        val present = locRepo.findAll(zone).associateBy { it.coords to it.layer }.toMutableMap()
        for (t in templateLocs(style, type)) {
            val placed = place(t, zoneBase, room.rotation)
            val want = wanted(copy, house, pos, room, type, style, t, placed)
            if (want == SKIP) {
                continue
            }
            val current = present[placed.coords to t.layer]
            show(t, placed, want, current)
        }
    }

    /** Where template loc [t] of a room turned [rotation] times lands in the zone at [zoneBase]. */
    private fun place(t: TemplateLoc, zoneBase: CoordGrid, rotation: Int): Placed {
        val width = Rotations.rotate(t.angle, t.width, t.length)
        val length = Rotations.rotate(t.angle, t.length, t.width)
        val grid = ZoneGrid(t.x, t.z, 0)
        val turn = RegionRotations.translateLoc(rotation, grid, width, length)
        val coords = CoordGrid(zoneBase.x + turn.x, zoneBase.z + turn.z, zoneBase.level)
        return Placed(coords, (t.angle + rotation) and 3)
    }

    private class Placed(val coords: CoordGrid, val angle: Int)

    /** What a placement shows: [KEEP] the template's loc, `null` nothing, else this loc. */
    private fun wanted(
        copy: HouseCopy,
        house: TeamHouse,
        pos: RoomPos,
        room: PlacedRoom,
        type: RoomType,
        style: HouseStyle,
        t: TemplateLoc,
        placed: Placed,
    ): Int? {
        val building = copy.mode == HouseMode.Building
        if (t.id == data.dynamicWindow) {
            val next = edgeNeighbour(pos, placed.coords)
            val indoor = next?.let(house::room)?.let { data.roomsByKey[it.type] }?.outdoors == false
            return if (indoor) style.wall else style.window
        }
        if (data.isDoorHotspot(t.id, style)) {
            if (building) {
                return KEEP
            }
            val side = style.doorHotspots.indexOf(t.id)
            if (side < 0 || type.outdoors || house.doors == DOORS_NONE) {
                return null
            }
            // Its leaf is already up (the room is being drawn again for its furniture).
            if (copy.doors.any { it.origin == placed.coords }) {
                return SKIP
            }
            val next = edgeNeighbour(pos, placed.coords)
            val nextRoom = next?.let(house::room)
            val nextIndoor = nextRoom?.let { data.roomsByKey[it.type] }?.outdoors == false
            // Two indoor rooms both have the doorway; the one further south-west draws its door.
            if (next != null && nextIndoor && (next.x < pos.x || next.z < pos.z)) {
                return null
            }
            val leaf =
                DoorLeaf(placed.coords, placed.angle, side, t.shape, house.doors == DOORS_OPEN)
            copy.doors += leaf
            return null
        }
        val kind = data.hotspotIn(type, t.id) ?: return if (building) KEEP else null
        val pieceKey = room.furniture[kind.hotspot.key]
        val piece = pieceKey?.let { data.furniture[it] }
        if (piece != null) {
            val loc = piece.locFor(kind.variant)
            val directed = DIRECTED_PORTALS[piece.key]
            if (
                directed != null &&
                    house.portals.containsKey(house.portalKey(pos, kind.hotspot.key))
            ) {
                // A directed frame shows a portal with Enter (the cache has no unnamed one).
                return directed.getOrNull(PORTAL_SLOTS.indexOf(kind.hotspot.key))
                    ?: directed.first()
            }
            if (
                loc >= 0 &&
                    piece.key in BURNERS &&
                    isLit(copy.owner, pos, kind.hotspot.key, placementIndex(style, type, t))
            ) {
                // A lit burner is the next loc (Wiki: Incense burner; tsps draws it so).
                return loc + 1
            }
            return if (loc >= 0) loc else null
        }
        return if (building) KEEP else null
    }

    /** Makes the placement of [t] show [want] (see [wanted]) where [current] is shown now. */
    private fun show(t: TemplateLoc, placed: Placed, want: Int?, current: LocInfo?) {
        when {
            want == KEEP -> {
                if (current != null && current.id != t.id) {
                    locRepo.del(current, Int.MAX_VALUE)
                }
            }
            want == null -> {
                if (current != null) {
                    locRepo.del(current, Int.MAX_VALUE)
                }
            }
            current != null && current.id == want && current.angleId == placed.angle -> {}
            else -> {
                val entity = LocEntity(want, t.shape, placed.angle)
                locRepo.add(LocInfo(t.layer, placed.coords, entity), Int.MAX_VALUE)
            }
        }
    }

    /** Draws the door leaves the last [decorateRoom] calls noted, open or closed. */
    private fun drawDoors(copy: HouseCopy, house: TeamHouse) {
        val style = styleOf(house)
        for (leaf in copy.doors) {
            if (leaf.drawn == null) {
                drawLeaf(leaf, style)
            }
        }
    }

    private fun drawLeaf(leaf: DoorLeaf, style: HouseStyle) {
        val offset = if (leaf.open) DOOR_OFFSETS[leaf.face] else intArrayOf(0, 0)
        val face = if (leaf.open) (leaf.face + if (leaf.side == 1) 3 else 1) and 3 else leaf.face
        val id = style.doors.getOrNull(leaf.side + if (leaf.open) 2 else 0) ?: return
        val coords = leaf.origin.translate(offset[0], offset[1])
        val loc = LocInfo(LocLayerConstants.of(leaf.shape), coords, LocEntity(id, leaf.shape, face))
        if (locRepo.add(loc, Int.MAX_VALUE)) {
            leaf.drawn = loc
        } else if (leaf.open) {
            // Nowhere for it to swing to (the edge of the house): it stays shut.
            leaf.open = false
            drawLeaf(leaf, style)
        }
    }

    /** Opens or shuts the doorway whose leaf [loc] is, both leaves. `false` if it is not one. */
    fun toggleDoor(copy: HouseCopy, loc: CoordGrid, id: Int): Boolean {
        val clicked = copy.doors.firstOrNull { it.drawn?.coords == loc && it.drawn?.id == id }
        clicked ?: return false
        val house = house(copy.owner)
        val style = styleOf(house)
        val pair =
            copy.doors.filter {
                it.face == clicked.face &&
                    it.origin.level == clicked.origin.level &&
                    Math.abs(it.origin.x - clicked.origin.x) +
                        Math.abs(it.origin.z - clicked.origin.z) <= 1
            }
        val open = !clicked.open
        for (leaf in pair) {
            leaf.drawn?.let { locRepo.del(it, Int.MAX_VALUE) }
            leaf.drawn = null
            // Taking a door off its doorway brings the template's door hotspot back: hide it.
            locRepo
                .findAll(ZoneKey.from(leaf.origin))
                .filter { it.coords == leaf.origin && it.layer == LocLayerConstants.of(leaf.shape) }
                .toList()
                .forEach { locRepo.del(it, Int.MAX_VALUE) }
            leaf.open = open
            drawLeaf(leaf, style)
        }
        return true
    }

    /** The grid slot past the edge of [pos] that [coords] (on that edge) opens onto. */
    fun edgeNeighbour(pos: RoomPos, coords: CoordGrid): RoomPos? {
        val localX = coords.x and 7
        val localZ = coords.z and 7
        val next =
            when {
                localX == 0 -> pos.offset(-1, 0)
                localX == 7 -> pos.offset(1, 0)
                localZ == 0 -> pos.offset(0, -1)
                localZ == 7 -> pos.offset(0, 1)
                else -> return null
            }
        return next.takeIf { it.inGrid }
    }

    /** The relevant locs of [type]'s template chunk in [style]: hotspots, doorways and windows. */
    fun templateLocs(style: HouseStyle, type: RoomType): List<TemplateLoc> =
        templates.getOrPut(style.index to type.chunk) {
            val zone =
                ZoneKey(
                    type.chunk.chunkX + style.chunkOffsetX,
                    type.chunk.chunkZ,
                    style.sourceLevel,
                )
            val base = zone.toCoords()
            locRepo
                .findAll(zone)
                .filter { loc ->
                    loc.id == data.dynamicWindow ||
                        data.isDoorHotspot(loc.id, style) ||
                        data.hotspotIn(type, loc.id) != null ||
                        isBuildHotspot(loc.id)
                }
                .map { loc ->
                    val locType = locTypes[loc]
                    TemplateLoc(
                        id = loc.id,
                        x = loc.coords.x - base.x,
                        z = loc.coords.z - base.z,
                        shape = loc.shapeId,
                        angle = loc.angleId,
                        width = locType.width,
                        length = locType.length,
                    )
                }
                .toList()
        }

    /** Which of its hotspot's placements template loc [t] is, in template order. */
    fun placementIndex(style: HouseStyle, type: RoomType, t: TemplateLoc): Int {
        val key = data.hotspotIn(type, t.id)?.hotspot?.key ?: return 0
        return templateLocs(style, type)
            .filter { data.hotspotIn(type, it.id)?.hotspot?.key == key }
            .indexOf(t)
            .coerceAtLeast(0)
    }

    /** A loc of the template that is a space to build on ("Build"). */
    fun isBuildHotspot(id: Int): Boolean =
        locTypes[id]?.op?.any { it.equals("Build", ignoreCase = true) } == true

    /** The template placements of [hotspotKey] in the room at [pos], where they are drawn. */
    fun hotspotPlacements(
        copy: HouseCopy,
        house: TeamHouse,
        pos: RoomPos,
        hotspotKey: String,
    ): List<CoordGrid> {
        val room = house.room(pos) ?: return emptyList()
        val type = data.roomsByKey[room.type] ?: return emptyList()
        val base = copy.zone(pos).toCoords()
        return templateLocs(styleOf(house), type)
            .filter { data.hotspotIn(type, it.id)?.hotspot?.key == hotspotKey }
            .map { place(it, base, room.rotation).coords }
    }

    /** Where [player] lands in [copy]: in front of an exit portal, else the middle of the grid. */
    fun entry(copy: HouseCopy, house: TeamHouse): CoordGrid {
        for ((pos, room) in house.rooms) {
            if (pos.level != HouseGrid.GROUND) {
                continue
            }
            val hotspotKey =
                room.furniture.entries.firstOrNull { it.value == TeamHouse.EXIT_PORTAL }?.key
                    ?: continue
            val type = data.roomsByKey[room.type] ?: continue
            val portal =
                templateLocs(styleOf(house), type).firstOrNull {
                    data.hotspotIn(type, it.id)?.hotspot?.key == hotspotKey
                } ?: continue
            // The tile south of the portal's corner, as the room is turned.
            val grid = ZoneGrid(portal.x, (portal.z - 1).coerceAtLeast(0), 0)
            val turn = RegionRotations.translateCoords(room.rotation, grid)
            val base = copy.zone(pos).toCoords()
            return CoordGrid(base.x + turn.x, base.z + turn.z, base.level)
        }
        val base = copy.zone(HouseGrid.START).toCoords()
        return CoordGrid(base.x + 3, base.z + 2, base.level)
    }

    companion object {
        const val FILE = "team-houses.json"
        const val BACKUP_FILE = "team-houses.bak.json"
        private const val BACKUP_MILLIS = 10 * 60_000L

        const val DOORS_CLOSED = 0
        const val DOORS_OPEN = 1
        const val DOORS_NONE = 2

        val BURNERS = setOf("INCENSE_BURNER", "MAHOGANY_BURNER", "MARBLE_BURNER")

        val PORTAL_SLOTS = listOf("PORTAL_1", "PORTAL_2", "PORTAL_3")

        /** Each frame's directed portal by slot: its tier's Lumbridge, Falador, Ardougne portal. */
        val DIRECTED_PORTALS =
            mapOf(
                "TEAK_PORTAL_FRAME" to listOf(13616, 13617, 13619),
                "MAHOGANY_PORTAL_FRAME" to listOf(13623, 13624, 13626),
                "MARBLE_PORTAL_FRAME" to listOf(13630, 13631, 13633),
            )

        /** [wanted]: show the template's own loc. */
        private const val KEEP = -2

        /** [wanted]: leave the placement as it is (a door leaf already drawn there). */
        private const val SKIP = -3

        /** Where an open leaf moves, by its wall's face: west, north, east, south. */
        private val DOOR_OFFSETS =
            arrayOf(intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(1, 0), intArrayOf(0, -1))

        private const val BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        private val logger = InlineLogger()
    }
}
