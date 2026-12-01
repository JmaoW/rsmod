package org.rsmod.api.music

import it.unimi.dsi.fastutil.ints.Int2ObjectMap
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.map.CoordGrid

/**
 * Which music area a tile is in, and which tracks that area plays.
 *
 * The data is the OSRS Wiki's music maps through tsps (see `tools/music/convert_music_areas.py`):
 * 612 areas, each a list of song ids, painted tile by tile per level and 64x64 region. These are not
 * engine areas (those are packed by `packCache` and limited to five per key).
 *
 * Coordinates of instances must be normalized to the map they copy before asking.
 */
@Singleton
public class MusicMap @Inject constructor(private val repo: MusicRepository) {
    private lateinit var areaTracks: Array<IntArray>
    private lateinit var areaMusic: Array<List<Music>?>
    private lateinit var regionRuns: Int2ObjectMap<String>
    private val regionTiles = Int2ObjectOpenHashMap<ShortArray>()

    /** Song ids in the map that have no row in the music table (logged once by the loader). */
    public var unknownTracks: Int = 0
        private set

    public fun load() {
        val input =
            MusicMap::class.java.getResourceAsStream("music_areas.txt")
                ?: error("Resource not found: music_areas.txt")
        val tracks = ArrayList<IntArray>()
        val runs = Int2ObjectOpenHashMap<String>()
        input.bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.isEmpty() || line.startsWith("#")) continue
                val parts = line.split('\t')
                when (parts[0]) {
                    "A" -> tracks += parts[1].split(',').map(String::toInt).toIntArray()
                    "R" -> runs[regionKey(parts[1].toInt(), parts[2].toInt())] = parts[3]
                }
            }
        }
        areaTracks = tracks.toTypedArray()
        areaMusic = arrayOfNulls(areaTracks.size)
        regionRuns = runs
        regionTiles.clear()
        unknownTracks = areaTracks.sumOf { ids -> ids.count { repo.forMidi(it) == null } }
    }

    /** The music area index at [coords], or -1 when it has none (upper levels use the ground). */
    public fun areaAt(coords: CoordGrid): Int {
        val area = areaAt(coords.level, coords.x, coords.z)
        if (area == -1 && coords.level > 0) {
            return areaAt(0, coords.x, coords.z)
        }
        return area
    }

    private fun areaAt(level: Int, x: Int, z: Int): Int {
        val region = (x shr 6 shl 8) or (z shr 6)
        val tiles = tilesOf(level, region) ?: return -1
        return tiles[((z and 63) shl 6) or (x and 63)].toInt()
    }

    /** The playable tracks of [area], in file order. */
    public fun tracksOf(area: Int): List<Music> {
        areaMusic[area]?.let { return it }
        val music = areaTracks[area].asList().mapNotNull(repo::forMidi).distinct()
        areaMusic[area] = music
        return music
    }

    private fun tilesOf(level: Int, region: Int): ShortArray? {
        val key = regionKey(level, region)
        regionTiles[key]?.let { return it }
        val runs = regionRuns[key] ?: return null
        val tiles = ShortArray(TILES_PER_REGION)
        var next = 0
        for (run in runs.split(',')) {
            val star = run.indexOf('*')
            val id = if (star == -1) run else run.substring(0, star)
            val count = if (star == -1) 1 else run.substring(star + 1).toInt()
            val value: Short = if (id == "-") -1 else id.toShort()
            tiles.fill(value, next, next + count)
            next += count
        }
        check(next == TILES_PER_REGION) { "Music region $region level $level has $next tiles" }
        regionTiles[key] = tiles
        return tiles
    }

    private fun regionKey(level: Int, region: Int): Int = (level shl 16) or region

    private companion object {
        const val TILES_PER_REGION = 64 * 64
    }
}
