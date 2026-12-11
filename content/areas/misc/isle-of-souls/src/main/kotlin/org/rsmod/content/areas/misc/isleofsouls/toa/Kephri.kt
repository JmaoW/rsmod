package org.rsmod.content.areas.misc.isleofsouls.toa

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varps
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.output.mes
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.content.areas.misc.isleofsouls.event.ToaExtraSynths
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.map.CoordGrid

typealias kephri_npcs = KephriNpcs

typealias kephri_seqs = KephriSeqs

typealias kephri_spotanims = KephriSpotanims

object KephriNpcs : NpcReferences() {
    /** Awake (her shield up), dazed while her children restore it, the final phase, dead. */
    val kephri = find("toa_kephri_boss_shielded")
    val dazed = find("toa_kephri_boss_weak")
    val enraged = find("toa_kephri_boss_enrage")
    val dead = find("toa_kephri_boss_dead")
    val swarm = find("toa_kephri_shield_scarab")
    val soldier = find("toa_kephri_guardian_melee")
    val spitter = find("toa_kephri_guardian_ranged")
    val arcane = find("toa_kephri_guardian_mage")
    val agile = find("toa_kephri_scarab_rangekite")
    val egg = find("kephri_egg_explode")
    val egg_hatching = find("kephri_egg_hatch")
}

object KephriLocs : LocReferences() {
    val dung = find("kephri_dung")
    val block = find("invisible_type8_blocking_size5")
}

object KephriSeqs : SeqReferences() {
    val throw_fireball = find("npc_kephri_attack_magic_radial")
    val throw_eggs = find("npc_kephri_attack_special_eggs")
    val dazed = find("npc_kephri_stunned")
    val wake = find("npc_kephri_stunned_wakeup")
    val death = find("npc_kephri_death")
    val egg_spawn = find("nightmare_infection_spotanim_spawn")
    val player_thrown = find("human_troll_flyback_merge")
    val player_slide = find("agilityarena_player_spikedback")
    val scarab_spawn = find("npc_scarab_spawn")
    val scarab_attack = find("npc_scarab_attack")
    val spit = find("npc_scarab_ranged_attack")
    val agile_attack = find("npc_scarab_flying_attack")
    val arcane_up = find("npc_scarab_flying_takeoff")
    val arcane_down = find("npc_scarab_flying_landing")
    val swarm_spawn = find("npc_swarm01_scarab01_spawn01")
    val swarm_fade = find("npc_swarm01_scarab01_integrate01")

    /** A killed swarm (the RuneLite plugin counts kills by it). */
    val swarm_death = find("npc_swarm01_scarab01_death01")
    val scarab_death = find("npc_scarab_death")
}

object KephriSpotanims : SpotanimReferences() {
    val to_sleep = find("kephri_shield_death")
    val wake = find("kephri_shield_reform")

    /** The swarm shield around her, looped while it is up and while it lies broken. */
    val shield_alive = find("kephri_shield_alive")
    val shield_dead = find("kephri_shield_dead")
    /** The shadow under a falling fireball, by its fall: 4 ticks (and every bomber), 3, 2. */
    val telegraph = find("gargboss_debris_shadow_120")
    val telegraph_mid = find("gargboss_debris_shadow_90")
    val telegraph_short = find("gargboss_debris_shadow_60")

    /** A fireball's or plain egg's explosion: one of four. */
    val egg_explode = find("vfx_scarab_explosion01")
    val bomb_explode = find("vfx_scarab_explosion02")
    val explosion_three = find("vfx_scarab_explosion03")
    val explosion_four = find("vfx_scarab_explosion04")
    val fly_explode = find("kephri_kamikaze_scarab_explode")
    val arcane_disperse = find("toa_kephri_mage_integrate")
    val player_flies = find("kephri_indicate_player_for_dung")
    val stun = find("stunned_thieving")
    val egg_break = find("spotanim_dungball_explosion01")
    val dung = find("kephri_dung_drop")
    val arcane_charge = find("toa_kephri_mage_charge")
    val throw_first = find("vorkath_area_travel")
    val throw_second = find("vorkath_area_travel_small")
    val brown_egg = find("projectile_dungball01")
    val egg = find("projectile_dungball02")
    val fly_bomb = find("kephri_kamikaze_scarab")
    val heal = find("toa_kephri_melee_heal")
    val spit = find("toa_scarab_ranged_projectile01")
}

/**
 * Kephri, A Mother's Curse. She never moves. She bombards the tiles players stand on with fireballs
 * (a shadow warns where), lays eggs that explode or hatch agile scarabs, and flings a player back
 * through a trail of dung. The first two times her health runs out she sleeps for a set time while
 * scarab swarms crawl in to restore her (each that reaches her heals her), exploding scarabs fall
 * on the party and her overlords join the fight: a spitting scarab, then a soldier, an arcane one
 * and another spitter. The third time she is down for good.
 *
 * From the wiki: the fireball's 24 max hit (a third through Protect from Magic), her health (150,
 * 80 in the last phase), the 115% heal cap, players' max hits on swarms and eggs, the overlords and
 * their rules, the invocations. From TSPS (44 captured fights): every timing, the tiles, the sleep
 * lengths and swarm schedule, the egg and dung rules in detail, the overlords' timings and damage.
 */
class KephriRuntime(env: ToaRoomEnv, raid: ToaRaid) :
    ToaRoomRuntime(env, raid, ToaRoom.ScabarasBoss) {
    private enum class Overlord {
        Soldier,
        Spitter,
        Arcane,
    }

    private class OverlordState(val kind: Overlord) {
        var healTicks = SOLDIER_FIRST_HEAL
        var attackTicks = SPITTER_FIRST
        var chargeDelay = ARCANE_CHARGE_FIRST
        var charges = 0
        var tileIndex = 1
        var flying = 0
        var hits = 0
    }

    private class Swarm(val npc: Npc, val medic: Boolean) {
        var delay = SWARM_WAIT
        var fading = false

        /** A medic's swarm moves every other tick. */
        var resting = false
    }

    var kephri: Npc? = null
        private set

    /** The tests turn her own attacks off to work on one rule at a time. */
    var fightEnabled = true

    /** 0 before her first sleep, 1 and 2 after each, 3 in the final phase. */
    var phase = 0
        private set

    private var intermission = 0
    private var sleepTicks = 0
    private var swarmTicks = 0
    private var swarmsCome = 0
    private var bomberTicks = 0
    private var attackTicks = 0
    private var specialCycle = FIRST_SPECIAL_AFTER
    private var dungNext = true
    private var playerIndex = 0
    private var eggFuse = 0
    private var medicTicks = MEDIC_INTERVALS[0] + MEDIC_FIRST_EXTRA
    private var swarmIndex = 0
    private var shieldLookAt = 0
    private var dead = false
    private val dung = HashSet<CoordGrid>()
    private val eggs = LinkedHashMap<Npc, Boolean>()
    private val agile = LinkedHashSet<Npc>()
    private val swarms = LinkedHashMap<Npc, Swarm>()
    private val overlords = LinkedHashMap<Npc, OverlordState>()
    private val downed = HashSet<Npc>()

    val isDazed: Boolean
        get() = intermission > 0

    val swarmCount: Int
        get() = swarms.size

    /** For the tests: how long she still sleeps and how many swarms have come. */
    val debugIntermission: String
        get() =
            "sleep=$sleepTicks swarms=$swarmsCome now=$now " +
                "fading=${swarms.values.count { it.fading }}"

    val eggCount: Int
        get() = eggs.size

    val dungCount: Int
        get() = dung.size

    val overlordCount: Int
        get() = overlords.size

    private val damageFactor: Double
        get() = ToaScaling.damageFactor(raid.raidLevel, pathLevel)

    // Lifecycle
    // ---------------------------------------------------------------------------------------

    override fun build() {
        phase = 0
        intermission = 0
        dead = false
        attackTicks = ATTACK_SPEED
        specialCycle = FIRST_SPECIAL_AFTER
        dungNext = true
        playerIndex = 0
        bomberTicks = 0
        medicTicks = MEDIC_INTERVALS[0] + MEDIC_FIRST_EXTRA
        swarmIndex = env.random.of(SWARM_POINTS.size)
        swarmsCome = 0
        kephri = spawn(kephri_npcs.kephri, SPAWN, points = 1.0)
        placeLoc(SPAWN, KephriLocs.block, LocShape.CentrepieceStraight, LocAngle[0])
    }

    override fun onStart() {
        bossBar = kephri
        attackTicks = ATTACK_SPEED
        shieldLookAt = now
    }

    override fun onComplete() {
        clearAdds()
        clearDung()
    }

    override fun onReset() {
        clearAdds()
        clearDung()
        kephri?.let(::despawn)
        downed.clear()
        build()
    }

    private fun clearAdds() {
        for (npc in eggs.keys + agile + swarms.keys + overlords.keys) {
            despawn(npc)
        }
        eggs.clear()
        agile.clear()
        swarms.clear()
        overlords.clear()
    }

    private fun clearDung() {
        for (tile in dung) {
            removeLoc(tile)
        }
        dung.clear()
    }

    /** Until her final phase her health is her swarm shield, and the bar shows it in blue. */
    override fun bossBarColours(npc: Npc): List<Int> =
        if (phase < 3) ToaBossBarScripts.SHIELD_COLOURS else ToaBossBarScripts.COLOURS

    /**
     * She attacks every 6 ticks at every path level (TSPS, all 44 captured fights): the wiki's
     * "faster" is her fireball's fall, 4 ticks at path levels 0-1, 3 at 2-3 and 2 from 4.
     */
    private fun fallTicks(): Int = 4 - minOf(2, pathLevel / 2)

    private fun fallShadow() =
        when (fallTicks()) {
            4 -> kephri_spotanims.telegraph
            3 -> kephri_spotanims.telegraph_mid
            else -> kephri_spotanims.telegraph_short
        }

    /** How long she sleeps: 54 then 51; with Medic 51 then 48, or 51 then 60 below path level 2. */
    private fun sleepLength(): Int {
        val index = (phase - 1).coerceIn(0, 1)
        return when {
            !raid.settings.isActive(Inv.MEDIC) -> SLEEP_TICKS[index]
            pathLevel >= 2 -> SLEEP_TICKS_MEDIC[index]
            else -> SLEEP_TICKS_MEDIC_LOW_PATH[index]
        }
    }

    // Hits and downs
    // ----------------------------------------------------------------------------------------

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        val boss = kephri
        if (npc === boss) {
            // A hit that would take her last hitpoint downs her when it lands (landingDamage), not
            // when it is thrown: one still in flight as she sleeps must not count again.
            if (isDazed || isCompleted || dead) {
                hit.damage = 0
            }
            // Her Defence never drains below 60 (wiki).
            if (npc.defenceLvl < MIN_DEFENCE) {
                npc.defenceLvl = MIN_DEFENCE
            }
            return
        }
        // Players always land their max hit on swarms and eggs (wiki).
        if ((npc in swarms || npc in eggs) && source != null) {
            hit.damage = max(hit.damage, source.vars[varps.com_maxhit]).coerceAtLeast(1)
            return
        }
        val state = overlords[npc] ?: return
        if (state.kind == Overlord.Arcane && source != null && state.flying == 0) {
            // A hit of 39 or more, or 2 + the party's size hits of any size, misses too, move it
            // (wiki, 25 June 2025).
            state.hits++
            if (hit.damage >= ARCANE_RELOCATE_DAMAGE || state.hits >= 2 + teamSize) {
                arcaneFlyAway(npc, state)
            }
        }
    }

    /**
     * A hit queued before she slept does nothing when it lands, and one that would take her last
     * hitpoint leaves one and downs her (once, however many land together).
     */
    override fun landingDamage(npc: Npc, damage: Int): Int {
        if (npc !== kephri) {
            return damage
        }
        if (isDazed || npc in downed || isCompleted || dead) {
            return 0
        }
        if (damage >= npc.hitpoints) {
            downed += npc
            return (npc.hitpoints - 1).coerceAtLeast(0)
        }
        return damage
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc === kephri && (isDazed || dead)) {
            npc.hitpoints = 1
            return
        }
        downed += npc
        if (npc.hitpoints < 1) {
            npc.hitpoints = 1
        }
    }

    override fun monsterDied(npc: Npc) {
        if (eggs.remove(npc) != null) {
            raid.realOf(npc.coords)?.let { graphic(kephri_spotanims.egg_break, it) }
        }
        agile -= npc
        overlords.remove(npc)
        swarms.remove(npc)
    }

    /** Her health ran out: asleep the first two times, the final phase the third, then dead. */
    private fun down(boss: Npc) {
        downed -= boss
        phase++
        if (phase >= 4) {
            finalDeath(boss)
            return
        }
        if (phase == 3) {
            val scaled = ToaScaling.hitpoints(FINAL_HITPOINTS, raid.raidLevel, teamSize, pathLevel)
            boss.baseHitpointsLvl = scaled
            boss.hitpoints = scaled
            boss.defenceLvl = BASE_DEFENCE
            boss.transmog(env.npcTypes[kephri_npcs.enraged], Int.MAX_VALUE)
            // Her swarm is gone: a dung throw on everyone opens the final phase, her next auto 8
            // later and five before the next special, the eggs (TSPS).
            specialCycle = AUTOS_BETWEEN_SPECIALS
            attackTicks = AFTER_THROW
            dungNext = false
            for (player in challengePlayers()) {
                dungAttack(boss, player, force = true)
            }
            return
        }
        intermission = phase
        val length = sleepLength()
        sleepTicks = length
        // The first swarm 5 ticks into a 54-tick sleep, else 6: the wiki's 28 and 24 swarms.
        swarmTicks = if (length == SLEEP_TICKS[0]) SWARM_FIRST_LONG_SLEEP else SWARM_FIRST
        swarmsCome = 0
        if (phase == 1) {
            bomberTicks = BOMBER_FIRST
        }
        boss.hitpoints = 1
        boss.anim(kephri_seqs.dazed)
        boss.spotanim(kephri_spotanims.to_sleep)
        shieldLookAt = now + SHIELD_BREAK_TICKS
        boss.transmog(env.npcTypes[kephri_npcs.dazed], Int.MAX_VALUE)
        val kinds = ArrayList<Overlord>()
        val more = raid.settings.isActive(Inv.MORE_OVERLORDS)
        if (phase == 1) {
            kinds += Overlord.Spitter
            if (more) kinds += Overlord.Soldier
        } else {
            // The soldier and the arcane scarab (TSPS), and a spitter as well (playtest).
            kinds += Overlord.Soldier
            kinds += Overlord.Arcane
            kinds += Overlord.Spitter
        }
        // The first on the tick she sleeps, each other a tick after the one before (TSPS).
        for ((index, kind) in kinds.withIndex()) {
            if (index == 0) spawnOverlord(kind) else later(index) { spawnOverlord(kind) }
        }
    }

    /** Her death seq and dead body on the same tick; the room completes 3 ticks later (TSPS). */
    private fun finalDeath(boss: Npc) {
        dead = true
        boss.hitpoints = 1
        // Dead, she does nothing: no target, no turning, no moving.
        boss.noneMode()
        boss.clearInteraction()
        boss.anim(kephri_seqs.death)
        boss.transmog(env.npcTypes[kephri_npcs.dead], Int.MAX_VALUE)
        later(DEATH_TICKS) { complete() }
    }

    /** Her sleep is over: she wakes with what the swarms restored, and theirs fade. */
    private fun wake(boss: Npc) {
        intermission = 0
        boss.spotanim(kephri_spotanims.wake)
        boss.anim(kephri_seqs.wake)
        shieldLookAt = now + SHIELD_BREAK_TICKS
        boss.resetTransmog()
        for (swarm in swarms.values.toList()) {
            if (!swarm.medic) {
                fade(swarm)
            }
        }
        // The first auto after waking: 7 ticks, the most common in TSPS's captures.
        attackTicks = AFTER_WAKE
        medicTicks = MEDIC_INTERVALS[phase] + MEDIC_FIRST_EXTRA
    }

    /** Heals her by [low]-[high] of her maximum, up to 115%; her final phase takes no healing. */
    private fun heal(boss: Npc, low: Double, high: Double) {
        if (phase >= 3 || dead) {
            return
        }
        val maximum = boss.baseHitpointsLvl
        val cap = (maximum * HEAL_CAP).toInt()
        val space = cap - boss.hitpoints
        if (space <= 0) {
            return
        }
        val roll = env.random.of((maximum * low).toInt(), (maximum * high).toInt())
        val amount = minOf(space, roll.coerceAtLeast(1))
        boss.healHitpoints(amount, cap)
        sound(ToaExtraSynths.kephri_heal)
    }

    // The tick
    // ----------------------------------------------------------------------------------------

    override fun onTick() {
        val boss = kephri ?: return
        if (dead) {
            return
        }
        if (boss in downed) {
            down(boss)
            return
        }
        val players = challengePlayers()
        if (players.isEmpty()) {
            return
        }
        tickShieldLook(boss)
        tickDung(players)
        if (eggFuse > 0 && --eggFuse == 0) {
            for (egg in eggs.keys.toList()) {
                hatch(egg)
            }
        }
        tickOverlords(boss, players)
        tickSwarms(boss)
        for (npc in agile.toList()) {
            if (!npc.isSlotAssigned) {
                agile -= npc
            }
        }
        tickAgile(players)
        tickBombers()
        driveMonsters()
        if (isDazed) {
            tickIntermission(boss)
            return
        }
        if (!fightEnabled) {
            return
        }
        if (raid.settings.isActive(Inv.MEDIC) && --medicTicks <= 0) {
            medicTicks = MEDIC_INTERVALS[phase]
            spawnSwarm(medic = true)
        }
        if (--attackTicks > 0) {
            return
        }
        attackTicks = ATTACK_SPEED
        if (specialCycle == 0) {
            // Three autos, then five between specials, the dung strike first (TSPS's captures,
            // the final phase too).
            specialCycle = AUTOS_BETWEEN_SPECIALS
            if (dungNext || agile.size > 4 + teamSize) {
                dungNext = false
                prepareDung(boss, players)
            } else {
                dungNext = true
                throwEggs(boss, players)
            }
        } else {
            specialCycle--
            fireball(boss, players)
        }
    }

    /**
     * Her sleep: swarms 4 ticks apart, then 3, then 2, then every tick (the wiki's 4, 4, 4 and the
     * rest), until it ends.
     */
    private fun tickIntermission(boss: Npc) {
        if (--sleepTicks <= 0) {
            wake(boss)
            return
        }
        if (--swarmTicks > 0) {
            return
        }
        swarmsCome++
        swarmTicks =
            when {
                swarmsCome < 4 -> 4
                swarmsCome < 8 -> 3
                swarmsCome < 12 -> 2
                else -> 1
            }
        spawnSwarm(medic = false)
    }

    /** Exploding scarabs from 7 ticks after her first sleep, every 12 until her final phase. */
    private fun tickBombers() {
        if (bomberTicks <= 0 || phase >= 3 || !fightEnabled) {
            return
        }
        if (--bomberTicks == 0) {
            bomberTicks = BOMBER_INTERVAL
            falling(bomber = true)
        }
    }

    /** The shield's loop, sent again as each one ends: whole while it is up, broken asleep. */
    private fun tickShieldLook(boss: Npc) {
        if (phase >= 3 || now < shieldLookAt) {
            return
        }
        if (isDazed) {
            boss.spotanim(kephri_spotanims.shield_dead)
            shieldLookAt = now + SHIELD_DEAD_TICKS
        } else {
            boss.spotanim(kephri_spotanims.shield_alive)
            shieldLookAt = now + SHIELD_ALIVE_TICKS
        }
    }

    /** Agile scarabs keep their distance: one with a player close by backs off (wiki). */
    private fun tickAgile(players: List<Player>) {
        for (npc in agile) {
            val monster = monsters[npc] ?: continue
            val near =
                players
                    .firstOrNull { gap(npc, it.coords) in 0..AGILE_FLEE_RANGE }
                    ?.let { raid.realOf(it.coords) }
            val at = raid.realOf(npc.coords)
            if (near == null || at == null) {
                monster.scripted = false
                continue
            }
            monster.scripted = true
            val dx = Integer.signum(at.x - near.x)
            val dz = Integer.signum(at.z - near.z)
            for ((sx, sz) in listOf(dx to dz, dx to 0, 0 to dz, dz to dx, -dz to -dx)) {
                if (sx == 0 && sz == 0) {
                    continue
                }
                val dest = npc.coords.translate(sx, sz)
                if (canStand(npc, dest) && raid.realOf(dest) !in dung) {
                    npc.walk(dest)
                    break
                }
            }
        }
    }

    // Her attacks
    // ----------------------------------------------------------------------------------------

    /** The tile beside her centre towards [at]: where her fireball goes up and comes down from. */
    private fun besideHer(at: CoordGrid): CoordGrid =
        CoordGrid(
            CENTRE.x + Integer.signum(at.x - CENTRE.x),
            CENTRE.z + Integer.signum(at.z - CENTRE.z),
            Z,
        )

    /**
     * Her auto: a fireball rises from her centre to the tile beside her towards each player, and 3
     * ticks after her throw falls from there onto each player's tile (TSPS's captures).
     */
    private fun fireball(boss: Npc, players: List<Player>) {
        boss.anim(kephri_seqs.throw_fireball)
        for (player in players) {
            val at = raid.realOf(player.coords) ?: continue
            projectile(
                CENTRE,
                besideHer(at),
                kephri_spotanims.throw_first,
                toa_projanims.volley_rise,
                flight = RISE_FLIGHT,
                heights = RISE_HEIGHTS,
                angle = RISE_ANGLE,
            )
        }
        later(FIREBALL_FALL_DELAY) {
            if (!isDazed && !dead) {
                sound(ToaExtraSynths.kephri_fireball)
                falling(bomber = false)
            }
        }
    }

    /**
     * Something falling on every player's tile (3x3 with Aerial Assault): her fireball, from the
     * tile beside her, or an exploding scarab, from her centre. It explodes as it lands and the hit
     * shows a tick later (TSPS).
     */
    private fun falling(bomber: Boolean) {
        val tiles = LinkedHashSet<CoordGrid>()
        val centres = LinkedHashSet<CoordGrid>()
        val ticks = if (bomber) BOMBER_FLIGHT else fallTicks()
        for (player in challengePlayers()) {
            val at = raid.realOf(player.coords) ?: continue
            if (!tiles.add(at)) {
                continue
            }
            centres += at
            if (bomber) {
                projectile(
                    CENTRE,
                    at,
                    kephri_spotanims.fly_bomb,
                    toa_projanims.lob,
                    flight = 0..BOMBER_FLIGHT * 30,
                    heights = BOMBER_HEIGHTS,
                    angle = FALL_ANGLE,
                )
            } else {
                projectile(
                    besideHer(at),
                    at,
                    kephri_spotanims.throw_second,
                    toa_projanims.lob,
                    flight = 0..ticks * 30,
                    heights = FALL_HEIGHTS,
                    angle = FALL_ANGLE,
                )
            }
        }
        val aerial = raid.settings.isActive(Inv.AERIAL_ASSAULT)
        if (aerial) {
            for (centre in centres) {
                for (dx in -1..1) {
                    for (dz in -1..1) {
                        tiles += centre.translate(dx, dz)
                    }
                }
            }
        }
        val shadow = if (bomber) kephri_spotanims.telegraph else fallShadow()
        for (tile in tiles) {
            graphic(shadow, tile)
        }
        later(ticks) {
            if (dead) {
                return@later
            }
            sound(ToaExtraSynths.kephri_explode)
            val hit = ArrayList<Player>()
            for (tile in tiles) {
                val height = if (tile in centres && !aerial) EXPLOSION_HEIGHT else 0
                val spot =
                    if (bomber) kephri_spotanims.fly_explode else EXPLOSIONS[env.random.of(4)]
                graphic(spot, tile, height = height)
                for (player in challengePlayers()) {
                    if (raid.realOf(player.coords) == tile) {
                        hit += player
                    }
                }
            }
            for (player in hit) {
                fireballHit(player, aerial)
            }
        }
    }

    /** Wiki: max hit 24 (x1.25 with Aerial Assault, TSPS), a third through Protect from Magic. */
    private fun fireballHit(player: Player, aerial: Boolean) {
        val top = (FIREBALL_MAX * (if (aerial) AERIAL_FACTOR else 1.0) * damageFactor).toInt()
        var damage = env.random.of(top / 2, top)
        if (player.vars[varbits.protect_from_magic] == 1) {
            damage /= 3
        }
        hurtFlat(player, damage)
    }

    private fun throwEggs(boss: Npc, players: List<Player>) {
        boss.anim(kephri_seqs.throw_eggs)
        // Two dark eggs (3-5 with Lively Larvae), twice as many in a party of 5 or more (TSPS).
        val bigParty = if (teamSize >= 5) 2 else 1
        val brown =
            (if (raid.settings.isActive(Inv.LIVELY_LARVAE)) env.random.of(3, 5) else 2) * bigParty
        val tiles = shuffled(EGG_TILES)
        for ((index, tile) in tiles.withIndex()) {
            if (tile in dung) {
                continue
            }
            projectile(
                CENTRE,
                tile,
                if (index < brown) kephri_spotanims.brown_egg else kephri_spotanims.egg,
                toa_projanims.lob,
                flight = EGG_FLIGHT,
                heights = EGG_HEIGHTS,
                angle = EGG_ANGLE,
            )
        }
        later(EGG_LANDS) {
            if (!isStarted || dead || challengePlayers().isEmpty()) {
                return@later
            }
            for ((index, tile) in tiles.withIndex()) {
                placeEgg(tile, brown = index < brown)
            }
            eggFuse = EGG_FUSE
        }
    }

    private fun placeEgg(tile: CoordGrid, brown: Boolean) {
        if (tile in dung) {
            return
        }
        val npc =
            spawn(
                if (brown) kephri_npcs.egg_hatching else kephri_npcs.egg,
                tile,
                scale = false,
                points = 0.0,
            )
        npc.anim(kephri_seqs.egg_spawn)
        eggs[npc] = brown
        for (player in challengePlayers()) {
            if (raid.realOf(player.coords) == tile) {
                hurtFlat(player, maxHit(2))
            }
        }
    }

    /** An egg left too long: a plain one explodes in a 3x3, a dark one hatches an agile scarab. */
    private fun hatch(egg: Npc) {
        val brown = eggs.remove(egg) ?: return
        val at = raid.realOf(egg.coords)
        despawn(egg)
        at ?: return
        if (!brown) {
            graphic(EXPLOSIONS[env.random.of(4)], at)
            sound(ToaExtraSynths.kephri_egg_explode)
            val top = (EGG_EXPLODE_MAX * damageFactor).toInt()
            for (player in challengePlayers()) {
                val there = raid.realOf(player.coords) ?: continue
                if (max(abs(there.x - at.x), abs(there.z - at.z)) <= 1) {
                    player.mes("You are damaged by a nearby egg explosion!")
                    hurtFlat(player, env.random.of(top / 5, top))
                }
            }
            return
        }
        graphic(kephri_spotanims.egg_break, at)
        // Dung on a dark egg kills the scarab the moment it hatches (wiki).
        if (at in dung) {
            return
        }
        val scarab = spawn(kephri_npcs.agile, at, scale = false, points = 0.5)
        agile += scarab
        monster(
            scarab,
            NpcAttack(
                NpcAttackStyle.Ranged,
                anim = kephri_seqs.agile_attack,
                projectile = kephri_spotanims.spit,
                projanim = projanims.arrow,
                maxHit = AGILE_MAX,
            ),
            range = 6,
            speed = 4,
        )
    }

    override fun swing(monster: ToaMonster, target: Player) {
        // Agile scarabs and the soldier do not scale with the raid level (wiki).
        env.attacks.attack(monster.npc, target, monster.attack)
    }

    // Dung
    // ------------------------------------------------------------------------------------------

    /** Flies on the target, the throw 5 ticks later, her next auto 8 after it (TSPS). */
    private fun prepareDung(boss: Npc, players: List<Player>) {
        attackTicks += THROW_WARNING + AFTER_THROW - ATTACK_SPEED
        val first = players[playerIndex % players.size]
        val second = players[(playerIndex + 1) % players.size]
        val mud = raid.settings.isActive(Inv.BLOWING_MUD)
        first.spotanim(kephri_spotanims.player_flies)
        if (mud && second !== first) {
            second.spotanim(kephri_spotanims.player_flies)
        }
        later(THROW_WARNING) {
            if (dead) {
                return@later
            }
            dungAttack(boss, first, force = false)
            if (mud && second !== first) {
                dungAttack(boss, second, force = false)
            }
        }
        playerIndex += if (mud) 2 else 1
    }

    /** Throws a player away from her and leaves a trail of dung where they flew. */
    private fun dungAttack(boss: Npc, player: Player, force: Boolean) {
        if (isDazed && !force) {
            return
        }
        boss.anim(kephri_seqs.throw_eggs)
        sound(ToaExtraSynths.kephri_throw)
        if (player !in challengePlayers()) {
            return
        }
        val at = raid.realOf(player.coords) ?: return
        val dx = at.x - CENTRE.x
        val dz = at.z - CENTRE.z
        var stepX = Integer.signum(dx)
        var stepZ = Integer.signum(dz)
        // Straight when the smaller offset is under half the larger, else diagonal (130 of 132).
        if (minOf(abs(dx), abs(dz)) * 2 < max(abs(dx), abs(dz))) {
            if (abs(dx) > abs(dz)) stepZ = 0 else stepX = 0
        }
        if (stepX == 0 && stepZ == 0) {
            stepX = 1
        }
        // As far as 8 minus her ring's distance, short of walls and dung.
        var end = at
        for (step in 0 until (8 - max(abs(dx), abs(dz))).coerceAtLeast(0)) {
            val next = end.translate(stepX, stepZ)
            if (!walkable(next) || !room.inChallenge(next) || next in dung) {
                break
            }
            end = next
        }
        player.mes("<col=ff289d>Kephri throws you back!</col>")
        player.anim(kephri_seqs.player_thrown)
        player.spotanim(kephri_spotanims.stun, height = 124)
        val distance = max(abs(end.x - at.x), abs(end.z - at.z))
        knockback(
            player,
            end,
            facing = facingToward(end, CENTRE),
            cycles = if (distance >= 5) 60 else 30,
        )
        // The dung falls from the tile they were thrown from to where they land.
        val path = listOf(at) + line(at, end)
        later(2) {
            path.forEachIndexed { index, tile ->
                graphic(kephri_spotanims.dung, tile, delay = index * 10)
            }
        }
        later(4) { path.take(3).forEach(::addDung) }
        later(5) { path.drop(3).forEach(::addDung) }
    }

    private fun facingToward(from: CoordGrid, to: CoordGrid): Int {
        val dx = to.x - from.x
        val dz = to.z - from.z
        return when {
            abs(dx) >= abs(dz) && dx > 0 -> 1536
            abs(dx) >= abs(dz) -> 512
            dz > 0 -> 1024
            else -> 0
        }
    }

    private fun line(from: CoordGrid, to: CoordGrid): List<CoordGrid> {
        val steps = max(abs(to.x - from.x), abs(to.z - from.z))
        return (1..steps).map { i ->
            CoordGrid(
                from.x + ((to.x - from.x) * i.toDouble() / steps).roundToInt(),
                from.z + ((to.z - from.z) * i.toDouble() / steps).roundToInt(),
                Z,
            )
        }
    }

    private fun addDung(tile: CoordGrid) {
        if (!dung.add(tile)) {
            return
        }
        placeLoc(tile, KephriLocs.dung, LocShape.CentrepieceStraight, LocAngle[env.random.of(4)])
    }

    /** Standing in dung hurts and shoves you off it; agile scarabs drown in it. */
    private fun tickDung(players: List<Player>) {
        if (dung.isEmpty()) {
            return
        }
        for (player in players) {
            val at = raid.realOf(player.coords) ?: continue
            if (at !in dung) {
                continue
            }
            hurtFlat(player, (DUNG_FLOOR_HIT * damageFactor).toInt().coerceAtLeast(1))
            val free = freeTileNear(at)
            if (free == null) {
                // Nowhere to go: the dung keeps hurting (wiki: a quick death).
                hurtFlat(player, maxHit(10))
                continue
            }
            player.say("Ouch!")
            player.anim(kephri_seqs.player_slide)
            knockback(player, free, cycles = 29)
        }
        for (npc in agile.toList()) {
            if (raid.realOf(npc.coords) in dung) {
                npc.hitpoints = 0
                npc.queueDeath()
            }
        }
    }

    private fun freeTileNear(at: CoordGrid): CoordGrid? {
        for (radius in 1..10) {
            for (x in -radius..radius) {
                for (z in -radius..radius) {
                    if (abs(x) != radius && abs(z) != radius) {
                        continue
                    }
                    val tile = at.translate(x, z)
                    if (walkable(tile) && room.inChallenge(tile) && tile !in dung) {
                        return tile
                    }
                }
            }
        }
        return null
    }

    // Swarms and overlords
    // ------------------------------------------------------------------------------------------

    /**
     * A swarm at the next spawn point clockwise (sometimes one further on). From path level 2 every
     * 8th of a sleep, from 4 every 6th, is a trio on all three of the point's tiles (TSPS).
     */
    private fun spawnSwarm(medic: Boolean) {
        val point = SWARM_POINTS[swarmIndex]
        val every = if (pathLevel >= 4) 6 else 8
        if (!medic && pathLevel >= 2 && swarmsCome % every == 0) {
            for (tile in point) {
                addSwarm(tile, medic)
            }
        } else {
            addSwarm(point[env.random.of(point.size)], medic)
        }
        swarmIndex = (swarmIndex + env.random.of(1, 2)) % SWARM_POINTS.size
    }

    private fun addSwarm(tile: CoordGrid, medic: Boolean) {
        val npc = spawn(kephri_npcs.swarm, tile, scale = false, points = 0.5, passThrough = true)
        npc.anim(kephri_seqs.swarm_spawn)
        swarms[npc] = Swarm(npc, medic)
    }

    /**
     * Swarms wait 3 ticks, then crawl to her a tile a tick (a medic's every other tick); one that
     * reaches her heals her 8-11% of her maximum (TSPS's fit of about 700 heals).
     */
    private fun tickSwarms(boss: Npc) {
        for (swarm in swarms.values.toList()) {
            if (!swarm.npc.isSlotAssigned || swarm.fading) {
                continue
            }
            if (swarm.delay > 0) {
                swarm.delay--
                continue
            }
            val at = raid.realOf(swarm.npc.coords) ?: continue
            if (max(abs(at.x - CENTRE.x), abs(at.z - CENTRE.z)) <= 3) {
                heal(boss, SWARM_HEAL_LOW, SWARM_HEAL_HIGH)
                fade(swarm)
                continue
            }
            if (swarm.medic) {
                swarm.resting = !swarm.resting
                if (swarm.resting) {
                    continue
                }
            }
            stepToward(swarm.npc, raid.regionOf(CENTRE), keepOff = false)
        }
    }

    private fun fade(swarm: Swarm) {
        if (swarm.fading || !swarm.npc.isSlotAssigned) {
            return
        }
        swarm.fading = true
        swarm.npc.resetMovement()
        swarm.npc.anim(kephri_seqs.swarm_fade)
        later(ticksOf(kephri_seqs.swarm_fade, least = 2)) {
            swarms.remove(swarm.npc)
            despawn(swarm.npc)
        }
    }

    private fun spawnOverlord(kind: Overlord) {
        if (!isStarted || kephri == null || dead) {
            return
        }
        val (type, tile) =
            when (kind) {
                Overlord.Soldier -> kephri_npcs.soldier to SOLDIER_SPAWN
                Overlord.Spitter -> kephri_npcs.spitter to SPITTER_SPAWN
                Overlord.Arcane -> kephri_npcs.arcane to ARCANE_TILES[0]
            }
        val npc = spawn(type, tile, points = 0.5)
        val state = OverlordState(kind)
        overlords[npc] = state
        npc.anim(if (kind == Overlord.Arcane) kephri_seqs.arcane_down else kephri_seqs.scarab_spawn)
        if (kind == Overlord.Soldier) {
            monster(
                npc,
                NpcAttack(
                    NpcAttackStyle.Melee,
                    anim = kephri_seqs.scarab_attack,
                    maxHit = SOLDIER_MAX,
                ),
                range = 1,
                speed = SOLDIER_SPEED,
            )
        }
    }

    private fun tickOverlords(boss: Npc, players: List<Player>) {
        for ((npc, state) in overlords.toList()) {
            if (!npc.isSlotAssigned || npc.hitpoints <= 0) {
                continue
            }
            when (state.kind) {
                Overlord.Soldier -> tickSoldier(boss, npc, state)
                Overlord.Spitter -> tickSpitter(npc, state, players)
                Overlord.Arcane -> tickArcane(npc, state, players)
            }
        }
    }

    /**
     * The soldier sends a heal 8 ticks after it comes and every 6 after, landing the tick after
     * (TSPS's captures): 1.5-1.8% of her maximum scaled by its own health (TSPS's fit).
     */
    private fun tickSoldier(boss: Npc, npc: Npc, state: OverlordState) {
        if (--state.healTicks > 0) {
            return
        }
        state.healTicks = SOLDIER_HEAL_TICKS
        val from = raid.realOf(npc.coords) ?: return
        projectile(from, CENTRE, kephri_spotanims.heal, toa_projanims.splash)
        later(1) {
            if (!npc.isSlotAssigned || npc.hitpoints <= 0) {
                return@later
            }
            val share = npc.hitpoints.toDouble() / npc.baseHitpointsLvl.coerceAtLeast(1)
            heal(boss, SOLDIER_HEAL_LOW * share, SOLDIER_HEAL_HIGH * share)
        }
    }

    /**
     * The spitter spits at everyone within 10 tiles 5 ticks after it comes and every 3 after,
     * through prayer (a fifth with Protect from Missiles), and poisons.
     */
    private fun tickSpitter(npc: Npc, state: OverlordState, players: List<Player>) {
        if (--state.attackTicks > 0) {
            return
        }
        state.attackTicks = SPITTER_SPEED
        npc.anim(kephri_seqs.spit)
        val from = raid.realOf(npc.coords) ?: return
        for (player in players) {
            if (gap(npc, player.coords) > SPITTER_RANGE) {
                continue
            }
            val at = raid.realOf(player.coords) ?: continue
            val distance = max(abs(at.x - from.x), abs(at.z - from.z))
            val lands = 36 + 14 + distance * 5
            projectile(
                from,
                at,
                kephri_spotanims.spit,
                projanims.arrow,
                flight = 36..lands,
                heights = 24 to 31,
            )
            later((ceilTicks(lands) - 1).coerceAtLeast(1)) {
                if (player !in challengePlayers()) {
                    return@later
                }
                var damage = env.random.of(0, maxHit(SPITTER_MAX))
                if (player.vars[varbits.protect_from_missiles] == 1) {
                    damage /= 5
                }
                hurtFlat(player, damage)
                env.poison.poison(player, SPITTER_POISON)
            }
        }
    }

    /**
     * The arcane scarab charges from 5 ticks after it lands, a step every 3; on the 9th it fires at
     * everyone and flies off, landing on the next tile 2 ticks later (TSPS).
     */
    private fun tickArcane(npc: Npc, state: OverlordState, players: List<Player>) {
        if (state.flying > 0) {
            if (--state.flying == 0) {
                npc.anim(kephri_seqs.arcane_down)
                npc.telejump(
                    env.collision,
                    raid.regionOf(ARCANE_TILES[state.tileIndex++ % ARCANE_TILES.size]),
                )
                state.chargeDelay = ARCANE_CHARGE_FIRST
            }
            return
        }
        if (state.chargeDelay <= 0 || --state.chargeDelay > 0) {
            return
        }
        state.chargeDelay = ARCANE_CHARGE_TICKS
        state.charges++
        val sw = raid.realOf(npc.coords) ?: return
        if (state.charges >= ARCANE_CHARGES) {
            val origin = sw.translate(1, 1)
            for (player in players) {
                val at = raid.realOf(player.coords) ?: continue
                projectile(
                    origin,
                    at,
                    kephri_spotanims.arcane_charge,
                    toa_projanims.orb,
                    flight = 0..ARCANE_FLIGHT,
                    heights = 0 to 0,
                    angle = 20,
                )
                later(ceilTicks(ARCANE_FLIGHT) - 1) {
                    if (player !in challengePlayers()) {
                        return@later
                    }
                    val base = maxHit(ARCANE_MAX)
                    var damage = env.random.of(base / 2, base)
                    if (player.vars[varbits.protect_from_magic] == 1) {
                        damage /= 3
                    }
                    hurtFlat(player, damage)
                }
            }
            arcaneFlyAway(npc, state)
            return
        }
        for (i in 0 until minOf(state.charges, ARCANE_RING.size)) {
            graphic(
                kephri_spotanims.arcane_charge,
                sw.translate(ARCANE_RING[i].first, ARCANE_RING[i].second),
            )
        }
    }

    private fun arcaneFlyAway(npc: Npc, state: OverlordState) {
        npc.anim(kephri_seqs.arcane_up)
        raid.realOf(npc.coords)?.let { sw ->
            for (i in 0 until minOf(state.charges, ARCANE_RING.size)) {
                graphic(
                    kephri_spotanims.arcane_disperse,
                    sw.translate(ARCANE_RING[i].first, ARCANE_RING[i].second),
                )
            }
        }
        state.charges = 0
        state.flying = ARCANE_LAND_TICKS
        state.hits = 0
    }

    private fun ceilTicks(cycles: Int): Int = (cycles + 29) / 30

    companion object {
        const val Z = 0
        val SPAWN = CoordGrid(3549, 5406, Z)
        val CENTRE = CoordGrid(3551, 5408, Z)

        /** The rising fireball: 39 to 90 cycles, heights 175-250, angle 50 (TSPS). */
        val RISE_FLIGHT = 39..90
        val RISE_HEIGHTS = 175 to 250
        const val RISE_ANGLE = 50

        /** The falling fireball and the exploding scarabs: angle 115 (TSPS). */
        val FALL_HEIGHTS = 250 to 9
        val BOMBER_HEIGHTS = 450 to 38
        const val FALL_ANGLE = 115
        const val EXPLOSION_HEIGHT = 38

        /** Eggs: 70 to 120 cycles, heights 86-0, angle 14 (TSPS). */
        val EGG_FLIGHT = 70..120
        val EGG_HEIGHTS = 86 to 0
        const val EGG_ANGLE = 14

        /** Clockwise from the north-east, three tiles each (TSPS: the wiki's six points). */
        val SWARM_POINTS =
            listOf(
                listOf(
                    CoordGrid(3559, 5411, Z),
                    CoordGrid(3559, 5412, Z),
                    CoordGrid(3559, 5413, Z),
                ),
                listOf(
                    CoordGrid(3559, 5403, Z),
                    CoordGrid(3559, 5404, Z),
                    CoordGrid(3559, 5405, Z),
                ),
                listOf(
                    CoordGrid(3551, 5400, Z),
                    CoordGrid(3552, 5400, Z),
                    CoordGrid(3553, 5400, Z),
                ),
                listOf(
                    CoordGrid(3543, 5403, Z),
                    CoordGrid(3543, 5404, Z),
                    CoordGrid(3543, 5405, Z),
                ),
                listOf(
                    CoordGrid(3543, 5411, Z),
                    CoordGrid(3543, 5412, Z),
                    CoordGrid(3543, 5413, Z),
                ),
                listOf(CoordGrid(3551, 5416, Z), CoordGrid(3552, 5416, Z), CoordGrid(3553, 5416, Z)),
            )
        val EGG_TILES =
            listOf(
                CoordGrid(3551, 5404, Z),
                CoordGrid(3549, 5402, Z),
                CoordGrid(3545, 5406, Z),
                CoordGrid(3551, 5412, Z),
                CoordGrid(3549, 5414, Z),
                CoordGrid(3545, 5410, Z),
                CoordGrid(3547, 5408, Z),
                CoordGrid(3553, 5402, Z),
                CoordGrid(3557, 5406, Z),
                CoordGrid(3553, 5414, Z),
                CoordGrid(3555, 5408, Z),
                CoordGrid(3557, 5410, Z),
            )
        val SOLDIER_SPAWN = CoordGrid(3556, 5407, Z)
        val SPITTER_SPAWN = CoordGrid(3556, 5413, Z)

        /**
         * Where the arcane scarab lands, in order: south-east, north-west, mid-south, north-east.
         */
        val ARCANE_TILES =
            listOf(
                CoordGrid(3556, 5401, Z),
                CoordGrid(3544, 5413, Z),
                CoordGrid(3550, 5401, Z),
                CoordGrid(3556, 5413, Z),
            )
        val ARCANE_RING = listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2, 2 to 1, 2 to 0, 1 to 0)

        val EXPLOSIONS =
            listOf(
                kephri_spotanims.egg_explode,
                kephri_spotanims.bomb_explode,
                kephri_spotanims.explosion_three,
                kephri_spotanims.explosion_four,
            )

        const val FINAL_HITPOINTS = 80
        const val BASE_DEFENCE = 80
        const val MIN_DEFENCE = 60
        const val ATTACK_SPEED = 6
        const val FIRST_SPECIAL_AFTER = 3
        const val AUTOS_BETWEEN_SPECIALS = 5
        const val THROW_WARNING = 5
        const val AFTER_THROW = 8
        const val AFTER_WAKE = 7
        const val FIREBALL_FALL_DELAY = 3
        const val FIREBALL_MAX = 24
        const val AERIAL_FACTOR = 1.25
        const val DEATH_TICKS = 3
        val SLEEP_TICKS = listOf(54, 51)
        val SLEEP_TICKS_MEDIC = listOf(51, 48)
        val SLEEP_TICKS_MEDIC_LOW_PATH = listOf(51, 60)
        const val SWARM_WAIT = 3
        const val SWARM_FIRST_LONG_SLEEP = 5
        const val SWARM_FIRST = 6
        const val SWARM_HEAL_LOW = 0.08
        const val SWARM_HEAL_HIGH = 0.11
        val MEDIC_INTERVALS = listOf(12, 10, 8, 8)
        const val MEDIC_FIRST_EXTRA = 6
        const val BOMBER_FIRST = 7
        const val BOMBER_INTERVAL = 12
        const val BOMBER_FLIGHT = 4

        /** Eggs land 4 ticks after the throw and go off 15 later (TSPS, 135 samples). */
        const val EGG_LANDS = 4
        const val EGG_FUSE = 15
        const val EGG_EXPLODE_MAX = 11
        const val DUNG_FLOOR_HIT = 3.2
        const val HEAL_CAP = 1.15
        const val AGILE_MAX = 5
        const val AGILE_FLEE_RANGE = 3
        const val SHIELD_ALIVE_TICKS = 6
        const val SHIELD_DEAD_TICKS = 3
        const val SHIELD_BREAK_TICKS = 6
        const val SOLDIER_MAX = 17
        const val SOLDIER_SPEED = 7
        const val SOLDIER_FIRST_HEAL = 8
        const val SOLDIER_HEAL_TICKS = 6
        const val SOLDIER_HEAL_LOW = 0.015
        const val SOLDIER_HEAL_HIGH = 0.018
        const val SPITTER_MAX = 10
        const val SPITTER_RANGE = 10
        const val SPITTER_FIRST = 5
        const val SPITTER_SPEED = 3
        const val SPITTER_POISON = 6
        const val ARCANE_CHARGES = 9
        const val ARCANE_CHARGE_FIRST = 5
        const val ARCANE_CHARGE_TICKS = 3
        const val ARCANE_LAND_TICKS = 2
        const val ARCANE_FLIGHT = 115
        const val ARCANE_MAX = 66
        const val ARCANE_RELOCATE_DAMAGE = 39
    }
}
