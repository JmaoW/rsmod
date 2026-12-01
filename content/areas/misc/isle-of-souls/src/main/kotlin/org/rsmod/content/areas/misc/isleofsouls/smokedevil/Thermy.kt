package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varns
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.vars.typePlayerUidVarn
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.content.areas.misc.isleofsouls.dungeons.SmokeMasks
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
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
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.stat.StatType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Thermonuclear smoke devil's lair in ordinary map coordinates (the real map, the north-west
 * corner of the Smoke Devil Dungeon). The floor is x 2351-2376 by z 9439-9459, walled all round;
 * its east wall holds the two crevices, the way in at (2378, 9452) on the dungeon's side and the
 * way out at (2377, 9452) on the lair's. The instance is a copy of the 5x4 zones x 2344-2383, z
 * 9432-9463, which holds the floor and both crevices. Read from the cache with
 * `tools/dungeons/collision.py` and `census.py`.
 */
object ThermyArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 293, copyZoneZ = 1179) {
                zoneWidth = 5
                zoneLength = 4
            }
        }

    /** Where players appear: just inside the lair's crevice. */
    val start = CoordGrid(2376, 9452, 0)

    /** Where players leave to: the dungeon's side of the crevice (the real map). */
    val exit = CoordGrid(2379, 9452, 0)

    /** The boss is 4x4. This is the south-west tile of the spot it stands on (the map's spawn). */
    const val SIZE = 4
    val bossSpot = CoordGrid(2360, 9452, 0)

    /**
     * Where the Echo stands instead, in the middle of its pools: recorded in Leagues VI (tsps,
     * rsprox.net 1161: every recorded Echo stood here), 2 east and 4 south of [bossSpot].
     */
    val echoSpot = CoordGrid(2362, 9448, 0)

    /** The four smoke devils of the real room, where the map's spawn list has them. */
    val devilSpots =
        listOf(
            CoordGrid(2351, 9448, 0),
            CoordGrid(2354, 9455, 0),
            CoordGrid(2358, 9445, 0),
            CoordGrid(2367, 9455, 0),
        )
}

/** Who last attacked a npc: the combat scripts set it as the hit lands. */
private val Npc.aggressivePlayer by typePlayerUidVarn(varns.aggressive_player)

/** The lair as a kind of team instance. Registered with [TeamInstances] by `ThermyScript`. */
object ThermyInstance {
    const val NAME = "thermonuclear_smoke_devil"

    val type =
        TeamInstanceType(
            name = NAME,
            template = ThermyArena.template,
            entry = ThermyArena.start,
            exit = ThermyArena.exit,
        )
}

/** One of the lair's smoke devils: where it lives, the one alive now, and when the next comes. */
class ThermyDevil(val spot: CoordGrid) {
    var npc: Npc? = null
    var respawnAt = 0
}

/** One team's lair. It lives as long as its [instance] has someone. */
class ThermyRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    /** The Echo's fight (see `EchoThermy`), while it is on; `null` in a Thermonuclear lair. */
    var echo: EchoThermyFight? = null

    override val waveCount: Int
        get() = 1

    var boss: Npc? = null

    /** Set when the boss is dying, so the run no longer owns it. */
    var dead = false

    /** Set once someone has attacked this boss: it is not aggressive, so it waits until then. */
    var engaged = false

    /** Where the drops of the last kill fall, set when it dies. */
    var dropAt: CoordGrid? = null

    /** The lair's smoke devils, which live and die on their own (they are not the run's wave). */
    val devils = ThermyArena.devilSpots.map(::ThermyDevil)

    /** Used so that however many players tick the lair in one game tick, its upkeep runs once. */
    var lastUpkeep = -1

    override fun allNpcs(): List<Npc> = listOfNotNull(boss?.takeIf { !dead })

    override fun clearNpcs() {
        super.clearNpcs()
        boss = null
    }
}

/**
 * Runs a team's lair of the Thermonuclear smoke devil (OSRS Wiki, "Thermonuclear smoke devil"). The
 * loop (enter, leave, the run tick, clean-up) is [WaveDirector]; the fight is one wave: the boss
 * stands in the middle of the lair and waits until it is attacked, then throws smoke at whoever is
 * nearest every [ATTACK_RATE] ticks. When it dies the drops fall and, after the wiki's
 * [RESPAWN_TICKS], the next one appears for whoever is still in the lair.
 * - Its attack is "magical ranged": its Ranged level against the target's Magic defence, up to
 *   [MAX_HIT], and typeless, so no protection prayer stops it.
 * - The lair's four smoke devils come back [ThermyRun.devils] after their own respawn time.
 * - The lair is smokier than the dungeon: every [SMOKE_INTERVAL] ticks a player with nothing over
 *   their face ([SmokeMasks]) coughs, takes [SMOKE_DAMAGE] (never their last hitpoint) and loses a
 *   level of [SMOKE_DRAINED], down to half the base level (never below 1). The wiki gives no
 *   numbers: guesses.
 *
 * The Echo version ([EchoThermy]) is this lair with its own boss and fight.
 */
open class Thermy
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    protected val players: PlayerList,
    protected val attacks: NpcAttacks,
    protected val masks: SmokeMasks,
) : WaveDirector<ThermyRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = ThermyInstance.type

    /** The boss of this lair. */
    protected open val bossType: NpcType
        get() = thermy_npcs.boss

    /** The south-west tile of the spot the boss stands on (the real map's; the instance's copy). */
    protected open val bossSpot: CoordGrid
        get() = ThermyArena.bossSpot

    /** Called when the boss appears (or comes back after a kill) in [run]'s lair. */
    protected open fun onBossSpawned(run: ThermyRun, boss: Npc) {}

    override fun createRun(instance: TeamInstance): ThermyRun {
        val run = ThermyRun(instance, mapClock.cycle)
        // It is already in its lair when the first player squeezes in.
        run.nextWaveAt = mapClock.cycle + 1
        return run
    }

    override fun waveMessage(run: ThermyRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(thermy_timers.tick, 1)
        if (masks.covers(player)) {
            player.mes(ENTER_MESSAGE)
        } else {
            player.mes(ENTER_UNMASKED_MESSAGE)
        }
    }

    override fun spawnWave(run: ThermyRun, inside: List<Player>) {
        run.dead = false
        run.engaged = false
        val boss = spawn(run, bossType, bossSpot)
        run.boss = boss
        onBossSpawned(run, boss)
    }

    /** The boss is aimed from [retargetExtras]; it is not one of the run's `monsters`. */
    override fun engage(run: ThermyRun, npc: Npc, target: Player): Boolean {
        if (npc !== run.boss) {
            return false
        }
        engage(npc, target, ranged = true)
        return true
    }

    override fun retargetExtras(run: ThermyRun, targets: List<Player>) {
        val boss = run.boss?.takeIf { !run.dead && run.engaged } ?: return
        retarget(run, boss, targets)
    }

    override fun onWin(run: ThermyRun, inside: List<Player>) {
        // It comes back in the same lair after the wiki's 15 ticks, for whoever is still in it:
        // each kill counts, and the next starts with the next spawn.
        run.state = WaveState.WaitingForNextWave
        run.nextWaveAt = mapClock.cycle + npcRepo.respawnSpeed.scale(RESPAWN_TICKS)
    }

    override fun onRunEnded(run: ThermyRun) {
        for (devil in run.devils) {
            val npc = devil.npc ?: continue
            if (npc.isSlotAssigned) {
                npcRepo.del(npc, Int.MAX_VALUE)
            }
            devil.npc = null
        }
    }

    /**
     * Someone attacked the boss [npc]: from now on it fights, nearest player first, and it turns on
     * the one who hit it now.
     */
    open fun provoked(npc: Npc) {
        val run = runOf(npc) ?: return
        if (run.boss !== npc || run.dead) {
            return
        }
        run.engaged = true
        val attacker = interactions.resolvePlayer(npc.aggressivePlayer) ?: return
        if (attacker.isValidTarget() && run.instance.contains(attacker.coords)) {
            engage(npc, attacker, ranged = true)
        }
    }

    /** The boss is within range of [target]: it throws its smoke if it is ready. */
    open fun attack(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        val now = mapClock.cycle
        if (run.boss !== npc || run.dead || npc.actionDelay > now) {
            return
        }
        if (!target.isValidTarget() || !run.instance.contains(target.coords)) {
            return
        }
        run.engaged = true
        npc.actionDelay = now + ATTACK_RATE
        attacks.attack(npc, target, ATTACK)
    }

    /**
     * The boss has died (called by the death script, which then spawns its drops: that publishes
     * the kill). Returns where the drops fall.
     */
    open fun bossDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        if (run.boss !== npc || run.dead) {
            return null
        }
        onBossDied(run)
        run.dead = true
        run.engaged = false
        val dropAt = npc.coords.translate(ThermyArena.SIZE / 2, ThermyArena.SIZE / 2)
        run.dropAt = dropAt
        win(run)
        return dropAt
    }

    /** Called as the boss dies, before the run counts the kill. */
    protected open fun onBossDied(run: ThermyRun) {}

    /**
     * What the lair does every tick besides the fight, once per lair whoever calls it: brings the
     * smoke devils back and lets the smoke get at the players.
     */
    fun upkeep(player: Player) {
        val run = runOf(player) ?: return
        val now = mapClock.cycle
        if (run.lastUpkeep == now) {
            return
        }
        run.lastUpkeep = now
        tendDevils(run, now)
        if (now % SMOKE_INTERVAL == 0) {
            for (inside in instances.playersIn(run.instance)) {
                breathe(inside)
            }
        }
    }

    private fun tendDevils(run: ThermyRun, now: Int) {
        for (devil in run.devils) {
            val npc = devil.npc
            if (npc != null && npc.isSlotAssigned) {
                continue
            }
            if (npc != null) {
                // It died: the next one comes after the smoke devil's own respawn time.
                devil.npc = null
                devil.respawnAt =
                    now + npcRepo.respawnSpeed.scale(npcTypes[thermy_npcs.smoke_devil].respawnRate)
            }
            if (now < devil.respawnAt) {
                continue
            }
            val spawned =
                Npc(npcTypes[thermy_npcs.smoke_devil], run.instance.region.normal[devil.spot])
            npcRepo.add(spawned, LIFETIME)
            devil.npc = spawned
        }
    }

    /** The lair's smoke reaches [player] if nothing covers their face. */
    fun breathe(player: Player) {
        if (masks.covers(player)) {
            return
        }
        if (player.hitpoints <= 1) {
            player.say("*wheeze*")
            return
        }
        player.say("*cough*")
        player.queueHit(1, HitType.Typeless, minOf(SMOKE_DAMAGE, player.hitpoints - 1))
        for (stat in SMOKE_DRAINED) {
            if (player.stat(stat) > maxOf(1, player.statBase(stat) / 2)) {
                player.statSub(stat, 1, 0)
            }
        }
    }

    /** How many of [player]'s team are in their lair now (the crevice's "Peek"). */
    fun teammatesInside(player: Player): Int {
        val instance = instances.teamInstance(player, instanceType) ?: return 0
        return instances.playersIn(instance).size
    }

    /** The player who gets [npc]'s drops. */
    fun heroOf(npc: Npc): Player? = npc.findHero(players)

    companion object {
        /** The wiki: 2 ticks between attacks. */
        const val ATTACK_RATE = 2

        /** The wiki's max hit. */
        const val MAX_HIT = 8

        /** Ticks between the boss's death and the next one (wiki: 15). */
        const val RESPAWN_TICKS = 15

        /** A smoke devil's lifetime as the lair keeps it: the lair removes it when it closes. */
        const val LIFETIME = 100_000

        /** Guesses: the wiki only says the lair hurts more than the dungeon (1 every 4 ticks). */
        const val SMOKE_INTERVAL = 4
        const val SMOKE_DAMAGE = 3

        val SMOKE_DRAINED: List<StatType> =
            listOf(
                stats.attack,
                stats.strength,
                stats.defence,
                stats.ranged,
                stats.magic,
                stats.agility,
            )

        const val ENTER_MESSAGE = "You squeeze through the crevice into the smoke devils' lair."
        const val ENTER_UNMASKED_MESSAGE =
            "You squeeze into the lair. The smoke is thick here: you should cover your face."

        val ATTACK =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                projectile = thermy_spotanims.smoke_travel,
                projanim = projanims.magic_spell,
                sound = BossSynths.thermy_attack,
                maxHit = MAX_HIT,
                typeless = true,
                magicalRanged = true,
            )
    }
}
