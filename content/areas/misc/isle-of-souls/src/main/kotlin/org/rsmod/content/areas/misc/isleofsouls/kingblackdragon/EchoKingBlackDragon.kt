package org.rsmod.content.areas.misc.isleofsouls.kingblackdragon

import jakarta.inject.Inject
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.hit.queueHit
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.opPlayer2
import org.rsmod.api.player.disablePrayers
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.zulrah.PlayerVenom
import org.rsmod.content.other.dragonfire.Breath
import org.rsmod.content.other.dragonfire.DragonSeqs
import org.rsmod.content.other.dragonfire.DragonWard
import org.rsmod.content.other.dragonfire.Dragonfire
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** The Echo's breaths (wiki, "King Black Dragon (Echo)", Mechanics). */
enum class EchoKbdBreath {
    /** A slow fireball at the tile the target stands on: an X of fire where it lands. */
    Dragonfire,

    /** At the target's tile: a cross of electricity that drains every stat each tick. */
    Shocking,

    /** At the target's tile: freezes whoever it lands on. */
    Icy,

    /** A glob of venom at the target's tile that erupts into pools of venom round it. */
    Toxic,

    /** Pink dragonfire at the target (it follows them): turns their prayers off. */
    Corrupting,
}

/** Where the fight is (wiki): the first half, the dragons it summons at 50%, then enraged. */
enum class EchoKbdPhase {
    Fighting,
    Summoning,
    Enraged,
}

/**
 * A breath in flight: it lands on [tile] (the [Breath.Corrupting] one on [target]) at [landsAt].
 */
class EchoKbdLanding(
    val breath: EchoKbdBreath,
    val tile: CoordGrid,
    val target: Player,
    val landsAt: Int,
)

/** The electricity of a shocking breath on [tiles], until [endsAt]. */
class EchoKbdShock(val tiles: Set<CoordGrid>, val endsAt: Int)

/** The Echo's fight, kept on its [KbdRun.echo]. */
class EchoKbdFight(val boss: Npc) {
    var phase = EchoKbdPhase.Fighting
    var target: Player? = null
    var attackAt = 0
    var walkDest: CoordGrid? = null

    /** The last breath it used (for the tests and the debug command). */
    var lastBreath: EchoKbdBreath? = null

    val landings = ArrayList<EchoKbdLanding>()
    val shocks = ArrayList<EchoKbdShock>()

    /** Tiles with a pool of venom on them, and the tick each dries up. */
    val venom = HashMap<CoordGrid, Int>()

    val enraged: Boolean
        get() = phase == EchoKbdPhase.Enraged
}

/**
 * The King Black Dragon (Echo), the Wilderness echo boss of Raging Echoes (OSRS Wiki, "King Black
 * Dragon (Echo)", the page as it stood when the league ended). Players carrying the Wilderness echo
 * orb choose it at the lever; it has a lair of its own, the same lair as the King Black Dragon's.
 * It never bites: it walks after its target until it is within [BREATH_RANGE] tiles and breathes
 * every [ATTACK_RATE] ticks, one of five breaths at random ([EchoKbdBreath]):
 * - **Dragonfire**: a slow fireball at the tile the target stands on. Where it lands, every tile of
 *   an X ([xTiles]: the middle and the four diagonal neighbours, out to two tiles when enraged)
 *   burns like the King Black Dragon's fire ([Breath.KingBlackDragon]: 65 unprotected, 15 with a
 *   shield, nothing with a shield and an antifire potion).
 * - **Shocking**: at the target's tile. Whoever is on the cross ([crossTiles]) as it lands is hurt
 *   like its special breaths ([Breath.KingBlackDragonSpecial]); the electricity stays [SHOCK_TICKS]
 *   ticks ([SHOCK_TICKS_ENRAGED] enraged) and every tick drains [SHOCK_DRAIN] from every stat but
 *   Hitpoints of whoever stands on it.
 * - **Icy**: at the target's tile. Whoever is on it as it lands is hurt like the special breaths
 *   and frozen for [FREEZE_TICKS] ticks.
 * - **Toxic**: a glob at the target's tile. Whoever is on it is hit for up to [VENOM_GLOB_MAX] (not
 *   dragonfire) and envenomed; it erupts into [VENOM_POOLS] pools of venom on floor tiles up to
 *   [VENOM_REACH] tiles away (twice as many enraged) that last [VENOM_TICKS] ticks and envenom
 *   whoever stands in one.
 * - **Corrupting**: pink dragonfire at the target, which follows them: the fire's damage, and every
 *   prayer turned off (as Vorkath's).
 *
 * At half its hitpoints it becomes immune to damage and summons four black dragons round the lair
 * (`DragonScript`'s echo black dragons, a normal black dragon's stats). The dragonfire and the
 * shocking breath hurt the black dragons too (the electricity every tick). Once they are all dead
 * it can be hurt again and is **enraged**: it breathes every [ATTACK_RATE_ENRAGED] ticks, its X of
 * fire is 5x5, the electricity lasts [SHOCK_TICKS_ENRAGED] ticks and the venom erupts twice.
 *
 * Players in a team: its target is the one it is after; every breath on a tile hurts anyone on it.
 */
class EchoKingBlackDragon
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    players: PlayerList,
    private val random: GameRandom,
    private val worldRepo: WorldRepository,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val dragonfire: Dragonfire,
    private val venom: PlayerVenom,
    private val masteries: CombatMasteryEffects,
    private val npcHitModifier: NpcHitModifier,
) : KingBlackDragon(instances, npcRepo, npcTypes, interactions, collision, mapClock, players) {
    override val instanceType: TeamInstanceType
        get() = EchoKbdInstance.type

    override val bossType: NpcType
        get() = echo_kbd_npcs.boss

    override fun startPlayer(player: Player) {
        player.softTimer(kbd_timers.tick, 1)
        player.mes(ENTER_MESSAGE)
    }

    override fun onBossSpawned(run: KbdRun, boss: Npc) {
        val fight = EchoKbdFight(boss)
        fight.attackAt = mapClock.cycle + FIRST_ATTACK_DELAY
        run.echo = fight
    }

    /** Its black dragons: a melee chase next to the player, their breath from further away. */
    override fun engage(run: KbdRun, npc: Npc, target: Player): Boolean {
        if (npc.type.id != echo_kbd_npcs.dragon.id) {
            return false
        }
        engage(npc, target, ranged = npc.distanceTo(target) > DRAGON_CHASE_RANGE)
        return true
    }

    /** The Echo moves and breathes by itself ([act]); the engine never aims it. */
    override fun retargetExtras(run: KbdRun, targets: List<Player>) {}

    override fun onWaveTick(run: KbdRun) {
        run.monsters.removeAll { !it.isSlotAssigned || it.hitpoints <= 0 }
        val fight = run.echo ?: return
        val boss = run.boss
        if (boss == null || run.dead || boss !== fight.boss) {
            return
        }
        act(run, fight, mapClock.cycle)
    }

    override fun onWin(run: KbdRun, inside: List<Player>) {
        run.echo?.let(::clearGround)
        run.echo = null
        super.onWin(run, inside)
    }

    override fun onRunEnded(run: KbdRun) {
        run.echo?.let(::clearGround)
        run.echo = null
    }

    // Damage on it ----------------------------------------------------------------------------

    /**
     * What a hit of [damage] landing on [npc] really does: nothing while its black dragons live;
     * the hit that takes it to half its hitpoints stops there and summons them.
     */
    fun landing(npc: Npc, damage: Int): Int {
        val run = runOf(npc) ?: return damage
        val fight = run.echo ?: return damage
        if (run.boss !== npc || run.dead || fight.boss !== npc) {
            return damage
        }
        return when (fight.phase) {
            EchoKbdPhase.Summoning -> 0
            EchoKbdPhase.Enraged -> damage
            EchoKbdPhase.Fighting -> {
                val half = npc.baseHitpointsLvl / 2
                if (npc.hitpoints - damage > half) {
                    damage
                } else {
                    summon(run, fight)
                    maxOf(0, npc.hitpoints - half)
                }
            }
        }
    }

    /**
     * At half its hitpoints: four black dragons round the lair, and it is immune until they die.
     */
    fun summon(run: KbdRun, fight: EchoKbdFight) {
        if (fight.phase != EchoKbdPhase.Fighting) {
            return
        }
        fight.phase = EchoKbdPhase.Summoning
        fight.boss.say(SUMMON_SHOUT)
        val taken = ArrayList<Pair<CoordGrid, Int>>()
        val size = npcTypes[echo_kbd_npcs.dragon].size
        for (wanted in DRAGON_SPOTS) {
            val spot = freeSpot(run, wanted, size, taken)
            taken += spot to size
            val dragon = spawn(run, echo_kbd_npcs.dragon, spot)
            dragon.spotanim(echo_kbd_spotanims.summon)
            run.monsters += dragon
        }
        for (player in instances.playersIn(run.instance)) {
            player.mes(SUMMON_MESSAGE)
        }
    }

    // The fight -------------------------------------------------------------------------------

    private fun act(run: KbdRun, fight: EchoKbdFight, now: Int) {
        val boss = fight.boss
        // The ground first, so that a breath landing now does its first tick only once.
        tickShocks(run, fight, now)
        tickVenom(run, fight, now)
        landBreaths(run, fight, now)

        if (fight.phase == EchoKbdPhase.Summoning && run.monsters.isEmpty()) {
            fight.phase = EchoKbdPhase.Enraged
            boss.say(ENRAGE_SHOUT)
            fight.attackAt = minOf(fight.attackAt, now + ATTACK_RATE_ENRAGED)
        }
        chaseNearDragons(run)

        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (inside.isEmpty()) {
            fight.target = null
            return
        }
        val target = pickTarget(fight, inside)
        fight.target = target
        boss.facePlayer(target)

        val gap = boss.distanceTo(target)
        if (gap > BREATH_RANGE) {
            approach(fight, target)
            return
        }
        if (fight.walkDest != null) {
            boss.abortRoute()
            fight.walkDest = null
        }
        if (now < fight.attackAt) {
            return
        }
        breathe(run, fight, target, pickBreath(), now)
        fight.attackAt = now + if (fight.enraged) ATTACK_RATE_ENRAGED else ATTACK_RATE
    }

    fun pickBreath(): EchoKbdBreath = EchoKbdBreath.entries[random.of(EchoKbdBreath.entries.size)]

    /** Keeps its current target while they can still be fought, otherwise the nearest player. */
    private fun pickTarget(fight: EchoKbdFight, inside: List<Player>): Player {
        val current = fight.target
        if (current != null && current in inside) {
            return current
        }
        return inside.minBy { fight.boss.distanceTo(it) }
    }

    /**
     * [breath] at [target]: the dragon breathes now and the breath lands when its projectile does,
     * on the tile [target] stands on now (the corrupting one on [target] wherever they are).
     */
    fun breathe(run: KbdRun, fight: EchoKbdFight, target: Player, breath: EchoKbdBreath, now: Int) {
        val boss = fight.boss
        boss.anim(DragonSeqs.king_breath)
        fight.lastBreath = breath
        val tile = target.coords
        val flight =
            when (breath) {
                EchoKbdBreath.Dragonfire ->
                    fly(boss, tile, echo_kbd_spotanims.fire_travel, slow = true)
                EchoKbdBreath.Shocking -> fly(boss, tile, echo_kbd_spotanims.shock_travel)
                EchoKbdBreath.Icy -> fly(boss, tile, echo_kbd_spotanims.ice_travel)
                EchoKbdBreath.Toxic -> fly(boss, tile, echo_kbd_spotanims.toxic_travel)
                EchoKbdBreath.Corrupting ->
                    maxOf(
                        1,
                        worldRepo
                            .projAnim(
                                boss,
                                target,
                                echo_kbd_spotanims.corrupt_travel,
                                echo_kbd_projanims.breath,
                            )
                            .durations
                            .serverDelay,
                    )
            }
        // The breath is settled a tick before it lands: a hit takes a tick to show.
        fight.landings += EchoKbdLanding(breath, tile, target, now + maxOf(0, flight - 1))
    }

    private fun fly(boss: Npc, tile: CoordGrid, spot: SpotanimType, slow: Boolean = false): Int {
        val proj = if (slow) echo_kbd_projanims.fireball else echo_kbd_projanims.breath
        return maxOf(1, worldRepo.projAnim(boss, tile, spot, proj).durations.serverDelay)
    }

    private fun landBreaths(run: KbdRun, fight: EchoKbdFight, now: Int) {
        if (fight.landings.isEmpty()) {
            return
        }
        val due = fight.landings.filter { now >= it.landsAt }
        fight.landings.removeAll(due.toSet())
        for (landing in due) {
            land(run, fight, landing, now)
        }
    }

    /** What a breath does where it lands. */
    fun land(run: KbdRun, fight: EchoKbdFight, landing: EchoKbdLanding, now: Int) {
        val boss = fight.boss
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        when (landing.breath) {
            EchoKbdBreath.Dragonfire -> {
                val tiles = xTiles(landing.tile, if (fight.enraged) 2 else 1).filter(::isFloor)
                for (tile in tiles) {
                    worldRepo.spotanimMap(echo_kbd_spotanims.fire_impact, tile)
                }
                val set = tiles.toSet()
                for (player in inside.filter { it.coords in set }) {
                    burn(boss, player, Breath.KingBlackDragon)
                }
                hurtDragons(run, set, DRAGON_FIRE_MIN..DRAGON_FIRE_MAX)
            }
            EchoKbdBreath.Shocking -> {
                val tiles = crossTiles(landing.tile).filter(::isFloor).toSet()
                for (player in inside.filter { it.coords in tiles }) {
                    burn(boss, player, Breath.KingBlackDragonSpecial)
                }
                val ticks = if (fight.enraged) SHOCK_TICKS_ENRAGED else SHOCK_TICKS
                fight.shocks += EchoKbdShock(tiles, now + ticks)
                // The first tick of the electricity is now.
                shock(run, tiles, inside)
            }
            EchoKbdBreath.Icy -> {
                worldRepo.spotanimMap(echo_kbd_spotanims.ice_impact, landing.tile)
                for (player in inside.filter { it.coords == landing.tile }) {
                    burn(boss, player, Breath.KingBlackDragonSpecial)
                    if (!DragonWard.isWorn(player)) {
                        player.freeze(FREEZE_TICKS)
                        player.mes(FROZEN_MESSAGE)
                    }
                }
            }
            EchoKbdBreath.Toxic -> {
                worldRepo.spotanimMap(echo_kbd_spotanims.toxic_impact, landing.tile)
                for (player in inside.filter { it.coords == landing.tile }) {
                    hurt(boss, player, random.of(0..VENOM_GLOB_MAX))
                    venom.envenom(player)
                }
                val eruptions = if (fight.enraged) 2 else 1
                repeat(eruptions) { erupt(fight, landing.tile, now) }
            }
            EchoKbdBreath.Corrupting -> {
                val player = landing.target
                if (player in inside) {
                    player.spotanim(echo_kbd_spotanims.corrupt_impact)
                    burn(boss, player, Breath.KingBlackDragon)
                    player.disablePrayers()
                    player.mes(PRAYERS_DISABLED)
                }
            }
        }
    }

    /** A breath of dragonfire landing on [player] now: their protection decides the damage. */
    private fun burn(boss: Npc, player: Player, breath: Breath) {
        val damage = dragonfire.strike(player, breath, burnt = true)
        player.queueImpactHit(boss, 1, HitType.Typeless, damage)
    }

    /** [damage] that nothing protects against, lowered only by the combat mastery. */
    private fun hurt(boss: Npc, player: Player, damage: Int) {
        val reduced = minOf(masteries.reduceDamageTaken(player, damage), player.hitpoints)
        player.queueImpactHit(boss, 1, HitType.Typeless, reduced)
    }

    /**
     * The electricity: every tick it lasts it drains whoever stands on it and burns its dragons.
     */
    private fun tickShocks(run: KbdRun, fight: EchoKbdFight, now: Int) {
        if (fight.shocks.isEmpty()) {
            return
        }
        fight.shocks.removeAll { now >= it.endsAt }
        if (fight.shocks.isEmpty()) {
            return
        }
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        for (shock in fight.shocks) {
            shock(run, shock.tiles, inside)
        }
    }

    private fun shock(run: KbdRun, tiles: Set<CoordGrid>, inside: List<Player>) {
        for (tile in tiles) {
            worldRepo.spotanimMap(echo_kbd_spotanims.shock_tile, tile)
        }
        for (player in inside.filter { it.coords in tiles }) {
            for (stat in KbdScript.DRAINED) {
                if (player.stat(stat) > 0) {
                    player.statSub(stat, SHOCK_DRAIN, 0)
                }
            }
            player.mes(SHOCK_MESSAGE)
        }
        hurtDragons(run, tiles, DRAGON_SHOCK_MIN..DRAGON_SHOCK_MAX)
    }

    /** Its black dragons that stand on any of [tiles] take a roll of [damage]. */
    private fun hurtDragons(run: KbdRun, tiles: Set<CoordGrid>, damage: IntRange) {
        if (tiles.isEmpty()) {
            return
        }
        for (dragon in run.monsters.toList()) {
            if (!dragon.isSlotAssigned || dragon.hitpoints <= 0) {
                continue
            }
            if (footprint(dragon).any { it in tiles }) {
                dragon.queueHit(1, HitType.Typeless, random.of(damage), npcHitModifier)
            }
        }
    }

    /** The venom erupts into pools on floor tiles round [centre]. */
    private fun erupt(fight: EchoKbdFight, centre: CoordGrid, now: Int) {
        val candidates = ArrayList<CoordGrid>()
        for (dz in -VENOM_REACH..VENOM_REACH) {
            for (dx in -VENOM_REACH..VENOM_REACH) {
                if (dx == 0 && dz == 0) {
                    continue
                }
                val tile = centre.translate(dx, dz)
                if (isFloor(tile) && tile !in fight.venom) {
                    candidates += tile
                }
            }
        }
        val pool = locTypes[echo_kbd_locs.venom]
        repeat(minOf(VENOM_POOLS, candidates.size)) {
            val tile = candidates.removeAt(random.of(candidates.size))
            fight.venom[tile] = now + VENOM_TICKS
            locRepo.add(tile, pool, VENOM_TICKS, LocAngle.West, LocShape.CentrepieceStraight)
        }
    }

    /** Whoever stands in a pool of venom is envenomed (the ward stops it, see `PlayerVenom`). */
    private fun tickVenom(run: KbdRun, fight: EchoKbdFight, now: Int) {
        if (fight.venom.isEmpty()) {
            return
        }
        fight.venom.entries.removeAll { now >= it.value }
        for (player in instances.playersIn(run.instance)) {
            if (player.isValidTarget() && player.coords in fight.venom) {
                venom.envenom(player)
            }
        }
    }

    /** Its black dragons start chasing, to bite, any player who comes close to them (wiki). */
    private fun chaseNearDragons(run: KbdRun) {
        val inside = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (inside.isEmpty()) {
            return
        }
        for (dragon in run.monsters) {
            if (
                !dragon.isSlotAssigned || dragon.hitpoints <= 0 || dragon.mode == NpcMode.OpPlayer2
            ) {
                continue
            }
            val near = inside.minBy { dragon.distanceTo(it) }
            if (dragon.distanceTo(near) <= DRAGON_CHASE_RANGE) {
                dragon.opPlayer2(near, interactions)
            }
        }
    }

    private fun clearGround(fight: EchoKbdFight) {
        fight.landings.clear()
        fight.shocks.clear()
        for (tile in fight.venom.keys) {
            locRepo.findExact(tile, echo_kbd_locs.venom)?.let { locRepo.del(it, Int.MAX_VALUE) }
        }
        fight.venom.clear()
    }

    /** Walks towards [target] until it is within [BREATH_RANGE] of them. */
    private fun approach(fight: EchoKbdFight, target: Player) {
        val boss = fight.boss
        val half = KbdArena.SIZE / 2
        val wanted = target.coords.translate(-half, -half)
        val dest = nearestStandable(wanted) ?: return
        if (fight.walkDest != dest || !boss.hasMovedPreviousCycle) {
            fight.walkDest = dest
            boss.walk(dest)
        }
    }

    private fun nearestStandable(wanted: CoordGrid): CoordGrid? {
        for (radius in 0..KbdArena.SIZE) {
            for (dz in -radius..radius) {
                for (dx in -radius..radius) {
                    if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dz)) != radius) {
                        continue
                    }
                    val spot = wanted.translate(dx, dz)
                    if (standable(spot)) {
                        return spot
                    }
                }
            }
        }
        return null
    }

    private fun standable(spot: CoordGrid): Boolean {
        for (z in 0 until KbdArena.SIZE) {
            for (x in 0 until KbdArena.SIZE) {
                if ((collision[spot.x + x, spot.z + z, spot.level] and WALK_BLOCKED) != 0) {
                    return false
                }
            }
        }
        return true
    }

    private fun isFloor(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and WALK_BLOCKED) == 0

    private fun footprint(npc: Npc): List<CoordGrid> {
        val tiles = ArrayList<CoordGrid>(npc.size * npc.size)
        for (dz in 0 until npc.size) for (dx in 0 until npc.size) tiles +=
            npc.coords.translate(dx, dz)
        return tiles
    }

    companion object {
        /** Wiki: attack speed 4, 3 when enraged. */
        const val ATTACK_RATE = 4
        const val ATTACK_RATE_ENRAGED = 3

        /** It breathes from this far at most (a guess: the wiki says its range is "limited"). */
        const val BREATH_RANGE = 8

        /** Ticks from its appearing to its first breath (a guess). */
        const val FIRST_ATTACK_DELAY = 4

        /** Wiki: the electricity lasts 3 ticks, 12 enraged, and drains "around 7" a tick. */
        const val SHOCK_TICKS = 3
        const val SHOCK_TICKS_ENRAGED = 12
        const val SHOCK_DRAIN = 7

        /** The icy breath freezes for this many ticks (wiki: "several seconds"; a guess). */
        const val FREEZE_TICKS = 8

        /** The toxic glob's own hit (a guess: the wiki says the ward does not stop it). */
        const val VENOM_GLOB_MAX = 15

        /** Wiki: random tiles up to 4 away, 10 in all when enraged (two eruptions). */
        const val VENOM_POOLS = 5
        const val VENOM_REACH = 4

        /** How long a pool of venom lasts (a guess). */
        const val VENOM_TICKS = 16

        /** What the dragonfire and each tick of electricity do to its black dragons (guesses). */
        const val DRAGON_FIRE_MIN = 20
        const val DRAGON_FIRE_MAX = 40
        const val DRAGON_SHOCK_MIN = 10
        const val DRAGON_SHOCK_MAX = 20

        /** A black dragon this close to a player starts chasing them to bite (a guess). */
        const val DRAGON_CHASE_RANGE = 2

        /**
         * Where its black dragons appear (south-west tiles, ordinary map coordinates): two to the
         * south and two to the north of the lair (the wiki's tips speak of both).
         */
        val DRAGON_SPOTS =
            listOf(
                CoordGrid(2259, 4685, 0),
                CoordGrid(2281, 4685, 0),
                CoordGrid(2259, 4704, 0),
                CoordGrid(2281, 4704, 0),
            )

        const val ENTER_MESSAGE =
            "The echo orb hums as you pull the lever. Something changed stirs in the lair."
        const val SUMMON_SHOUT = "Rise, my brood!"
        const val SUMMON_MESSAGE =
            "<col=ef1020>The King Black Dragon (Echo) calls its brood and becomes immune to damage!"
        const val ENRAGE_SHOUT = "Graaaah!"
        const val SHOCK_MESSAGE = "You feel weaker as the lightning courses through you."
        const val FROZEN_MESSAGE = "You have been frozen!"
        const val PRAYERS_DISABLED = "<col=ff3045>Your prayers have been disabled!</col>"

        private const val WALK_BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

        /**
         * The X of the dragonfire round [centre]: the middle and the diagonal tiles out to [reach]
         * (1: 3x3, five tiles; 2: 5x5, nine tiles).
         */
        fun xTiles(centre: CoordGrid, reach: Int): List<CoordGrid> {
            val tiles = ArrayList<CoordGrid>()
            tiles += centre
            for (d in 1..reach) {
                tiles += centre.translate(d, d)
                tiles += centre.translate(-d, d)
                tiles += centre.translate(d, -d)
                tiles += centre.translate(-d, -d)
            }
            return tiles
        }

        /** The cross of the shocking breath round [centre]: the middle and its four neighbours. */
        fun crossTiles(centre: CoordGrid): List<CoordGrid> =
            listOf(
                centre,
                centre.translate(1, 0),
                centre.translate(-1, 0),
                centre.translate(0, 1),
                centre.translate(0, -1),
            )
    }
}
