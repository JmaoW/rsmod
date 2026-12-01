package org.rsmod.content.areas.misc.isleofsouls.gauntlet

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.disablePrayers
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitType
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

/** A route tornado: where it is along [EchoHunllef.ROUTE]. */
class RouteTornado(val npc: Npc, var step: Int)

/** What the Echo adds to a [HunllefFight]. */
class EchoHunllefFight(
    /** The attack its first tornado summon comes on (the attacks count from 1). */
    var nextSummon: Int
) {
    /** Ticks since the run began (the Hunllef appears as the first player arrives). */
    var arrival: Int = 0

    /** It prays against all three styles (from 5 ticks in, until the crystal dagger's special). */
    var triple: Boolean = false

    /**
     * The dagger's special took its prayer down: every hit lands until a player's next attack,
     * whose style it then prays against. [piercedAt] is the map cycle of the special, whose own
     * hits are queued on that cycle.
     */
    var pierced: Boolean = false
    var piercedAt: Int = -1

    /** How many of the 75% / 50% / 25% marks it has passed. */
    var marksPassed: Int = 0

    /** The tornadoes walking the route, the first first. */
    val route: MutableList<RouteTornado> = ArrayList()

    /** [arrival] ticks at which another route tornado joins. */
    val routeDue: MutableList<Int> = ArrayList()

    /** Fight ticks at which a summon's tornadoes appear, and how many. */
    val summonsDue: MutableList<Pair<Int, Int>> = ArrayList()

    /** This Ranged run ended in the inversion; and whether the last Ranged run did. */
    var inverted: Boolean = false
    var lastRunInverted: Boolean = false

    /** The fight's first floor pattern is a longer one. */
    var firstPattern: Boolean = true
}

/**
 * The Corrupted Hunllef (Echo), on top of the Corrupted Hunllef's fight in [GauntletHunllef].
 * Sources: the wiki (Raging Echoes revision 14841218) and tsps's measurements of the Echo's
 * recordings (`tsps/docs/echo-corrupted-hunllef.md`): Raging Echoes captures (rev 227, 38 kills)
 * for the parts marked "Leagues V", the later league's rsprox 1158 (rev 237, 111 kills) for the
 * rest, ported with the user's agreement (2026-11-30).
 * - It appears with `hunllef_spawn` as the first player arrives; 5 ticks later it prays against all
 *   three styles and the first route tornado comes. Its first attack is 3 ticks after the barrier,
 *   the floor 7.
 * - An attack every 4 ticks, Ranged first, 4 to a style; the change of style is animated 2 ticks
 *   after a style's 4th attack and the next attack comes 5 ticks after it. Each shot is two
 *   projectiles and two hits on the tick the first lands.
 * - Hits in perfected armour (Leagues V): up to 35, or 7 against the right prayer, landing about
 *   half the time, or a quarter with the prayer (two accuracy rolls; [HIT_PERCENT]).
 * - The last Ranged attack is, 71% of the time (Leagues V), the prayer inversion: with a protection
 *   prayer on, 19-33 (Leagues V), prayers off and 25-30 prayer drained (wiki).
 * - The prayer-disabling Magic attack is the first of a Magic run after a plain Ranged run 77% of
 *   the time, never after an inversion, 12% later in a run.
 * - Its summon makes its own tornadoes (Leagues V's type), 2 / 3 / 4 by thirds, 3 ticks later; they
 *   chase a player for 20 ticks and hit 5-10, leaving prayer on. The first summon is 6-11 attacks
 *   in, then every 9-14, never a style's 4th.
 * - Route tornadoes (the normal type, Leagues V) walk an 88-tile loop round the edges and both
 *   diagonals: the first a step up the west edge, the others 44, 66 and 22 steps ahead of it, one a
 *   tick after each mark. One catching a player hits 17-26 and turns their prayers off (Leagues V).
 * - Tornadoes and orange tiles hurt a player who ended the tick before on them.
 * - The crystal dagger's special (Leagues V) takes its prayer down; every hit lands until a
 *   player's next attack, which it then prays against.
 * - At 75%, 50% and 25%, at a player's next attack: `hunllef_spawn`, the triple prayer again (even
 *   if never broken) and its next attack 6 ticks later.
 */
class EchoHunllef
@Inject
constructor(
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val collision: CollisionFlagMap,
    private val attacks: NpcAttacks,
    private val worldRepo: WorldRepository,
    private val projAnimTypes: ProjAnimTypeList,
    private val mapClock: MapClock,
) {
    /** The Echo's looks, name and combat level, for every player who sees it. */
    fun look(npc: Npc) {
        npc.customiseBody(models = EchoHunllefLook.MODELS)
        npc.overrideName(EchoHunllefLook.NAME)
        npc.overrideCombatLevel(EchoHunllefLook.COMBAT_LEVEL)
    }

    /** The death form, in the Echo's own death pose. */
    fun lookDead(npc: Npc) {
        npc.customiseBody(models = EchoHunllefLook.DEATH_MODELS)
        npc.overrideName(EchoHunllefLook.NAME)
        npc.overrideCombatLevel(EchoHunllefLook.COMBAT_LEVEL)
    }

    /** Makes the spawned Hunllef the Echo: looks, hitpoints, and its arrival. */
    fun makeEcho(npc: Npc, pick: (Int) -> Int): EchoHunllefFight {
        look(npc)
        npc.baseHitpointsLvl = EchoHunllefLook.HITPOINTS
        npc.hitpoints = EchoHunllefLook.HITPOINTS
        npc.infoProtocol.setHeadIcon(0, -1, -1)
        npc.anim(EchoHunllefSeqs.spawn)
        return EchoHunllefFight(nextSummon = between(pick, FIRST_SUMMON_MIN, FIRST_SUMMON_MAX))
    }

    // Every tick of the run ----------------------------------------------------------------------

    /**
     * One tick of the run, before and during the fight: its prayer 5 ticks in, and the route
     * tornadoes, which walk from then until it dies.
     */
    fun everyTick(run: GauntletRun, hunllef: GauntletHunllef, pick: (Int) -> Int) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        if (run.won || fight.npc.hitpoints <= 0) {
            return
        }
        echo.arrival++
        val players = hunllef.inArena(run)
        // The tornadoes step first; one added this tick starts walking the next.
        tickRoute(run, hunllef, echo, players, pick)
        if (echo.arrival == TRIPLE_PRAYER_TICK) {
            echo.triple = true
            showTriple(fight.npc)
            addRouteTornado(run, hunllef, echo)
        }
        while (echo.routeDue.isNotEmpty() && echo.routeDue.first() <= echo.arrival) {
            echo.routeDue.removeAt(0)
            addRouteTornado(run, hunllef, echo)
        }
    }

    /** One tick of the fight's own Echo parts: a summon's tornadoes appear. */
    fun tick(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        players: List<Player>,
        pick: (Int) -> Int,
    ) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        for (due in echo.summonsDue.toList()) {
            if (due.first > fight.ticks) {
                continue
            }
            echo.summonsDue.remove(due)
            hunllef.spawnTornadoes(run, fight, players, due.second, EchoHunllefNpcs.tornado, pick)
        }
    }

    private fun tickRoute(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        echo: EchoHunllefFight,
        players: List<Player>,
        pick: (Int) -> Int,
    ) {
        for (tornado in echo.route.toList()) {
            if (!tornado.npc.isSlotAssigned) {
                echo.route.remove(tornado)
                continue
            }
            // Where both stood as the last tick ended.
            for (player in players.filter { it.coords == tornado.npc.coords }) {
                caught(tornado.npc, player, pick)
            }
            tornado.step = (tornado.step + 1) % ROUTE.size
            val (x, z) = ROUTE[tornado.step]
            PathingEntityCommon.teleport(tornado.npc, collision, hunllef.arenaTile(run, x, z))
        }
    }

    private fun caught(tornado: Npc, player: Player, pick: (Int) -> Int) {
        val amount = ROUTE_DAMAGE_MIN + pick(ROUTE_DAMAGE_MAX - ROUTE_DAMAGE_MIN + 1)
        player.queueHit(tornado, 1, HitType.Typeless, amount)
        player.spotanim(gauntlet_spotanims.tornado_hit)
        if (anyProtection(player)) {
            player.disablePrayers()
            player.mes("<col=ff0000>Your prayers have been disabled!</col>")
        }
    }

    /** The first route tornado starts a step up the west edge; each later one joins it ahead. */
    private fun addRouteTornado(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        echo: EchoHunllefFight,
    ) {
        val count = echo.route.size
        if (count > ROUTE_SPACING.size) {
            return
        }
        val step =
            if (count == 0) FIRST_ROUTE_STEP
            else (echo.route.first().step + ROUTE_SPACING[count - 1]) % ROUTE.size
        val (x, z) = ROUTE[step]
        val npc = Npc(npcTypes[gauntlet_npcs.tornado], hunllef.arenaTile(run, x, z))
        npc.mode = NpcMode.None
        npcRepo.add(npc, GauntletMonsters.LIFETIME)
        echo.route += RouteTornado(npc, step)
    }

    /** Takes the route tornadoes away. */
    fun clear(fight: HunllefFight) {
        val echo = fight.echo ?: return
        for (tornado in echo.route) {
            if (tornado.npc.isSlotAssigned) {
                npcRepo.del(tornado.npc, Int.MAX_VALUE)
            }
        }
        echo.route.clear()
        echo.routeDue.clear()
        echo.summonsDue.clear()
    }

    // Its attacks --------------------------------------------------------------------------------

    /**
     * Its attack on [target] (not the stomp): a tornado summon, the inversion, the prayer-disabling
     * shot or its double shot; every fourth changes its style.
     */
    fun attack(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        fight: HunllefFight,
        target: Player,
        pick: (Int) -> Int,
    ) {
        val echo = fight.echo ?: return
        val position = fight.attacks % GauntletHunllef.ATTACKS_PER_STYLE
        val last = position == GauntletHunllef.ATTACKS_PER_STYLE - 1
        when {
            fight.attacks + 1 >= echo.nextSummon && !last -> {
                summon(fight, echo)
                echo.nextSummon =
                    fight.attacks + 1 + between(pick, SUMMON_EVERY_MIN, SUMMON_EVERY_MAX)
            }
            fight.style == HunllefStyle.Ranged && last && pick(100) < INVERSION_PERCENT -> {
                inversion(fight, target, pick)
                echo.inverted = true
            }
            fight.style == HunllefStyle.Magic &&
                pick(100) < disablePercent(echo.lastRunInverted, position) ->
                shots(run, hunllef, fight, target, disabling = true, pick)
            else -> shots(run, hunllef, fight, target, disabling = false, pick)
        }
        fight.attacks++
        if (fight.attacks % GauntletHunllef.ATTACKS_PER_STYLE == 0) {
            if (fight.style == HunllefStyle.Ranged) {
                echo.lastRunInverted = echo.inverted
            }
            echo.inverted = false
            fight.style =
                if (fight.style == HunllefStyle.Ranged) HunllefStyle.Magic else HunllefStyle.Ranged
            fight.switchAt = fight.ticks + SWITCH_ANIM_TICKS
            fight.nextAttack = fight.ticks + SWITCH_ATTACK_TICKS
        }
    }

    /** The change of style's animation, to the style it now uses. */
    fun transition(fight: HunllefFight) {
        fight.npc.anim(
            if (fight.style == HunllefStyle.Magic) EchoHunllefSeqs.to_magic
            else EchoHunllefSeqs.to_ranged
        )
    }

    private fun summon(fight: HunllefFight, echo: EchoHunllefFight) {
        fight.npc.anim(gauntlet_seqs.hunllef_special)
        val count = GauntletHunllef.TORNADOES[1][fight.phase()]
        echo.summonsDue += (fight.ticks + SUMMON_DELAY) to count
    }

    /**
     * Its double shot (or, [disabling], the single prayer-disabling shot): projectiles from its
     * tile nearest the target, the hits on the tick the first lands.
     */
    private fun shots(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        fight: HunllefFight,
        target: Player,
        disabling: Boolean,
        pick: (Int) -> Int,
    ) {
        val style = fight.style
        val magic = style == HunllefStyle.Magic
        val tier = hunllef.armourTier(target, run.mode)
        val unprayed = GauntletHunllef.CORRUPTED_HITS.unprayed[tier]
        val from = nearestTile(fight.npc, target.coords)
        val tiles = from.chebyshevDistance(target.coords)
        val count = if (disabling) 1 else 2
        val ends =
            (0 until count).map { SHOT_LANDS + SHOT_SECOND_LATER * it + SHOT_PER_TILE * tiles }
        val travel =
            when {
                disabling -> gauntlet_spotanims.hunllef_prayer_hm
                magic -> EchoHunllefSpotanims.magic
                else -> EchoHunllefSpotanims.ranged
            }
        playShotSounds(target, disabling, magic, ends.last())
        for ((i, end) in ends.withIndex()) {
            shoot(from, target, travel, SHOT_STARTS[i], end)
            when {
                disabling ->
                    target.spotanim(gauntlet_spotanims.hunllef_prayer_impact_hm, delay = end)
                magic -> target.spotanim(EchoHunllefSpotanims.magic_impact, delay = end)
            }
        }
        val attack =
            NpcAttack(
                style = if (magic) NpcAttackStyle.Magic else NpcAttackStyle.Ranged,
                anim = gauntlet_seqs.hunllef_ranged,
                maxHit = unprayed,
                alwaysHits = true,
                // The prayer and the accuracy are read when the hit lands, below.
                typeless = true,
                hitDelay = landingTicks(ends.first()),
                extraHits = count - 1,
                extraHitSpacing = 0,
            )
        var disabled = false
        val listener = NpcImpactListener { player, hit ->
            hit.damage = hitDamage(hit.damage, hunllef.protects(player, style), tier, pick)
            if (disabling && !disabled) {
                disabled = true
                player.disablePrayers()
                player.mes("<col=ff0000>Your prayers have been disabled!</col>")
            }
        }
        attacks.attack(fight.npc, target, attack, onImpact = listener)
    }

    /**
     * The prayer inversion: a player with a protection prayer on when it lands takes 19-33, loses
     * their prayers and 25-30 prayer points. Without one it does nothing.
     */
    private fun inversion(fight: HunllefFight, target: Player, pick: (Int) -> Int) {
        val from = nearestTile(fight.npc, target.coords)
        shoot(from, target, EchoHunllefSpotanims.inversion, SHOT_STARTS[0], INVERSION_LANDS)
        target.soundSynth(BossSynths.hunllef_ranged, delay = 2)
        target.soundSynth(BossSynths.hunllef_prayer_mid, delay = 6)
        target.soundSynth(BossSynths.hunllef_prayer_impact, delay = INVERSION_LANDS)
        if (anyProtection(target)) {
            target.spotanim(EchoHunllefSpotanims.inversion_impact, delay = INVERSION_LANDS)
        }
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = gauntlet_seqs.hunllef_ranged,
                minHit = INVERSION_MIN,
                maxHit = INVERSION_MAX,
                alwaysHits = true,
                typeless = true,
                hitDelay = landingTicks(INVERSION_LANDS),
            )
        val listener = NpcImpactListener { player, hit ->
            if (!anyProtection(player)) {
                hit.damage = 0
                return@NpcImpactListener
            }
            player.disablePrayers()
            player.statSub(stats.prayer, INVERSION_DRAIN_MIN + pick(INVERSION_DRAIN_SPREAD), 0)
            player.mes("<col=ff0000>Your sacred connection is painfully severed!</col>")
        }
        attacks.attack(fight.npc, target, attack, onImpact = listener)
    }

    /**
     * The launch sounds of a shot (client cycles), as captured by tsps; the impact comes at [end].
     */
    private fun playShotSounds(target: Player, disabling: Boolean, magic: Boolean, end: Int) {
        when {
            disabling -> {
                target.soundSynth(BossSynths.hunllef_magic, delay = 2)
                target.soundSynth(BossSynths.hunllef_prayer_mid, delay = 6)
                target.soundSynth(BossSynths.hunllef_prayer_impact, delay = end)
            }
            magic -> {
                target.soundSynth(BossSynths.hunllef_magic, delay = 2)
                target.soundSynth(BossSynths.hunllef_magic_mid, delay = 6)
                target.soundSynth(BossSynths.hunllef_magic, delay = 10)
                target.soundSynth(BossSynths.hunllef_magic_impact, delay = end)
            }
            else -> {
                target.soundSynth(BossSynths.hunllef_ranged, delay = 2)
                target.soundSynth(BossSynths.hunllef_ranged_mid, delay = 6)
                target.soundSynth(BossSynths.hunllef_ranged, delay = 10)
            }
        }
    }

    private fun shoot(from: CoordGrid, target: Player, spot: SpotanimType, start: Int, end: Int) {
        val proj =
            ProjAnim.fromCoordToPlayer(from, target, spot.id, projAnimTypes[projanims.magic_spell])
                .copy(
                    startTime = start,
                    endTime = end,
                    startHeight = SHOT_START_HEIGHT,
                    endHeight = SHOT_END_HEIGHT,
                    angle = SHOT_ANGLE,
                    progress = 0,
                )
        worldRepo.projAnim(proj)
    }

    // Its prayer ---------------------------------------------------------------------------------

    /**
     * A player's hit of [style] on the Echo, as the attack is made (hits are modified when they are
     * queued). A mark passed since the last one makes it pray against all three first. Returns
     * `true` if the hit must do nothing, `false` if it lands whatever it prays, `null` to let the
     * normal protection rules decide.
     */
    fun onHit(run: GauntletRun, hunllef: GauntletHunllef, style: HunllefStyle): Boolean? {
        val fight = run.hunllef ?: return null
        val echo = fight.echo ?: return null
        checkMarks(fight, echo)
        if (echo.triple) {
            fight.wrongStyleHits++
            return true
        }
        if (echo.pierced) {
            if (mapClock.cycle == echo.piercedAt) {
                // The special's own hits.
                return false
            }
            echo.pierced = false
            hunllef.protect(run, fight, style)
            return true
        }
        return null
    }

    /**
     * The 75%, 50% and 25% marks, at a player's attack after its hitpoints passed them: another
     * route tornado a tick later for each, `hunllef_spawn`, the triple prayer, and its next attack
     * 6 ticks later.
     */
    private fun checkMarks(fight: HunllefFight, echo: EchoHunllefFight) {
        var crossed = 0
        while (
            echo.marksPassed < MARKS &&
                fight.npc.hitpoints * MARKS_DIVISOR <=
                    fight.maxHitpoints * (MARKS - echo.marksPassed)
        ) {
            echo.marksPassed++
            crossed++
        }
        if (crossed == 0) {
            return
        }
        for (i in 1..crossed) {
            echo.routeDue += echo.arrival + i
        }
        echo.triple = true
        echo.pierced = false
        showTriple(fight.npc)
        fight.npc.anim(EchoHunllefSeqs.spawn)
        fight.nextAttack = fight.ticks + REPRAY_ATTACK_TICKS
    }

    /** The crystal dagger's special: lightning, and its prayer is down until the next attack. */
    fun pierce(run: GauntletRun) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        if (fight.npc.hitpoints <= 0) {
            return
        }
        echo.triple = false
        echo.pierced = true
        echo.piercedAt = mapClock.cycle
        fight.offPrayerHits = 0
        fight.npc.infoProtocol.setHeadIcon(0, -1, -1)
        fight.npc.spotanim(EchoHunllefSpotanims.severance)
    }

    private fun showTriple(npc: Npc) {
        npc.infoProtocol.setHeadIcon(0, GauntletHunllef.HEAD_ICONS_PRAYER, TRIPLE_ICON)
    }

    private fun anyProtection(player: Player): Boolean =
        player.vars[varbits.protect_from_melee] == 1 ||
            player.vars[varbits.protect_from_missiles] == 1 ||
            player.vars[varbits.protect_from_magic] == 1

    companion object {
        /** The `headicons_prayer` sprite of all three protections (melee, missiles and magic). */
        const val TRIPLE_ICON = 9

        /** The 75%, 50% and 25% marks: hitpoints * 4 <= max * (3, 2, 1). */
        const val MARKS = 3
        const val MARKS_DIVISOR = 4

        /** Its prayer and first route tornado, in ticks after the run began (recorded). */
        const val TRIPLE_PRAYER_TICK = 5

        /** After the barrier: its first attack, the first floor pattern (recorded). */
        const val FIRST_ATTACK_TICKS = 3
        const val FIRST_PATTERN_TICKS = 7

        const val ATTACK_SPEED = 4

        /** After a style's 4th attack: the change's animation, and the next attack (recorded). */
        const val SWITCH_ANIM_TICKS = 2
        const val SWITCH_ATTACK_TICKS = 5

        /** After a mark: its next attack (recorded). */
        const val REPRAY_ATTACK_TICKS = 6

        /**
         * Each hit's cap with the right prayer, by armour tier (none, basic, attuned, perfected):
         * the Corrupted Hunllef's, but 7 in perfected armour as recorded in Leagues V (decided with
         * the user, 2026-11-30). Without the prayer: [GauntletHunllef.CORRUPTED_HITS] (35 in
         * perfected, as recorded).
         */
        val PRAYED_CAPS = listOf(16, 13, 10, 7)

        /**
         * One roll's chance to land, in percent. Leagues V: with the right prayer 75-77% of hits
         * are 0 (a hit needs two rolls: 1 - 0.53² + 0.53²/8 = 75%), without about half (0.47 +
         * 0.53/36 = 48%).
         */
        const val HIT_PERCENT = 53

        /** The projectiles: launch and landing cycles, the second 5 later, 5 more a tile. */
        val SHOT_STARTS = listOf(19, 29)
        const val SHOT_LANDS = 49
        const val SHOT_SECOND_LATER = 5
        const val SHOT_PER_TILE = 5
        const val SHOT_START_HEIGHT = 53
        const val SHOT_END_HEIGHT = 31
        const val SHOT_ANGLE = 18

        /** Leagues V: 168 of 238 four-attack Ranged runs, 19-33 (80 hits). Drain: the wiki. */
        const val INVERSION_PERCENT = 71
        const val INVERSION_MIN = 19
        const val INVERSION_MAX = 33
        const val INVERSION_LANDS = 92
        const val INVERSION_DRAIN_MIN = 25
        const val INVERSION_DRAIN_SPREAD = 6

        /** The prayer-disabling shot: a Magic run's first attack, then later in the run. */
        const val DISABLE_FIRST_PERCENT = 77
        const val DISABLE_LATER_PERCENT = 12

        /** Its summon: which attack, its tornadoes' delay. */
        const val FIRST_SUMMON_MIN = 6
        const val FIRST_SUMMON_MAX = 11
        const val SUMMON_EVERY_MIN = 9
        const val SUMMON_EVERY_MAX = 14
        const val SUMMON_DELAY = 3

        /** Its own tornadoes' damage, by armour tier: the Crystalline table (5-10 perfected). */
        val SUMMONED_DAMAGE: List<Pair<Int, Int>> = GauntletHunllef.TORNADO_DAMAGE[0]

        /** A route tornado catching a player, Leagues V in perfected armour (the kit's). */
        const val ROUTE_DAMAGE_MIN = 17
        const val ROUTE_DAMAGE_MAX = 26

        /** Floor: crimson then orange ticks by third of its hitpoints; the first is longer. */
        val WARN_TICKS = listOf(7, 5, 3)
        val ORANGE_TICKS = listOf(10, 10, 6)
        const val FIRST_WARN_TICKS = 8
        const val FIRST_ORANGE_TICKS = 14

        /** The far corner of the 12 by 12 arena floor. */
        private const val EDGE = GauntletHunllef.ARENA_SIZE - 1

        /**
         * The route tornadoes' loop, as arena offsets: up the west edge, across to the south-east
         * corner, along the south edge, across to the north-east, down the east edge, across to the
         * north-west, along the north edge, and across to the south-west where it began. 88 tiles
         * (recorded).
         */
        val ROUTE: List<Pair<Int, Int>> = buildRoute()

        /** Where the first starts, and how far ahead of it each later one joins (recorded). */
        const val FIRST_ROUTE_STEP = 1
        val ROUTE_SPACING = listOf(44, 66, 22)

        private fun buildRoute(): List<Pair<Int, Int>> {
            val sw = 0 to 0
            val nw = 0 to EDGE
            val ne = EDGE to EDGE
            val se = EDGE to 0
            val legs =
                listOf(
                    sw to nw,
                    nw to se,
                    se to sw,
                    sw to ne,
                    ne to se,
                    se to nw,
                    nw to ne,
                    ne to sw,
                )
            val route = ArrayList<Pair<Int, Int>>()
            for ((from, to) in legs) {
                var (x, z) = from
                while (x != to.first || z != to.second) {
                    route += x to z
                    x += Integer.signum(to.first - x)
                    z += Integer.signum(to.second - z)
                }
            }
            return route
        }

        private fun square(size: Int, x: Int, z: Int) = GauntletHunllef.square(size, x, z)

        private fun rectangle(width: Int, height: Int, x: Int, z: Int) =
            GauntletHunllef.rectangle(width, height, x, z)

        /** The floor patterns recorded by third of its hitpoints, as arena offsets. */
        val PATTERNS: List<List<List<Pair<Int, Int>>>> =
            listOf(
                listOf(
                    square(6, 2, 2),
                    square(6, 4, 4),
                    square(6, 0, 6),
                    square(6, 6, 6),
                    square(6, 0, 0),
                    square(6, 6, 0),
                    square(6, 4, 2),
                    square(6, 2, 4),
                ),
                listOf(
                    square(6, 2, 2),
                    square(6, 2, 4),
                    square(6, 4, 2),
                    square(6, 4, 4),
                    rectangle(12, 4, 0, 8),
                    rectangle(4, 12, 8, 0),
                    rectangle(12, 4, 0, 0),
                    rectangle(4, 12, 0, 0),
                    rectangle(3, 12, 0, 0) + rectangle(3, 12, 9, 0),
                    rectangle(12, 3, 0, 0) + rectangle(12, 3, 0, 9),
                ),
                listOf(
                    square(4, 0, 0) + square(4, 8, 0) + square(4, 0, 8) + square(4, 8, 8),
                    square(4, 1, 1) + square(4, 7, 1) + square(4, 1, 7) + square(4, 7, 7),
                    square(3, 0, 0) +
                        square(3, 9, 0) +
                        square(3, 0, 9) +
                        square(3, 9, 9) +
                        square(4, 4, 4),
                    rectangle(12, 2, 0, 0) +
                        rectangle(12, 2, 0, 10) +
                        rectangle(2, 8, 0, 2) +
                        rectangle(2, 8, 10, 2),
                    square(6, 3, 3),
                ),
            )

        /** The tick a shot of [cycles] hits on: its flight's whole ticks. */
        fun landingTicks(cycles: Int): Int = maxOf(1, cycles / 30)

        /** Its tile (of its 5x5) nearest [to]: its shots leave from there. */
        fun nearestTile(npc: Npc, to: CoordGrid): CoordGrid {
            val at = npc.coords
            val size = GauntletHunllef.SIZE
            return CoordGrid(
                to.x.coerceIn(at.x, at.x + size - 1),
                to.z.coerceIn(at.z, at.z + size - 1),
                at.level,
            )
        }

        fun between(pick: (Int) -> Int, min: Int, max: Int): Int = min + pick(max - min + 1)

        /**
         * A hit's damage from [rolled] (0 up to the unprayed cap of [tier]): nothing unless it
         * lands, one roll or two against the right prayer ([against]), Leagues V's zeros; scaled to
         * [PRAYED_CAPS] against the prayer.
         */
        fun hitDamage(rolled: Int, against: Boolean, tier: Int, pick: (Int) -> Int): Int {
            val lands = pick(100) < HIT_PERCENT && (!against || pick(100) < HIT_PERCENT)
            val unprayed = GauntletHunllef.CORRUPTED_HITS.unprayed[tier]
            return when {
                !lands -> 0
                against -> rolled * (PRAYED_CAPS[tier] + 1) / (unprayed + 1)
                else -> rolled
            }
        }

        /**
         * The prayer-disabling shot's chance at [position] of a Magic run: its first attack, 77%
         * after a plain Ranged run and never after an inversion; 12% later.
         */
        fun disablePercent(lastRunInverted: Boolean, position: Int): Int =
            when {
                position != 0 -> DISABLE_LATER_PERCENT
                lastRunInverted -> 0
                else -> DISABLE_FIRST_PERCENT
            }
    }
}
