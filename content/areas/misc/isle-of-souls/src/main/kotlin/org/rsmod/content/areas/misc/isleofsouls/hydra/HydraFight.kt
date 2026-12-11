package org.rsmod.content.areas.misc.isleofsouls.hydra

import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.map.CoordGrid

/** The Hydra's two basic attack styles. */
enum class HydraStyle {
    Ranged,
    Magic;

    val other: HydraStyle
        get() = if (this == Ranged) Magic else Ranged
}

/** What a phase's special does. */
enum class HydraSpecial {
    Poison,
    Lightning,
    Fire,
}

/** The three chemical vents, by colour. */
enum class HydraVent {
    Red,
    Green,
    Blue,
}

/**
 * The four phases (OSRS Wiki, "Alchemical Hydra/Strategies"; tsps `alchemical-hydra.json`): the
 * vent that takes the phase's shield, its special, the share of its hitpoints it changes form at,
 * and the ticks its change takes (rsprox: 2 out of serpentine, 1 out of electric, 2 out of flame).
 */
enum class HydraPhase(
    val vent: HydraVent?,
    val special: HydraSpecial,
    val quartersLeft: Int,
    val transitionTicks: Int,
) {
    Serpentine(HydraVent.Red, HydraSpecial.Poison, 3, 2),
    Electric(HydraVent.Green, HydraSpecial.Lightning, 2, 1),
    Flame(HydraVent.Blue, HydraSpecial.Fire, 1, 2),
    Enraged(null, HydraSpecial.Poison, 0, 0);

    val next: HydraPhase?
        get() = entries.getOrNull(ordinal + 1)

    /** It changes form once its hitpoints are at or below this (75%, 50% and 25% of [base]). */
    fun threshold(base: Int): Int = base * quartersLeft / 4

    /** This phase's max hit and number of heads for [style] (Wiki infobox; heads from rsprox). */
    fun hits(style: HydraStyle): HydraHits =
        when (this) {
            Serpentine -> HydraHits(17, 2)
            Electric -> if (style == HydraStyle.Ranged) HydraHits(35, 1) else HydraHits(17, 2)
            Flame -> HydraHits(35, 1)
            Enraged -> HydraHits(55, 1)
        }
}

data class HydraHits(val max: Int, val heads: Int) {
    /** The Wiki's empowered max hits: 17 becomes 26, 35 becomes 52, the enraged 55 stays. */
    val empoweredMax: Int
        get() =
            when (max) {
                17 -> 26
                35 -> 52
                else -> max
            }
}

/** A puddle of acid on one tile: it hurts from [from] until [until] (ticks of the fight). */
class HydraPool(val tile: CoordGrid, val from: Int, val until: Int)

/** A lightning current: [target] is who it closes in on. It is shown [shown] times so far. */
class HydraCurrent(var x: Int, var z: Int, val level: Int, val at: Int, val target: Player?) {
    var shown = 0
}

/** A tile on fire: it scorches from [activeAt] on, until the fires go. */
class HydraFlame(val tile: CoordGrid, val activeAt: Int)

/** The last breath of the flame special, following [target] for a while. */
class HydraTracker(var x: Int, var z: Int, val level: Int, val until: Int, val target: Player)

/** A burn left by the fire: 5 every 5 ticks, five times. */
class HydraBurn(val since: Int) {
    var hits = 0
}

enum class FireStage {
    Walk,
    Breath,
}

/** The flame special while it runs. */
class HydraFireSpecial(var stage: FireStage, val target: Player, var since: Int) {
    var diagonal: String = "NW"
}

/**
 * One Alchemical Hydra's fight: its phase, its attack count, its shield, and its specials' state.
 * The ticks here ([tick]) are the fight's own count, from its spawn. [AlchemicalHydra] runs it.
 */
class HydraFight(val boss: Npc, firstStyle: HydraStyle) {
    var phase = HydraPhase.Serpentine

    /** Attacks this phase, specials included (the special's place in the count). */
    var attacks = 0

    /** Basic attacks in the current style; the count carries over a phase change (rsprox). */
    var basics = 0
    var style = firstStyle

    var shielded = true
    var empowered = false

    var tick = 0

    /** The fight tick its change of form ends, while it changes. */
    var transitionUntil = 0

    /** The map clock of its next attack. */
    var attackAt = 0

    /** The map clock of its first attack: the fight duration counts from it. */
    var firstAttackClock = -1

    var target: Player? = null

    val pools = ArrayList<HydraPool>()
    val currents = ArrayList<HydraCurrent>()
    val waitingCurrents = ArrayList<HydraCurrent>()
    var lightningSpreadsAt = NONE

    var fire: HydraFireSpecial? = null
    val flames = ArrayList<HydraFlame>()
    val trackers = ArrayList<HydraTracker>()

    /** The fight tick the flame phase's blockers go; 0 while there are none. */
    var blockedUntil = 0
    var blockedAt: CoordGrid? = null
    val burns = WeakHashMap<Player, HydraBurn>()
    val lastTiles = WeakHashMap<Player, CoordGrid>()

    var stopped = false

    val enraged: Boolean
        get() = phase == HydraPhase.Enraged

    val transitioning: Boolean
        get() = tick < transitionUntil

    /** Fires from the flame phase still burning (their blockers stand). */
    val firesBurning: Boolean
        get() = blockedUntil > tick

    /**
     * What the count says comes next: the special on a phase's 4th attack and every 10th after it
     * (nine basic attacks between, rsprox), else a basic attack: three a style, enraged it
     * alternates every attack.
     */
    fun nextAttack(): HydraStyle? {
        val n = attacks + 1
        if (n == SPECIAL_AT || (n > SPECIAL_AT && (n - SPECIAL_AT) % SPECIAL_EVERY == 0)) {
            return null
        }
        if (enraged) {
            return style.other
        }
        return if (basics >= STYLE_SWITCH_EVERY) style.other else style
    }

    /**
     * Counts an attack ([kind] `null` for the special). Returns whether the heads should sway 3
     * ticks from now (after the third attack of a style, outside the enraged form).
     */
    fun counted(kind: HydraStyle?): Boolean {
        attacks++
        if (kind == null) {
            return false
        }
        if (kind != style) {
            basics = 0
        }
        style = kind
        basics++
        return !enraged && basics == STYLE_SWITCH_EVERY
    }

    /** The damage a hit of [damage] does, after the shield (a quarter while shielded). */
    fun reduce(damage: Int): Int =
        if (!shielded || enraged) damage else damage * SHIELD_KEEPS / SHIELD_OF

    /** This phase's hits for [style], with the empowered max if it is empowered. */
    fun hitsOf(style: HydraStyle): HydraHits {
        val row = phase.hits(style)
        return if (empowered) row.copy(max = row.empoweredMax) else row
    }

    /** Forgets every pool, current, fire, tracker and burn. */
    fun clearHazards() {
        pools.clear()
        currents.clear()
        waitingCurrents.clear()
        lightningSpreadsAt = NONE
        flames.clear()
        trackers.clear()
        burns.clear()
        fire = null
    }

    companion object {
        const val NONE = Int.MIN_VALUE

        const val SPECIAL_AT = 4
        const val SPECIAL_EVERY = 10
        const val STYLE_SWITCH_EVERY = 3
        const val SWITCH_ANIM_DELAY = 3

        const val SHIELD_KEEPS = 1
        const val SHIELD_OF = 4

        const val SIZE = 6

        /** Compass steps, and each diagonal's two sides: clockwise first (rsprox). */
        val STEPS: Map<String, Pair<Int, Int>> =
            mapOf(
                "N" to (0 to 1),
                "NE" to (1 to 1),
                "E" to (1 to 0),
                "SE" to (1 to -1),
                "S" to (0 to -1),
                "SW" to (-1 to -1),
                "W" to (-1 to 0),
                "NW" to (-1 to 1),
            )
        val SIDES: Map<String, Pair<String, String>> =
            mapOf(
                "NW" to ("N" to "W"),
                "NE" to ("E" to "N"),
                "SE" to ("S" to "E"),
                "SW" to ("W" to "S"),
            )

        private val OCTANTS = listOf("E", "NE", "N", "NW", "W", "SW", "S", "SE")

        /**
         * Where each head launches from, from its south-west tile, by the way it faces the target
         * (tsps, rsprox): magic from the head 45 degrees to its left, ranged 45 to its right.
         */
        private val HEADS: Map<String, Pair<Pair<Int, Int>, Pair<Int, Int>>> =
            mapOf(
                "N" to ((1 to 4) to (4 to 4)),
                "NE" to ((3 to 5) to (5 to 3)),
                "E" to ((4 to 4) to (4 to 1)),
                "SE" to ((5 to 2) to (3 to 0)),
                "S" to ((4 to 1) to (1 to 1)),
                "SW" to ((2 to 0) to (0 to 2)),
                "W" to ((1 to 1) to (1 to 4)),
                "NW" to ((0 to 3) to (2 to 5)),
            )

        /** The way a 6x6 at [sw] faces [target], as one of eight from its middle. */
        fun facing(sw: CoordGrid, target: CoordGrid): String {
            val half = (SIZE - 1) / 2.0
            val dx = target.x - (sw.x + half)
            val dz = target.z - (sw.z + half)
            if (dx == 0.0 && dz == 0.0) {
                return "S"
            }
            val octant = (atan2(dz, dx) / (Math.PI / 4)).roundToInt()
            return OCTANTS[(octant + 8) % 8]
        }

        /**
         * The tiles [heads] heads of [style] launch from; a second is pulled into the inner 4x4.
         */
        fun launchTiles(
            sw: CoordGrid,
            style: HydraStyle,
            target: CoordGrid,
            heads: Int,
        ): List<CoordGrid> {
            val row = HEADS.getValue(facing(sw, target))
            val (x, z) = if (style == HydraStyle.Magic) row.first else row.second
            val first = sw.translate(x, z)
            if (heads < 2) {
                return listOf(first)
            }
            return listOf(first, sw.translate(x.coerceIn(1, 4), z.coerceIn(1, 4)))
        }

        /** A flight's end cycle: 40 + 5 a tile from its south-west tile (rsprox, 2,786 flights). */
        fun flightEnd(sw: CoordGrid, target: CoordGrid): Int =
            FLIGHT_END_BASE + FLIGHT_END_PER_TILE * chebyshev(sw, target)

        /**
         * The tick its hit lands: the flight's whole ticks (an 85-cycle flight hits on the 2nd).
         */
        fun hitDelay(end: Int): Int = maxOf(1, end / CYCLES_PER_TICK)

        /** Chebyshev distance from [tile] to a 6x6 at [sw] (0 inside it). */
        fun distanceToFootprint(sw: CoordGrid, tile: CoordGrid): Int {
            val dx = maxOf(sw.x - tile.x, 0, tile.x - (sw.x + SIZE - 1))
            val dz = maxOf(sw.z - tile.z, 0, tile.z - (sw.z + SIZE - 1))
            return maxOf(dx, dz)
        }

        /** [tile]'s diagonal from the middle of a 6x6 at [sw]: NW, NE, SE or SW. */
        fun diagonalTo(sw: CoordGrid, tile: CoordGrid): String {
            val half = (SIZE - 1) / 2.0
            val north = tile.z >= sw.z + half
            val east = tile.x >= sw.x + half
            return (if (north) "N" else "S") + (if (east) "E" else "W")
        }

        /**
         * The tiles of a wall of fire out of one side of a 6x6 at [sw]: [WALL_WIDTH] wide (its
         * inner columns or rows) and [WALL_LENGTH] long, row by row away from it.
         */
        fun wallRows(sw: CoordGrid, direction: String): List<List<CoordGrid>> {
            val (dx, dz) = STEPS.getValue(direction)
            return (0 until WALL_LENGTH).map { k ->
                (1..WALL_WIDTH).map { w ->
                    val x =
                        when {
                            dx == 0 -> sw.x + w
                            dx > 0 -> sw.x + SIZE + k
                            else -> sw.x - 1 - k
                        }
                    val z =
                        when {
                            dz == 0 -> sw.z + w
                            dz > 0 -> sw.z + SIZE + k
                            else -> sw.z - 1 - k
                        }
                    CoordGrid(x, z, sw.level)
                }
            }
        }

        /** Where the tracking fire starts: the tile off the 6x6's corner on [direction]. */
        fun trackerStart(sw: CoordGrid, direction: String): CoordGrid {
            val (dx, dz) = STEPS.getValue(direction)
            val x = if (dx > 0) sw.x + SIZE else sw.x - 1
            val z = if (dz > 0) sw.z + SIZE else sw.z - 1
            return CoordGrid(x, z, sw.level)
        }

        fun chebyshev(a: CoordGrid, b: CoordGrid): Int = maxOf(abs(a.x - b.x), abs(a.z - b.z))

        fun step(from: Int, to: Int): Int = (to - from).sign

        const val FLIGHT_END_BASE = 40
        const val FLIGHT_END_PER_TILE = 5
        const val CYCLES_PER_TICK = 30
        const val WALL_WIDTH = 4
        const val WALL_LENGTH = 8
    }
}
