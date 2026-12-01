package org.rsmod.content.areas.misc.isleofsouls.kalphite

import jakarta.inject.Inject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.config.refs.headbars
import org.rsmod.api.config.refs.hitmarks
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
import org.rsmod.content.areas.misc.isleofsouls.event.KqExtraSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.headbar.HeadbarType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.game.type.seq.SeqType
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** Her magic in flight at [target]: whether it hurts is decided as it lands, at [landsAt]. */
class EchoKalphiteBolt(val target: Player, val landsAt: Int)

/** One strike of her special: the tiles it hits at [at], round her middle tile [middle]. */
class EchoKalphiteStrike(val at: Int, val tiles: Set<CoordGrid>, val middle: CoordGrid)

/** The Echo's fight on top of [KalphiteFight]: her special, her magic in flight, her spacing. */
class EchoKalphiteFight(
    /** Ordinary attacks left before her next magic attack (0: the next one in reach is magic). */
    var magicIn: Int
) {
    /** The tick her special bar started filling, or `null` while it waits for her next attack. */
    var barStart: Int? = null

    /** She has made her first attack: from now on she holds her ground. */
    var held = false

    /** The tick her special started (the screech), or -1. */
    var specialAt = -1

    /** The tick she attacks again after her special. */
    var resumeAt = -1

    /** The ticks of the special's casts still to come, in order. */
    val casts = ArrayList<Int>()

    /** How many casts the special has made so far. */
    var cast = 0

    /** The strikes cast and not yet landed. */
    val strikes = ArrayList<EchoKalphiteStrike>()

    val bolts = ArrayList<EchoKalphiteBolt>()

    /** The fill last sent for her special bar, so it is only sent again when it changes. */
    var shownFill = -1
    var shownAt = Int.MIN_VALUE

    val casting: Boolean
        get() = specialAt >= 0
}

/**
 * The Kalphite Queen (Echo), the Desert echo boss of Raging Echoes. Players carrying the Desert
 * echo orb choose her at the chamber's rope; she has a chamber of her own, the same room as the
 * Kalphite Queen's but with no workers. She has the Kalphite Queen's two forms and molt
 * ([KalphiteQueen]), with 561 hitpoints each.
 *
 * The fight follows the Raging Echoes recordings (rsprox 227/95 and 227/96, 40 Echo kills, read
 * from tsps `docs/echo-kalphite-queen.md` and its `kalphite-queen.json`), and the wiki's "Kalphite
 * Queen (Echo)" page as the league ended where they are silent:
 * - She walks up to her target for her first attack (to within [ENGAGE_DISTANCE] tiles) and then
 *   **holds her ground**, only stepping off a player standing under her crawling form.
 * - She attacks every [ATTACK_RATE] ticks, [ATTACK_AFTER_MAGIC] after a magic attack. **Magic** is
 *   never two in a row: crawling it comes after 1 to 3 other attacks, airborne after 2 to 4. It is
 *   decided when it lands ([MAGIC_IMPACT_TICKS] after the cast), so a player can switch to Protect
 *   from Magic while it flies; landing on a player not praying magic it hits up to [MAGIC_MAX] and
 *   drains [MAGIC_PRAYER_DRAIN] Prayer.
 * - **Crawling:** melee (jaws or claws) on a target beside her. **Airborne:** spines that never
 *   miss (Protect from Missiles stops them) on a target up to [AIRBORNE_REACH] tiles away. Further
 *   away in either form: the **piercing spine**, through prayer, up to [PUNISH_MAX].
 * - **Her special:** a bar under her health bar fills over [CHARGE_TICKS] ticks from her first
 *   attack (and again from her first attack after each special). Full, she screeches "Bzzzz!" and
 *   calls lightning, [LIGHTNING_MIN] to [LIGHTNING_MAX] a tile through prayer, each strike
 *   [STRIKE_DELAY] ticks after its cast:
 *     - crawling, five casts [CRAWLING_CAST_GAP] ticks apart from the screech, alternately round
 *       her (3 to 6 tiles from her middle) and under her (0 to 2); she attacks again
 *       [CRAWLING_RESUME] ticks after the screech;
 *     - airborne, six casts [AIRBORNE_CAST_GAP] ticks apart from [AIRBORNE_FIRST_CAST] ticks after
 *       the screech, each a 3-wide line from her middle to [LINE_BEYOND] tiles past the target, in
 *       the one of eight directions nearest the target, shadowed as it is cast; she attacks again
 *       [AIRBORNE_RESUME] ticks after the screech.
 * - **Her molt:** her crawling form falls, splits open and leaves its legs for [LEGS_TICKS] ticks,
 *   turned to the side the nearest player is on; the airborne form attacks 14 ticks after the molt
 *   starts. Her drops fall [DROP_DELAY] ticks after the airborne form's death animation.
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
    private val projAnimTypes: ProjAnimTypeList,
    private val locRepo: LocRepository,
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

    override val crawlingDeathSeq: SeqType
        get() = echo_kalphite_seqs.crawling_death

    override val crawlingDeathLead: Int
        get() = DEATH_LEAD

    override val crawlingDeathTicks: Int
        get() = DEATH_TO_MOLT

    override val moltRecoverTicks: Int
        get() = MOLT_TO_ATTACK - MOLT_TICKS

    override val dropDelayTicks: Int
        get() = DROP_DELAY

    override fun startPlayer(player: Player) {
        player.softTimer(kalphite_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
    }

    override fun onBossSpawned(run: KalphiteRun, fight: KalphiteFight) {
        fight.echo = EchoKalphiteFight(drawMagic(airborne = false))
    }

    /** The molt ends whatever she was doing: the second form starts with an empty bar. */
    override fun onMolt(run: KalphiteRun, fight: KalphiteFight) {
        val echo = fight.echo ?: return
        worldRepo.soundArea(fight.boss.coords, KqExtraSynths.molt, 0, 1, 20)
        echo.barStart = null
        echo.specialAt = -1
        echo.resumeAt = -1
        echo.casts.clear()
        echo.cast = 0
        echo.strikes.clear()
        echo.bolts.clear()
        echo.shownFill = -1
        echo.magicIn = drawMagic(airborne = true)
    }

    /** Her shed legs, turned to the side of her the nearest player is on. */
    override fun onEmerge(run: KalphiteRun, fight: KalphiteFight) {
        val boss = fight.boss
        val middle = middleOf(boss.coords)
        val nearest =
            instances
                .playersIn(run.instance)
                .filter { it.isValidTarget() }
                .minByOrNull { distance(middle, it.coords) }
        val angle = legsAngle(middle, nearest?.coords ?: middle.translate(0, -1))
        locRepo.add(
            boss.coords,
            echo_kalphite_locs.legs,
            LEGS_TICKS,
            angle,
            LocShape.CentrepieceStraight,
        )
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
        landStrikes(run, boss, echo, now)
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

        if (echo.casting) {
            castSpecial(fight, echo, target, now)
            if (echo.casting) {
                return
            }
        }
        boss.facePlayer(target)
        val start = echo.barStart
        if (start != null) {
            showBar(boss, echo, now)
            if (now - start >= CHARGE_TICKS) {
                startSpecial(fight, echo, target, now)
                return
            }
        }

        val airborne = isAirborne(boss)
        val gap = boss.distanceTo(target)
        // Under her crawling form: out of reach, so she steps off first.
        if (!airborne && gap == 0) {
            approach(fight, target)
            return
        }
        // Until her first attack she comes to her target; after it she holds her ground.
        if (!echo.held && gap > ENGAGE_DISTANCE) {
            approach(fight, target)
            return
        }
        if (now < fight.attackAt) {
            return
        }
        attack(fight, echo, target, gap, airborne, now)
    }

    private fun attack(
        fight: KalphiteFight,
        echo: EchoKalphiteFight,
        target: Player,
        gap: Int,
        airborne: Boolean,
        now: Int,
    ) {
        val boss = fight.boss
        if (!echo.held) {
            // She stops where she is: the rest of the way she was walking is dropped.
            echo.held = true
            boss.abortRoute()
            fight.walkDest = null
        }
        if (echo.barStart == null) {
            echo.barStart = now
            showBar(boss, echo, now)
        }
        val inReach = gap <= if (airborne) AIRBORNE_REACH else ADJACENT
        if (echo.magicIn <= 0 && inReach) {
            castMagic(boss, echo, target, now)
            echo.magicIn = drawMagic(airborne)
            fight.attackAt = now + ATTACK_AFTER_MAGIC
            return
        }
        // A piercing spine counts towards her next magic attack as any other attack does.
        echo.magicIn--
        when {
            !inReach -> punish(boss, target)
            !airborne -> bite(fight, target)
            else -> spine(boss, target)
        }
        fight.attackAt = now + ATTACK_RATE
    }

    /** Ordinary attacks before her next magic attack. */
    private fun drawMagic(airborne: Boolean): Int =
        if (airborne) random.of(AIRBORNE_MAGIC_AFTER) else random.of(CRAWLING_MAGIC_AFTER)

    private fun bite(fight: KalphiteFight, target: Player) {
        // The jaws twice as often as the claws (the recordings).
        val jaws = random.of(MELEE_ANIMS) < JAWS_WEIGHT
        val anim = if (jaws) kalphite_seqs.crawling_melee else echo_kalphite_seqs.claws
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = anim,
                sound = if (jaws) BossSynths.kq_echo_jaws else BossSynths.kq_echo_claws,
                maxHit = MELEE_MAX,
                meleeType = MeleeAttackType.Stab,
            )
        attacks.attack(fight.boss, target, attack)
    }

    /** A spine that never misses; Protect from Missiles stops it. */
    private fun spine(boss: Npc, target: Player) {
        val cycles = spineCycles(middleOf(boss.coords), target.coords)
        shoot(boss, target, echo_kalphite_spotanims.spine, SPINE_START_CYCLES, cycles)
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = kalphite_seqs.airborne_ranged,
                sound = BossSynths.kq_echo_spine,
                maxHit = RANGED_MAX,
                hitDelay = spineLandingTicks(cycles),
                alwaysHits = true,
            )
        attacks.attack(boss, target, attack)
    }

    /** The orb: it flies now and is decided as it lands ([landBolts]). */
    fun castMagic(boss: Npc, echo: EchoKalphiteFight, target: Player, now: Int) {
        if (isAirborne(boss)) {
            boss.anim(echo_kalphite_seqs.airborne_magic)
            boss.spotanim(echo_kalphite_spotanims.airborne_magic_glow)
        } else {
            boss.anim(echo_kalphite_seqs.crawling_magic)
            boss.spotanim(echo_kalphite_spotanims.crawling_glow)
        }
        shoot(
            boss,
            target,
            echo_kalphite_spotanims.magic_travel,
            MAGIC_START_CYCLES,
            MAGIC_END_CYCLES,
        )
        target.soundSynth(BossSynths.kq_echo_cast)
        // The hit is queued a tick before the orb lands: it takes a tick to show.
        echo.bolts += EchoKalphiteBolt(target, now + MAGIC_IMPACT_TICKS - 1)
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
            player.soundSynth(BossSynths.kq_echo_impact)
            if (player.vars[varbits.protect_from_magic] == 1) {
                player.queueImpactHit(boss, 1, HitType.Typeless, 0)
                continue
            }
            player.queueImpactHit(boss, 1, HitType.Typeless, random.of(0..MAGIC_MAX))
            val prayer = player.stat(stats.prayer)
            if (prayer > 0) {
                val drained = minOf(prayer, MAGIC_PRAYER_DRAIN)
                player.statSub(stats.prayer, drained, 0)
                val mark = hitmarks.prayer_drain_lit.id
                player.showHitmark(Hitmark.fromNoSource(mark, mark, mark, drained, 0))
            }
        }
    }

    /** The piercing spine: no prayer stops it. */
    fun punish(boss: Npc, target: Player) {
        boss.anim(
            if (isAirborne(boss)) kalphite_seqs.airborne_ranged else kalphite_seqs.crawling_ranged
        )
        val cycles = spineCycles(middleOf(boss.coords), target.coords)
        shoot(boss, target, echo_kalphite_spotanims.punish, SPINE_START_CYCLES, cycles)
        target.mes(PUNISH_MESSAGE)
        target.soundSynth(BossSynths.kq_echo_spine)
        target.queueImpactHit(
            boss,
            spineLandingTicks(cycles),
            HitType.Typeless,
            random.of(PUNISH_MIN..PUNISH_MAX),
        )
    }

    /** A projectile from her middle tile to [target], leaving and landing on the given cycles. */
    private fun shoot(boss: Npc, target: Player, spot: SpotanimType, start: Int, end: Int) {
        val proj =
            ProjAnim.fromCoordToPlayer(
                    middleOf(boss.coords),
                    target,
                    spot.id,
                    projAnimTypes[projanims.magic_spell],
                )
                .copy(startTime = start, endTime = end)
        worldRepo.projAnim(proj)
    }

    // The special -----------------------------------------------------------------------------

    private fun showBar(boss: Npc, echo: EchoKalphiteFight, now: Int) {
        val bar = chargeBarOf(boss)
        // Each charge bar has as many segments as the health bar of its width (the cache).
        val segments = boss.visHeadbar(params.headbar).segments
        val charge = echo.barStart?.let { now - it } ?: 0
        val fill = charge.coerceIn(0, CHARGE_TICKS) * segments / CHARGE_TICKS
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

    private fun startSpecial(
        fight: KalphiteFight,
        echo: EchoKalphiteFight,
        target: Player,
        now: Int,
    ) {
        val boss = fight.boss
        // She casts where she stands (a step off a player under her is dropped).
        boss.abortRoute()
        fight.walkDest = null
        boss.say(SPECIAL_SHOUT)
        echo.barStart = null
        showBar(boss, echo, now)
        echo.specialAt = now
        echo.casts.clear()
        echo.cast = 0
        val airborne = isAirborne(boss)
        if (airborne) {
            for (i in 0 until AIRBORNE_CASTS) {
                echo.casts += now + AIRBORNE_FIRST_CAST + i * AIRBORNE_CAST_GAP
            }
            echo.resumeAt = now + AIRBORNE_RESUME
        } else {
            for (i in 0 until CRAWLING_CASTS) {
                echo.casts += now + i * CRAWLING_CAST_GAP
            }
            echo.resumeAt = now + CRAWLING_RESUME
        }
        // Her magic attacks are counted again from the special.
        echo.magicIn = drawMagic(airborne)
        castSpecial(fight, echo, target, now)
    }

    private fun castSpecial(
        fight: KalphiteFight,
        echo: EchoKalphiteFight,
        target: Player,
        now: Int,
    ) {
        val boss = fight.boss
        while (echo.casts.isNotEmpty() && now >= echo.casts.first()) {
            echo.casts.removeAt(0)
            if (isAirborne(boss)) castLine(boss, echo, target, now) else castRing(boss, echo, now)
            echo.cast++
        }
        if (now >= echo.resumeAt) {
            echo.specialAt = -1
            echo.resumeAt = -1
            echo.casts.clear()
            echo.cast = 0
            fight.attackAt = now
        }
    }

    /** The special's cast sounds (recorded by tsps): one at once, one 60 cycles on. */
    private fun specialSounds(boss: Npc) {
        worldRepo.soundArea(boss.coords, BossSynths.kq_echo_cast, 0, 1, 20)
        worldRepo.soundArea(boss.coords, BossSynths.kq_echo_impact, 60, 1, 15)
    }

    /** Crawling: lightning round her (even casts) or under her (odd casts). */
    private fun castRing(boss: Npc, echo: EchoKalphiteFight, now: Int) {
        boss.anim(echo_kalphite_seqs.crawling_special)
        specialSounds(boss)
        boss.spotanim(echo_kalphite_spotanims.crawling_glow)
        val tiles = if (echo.cast % 2 == 0) ringTiles(boss.coords) else underTiles(boss.coords)
        echo.strikes +=
            EchoKalphiteStrike(
                now + STRIKE_DELAY,
                tiles.filter(::isFloor).toSet(),
                middleOf(boss.coords),
            )
    }

    /** Airborne: a line past the target, shadowed now and struck [STRIKE_DELAY] ticks later. */
    private fun castLine(boss: Npc, echo: EchoKalphiteFight, target: Player, now: Int) {
        boss.anim(echo_kalphite_seqs.airborne_special)
        specialSounds(boss)
        boss.spotanim(echo_kalphite_spotanims.airborne_special_glow)
        val middle = middleOf(boss.coords)
        val aim = aimPast(middle, target.coords)
        boss.faceSquare(aim)
        val tiles = lineTiles(boss.coords, aim).filter(::isFloor).toSet()
        for (tile in tiles) {
            worldRepo.spotanimMap(
                echo_kalphite_spotanims.line_shadow,
                tile,
                delay = delayOf(middle, tile),
            )
        }
        echo.strikes += EchoKalphiteStrike(now + STRIKE_DELAY, tiles, middle)
    }

    private fun landStrikes(run: KalphiteRun, boss: Npc, echo: EchoKalphiteFight, now: Int) {
        if (echo.strikes.isEmpty()) {
            return
        }
        val due = echo.strikes.filter { now >= it.at }
        echo.strikes.removeAll(due.toSet())
        for (strike in due) {
            strike(run, boss, strike)
        }
    }

    /**
     * Lightning on every tile of [strike], ring by ring outwards: anyone standing on one is hit.
     */
    private fun strike(run: KalphiteRun, boss: Npc, strike: EchoKalphiteStrike) {
        for (tile in strike.tiles) {
            worldRepo.spotanimMap(
                echo_kalphite_spotanims.lightning,
                tile,
                delay = delayOf(strike.middle, tile),
            )
        }
        for (player in instances.playersIn(run.instance)) {
            if (player.isValidTarget() && player.coords in strike.tiles) {
                worldRepo.spotanimMap(echo_kalphite_spotanims.magic_impact, player.coords)
                player.soundSynth(BossSynths.kq_echo_impact)
                player.queueImpactHit(
                    boss,
                    1,
                    HitType.Typeless,
                    random.of(LIGHTNING_MIN..LIGHTNING_MAX),
                )
            }
        }
    }

    private fun isFloor(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and FLOOR_BLOCKED) == 0

    companion object {
        /** The wiki's max hits. */
        const val MELEE_MAX = 38
        const val RANGED_MAX = 35
        const val MAGIC_MAX = 49

        /** The piercing spine, through prayer (recorded: up to 33). */
        const val PUNISH_MIN = 0
        const val PUNISH_MAX = 33

        /** Prayer points her magic drains from a player not praying magic (recorded). */
        const val MAGIC_PRAYER_DRAIN = 10

        /** Airborne, she punishes players further away than this (wiki: "more than 7 tiles"). */
        const val AIRBORNE_REACH = 7

        /** She comes this close to her target for her first attack, then stays where she is. */
        const val ENGAGE_DISTANCE = 8

        /** Recorded: an attack every 4 ticks, 5 after a magic attack. */
        const val ATTACK_AFTER_MAGIC = 5

        /** Recorded: the other attacks between two magic attacks, crawling and airborne. */
        val CRAWLING_MAGIC_AFTER = 1..3
        val AIRBORNE_MAGIC_AFTER = 2..4

        /** Recorded: her jaws are twice as common as her claws. */
        private const val MELEE_ANIMS = 3
        private const val JAWS_WEIGHT = 2

        /** Recorded: her magic leaves 60 cycles in and lands at 90, its hit 3 ticks after. */
        const val MAGIC_START_CYCLES = 60
        const val MAGIC_END_CYCLES = 90
        const val MAGIC_IMPACT_TICKS = 3

        /**
         * Recorded: spines leave 30 cycles in and land after 20 + 8 cycles a tile from her middle
         * (40 at least); the hit comes on the whole tick 16 cycles before it lands.
         */
        const val SPINE_START_CYCLES = 30
        const val SPINE_BASE_CYCLES = 20
        const val SPINE_CYCLES_PER_TILE = 8
        const val SPINE_MIN_CYCLES = 40
        const val SPINE_HIT_LEAD = 16

        /** Recorded: her bar fills in 24 ticks. */
        const val CHARGE_TICKS = 24

        /** Her bar is sent again at least this often, so the client keeps showing it. */
        const val BAR_REFRESH_TICKS = 10

        /** Recorded: each struck tile hits for 12 to 33, through prayer. */
        const val LIGHTNING_MIN = 12
        const val LIGHTNING_MAX = 33

        /** Recorded: each cast strikes 2 ticks later. */
        const val STRIKE_DELAY = 2

        /** Recorded: the lightning spreads 3 client cycles a ring from her middle. */
        const val RING_STEP_CYCLES = 3

        /** Recorded: crawling, five casts 2 ticks apart from the screech; attacking at 13. */
        const val CRAWLING_CASTS = 5
        const val CRAWLING_CAST_GAP = 2
        const val CRAWLING_RESUME = 13

        /**
         * Recorded: airborne, six casts 3 ticks apart from 2 after the screech; attacking at 23.
         */
        const val AIRBORNE_CASTS = 6
        const val AIRBORNE_FIRST_CAST = 2
        const val AIRBORNE_CAST_GAP = 3
        const val AIRBORNE_RESUME = 23

        /** Recorded: the crawling strike round her reaches 3 to 6 tiles from her middle. */
        const val RING_REACH = 4

        /** Recorded: an airborne line ends this many tiles past the target. */
        const val LINE_BEYOND = 5

        /**
         * Recorded: her death animation 4 ticks after her last hit, the molt 4 ticks later, her
         * legs left for 9 ticks, and the airborne form's first attack 14 ticks into the molt.
         */
        const val DEATH_LEAD = 4
        const val DEATH_TO_MOLT = 4
        const val LEGS_TICKS = 9
        const val MOLT_TO_ATTACK = 14

        /** Recorded: her drops fall 6 ticks after the airborne form's death animation. */
        const val DROP_DELAY = 6

        const val SPECIAL_SHOUT = "Bzzzz!"
        const val PUNISH_MESSAGE =
            "<col=a53fff>The Queen punishes your distance with a piercing attack!"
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

        /** The middle tile of her 5x5 standing on [boss] (its south-west tile). */
        fun middleOf(boss: CoordGrid): CoordGrid =
            boss.translate(KalphiteArena.SIZE / 2, KalphiteArena.SIZE / 2)

        /** A spine's flight in client cycles from her [middle] to [target]. */
        fun spineCycles(middle: CoordGrid, target: CoordGrid): Int {
            val tiles = maxOf(abs(target.x - middle.x), abs(target.z - middle.z))
            return maxOf(SPINE_MIN_CYCLES, SPINE_BASE_CYCLES + SPINE_CYCLES_PER_TILE * tiles)
        }

        /** The tick a spine of [cycles] hits on, counted from its shot. */
        fun spineLandingTicks(cycles: Int): Int = maxOf(1, (cycles - SPINE_HIT_LEAD) / 30)

        /** A tile's lightning or shadow delay, in client cycles, by its ring round her middle. */
        private fun delayOf(middle: CoordGrid, tile: CoordGrid): Int =
            RING_STEP_CYCLES * maxOf(abs(tile.x - middle.x), abs(tile.z - middle.z))

        /**
         * Her shed legs' angle for a player at [player] (recorded: the side of her they are on,
         * south 0, west 1, north 2, east 3).
         */
        fun legsAngle(middle: CoordGrid, player: CoordGrid): LocAngle {
            val dx = player.x - middle.x
            val dz = player.z - middle.z
            return if (abs(dx) > abs(dz)) {
                if (dx > 0) LocAngle.South else LocAngle.North
            } else if (dz > 0) {
                LocAngle.East
            } else {
                LocAngle.West
            }
        }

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
         * Where an airborne line ends for a player at [player]: [LINE_BEYOND] tiles past them, in
         * the one of eight directions nearest the way they are from her [middle] (south for a
         * player on her middle).
         */
        fun aimPast(middle: CoordGrid, player: CoordGrid): CoordGrid {
            val dx = player.x - middle.x
            val dz = player.z - middle.z
            if (dx == 0 && dz == 0) {
                return middle.translate(0, -LINE_BEYOND)
            }
            val octant = (atan2(dz.toDouble(), dx.toDouble()) / (PI / 4)).roundToInt()
            val ux = cos(octant * PI / 4).roundToInt()
            val uz = sin(octant * PI / 4).roundToInt()
            return player.translate(ux * LINE_BEYOND, uz * LINE_BEYOND)
        }

        /**
         * A 3-wide line from the middle of her 5x5 standing on [boss] to [aim]: each step's tile
         * and the two beside it across the line (on a diagonal, the two between it and the last
         * step). The middle tile itself is not in it.
         */
        fun lineTiles(boss: CoordGrid, aim: CoordGrid): List<CoordGrid> {
            val centre = middleOf(boss)
            val dx = aim.x - centre.x
            val dz = aim.z - centre.z
            val steps = maxOf(abs(dx), abs(dz))
            val sx = dx.sign
            val sz = dz.sign
            val tiles = LinkedHashSet<CoordGrid>()
            fun add(x: Int, z: Int) {
                tiles += CoordGrid(x, z, centre.level)
            }
            for (step in 0..steps) {
                val x = centre.x + (step * dx.toDouble() / steps.coerceAtLeast(1)).roundToInt()
                val z = centre.z + (step * dz.toDouble() / steps.coerceAtLeast(1)).roundToInt()
                add(x, z)
                when {
                    abs(dx) > abs(dz) -> {
                        add(x, z - 1)
                        add(x, z + 1)
                    }
                    abs(dz) > abs(dx) -> {
                        add(x - 1, z)
                        add(x + 1, z)
                    }
                    step > 0 -> {
                        add(x - sx, z)
                        add(x, z - sz)
                    }
                }
            }
            tiles.remove(centre)
            return tiles.toList()
        }
    }
}
