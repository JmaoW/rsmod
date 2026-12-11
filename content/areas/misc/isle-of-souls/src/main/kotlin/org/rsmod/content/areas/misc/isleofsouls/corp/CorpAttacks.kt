package org.rsmod.content.areas.misc.isleofsouls.corp

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.formulas.AccuracyFormulae
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.player.hit.modifier.PlayerHitModifier
import org.rsmod.api.player.hit.modifier.StandardPlayerHitModifier
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.isType
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** The Beast's four attacks. */
enum class CorpAttack {
    Melee,
    Magic,
    Drain,
    Split,
}

/**
 * The Corporeal Beast's attacks (OSRS Wiki, "Corporeal Beast/Strategies"; ids and timings from the
 * tsps rsprox capture, `tsps/docs/corporeal-beast.md`):
 * - One attack every 4 ticks. Beside one of its sides (not a corner) it swipes 40% of the time and
 *   casts each of its three spells 20% of the time; further away each spell a third of the time.
 * - **Melee swipe**: up to [MELEE_MAX]; Protect from Melee stops it.
 * - **Magic**: up to [MAGIC_MAX].
 * - **Draining magic**: up to [DRAIN_MAX]. On any hit that landed, a 0 included (capture), it
 *   drains Magic or Prayer by 1 or 2 and heals the Beast by half the damage. A spectral spirit
 *   shield halves a prayer drain.
 * - **Splitting magic** at the target's tile: up to [SPLIT_MAX] there and [SPLIT_NEAR_MAX] beside
 *   it, then six splits fly to tiles within 3 of it, each up to [SHARD_MAX] there and
 *   [SHARD_NEAR_MAX] beside it. It hits whoever stands there, not just the target.
 * - Protect from Magic takes only a third off any of the spells, splits included. The spells are
 *   rolled as magic and hit as typeless, so the usual full protection does not apply.
 *
 * The elysian spirit shield's proc (70%: a quarter off) is applied here too: the engine only does
 * it inside its npc max hit formulas, and every hit of the Beast has a fixed max.
 */
class CorpAttacks
@Inject
constructor(
    private val attacks: NpcAttacks,
    private val accuracy: AccuracyFormulae,
    private val masteries: CombatMasteryEffects,
    private val worldRepo: WorldRepository,
    private val projAnimTypes: ProjAnimTypeList,
    private val collision: CollisionFlagMap,
    private val random: GameRandom,
) {
    /** Which attack the Beast at [beast] uses on [target]. */
    fun choose(beast: CoordGrid, target: CoordGrid): CorpAttack {
        if (inMeleeRange(beast, target) && random.of(100) < MELEE_PERCENT) {
            return CorpAttack.Melee
        }
        return when (random.of(3)) {
            0 -> CorpAttack.Magic
            1 -> CorpAttack.Drain
            else -> CorpAttack.Split
        }
    }

    fun melee(npc: Npc, target: Player) {
        attacks.attack(npc, target, MELEE, onImpact = elysian)
    }

    /** The plain or the draining spell at [target]: a projectile from the Beast's middle tile. */
    fun cast(npc: Npc, target: Player, drain: Boolean) {
        if (!target.isValidTarget()) {
            return
        }
        val from = centreOf(npc.coords)
        val end = PROJ_START + chebyshev(from, target.coords) * PROJ_PER_TILE
        val proj =
            ProjAnim.fromCoordToPlayer(
                    from,
                    target,
                    (if (drain) corp_spotanims.drain_travel else corp_spotanims.plain_travel).id,
                    projAnimTypes[projanims.magic_spell],
                )
                .copy(
                    startTime = PROJ_START,
                    endTime = end,
                    startHeight = PROJ_START_HEIGHT,
                    endHeight = PROJ_END_HEIGHT,
                )
        worldRepo.projAnim(proj)
        val max = if (drain) DRAIN_MAX else MAGIC_MAX
        val landed = accuracy.rollMagicAccuracy(npc, target, random)
        val rolled = if (landed) random.of(0..max) else 0
        val spell =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = if (drain) corp_seqs.shoot_drain else corp_seqs.shoot_plain,
                maxHit = max,
                hitDelay = ticksFor(end),
                typeless = true,
            )
        val onImpact = NpcImpactListener { victim, hit ->
            magicReduction(victim, hit)
            if (drain && landed) {
                drainStat(npc, victim, hit.damage)
            }
        }
        attacks.attack(npc, target, spell, onImpact = onImpact, presetDamage = rolled)
    }

    /**
     * The splitting spell at [tile]: the shot leaves now, and [schedule] runs its landing (in ticks
     * from now). [victims] gives the players who can be hit when it lands.
     */
    fun split(
        npc: Npc,
        tile: CoordGrid,
        victims: () -> List<Player>,
        schedule: (Int, () -> Unit) -> Unit,
    ) {
        npc.anim(corp_seqs.shoot_split)
        val from = centreOf(npc.coords)
        val end = PROJ_START + chebyshev(from, tile) * PROJ_PER_TILE
        shoot(from, tile, PROJ_START, end, PROJ_START_HEIGHT, 0)
        // Hits are queued a tick before they show (as with the Echo Thermy's orbs).
        schedule(maxOf(0, ticksFor(end) - 1)) {
            if (npc.hitpoints <= 0 || !npc.isSlotAssigned) {
                return@schedule
            }
            worldRepo.spotanimMap(corp_spotanims.split_splash, tile, delay = HIT_SHOW_CYCLES)
            blast(npc, tile, SPLIT_MAX, SPLIT_NEAR_MAX, victims())
            for (shard in shardTiles(tile)) {
                val landing = SHARD_BASE + chebyshev(tile, shard) * SHARD_PER_TILE
                shoot(tile, shard, SHARD_START, landing + HIT_SHOW_CYCLES, 0, 0, HIT_SHOW_CYCLES)
                worldRepo.spotanimMap(
                    corp_spotanims.split_splash,
                    shard,
                    delay = landing + HIT_SHOW_CYCLES,
                )
                schedule(ticksFor(landing)) {
                    if (npc.hitpoints > 0 && npc.isSlotAssigned) {
                        blast(npc, shard, SHARD_MAX, SHARD_NEAR_MAX, victims())
                    }
                }
            }
        }
    }

    /**
     * Picks six different tiles in the 7x7 round [centre], not the centre itself, that a player
     * could stand on (capture: six).
     */
    fun shardTiles(centre: CoordGrid): List<CoordGrid> {
        val tiles = ArrayList<CoordGrid>(SHARDS)
        var tries = 0
        while (tiles.size < SHARDS && tries++ < SHARD_TRIES) {
            val dx = random.of(-SHARD_RADIUS..SHARD_RADIUS)
            val dz = random.of(-SHARD_RADIUS..SHARD_RADIUS)
            if (dx == 0 && dz == 0) {
                continue
            }
            val tile = centre.translate(dx, dz)
            if (tile in tiles || !walkable(tile)) {
                continue
            }
            tiles += tile
        }
        return tiles
    }

    /** Up to [max] to each of [victims] on [tile] and [nearMax] to those beside it. */
    private fun blast(npc: Npc, tile: CoordGrid, max: Int, nearMax: Int, victims: List<Player>) {
        for (victim in victims) {
            if (!victim.isValidTarget() || victim.coords.level != tile.level) {
                continue
            }
            val reach = chebyshev(victim.coords, tile)
            if (reach > 1) {
                continue
            }
            val cap = if (reach == 0) max else nearMax
            val damage =
                if (accuracy.rollMagicAccuracy(npc, victim, random)) random.of(0..cap) else 0
            victim.queueImpactHit(
                npc,
                1,
                HitType.Typeless,
                minOf(damage, victim.hitpoints),
                modifier = beastModifier(magic = true),
            )
        }
    }

    /**
     * What every hit of the Beast that is not one of its attacks goes through (the stomp, the
     * splits): the usual modifiers, a third off a magic hit under Protect from Magic, the elysian
     * proc and the fourth mastery passive.
     */
    fun beastModifier(magic: Boolean): PlayerHitModifier = PlayerHitModifier { target ->
        with(StandardPlayerHitModifier) { modify(target) }
        if (magic) {
            magicReduction(target, this)
        } else {
            elysianProc(target, this)
        }
        damage = masteries.reduceDamageTaken(target, damage)
    }

    private val elysian = NpcImpactListener { target, hit -> elysianProc(target, hit) }

    /** Protect from Magic keeps two thirds of a spell; then the elysian proc. */
    private fun magicReduction(target: Player, hit: HitBuilder) {
        if (target.vars[varbits.protect_from_magic] == 1) {
            hit.damage = hit.damage * PRAYED_KEEPS / PRAYED_OF
        }
        elysianProc(target, hit)
    }

    private fun elysianProc(target: Player, hit: HitBuilder) {
        if (hit.damage <= 0 || !wears(target, corp_objs.elysian_spirit_shield)) {
            return
        }
        if (random.of(ELYSIAN_ODDS) < ELYSIAN_PROCS) {
            hit.damage = hit.damage * ELYSIAN_KEEPS / ELYSIAN_OF
        }
    }

    /** The draining spell landed on [target] for [damage]: a stat goes down and the Beast heals. */
    private fun drainStat(npc: Npc, target: Player, damage: Int) {
        val prayer = random.of(2) == 0
        var amount = random.of(DRAIN_MIN..DRAIN_MAX_LEVELS)
        if (prayer && wears(target, corp_objs.spectral_spirit_shield)) {
            // The spectral spirit shield halves it; an odd point is kept half of the time.
            amount = amount / 2 + if (amount % 2 == 1 && random.of(2) == 0) 1 else 0
        }
        if (amount > 0) {
            target.statSub(if (prayer) stats.prayer else stats.magic, amount, 0)
            target.mes("Your ${if (prayer) "Prayer" else "Magic"} has been slightly drained!")
        }
        if (npc.isSlotAssigned && npc.hitpoints > 0) {
            npc.healHitpoints(damage / 2)
        }
    }

    private fun walkable(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and CollisionFlag.BLOCK_WALK) == 0

    private fun shoot(
        from: CoordGrid,
        to: CoordGrid,
        start: Int,
        end: Int,
        startHeight: Int,
        endHeight: Int,
        delay: Int = 0,
    ) {
        val proj =
            ProjAnim.fromCoordToCoord(
                    from,
                    to,
                    corp_spotanims.split_travel.id,
                    projAnimTypes[projanims.magic_spell],
                )
                .copy(
                    startTime = start + delay,
                    endTime = end,
                    startHeight = startHeight,
                    endHeight = endHeight,
                )
        worldRepo.projAnim(proj)
    }

    companion object {
        const val ATTACK_RATE = 4
        const val MELEE_PERCENT = 40

        const val MELEE_MAX = 33
        const val MAGIC_MAX = 65
        const val DRAIN_MAX = 55
        const val SPLIT_MAX = 40
        const val SPLIT_NEAR_MAX = 30
        const val SHARD_MAX = 30
        const val SHARD_NEAR_MAX = 20

        const val DRAIN_MIN = 1
        const val DRAIN_MAX_LEVELS = 2

        /** Protect from Magic takes a third off: two thirds are kept. */
        const val PRAYED_KEEPS = 2
        const val PRAYED_OF = 3

        const val ELYSIAN_ODDS = 10
        const val ELYSIAN_PROCS = 7
        const val ELYSIAN_KEEPS = 3
        const val ELYSIAN_OF = 4

        const val SIZE = 5

        /** Projectiles leave the Beast's middle at cycle 21 and take 10 cycles a tile (capture). */
        const val PROJ_START = 21
        const val PROJ_PER_TILE = 10
        const val PROJ_START_HEIGHT = 190
        const val PROJ_END_HEIGHT = 124

        /** The splits: start 10, land at 31 + 10 a tile (capture). */
        const val SHARDS = 6
        const val SHARD_RADIUS = 3
        const val SHARD_START = 10
        const val SHARD_BASE = 31
        const val SHARD_PER_TILE = 10
        private const val SHARD_TRIES = 100

        /**
         * The hits are queued a tick before they land, so what is seen there is pushed back a tick.
         */
        const val HIT_SHOW_CYCLES = 30

        val MELEE =
            NpcAttack(style = NpcAttackStyle.Melee, anim = corp_seqs.swipe, maxHit = MELEE_MAX)

        /** Ticks until a projectile [cycles] long lands (at least 1). */
        fun ticksFor(cycles: Int): Int = maxOf(1, (cycles + CYCLES_PER_TICK - 1) / CYCLES_PER_TICK)

        private const val CYCLES_PER_TICK = 30

        fun centreOf(sw: CoordGrid): CoordGrid = sw.translate(SIZE / 2, SIZE / 2)

        fun chebyshev(a: CoordGrid, b: CoordGrid): Int = maxOf(abs(a.x - b.x), abs(a.z - b.z))

        /** Beside one of the Beast's sides, not a corner: where its claws reach. */
        fun inMeleeRange(beast: CoordGrid, player: CoordGrid): Boolean {
            if (player.level != beast.level) {
                return false
            }
            val alongX = player.x >= beast.x && player.x < beast.x + SIZE
            val alongZ = player.z >= beast.z && player.z < beast.z + SIZE
            return (alongX && (player.z == beast.z - 1 || player.z == beast.z + SIZE)) ||
                (alongZ && (player.x == beast.x - 1 || player.x == beast.x + SIZE))
        }

        /** Whether [player] stands under the Beast whose south-west tile is [beast]. */
        fun underneath(beast: CoordGrid, player: CoordGrid): Boolean =
            player.level == beast.level &&
                player.x >= beast.x &&
                player.x < beast.x + SIZE &&
                player.z >= beast.z &&
                player.z < beast.z + SIZE

        fun wears(player: Player, shield: org.rsmod.game.type.obj.ObjType): Boolean =
            player.worn[Wearpos.LeftHand.slot]?.isType(shield) == true
    }
}
