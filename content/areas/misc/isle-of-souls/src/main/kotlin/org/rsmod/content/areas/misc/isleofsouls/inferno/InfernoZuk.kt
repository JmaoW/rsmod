package org.rsmod.content.areas.misc.isleofsouls.inferno

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.hitmarks
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.player.cinematic.Cinematic
import org.rsmod.api.player.cinematic.MinimapState
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveDirector
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.map.Direction
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.collision.CollisionStrategy

/** A volley of lava balls that lands on [tiles] at [hitAt] and hurts whoever stands there. */
class LavaStrike(val hitAt: Int, val tiles: Set<CoordGrid>, val damage: Int)

/** Something of the fight that happens at cycle [at]: a shot landing, a heal arriving. */
class ZukEvent(val at: Int, val action: () -> Unit)

/**
 * The state of the TzKal-Zuk fight of one run. All the coordinates are real ones inside the run's
 * instance. The Ancestral Glyph slides along the row [shieldZ] between [shieldMinX] and
 * [shieldMaxX] (the south-west tile of its 3x3 footprint); a player is covered while they stand in
 * the northmost three rows of the arena ([coverTopZ] downwards) within two tiles of its middle.
 */
class ZukFight(
    val zuk: Npc,
    val glyph: Npc,
    val shieldMinX: Int,
    val shieldMaxX: Int,
    val shieldZ: Int,
    val coverTopZ: Int,
    startedAt: Int,
    firstDirection: Int,
) {
    /** `1` while the glyph heads east, `-1` west. The first way is picked at random. */
    var shieldDirection = firstDirection

    /** The x the glyph was last sent walking to, or `null` while it rests at an end. */
    var shieldWalkingTo: Int? = null

    /** Where the glyph was last tick and for how many ticks it has not moved while walking. */
    var shieldLastX = Int.MIN_VALUE
    var shieldStill = 0

    /** How many times in a row walking was tried again because the glyph did not move. */
    var shieldStalls = 0

    /** The prison walls that are cracking and still to turn to rubble. */
    var crumbles: List<Crumble> = emptyList()

    /** The opening ends here: the players may move again and Zuk's health bar comes up. */
    val introEndsAt = startedAt + InfernoZuk.INTRO_TICKS
    var introOver = false

    /** The glyph floats onto its row at once and starts its sweep when the opening is over. */
    var shieldMoveAt = introEndsAt
    var nextAttackAt = introEndsAt + InfernoZuk.FIRST_ATTACK_DELAY

    /** When the next Jal-Xil and Jal-Zek set arrives (frozen while [timerPaused]). */
    var nextSetAt = InfernoZuk.NEVER

    /**
     * The first set waits for the glyph to do one full rotation: it comes when the glyph reaches
     * the end it touched first for the second time (the third end it touches), see [shieldEnds].
     */
    var firstSetPending = true

    /** How many ends of its path the glyph has reached so far. */
    var shieldEnds = 0
    var timerPaused = false

    /** Ticks left on the set timer while it is paused, with the one-off extra already added. */
    var pausedRemaining = 0
    var interludeStarted = false
    var jadSpawned = false
    var enraged = false
    var shieldGone = false

    /** The Jal-Xil and Jal-Zek of the last set: no new set comes while one of them lives. */
    var lastSet: List<Npc> = emptyList()

    /** The four Jal-MejJak healers of the enrage. */
    val healers = ArrayList<Npc>()
    val lava = ArrayList<LavaStrike>()
    val events = ArrayList<ZukEvent>()
}

/**
 * The TzKal-Zuk fight, the Inferno's last wave. Zuk stands in the north wall and fires at every
 * player, and a glyph slides back and forth in front of the players: a player behind it is not hit.
 * Sets of monsters arrive on a timer and attack the glyph until a player draws them off. Zuk fights
 * in phases: his own Jad at 480 health, healers and a faster attack below 240.
 *
 * The opening follows tsps (`Zuk.Inferno.js`): the players are put in front of him and held still
 * for [INTRO_TICKS] with the minimap hidden while TzHaar-Ket-Keh speaks and the prison breaks; then
 * Zuk's health bar comes up and the glyph starts its sweep, and Zuk first fires
 * [FIRST_ATTACK_DELAY] ticks later.
 *
 * It is driven by [Inferno]: [start] when the last wave begins, [tick] every tick after.
 */
class InfernoZuk
@Inject
constructor(
    private val instances: TeamInstances,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val collision: CollisionFlagMap,
    private val random: GameRandom,
    private val mapClock: MapClock,
    private val worldRepo: WorldRepository,
    private val attacks: NpcAttacks,
    private val prison: InfernoPrison,
    private val eventBus: EventBus,
) {
    /**
     * Tells [player], who has just come into [run], whether the prison roof is still on (it comes
     * off when Zuk breaks out), and shows them Zuk's health bar if the fight is under way.
     */
    fun showTo(player: Player, run: InfernoRun) {
        prison.showTo(player, run)
        val fight = run.zukFight ?: return
        if (fight.introOver) {
            openHud(player, fight)
        }
    }

    /** Takes Zuk's health bar off [player] and gives them their minimap back. */
    fun hideHud(player: Player) {
        player.ifCloseOverlay(inferno_interfaces.zuk_hud, eventBus)
        Cinematic.setMinimapState(player, MinimapState.Normal)
    }

    /** Whether [player] stands behind the glyph, where Zuk cannot hit them. */
    fun isCovered(fight: ZukFight, player: Player): Boolean {
        if (fight.shieldGone) {
            return false
        }
        val middle = fight.glyph.coords.x + GLYPH_SIZE / 2
        val z = player.coords.z
        return abs(player.coords.x - middle) <= COVER_REACH &&
            z in fight.coverTopZ - COVER_DEPTH + 1..fight.coverTopZ
    }

    /** Brings Zuk and the glyph out and puts the players in front of them. */
    fun start(inferno: Inferno, run: InfernoRun, inside: List<Player>) {
        val region = run.instance.region
        val now = mapClock.cycle
        for ((index, player) in inside.withIndex()) {
            val dest = CoordGrid(InfernoArena.zukStart.x + 2 * index, InfernoArena.zukStart.z, 0)
            PathingEntityCommon.telejump(player, collision, region.normal[dest])
            player.mes("A great power is starting to shake the cavern...")
            Cinematic.setMinimapState(player, MinimapState.MinimapHidden)
            // TzHaar-Ket-Keh's line, which holds them still for the opening.
            player.strongQueue(inferno_queues.zuk_intro, 1)
        }

        val west = region.normal[InfernoArena.glyphWest]
        val zuk = Npc(npcTypes[inferno_npcs.zuk], region.normal[InfernoArena.zukSouthWest])
        zuk.mode = NpcMode.None
        // He appears facing south and never turns (his type cannot rotate, so this is what he
        // keeps). The direction has to be set before he is added: that is when the client is told.
        zuk.respawnDir = Direction.South
        npcRepo.add(zuk, WaveDirector.LIFETIME)
        zuk.faceDirection(Direction.South)
        zuk.anim(inferno_seqs.zuk_spawn)

        // The glyph comes out of the wall where its loc stood and floats onto its row. It moves
        // over the lava and through anything in the way, only where the fight sends it.
        val glyph = Npc(npcTypes[inferno_npcs.glyph], region.normal[InfernoArena.glyphSpawn])
        glyph.mode = NpcMode.None
        glyph.collisionOverride = CollisionStrategy.Ignore
        glyph.hideAllOps()
        npcRepo.add(glyph, WaveDirector.LIFETIME)
        glyph.walk(CoordGrid(glyph.coords.x, west.z, west.level))

        run.extras += zuk
        run.extras += glyph
        val fight =
            ZukFight(
                zuk = zuk,
                glyph = glyph,
                shieldMinX = west.x,
                shieldMaxX = west.x + SHIELD_TRAVEL,
                shieldZ = west.z,
                coverTopZ =
                    region.normal[CoordGrid(InfernoArena.glyphWest.x, InfernoArena.coverTopZ, 0)].z,
                startedAt = now,
                firstDirection = if (random.of(2) == 0) 1 else -1,
            )
        run.zukFight = fight
        fight.crumbles = prison.open(run, now, crackAt = now + ROCKS_FALL_TICKS)
        inside.forEach { prison.showTo(it, run) }
    }

    fun tick(inferno: Inferno, run: InfernoRun) {
        val fight = run.zukFight ?: return
        val now = mapClock.cycle
        val due = fight.events.filter { now >= it.at }
        if (due.isNotEmpty()) {
            fight.events.removeAll(due.toSet())
            due.forEach { it.action() }
        }
        if (fight.crumbles.isNotEmpty()) {
            fight.crumbles = prison.settle(fight.crumbles, now)
        }
        if (!fight.introOver && now >= fight.introEndsAt) {
            fight.introOver = true
            for (player in instances.playersIn(run.instance)) {
                Cinematic.setMinimapState(player, MinimapState.Normal)
                openHud(player, fight)
            }
        }
        if (fight.introOver) {
            for (player in instances.playersIn(run.instance)) {
                VarPlayerIntMapSetter.set(player, inferno_varbits.zuk_hp, hudHitpoints(fight))
            }
        }
        moveShield(fight, now)
        minionsAttackShield(run, fight, now)
        phases(inferno, run, fight, now)
        healersAndLava(run, fight, now)
        zukAttacks(run, fight, now)
    }

    private fun openHud(player: Player, fight: ZukFight) {
        VarPlayerIntMapSetter.set(player, inferno_varbits.zuk_base_hp, fight.zuk.baseHitpointsLvl)
        VarPlayerIntMapSetter.set(player, inferno_varbits.zuk_hp, hudHitpoints(fight))
        player.ifOpenOverlay(
            inferno_interfaces.zuk_hud,
            components.toplevel_target_overlay_hud,
            eventBus,
        )
    }

    private fun hudHitpoints(fight: ZukFight): Int =
        fight.zuk.hitpoints.coerceIn(0, fight.zuk.baseHitpointsLvl)

    /**
     * The glyph walks along the row, a tile a tick, and rests a while at each end. It is sent
     * walking (so the client slides it from tile to tile) to the far end in one go and turned round
     * when it gets there. Before the opening is over it only floats out of the wall onto the row.
     */
    private fun moveShield(fight: ZukFight, now: Int) {
        if (fight.shieldGone || now < fight.shieldMoveAt) {
            return
        }
        val glyph = fight.glyph
        if (glyph.coords.z != fight.shieldZ) {
            // Still out of line (it was stopped on its way out of the wall): straight onto the row.
            glyph.telejump(collision, CoordGrid(glyph.coords.x, fight.shieldZ, glyph.coords.level))
            return
        }
        val end = if (fight.shieldDirection > 0) fight.shieldMaxX else fight.shieldMinX
        if (glyph.coords.x == end) {
            fight.shieldEnds++
            if (fight.firstSetPending && fight.shieldEnds >= FIRST_SET_END_TOUCHES) {
                fight.firstSetPending = false
                fight.nextSetAt = now
            }
            fight.shieldDirection = -fight.shieldDirection
            fight.shieldMoveAt = now + SHIELD_PAUSE
            fight.shieldWalkingTo = null
            return
        }
        if (glyph.coords.x == fight.shieldLastX) {
            fight.shieldStill++
        } else {
            fight.shieldStill = 0
            if (fight.shieldStalls < SHIELD_STALLS_BEFORE_JUMP) {
                fight.shieldStalls = 0
            }
        }
        fight.shieldLastX = glyph.coords.x
        if (fight.shieldStalls >= SHIELD_STALLS_BEFORE_JUMP) {
            // Walking does not work here: it must never freeze, so it hops a tile a tick instead.
            val x = glyph.coords.x + fight.shieldDirection
            glyph.telejump(collision, CoordGrid(x, glyph.coords.z, glyph.coords.level))
            return
        }
        if (fight.shieldWalkingTo != end || fight.shieldStill >= SHIELD_STALL_TICKS) {
            // Also sent again if something stopped it on the way.
            if (fight.shieldStill >= SHIELD_STALL_TICKS) {
                fight.shieldStalls++
            }
            fight.shieldWalkingTo = end
            fight.shieldStill = 0
            glyph.walk(CoordGrid(end, glyph.coords.z, glyph.coords.level))
        }
    }

    /**
     * Every monster that has not been hit yet attacks the glyph, with its own attack and its own
     * damage roll against the glyph's defence, at its own pace. The damage lands when the shot
     * does, with a hitsplat on the glyph. A monster that is hit goes for the players; when the
     * glyph is gone they all do.
     */
    private fun minionsAttackShield(run: InfernoRun, fight: ZukFight, now: Int) {
        for (npc in run.monsters.toList()) {
            val state = run.states[npc] ?: continue
            if (!state.shieldAttacker) {
                continue
            }
            if (state.watch(npc) || fight.shieldGone) {
                state.shieldAttacker = false
                continue
            }
            if (now < npc.actionDelay) {
                continue
            }
            val def = InfernoMonsterDefs.of(npc.type) ?: continue
            val attack = shieldAttack(def) ?: continue
            npc.anim(attack.anim ?: continue)
            val shot = attack.projectile
            val flight = attack.projanim
            val landsIn =
                if (shot != null && flight != null) {
                    worldRepo.projAnim(npc, fight.glyph, shot, flight).durations.serverDelay
                } else {
                    UNSEEN_SHOT_DELAY
                }
            val damage = attacks.rollDamage(npc, fight.glyph, attack)
            npc.actionDelay =
                now + (if (InfernoMonsterDefs.isJad(def)) state.jadRate else def.attackRate)
            fight.events += ZukEvent(now + maxOf(1, landsIn)) { hitShield(run, fight, damage) }
        }
    }

    private fun shieldAttack(def: InfernoMonsterDef): NpcAttack? =
        when {
            def.kind == InfernoMonster.Ranger -> InfernoAttacks.rangerRanged
            def.kind == InfernoMonster.Mager -> InfernoAttacks.magerMagic
            InfernoMonsterDefs.isJad(def) ->
                if (random.of(2) == 0) InfernoAttacks.jadMagic else InfernoAttacks.jadRanged
            else -> null
        }

    private fun hitShield(run: InfernoRun, fight: ZukFight, damage: Int) {
        val glyph = fight.glyph
        if (fight.shieldGone || !glyph.isSlotAssigned) {
            return
        }
        glyph.hitpoints = maxOf(0, glyph.hitpoints - maxOf(0, damage))
        showHit(glyph, damage)
        if (glyph.hitpoints > 0) {
            return
        }
        fight.shieldGone = true
        if (fight.firstSetPending) {
            // With no glyph left to rotate, the first set comes straight away.
            fight.firstSetPending = false
            fight.nextSetAt = mapClock.cycle
        }
        run.extras.remove(glyph)
        npcRepo.del(glyph, Int.MAX_VALUE)
        instances.playersIn(run.instance).forEach {
            it.mes("<col=ef1020>The Ancestral Glyph has been destroyed!")
        }
    }

    /**
     * The hitsplat for [damage] on [npc] (blue for a miss) and its health bar redrawn to match. The
     * glyph's hitpoints are kept by the fight itself, so only the picture is sent.
     */
    private fun showHit(npc: Npc, damage: Int) {
        val mark = if (damage > 0) hitmarks.regular_damage_tint.id else hitmarks.zero_damage_tint.id
        npc.showHitmark(Hitmark.fromNoSource(mark, mark, mark, maxOf(0, damage), 0))
        val headbar = npc.visHeadbar(params.headbar)
        val maxHp = npc.baseHitpointsLvl.coerceAtLeast(1)
        val fill = (npc.hitpoints.coerceIn(0, maxHp) * headbar.segments) / maxHp
        npc.showHeadbar(
            Headbar.fromNoSource(
                self = headbar.id,
                public = headbar.id,
                startFill = fill,
                endFill = fill,
                startTime = 0,
                endTime = 0,
            )
        )
    }

    /**
     * The set timer, Jad and the enrage. At 600 health the timer stops and gets a one-off extra
     * 1:45; at 480 Zuk's own Jad arrives and the timer carries on; below 240 the healers come. When
     * the timer runs out while one of the last set still lives, no new set comes and the timer just
     * starts again (tsps).
     */
    private fun phases(inferno: Inferno, run: InfernoRun, fight: ZukFight, now: Int) {
        val zuk = fight.zuk
        if (!fight.interludeStarted && zuk.hitpoints <= PAUSE_AT) {
            fight.interludeStarted = true
            fight.timerPaused = true
            val untilSet = if (fight.firstSetPending) 0 else maxOf(0, fight.nextSetAt - now)
            fight.pausedRemaining = untilSet + INTERLUDE_EXTRA
        }
        if (!fight.jadSpawned && zuk.hitpoints <= JAD_AT) {
            fight.jadSpawned = true
            inferno.spawnMinion(
                run,
                InfernoMonsterDefs.jadFinal,
                InfernoArena.zukJad,
                shield = true,
            )
            if (fight.timerPaused) {
                fight.timerPaused = false
                fight.nextSetAt = now + fight.pausedRemaining
            }
        }
        if (!fight.timerPaused && now >= fight.nextSetAt) {
            fight.nextSetAt = now + SET_INTERVAL
            if (fight.lastSet.none { it in run.monsters }) {
                fight.lastSet =
                    listOf(
                        inferno.spawnMinion(
                            run,
                            InfernoMonsterDefs.rangerFinal,
                            InfernoArena.zukRanger,
                            true,
                        ),
                        inferno.spawnMinion(
                            run,
                            InfernoMonsterDefs.magerFinal,
                            InfernoArena.zukMager,
                            true,
                        ),
                    )
            }
        }
        if (!fight.enraged && zuk.hitpoints <= ENRAGE_AT) {
            fight.enraged = true
            summonHealers(run, fight)
        }
    }

    private fun summonHealers(run: InfernoRun, fight: ZukFight) {
        val region = run.instance.region
        val now = mapClock.cycle
        for (spot in InfernoArena.mejjakSpots) {
            val healer = Npc(npcTypes[inferno_npcs.zuk_healer], region.normal[spot])
            healer.mode = NpcMode.None
            npcRepo.add(healer, WaveDirector.LIFETIME)
            fight.healers += healer
            run.extras += healer
            run.states[healer] = InfernoMonsterState(now).also { it.watch(healer) }
            // They stand with their backs to the arena, facing Zuk, until they are hit. They
            // spring up out of the lava first and act once they are up (tsps).
            healer.faceDirection(Direction.North)
            healer.anim(inferno_seqs.mejjak_rise)
            healer.actionDelay = now + HEALER_RISE_TICKS
        }
    }

    /**
     * A Jal-MejJak that nobody has hit sends Zuk a ball of healing every 3 ticks that heals him 15
     * to 24 where it lands. One that has been hit stops healing, turns round to face the arena and
     * throws lava onto the ground in front of it (not at a player): every 3 ticks a volley that
     * lands a moment later on four tiles south of it.
     */
    private fun healersAndLava(run: InfernoRun, fight: ZukFight, now: Int) {
        val zuk = fight.zuk
        val players = instances.playersIn(run.instance).filter { it.isValidTarget() }
        for (healer in fight.healers.toList()) {
            if (!healer.isSlotAssigned || healer.hitpoints <= 0) {
                continue
            }
            val hit = run.states[healer]?.watch(healer) ?: false
            if (now < healer.actionDelay) {
                continue
            }
            healer.actionDelay = now + HEALER_RATE
            if (!hit) {
                healer.anim(inferno_seqs.mejjak_attack)
                val flight =
                    worldRepo.projAnim(
                        healer,
                        zuk,
                        inferno_spotanims.lava_ball,
                        projanims.magic_spell,
                    )
                val heal = HEAL_MIN + random.of(HEAL_SPREAD)
                fight.events +=
                    ZukEvent(now + maxOf(1, flight.durations.serverDelay)) {
                        if (zuk.isSlotAssigned && zuk.hitpoints > 0) {
                            zuk.healHitpoints(heal)
                        }
                    }
            } else if (players.isNotEmpty()) {
                // Hit, it turns round from Zuk to face the arena and throws its lava there.
                healer.faceDirection(Direction.South)
                healer.anim(inferno_seqs.mejjak_attack)
                fight.lava += lavaStrike(healer, now)
            }
        }

        val landed = fight.lava.filter { now >= it.hitAt }
        fight.lava.removeAll(landed.toSet())
        for (strike in landed) {
            for (player in players) {
                if (player.coords in strike.tiles) {
                    player.queueHit(delay = 1, HitType.Typeless, strike.damage)
                }
            }
        }
    }

    /**
     * A volley of lava balls from [healer]: they fly to tiles on the ground in front of it (south,
     * the way it turned round to face when it was hit), not to any player. Whoever stands on a tile
     * when its ball lands is hurt.
     */
    private fun lavaStrike(healer: Npc, now: Int): LavaStrike {
        val tiles = HashSet<CoordGrid>()
        repeat(LAVA_TILES) {
            val dx = random.of(-LAVA_SPREAD..LAVA_SPREAD)
            val dz = random.of(LAVA_NEAR..LAVA_FAR)
            tiles += CoordGrid(healer.coords.x + dx, healer.coords.z - dz, healer.coords.level)
        }
        // A lava ball flies from the healer to each tile and splashes where it lands.
        var flightTicks = LAVA_DELAY
        for (tile in tiles) {
            val flight =
                worldRepo.projAnim(healer, tile, inferno_spotanims.lava_ball, projanims.magic_spell)
            worldRepo.spotanimMap(inferno_spotanims.lava_splash, tile, delay = flight.endTime)
            flightTicks = maxOf(flightTicks, flight.durations.serverDelay)
        }
        return LavaStrike(now + flightTicks, tiles, LAVA_MIN + random.of(LAVA_SPREAD_DAMAGE))
    }

    /**
     * Zuk fires at every player every 10 ticks (7 once enraged). A player behind the glyph is not
     * hit: the shot goes into the glyph, which takes no damage from it and plays its block
     * animation as it lands. Anyone else takes typeless damage, which no prayer stops.
     */
    private fun zukAttacks(run: InfernoRun, fight: ZukFight, now: Int) {
        if (now < fight.nextAttackAt) {
            return
        }
        val zuk = fight.zuk
        fight.nextAttackAt = now + if (fight.enraged) ENRAGED_RATE else ATTACK_RATE
        val players = instances.playersIn(run.instance).filter { it.isValidTarget() }
        if (players.isEmpty()) {
            return
        }
        zuk.anim(inferno_seqs.zuk_attack)
        var blocked = false
        for (player in players) {
            if (isCovered(fight, player)) {
                val flight =
                    worldRepo.projAnim(
                        zuk,
                        fight.glyph,
                        inferno_spotanims.zuk_shot,
                        projanims.magic_spell,
                    )
                if (!blocked) {
                    blocked = true
                    val glyph = fight.glyph
                    fight.events +=
                        ZukEvent(now + maxOf(1, flight.durations.serverDelay)) {
                            if (!fight.shieldGone && glyph.isSlotAssigned) {
                                glyph.anim(inferno_seqs.glyph_hit)
                            }
                        }
                }
                continue
            }
            val flight =
                worldRepo.projAnim(zuk, player, inferno_spotanims.zuk_shot, projanims.magic_spell)
            val delay = maxOf(1, flight.durations.serverDelay)
            player.queueHit(delay, HitType.Typeless, random.of(0..MAX_HIT))
        }
    }

    companion object {
        /** The wiki: Zuk has 1200 hitpoints; the phases are measured against these. */
        const val PAUSE_AT = 600
        const val JAD_AT = 480
        const val ENRAGE_AT = 240

        /** The wiki: a max hit of 148, one attack every 10 ticks and every 7 once enraged. */
        const val MAX_HIT = 148
        const val ATTACK_RATE = 10
        const val ENRAGED_RATE = 7

        /**
         * How long the opening lasts (tsps): the players are held still with the minimap hidden.
         */
        const val INTRO_TICKS = 11

        /** The side walls of the prison start to fall this long into the opening (tsps). */
        const val ROCKS_FALL_TICKS = 3

        /** How long after the opening Zuk first fires (tsps: 15, so 26 after the wave starts). */
        const val FIRST_ATTACK_DELAY = 15

        /** The glyph is 3x3. */
        const val GLYPH_SIZE = 3

        /** The glyph covers 5 tiles across (2 either side of its middle) and 3 rows deep (wiki). */
        const val COVER_REACH = 2
        const val COVER_DEPTH = 3

        /**
         * The glyph walks a tile a tick ("a walking pace") and rests 5 ticks at each end (wiki).
         * Its speed is not given, so one tile a tick is a guess.
         */
        const val SHIELD_PAUSE = 5

        /** The glyph is sent walking again if it has not moved for this many ticks. */
        const val SHIELD_STALL_TICKS = 3

        /** After this many walks that went nowhere the glyph hops instead. */
        const val SHIELD_STALLS_BEFORE_JUMP = 2

        /** The glyph's south-west tile runs over this many tiles, from x 2257 to 2283. */
        const val SHIELD_TRAVEL = 26

        /** The wiki: a set every 3:30 (350 ticks), and a one-off extra 1:45 (175 ticks). */
        const val SET_INTERVAL = 350
        const val INTERLUDE_EXTRA = 175

        /**
         * The first set comes when the glyph reaches the first end it touched for the second time:
         * the third end it touches (user, from the real fight).
         */
        const val FIRST_SET_END_TOUCHES = 3

        /** A set time that never comes: the first set is not on a timer yet. */
        const val NEVER = Int.MAX_VALUE / 2

        /**
         * When a minion's attack on the glyph has no projectile (Jad's rocks), it lands this late.
         */
        const val UNSEEN_SHOT_DELAY = 3

        /** The wiki: a healer heals Zuk 15 to 24 every 3 ticks, until it is attacked. */
        const val HEAL_MIN = 15
        const val HEAL_SPREAD = 10
        const val HEALER_RATE = 3

        /** A Jal-MejJak acts this long after it springs up out of the lava (tsps). */
        const val HEALER_RISE_TICKS = 3

        /** The wiki: lava balls do 5 to 10 (`5 + 0..5`). The pattern and delay are guesses. */
        const val LAVA_MIN = 5
        const val LAVA_SPREAD_DAMAGE = 6
        const val LAVA_DELAY = 2
        const val LAVA_SPREAD = 1
        const val LAVA_TILES = 4

        /** The balls land 3 to 8 tiles south of the healer: the near rows of the arena. */
        const val LAVA_NEAR = 3
        const val LAVA_FAR = 8
    }
}
