package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.WorkStationRule
import org.rsmod.api.registry.npc.NpcRegistry
import org.rsmod.api.registry.npc.isSuccess
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.construction.poh_npcs
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.routefinder.loc.LocLayerConstants

/** What a Pocket workshop can set up, in its menu's order. [width] is the loc's size along x. */
enum class WorkshopStation(val label: String, val width: Int = 1) {
    Furnace("Furnace"),
    Anvil("Anvil"),
    Range("Range"),
    SpinningWheel("Spinning wheel"),
    Sawmill("Sawmill"),
    Altar("Altar", width = 2);

    /** The loc that stands for this station; the sawmill is an npc instead. */
    val loc: LocType?
        get() =
            when (this) {
                Furnace -> PocketWorkshopLocs.furnace
                Anvil -> PocketWorkshopLocs.anvil
                Range -> PocketWorkshopLocs.range
                SpinningWheel -> PocketWorkshopLocs.spinning_wheel
                Sawmill -> null
                Altar -> PocketWorkshopLocs.altar
            }
}

/**
 * A station a player has set up: a loc with no collision (see
 * [org.rsmod.api.registry.loc.GhostLocs]), or for the sawmill a sawmill operator.
 */
class PlacedStation(
    val owner: Player,
    val kind: WorkshopStation,
    val tile: CoordGrid,
    val loc: LocInfo?,
    val npc: Npc?,
    var lastUsed: Int,
)

/**
 * Every Pocket Workshop station standing in the world, and the [WorkStationRule] that makes them
 * special: only the owner and their teammate may use one, and for them it is bank-linked and works
 * at double speed. One station per player: it packs away after [IDLE_TICKS] unused, when the owner
 * is more than [MAX_DISTANCE] tiles away (or on another level), sets up another or logs out.
 */
@Singleton
class PocketWorkshop
@Inject
constructor(
    private val teams: LeagueTeams,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val npcRegistry: NpcRegistry,
    private val npcTypes: NpcTypeList,
    private val worldRepo: WorldRepository,
    private val collision: CollisionFlagMap,
    private val worldQueues: WorldQueueList,
) : WorkStationRule {
    private val byOwner = HashMap<Player, PlacedStation>()

    /** Loc stations by their loc's tile. */
    private val byTile = HashMap<CoordGrid, PlacedStation>()

    fun stationOf(owner: Player): PlacedStation? = byOwner[owner]

    fun stationAt(coords: CoordGrid): PlacedStation? = byTile[coords]

    /** The station [npc] is, if it is a workshop's sawmill operator. */
    fun stationOf(npc: Npc): PlacedStation? = byOwner.values.firstOrNull { it.npc === npc }

    /** Whether [player] may use [station]: its owner and the owner's teammate may. */
    fun canUse(player: Player, station: PlacedStation): Boolean {
        if (player === station.owner) {
            return true
        }
        val team = teams.teamOf(player) ?: return false
        return teams.teamOf(station.owner)?.id == team.id
    }

    /** Marks [station] as used now, which restarts its idle timer. */
    fun touch(player: Player, station: PlacedStation) {
        station.lastUsed = player.currentMapClock
    }

    /** [canUse], marking the station used when it is. */
    private fun allowed(player: Player, station: PlacedStation): Boolean =
        canUse(player, station).also { if (it) touch(player, station) }

    override fun refusal(player: Player, station: CoordGrid): String? {
        val placed = stationAt(station) ?: return null
        return if (allowed(player, placed)) null else REFUSAL
    }

    override fun fast(player: Player, station: CoordGrid): Boolean =
        stationAt(station)?.let { allowed(player, it) } == true

    override fun bankLinked(player: Player, station: CoordGrid): Boolean =
        stationAt(station)?.let { allowed(player, it) } == true

    /**
     * Sets [kind] up next to [owner], taking down whatever station they had before.
     *
     * @return the new station, or `null` if there was no room for it.
     */
    fun place(owner: Player, kind: WorkshopStation): PlacedStation? {
        remove(owner, effect = false)
        val tile = freeTile(owner, kind.width) ?: return null
        val clock = owner.currentMapClock
        val station =
            if (kind == WorkshopStation.Sawmill) {
                val npc =
                    Npc(npcTypes[poh_npcs.sawmill_operator], tile).standFacing(Direction.South)
                if (!npcRegistry.add(npc).isSuccess()) {
                    return null
                }
                npc.facePlayer(owner)
                PlacedStation(owner, kind, tile, loc = null, npc = npc, lastUsed = clock)
            } else {
                val type = locTypes[checkNotNull(kind.loc)]
                val loc =
                    locRepo.add(
                        tile,
                        type,
                        Int.MAX_VALUE,
                        LocAngle.West,
                        LocShape.CentrepieceStraight,
                        collision = false,
                    )
                PlacedStation(owner, kind, tile, loc = loc, npc = null, lastUsed = clock).also {
                    byTile[tile] = it
                }
            }
        byOwner[owner] = station
        worldRepo.spotanimMap(PocketWorkshopSpotanims.open, tile)
        worldQueues.add(CHECK_INTERVAL) { check(owner, station) }
        return station
    }

    /** Every few ticks: packs the station away once it is idle, or its owner left or went. */
    private fun check(owner: Player, station: PlacedStation) {
        if (byOwner[owner] !== station) {
            return
        }
        if (owner.slotId == PathingEntity.INVALID_SLOT) {
            remove(owner, effect = false)
            return
        }
        val far =
            owner.coords.level != station.tile.level ||
                owner.coords.chebyshevDistance(station.tile) > MAX_DISTANCE
        val idle = owner.currentMapClock - station.lastUsed >= IDLE_TICKS
        if (far || idle) {
            remove(owner)
            owner.mes("Your ${station.kind.label.lowercase()} packs itself away.")
            return
        }
        worldQueues.add(CHECK_INTERVAL) { check(owner, station) }
    }

    /** Takes [owner]'s station down, if they have one. @return whether there was one. */
    fun remove(owner: Player, effect: Boolean = true): Boolean {
        val station = byOwner.remove(owner) ?: return false
        station.loc?.let {
            byTile.remove(station.tile)
            locRepo.del(it, Int.MAX_VALUE)
        }
        station.npc?.let {
            if (it.slotId != PathingEntity.INVALID_SLOT) {
                npcRegistry.del(it)
            }
        }
        if (effect) {
            worldRepo.spotanimMap(PocketWorkshopSpotanims.close, station.tile)
        }
        return true
    }

    /**
     * The nearest tile beside [owner] that a station [width] tiles wide fits on: walkable, not the
     * owner's own tile, and with no loc already in the station's slot.
     */
    private fun freeTile(owner: Player, width: Int): CoordGrid? {
        val origin = owner.coords
        for (radius in 1..MAX_RADIUS) {
            for ((dx, dz) in ring(radius)) {
                val tile = origin.translate(dx, dz)
                if (fits(tile, width, origin)) {
                    return tile
                }
            }
        }
        return null
    }

    private fun fits(tile: CoordGrid, width: Int, owner: CoordGrid): Boolean {
        for (x in 0 until width) {
            val part = tile.translate(x, 0)
            if (part == owner) {
                return false
            }
            if (collision[part.x, part.z, part.level] and BLOCKED != 0) {
                return false
            }
            if (locRepo.findAll(part).any { it.layer == STATION_LAYER }) {
                return false
            }
        }
        return true
    }

    /** The tiles at chebyshev distance [radius], sides before corners. */
    private fun ring(radius: Int): List<Pair<Int, Int>> {
        val tiles = ArrayList<Pair<Int, Int>>()
        for (d in 0..radius) {
            for (side in if (d == 0) listOf(0) else listOf(-d, d)) {
                tiles += -radius to side
                tiles += radius to side
                tiles += side to -radius
                tiles += side to radius
            }
        }
        return tiles.distinct()
    }

    companion object {
        const val REFUSAL = "This isn't your workshop."

        /** Five minutes. */
        const val IDLE_TICKS = 500
        const val MAX_DISTANCE = 15
        private const val CHECK_INTERVAL = 2

        /** How far out a station is looked for when the tiles beside the player are taken. */
        private const val MAX_RADIUS = 2

        private val STATION_LAYER = LocLayerConstants.of(LocShape.CentrepieceStraight.id)
        private const val BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
    }
}
