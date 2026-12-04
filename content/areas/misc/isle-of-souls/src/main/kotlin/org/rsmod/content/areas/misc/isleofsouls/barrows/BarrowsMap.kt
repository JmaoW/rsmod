package org.rsmod.content.areas.misc.isleofsouls.barrows

import kotlin.random.Random
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid

/**
 * The Barrows, where they really are: the mounds east of Mort'ton and the crypt beneath them, read
 * from the cache's own map with `tools/dungeons/census.py` and `collision.py`. The map is the
 * cache's untouched; the isle only adds a boat to it, a wall of blocked tiles round the hill and
 * the scripts.
 */
object BarrowsMap {
    /**
     * The hill inside its dry stone wall: the mounds and the walled lane at the north gate where
     * the boat and the Barrows teleport arrive. The wall rings it all; the gate itself is closed
     * with more of the same wall ([GATE_WALLS]), so the only ways off are Cyreg and teleports.
     */
    val HILL_WEST = CoordGrid(3545, 3265, 0)
    val HILL_EAST = CoordGrid(3584, 3311, 0)

    /** Where the boat and the Barrows teleport put a player, and where Cyreg waits beside it. */
    val ARRIVAL = CoordGrid(3565, 3307, 0)
    val CYREG = CoordGrid(3565, 3308, 0)

    /** A spade that lies by the arrival and comes back after it is taken. */
    val SPADE = CoordGrid(3568, 3306, 0)

    /**
     * The tiles just outside the gate's pillars (3564/3566, 3311) that get a piece of the hill's
     * own dry stone wall on their south edge, closing the gap between the pillars.
     */
    val GATE_WALLS =
        listOf(CoordGrid(3564, 3312, 0), CoordGrid(3565, 3312, 0), CoordGrid(3566, 3312, 0))

    /** The crypt and its tunnels, every level. */
    const val CRYPT_WEST_X = 3520
    const val CRYPT_EAST_X = 3583
    const val CRYPT_SOUTH_Z = 9664
    const val CRYPT_NORTH_Z = 9727

    /** The tunnels are on level 0 of the crypt map; the brothers' chambers are on level 3. */
    const val CHAMBER_LEVEL = 3

    /** The chest, in the middle room. */
    val CHEST = CoordGrid(3551, 9695, 0)

    /** Where the island's boat takes players back to, and where Cyreg stands on the isle. */
    val ISLE_BOAT = CoordGrid(2335, 2890, 0)
    val ISLE_CYREG = CoordGrid(2334, 2891, 0)
    val ISLE_RETURN = CoordGrid(2333, 2891, 0)

    fun isOnHill(coords: CoordGrid): Boolean =
        coords.level == 0 &&
            coords.x in HILL_WEST.x..HILL_EAST.x &&
            coords.z in HILL_WEST.z..HILL_EAST.z

    fun isUnderground(coords: CoordGrid): Boolean =
        coords.x in CRYPT_WEST_X..CRYPT_EAST_X && coords.z in CRYPT_SOUTH_Z..CRYPT_NORTH_Z

    fun isInBarrows(coords: CoordGrid): Boolean = isOnHill(coords) || isUnderground(coords)

    /**
     * The tile south of each corner room's ladder (3534/3568, 9712/9678): where the hidden tunnel
     * lets a player out, as tsps has it.
     */
    val CORNER_ARRIVALS =
        listOf(
            CoordGrid(3534, 9711, 0), // north-west
            CoordGrid(3568, 9711, 0), // north-east
            CoordGrid(3534, 9677, 0), // south-west
            CoordGrid(3568, 9677, 0), // south-east
        )

    /** Where the tunnel's brother rises when the chest is opened before he is dead (tsps). */
    val CHEST_BROTHER = CoordGrid(3550, 9694, 0)

    /** The rooms: 0 NW, 1 N, 2 NE, 3 W, 4 centre, 5 E, 6 SW, 7 S, 8 SE. */
    const val CENTRE_ROOM = 4
    val CORNER_ROOMS = listOf(0, 2, 6, 8)

    /** The room a tunnel tile is in (a corridor counts as the nearest room). */
    fun roomOf(coords: CoordGrid): Int {
        val col =
            when {
                coords.x < 3543 -> 0
                coords.x < 3560 -> 1
                else -> 2
            }
        val row =
            when {
                coords.z >= 9703 -> 0
                coords.z >= 9686 -> 1
                else -> 2
            }
        return row * 3 + col
    }
}

/**
 * One of the six brothers: his mound, his crypt, and the gear he guards. The mounds, the tiles the
 * dig and the stairs lead to and where each brother rises are tsps's (recorded from the real game).
 */
enum class Brother(
    val title: String,
    /** The mound's dig area. */
    val moundX: IntRange,
    val moundZ: IntRange,
    /** Where his crypt's staircase leads up to, on the mound. */
    val surface: CoordGrid,
    /** Where the dig lands: the foot of his crypt's staircase. */
    val arrival: CoordGrid,
    /** Where he rises when his sarcophagus is searched. */
    val spawn: CoordGrid,
    val sarcophagus: CoordGrid,
    val combatLevel: Int,
    val maxHit: Int,
    val attackRate: Int,
    val gear: String,
) {
    AHRIM(
        "Ahrim the Blighted",
        3562..3568,
        3285..3292,
        CoordGrid(3565, 3288, 0),
        CoordGrid(3557, 9703, 3),
        CoordGrid(3557, 9701, 3),
        CoordGrid(3555, 9698, 3),
        98,
        20,
        6,
        "ahrim",
    ),
    DHAROK(
        "Dharok the Wretched",
        3572..3578,
        3294..3301,
        CoordGrid(3574, 3297, 0),
        CoordGrid(3556, 9718, 3),
        CoordGrid(3553, 9716, 3),
        CoordGrid(3554, 9714, 3),
        115,
        29,
        7,
        "dharok",
    ),
    GUTHAN(
        "Guthan the Infested",
        3574..3584,
        3279..3285,
        CoordGrid(3577, 3282, 0),
        CoordGrid(3534, 9704, 3),
        CoordGrid(3540, 9705, 3),
        CoordGrid(3538, 9703, 3),
        115,
        24,
        5,
        "guthan",
    ),
    KARIL(
        "Karil the Tainted",
        3564..3568,
        3273..3278,
        CoordGrid(3566, 3275, 0),
        CoordGrid(3546, 9684, 3),
        CoordGrid(3549, 9685, 3),
        CoordGrid(3550, 9682, 3),
        98,
        20,
        4,
        "karil",
    ),
    TORAG(
        "Torag the Corrupted",
        3550..3556,
        3280..3284,
        CoordGrid(3554, 3282, 0),
        CoordGrid(3568, 9683, 3),
        CoordGrid(3568, 9688, 3),
        CoordGrid(3569, 9685, 3),
        115,
        23,
        5,
        "torag",
    ),
    VERAC(
        "Verac the Defiled",
        3553..3560,
        3294..3301,
        CoordGrid(3557, 3297, 0),
        CoordGrid(3578, 9706, 3),
        CoordGrid(3575, 9708, 3),
        CoordGrid(3573, 9705, 3),
        115,
        23,
        5,
        "verac",
    );

    val bit: Int
        get() = 1 shl ordinal

    /** Ahrim casts and Karil shoots from where they stand; the other four walk up and hit. */
    val ranged: Boolean
        get() = this == AHRIM || this == KARIL

    val type: NpcType
        get() =
            when (this) {
                AHRIM -> barrows_npcs.ahrim
                DHAROK -> barrows_npcs.dharok
                GUTHAN -> barrows_npcs.guthan
                KARIL -> barrows_npcs.karil
                TORAG -> barrows_npcs.torag
                VERAC -> barrows_npcs.verac
            }

    val stairsLoc: LocType
        get() =
            when (this) {
                AHRIM -> barrows_locs.stairs_ahrim
                DHAROK -> barrows_locs.stairs_dharok
                GUTHAN -> barrows_locs.stairs_guthan
                KARIL -> barrows_locs.stairs_karil
                TORAG -> barrows_locs.stairs_torag
                VERAC -> barrows_locs.stairs_verac
            }

    val sarcophagusLoc: LocType
        get() =
            when (this) {
                AHRIM -> barrows_locs.sarcophagus_ahrim
                DHAROK -> barrows_locs.sarcophagus_dharok
                GUTHAN -> barrows_locs.sarcophagus_guthan
                KARIL -> barrows_locs.sarcophagus_karil
                TORAG -> barrows_locs.sarcophagus_torag
                VERAC -> barrows_locs.sarcophagus_verac
            }

    /** Whether a spade used on [coords] digs into his crypt. */
    fun isMoundTile(coords: CoordGrid): Boolean =
        coords.level == 0 && coords.x in moundX && coords.z in moundZ

    /** The four pieces of his gear in the order head, weapon, body, legs. */
    fun gearPieces(): List<BarrowsPiece> = BarrowsPiece.entries.filter { it.brother == this }

    companion object {
        fun ofMound(coords: CoordGrid): Brother? = entries.firstOrNull { it.isMoundTile(coords) }

        /** The brother whose chamber [coords] is in (level 3 of the crypt). */
        fun ofChamber(coords: CoordGrid): Brother? {
            if (coords.level != BarrowsMap.CHAMBER_LEVEL) {
                return null
            }
            return entries
                .filter { it.sarcophagus.chebyshevDistance(coords) <= CHAMBER_REACH }
                .minByOrNull { it.sarcophagus.chebyshevDistance(coords) }
        }

        private const val CHAMBER_REACH = 14
    }
}

/**
 * The 24 pieces of Barrows gear. [fresh] is the repaired piece the chest gives out; its degraded
 * states are the same name with `_100`, `_75`, `_50`, `_25` and `_broken` after it.
 */
enum class BarrowsPiece(val brother: Brother, val slot: String) {
    AHRIM_HEAD(Brother.AHRIM, "head"),
    AHRIM_WEAPON(Brother.AHRIM, "weapon"),
    AHRIM_BODY(Brother.AHRIM, "body"),
    AHRIM_LEGS(Brother.AHRIM, "legs"),
    DHAROK_HEAD(Brother.DHAROK, "head"),
    DHAROK_WEAPON(Brother.DHAROK, "weapon"),
    DHAROK_BODY(Brother.DHAROK, "body"),
    DHAROK_LEGS(Brother.DHAROK, "legs"),
    GUTHAN_HEAD(Brother.GUTHAN, "head"),
    GUTHAN_WEAPON(Brother.GUTHAN, "weapon"),
    GUTHAN_BODY(Brother.GUTHAN, "body"),
    GUTHAN_LEGS(Brother.GUTHAN, "legs"),
    KARIL_HEAD(Brother.KARIL, "head"),
    KARIL_WEAPON(Brother.KARIL, "weapon"),
    KARIL_BODY(Brother.KARIL, "body"),
    KARIL_LEGS(Brother.KARIL, "legs"),
    TORAG_HEAD(Brother.TORAG, "head"),
    TORAG_WEAPON(Brother.TORAG, "weapon"),
    TORAG_BODY(Brother.TORAG, "body"),
    TORAG_LEGS(Brother.TORAG, "legs"),
    VERAC_HEAD(Brother.VERAC, "head"),
    VERAC_WEAPON(Brother.VERAC, "weapon"),
    VERAC_BODY(Brother.VERAC, "body"),
    VERAC_LEGS(Brother.VERAC, "legs");

    /** What the repair costs per point of wear: a helm 60, a weapon 100, a body 90, legs 80. */
    val repairRate: Int
        get() =
            when (slot) {
                "head" -> 60
                "weapon" -> 100
                "body" -> 90
                else -> 80
            }

    val fresh: String
        get() = "barrows_${brother.gear}_$slot"
}

/** The doors of the tunnels, grouped as the cache has them: a letter, and two tiles per door. */
object BarrowsDoors {
    /** One double door: both its leaves, and the letter whose varbit decides if it opens. */
    class Site(val letter: Char, val a: CoordGrid, val b: CoordGrid) {
        val index: Int
            get() = letter - 'a'

        fun contains(coords: CoordGrid): Boolean =
            coords.level == 0 &&
                (coords.x == a.x && coords.z == a.z || coords.x == b.x && coords.z == b.z)
    }

    private fun site(letter: Char, x1: Int, z1: Int, x2: Int, z2: Int) =
        Site(letter, CoordGrid(x1, z1, 0), CoordGrid(x2, z2, 0))

    val sites: List<Site> =
        listOf(
            site('a', 3534, 9718, 3535, 9718),
            site('a', 3568, 9718, 3569, 9718),
            site('b', 3528, 9677, 3528, 9678),
            site('b', 3528, 9711, 3528, 9712),
            site('c', 3534, 9705, 3535, 9705),
            site('c', 3534, 9701, 3535, 9701),
            site('d', 3541, 9711, 3541, 9712),
            site('d', 3545, 9711, 3545, 9712),
            site('e', 3551, 9705, 3552, 9705),
            site('e', 3551, 9701, 3552, 9701),
            site('f', 3558, 9711, 3558, 9712),
            site('f', 3562, 9711, 3562, 9712),
            site('g', 3568, 9705, 3569, 9705),
            site('g', 3568, 9701, 3569, 9701),
            site('h', 3575, 9677, 3575, 9678),
            site('h', 3575, 9711, 3575, 9712),
            site('i', 3541, 9694, 3541, 9695),
            site('i', 3545, 9694, 3545, 9695),
            site('j', 3558, 9694, 3558, 9695),
            site('j', 3562, 9694, 3562, 9695),
            site('k', 3534, 9688, 3535, 9688),
            site('k', 3534, 9684, 3535, 9684),
            site('l', 3551, 9688, 3552, 9688),
            site('l', 3551, 9684, 3552, 9684),
            site('m', 3568, 9688, 3569, 9688),
            site('m', 3568, 9684, 3569, 9684),
            site('n', 3541, 9677, 3541, 9678),
            site('n', 3545, 9677, 3545, 9678),
            site('o', 3558, 9677, 3558, 9678),
            site('o', 3562, 9677, 3562, 9678),
            site('p', 3534, 9671, 3535, 9671),
            site('p', 3568, 9671, 3569, 9671),
        )

    fun siteAt(coords: CoordGrid): Site? = sites.firstOrNull { it.contains(coords) }
}

/**
 * The tunnels' layout: which of the 16 corridors (the letters a to p) have unlocked doors. The
 * rooms are a 3 by 3 grid with the chest in the middle one; every corridor joins two rooms. A
 * layout always has a way from the room the player stands in to the middle room, and the way in is
 * always through the door where the pattern puzzle is.
 */
class BarrowsLayout(
    /** The corridors that are unlocked, by letter. */
    val unlocked: Set<Char>,
    /** The corridor into the middle room whose door holds the puzzle. */
    val puzzleDoor: Char,
    val startRoom: Int,
) {
    fun isUnlocked(letter: Char): Boolean = letter in unlocked

    companion object {
        /** Each corridor, with the two rooms it joins. */
        val EDGES: Map<Char, Pair<Int, Int>> =
            mapOf(
                'a' to (0 to 2),
                'b' to (0 to 6),
                'c' to (0 to 3),
                'd' to (0 to 1),
                'e' to (1 to 4),
                'f' to (1 to 2),
                'g' to (2 to 5),
                'h' to (2 to 8),
                'i' to (3 to 4),
                'j' to (4 to 5),
                'k' to (3 to 6),
                'l' to (4 to 7),
                'm' to (5 to 8),
                'n' to (6 to 7),
                'o' to (7 to 8),
                'p' to (6 to 8),
            )

        /** The four corridors into the middle room. */
        val CENTRE_EDGES = listOf('e', 'i', 'j', 'l')

        /**
         * A layout from [seed], as tsps makes one: a random tree of corridors joins all eight outer
         * rooms (so every one of them leads to every other), and one of the four corridors into the
         * middle room is the way in, held by the puzzle. [startRoom] is the corner the hidden
         * tunnel lets the player out in.
         */
        fun generate(seed: Int, startRoom: Int): BarrowsLayout {
            val random = Random(seed)
            val outer = EDGES.filterKeys { it !in CENTRE_EDGES }
            val connected = HashSet<Int>()
            connected += startRoom
            val open = HashSet<Char>()
            while (connected.size < OUTER_ROOMS) {
                val candidates =
                    outer.entries
                        .filter { (_, rooms) ->
                            (rooms.first in connected) != (rooms.second in connected)
                        }
                        .sortedBy { it.key }
                val (letter, rooms) = candidates[random.nextInt(candidates.size)]
                open += letter
                connected += rooms.first
                connected += rooms.second
            }
            val puzzle = CENTRE_EDGES[random.nextInt(CENTRE_EDGES.size)]
            open += puzzle
            return BarrowsLayout(open, puzzle, startRoom)
        }

        private const val OUTER_ROOMS = 8

        /** A layout's value as the varp keeps it: the seed above 4 bits, the start room below. */
        fun encode(seed: Int, startRoom: Int): Int = (seed shl 4) or startRoom

        fun seedOf(encoded: Int): Int = encoded ushr 4

        fun startRoomOf(encoded: Int): Int = encoded and 0xF
    }
}

/** What the chest gives, and how much of it (OSRS Wiki, "Chest (Barrows)"). */
object BarrowsLoot {
    /** The most reward potential the crypt creatures can add; the brothers add 2 each beyond it. */
    const val MAX_POINTS = 1000

    /** Reward potential: monsters' levels (capped) and 2 for each brother killed. */
    fun potential(points: Int, brothersKilled: Int): Int =
        minOf(points, MAX_POINTS) + 2 * brothersKilled

    /** The chance of a Barrows item on one roll is 1 in this, with [brothers] killed. */
    fun uniqueOdds(brothers: Int): Int = 450 - 58 * brothers

    /** The rolls the chest makes: one, and one more for each brother killed. */
    fun rolls(brothers: Int): Int = (brothers + 1).coerceAtMost(7)

    /**
     * A row of the main table: the reward potential it starts at, its size, and how many of its
     * item a roll that lands on it gives. [amount] takes the zero based roll (`value - 1`), so the
     * deeper into the table a roll lands the more it gives (tsps's table, after the wiki).
     */
    class Row(
        val obj: () -> ObjType,
        val from: Int,
        val width: Int,
        val amount: (roll: Int, random: Random) -> Int,
    ) {
        val to: Int
            get() = from + width - 1
    }

    val ROWS: List<Row> =
        listOf(
            Row({ barrows_objs.coins }, 1, 380) { roll, random ->
                maxOf(2, roll * 2 + random.nextInt(17))
            },
            Row({ barrows_objs.mind_rune }, 381, 125) { roll, _ -> roll * 2 / 3 },
            Row({ barrows_objs.chaos_rune }, 506, 125) { roll, _ -> roll * 2 / 9 },
            Row({ barrows_objs.death_rune }, 631, 125) { roll, _ -> roll / 9 },
            Row({ barrows_objs.blood_rune }, 756, 125) { roll, _ -> roll / 20 },
            Row({ barrows_objs.bolt_rack }, 881, 125) { roll, _ -> roll / 25 },
            Row({ barrows_objs.loop_half }, 1006, 3) { _, _ -> 1 },
            Row({ barrows_objs.tooth_half }, 1009, 3) { _, _ -> 1 },
            Row({ barrows_objs.dragon_med_helm }, 1012, 1) { _, _ -> 1 },
        )

    /** The row a roll of [value] (1 to the player's potential) lands on. */
    fun rowOf(value: Int): Row? = ROWS.firstOrNull { value in it.from..it.to }

    /** How many of its row's item a roll of [value] (1 to the potential) gives. */
    fun quantity(value: Int, random: Random): Int {
        val row = rowOf(value) ?: return 0
        return row.amount(value - 1, random)
    }

    /** A chest roll's chance of an elite clue: 1 in this (tsps), at most one a chest. */
    const val ELITE_CLUE_ODDS = 200
}
