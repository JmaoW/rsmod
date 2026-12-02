package org.rsmod.api.cache.enricher.map.loc

import io.netty.buffer.ByteBuf
import org.openrs2.buffer.use
import org.openrs2.cache.Cache
import org.openrs2.crypto.SymmetricKey
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.map.loc.MapLocDefinition
import org.rsmod.api.cache.map.loc.MapLocListDecoder
import org.rsmod.api.cache.map.loc.MapLocListDefinition
import org.rsmod.api.cache.map.loc.MapLocListEncoder
import org.rsmod.api.cache.util.toInlineBuf
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.xtea.XteaMap
import org.rsmod.map.CoordGrid
import org.rsmod.map.square.MapSquareGrid
import org.rsmod.map.square.MapSquareKey

/** A static loc to add to (or take out of) the `l` file of the map square [coords] is in. */
public data class MapLocSpawn(
    val id: Int,
    val coords: CoordGrid,
    val shape: LocShape,
    val angle: LocAngle,
) {
    internal val square: MapSquareKey
        get() = MapSquareKey.from(coords)

    internal fun packed(): Long {
        val localX = coords.x and (MapSquareGrid.LENGTH - 1)
        val localZ = coords.z and (MapSquareGrid.LENGTH - 1)
        val packedCoords = (coords.level shl 12) or (localX shl 6) or localZ
        val attributes = (shape.id shl 2) or angle.id
        return MapLocDefinition(id, packedCoords, attributes).packed
    }
}

/**
 * Adds static locs to, and takes them out of, the `l` files of a cache. The client draws every loc
 * in its own map files across the whole scene, but a loc spawned by the server only once the player
 * is a few zones away (and never one on a level above the player's: the Kourend statue's pieces in
 * the centre of Kourend have to come from the map files to be seen from the ground).
 */
public object MapLocEnricher {
    public fun encodeAll(
        cache: Cache,
        spawns: List<MapLocSpawn>,
        xteaMap: XteaMap,
        removals: List<MapLocSpawn> = emptyList(),
    ) {
        val squares = (spawns.map { it.square } + removals.map { it.square }).toSet()
        for (square in squares) {
            val definition = read(cache, square, xteaMap)
            for (removal in removals.filter { it.square == square }) {
                definition.spawns.rem(removal.packed())
            }
            for (spawn in spawns.filter { it.square == square }) {
                val added = spawn.packed()
                if (added !in definition.spawns) {
                    definition.spawns.add(added)
                }
            }
            MapLocListEncoder.encodeAll(cache, mapOf(square to definition), xteaMap)
        }
    }

    /** Whether the map files of [cache] already hold [loc]. */
    public fun contains(cache: Cache, loc: MapLocSpawn, xteaMap: XteaMap): Boolean =
        loc.packed() in read(cache, loc.square, xteaMap).spawns

    private fun read(cache: Cache, square: MapSquareKey, xteaMap: XteaMap): MapLocListDefinition {
        val group = "l${square.x}_${square.z}"
        val keyArray = xteaMap[square] ?: error("Missing xtea key for map square $group")
        val key = SymmetricKey.fromIntArray(keyArray)
        val buf = cache.read(Js5Archives.MAPS, group, file = 0, key).use(ByteBuf::toInlineBuf)
        return MapLocListDecoder.decode(buf)
    }
}
