package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.dungeons.SmokeMasks
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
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
class EchoThermyFight(val startsAt: Int) {
    var started = false
    var target: Player? = null
    val tiles = ArrayList<EchoResonanceTile>()

    /** Orbs thrown in this cycle of 12, and when the next goes. */
    var thrown = 0
    var nextOrbAt = 0
    val orbs = ArrayList<EchoOrb>()

    /** Once enraged: the group of three it throws for the rest of the fight. */
    var enragedPattern: List<EchoOrbStyle>? = null

    /** The special: charging until [chargedAt] (-1: not charging), then its blasts in flight. */
    var chargedAt = -1
    val blasts = ArrayList<EchoBlast>()

    /** The style it prays against this cycle, and the style that last hit it. */
    var praying: HitType? = null
    var lastStyle: HitType? = null
}

/**
 * The Thermonuclear smoke devil (Echo), the Elite echo boss of Raging Echoes (OSRS Wiki,
 * "Thermonuclear smoke devil (Echo)", the page as it stood when the league ended). Players carrying
 * the Kandarin echo orb choose it at the crevice; it has a lair of its own, the same room as the
 * Thermonuclear smoke devil's (with its smoke and its four smoke devils, [Thermy]). It stands still
 * and fights in cycles:
 * - **Resonance tiles.** It begins ([START_DELAY] ticks after it appears) by raising a ring of 12
 *   tiles round itself, four groups of three ([ringTiles]).
 * - **Twelve orbs**, four groups of three, at its target: ranged [RRR] [MMM] [RRR] [MMM], and once
 *   it is below half its hitpoints, [MRM] or [RMR] in every group, whichever its first orb after
 *   that is. An orb hits up to [ORB_MAX] when it lands: nothing to a player on a resonance tile
 *   praying against its style, half on a tile with the wrong prayer (or none), all of it off a tile
 *   whatever the prayer. A tile an orb lands on is used up.
 * - **Its special**, after the twelfth: it charges for [SPECIAL_CHARGE] ticks, then blasts every
 *   player in the lair for typeless damage by how far they stand from it, worked out as it lets go:
 *   [SPECIAL_MAX] under it, [SPECIAL_STEP] less a tile, never under [SPECIAL_MIN] (the wiki: 8 at
 *   the edge). Then it prays against the style of the last attack on it for the next cycle, the
 *   ring comes back, and the cycle starts again.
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

    override fun startPlayer(player: Player) {
        player.softTimer(thermy_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
        if (!masks.covers(player)) {
            player.mes(ENTER_UNMASKED_MESSAGE)
        }
    }

    override fun onBossSpawned(run: ThermyRun, boss: Npc) {
        run.echo = EchoThermyFight(mapClock.cycle + START_DELAY)
        // It does not wait to be attacked: it is aggressive (wiki).
        run.engaged = true
    }

    override fun onBossDied(run: ThermyRun) {
        val fight = run.echo ?: return
        for (tile in fight.tiles.filter { it.active }) {
            worldRepo.spotanimMap(echo_thermy_spotanims.tile_despawn, tile.coords)
        }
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
        val target =
            fight.target?.takeIf { it in targets } ?: targets.minByOrNull { it.distanceTo(boss) }
        fight.target = target
        target?.let { boss.facePlayer(it) }
        if (!fight.started) {
            if (now < fight.startsAt) {
                return
            }
            fight.started = true
            raiseRing(run, boss, fight)
            fight.nextOrbAt = now + FIRST_ORB_DELAY
        }
        showTiles(fight, now)
        landOrbs(run, fight, now)
        landBlasts(run, boss, fight, now)
        when {
            fight.chargedAt in 0..now -> letGo(run, boss, fight, now)
            fight.chargedAt >= 0 || fight.blasts.isNotEmpty() -> {}
            fight.thrown < ORBS ->
                if (now >= fight.nextOrbAt && target != null) throwOrb(boss, fight, target, now)
            fight.orbs.isEmpty() -> charge(boss, fight, now)
        }
    }

    /** The ring of 12 tiles round it (free floor only). */
    private fun raiseRing(run: ThermyRun, boss: Npc, fight: EchoThermyFight) {
        for (tile in fight.tiles.filter { it.active }) {
            worldRepo.spotanimMap(echo_thermy_spotanims.tile_despawn, tile.coords)
        }
        fight.tiles.clear()
        for (tile in ringTiles(boss.coords)) {
            if (!fitsAt(tile, 1)) {
                continue
            }
            fight.tiles += EchoResonanceTile(tile)
            worldRepo.spotanimMap(echo_thermy_spotanims.tile_spawn, tile)
        }
    }

    /** Keeps each tile's glow showing while it lasts. */
    private fun showTiles(fight: EchoThermyFight, now: Int) {
        for (tile in fight.tiles) {
            if (tile.active && now - tile.shownAt >= TILE_GLOW_TICKS) {
                worldRepo.spotanimMap(echo_thermy_spotanims.tile_idle, tile.coords)
                tile.shownAt = now
            }
        }
    }

    private fun throwOrb(boss: Npc, fight: EchoThermyFight, target: Player, now: Int) {
        val enraged = boss.hitpoints * 2 <= boss.baseHitpointsLvl
        if (enraged && fight.enragedPattern == null) {
            fight.enragedPattern =
                if (random.of(2) == 0) ENRAGED_MAGIC_PATTERN else ENRAGED_RANGED_PATTERN
        }
        val style = styleOf(fight.thrown, fight.enragedPattern)
        boss.anim(EchoThermySeqs.attack)
        val travel =
            if (style == EchoOrbStyle.Ranged) echo_thermy_spotanims.ranged_travel
            else echo_thermy_spotanims.magic_travel
        val flight = worldRepo.projAnim(boss, target, travel, projanims.magic_spell)
        // The hit is queued a tick before the orb lands: it takes a tick to show.
        fight.orbs += EchoOrb(style, target, now + maxOf(0, flight.durations.serverDelay - 1))
        fight.thrown++
        fight.nextOrbAt = now + if (fight.thrown % GROUP == 0) GROUP_GAP else ORB_GAP
    }

    private fun landOrbs(run: ThermyRun, fight: EchoThermyFight, now: Int) {
        val landed = fight.orbs.filter { now >= it.landsAt }
        fight.orbs.removeAll(landed.toSet())
        for (orb in landed) {
            val player = orb.target
            if (!player.isValidTarget() || !run.instance.contains(player.coords)) {
                continue
            }
            val tile = fight.tiles.firstOrNull { it.active && it.coords == player.coords }
            val prayed = isProtected(player, orb.style)
            val damage = orbDamage(random.of(ORB_MAX - ORB_MIN + 1) + ORB_MIN, tile != null, prayed)
            val impact =
                if (orb.style == EchoOrbStyle.Ranged) echo_thermy_spotanims.ranged_impact
                else echo_thermy_spotanims.magic_impact
            worldRepo.spotanimMap(impact, player.coords)
            if (tile != null) {
                tile.active = false
                worldRepo.spotanimMap(
                    if (damage == 0) echo_thermy_spotanims.tile_shield
                    else echo_thermy_spotanims.tile_despawn,
                    tile.coords,
                )
            }
            player.queueImpactHit(run.boss ?: continue, 1, HitType.Typeless, damage)
        }
    }

    /** The twelfth orb has landed: it charges its special. */
    private fun charge(boss: Npc, fight: EchoThermyFight, now: Int) {
        boss.anim(EchoThermySeqs.special_charge)
        fight.chargedAt = now + SPECIAL_CHARGE
    }

    /** It lets the special go: each player's damage is set by where they stand now. */
    private fun letGo(run: ThermyRun, boss: Npc, fight: EchoThermyFight, now: Int) {
        fight.chargedAt = -1
        boss.anim(EchoThermySeqs.special_launch)
        for (player in instances.playersIn(run.instance).filter { it.isValidTarget() }) {
            val damage = specialDamage(distance(boss.coords, player.coords))
            val flight =
                worldRepo.projAnim(
                    boss,
                    player,
                    echo_thermy_spotanims.special_travel,
                    projanims.magic_spell,
                )
            fight.blasts +=
                EchoBlast(player, damage, now + maxOf(0, flight.durations.serverDelay - 1))
        }
        if (fight.blasts.isEmpty()) {
            nextCycle(run, boss, fight, now)
        }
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
        if (fight.blasts.isEmpty()) {
            nextCycle(run, boss, fight, now)
        }
    }

    /** It prays against the last style that hit it, and starts a new cycle of 12. */
    private fun nextCycle(run: ThermyRun, boss: Npc, fight: EchoThermyFight, now: Int) {
        fight.praying = fight.lastStyle
        showPrayer(boss, fight.praying)
        raiseRing(run, boss, fight)
        fight.thrown = 0
        fight.nextOrbAt = now + CYCLE_PAUSE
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
     * style, and a style it prays against does nothing, except the part that combat mastery passive
     * 6 (prayer penetration) lets through.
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
            hit.damage = hit.damage * masteries.prayerPenetration(source) / 100
        }
    }

    companion object {
        const val ORBS = 12
        const val GROUP = 3

        /** The wiki's max hit for its orbs; the least is a guess ("approximately 50" off-tile). */
        const val ORB_MAX = 51
        const val ORB_MIN = 25

        /** The special: the wiki's figures, a tile from it 117 and 13 less each tile on. */
        const val SPECIAL_MAX = 130
        const val SPECIAL_STEP = 13
        const val SPECIAL_MIN = 8

        /** Timings (guesses but its 2-tick attack speed): ticks to its first ring, and so on. */
        const val START_DELAY = 8
        const val FIRST_ORB_DELAY = 3
        const val ORB_GAP = 2
        const val GROUP_GAP = 5
        const val SPECIAL_CHARGE = 6
        const val CYCLE_PAUSE = 4

        /**
         * How long a tile's glow lasts before it is shown again (its animation, from the cache).
         */
        const val TILE_GLOW_TICKS = 2

        /** The cache's prayer head icons: protect from melee, missiles and magic are 0-2. */
        const val HEAD_ICONS_PRAYER = 440

        val ENRAGED_MAGIC_PATTERN =
            listOf(EchoOrbStyle.Magic, EchoOrbStyle.Ranged, EchoOrbStyle.Magic)
        val ENRAGED_RANGED_PATTERN =
            listOf(EchoOrbStyle.Ranged, EchoOrbStyle.Magic, EchoOrbStyle.Ranged)

        const val ENTER_MESSAGE =
            "The echo orb hums as you squeeze through. Something changed waits in the smoke."
        const val ENTER_UNMASKED_MESSAGE = "The smoke is thick here: you should cover your face."

        /**
         * The [index]th orb (from 0) of a cycle: [RRR] [MMM] [RRR] [MMM], or the enraged [pattern]
         * in every group once it has one.
         */
        fun styleOf(index: Int, pattern: List<EchoOrbStyle>?): EchoOrbStyle {
            if (pattern != null) {
                return pattern[index % GROUP]
            }
            return if ((index / GROUP) % 2 == 0) EchoOrbStyle.Ranged else EchoOrbStyle.Magic
        }

        /** What an orb of [rolled] does: on a tile with the right prayer nothing, on one half. */
        fun orbDamage(rolled: Int, onTile: Boolean, prayed: Boolean): Int =
            when {
                !onTile -> rolled
                prayed -> 0
                else -> rolled / 2
            }

        /** The special's damage to a player [distance] tiles from it (0: under it). */
        fun specialDamage(distance: Int): Int =
            maxOf(SPECIAL_MIN, SPECIAL_MAX - SPECIAL_STEP * distance)

        /** How far [tile] is from its 4x4 standing on [boss] (0 under it, 1 beside it). */
        fun distance(boss: CoordGrid, tile: CoordGrid): Int {
            val size = ThermyArena.SIZE
            val dx = maxOf(boss.x - tile.x, 0, tile.x - (boss.x + size - 1))
            val dz = maxOf(boss.z - tile.z, 0, tile.z - (boss.z + size - 1))
            return maxOf(dx, dz)
        }

        /**
         * The ring of 12 resonance tiles round its 4x4 standing on [boss]: a group of three on each
         * side, one tile out, two apart (where on each side is a guess: the wiki only shows a ring
         * of four groups of three).
         */
        fun ringTiles(boss: CoordGrid): List<CoordGrid> {
            val size = ThermyArena.SIZE
            val near = -2
            val far = size + 1
            val tiles = ArrayList<CoordGrid>()
            for (dx in listOf(-1, 1, 3)) tiles += boss.translate(dx, far)
            for (dz in listOf(0, 2, 4)) tiles += boss.translate(far, dz)
            for (dx in listOf(0, 2, 4)) tiles += boss.translate(dx, near)
            for (dz in listOf(-1, 1, 3)) tiles += boss.translate(near, dz)
            return tiles
        }
    }
}
