package org.rsmod.content.areas.misc.isleofsouls.hespori

import jakarta.inject.Inject
import org.rsmod.api.combat.formulas.AccuracyFormulae
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.modifier.PlayerHitModifier
import org.rsmod.api.player.hit.modifier.StandardPlayerHitModifier
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.HesporiExtraSynths
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveRun
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.content.skills.farming.Farms
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.varbit.VarBitType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/** Which of the Echo's flowers a flower is: where it stands decides how it is protected. */
enum class FlowerSide {
    /** One of the Hespori's own four buds. */
    Bud,
    North,
    South,
    East,
}

/** What an open flower of the Echo prays against (wiki). */
enum class FlowerGuard {
    None,

    /** Protect from Melee: it dies to ranged or magic. */
    Melee,

    /** Protect from Magic and Missiles: it dies to melee. */
    RangedAndMagic,
}

/** One flower round the Hespori: where it grows, its npc, and whether it is open. */
class HesporiFlower(val spot: CoordGrid, val side: FlowerSide) {
    var npc: Npc? = null
    var open = false
    var guard = FlowerGuard.None
}

/** The seed the Echo lobs at a quarter of the cave: it bursts when it lands. */
class HesporiSeed(val quarter: Int, val landsAt: Int)

/** A player rooted by the Hespori's vines (its special). */
class HesporiEntangle(val player: Player, val endsAt: Int) {
    var struggles = 0
}

/** One Hespori's fight, from the moment it rises until it dies. */
class HesporiFight(val echo: Boolean, val readyAt: Int) {
    /** How many of its flower phases have opened (see [HesporiFights.thresholds]). */
    var phase = 0
    var nextAttackAt = 0
    var nextSpecialAt = 0
    var entangle: HesporiEntangle? = null
    val seeds = ArrayList<HesporiSeed>()
}

/** One team's cave. It lives as long as someone is in it. */
class HesporiRun(instance: TeamInstance, startClock: Int) : WaveRun(instance, startClock) {
    /** Whether this cave was entered to face the Echo. */
    var echo = false

    override val waveCount: Int
        get() = 1

    var boss: Npc? = null
    var dead = false
    var fight: HesporiFight? = null
    val flowers = ArrayList<HesporiFlower>()

    /** The patch, taken away while the Hespori stands on it. */
    var hiddenPatch: LocInfo? = null

    /**
     * The player whose Hespori it is: the one who woke theirs, or who brought the orb for the Echo.
     * Its dead plant is on their patch, and they clear it for the drops; `null` until then.
     */
    var owner: Player? = null

    override fun allNpcs(): List<Npc> =
        listOfNotNull(boss?.takeIf { !dead }) + flowers.mapNotNull { it.npc }

    override fun clearNpcs() {
        super.clearNpcs()
        boss = null
        flowers.forEach { it.npc = null }
    }
}

/**
 * Runs each player's Hespori cave (OSRS Wiki, "Hespori" and its strategy page; the Echo from
 * "Hespori (Echo)" and its strategy page as they stood when Raging Echoes ended).
 *
 * The cave is a copy of the Farming Guild's, one per team. Each player in it sees their own farm's
 * Hespori patch there (the farming skill grows it the moment it is planted). Digging at a grown
 * Hespori wakes it ([wake]) for the whole team; it rises out of the patch and fights from where it
 * stands, aimed every tick from [retargetExtras], never by the engine:
 * - **Attacks**, every [ATTACK_RATE] ticks at the player: spores hitting twice (ranged, up to
 *   [RANGED_MAX] each) or a green wave (magic, up to [MAGIC_MAX]). The right protection prayer lets
 *   a quarter through ([PRAYED_PERCENT]; wiki: 8 becomes 2, 14 becomes 3).
 * - **Its special**, every [SPECIAL_INTERVAL] ticks: "Hespori entangles you in some vines!" The
 *   player is rooted for [ENTANGLE_TICKS] ticks, then takes [ENTANGLE_MIN]+ damage, unless they
 *   break free by clicking to move or to attack: five times "You feel the vines loosen slightly",
 *   and the sixth frees them.
 * - **Its flowers**: the four buds open at the start, at 66% and at 33% of its hitpoints. While any
 *   is open it takes no damage (a hit that would carry it past the next mark stops there and opens
 *   them). Each dies in one hit, and closes again.
 * - When it dies its owner's patch shows the dead plant, which they clear with a spade for the
 *   12,600 Farming experience and the drops ([HesporiRewards]). Every teammate who was in the cave
 *   with them gets the kill count and a roll of their own at once ([helpersOf]).
 *
 * **The Echo** (chosen at the entrance with the Kourend echo orb when the team has no cave going;
 * it needs no seed, empties the orb carrier's patch, and comes up a few ticks after they arrive;
 * teammates who follow join it without an orb) has 900 hitpoints and 14 flowers:
 * - its spores hit like the normal one's; its magic is a large projectile of up to [ECHO_MAGIC_MAX]
 *   that the right prayer stops completely if it is on as it lands;
 * - with its spores it sometimes ([SEED_CHANCE]) lobs a slow seed at the quarter of the cave the
 *   player stands in, which bursts for [SEED_MIN]-[SEED_MAX] damage on whoever is in that quarter
 *   as it lands;
 * - its flowers open at 75%, 50% and 25%. At 75% and 25% all of them: the north and south ones pray
 *   against magic and missiles (they die to melee), the east ones against melee. At 50% the east
 *   ones and 4 to 6 of the others, all praying against melee. A flower dies to one hit of a style
 *   it does not pray against, and can be attacked again at once (no attack delay);
 * - it does not cast its magic while flowers are open, and it has no entangle (the Raging Echoes
 *   pages do not mention one).
 */
class HesporiFights
@Inject
constructor(
    instances: TeamInstances,
    npcRepo: NpcRepository,
    npcTypes: NpcTypeList,
    interactions: AiPlayerInteractions,
    collision: CollisionFlagMap,
    mapClock: MapClock,
    private val players: PlayerList,
    private val farms: Farms,
    private val locRepo: LocRepository,
    private val worldRepo: WorldRepository,
    private val accuracy: AccuracyFormulae,
    private val masteries: CombatMasteryEffects,
    private val random: GameRandom,
) : WaveDirector<HesporiRun>(instances, npcRepo, npcTypes, interactions, collision, mapClock) {
    private var type: TeamInstanceType? = null

    override val instanceType: TeamInstanceType
        get() = checkNotNull(type) { "The Hespori cave has not been registered." }

    /** Registers the cave with [instances]; [exit] is in front of the farm's entrance. */
    fun register(exit: CoordGrid) {
        val type = HesporiInstance.type(exit)
        this.type = type
        instances.register(type)
    }

    /** Whether the cave about to be made is for the Echo (see [enterCave]). */
    private var entering = false

    /**
     * Puts [player] into their team's cave. A new cave is for the Echo if [echo]; a player joining
     * a cave takes whatever it is.
     */
    fun enterCave(player: Player, echo: Boolean) =
        try {
            entering = echo
            enter(player)
        } finally {
            entering = false
        }

    override fun createRun(instance: TeamInstance): HesporiRun {
        val run = HesporiRun(instance, mapClock.cycle)
        run.echo = entering
        // The normal Hespori waits for its player to dig at it; the Echo rises by itself.
        run.nextWaveAt = if (run.echo) mapClock.cycle + ECHO_RISE_DELAY else Int.MAX_VALUE
        return run
    }

    override fun waveMessage(run: HesporiRun): String? = null

    override fun startPlayer(player: Player) {
        player.softTimer(hespori_timers.tick, 1)
        val run = runOf(player) ?: return
        if (run.flowers.isEmpty()) {
            plantFlowers(run)
        }
        if (run.echo && run.owner == null) {
            // The one who brought the orb: the Echo grows from their emptied patch, and a seed in
            // it is lost (wiki).
            run.owner = player
            farms.resetHespori(player)
            VarPlayerIntMapSetter.set(player, hespori_varps.echo_dead, 0)
            hidePatch(run)
            player.mes(ECHO_ENTER_MESSAGE)
        } else if (run.echo) {
            player.mes(ECHO_JOIN_MESSAGE)
        }
    }

    /** The flowers of [run]'s cave, shut until the fight opens them. */
    private fun plantFlowers(run: HesporiRun) {
        val spots =
            if (run.echo) {
                HesporiCave.echoNorth.map { HesporiFlower(it, FlowerSide.North) } +
                    HesporiCave.echoSouth.map { HesporiFlower(it, FlowerSide.South) } +
                    HesporiCave.echoEast.map { HesporiFlower(it, FlowerSide.East) }
            } else {
                HesporiCave.flowers.map { HesporiFlower(it, FlowerSide.Bud) }
            }
        val closed = if (run.echo) hespori_npcs.echo_flower_closed else hespori_npcs.flower_closed
        for (flower in spots) {
            flower.npc = spawn(run, closed, flower.spot)
            run.flowers += flower
        }
    }

    // Waking and dying ---------------------------------------------------------------------------

    /**
     * [player] dug at their grown Hespori: it wakes, if they are in their team's cave and nothing
     * is up. It is theirs: its dead plant will be on their patch.
     */
    fun wake(player: Player): Boolean {
        val run = runOf(player) ?: return false
        if (run.echo || (run.boss != null && !run.dead)) {
            return false
        }
        run.owner = player
        run.nextWaveAt = mapClock.cycle
        run.state = WaveState.WaitingForNextWave
        return true
    }

    override fun spawnWave(run: HesporiRun, inside: List<Player>) {
        hidePatch(run)
        run.dead = false
        val type = if (run.echo) hespori_npcs.echo_boss else hespori_npcs.boss
        val boss = spawn(run, type, HesporiCave.patch)
        boss.anim(hespori_seqs.spawn)
        run.boss = boss
        val fight = HesporiFight(run.echo, mapClock.cycle + RISE_TICKS)
        fight.nextAttackAt = fight.readyAt
        fight.nextSpecialAt = fight.readyAt + SPECIAL_INTERVAL
        run.fight = fight
        inside.forEach { it.mes(if (run.echo) ECHO_RISE_MESSAGE else RISE_MESSAGE) }
    }

    /** Takes the patch away while the Hespori stands on it (the copy is the player's own). */
    private fun hidePatch(run: HesporiRun) {
        if (run.hiddenPatch != null) {
            return
        }
        val coords = run.instance.region.normal[HesporiCave.patch]
        val loc = locRepo.findExact(coords, FarmingLocs.hespori) ?: return
        if (locRepo.del(loc, Int.MAX_VALUE)) {
            run.hiddenPatch = loc
        }
    }

    /** Puts the patch back, drawn from the player's own farming state. */
    fun showPatch(run: HesporiRun) {
        val loc = run.hiddenPatch ?: return
        run.hiddenPatch = null
        locRepo.add(loc, Int.MAX_VALUE)
    }

    override fun engage(run: HesporiRun, npc: Npc, target: Player): Boolean = false

    override fun onWin(run: HesporiRun, inside: List<Player>) {}

    override fun onRunEnded(run: HesporiRun) {
        run.fight?.entangle?.let { free(it.player) }
        run.fight = null
    }

    /**
     * The Hespori [npc] has died (called by its death script before the death animation). Its
     * player's patch now holds the dead plant. Returns the player who killed it, if it was a cave's
     * Hespori.
     */
    fun bossDied(npc: Npc): Player? {
        val run = runOf(npc) ?: return null
        if (run.boss !== npc || run.dead) {
            return null
        }
        run.dead = true
        run.fight?.entangle?.let { free(it.player) }
        run.fight = null
        closeAll(run)
        // It can be woken again only once a new seed has grown.
        run.state = WaveState.WaitingForNextWave
        run.nextWaveAt = Int.MAX_VALUE
        val player = run.owner ?: return null
        farms.defeatHespori(player)
        VarPlayerIntMapSetter.set(player, hespori_varps.echo_dead, if (run.echo) 1 else 0)
        if (run.echo) {
            // A second Echo needs the player to come in again with the orb.
            run.echo = false
        }
        return player
    }

    /** After the death animation: the dead Hespori is the patch's picture again. */
    fun afterDeath(npc: Npc) {
        val run = runOf(npc) ?: return
        if (run.boss === npc) {
            run.boss = null
        }
        showPatch(run)
    }

    // The fight ----------------------------------------------------------------------------------

    override fun retargetExtras(run: HesporiRun, targets: List<Player>) {
        val boss = run.boss?.takeIf { !run.dead && it.isSlotAssigned && it.hitpoints > 0 } ?: return
        val fight = run.fight ?: return
        val now = mapClock.cycle
        val target = targets.minBy { it.distanceTo(boss) }
        boss.facePlayer(target)
        if (now < fight.readyAt) {
            return
        }
        if (fight.phase == 0 && thresholds(fight.echo).first() == FULL) {
            openPhase(run, fight)
        }
        landSeeds(run, boss, fight, now)
        tickEntangle(boss, fight, now)
        if (now >= fight.nextAttackAt) {
            attack(run, boss, fight, target, now)
        }
    }

    private fun attack(run: HesporiRun, boss: Npc, fight: HesporiFight, target: Player, now: Int) {
        fight.nextAttackAt = now + ATTACK_RATE
        if (!fight.echo && fight.entangle == null && now >= fight.nextSpecialAt) {
            fight.nextSpecialAt = now + SPECIAL_INTERVAL
            entangle(boss, fight, target, now)
            return
        }
        val magic = !(fight.echo && anyOpen(run)) && random.of(2) == 0
        if (magic) {
            castWave(boss, fight, target)
        } else {
            throwSpores(boss, fight, target)
            if (fight.echo && random.of(SEED_CHANCE) == 0) {
                lobSeed(run, boss, fight, target, now)
            }
        }
    }

    /** Two spores, the second landing a tick after the first. */
    private fun throwSpores(boss: Npc, fight: HesporiFight, target: Player) {
        boss.anim(hespori_seqs.attack_ranged)
        val travel =
            if (fight.echo) hespori_spotanims.echo_range_travel else hespori_spotanims.range_travel
        val flight = worldRepo.projAnim(boss, target, travel, projanims.magic_spell)
        val delay = maxOf(1, flight.durations.serverDelay)
        for (extra in 0 until 2) {
            val damage =
                if (accuracy.rollRangedAccuracy(boss, target, random)) roll(RANGED_MAX) else 0
            target.queueImpactHit(
                boss,
                delay + extra,
                HitType.Ranged,
                damage,
                modifier = prayedModifier(varbits.protect_from_missiles, prayed(damage)),
            )
        }
    }

    /** The green wave (or the Echo's large projectile): its prayer counts as it lands. */
    private fun castWave(boss: Npc, fight: HesporiFight, target: Player) {
        boss.anim(hespori_seqs.attack_ranged)
        val travel =
            if (fight.echo) hespori_spotanims.echo_magic_travel else hespori_spotanims.magic_travel
        val impact =
            if (fight.echo) hespori_spotanims.echo_magic_impact else hespori_spotanims.magic_impact
        val flight = worldRepo.projAnim(boss, target, travel, projanims.magic_spell)
        val delay = maxOf(1, flight.durations.serverDelay)
        target.soundSynth(HesporiExtraSynths.wave, delay = flight.durations.clientDelay)
        val max = if (fight.echo) ECHO_MAGIC_MAX else MAGIC_MAX
        val damage = if (accuracy.rollMagicAccuracy(boss, target, random)) roll(max) else 0
        // The Echo's magic is stopped completely by the prayer; the normal one lets a quarter in.
        val prayed = if (fight.echo) null else prayed(damage)
        target.queueImpactHit(
            boss,
            delay,
            HitType.Magic,
            damage,
            modifier = prayedModifier(varbits.protect_from_magic, prayed),
        )
        target.spotanim(impact, delay = flight.durations.clientDelay, height = 0)
    }

    private fun roll(max: Int): Int = random.of(0..max)

    /** What a prayed-against hit of [damage] still does (wiki: 8 becomes 2, 14 becomes 3). */
    private fun prayed(damage: Int): Int = damage * PRAYED_PERCENT / 100

    /**
     * The standard hit rules, except that the right protection prayer ([prayer], on as the hit
     * lands) lets [prayedDamage] through rather than nothing (`null`: nothing). The fourth combat
     * mastery passive lowers what is left.
     */
    private fun prayedModifier(prayer: VarBitType, prayedDamage: Int?) =
        PlayerHitModifier { target ->
            val prayed = target.vars[prayer] == 1
            with(StandardPlayerHitModifier) { modify(target) }
            if (prayed && prayedDamage != null) {
                damage = minOf(prayedDamage, target.hitpoints)
            }
            damage = masteries.reduceDamageTaken(target, damage)
        }

    // The entangle -------------------------------------------------------------------------------

    private fun entangle(boss: Npc, fight: HesporiFight, target: Player, now: Int) {
        boss.anim(hespori_seqs.attack_special)
        worldRepo.projAnim(boss, target, hespori_spotanims.vine_travel, projanims.magic_spell)
        target.spotanim(hespori_spotanims.vine_impact)
        target.soundSynth(HesporiExtraSynths.vines_throw)
        target.soundSynth(HesporiExtraSynths.vines_land, delay = 30)
        target.mes("<col=ef1020>$ENTANGLE_MESSAGE</col>")
        target.abortRoute()
        target.clearInteraction()
        target.freeze(ENTANGLE_TICKS + 1)
        fight.entangle = HesporiEntangle(target, now + ENTANGLE_TICKS)
    }

    /**
     * Each tick of the vines: a click to move or to attack loosens them (it does nothing else), and
     * the sixth breaks them. When they run out the player takes the damage.
     */
    private fun tickEntangle(boss: Npc, fight: HesporiFight, now: Int) {
        val vines = fight.entangle ?: return
        val player = vines.player
        if (!player.isValidTarget()) {
            free(player)
            fight.entangle = null
            return
        }
        if (struggled(player)) {
            player.abortRoute()
            player.clearInteraction()
            vines.struggles++
            if (vines.struggles > LOOSEN_MESSAGES) {
                free(player)
                fight.entangle = null
                player.mes(FREED_MESSAGE)
                return
            }
            player.mes(LOOSEN_MESSAGE)
            player.soundSynth(HesporiExtraSynths.vines_loosen)
        }
        if (now >= vines.endsAt) {
            free(player)
            fight.entangle = null
            val damage = ENTANGLE_MIN + random.of(0..ENTANGLE_EXTRA)
            player.queueHit(boss, 1, HitType.Typeless, damage)
        }
    }

    /** Whether [player] tried to move or to attack since the vines last held them. */
    private fun struggled(player: Player): Boolean =
        player.routeRequest != null ||
            player.routeDestination.isNotEmpty() ||
            player.interaction != null

    private fun free(player: Player) {
        player.frozenUntil = Int.MIN_VALUE
    }

    // The Echo's seeds ---------------------------------------------------------------------------

    private fun lobSeed(run: HesporiRun, boss: Npc, fight: HesporiFight, target: Player, now: Int) {
        val quarter = quarterOf(run.instance.region.normal[HesporiCave.middle], target.coords)
        val flight =
            worldRepo.projAnim(
                boss,
                target.coords,
                hespori_spotanims.echo_vine_travel,
                HesporiProjAnims.seed,
            )
        fight.seeds += HesporiSeed(quarter, now + maxOf(1, flight.durations.serverDelay))
    }

    private fun landSeeds(run: HesporiRun, boss: Npc, fight: HesporiFight, now: Int) {
        if (fight.seeds.isEmpty()) {
            return
        }
        val landed = fight.seeds.filter { now >= it.landsAt }
        fight.seeds.removeAll(landed.toSet())
        val middle = run.instance.region.normal[HesporiCave.middle]
        for (seed in landed) {
            for (tile in burstTiles(middle, seed.quarter)) {
                worldRepo.spotanimMap(hespori_spotanims.echo_vine_impact, tile)
            }
            for (player in instances.playersIn(run.instance)) {
                if (player.isValidTarget() && quarterOf(middle, player.coords) == seed.quarter) {
                    val damage = SEED_MIN + random.of(0..(SEED_MAX - SEED_MIN))
                    player.queueHit(boss, 1, HitType.Typeless, damage)
                }
            }
        }
    }

    // Flowers ------------------------------------------------------------------------------------

    private fun anyOpen(run: HesporiRun): Boolean = run.flowers.any { it.open }

    /** Opens the flowers of [fight]'s next phase. */
    private fun openPhase(run: HesporiRun, fight: HesporiFight) {
        val phase = fight.phase
        fight.phase++
        if (!fight.echo) {
            run.flowers.forEach { open(run, it, FlowerGuard.None) }
            return
        }
        // The Echo's phases are 75% (0), 50% (1) and 25% (2).
        if (phase == 1) {
            val others = shuffled(run.flowers.filter { it.side != FlowerSide.East })
            val count = ECHO_HALF_MIN + random.of(0..(ECHO_HALF_MAX - ECHO_HALF_MIN))
            val chosen = others.take(count) + run.flowers.filter { it.side == FlowerSide.East }
            chosen.forEach { open(run, it, FlowerGuard.Melee) }
        } else {
            for (flower in run.flowers) {
                val guard =
                    if (flower.side == FlowerSide.East) FlowerGuard.Melee
                    else FlowerGuard.RangedAndMagic
                open(run, flower, guard)
            }
        }
    }

    private fun <T> shuffled(list: List<T>): List<T> {
        val out = list.toMutableList()
        for (i in out.indices.reversed()) {
            val j = random.of(i + 1)
            val swap = out[i]
            out[i] = out[j]
            out[j] = swap
        }
        return out
    }

    private fun open(run: HesporiRun, flower: HesporiFlower, guard: FlowerGuard) {
        val npc = flower.npc ?: return
        val type = if (run.echo) hespori_npcs.echo_flower_open else hespori_npcs.flower_open
        flower.open = true
        flower.guard = guard
        npc.transmog(npcTypes[type], Int.MAX_VALUE)
        npc.hitpoints = npc.baseHitpointsLvl
        npc.anim(hespori_seqs.flower_open)
        showGuard(npc, guard)
    }

    private fun close(flower: HesporiFlower) {
        val npc = flower.npc ?: return
        flower.open = false
        flower.guard = FlowerGuard.None
        npc.resetTransmog()
        npc.hitpoints = npc.baseHitpointsLvl
        npc.anim(hespori_seqs.flower_close)
        showGuard(npc, FlowerGuard.None)
    }

    private fun closeAll(run: HesporiRun) {
        run.flowers.filter { it.open }.forEach(::close)
    }

    private fun showGuard(npc: Npc, guard: FlowerGuard) {
        when (guard) {
            FlowerGuard.None -> npc.infoProtocol.setHeadIcon(0, -1, -1)
            FlowerGuard.Melee -> npc.infoProtocol.setHeadIcon(0, HEAD_ICONS_PRAYER, ICON_MELEE)
            FlowerGuard.RangedAndMagic ->
                npc.infoProtocol.setHeadIcon(0, HEAD_ICONS_PRAYER, ICON_RANGED_MAGIC)
        }
    }

    /** The flower whose npc is [npc], and its run. */
    private fun flowerOf(npc: Npc): Pair<HesporiRun, HesporiFlower>? {
        val run = runOf(npc) ?: return null
        val flower = run.flowers.firstOrNull { it.npc === npc } ?: return null
        return run to flower
    }

    /** A flower's hitpoints ran out (its death queue): it closes, and lives on. */
    fun flowerKilled(npc: Npc) {
        val (run, flower) = flowerOf(npc) ?: return
        if (flower.open) {
            close(flower)
        }
        npc.hitpoints = npc.baseHitpointsLvl
        if (!anyOpen(run)) {
            run.boss?.let { it.infoProtocol.setHeadIcon(0, -1, -1) }
        }
    }

    // Hits on the Hespori and its flowers --------------------------------------------------------

    /**
     * A hit from [source] on [npc] is being worked out. On a flower: nothing unless it is open, and
     * on the Echo's only in a style it does not pray against; then it dies to the one hit, and its
     * attacker may strike again at once (the Echo's). On the Hespori: nothing while a flower is
     * open.
     */
    fun hitting(npc: Npc, hit: HitBuilder, source: Player?) {
        val asFlower = flowerOf(npc)
        if (asFlower != null) {
            val (run, flower) = asFlower
            if (!flower.open || !hurts(flower.guard, hit.type)) {
                hit.damage = 0
                return
            }
            hit.damage = maxOf(npc.hitpoints, 1)
            if (run.echo && source != null) {
                source.actionDelay = mapClock.cycle
            }
            return
        }
        if (!isBoss(npc)) {
            return
        }
        val run = runOf(npc) ?: return
        if (anyOpen(run)) {
            hit.damage = 0
        }
    }

    /**
     * A hit is landing on [npc] with [damage]: returns what it does. A Hespori with an open flower
     * takes nothing, and one about to pass its next mark stops at it and opens its flowers.
     */
    fun landing(npc: Npc, damage: Int): Int {
        val asFlower = flowerOf(npc)
        if (asFlower != null) {
            return if (asFlower.second.open) damage else 0
        }
        if (!isBoss(npc)) {
            return damage
        }
        val run = runOf(npc) ?: return damage
        val fight = run.fight ?: return damage
        if (anyOpen(run)) {
            return 0
        }
        val marks = thresholds(fight.echo)
        if (fight.phase >= marks.size) {
            return damage
        }
        val floor = (npc.baseHitpointsLvl * marks[fight.phase] + 99) / 100
        val room = npc.hitpoints - floor
        if (damage < room) {
            return damage
        }
        openPhase(run, fight)
        return maxOf(0, room)
    }

    private fun isBoss(npc: Npc): Boolean =
        npc.type.id == hespori_npcs.boss.id || npc.type.id == hespori_npcs.echo_boss.id

    /** Whether the player whose cave holds [npc] is [player]. */
    fun ownsCave(npc: Npc, player: Player): Boolean = runOf(npc)?.owner === player

    /**
     * Everyone in the cave of the Hespori [npc] but its owner: the teammates who helped, who get
     * the kill count and a roll of their own as it dies (call before it is removed).
     */
    fun helpersOf(npc: Npc): List<Player> {
        val run = runOf(npc) ?: return emptyList()
        return instances.playersIn(run.instance).filter { it !== run.owner }
    }

    /** The player who gets [npc]'s kill. */
    /**
     * Who the kill of the Hespori [npc] is credited to: its owner, who gets its drops, else the
     * player who did the most damage.
     */
    fun heroOf(npc: Npc): Player? = runOf(npc)?.owner ?: npc.findHero(players)

    /** The npc type of a cave's Hespori (for the drop roll when it is cleared). */
    fun bossType(echo: Boolean): NpcType = if (echo) hespori_npcs.echo_boss else hespori_npcs.boss

    companion object {
        /** The wiki's attack speed. */
        const val ATTACK_RATE = 6

        /** The wiki's max hits. */
        const val RANGED_MAX = 8
        const val MAGIC_MAX = 14
        const val ECHO_MAGIC_MAX = 52

        /** What a protection prayer lets through, in percent (wiki: 8 to 2, 14 to 3). */
        const val PRAYED_PERCENT = 25

        /** Each flower has 10 hitpoints (wiki), but dies in one hit. */
        const val FLOWER_HITPOINTS = 10

        /** Ticks from rising (its spawn animation) to its first attack. A guess. */
        const val RISE_TICKS = 4

        /** Ticks from entering the cave to the Echo rising. A guess. */
        const val ECHO_RISE_DELAY = 6

        /**
         * The entangle: every 50 ticks (the strategy page: "if the fight lasts longer than 30-40
         * seconds"), rooting for 10 ticks (wiki), then 40+ damage ("40+"; the spread is a guess).
         */
        const val SPECIAL_INTERVAL = 50
        const val ENTANGLE_TICKS = 10
        const val ENTANGLE_MIN = 40
        const val ENTANGLE_EXTRA = 8
        const val LOOSEN_MESSAGES = 5

        /** The Echo's seed: how often it comes with the spores and what it does. Guesses. */
        const val SEED_CHANCE = 3
        const val SEED_MIN = 30
        const val SEED_MAX = 38

        /** How many north and south flowers open at the Echo's 50% (wiki: 4 to 6). */
        const val ECHO_HALF_MIN = 4
        const val ECHO_HALF_MAX = 6

        /** The prayer head icons: protect from melee, and (a guess) magic and missiles. */
        const val HEAD_ICONS_PRAYER = 440
        const val ICON_MELEE = 0
        const val ICON_RANGED_MAGIC = 6

        private const val FULL = 100

        /** The marks (in percent of its hitpoints) at which its flowers open. */
        fun thresholds(echo: Boolean): List<Int> =
            if (echo) listOf(75, 50, 25) else listOf(FULL, 66, 33)

        /** Whether a hit of [type] hurts a flower praying against [guard]. */
        fun hurts(guard: FlowerGuard, type: HitType): Boolean =
            when (guard) {
                FlowerGuard.None -> true
                FlowerGuard.Melee -> type != HitType.Melee
                FlowerGuard.RangedAndMagic -> type != HitType.Ranged && type != HitType.Magic
            }

        /** The quarter of the cave [tile] is in round its [middle]: 0 SW, 1 SE, 2 NW, 3 NE. */
        fun quarterOf(middle: CoordGrid, tile: CoordGrid): Int =
            (if (tile.x >= middle.x) 1 else 0) + (if (tile.z >= middle.z) 2 else 0)

        /** Where a seed's burst shows in [quarter]: a spread of tiles across it. */
        fun burstTiles(middle: CoordGrid, quarter: Int): List<CoordGrid> {
            val sx = if (quarter % 2 == 1) 1 else -1
            val sz = if (quarter >= 2) 1 else -1
            return listOf(2 to 2, 4 to 2, 2 to 4, 4 to 4, 6 to 3, 3 to 6, 6 to 6).map { (dx, dz) ->
                middle.translate(sx * dx, sz * dz)
            }
        }

        const val RISE_MESSAGE = "The Hespori awakens!"
        const val ECHO_ENTER_MESSAGE =
            "The echo orb hums as you enter. Something stirs beneath the empty patch."
        const val ECHO_JOIN_MESSAGE =
            "Your team is facing the Echo here. Something stirs beneath the empty patch."
        const val ECHO_RISE_MESSAGE = "The Hespori (Echo) bursts out of the ground!"
        const val ENTANGLE_MESSAGE = "Hespori entangles you in some vines!"
        const val LOOSEN_MESSAGE = "You feel the vines loosen slightly as you try to move."
        const val FREED_MESSAGE = "You break free of the vines."
    }
}
