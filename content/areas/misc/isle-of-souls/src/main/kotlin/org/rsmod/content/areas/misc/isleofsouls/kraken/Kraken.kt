package org.rsmod.content.areas.misc.isleofsouls.kraken

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.seq.SeqTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Kraken's pool in ordinary map coordinates (the real map, the boss room in the north of Kraken
 * Cove). The floor is two arms of shore round a lake, x 2269-2290 by z 10022-10044; the crevice
 * into it is at (2280, 10017) on the cove's side and the way out at (2280, 10021) inside. The
 * instance is a copy of the 5x4 zones x 2264-2303, z 10016-10047, which hold the pool and both
 * crevices. Read from the cache with `tools/dungeons/localmap.py`; the whirlpool tiles are the
 * map's spawn list (tsps and the wiki agree).
 */
object KrakenArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 283, copyZoneZ = 1252) {
                zoneWidth = 5
                zoneLength = 4
            }
        }

    /** Where players appear: just inside the pool's crevice (tsps: the boss side). */
    val start = CoordGrid(2280, 10022, 0)

    /** Where players leave to: the cove's side of the crevice (the real map). */
    val exit = CoordGrid(2280, 10016, 0)

    /** The big whirlpool (5x5) and the Kraken that rises from it share this south-west tile. */
    val bossSpot = CoordGrid(2278, 10034, 0)

    /** The middle of the big whirlpool, where a fishing explosive is aimed. */
    val bossCentre = CoordGrid(2280, 10036, 0)

    /** The four tentacle whirlpools round it. */
    val tentacleSpots =
        listOf(
            CoordGrid(2275, 10034, 0),
            CoordGrid(2275, 10038, 0),
            CoordGrid(2284, 10034, 0),
            CoordGrid(2284, 10038, 0),
        )
}

/** The pool as a kind of team instance. Registered with [TeamInstances] by `KrakenScript`. */
object KrakenInstance {
    const val NAME = "kraken"

    val type =
        TeamInstanceType(
            name = NAME,
            template = KrakenArena.template,
            entry = KrakenArena.start,
            exit = KrakenArena.exit,
        )
}

/**
 * One of the four tentacle whirlpools: the whirlpool while it is down, the Enormous Tentacle once
 * it has risen, or neither while a dead tentacle waits to come back.
 */
class KrakenPool(val spot: CoordGrid) {
    var whirlpool: Npc? = null
    var tentacle: Npc? = null

    /** When a tentacle killed while the Kraken was asleep comes back as its whirlpool. */
    var returnAt = -1
}

/** One team's pool. It lives as long as its [instance] has someone. */
class KrakenRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    override val waveCount: Int
        get() = 1

    var bossWhirlpool: Npc? = null
    var boss: Npc? = null

    /** Set when the Kraken is dying, so the run no longer owns it. */
    var dead = false

    val pools = KrakenArena.tentacleSpots.map(::KrakenPool)

    /** A fishing explosive is in the air: when the tentacles rise, and the Kraken after them. */
    var tentaclesWakeAt = -1
    var bossWakeAt = -1

    /** The player whose explosive is waking the pool. */
    var waker: Player? = null

    var lastUpkeep = -1

    val waking: Boolean
        get() = tentaclesWakeAt >= 0 || bossWakeAt >= 0

    val bossUp: Boolean
        get() = boss != null && !dead

    override fun allNpcs(): List<Npc> =
        listOfNotNull(bossWhirlpool, boss?.takeIf { !dead }) +
            pools.flatMap { listOfNotNull(it.whirlpool, it.tentacle) }

    override fun clearNpcs() {
        super.clearNpcs()
        bossWhirlpool = null
        boss = null
        for (pool in pools) {
            pool.whirlpool = null
            pool.tentacle = null
            pool.returnAt = -1
        }
        tentaclesWakeAt = -1
        bossWakeAt = -1
        waker = null
    }
}

/**
 * Runs a team's Kraken pool (OSRS Wiki, "Kraken" and "Enormous Tentacle"; tsps
 * `server/plugins/bosses/kraken`, from Leagues VI recordings). The loop (enter, leave, the run
 * tick, clean-up) is [WaveDirector]; each "wave" is one set of whirlpools.
 * - Disturbing one of the four small whirlpools raises an Enormous Tentacle, which fights the
 *   player who disturbed it. Once none of the four is still a whirlpool, disturbing the big one
 *   raises the Kraken. Before that it says "Nothing happens.".
 * - A fishing explosive thrown at the big whirlpool wakes everything: the tentacles still asleep
 *   rise two ticks after the explosive lands (rounded up to a tick), the Kraken two ticks after
 *   them. A second explosive while one is in the air does nothing and costs nothing; leaving the
 *   pool before the tentacles rise calls the wake off.
 * - The Kraken casts typeless magic up to [BOSS_MAX_HIT] every [ATTACK_RATE] ticks; the tentacles
 *   cast typeless "magical ranged" (their Ranged level against Magic defence) up to
 *   [TENTACLE_MAX_HIT], every [ATTACK_RATE] ticks. Neither moves.
 * - A tentacle killed while the Kraken is up stays dead. Killing the Kraken takes the tentacles
 *   with it, and all five whirlpools come back together [RESPAWN_TICKS] ticks later (the wiki; tsps
 *   saw the same in 108 private-room respawns). A tentacle killed while the Kraken sleeps comes
 *   back as its whirlpool after its own respawn time.
 *
 * The style rules (magic only, ranged a seventh, melee nothing) are in `KrakenScript`.
 */
class Kraken
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    private val players: PlayerList,
    private val attacks: NpcAttacks,
    private val seqTypes: SeqTypeList,
    private val random: GameRandom,
) : WaveDirector<KrakenRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = KrakenInstance.type

    override fun createRun(instance: TeamInstance): KrakenRun {
        val run = KrakenRun(instance, mapClock.cycle)
        // The whirlpools are already there when the first player squeezes in.
        run.nextWaveAt = mapClock.cycle + 1
        return run
    }

    override fun waveMessage(run: KrakenRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(kraken_timers.tick, 1)
    }

    override fun spawnWave(run: KrakenRun, inside: List<Player>) {
        run.dead = false
        run.boss = null
        run.bossWhirlpool = spawn(run, kraken_npcs.boss_whirlpool, KrakenArena.bossSpot)
        for (pool in run.pools) {
            pool.tentacle = null
            pool.returnAt = -1
            pool.whirlpool = spawn(run, kraken_npcs.tentacle_whirlpool, pool.spot)
        }
    }

    override fun engage(run: KrakenRun, npc: Npc, target: Player): Boolean {
        if (npc !== run.boss && run.pools.none { it.tentacle === npc }) {
            return false
        }
        engage(npc, target, ranged = true)
        return true
    }

    /** Keeps every risen tentacle and the Kraken on a player inside the pool. */
    override fun retargetExtras(run: KrakenRun, targets: List<Player>) {
        run.boss?.takeIf { !run.dead }?.let { retarget(run, it, targets) }
        for (pool in run.pools) {
            pool.tentacle?.let { retarget(run, it, targets) }
        }
    }

    override fun onWaveTick(run: KrakenRun) {
        val now = mapClock.cycle
        if (run.lastUpkeep == now) {
            return
        }
        run.lastUpkeep = now
        tendWake(run, now)
        tendPools(run, now)
    }

    override fun onWin(run: KrakenRun, inside: List<Player>) {
        // All five whirlpools come back together, for whoever is still in the pool.
        run.state = WaveState.WaitingForNextWave
        val ticks = random.of(RESPAWN_TICKS)
        run.nextWaveAt = mapClock.cycle + npcRepo.respawnSpeed.scale(ticks)
    }

    /**
     * [player] disturbs a tentacle whirlpool [whirlpool]: its tentacle rises and fights them.
     * Returns `false` if the whirlpool is not one of a live pool's.
     */
    fun disturbTentacle(player: Player, whirlpool: Npc): Boolean {
        val run = runOf(whirlpool) ?: return false
        val pool = run.pools.firstOrNull { it.whirlpool === whirlpool } ?: return false
        raiseTentacle(run, pool, player)
        return true
    }

    /**
     * [player] disturbs the big whirlpool. The Kraken only rises once no tentacle is still asleep
     * (the wiki). Returns `false` if nothing happens.
     */
    fun disturbBoss(player: Player, whirlpool: Npc): Boolean {
        val run = runOf(whirlpool) ?: return false
        if (run.bossWhirlpool !== whirlpool || run.waking) {
            return false
        }
        if (run.pools.any { it.whirlpool != null }) {
            return false
        }
        raiseBoss(run, player)
        return true
    }

    /** What throwing a fishing explosive at the big whirlpool did. */
    enum class Throw {
        Thrown,
        AlreadyWaking,
        NotHere,
    }

    /**
     * [player] throws a fishing explosive at the big whirlpool [whirlpool], whose middle is
     * [distance] tiles away (to its nearest tile). The caller takes the explosive and plays the
     * throw. tsps: it lands at client cycle 46 + 35 a tile; the tentacles rise two ticks after that
     * rounded up to a tick, and the Kraken two ticks after them (eight and ten ticks from three
     * tiles away, as recorded).
     */
    fun throwExplosive(player: Player, whirlpool: Npc, distance: Int): Throw {
        val run = runOf(whirlpool) ?: return Throw.NotHere
        if (run.bossWhirlpool !== whirlpool) {
            return Throw.NotHere
        }
        if (run.waking) {
            return Throw.AlreadyWaking
        }
        val lands = explosiveLandTicks(distance)
        run.waker = player
        run.tentaclesWakeAt = mapClock.cycle + lands + WAKE_DELAY
        run.bossWakeAt = run.tentaclesWakeAt + WAKE_DELAY
        return Throw.Thrown
    }

    /** The Kraken or a tentacle [npc] is within range of [target]: it casts if it is ready. */
    fun attack(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        val now = mapClock.cycle
        if (npc.actionDelay > now) {
            return
        }
        if (!target.isValidTarget() || !run.instance.contains(target.coords)) {
            return
        }
        val attack =
            when {
                npc === run.boss && !run.dead -> BOSS_ATTACK
                run.pools.any { it.tentacle === npc } -> TENTACLE_ATTACK
                else -> return
            }
        npc.actionDelay = now + ATTACK_RATE
        attacks.attack(npc, target, attack)
    }

    /** A tentacle [npc] has died (the death script plays it out and drops nothing). */
    fun tentacleDied(npc: Npc) {
        val run = runOf(npc) ?: return
        val pool = run.pools.firstOrNull { it.tentacle === npc } ?: return
        pool.tentacle = null
        if (run.bossUp || run.waking) {
            // It comes back with the others once the Kraken is dead.
            pool.returnAt = -1
            return
        }
        val rate = npcTypes[kraken_npcs.tentacle].respawnRate.takeIf { it > 0 }
        pool.returnAt = mapClock.cycle + npcRepo.respawnSpeed.scale(rate ?: TENTACLE_RETURN_TICKS)
    }

    /**
     * The Kraken [npc] has died (called by the death script, which then spawns its drops: that
     * publishes the kill). Its tentacles go with it. Returns where the drops fall: under the player
     * who gets them, since the Kraken lies in deep water.
     */
    fun bossDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        if (run.boss !== npc || run.dead) {
            return null
        }
        run.dead = true
        val hero = npc.findHero(players)
        val dropAt =
            hero?.coords?.takeIf { run.instance.contains(it) }
                ?: run.instance.region.normal[KrakenArena.start]
        win(run)
        return dropAt
    }

    /** How many of [player]'s team are in their pool now (the crevice's "Peek"). */
    fun teammatesInside(player: Player): Int {
        val instance = instances.teamInstance(player, instanceType) ?: return 0
        return instances.playersIn(instance).size
    }

    private fun tendWake(run: KrakenRun, now: Int) {
        if (!run.waking) {
            return
        }
        val waker = run.waker
        val wakerHere =
            waker != null && waker.isValidTarget() && run.instance.contains(waker.coords)
        if (run.tentaclesWakeAt >= 0) {
            if (!wakerHere) {
                // tsps: leaving before the tentacles rise calls the wake off.
                run.tentaclesWakeAt = -1
                run.bossWakeAt = -1
                run.waker = null
                return
            }
            if (now >= run.tentaclesWakeAt) {
                run.tentaclesWakeAt = -1
                for (pool in run.pools) {
                    if (pool.whirlpool != null) {
                        raiseTentacle(run, pool, checkNotNull(waker))
                    }
                }
            }
            return
        }
        if (now >= run.bossWakeAt) {
            run.bossWakeAt = -1
            val target = waker?.takeIf { wakerHere } ?: nearest(run)
            run.waker = null
            if (target != null && run.bossWhirlpool != null) {
                raiseBoss(run, target)
            }
        }
    }

    /** Brings back the whirlpools of tentacles killed while the Kraken sleeps. */
    private fun tendPools(run: KrakenRun, now: Int) {
        if (run.bossUp || run.waking || run.bossWhirlpool == null) {
            return
        }
        for (pool in run.pools) {
            if (pool.whirlpool != null || pool.tentacle != null || pool.returnAt < 0) {
                continue
            }
            if (now >= pool.returnAt) {
                pool.returnAt = -1
                pool.whirlpool = spawn(run, kraken_npcs.tentacle_whirlpool, pool.spot)
            }
        }
    }

    private fun nearest(run: KrakenRun): Player? =
        instances
            .playersIn(run.instance)
            .filter { it.isValidTarget() }
            .minByOrNull { it.distanceTo(run.instance.region.normal[KrakenArena.bossCentre]) }

    private fun raiseTentacle(run: KrakenRun, pool: KrakenPool, target: Player) {
        val whirlpool = pool.whirlpool ?: return
        if (whirlpool.isSlotAssigned) {
            npcRepo.del(whirlpool, Int.MAX_VALUE)
        }
        pool.whirlpool = null
        val tentacle = spawn(run, kraken_npcs.tentacle, pool.spot)
        pool.tentacle = tentacle
        rise(tentacle, seqTypes[kraken_seqs.tentacle_rise].tickDuration, target)

        tentacle.anim(kraken_seqs.tentacle_rise)
    }

    private fun raiseBoss(run: KrakenRun, target: Player) {
        val whirlpool = run.bossWhirlpool ?: return
        if (whirlpool.isSlotAssigned) {
            npcRepo.del(whirlpool, Int.MAX_VALUE)
        }
        run.bossWhirlpool = null
        val boss = spawn(run, kraken_npcs.boss, KrakenArena.bossSpot)
        run.boss = boss
        run.dead = false
        rise(boss, seqTypes[kraken_seqs.arise].tickDuration, target)
        boss.anim(kraken_seqs.arise)
    }

    /** A risen [npc] waits for its rising animation, then fights [target]. */
    private fun rise(npc: Npc, riseTicks: Int, target: Player) {
        npc.actionDelay = mapClock.cycle + maxOf(1, riseTicks)
        engage(npc, target, ranged = true)
    }

    companion object {
        /** The wiki: the Kraken and its tentacles cast every 4 ticks. */
        const val ATTACK_RATE = 4

        const val BOSS_MAX_HIT = 28
        const val TENTACLE_MAX_HIT = 2

        /** The wiki: all five whirlpools come back 10 to 14 ticks after the Kraken. */
        val RESPAWN_TICKS = 10..14

        /** tsps' fallback for a lone tentacle when its type has no respawn time. */
        const val TENTACLE_RETURN_TICKS = 25

        /**
         * Ticks between the explosive landing and the tentacles, and the tentacles and the Kraken.
         */
        const val WAKE_DELAY = 2

        /**
         * How far away a whirlpool can be disturbed or blown up from (tsps; the sight line too).
         */
        const val DISTURB_RANGE = 10

        /** Client cycles before the explosive leaves the hand, and its flight (tsps captures). */
        const val EXPLOSIVE_START = 28
        const val EXPLOSIVE_BASE = 46
        const val EXPLOSIVE_PER_TILE = 35

        /** The tick the explosive lands on, [distance] tiles away: its end cycle rounded up. */
        fun explosiveLandTicks(distance: Int): Int {
            val end = EXPLOSIVE_BASE + EXPLOSIVE_PER_TILE * maxOf(1, distance)
            return (end + CYCLES_PER_TICK - 1) / CYCLES_PER_TICK
        }

        fun explosiveEndCycle(distance: Int): Int =
            EXPLOSIVE_BASE + EXPLOSIVE_PER_TILE * maxOf(1, distance)

        private const val CYCLES_PER_TICK = 30

        val BOSS_ATTACK =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = kraken_seqs.cast,
                projectile = kraken_spotanims.boss_travel,
                projanim = projanims.magic_spell,
                impactSpot = kraken_spotanims.boss_impact,
                maxHit = BOSS_MAX_HIT,
                typeless = true,
            )

        val TENTACLE_ATTACK =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = kraken_seqs.tentacle_attack,
                projectile = kraken_spotanims.tentacle_travel,
                projanim = projanims.magic_spell,
                impactSpot = kraken_spotanims.tentacle_impact,
                maxHit = TENTACLE_MAX_HIT,
                typeless = true,
                magicalRanged = true,
            )
    }
}
