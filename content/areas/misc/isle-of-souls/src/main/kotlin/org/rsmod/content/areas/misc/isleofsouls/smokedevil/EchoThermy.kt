package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.headbars
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.output.spam
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.dungeons.SmokeMasks
import org.rsmod.content.areas.misc.isleofsouls.event.ThermyExtraSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/** The Echo's two orbs: purple ranged, light blue magic. */
enum class EchoOrbStyle {
    Ranged,
    Magic,
}

/** A resonance tile round the Echo: it protects until an orb lands on it. */
class EchoResonanceTile(val coords: CoordGrid) {
    var active = true
    var shownAt = -1
}

/** An orb in flight at [target]: its hit is decided when it lands, at [landsAt]. */
class EchoOrb(val style: EchoOrbStyle, val target: Player, val landsAt: Int)

/** The special's hit on [target], worked out as it was let go. */
class EchoBlast(val target: Player, val damage: Int, val landsAt: Int)

/** The Echo's fight in a team's lair, from its spawn until it dies. */
class EchoThermyFight(val spawnedAt: Int) {
    /** The tick it last acted on (it acts once a tick, however often it is asked). */
    var tickedAt = -1
    var target: Player? = null
    val tiles = ArrayList<EchoResonanceTile>()

    /** When its pools (re)appear (-1: none due). */
    var poolsAt = spawnedAt + EchoThermy.POOLS_DELAY

    /** The tick of this cycle's first set, and the shots of the cycle's 12 thrown so far. */
    var cycleStart = spawnedAt + EchoThermy.FIRST_SET_DELAY
    var thrown = 0
    val orbs = ArrayList<EchoOrb>()

    /** Once enraged: the group of three it throws for the rest of the fight. */
    var enragedPattern: List<EchoOrbStyle>? = null

    /** The special: when its charge began (-1: not charging), then its blasts in flight. */
    var chargedFrom = -1
    val blasts = ArrayList<EchoBlast>()

    /** When it takes up its prayer: as the special lands (-1: not due). */
    var prayAt = -1

    /** The style it prays against, and the style that last hit it. */
    var praying: HitType? = null
    var lastStyle: HitType? = null

    /** When this cycle's special starts charging: after its four sets. */
    val specialAt: Int
        get() = cycleStart + EchoThermy.SETS * EchoThermy.SET_GAP
}

/**
 * The Thermonuclear smoke devil (Echo), the Elite echo boss of Raging Echoes (OSRS Wiki,
 * "Thermonuclear smoke devil (Echo)", the page as it stood when the league ended). Players carrying
 * the Kandarin echo orb choose it at the crevice; it has a lair of its own, the same room as the
 * Thermonuclear smoke devil's (with its smoke and its four smoke devils, [Thermy]). It stands still
 * on [ThermyArena.echoSpot] and fights in cycles. Timings, tiles and some rules are tsps's
 * recording of the Leagues VI Echo (rsprox.net 1161, 31 kills), the same fight, taken with the
 * user's OK on 2026-11-30 ("Recorded" below); the rest is the Raging Echoes wiki.
 * - **Pools** (resonance tiles): 12 round it ([ringTiles], recorded), [POOLS_DELAY] ticks after it
 *   appears and again [POOLS_BACK] ticks after each special begins charging.
 * - **Twelve shots**, four sets of three ([SET_GAP] ticks apart, [ORB_GAP] between shots, the first
 *   set [FIRST_SET_DELAY] ticks after it appears, recorded): ranged [RRR] [MMM] [RRR] [MMM], and
 *   once it is below half its hitpoints (wiki), [MRM] or [RMR] in every set. A shot lands
 *   [SHOT_LAND_TICKS] ticks after it is thrown (recorded) on its target wherever they stand, for up
 *   to [ORB_MAX] (wiki), and misses flat one time in [MISS_ONE_IN] (recorded). A pool under them
 *   with the right protection prayer: nothing; a pool or the right prayer: half; neither: all of it
 *   ([orbDamage], recorded). A pool a shot lands on is used up.
 * - **Its special**, [SETS] x [SET_GAP] ticks after the cycle's first set: the pools go, it charges
 *   for [SPECIAL_CHARGE] ticks (a head bar), then blasts every player in the lair for typeless
 *   damage by how far they stand, worked out as it lets go: [SPECIAL_MAX] under it, [SPECIAL_STEP]
 *   less a tile, never under [SPECIAL_MIN] (wiki). As it lands, it prays against the style of the
 *   last attack on it: that style does a quarter ([PRAYED_THROUGH]%) of its damage (recorded). The
 *   next cycle's first set comes [NEXT_SET_DELAY] ticks after the charge began.
 */
class EchoThermy
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    players: PlayerList,
    attacks: NpcAttacks,
    masks: SmokeMasks,
    private val worldRepo: WorldRepository,
    private val random: GameRandom,
    private val masteries: CombatMasteryEffects,
    private val projAnimTypes: ProjAnimTypeList,
) :
    Thermy(
        instances,
        npcRepo,
        npcTypes,
        interactions,
        collision,
        mapClock,
        players,
        attacks,
        masks,
    ) {
    override val instanceType: TeamInstanceType
        get() = EchoThermyInstance.type

    override val bossType: NpcType
        get() = thermy_npcs.echo_boss

    override val bossSpot: CoordGrid
        get() = ThermyArena.echoSpot

    override fun startPlayer(player: Player) {
        player.softTimer(thermy_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
        if (!masks.covers(player)) {
            player.mes(ENTER_UNMASKED_MESSAGE)
        }
    }

    override fun onBossSpawned(run: ThermyRun, boss: Npc) {
        run.echo = EchoThermyFight(mapClock.cycle)
        // It does not wait to be attacked: it is aggressive (wiki), room-wide (recorded).
        run.engaged = true
        for (player in instances.playersIn(run.instance)) player.soundSynth(ThermyExtraSynths.spawn)
    }

    override fun onBossDied(run: ThermyRun) {
        val fight = run.echo ?: return
        clearPools(fight)
        run.echo = null
    }

    /** Its fight is run from [retargetExtras], not by the engine: these do nothing. */
    override fun provoked(npc: Npc) {}

    override fun attack(npc: Npc, target: Player) {}

    override fun retargetExtras(run: ThermyRun, targets: List<Player>) {
        val boss = run.boss?.takeIf { !run.dead && it.isSlotAssigned && it.hitpoints > 0 } ?: return
        val fight = run.echo ?: return
        tick(run, boss, fight, targets)
    }

    // The cycle --------------------------------------------------------------------------------

    private fun tick(run: ThermyRun, boss: Npc, fight: EchoThermyFight, targets: List<Player>) {
        val now = mapClock.cycle
        if (fight.tickedAt == now) {
            return
        }
        fight.tickedAt = now
        val target =
            fight.target?.takeIf { it in targets } ?: targets.minByOrNull { it.distanceTo(boss) }
        fight.target = target
        target?.let { boss.facePlayer(it) }
        if (fight.poolsAt in 0..now) {
            fight.poolsAt = -1
            raisePools(boss, fight, now)
        }
        showTiles(fight, now)
        landOrbs(run, fight, now)
        landBlasts(run, boss, fight, now)
        if (fight.prayAt in 0..now) {
            fight.prayAt = -1
            fight.praying = fight.lastStyle
            showPrayer(boss, fight.praying)
        }
        when {
            fight.chargedFrom >= 0 -> charging(run, boss, fight, now)
            fight.thrown < ORBS -> shoot(boss, fight, target, now)
            now >= fight.specialAt -> charge(boss, fight, now)
        }
    }

    /** The 12 pools round it (free floor only). */
    private fun raisePools(boss: Npc, fight: EchoThermyFight, now: Int) {
        clearPools(fight)
        for (tile in ringTiles(boss.coords)) {
            if (!fitsAt(tile, 1)) {
                continue
            }
            // Its glow is shown from the next tick (recorded).
            fight.tiles += EchoResonanceTile(tile).also { it.shownAt = now }
            worldRepo.spotanimMap(echo_thermy_spotanims.tile_spawn, tile)
            worldRepo.soundArea(tile, ThermyExtraSynths.pool_spawn, 0, 1, 12)
        }
    }

    private fun clearPools(fight: EchoThermyFight) {
        for (tile in fight.tiles.filter { it.active }) {
            worldRepo.spotanimMap(echo_thermy_spotanims.tile_despawn, tile.coords)
        }
        fight.tiles.clear()
    }

    /** Keeps each pool's glow showing while it lasts. */
    private fun showTiles(fight: EchoThermyFight, now: Int) {
        for (tile in fight.tiles) {
            if (tile.active && now - tile.shownAt >= TILE_GLOW_TICKS) {
                worldRepo.spotanimMap(echo_thermy_spotanims.tile_idle, tile.coords)
                tile.shownAt = now
            }
        }
    }

    /** Throws the shot due now, if one is (a shot more than a gap late is dropped). */
    private fun shoot(boss: Npc, fight: EchoThermyFight, target: Player?, now: Int) {
        while (fight.thrown < ORBS) {
            val at = shotAt(fight.cycleStart, fight.thrown)
            if (now < at) {
                return
            }
            val index = fight.thrown++
            if (now - at < ORB_GAP && target != null) {
                throwOrb(boss, fight, target, index, now)
                return
            }
        }
    }

    private fun throwOrb(boss: Npc, fight: EchoThermyFight, target: Player, index: Int, now: Int) {
        val enraged = boss.hitpoints * 2 <= boss.baseHitpointsLvl
        if (enraged && fight.enragedPattern == null) {
            fight.enragedPattern =
                if (random.of(2) == 0) ENRAGED_MAGIC_PATTERN else ENRAGED_RANGED_PATTERN
        }
        val style = styleOf(index, fight.enragedPattern)
        boss.anim(EchoThermySeqs.attack)
        val travel =
            if (style == EchoOrbStyle.Ranged) echo_thermy_spotanims.ranged_travel
            else echo_thermy_spotanims.magic_travel
        val proj =
            ProjAnim.fromBoundsToPlayer(
                    boss.bounds(),
                    target,
                    travel.id,
                    projAnimTypes[projanims.magic_spell],
                )
                .copy(startTime = SHOT_START_CYCLES, endTime = SHOT_END_CYCLES)
        worldRepo.projAnim(proj)
        target.soundSynth(ThermyExtraSynths.orb_launch)
        if (style == EchoOrbStyle.Magic)
            target.soundSynth(ThermyExtraSynths.magic_launch, delay = 16)
        // The hit is queued a tick before the shot lands: it takes a tick to show.
        fight.orbs += EchoOrb(style, target, now + SHOT_LAND_TICKS - 1)
    }

    private fun landOrbs(run: ThermyRun, fight: EchoThermyFight, now: Int) {
        val landed = fight.orbs.filter { now >= it.landsAt }
        fight.orbs.removeAll(landed.toSet())
        for (orb in landed) {
            val player = orb.target
            val boss = run.boss ?: continue
            if (!player.isValidTarget() || !run.instance.contains(player.coords)) {
                continue
            }
            val tile = fight.tiles.firstOrNull { it.active && it.coords == player.coords }
            val prayed = isProtected(player, orb.style)
            if (tile != null) {
                tile.active = false
            }
            if (tile != null && prayed) {
                // Recorded: the pool shields them, with a message, and no hit at all.
                worldRepo.spotanimMap(echo_thermy_spotanims.tile_shield, tile.coords)
                player.spam(PROTECT_MESSAGE)
                player.soundSynth(ThermyExtraSynths.pool_protect)
                continue
            }
            tile?.let { worldRepo.spotanimMap(echo_thermy_spotanims.tile_despawn, it.coords) }
            val rolled =
                if (random.of(MISS_ONE_IN) == 0) 0 else random.of(ORB_MAX - ORB_MIN + 1) + ORB_MIN
            val damage = orbDamage(rolled, tile != null, prayed)
            val impact =
                if (orb.style == EchoOrbStyle.Ranged) echo_thermy_spotanims.ranged_impact
                else echo_thermy_spotanims.magic_impact
            worldRepo.spotanimMap(impact, player.coords)
            worldRepo.soundArea(player.coords, ThermyExtraSynths.orb_impact, 0, 1, 4)
            player.queueImpactHit(boss, 1, HitType.Typeless, damage)
        }
    }

    /** Its four sets are done: the pools go and it charges its special. */
    private fun charge(boss: Npc, fight: EchoThermyFight, now: Int) {
        fight.chargedFrom = now
        clearPools(fight)
        fight.poolsAt = now + POOLS_BACK
        boss.anim(EchoThermySeqs.special_charge)
        boss.showHeadbar(
            Headbar.fromNoSource(
                self = headbars.charge_60.id,
                public = headbars.charge_60.id,
                startFill = 0,
                endFill = CHARGE_BAR_FILL,
                startTime = 0,
                endTime = CHARGE_BAR_CYCLES,
            )
        )
    }

    /** While it charges, its charge animation plays every [CHARGE_ANIM_EVERY] ticks. */
    private fun charging(run: ThermyRun, boss: Npc, fight: EchoThermyFight, now: Int) {
        val elapsed = now - fight.chargedFrom
        when {
            elapsed >= SPECIAL_CHARGE -> letGo(run, boss, fight, now)
            elapsed % CHARGE_ANIM_EVERY == 0 -> boss.anim(EchoThermySeqs.special_charge)
        }
    }

    /** It lets the special go: each player's damage and flight are set by where they stand now. */
    private fun letGo(run: ThermyRun, boss: Npc, fight: EchoThermyFight, now: Int) {
        fight.cycleStart = fight.chargedFrom + NEXT_SET_DELAY
        fight.thrown = 0
        fight.chargedFrom = -1
        boss.anim(EchoThermySeqs.special_launch)
        worldRepo.soundArea(boss.coords, ThermyExtraSynths.special_launch, 0, 1, 15)
        var firstLanding = -1
        for (player in instances.playersIn(run.instance).filter { it.isValidTarget() }) {
            val tiles = distance(boss.coords, player.coords)
            val cycles = specialFlightCycles(tiles)
            val proj =
                ProjAnim.fromBoundsToPlayer(
                        boss.bounds(),
                        player,
                        echo_thermy_spotanims.special_travel.id,
                        projAnimTypes[projanims.magic_spell],
                    )
                    .copy(startTime = SHOT_START_CYCLES, endTime = cycles)
            worldRepo.projAnim(proj)
            player.soundSynth(ThermyExtraSynths.special_land, delay = cycles)
            val lands = now + specialLandingTicks(cycles)
            fight.blasts += EchoBlast(player, specialDamage(tiles), maxOf(now, lands - 1))
            if (firstLanding < 0 || lands < firstLanding) {
                firstLanding = lands
            }
        }
        fight.prayAt = if (firstLanding >= 0) firstLanding else now
    }

    private fun landBlasts(run: ThermyRun, boss: Npc, fight: EchoThermyFight, now: Int) {
        if (fight.blasts.isEmpty()) {
            return
        }
        val landed = fight.blasts.filter { now >= it.landsAt }
        fight.blasts.removeAll(landed.toSet())
        for (blast in landed) {
            val player = blast.target
            if (player.isValidTarget() && run.instance.contains(player.coords)) {
                worldRepo.spotanimMap(echo_thermy_spotanims.special_impact, player.coords)
                player.queueImpactHit(boss, 1, HitType.Typeless, blast.damage)
            }
        }
    }

    private fun showPrayer(boss: Npc, style: HitType?) {
        val index =
            when (style) {
                HitType.Melee -> 0
                HitType.Ranged -> 1
                HitType.Magic -> 2
                else -> -1
            }
        if (index < 0) {
            boss.infoProtocol.setHeadIcon(0, -1, -1)
        } else {
            boss.infoProtocol.setHeadIcon(0, HEAD_ICONS_PRAYER, index)
        }
    }

    private fun isProtected(player: Player, style: EchoOrbStyle): Boolean {
        val prayer =
            if (style == EchoOrbStyle.Ranged) varbits.protect_from_missiles
            else varbits.protect_from_magic
        return player.vars[prayer] == 1
    }

    // Hits on it -----------------------------------------------------------------------------

    /**
     * A hit from [source] on [npc] is being worked out: if [npc] is an Echo, it remembers the
     * style, and a style it prays against does a quarter of its damage (recorded), more with combat
     * mastery passive 6 (prayer penetration: that share of its prayer ignored).
     */
    fun hitting(npc: Npc, hit: HitBuilder, source: Player?) {
        if (source == null || npc.type.id != thermy_npcs.echo_boss.id) {
            return
        }
        val fight = runOf(npc)?.echo ?: return
        val type = hit.type
        if (type != HitType.Melee && type != HitType.Ranged && type != HitType.Magic) {
            return
        }
        fight.lastStyle = type
        if (type == fight.praying) {
            hit.damage = hit.damage * prayedThrough(masteries.prayerPenetration(source)) / 100
        }
    }

    companion object {
        const val ORBS = 12
        const val GROUP = 3
        const val SETS = ORBS / GROUP

        /** The wiki's max hit for its shots; the least is a guess ("approximately 50" off-tile). */
        const val ORB_MAX = 51
        const val ORB_MIN = 25

        /** Recorded: about one shot in seven hits 0, whatever its style (12 of 88). */
        const val MISS_ONE_IN = 7

        /** The special: the wiki's figures, a tile from it 117 and 13 less each tile on. */
        const val SPECIAL_MAX = 130
        const val SPECIAL_STEP = 13
        const val SPECIAL_MIN = 8

        /** Recorded: the share (percent) of a prayed style's damage that gets through. */
        const val PRAYED_THROUGH = 25

        /** Recorded timings, in ticks: from its spawn to the pools and to the first set. */
        const val POOLS_DELAY = 3
        const val FIRST_SET_DELAY = 6

        /** Recorded: a shot every 2 ticks in a set, a set every 12, each landing 5 ticks on. */
        const val ORB_GAP = 2
        const val SET_GAP = 12
        const val SHOT_LAND_TICKS = 5

        /** Recorded: a shot's flight in client cycles (it lands 5 ticks after it is thrown). */
        const val SHOT_START_CYCLES = 29
        const val SHOT_END_CYCLES = 150

        /**
         * Recorded: the special charges for 8 ticks (its charge animation every 2), the pools come
         * back 14 ticks after the charge began and the next set 18.
         */
        const val SPECIAL_CHARGE = 8
        const val CHARGE_ANIM_EVERY = 2
        const val POOLS_BACK = 14
        const val NEXT_SET_DELAY = 18

        /** Recorded: the charge bar (headbar 34, `charge_60`) fills to 60 over 240 cycles. */
        const val CHARGE_BAR_FILL = 60
        const val CHARGE_BAR_CYCLES = 240

        /** Recorded: the special flies 10 cycles a tile from 6, 60 at least. */
        const val SPECIAL_FLIGHT_BASE = 6
        const val SPECIAL_FLIGHT_PER_TILE = 10
        const val SPECIAL_FLIGHT_MIN = 60

        /** Recorded: a live pool's glow is sent every tick. */
        const val TILE_GLOW_TICKS = 1

        /** The cache's prayer head icons: protect from melee, missiles and magic are 0-2. */
        const val HEAD_ICONS_PRAYER = 440

        val ENRAGED_MAGIC_PATTERN =
            listOf(EchoOrbStyle.Magic, EchoOrbStyle.Ranged, EchoOrbStyle.Magic)
        val ENRAGED_RANGED_PATTERN =
            listOf(EchoOrbStyle.Ranged, EchoOrbStyle.Magic, EchoOrbStyle.Ranged)

        const val ENTER_MESSAGE =
            "The echo orb hums as you squeeze through. Something changed waits in the smoke."
        const val ENTER_UNMASKED_MESSAGE = "The smoke is thick here: you should cover your face."

        /** Recorded: sent (as spam) when a pool saves a player. */
        const val PROTECT_MESSAGE = "The power resonating here protects you from the blast."

        /**
         * Recorded: the 12 pools, from the south-west tile of the Echo's 4x4 on
         * [ThermyArena.echoSpot]: two on each side three tiles out, level with its edges, and one
         * two tiles out on each diagonal.
         */
        val RING_OFFSETS =
            listOf(
                6 to 3,
                6 to 0,
                -2 to 5,
                0 to 6,
                3 to 6,
                5 to 5,
                -2 to -2,
                0 to -3,
                5 to -2,
                3 to -3,
                -3 to 0,
                -3 to 3,
            )

        /**
         * The [index]th shot (from 0) of a cycle: [RRR] [MMM] [RRR] [MMM], or the enraged [pattern]
         * in every set once it has one.
         */
        fun styleOf(index: Int, pattern: List<EchoOrbStyle>?): EchoOrbStyle {
            if (pattern != null) {
                return pattern[index % GROUP]
            }
            return if ((index / GROUP) % 2 == 0) EchoOrbStyle.Ranged else EchoOrbStyle.Magic
        }

        /** The tick the [index]th shot of the cycle that starts at [cycleStart] is thrown. */
        fun shotAt(cycleStart: Int, index: Int): Int =
            cycleStart + (index / GROUP) * SET_GAP + (index % GROUP) * ORB_GAP

        /**
         * What a shot of [rolled] does (recorded): on a pool with the right prayer nothing, on a
         * pool or with the right prayer half, otherwise all of it.
         */
        fun orbDamage(rolled: Int, onTile: Boolean, prayed: Boolean): Int =
            when {
                onTile && prayed -> 0
                onTile || prayed -> rolled / 2
                else -> rolled
            }

        /**
         * The percent of a prayed style's damage that gets through: [PRAYED_THROUGH], and
         * [penetration] percent of the rest.
         */
        fun prayedThrough(penetration: Int): Int =
            PRAYED_THROUGH + (100 - PRAYED_THROUGH) * penetration / 100

        /** The special's damage to a player [distance] tiles from it (0: under it). */
        fun specialDamage(distance: Int): Int =
            maxOf(SPECIAL_MIN, SPECIAL_MAX - SPECIAL_STEP * distance)

        /** The special's flight in client cycles to a player [distance] tiles from it. */
        fun specialFlightCycles(distance: Int): Int =
            maxOf(SPECIAL_FLIGHT_MIN, SPECIAL_FLIGHT_BASE + SPECIAL_FLIGHT_PER_TILE * distance)

        /** The ticks a flight of [cycles] takes to land (rounded, as recorded: 2 to 4). */
        fun specialLandingTicks(cycles: Int): Int = (cycles + 15) / 30

        /** How far [tile] is from its 4x4 standing on [boss] (0 under it, 1 beside it). */
        fun distance(boss: CoordGrid, tile: CoordGrid): Int {
            val size = ThermyArena.SIZE
            val dx = maxOf(boss.x - tile.x, 0, tile.x - (boss.x + size - 1))
            val dz = maxOf(boss.z - tile.z, 0, tile.z - (boss.z + size - 1))
            return maxOf(dx, dz)
        }

        /** The 12 pools round its 4x4 standing on [boss] ([RING_OFFSETS]). */
        fun ringTiles(boss: CoordGrid): List<CoordGrid> =
            RING_OFFSETS.map { (dx, dz) -> boss.translate(dx, dz) }
    }
}
