package org.rsmod.content.areas.misc.isleofsouls.kalphite

import jakarta.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.config.refs.headbars
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.headbar.HeadbarType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** Her magic in flight at [target]: whether it hurts is decided as it lands, at [landsAt]. */
class EchoKalphiteBolt(val target: Player, val landsAt: Int)

/** One strike of her special: the tiles it hits at [at]. */
class EchoKalphiteStrike(val at: Int, val tiles: Set<CoordGrid>)

/** The Echo's fight on top of [KalphiteFight]: her special and her magic in flight. */
class EchoKalphiteFight {
    /** Ticks of charge in her special bar, up to [EchoKalphiteQueen.CHARGE_TICKS]. */
    var charge = 0

    /** The strikes of the special she is casting, in order; empty when she is not casting one. */
    val strikes = ArrayList<EchoKalphiteStrike>()

    /** How many strikes the special has made so far (phase 2 aims each one as it is cast). */
    var struck = 0

    /** The tick the special started, or -1. */
    var specialAt = -1

    val bolts = ArrayList<EchoKalphiteBolt>()

    /** The fill last sent for her special bar, so it is only sent again when it changes. */
    var shownFill = -1
    var shownAt = Int.MIN_VALUE

    val casting: Boolean
        get() = specialAt >= 0
}

/**
 * The Kalphite Queen (Echo), the Desert echo boss of Raging Echoes (OSRS Wiki, "Kalphite Queen
 * (Echo)", the page as it stood when the league ended). Players carrying the Desert echo orb choose
 * her at the chamber's rope; she has a chamber of her own, the same room as the Kalphite Queen's
 * but with no workers. She has the Kalphite Queen's two forms and molt ([KalphiteQueen]), with 561
 * hitpoints each, and a fight that can be done without taking damage:
 * - Her ranged and magic never miss, but the right protection prayer stops them. Her **magic** (an
 *   orb charging round her mouth) is decided when it lands, not when she casts it, so a player can
 *   switch to Protect from Magic while it flies; landing on a player not praying magic it hits up
 *   to [MAGIC_MAX] and drains [MAGIC_PRAYER_DRAIN] prayer points.
 * - **Crawling:** melee (up to [MELEE_MAX]) or magic while her target is beside her. Anywhere else
 *   she walks towards them and punishes the distance with a **piercing spine** that ignores prayer
 *   ([PUNISH_MIN] to [PUNISH_MAX]).
 * - **Airborne:** ranged (up to [RANGED_MAX]) or magic from any distance up to [AIRBORNE_REACH];
 *   further away, the piercing spine.
 * - **Her special:** a bar under her health bar fills over [CHARGE_TICKS] ticks of fighting; when
 *   it is full she screeches "Bzzzz!" and calls lightning, each tile up to [LIGHTNING_MAX]:
 *   crawling, five strikes [STRIKE_GAP] ticks apart that alternate between the ground round her
 *   ([RING_REACH] tiles out) and the ground under her, starting round her; airborne, six 3-wide
 *   lines out from her middle towards her target, [STRIKE_GAP] ticks apart, each aimed as it is
 *   cast (the tile in her middle is safe). She does not attack while she casts.
 */
class EchoKalphiteQueen
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    players: PlayerList,
    random: GameRandom,
    worldRepo: WorldRepository,
    attacks: NpcAttacks,
    objTypes: ObjTypeList,
) :
    KalphiteQueen(
        instances,
        npcRepo,
        npcTypes,
        interactions,
        collision,
        mapClock,
        players,
        random,
        worldRepo,
        attacks,
        objTypes,
    ) {
    override val instanceType: TeamInstanceType
        get() = EchoKalphiteInstance.type

    override val crawlingType: NpcType
        get() = echo_kalphite_npcs.crawling

    override val airborneType: NpcType
        get() = echo_kalphite_npcs.airborne

    override val emergeSpotanim: SpotanimType
        get() = echo_kalphite_spotanims.emerge

    override val hatchesWorkers: Boolean
        get() = false

    override fun startPlayer(player: Player) {
        player.softTimer(kalphite_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
    }

    override fun onBossSpawned(run: KalphiteRun, fight: KalphiteFight) {
        fight.echo = EchoKalphiteFight()
    }

    /** The molt ends whatever she was doing: the second form starts with an empty bar. */
    override fun onMolt(run: KalphiteRun, fight: KalphiteFight) {
        val echo = fight.echo ?: return
        echo.charge = 0
        echo.strikes.clear()
        echo.struck = 0
        echo.specialAt = -1
        echo.bolts.clear()
        echo.shownFill = -1
    }

    // The fight -------------------------------------------------------------------------------

    override fun act(run: KalphiteRun, fight: KalphiteFight, now: Int) {
        val boss = fight.boss
        val echo = fight.echo ?: return
        if (
            isAirborne(boss) &&
                fight.airborneSince != NOT_AIRBORNE &&
                now - fight.airborneSince >= AIRBORNE_TIMEOUT
        ) {
            boss.resetTransmog()
            fight.airborneSince = NOT_AIRBORNE
        }

        landBolts(run, boss, echo, now)
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (inside.isEmpty()) {
            fight.target = null
            return
        }
        if (!fight.engaged) {
            if (inside.none { boss.distanceTo(it) <= AGGRO_RANGE }) {
                return
            }
            fight.engaged = true
            fight.attackAt = now
        }

        val target = pickTarget(fight, inside)
        fight.target = target
        boss.facePlayer(target)

        if (echo.casting) {
            castSpecial(run, fight, echo, target, now)
            return
        }
        chargeSpecial(boss, echo, now)
        if (echo.charge >= CHARGE_TICKS) {
            startSpecial(boss, echo, now)
            return
        }

        val airborne = isAirborne(boss)
        val gap = boss.distanceTo(target)
        if (!airborne && gap != ADJACENT) {
            approach(fight, target)
        } else if (airborne && gap > AIRBORNE_REACH) {
            approach(fight, target)
        }
        if (now < fight.attackAt) {
            return
        }
        when {
            // Under her crawling form: out of reach, so she steps off first.
            !airborne && gap == 0 -> return
            !airborne && gap == ADJACENT ->
                if (random.of(2) == 0) bite(fight, target) else castMagic(boss, echo, target, now)
            !airborne -> punish(boss, target)
            gap > AIRBORNE_REACH -> punish(boss, target)
            random.of(2) == 0 -> spine(boss, target)
            else -> castMagic(boss, echo, target, now)
        }
        fight.attackAt = now + ATTACK_RATE
    }

    private fun bite(fight: KalphiteFight, target: Player) {
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = kalphite_seqs.crawling_melee,
                maxHit = MELEE_MAX,
                meleeType = MeleeAttackType.Stab,
            )
        attacks.attack(fight.boss, target, attack)
    }

    /** A spine that never misses; Protect from Missiles stops it. */
    private fun spine(boss: Npc, target: Player) {
        val delay = flight(boss, target, echo_kalphite_spotanims.spine)
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = kalphite_seqs.airborne_ranged,
                maxHit = RANGED_MAX,
                hitDelay = delay,
                alwaysHits = true,
            )
        attacks.attack(boss, target, attack)
    }

    /** The orb: it flies now and is decided as it lands ([landBolts]). */
    fun castMagic(boss: Npc, echo: EchoKalphiteFight, target: Player, now: Int) {
        boss.anim(
            if (isAirborne(boss)) kalphite_seqs.airborne_magic else kalphite_seqs.crawling_ranged
        )
        boss.spotanim(echo_kalphite_spotanims.magic_cast)
        val delay = flight(boss, target, echo_kalphite_spotanims.magic_travel)
        // The hit is queued a tick before the orb lands: it takes a tick to show.
        echo.bolts += EchoKalphiteBolt(target, now + maxOf(0, delay - 1))
    }

    private fun landBolts(run: KalphiteRun, boss: Npc, echo: EchoKalphiteFight, now: Int) {
        if (echo.bolts.isEmpty()) {
            return
        }
        val landed = echo.bolts.filter { now >= it.landsAt }
        echo.bolts.removeAll(landed.toSet())
        for (bolt in landed) {
            val player = bolt.target
            if (!player.isValidTarget() || !run.instance.contains(player.coords)) {
                continue
            }
            worldRepo.spotanimMap(echo_kalphite_spotanims.magic_impact, player.coords)
            if (player.vars[varbits.protect_from_magic] == 1) {
                player.queueImpactHit(boss, 1, HitType.Typeless, 0)
                continue
            }
            player.queueImpactHit(boss, 1, HitType.Typeless, random.of(0..MAGIC_MAX))
            val prayer = player.stat(stats.prayer)
            if (prayer > 0) {
                player.statSub(stats.prayer, minOf(prayer, MAGIC_PRAYER_DRAIN), 0)
            }
        }
    }

    /** The piercing spine: no prayer stops it. */
    fun punish(boss: Npc, target: Player) {
        boss.anim(
            if (isAirborne(boss)) kalphite_seqs.airborne_ranged else kalphite_seqs.crawling_ranged
        )
        val delay = flight(boss, target, echo_kalphite_spotanims.punish)
        target.mes(PUNISH_MESSAGE)
        target.queueImpactHit(boss, delay, HitType.Typeless, random.of(PUNISH_MIN..PUNISH_MAX))
    }

    private fun flight(from: Npc, to: Player, spot: SpotanimType): Int =
        maxOf(1, worldRepo.projAnim(from, to, spot, projanims.magic_spell).durations.serverDelay)

    // The special -----------------------------------------------------------------------------

    /** One more tick of charge, shown on her bar. */
    private fun chargeSpecial(boss: Npc, echo: EchoKalphiteFight, now: Int) {
        echo.charge = minOf(CHARGE_TICKS, echo.charge + 1)
        showBar(boss, echo, now)
    }

    private fun showBar(boss: Npc, echo: EchoKalphiteFight, now: Int) {
        val bar = chargeBarOf(boss)
        // Each charge bar has as many segments as the health bar of its width (the cache).
        val segments = boss.visHeadbar(params.headbar).segments
        val fill = echo.charge.coerceIn(0, CHARGE_TICKS) * segments / CHARGE_TICKS
        if (fill == echo.shownFill && now - echo.shownAt < BAR_REFRESH_TICKS) {
            return
        }
        echo.shownFill = fill
        echo.shownAt = now
        boss.showHeadbar(
            Headbar.fromNoSource(
                self = bar.id,
                public = bar.id,
                startFill = fill,
                endFill = fill,
                startTime = 0,
                endTime = 0,
            )
        )
    }

    /** The yellow charge bar as wide as her health bar. */
    private fun chargeBarOf(boss: Npc): HeadbarType {
        val health = boss.visHeadbar(params.headbar).id
        return CHARGE_BARS.firstOrNull { it.first.id == health }?.second ?: headbars.charge_100
    }

    private fun startSpecial(boss: Npc, echo: EchoKalphiteFight, now: Int) {
        boss.say(SPECIAL_SHOUT)
        echo.specialAt = now
        echo.struck = 0
        echo.strikes.clear()
        if (!isAirborne(boss)) {
            // Round her, under her, round her, under her, round her.
            for (i in 0 until CRAWLING_STRIKES) {
                val at = now + FIRST_STRIKE_DELAY + i * STRIKE_GAP
                val tiles = if (i % 2 == 0) ringTiles(boss.coords) else underTiles(boss.coords)
                echo.strikes += EchoKalphiteStrike(at, tiles.filter(::isFloor).toSet())
            }
        }
    }

    private fun castSpecial(
        run: KalphiteRun,
        fight: KalphiteFight,
        echo: EchoKalphiteFight,
        target: Player,
        now: Int,
    ) {
        val boss = fight.boss
        if (isAirborne(boss)) {
            val at = echo.specialAt + FIRST_STRIKE_DELAY + echo.struck * STRIKE_GAP
            if (now >= at && echo.struck < AIRBORNE_STRIKES) {
                val tiles = lineTiles(boss.coords, target.coords).filter(::isFloor).toSet()
                strike(run, boss, tiles)
                echo.struck++
            }
            if (echo.struck >= AIRBORNE_STRIKES) {
                endSpecial(fight, echo, now)
            }
            return
        }
        val due = echo.strikes.filter { now >= it.at }
        echo.strikes.removeAll(due.toSet())
        for (s in due) {
            strike(run, boss, s.tiles)
            echo.struck++
        }
        if (echo.strikes.isEmpty()) {
            endSpecial(fight, echo, now)
        }
    }

    /** Lightning on every one of [tiles]: anyone standing on one is hit. */
    private fun strike(run: KalphiteRun, boss: Npc, tiles: Set<CoordGrid>) {
        for (tile in tiles) {
            worldRepo.spotanimMap(echo_kalphite_spotanims.lightning, tile)
        }
        for (player in instances.playersIn(run.instance)) {
            if (player.isValidTarget() && player.coords in tiles) {
                player.queueImpactHit(
                    boss,
                    1,
                    HitType.Typeless,
                    random.of(LIGHTNING_MIN..LIGHTNING_MAX),
                )
            }
        }
    }

    private fun endSpecial(fight: KalphiteFight, echo: EchoKalphiteFight, now: Int) {
        echo.specialAt = -1
        echo.struck = 0
        echo.strikes.clear()
        echo.charge = 0
        showBar(fight.boss, echo, now)
        fight.attackAt = maxOf(fight.attackAt, now + ATTACK_RATE)
    }

    private fun isFloor(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and FLOOR_BLOCKED) == 0

    companion object {
        /** The wiki's max hits. */
        const val MELEE_MAX = 38
        const val RANGED_MAX = 35
        const val MAGIC_MAX = 49

        /**
         * The piercing spine: the wiki's ranged max hit and "extremely damaging"; the least it hits
         * is a guess.
         */
        const val PUNISH_MIN = 15
        const val PUNISH_MAX = RANGED_MAX

        /** Prayer points her magic drains from a player not praying magic (a guess). */
        const val MAGIC_PRAYER_DRAIN = 10

        /** Airborne, she punishes players further away than this (wiki: "more than 7 tiles"). */
        const val AIRBORNE_REACH = 7

        /** Ticks of fighting to fill her special bar (a guess). */
        const val CHARGE_TICKS = 40

        /** Her bar is sent again at least this often, so the client keeps showing it. */
        const val BAR_REFRESH_TICKS = 10

        /** Each tile of lightning hits for this much (guesses). */
        const val LIGHTNING_MIN = 20
        const val LIGHTNING_MAX = 40

        /** Ticks from her screech to the first strike (a guess), and between strikes (wiki: 3). */
        const val FIRST_STRIKE_DELAY = 2
        const val STRIKE_GAP = 3

        /** Wiki: five strikes crawling (three round her, two under her), six lines airborne. */
        const val CRAWLING_STRIKES = 5
        const val AIRBORNE_STRIKES = 6

        /** Wiki: the crawling strike round her reaches 4 tiles out. */
        const val RING_REACH = 4

        /** How far her airborne lines reach from her middle (a guess: across most of the room). */
        const val LINE_LENGTH = 20

        const val SPECIAL_SHOUT = "Bzzzz!"
        const val PUNISH_MESSAGE = "The Queen punishes your distance with a piercing attack!"
        const val ENTER_MESSAGE =
            "The echo orb hums as you climb down. Something changed stirs in the chamber."

        private const val FLOOR_BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        private val CHARGE_BARS =
            listOf(
                headbars.health_30 to headbars.charge_30,
                headbars.health_40 to headbars.charge_40,
                headbars.health_50 to headbars.charge_50,
                headbars.health_60 to headbars.charge_60,
                headbars.health_70 to headbars.charge_70,
                headbars.health_80 to headbars.charge_80,
                headbars.health_100 to headbars.charge_100,
                headbars.health_120 to headbars.charge_120,
                headbars.health_140 to headbars.charge_140,
                headbars.health_160 to headbars.charge_160,
            )

        /** The tiles under her 5x5 standing on [boss] (its south-west tile). */
        fun underTiles(boss: CoordGrid): List<CoordGrid> {
            val size = KalphiteArena.SIZE
            val tiles = ArrayList<CoordGrid>(size * size)
            for (dz in 0 until size) for (dx in 0 until size) tiles += boss.translate(dx, dz)
            return tiles
        }

        /** The tiles 1 to [RING_REACH] out from her 5x5 standing on [boss]. */
        fun ringTiles(boss: CoordGrid): List<CoordGrid> {
            val size = KalphiteArena.SIZE
            val tiles = ArrayList<CoordGrid>()
            for (dz in -RING_REACH until size + RING_REACH) {
                for (dx in -RING_REACH until size + RING_REACH) {
                    if (dx in 0 until size && dz in 0 until size) {
                        continue
                    }
                    tiles += boss.translate(dx, dz)
                }
            }
            return tiles
        }

        /**
         * A 3-wide line from the middle of her 5x5 standing on [boss] towards [aim], [LINE_LENGTH]
         * tiles long; the middle tile itself is not in it. Straight along x or z when the aim is,
         * otherwise stepped along the direction with a tile either side across it.
         */
        fun lineTiles(boss: CoordGrid, aim: CoordGrid): List<CoordGrid> {
            val half = KalphiteArena.SIZE / 2
            val centre = boss.translate(half, half)
            var dx = (aim.x - centre.x).toDouble()
            var dz = (aim.z - centre.z).toDouble()
            if (dx == 0.0 && dz == 0.0) {
                dz = -1.0
            }
            val length = sqrt(dx * dx + dz * dz)
            dx /= length
            dz /= length
            // Across the line: the axis it moves along least.
            val acrossX = abs(dx) < abs(dz)
            val tiles = LinkedHashSet<CoordGrid>()
            var step = 0.5
            while (step <= LINE_LENGTH) {
                val x = centre.x + (dx * step).roundToInt()
                val z = centre.z + (dz * step).roundToInt()
                for (w in -1..1) {
                    val tile =
                        if (acrossX) CoordGrid(x + w, z, centre.level)
                        else CoordGrid(x, z + w, centre.level)
                    if (tile != centre) {
                        tiles += tile
                    }
                }
                step += 0.5
            }
            return tiles.toList()
        }
    }
}
