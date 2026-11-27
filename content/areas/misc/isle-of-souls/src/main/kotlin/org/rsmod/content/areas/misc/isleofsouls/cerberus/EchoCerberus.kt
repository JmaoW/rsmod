package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * Cerberus (Echo), the Master echo boss of Raging Echoes (OSRS Wiki, "Cerberus (Echo)", the page as
 * it stood when the league ended on 22 January 2025). Players who carry the Asgarnia echo orb (a
 * drop of Cerberus') can choose her at a winch; she has a lair of her own, the same copy of the
 * west lair as Cerberus'. Everything but her moves is [Cerberus]: she sits until someone walks into
 * the chamber, the flames go up behind them, she resets when the chamber stays empty, and she sits
 * down again after her death.
 *
 * Her moves come in blocks of [BLOCK] attacks, every [Cerberus.ATTACK_RATE] ticks ([styleOf],
 * [moveOf]):
 * - **One style a block**: magic in the first, ranged in the second, melee in the third, and round
 *   again. Ranged and magic come from up to her attack range; for melee she walks up and bites.
 * - **Lava** on the 4th and 8th attack of a block instead: two pools land [LAVA_REACH] tiles away
 *   from her target in two of the eight directions and spread one tile every [LAVA_SPREAD_TICKS]
 *   towards where the target stood, where they meet. The lava stays for the rest of the fight and
 *   burns whoever stands in it every tick (`CerberusAttacks.ECHO_LAVA_DAMAGE`).
 * - **Summoned Souls** after the 8th attack of every block (she howls, and her style changes) and
 *   once more when she first drops under half her hitpoints: three rows of three souls, each row a
 *   melee, a ranged and a magic soul in random order. The front row attacks west to east, then the
 *   row behind it, then the back row, [SOUL_SPACING] ticks apart. A soul hits for 30 unless its
 *   style is prayed against when it attacks; then it does nothing (they do not drain prayer). She
 *   keeps attacking while they do.
 */
class EchoCerberus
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
    attacks: CerberusAttacks,
    locRepo: LocRepository,
    locTypes: LocTypeList,
) :
    Cerberus(
        instances,
        npcRepo,
        npcTypes,
        interactions,
        collision,
        mapClock,
        players,
        random,
        attacks,
        locRepo,
        locTypes,
    ) {
    override val instanceType: TeamInstanceType
        get() = EchoCerberusInstance.type

    override val sitterType: NpcType
        get() = cerberus_npcs.echo_sitting

    override val bossType: NpcType
        get() = cerberus_npcs.echo_boss

    override fun startPlayer(player: Player) {
        player.softTimer(cerberus_timers.tick, 1)
        player.mes(
            "The echo orb hums as you turn the winch. Something stirs in the lair, " +
                "changed by the echoes."
        )
    }

    // Her turn --------------------------------------------------------------------------------

    override fun attack(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        val now = mapClock.cycle
        if (run.boss !== npc || run.phase != CerberusPhase.Awake || npc.actionDelay > now) {
            return
        }
        if (!target.isValidTarget() || !CerberusArena.inChamber(normal(run, target.coords))) {
            return
        }
        val turn = run.attacks + 1
        val move = moveOf(turn)
        // A bite needs her next to her target; until then she walks up and the turn waits.
        if (move == EchoMove.Standard && styleOf(turn) == CerberusStyle.Melee) {
            if (!isAdjacent(npc, target.coords)) {
                return
            }
        }
        run.target = target
        run.attacks = turn
        npc.actionDelay = now + ATTACK_RATE
        when (move) {
            EchoMove.Standard -> attacks.echoStandard(npc, target, styleOf(turn))
            EchoMove.Lava -> spitLava(run, npc, target, now)
        }
        if (turn % BLOCK == 0) {
            queueSouls(run, now + SOULS_AFTER_LAVA)
        }
    }

    /** She bites from next to her target in a melee block, and waits there for her lava. */
    override fun wantsMelee(run: CerberusRun): Boolean =
        styleOf(run.attacks + 1) == CerberusStyle.Melee

    override fun onFightTick(run: CerberusRun, boss: Npc, now: Int) {
        if (!run.halfSouls && boss.hitpoints * 2 < boss.baseHitpointsLvl) {
            run.halfSouls = true
            queueSouls(run, now)
        }
        if (run.soulsAt in 0..now && !soulsOut(run)) {
            run.soulsAt = -1
            summonEchoSouls(run, boss, now)
        }
        if (run.soulsAt < 0 && run.soulsQueued > 0 && !soulsOut(run)) {
            run.soulsQueued--
            run.soulsAt = now + SOULS_AFTER_LAVA
        }
    }

    // The Summoned Souls -----------------------------------------------------------------------

    /** Souls are to rise at [at], or after the ones that are out if some are. */
    private fun queueSouls(run: CerberusRun, at: Int) {
        if (run.soulsAt < 0) {
            run.soulsAt = at
        } else {
            run.soulsQueued++
        }
    }

    private fun summonEchoSouls(run: CerberusRun, boss: Npc, now: Int) {
        val target = run.target ?: return
        clearSouls(run)
        run.soulsSummoned = true
        attacks.howl(boss)
        var order = 0
        for (row in SOUL_ROWS) {
            val styles = shuffled(CerberusStyle.entries)
            for ((index, x) in SOUL_COLUMNS.withIndex()) {
                val style = styles[index]
                val npc = Npc(npcTypes[soulType(style)], real(run, CoordGrid(x, row, 0)))
                npc.mode = NpcMode.None
                npcRepo.add(npc, LIFETIME)
                npc.facePlayer(target)
                val attackAt = now + SOUL_FIRST_ATTACK + order * SOUL_SPACING
                run.souls += CerberusSoul(style, npc, attackAt, drains = false)
                order++
            }
        }
        run.soulsLeaveAt = now + SOUL_FIRST_ATTACK + (order - 1) * SOUL_SPACING + SOUL_LINGER
    }

    private fun <T> shuffled(list: List<T>): List<T> {
        val out = list.toMutableList()
        for (i in out.indices.reversed()) {
            val j = random.of(i + 1)
            out[i] = out[j].also { out[j] = out[i] }
        }
        return out
    }

    // Lava -------------------------------------------------------------------------------------

    private fun spitLava(run: CerberusRun, boss: Npc, target: Player, now: Int) {
        attacks.growl(boss)
        val goal = target.coords
        val directions = shuffled(DIRECTIONS)
        var pools = 0
        for ((dx, dz) in directions) {
            if (pools >= LAVA_POOLS) {
                break
            }
            val line = lavaLine(run, goal, dx, dz)
            if (line.size < 2) {
                continue
            }
            val lands = now + attacks.echoLavaFlight(boss, line.first())
            run.spreads += EchoLavaSpread(line, lands)
            pools++
        }
    }

    /**
     * The tiles a pool covers when it starts up to [LAVA_REACH] tiles from [goal] in the direction
     * ([dx], [dz]) and spreads back to [goal], first tile first. It starts nearer when the chamber
     * ends sooner; a direction with no room gives just [goal].
     */
    fun lavaLine(run: CerberusRun, goal: CoordGrid, dx: Int, dz: Int): List<CoordGrid> {
        var reach = 0
        for (step in 1..LAVA_REACH) {
            val tile = goal.translate(dx * step, dz * step)
            if (!onFloor(run, tile)) {
                break
            }
            reach = step
        }
        return (reach downTo 0).map { goal.translate(dx * it, dz * it) }
    }

    /** Whether [tile] (instance coordinates) is open floor of the chamber. */
    private fun onFloor(run: CerberusRun, tile: CoordGrid): Boolean =
        CerberusArena.inChamber(normal(run, tile)) && fitsAt(tile, 1)

    override fun tickPools(run: CerberusRun, now: Int) {
        val boss = run.boss
        if (boss == null) {
            run.spreads.clear()
            run.lava.clear()
            return
        }
        spreadLava(run, now)
        if (run.lava.isEmpty()) {
            return
        }
        for ((tile, shown) in run.lava) {
            if (now - shown >= FLAME_TICKS) {
                attacks.echoLavaFlame(tile)
                run.lava[tile] = now
            }
        }
        for (player in instances.playersIn(run.instance)) {
            if (player.isValidTarget() && player.coords in run.lava) {
                attacks.echoLavaBurn(boss, player)
            }
        }
    }

    /** Moves every spreading pool on to its next tile, when that is due. */
    private fun spreadLava(run: CerberusRun, now: Int) {
        val iterator = run.spreads.iterator()
        while (iterator.hasNext()) {
            val spread = iterator.next()
            while (spread.reached < spread.tiles.size && now >= spread.nextAt) {
                val tile = spread.tiles[spread.reached]
                if (tile !in run.lava) {
                    attacks.echoLavaFlame(tile)
                    run.lava[tile] = now
                }
                spread.reached++
                spread.nextAt += LAVA_SPREAD_TICKS
            }
            if (spread.reached >= spread.tiles.size) {
                iterator.remove()
            }
        }
    }

    // End of a fight ---------------------------------------------------------------------------

    override fun endSpecials(run: CerberusRun) {
        super.endSpecials(run)
        run.spreads.clear()
        run.lava.clear()
        run.soulsAt = -1
        run.soulsQueued = 0
        run.halfSouls = false
    }

    /** What she does with her [turn]th attack of a fight. */
    enum class EchoMove {
        Standard,
        Lava,
    }

    companion object {
        /** Attacks in a block of one style (wiki: eight). */
        const val BLOCK = 8

        /** The attacks of a block that are lava instead (wiki: the fourth and eighth). */
        val LAVA_TURNS = setOf(4, 8)

        /** Two pools at a time (wiki). */
        const val LAVA_POOLS = 2

        /** How far from her target a pool starts, and how fast it spreads (guesses). */
        const val LAVA_REACH = 5
        const val LAVA_SPREAD_TICKS = 1

        /** Ticks from her 8th attack to the howl (a guess: she spits the lava first). */
        const val SOULS_AFTER_LAVA = 3

        /** Ticks from the howl to the first soul's attack, between souls, and lingering after. */
        const val SOUL_FIRST_ATTACK = 5
        const val SOUL_SPACING = 2
        const val SOUL_LINGER = 4

        /**
         * The three rows of souls (normal-map z), front row first: the back of the chamber, behind
         * her, as Cerberus' one row is. Each row is the same three tiles wide ([SOUL_COLUMNS]).
         */
        val SOUL_ROWS = listOf(1254, 1255, 1256)
        val SOUL_COLUMNS = listOf(1239, 1240, 1241)

        /**
         * Ticks between showing a lava tile's flame again: how long the flame's animation (seq
         * 4501, 90 client ticks) lasts, read from the cache.
         */
        const val FLAME_TICKS = 3

        /** The eight directions a pool can come from (wiki: straight or diagonal). */
        val DIRECTIONS: List<Pair<Int, Int>> =
            listOf(-1 to -1, 0 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 0 to 1, 1 to 1)

        /** The style of her [turn]th attack (from 1): magic, ranged and melee, a block each. */
        fun styleOf(turn: Int): CerberusStyle =
            when (((turn - 1) / BLOCK) % 3) {
                0 -> CerberusStyle.Magic
                1 -> CerberusStyle.Ranged
                else -> CerberusStyle.Melee
            }

        /** Whether her [turn]th attack (from 1) is a standard attack or lava. */
        fun moveOf(turn: Int): EchoMove =
            if ((turn - 1) % BLOCK + 1 in LAVA_TURNS) EchoMove.Lava else EchoMove.Standard
    }
}
