package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.interact.InteractionPlayerOp
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * Cerberus' west lair in ordinary map coordinates (the real map, map square 19_19). The instance is
 * a copy of the block of 6x6 zones x 1216-1263, z 1216-1263 on all levels. The chamber's floor is x
 * 1231-1249 by z 1243-1256; a passage three tiles wide (x 1239-1241) runs south from it to the
 * portcullis at (1239, 1225), the way back to the Key Master. Read from the cache with
 * `tools/dungeons/collision.py` and `census.py`.
 *
 * The real lair has three such chambers, one behind each of the Key Master's winches; they are the
 * same shape. The isle uses this one for all three winches.
 */
object CerberusArena {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 152, copyZoneZ = 152) {
                zoneWidth = 6
                zoneLength = 6
            }
        }

    /** Where players appear: at the south end of the passage, just inside the portcullis. */
    val start = CoordGrid(1240, 1227, 0)

    /** Where players leave to: in front of the Key Master (the real map). */
    val exit = CerberusRoom.keyMasterFront

    /** Cerberus is 5x5. This is the south-west tile of the spot she sits on (the map's spawn). */
    const val SIZE = 5
    val bossSpot = CoordGrid(1238, 1250, 0)

    /** The chamber's floor: a player in here wakes her up, and keeps her awake. */
    const val CHAMBER_MIN_X = 1231
    const val CHAMBER_MAX_X = 1249
    const val CHAMBER_MIN_Z = 1243
    const val CHAMBER_MAX_Z = 1256

    /**
     * The wall of flames: the last row of the passage before the chamber, all three tiles of it.
     * Where the real flames stand is not on the wiki; this row is a guess.
     */
    const val FLAMES_Z = 1242
    val flames = (1239..1241).map { CoordGrid(it, FLAMES_Z, 0) }

    /**
     * Where the three Summoned Souls rise from the river, west to east (the wiki's map of them):
     * the back row of the chamber, behind Cerberus.
     */
    val soulSpots =
        listOf(CoordGrid(1239, 1256, 0), CoordGrid(1240, 1256, 0), CoordGrid(1241, 1256, 0))

    fun inChamber(normal: CoordGrid): Boolean =
        normal.x in CHAMBER_MIN_X..CHAMBER_MAX_X && normal.z in CHAMBER_MIN_Z..CHAMBER_MAX_Z
}

/**
 * The Key Master's room in the real map, between the Taverley Dungeon and the lairs: the cave from
 * the dungeon, the Key Master at the crossing, and the three winches (west, north and east).
 */
object CerberusRoom {
    /** Where players land when they crawl in from the Taverley Dungeon. */
    val arrival = CoordGrid(1310, 1238, 0)

    /** The Key Master stands at the crossing of the three passages (the wiki's map). */
    val keyMaster = CoordGrid(1310, 1251, 0)

    /** The tile south of the Key Master, where players come back out of a lair. */
    val keyMasterFront = CoordGrid(1310, 1248, 0)

    /** The three winches, west, north and east. */
    val winches =
        listOf(CoordGrid(1291, 1254, 0), CoordGrid(1307, 1269, 0), CoordGrid(1328, 1254, 0))

    /** The cave's three pieces in the hellhound area of the Taverley Dungeon. */
    val taverleyCave =
        listOf(CoordGrid(2874, 9846, 0), CoordGrid(2874, 9847, 0), CoordGrid(2874, 9848, 0))

    /** The tile west of the Taverley Dungeon's cave, where players land when they crawl back. */
    val taverleyFront = CoordGrid(2873, 9847, 0)
}

/** The lair as a kind of team instance. Registered with [TeamInstances] by `CerberusScript`. */
object CerberusInstance {
    const val NAME = "cerberus"

    val type =
        TeamInstanceType(
            name = NAME,
            template = CerberusArena.template,
            entry = CerberusArena.start,
            exit = CerberusArena.exit,
        )
}

/** Where a team's Cerberus is in her fight. */
enum class CerberusPhase {
    /** Sitting in the middle of her chamber, waiting for someone to walk in. */
    Asleep,

    /** Standing up: she cannot be attacked yet. */
    Rising,

    /** Fighting. */
    Awake,

    /** Dead, until she sits in her chamber again. */
    Dead,
}

/** The three styles of Cerberus' attacks and of her souls. */
enum class CerberusStyle {
    Melee,
    Ranged,
    Magic,
}

/** What Cerberus does on her turn (OSRS Wiki, "Cerberus/Strategies", "Attack pattern"). */
enum class CerberusMove {
    Standard,
    Triple,
    Souls,
    Lava,
}

/** One piece of a triple attack still to come: [style] at [at], at the player [target]. */
class CerberusPending(val at: Int, val style: CerberusStyle, val target: Player)

/**
 * One Summoned Soul, standing at its spot: it attacks its target once at [attackAt] with its
 * [style], then lingers until the souls go back to the river. [drains]: the right prayer turns its
 * hit into a prayer drain (Cerberus' souls) rather than nothing at all (the Echo's).
 */
class CerberusSoul(
    val style: CerberusStyle,
    val npc: Npc,
    val attackAt: Int,
    val drains: Boolean = true,
) {
    var attacked = false
}

/** A soul's attack in flight: when it lands, [protected] says whether it drains or hurts. */
class CerberusSoulHit(
    val at: Int,
    val target: Player,
    val soul: Npc,
    val protected: Boolean,
    val drains: Boolean = true,
)

/**
 * One of the Echo's lava pools spreading along [tiles] (instance coordinates), from where it lands
 * to where its target stood: the pool reaches tile `reached` at [nextAt], then one more tile every
 * `EchoCerberus.LAVA_SPREAD_TICKS`.
 */
class EchoLavaSpread(val tiles: List<CoordGrid>, var nextAt: Int) {
    var reached = 0
}

/** A lava pool on [tile] (instance coordinates): it lands at [landsAt] and burns until [endsAt]. */
class CerberusPool(val tile: CoordGrid, val landsAt: Int, val endsAt: Int) {
    var landed = false
}

/** One team's lair. It lives as long as its [instance] has someone. */
class CerberusRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    override val waveCount: Int
        get() = 1

    var phase = CerberusPhase.Asleep

    /** Cerberus sitting, while [phase] is [CerberusPhase.Asleep] or `Rising`. */
    var sitter: Npc? = null

    /** Cerberus awake, from the end of her rise until she dies or sits down again. */
    var boss: Npc? = null

    /** The player she fights: whoever walked in first, while they stay in the chamber. */
    var target: Player? = null

    var awakeAt = 0
    var respawnAt = 0

    /** The tick the chamber was last seen with nobody in it while she was awake; -1 if not. */
    var emptySince = -1

    /** Her attacks since she stood up: the pattern of specials counts them. */
    var attacks = 0

    /** Whether the souls have been summoned in this fight, for "Defeat Cerberus before ...". */
    var soulsSummoned = false

    val pending = ArrayList<CerberusPending>()
    val souls = ArrayList<CerberusSoul>()
    val soulHits = ArrayList<CerberusSoulHit>()
    var soulsLeaveAt = 0
    val pools = ArrayList<CerberusPool>()

    /** Whether the flames are up across the passage. */
    var flamesUp = false

    /** The players in the chamber when she last died, if the souls never came out in that fight. */
    var cleanKillers: List<Player> = emptyList()

    /** Whether she was last aimed to fight from next to her target (the Echo's melee attacks). */
    var engagedMelee = false

    // The Echo only (see EchoCerberus) ------------------------------------------------------

    /**
     * Lava on the chamber floor, for the rest of the fight: each tile and when its flame last
     * showed.
     */
    val lava = LinkedHashMap<CoordGrid, Int>()

    /** Pools still spreading towards where their target stood. */
    val spreads = ArrayList<EchoLavaSpread>()

    /** When the next souls rise (-1: none on the way), and how many more are waiting. */
    var soulsAt = -1
    var soulsQueued = 0

    /** Whether the souls that come when she drops under half her hitpoints have come. */
    var halfSouls = false

    init {
        // She sits in her chamber from the start.
        nextWaveAt = startClock + FIRST_SPAWN_DELAY
    }

    override fun allNpcs(): List<Npc> = listOfNotNull(sitter, boss) + souls.map { it.npc }

    override fun clearNpcs() {
        super.clearNpcs()
        sitter = null
        boss = null
        souls.clear()
    }

    private companion object {
        const val FIRST_SPAWN_DELAY = 1
    }
}

/**
 * Runs a team's fight with Cerberus (OSRS Wiki, "Cerberus" and "Cerberus/Strategies"). The instance
 * loop (enter, leave, the run tick, clean-up) is [WaveDirector]; the run has one "wave", which sits
 * Cerberus down in her chamber, and never ends.
 *
 * She sits there, not attackable, until a player walks into the chamber; she then stands up
 * ([RISE_TICKS]), the wall of flames goes up across the passage behind them, and she fights. She
 * follows her target round the chamber and attacks every [ATTACK_RATE] ticks from up to
 * [CerberusNpcEdits.ATTACK_RANGE] tiles; how each attack looks and hits is [CerberusAttacks]. Her
 * attacks follow the wiki's pattern ([nextMove]):
 * - the **triple attack** is her first, and then every tenth: magic, ranged two ticks later and a
 *   melee bite two ticks after that, which reaches the player wherever they are;
 * - from under [SOULS_BELOW] hitpoints, every seventh is the **Summoned Souls**: she howls and
 *   three souls rise behind her, each of one style, and attack her target once each from west to
 *   east, [SOUL_SPACING] ticks apart. The right protection prayer turns a soul's 30 damage into a
 *   drain of 30 prayer points (15 with a spectral spirit shield; the elysian lowers the damage to
 *   22);
 * - from under [LAVA_BELOW] hitpoints, every fifth is **lava**: she growls and spits three pools of
 *   fire, one at her target and two at random in the chamber. Standing on one as it lands hurts for
 *   10; standing in it after that burns every second tick (`Breath.CerberusLava`).
 *
 * Specials take turns by the wiki's priority (triple, then souls, then lava) and each has a one in
 * ten chance of being a standard attack instead. With nobody in the chamber for [RESET_TICKS] she
 * sits down again with all her hitpoints. When she dies the drops fall at her middle, the flames,
 * souls and pools go, and she sits down again [RESPAWN_TICKS] later (scaled by the event's respawn
 * speed).
 *
 * The Echo version of the fight ([EchoCerberus]) reuses all of this but her moves.
 */
open class Cerberus
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    protected val players: PlayerList,
    protected val random: GameRandom,
    protected val attacks: CerberusAttacks,
    protected val locRepo: LocRepository,
    protected val locTypes: LocTypeList,
) : WaveDirector<CerberusRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    override val instanceType: TeamInstanceType
        get() = CerberusInstance.type

    /** Cerberus sitting in her chamber, and Cerberus awake. */
    protected open val sitterType: NpcType
        get() = cerberus_npcs.sitting

    protected open val bossType: NpcType
        get() = cerberus_npcs.boss

    override fun createRun(instance: TeamInstance): CerberusRun =
        CerberusRun(instance, mapClock.cycle)

    override fun waveMessage(run: CerberusRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(cerberus_timers.tick, 1)
        player.mes("You turn the winch and the gate rises. You step into Cerberus' lair.")
    }

    override fun spawnWave(run: CerberusRun, inside: List<Player>) {
        sitDown(run)
    }

    /** Cerberus is aimed in [onWaveTick], not as one of the run's `monsters`. */
    override fun engage(run: CerberusRun, npc: Npc, target: Player): Boolean = false

    override fun onWin(run: CerberusRun, inside: List<Player>) {}

    override fun onRunEnded(run: CerberusRun) {
        clearFlames(run)
    }

    override fun onWaveTick(run: CerberusRun) {
        val now = mapClock.cycle
        val inChamber = chamberPlayers(run)
        when (run.phase) {
            CerberusPhase.Asleep -> if (inChamber.isNotEmpty()) rise(run, inChamber.first(), now)
            CerberusPhase.Rising -> if (now >= run.awakeAt) awaken(run, now)
            CerberusPhase.Awake -> fight(run, inChamber, now)
            CerberusPhase.Dead -> if (now >= run.respawnAt) sitDown(run)
        }
        tickPools(run, now)
    }

    /** The valid players standing in the chamber of [run]'s lair. */
    fun chamberPlayers(run: CerberusRun): List<Player> =
        instances.playersIn(run.instance).filter {
            it.isValidTarget() && CerberusArena.inChamber(normal(run, it.coords))
        }

    /** [coords] (inside the instance) as the matching tile of the real map. */
    fun normal(run: CerberusRun, coords: CoordGrid): CoordGrid {
        val base = run.instance.region.normal[ORIGIN]
        return CoordGrid(ORIGIN.x + coords.x - base.x, ORIGIN.z + coords.z - base.z, coords.level)
    }

    /** [normal], a tile of the real lair, as the matching tile of [run]'s copy. */
    fun real(run: CerberusRun, normal: CoordGrid): CoordGrid = run.instance.region.normal[normal]

    // Sitting, standing up, sitting down ------------------------------------------------------

    private fun sitDown(run: CerberusRun) {
        run.sitter = spawn(run, sitterType, CerberusArena.bossSpot)
        run.phase = CerberusPhase.Asleep
        run.target = null
        run.emptySince = -1
    }

    private fun rise(run: CerberusRun, target: Player, now: Int) {
        val sitter = run.sitter ?: return
        run.phase = CerberusPhase.Rising
        run.target = target
        run.awakeAt = now + RISE_TICKS
        sitter.anim(cerberus_seqs.stand_up)
        sitter.facePlayer(target)
    }

    /** The rise is over: the sitting Cerberus makes way for the one that fights. */
    private fun awaken(run: CerberusRun, now: Int) {
        val sitter = run.sitter
        val spot = sitter?.coords ?: real(run, CerberusArena.bossSpot)
        sitter?.let { npcRepo.del(it, Int.MAX_VALUE) }
        run.sitter = null
        val boss = Npc(npcTypes[bossType], spot)
        boss.mode = NpcMode.None
        npcRepo.add(boss, LIFETIME)
        run.boss = boss
        run.phase = CerberusPhase.Awake
        run.attacks = 0
        run.soulsSummoned = false
        run.engagedMelee = false
        run.emptySince = -1
        boss.actionDelay = now + FIRST_ATTACK_DELAY
        raiseFlames(run)
    }

    /**
     * Nobody has been in the chamber for a while: she goes back to sitting, with all her hitpoints,
     * and the flames go down.
     */
    private fun reset(run: CerberusRun) {
        run.boss?.let { npcRepo.del(it, Int.MAX_VALUE) }
        run.boss = null
        endSpecials(run)
        clearFlames(run)
        sitDown(run)
    }

    // The fight --------------------------------------------------------------------------------

    private fun fight(run: CerberusRun, inChamber: List<Player>, now: Int) {
        val boss = run.boss?.takeIf { it.isSlotAssigned && it.hitpoints > 0 } ?: return
        if (inChamber.isEmpty()) {
            if (run.emptySince < 0) {
                run.emptySince = now
            } else if (now - run.emptySince >= RESET_TICKS) {
                reset(run)
                return
            }
        } else {
            run.emptySince = -1
        }
        val target = targetOf(run, boss, inChamber)
        if (target != null) {
            aim(run, boss, target)
        }
        landPending(run, boss, now)
        tickSouls(run, now)
        onFightTick(run, boss, now)
    }

    /** Called every tick of the fight, after her aim and the souls. */
    protected open fun onFightTick(run: CerberusRun, boss: Npc, now: Int) {}

    /** Whether she should fight from next to her target right now, rather than from range. */
    protected open fun wantsMelee(run: CerberusRun): Boolean = false

    /** The player she fights: her target while they are in the chamber, or else the nearest. */
    private fun targetOf(run: CerberusRun, boss: Npc, inChamber: List<Player>): Player? {
        val current = run.target
        if (current != null && current in inChamber) {
            return current
        }
        val nearest = inChamber.minByOrNull { it.distanceTo(boss) }
        run.target = nearest
        return nearest
    }

    /**
     * Keeps her on [target]: she walks up to attacking range and fights from there, or right up to
     * them while she [wantsMelee].
     */
    private fun aim(run: CerberusRun, boss: Npc, target: Player) {
        if (boss.isDelayed) {
            return
        }
        val current = (boss.interaction as? InteractionPlayerOp)?.target
        val melee = wantsMelee(run)
        if (current !== target || run.engagedMelee != melee) {
            engage(boss, target, ranged = !melee)
            run.engagedMelee = melee
        }
        // The engine drops a chase that strays further than her `maxRange` from where she spawned.
        boss.spawnCoords = target.coords
    }

    /**
     * Her turn has come round, with [target] in range (called by the script's AI handler, which the
     * engine runs when she can attack them). Does nothing while her attack delay runs.
     */
    open fun attack(npc: Npc, target: Player) {
        val run = runOf(npc) ?: return
        val now = mapClock.cycle
        if (run.boss !== npc || run.phase != CerberusPhase.Awake || npc.actionDelay > now) {
            return
        }
        if (!target.isValidTarget() || !CerberusArena.inChamber(normal(run, target.coords))) {
            return
        }
        run.target = target
        npc.actionDelay = now + ATTACK_RATE
        run.attacks++
        when (nextMove(run.attacks, npc.hitpoints, random.of(SPECIAL_SKIP_ODDS) == 0)) {
            CerberusMove.Standard -> attacks.standard(npc, target, pickStyle(npc, target))
            CerberusMove.Triple -> triple(run, npc, target, now)
            CerberusMove.Souls -> summonSouls(run, npc, target, now)
            CerberusMove.Lava -> spitLava(run, npc, target, now)
        }
    }

    /** Her standard attack's style: a bite only from next to her target, else ranged or magic. */
    private fun pickStyle(npc: Npc, target: Player): CerberusStyle {
        val adjacent = isAdjacent(npc, target.coords)
        return if (adjacent) {
            CerberusStyle.entries[random.of(CerberusStyle.entries.size)]
        } else if (random.of(2) == 0) {
            CerberusStyle.Ranged
        } else {
            CerberusStyle.Magic
        }
    }

    private fun triple(run: CerberusRun, npc: Npc, target: Player, now: Int) {
        attacks.standard(npc, target, CerberusStyle.Magic)
        run.pending += CerberusPending(now + TRIPLE_SPACING, CerberusStyle.Ranged, target)
        run.pending += CerberusPending(now + TRIPLE_SPACING * 2, CerberusStyle.Melee, target)
    }

    /** The rest of a triple attack, on time, if her target is still in the chamber. */
    private fun landPending(run: CerberusRun, boss: Npc, now: Int) {
        if (run.pending.isEmpty()) {
            return
        }
        val due = run.pending.filter { now >= it.at }
        run.pending.removeAll(due.toSet())
        for (piece in due) {
            val target = piece.target
            if (!target.isValidTarget() || !run.instance.contains(target.coords)) {
                continue
            }
            boss.facePlayer(target)
            attacks.standard(boss, target, piece.style)
        }
    }

    // The Summoned Souls -----------------------------------------------------------------------

    private fun summonSouls(run: CerberusRun, boss: Npc, target: Player, now: Int) {
        clearSouls(run)
        run.soulsSummoned = true
        attacks.howl(boss)
        val styles = CerberusStyle.entries.toMutableList()
        for (i in styles.indices.reversed()) {
            val j = random.of(i + 1)
            styles[i] = styles[j].also { styles[j] = styles[i] }
        }
        for ((index, spot) in CerberusArena.soulSpots.withIndex()) {
            val style = styles[index]
            val npc = Npc(npcTypes[soulType(style)], real(run, spot))
            npc.mode = NpcMode.None
            npcRepo.add(npc, LIFETIME)
            npc.facePlayer(target)
            run.souls += CerberusSoul(style, npc, now + SOUL_FIRST_ATTACK + index * SOUL_SPACING)
        }
        run.soulsLeaveAt = now + SOUL_FIRST_ATTACK + (styles.size - 1) * SOUL_SPACING + SOUL_LINGER
    }

    /** Whether [run] has souls out, or soul attacks still in flight. */
    protected fun soulsOut(run: CerberusRun): Boolean =
        run.souls.isNotEmpty() || run.soulHits.isNotEmpty()

    private fun tickSouls(run: CerberusRun, now: Int) {
        if (run.souls.isEmpty() && run.soulHits.isEmpty()) {
            return
        }
        val target = run.target
        for (soul in run.souls) {
            if (soul.attacked || now < soul.attackAt) {
                continue
            }
            soul.attacked = true
            if (target == null || !target.isValidTarget()) {
                continue
            }
            val protected = attacks.isProtected(target, soul.style)
            val lands = attacks.soulAttack(soul.npc, target, soul.style, echo = !soul.drains)
            // The hit is queued a tick before the projectile lands: it takes a tick to land.
            run.soulHits +=
                CerberusSoulHit(now + lands - 1, target, soul.npc, protected, soul.drains)
        }
        val landed = run.soulHits.filter { now >= it.at }
        run.soulHits.removeAll(landed.toSet())
        for (hit in landed) {
            if (hit.target.isValidTarget() && run.instance.contains(hit.target.coords)) {
                attacks.soulLands(hit.soul, hit.target, hit.protected, hit.drains)
            }
        }
        if (run.souls.isNotEmpty() && now >= run.soulsLeaveAt) {
            for (soul in run.souls) {
                soul.npc.say(SOUL_PARTING[random.of(SOUL_PARTING.size)])
            }
            clearSouls(run)
        }
    }

    protected fun clearSouls(run: CerberusRun) {
        for (soul in run.souls) {
            if (soul.npc.isSlotAssigned) {
                npcRepo.del(soul.npc, Int.MAX_VALUE)
            }
        }
        run.souls.clear()
    }

    // Lava -------------------------------------------------------------------------------------

    private fun spitLava(run: CerberusRun, boss: Npc, target: Player, now: Int) {
        attacks.growl(boss)
        val tiles = lavaTiles(run, boss, target.coords)
        for (tile in tiles) {
            val lands = now + attacks.lavaFlight(boss, tile)
            run.pools += CerberusPool(tile, lands, lands + LAVA_TICKS)
        }
    }

    /**
     * The three tiles the pools land on: the one [player] stands on and two at random on the
     * chamber's open floor, none under Cerberus.
     */
    fun lavaTiles(run: CerberusRun, boss: Npc, player: CoordGrid): List<CoordGrid> {
        val tiles = LinkedHashSet<CoordGrid>()
        tiles += player
        val floor = ArrayList<CoordGrid>()
        for (x in CerberusArena.CHAMBER_MIN_X..CerberusArena.CHAMBER_MAX_X) {
            for (z in CerberusArena.CHAMBER_MIN_Z..CerberusArena.CHAMBER_MAX_Z) {
                val tile = real(run, CoordGrid(x, z, 0))
                if (tile != player && !underBoss(boss, tile) && fitsAt(tile, 1)) {
                    floor += tile
                }
            }
        }
        while (tiles.size < LAVA_POOLS && floor.isNotEmpty()) {
            tiles += floor.removeAt(random.of(floor.size))
        }
        return tiles.toList()
    }

    protected open fun tickPools(run: CerberusRun, now: Int) {
        if (run.pools.isEmpty()) {
            return
        }
        val boss = run.boss
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        val iterator = run.pools.iterator()
        while (iterator.hasNext()) {
            val pool = iterator.next()
            if (now >= pool.endsAt || boss == null) {
                iterator.remove()
                continue
            }
            if (now < pool.landsAt) {
                continue
            }
            val standing = inside.filter { it.coords == pool.tile }
            if (!pool.landed) {
                pool.landed = true
                attacks.poolLands(pool.tile)
                standing.forEach { attacks.lavaSplash(boss, it) }
            } else if ((now - pool.landsAt) % LAVA_BURN_RATE == 0) {
                standing.forEach { attacks.lavaBurn(boss, it) }
            }
        }
    }

    // The flames -------------------------------------------------------------------------------

    private fun raiseFlames(run: CerberusRun) {
        if (run.flamesUp) {
            return
        }
        val type = locTypes[cerberus_locs.flames]
        for (tile in CerberusArena.flames) {
            locRepo.add(
                real(run, tile),
                type,
                LIFETIME,
                LocAngle.West,
                LocShape.CentrepieceStraight,
            )
        }
        run.flamesUp = true
    }

    private fun clearFlames(run: CerberusRun) {
        if (!run.flamesUp) {
            return
        }
        val type = locTypes[cerberus_locs.flames]
        for (tile in CerberusArena.flames) {
            val coords = real(run, tile)
            val loc = locRepo.findExact(coords, type)
            if (loc != null) {
                locRepo.del(loc, Int.MAX_VALUE)
            }
        }
        run.flamesUp = false
    }

    /**
     * Where [player], passing the flame on [flame] (instance coordinates), comes out: the tile on
     * the other side of it, into the chamber or back down the passage.
     */
    fun acrossFlames(player: Player, flame: CoordGrid): CoordGrid =
        if (player.coords.z < flame.z) flame.translate(0, 1) else flame.translate(0, -1)

    // Death ------------------------------------------------------------------------------------

    protected open fun endSpecials(run: CerberusRun) {
        run.pending.clear()
        run.soulHits.clear()
        clearSouls(run)
        run.pools.clear()
    }

    /**
     * Cerberus has died (called by the death script, which then plays the death and spawns the
     * drops: that publishes the kill). Ends her specials and the flames, and returns where the
     * drops fall: her middle.
     */
    fun bossDied(npc: Npc): CoordGrid? {
        val run = runOf(npc) ?: return null
        if (run.boss !== npc) {
            return null
        }
        run.cleanKillers = if (run.soulsSummoned) emptyList() else chamberPlayers(run)
        endSpecials(run)
        clearFlames(run)
        run.boss = null
        run.phase = CerberusPhase.Dead
        run.respawnAt = mapClock.cycle + npcRepo.respawnSpeed.scale(RESPAWN_TICKS)
        return npc.coords.translate(CerberusArena.SIZE / 2, CerberusArena.SIZE / 2)
    }

    /**
     * The players in the chamber when [npc], a Cerberus, died before her souls came out in that
     * fight: they get "Defeat Cerberus Before She Summons Souls".
     */
    fun killedBeforeSouls(npc: Npc): List<Player> = runOf(npc)?.cleanKillers.orEmpty()

    /** How many of [player]'s team are in their lair right now, for the winch's "Peek". */
    fun teammatesInside(player: Player): Int {
        val instance = instances.teamInstance(player, instanceType) ?: return 0
        return instances.playersIn(instance).size
    }

    /** The player who gets [npc]'s drops. */
    fun heroOf(npc: Npc): Player? = npc.findHero(players)

    companion object {
        const val HITPOINTS = 600

        /** She attacks every 6 ticks (wiki). */
        const val ATTACK_RATE = 6

        /** Ticks from a player walking in to her being attackable: her stand-up animation. */
        const val RISE_TICKS = 3

        /** Ticks from standing up to her first attack (a guess). */
        const val FIRST_ATTACK_DELAY = 2

        /** Ticks between the pieces of the triple attack (wiki: two). */
        const val TRIPLE_SPACING = 2

        /** Under these hitpoints the souls (400, two thirds) and the lava (200) join in (wiki). */
        const val SOULS_BELOW = 400
        const val LAVA_BELOW = 200

        /** One in this many specials is a standard attack instead (wiki: 10%). */
        const val SPECIAL_SKIP_ODDS = 10

        /** Ticks from the howl to the first soul's attack, and between the souls (guesses). */
        const val SOUL_FIRST_ATTACK = 5
        const val SOUL_SPACING = 2

        /** Ticks the souls stay after the last one attacks, before they go back (a guess). */
        const val SOUL_LINGER = 4

        const val LAVA_POOLS = 3

        /** How long a pool burns after it lands, and how often it burns who stands in it. */
        const val LAVA_TICKS = 10
        const val LAVA_BURN_RATE = 2

        /** Nobody in the chamber for this long and she sits down again (a guess). */
        const val RESET_TICKS = 10

        /** Ticks from her death until she sits in her chamber again (wiki: 15). */
        const val RESPAWN_TICKS = 15

        /** The south-west corner of the block the instance copies. */
        val ORIGIN = CoordGrid(1216, 1216, 0)

        val SOUL_PARTING = listOf("Join us.", "I obey.", "Steal your soul.")

        /**
         * What she does on her [attack]th turn with [hitpoints] left; [skipSpecial] is the one in
         * ten chance that a souls or lava turn is a standard attack. The triple attack comes first
         * and every tenth turn after; souls every seventh and lava every fifth once she is low
         * enough, in that order of priority (wiki).
         */
        fun nextMove(attack: Int, hitpoints: Int, skipSpecial: Boolean): CerberusMove =
            when {
                attack % 10 == 1 -> CerberusMove.Triple
                skipSpecial -> CerberusMove.Standard
                attack % 7 == 0 && hitpoints < SOULS_BELOW -> CerberusMove.Souls
                attack % 5 == 0 && hitpoints < LAVA_BELOW -> CerberusMove.Lava
                else -> CerberusMove.Standard
            }

        fun soulType(style: CerberusStyle): NpcType =
            when (style) {
                CerberusStyle.Melee -> cerberus_npcs.soul_melee
                CerberusStyle.Ranged -> cerberus_npcs.soul_ranged
                CerberusStyle.Magic -> cerberus_npcs.soul_magic
            }

        fun underBoss(boss: Npc, tile: CoordGrid): Boolean =
            tile.x >= boss.coords.x &&
                tile.x < boss.coords.x + CerberusArena.SIZE &&
                tile.z >= boss.coords.z &&
                tile.z < boss.coords.z + CerberusArena.SIZE

        /** Next to Cerberus' 5x5, diagonally too: where her bite reaches. */
        fun isAdjacent(boss: Npc, tile: CoordGrid): Boolean {
            val minX = boss.coords.x
            val minZ = boss.coords.z
            val maxX = minX + CerberusArena.SIZE - 1
            val maxZ = minZ + CerberusArena.SIZE - 1
            val dx = if (tile.x < minX) minX - tile.x else if (tile.x > maxX) tile.x - maxX else 0
            val dz = if (tile.z < minZ) minZ - tile.z else if (tile.z > maxZ) tile.z - maxZ else 0
            return maxOf(dx, dz) == 1
        }
    }
}
