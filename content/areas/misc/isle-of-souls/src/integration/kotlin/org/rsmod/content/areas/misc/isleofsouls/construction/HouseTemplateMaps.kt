package org.rsmod.content.areas.misc.isleofsouls.construction

import java.nio.file.Paths
import org.openrs2.cache.Cache
import org.openrs2.cache.Store
import org.openrs2.crypto.SymmetricKey
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.map.GameMapBuilder
import org.rsmod.api.cache.map.GameMapDecoder
import org.rsmod.api.cache.map.loc.MapLocListDecoder
import org.rsmod.api.cache.map.tile.MapTileDecoder
import org.rsmod.api.cache.util.toInlineBuf
import org.rsmod.game.map.LocZoneStorage
import org.rsmod.game.map.xtea.XteaMap
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.square.MapSquareKey
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * Game tests start with an empty map. A house is copied from the room templates in the cache, so
 * this loads just the map squares those templates are in: their collision and their locs.
 */
object HouseTemplateMaps {
    fun load(
        data: ConstructionData,
        xtea: XteaMap,
        collision: CollisionFlagMap,
        locZones: LocZoneStorage,
        locTypes: LocTypeList,
    ) {
        val chunks =
            data.rooms.map { it.chunk } +
                listOf(data.groundFiller, data.basementFiller, data.blankFiller)
        val squares =
            data.styles
                .flatMap { style ->
                    chunks.map {
                        MapSquareKey((it.chunkX + style.chunkOffsetX) shr 3, it.chunkZ shr 3)
                    }
                }
                .toSet()
        val builder = GameMapBuilder()
        // The tests run in the server's folder: its game cache, as the server opens it.
        // Closing the cache closes its store as well.
        val store = Store.open(Paths.get(".data", "cache", "game"))
        Cache.open(store).use { cache ->
            readSquares(cache, squares, xtea, collision, locTypes, builder)
        }
        for ((zone, zoneBuilder) in builder.zoneBuilders) {
            locZones.mapLocs[zone] = zoneBuilder.build()
        }
    }

    private fun readSquares(
        cache: Cache,
        squares: Set<MapSquareKey>,
        xtea: XteaMap,
        collision: CollisionFlagMap,
        locTypes: LocTypeList,
        builder: GameMapBuilder,
    ) {
        for (square in squares) {
            val name = "${square.x}_${square.z}"
            val keys = xtea[square] ?: continue
            val mapBuf = cache.read(Js5Archives.MAPS, "m$name", 0)
            val locBuf = cache.read(Js5Archives.MAPS, "l$name", 0, SymmetricKey.fromIntArray(keys))
            // Turning a buffer inline releases it.
            val map = MapTileDecoder.decode(mapBuf.toInlineBuf())
            val locs = MapLocListDecoder.decode(locBuf.toInlineBuf())
            GameMapDecoder.putMaps(collision, square, map)
            GameMapDecoder.putLocs(builder, collision, locTypes, square, map, locs)
        }
    }
}
