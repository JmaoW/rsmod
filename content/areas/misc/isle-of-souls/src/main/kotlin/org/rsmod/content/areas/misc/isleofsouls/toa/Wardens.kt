package org.rsmod.content.areas.misc.isleofsouls.toa

import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varps
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid

typealias wardens_npcs = WardensNpcs

typealias wardens_locs = WardensLocs

typealias wardens_seqs = WardensSeqs

typealias wardens_spotanims = WardensSpotanims

object WardensNpcs : NpcReferences() {
    /** Osmumten before the fight: "Talk-to", "Begin". */
    val osmumten = find("toa_osmumten_wardens_vis")

    val obelisk_inactive = find("toa_wardens_p1_obelisk_npc_inactive")
    val obelisk = find("toa_wardens_p1_obelisk_npc")
    val obelisk_p2 = find("toa_wardens_p2_obelisk_npc")
    val energy = find("toa_wardens_energy")

    val elidinis_inactive = find("toa_warden_elidinis_phase1_inactive")
    val tumeken_inactive = find("toa_warden_tumeken_phase1_inactive")
    val elidinis_charging = find("toa_warden_elidinis_phase1")
    val tumeken_charging = find("toa_warden_tumeken_phase1")

    /** Phase two: weak to magic (praying melee and ranged), weak to ranged, and kneeling. */
    val elidinis_mage = find("toa_warden_elidinis_phase2_mage")
    val elidinis_range = find("toa_warden_elidinis_phase2_range")
    val elidinis_exposed = find("toa_warden_elidinis_phase2_exposed")
    val tumeken_mage = find("toa_warden_tumeken_phase2_mage")
    val tumeken_range = find("toa_warden_tumeken_phase2_range")
    val tumeken_exposed = find("toa_warden_tumeken_phase2_exposed")

    /** Phase three: fallen (the one not fought in phase two), the fight, and the skulls out. */
    val elidinis_fallen = find("toa_warden_elidinis_phase3_inactive")
    val tumeken_fallen = find("toa_warden_tumeken_phase3_inactive")
    val elidinis_final = find("toa_warden_elidinis_phase3")
    val tumeken_final = find("toa_warden_tumeken_phase3")
    val elidinis_charging_skulls = find("toa_warden_elidinis_phase3_charging")
    val tumeken_charging_skulls = find("toa_warden_tumeken_phase3_charging")
    val tumeken_death = find("toa_warden_p3_death_tumeken")
    val elidinis_death = find("toa_warden_p3_death_elidinis")

    val tumeken_core = find("toa_warden_tumeken_core")
    val elidinis_core = find("toa_warden_elidinis_core")
    val siphon = find("wardens_p3_orb_blue")

    val zebak_phantom = find("toa_wardens_zebak")
    val baba_phantom = find("toa_wardens_baba")
    val kephri_phantom = find("toa_wardens_kephri")
    val akkha_phantom = find("toa_wardens_akkha")
}

object WardensLocs : LocReferences() {
    val crystal = find("wardens_teleport")

    /** The crystal that rises once the final Warden falls (TSPS's id). */
    val final_crystal = find("toa_teleport_crystal_continue_wardens")
    val platform = find("toa_wardens_default_charging_platform")

    /** The charge platforms, one for each 5% (0-20). */
    val platforms = (0..20).map { find("toa_wardens_default_charging_platform_$it") }
    val elidinis_trap = find("toa_wardens_pyramid01")
    val tumeken_trap = find("toa_wardens_pyramid02")
    val elidinis_trap_load = find("toa_wardens_pyramid01_load")
    val tumeken_trap_load = find("toa_wardens_pyramid02_load")
    val siphon_block = find("invisible_type8_blocking")
}

object WardensSeqs : SeqReferences() {
    val osmumten_leave = find("ghost_update_normal_despawn")
    val obelisk_cast = find("fx_obelisk_wardens01_cast")
    val obelisk_idle = find("fx_obelisk_wardens01_charge")
    val obelisk_death = find("fx_obelisk_wardens02_death")
    val obelisk_open = find("fx_obelisk_wardens02_open")
    val obelisk_bomb = find("fx_obelisk_wardens02_bomb")
    val obelisk_close = find("fx_obelisk_wardens02_close")
    val obelisk_beam = find("fx_obelisk_wardens02_beam")
    val obelisk_sweep = find("fx_obelisk_wardens02_sweep")
    val obelisk_charging =
        listOf(
            find("fx_obelisk_wardens01_charge_part1"),
            find("fx_obelisk_wardens01_charge_part2"),
            find("fx_obelisk_wardens01_charge_part3"),
        )
    val trap_attack = find("toa_wardens01_pyramid_attack")
    val trap_leave = find("toa_wardens01_pyarmid_leave")
    val entomb = find("toa_wardens_entomb")
    val entomb_loop = find("toa_wardens_entomb_loop")
    val entomb_end = find("toa_wardens_entomb_end")
    val pushed = find("agilityarena_player_spikedback")
    val warden_special = find("npc_wardens_impact01")
    val warden_explode = find("npc_wardens_explosion01")
    val warden_revived = find("npc_wardens_wake02")
    val energy_move = find("zuk_proj")
    val energy_charge = find("fx_wardens_energy_death01")
    val awake = find("npc_wardens_wake01")
    val melee = find("npc_wardens_melee01")
    val kneel = find("npc_wardens_kneel01")
    val stand = find("npc_wardens_standup01")
    val throw_magic = find("npc_wardens_magic01")
    val throw_ranged = find("npc_wardens_ranged01")
    val death = find("npc_wardens_death01")
    val floor_slams =
        listOf(
            find("npc_wardens_attackleft01"),
            find("npc_wardens_attackleft02"),
            find("npc_wardens_attackright01"),
            find("npc_wardens_attackright02"),
            find("npc_wardens_attackcenter01"),
            find("npc_wardens_attackcenter02"),
        )
    val skull_send = find("npc_wardens_charge01")
    val skull_return = find("npc_wardens_stagger01")
    val skull_fail = find("npc_wardens_release01")
    val enraged = find("npc_wardens_enraged01")
    val enraging = find("npc_wardens_enraging01")
    val hidden = (1..5).map { find("spotanim_wardens01_death02_offset0$it") }
    val zebak_phantom = find("npc_zebak01_attack_ranged_enraged")
    val akkha_ranged = find("npc_akkha_attack_ranged_spear")
    val akkha_magic = find("npc_akkha_attack_magic_spear")
    val akkha_switch = find("npc_akkha_attack_magic_02_spear")
    val baba_phantom = find("npc_baba_attack_melee")
    val kephri_phantom = find("npc_kephri_attack_magic_radial")
}

object WardensSpotanims : SpotanimReferences() {
    val special_traps = find("spotanim_wardens01_magic01_activate01")
    val special_ball = find("spotanim_wardens01_magic02_activate01")
    val warden_death = find("spotanim_wardens01_explosion01_explode01")
    val warden_legs = find("spotanim_wardens01_explosion01_idle01")
    val warden_revive = find("spotanim_wardens01_wakeup02")
    val ball_land = find("tob_sotetseg_sharedattack_impact")
    val core_explode = find("vfx_scarab_explosion02")
    val lightning_warn = find("wardens_lightning_warn")
    val darkness_warn = find("wardens_darkness_warn")
    val burn_warn = find("wardens_burn_warn")
    val wheel_start = find("spotanim_amascut01_strike01_highlight01")
    val wheel_end = find("spotanim_amascut01_strike01")
    val incoming = find("gargboss_debris_shadow_120")
    val isolation = find("spotanim_wardens01_dronestrike01_fire01")
    val imprison_miss = find("toa_wardens_entomb_miss")
    val path = find("obelisk_explode_energy")
    val explosion = find("vfx_scarab_explosion03")
    val floor =
        listOf(
            find("spotanim_wardens01_undertile01_explode01"),
            find("spotanim_wardens01_undertile01_explode02"),
            find("spotanim_wardens01_undertile01_explode03"),
            find("spotanim_wardens01_undertile01_explode04"),
        )
    val thunder_incoming = find("gargboss_debris_shadow_90")
    val lightning = find("wardens_lightning")
    val zebak_magic = find("fireblast_impact")
    val zebak_ranged = find("darkbow_smoke_arrow_impact")
    val rubble = find("toa_baba_rock_fall")
    val elidinis_ball = find("spotanim_wardens_phase01_ball02")
    val tumeken_ball = find("spotanim_wardens_phase01_ball01")
    val core = find("projectile_warden_elidinis_core")
    val skull_bomb = find("fx_wardens_bomb02")
    val magic = find("fx_wardens_bomb01")
    val ranged = find("projectile_warden_ranged01")
    val imprison = find("toa_wardens_entomb_travel")
    val divine_melee = find("toa_wardens_prayer_melee_travel")
    val divine_magic = find("toa_wardens_prayer_magic_travel")
    val divine_ranged = find("toa_wardens_prayer_ranged_travel")
    val siphon = find("fx_wardens_charging01")
    val skull = find("fx_wardens_bomb03")
    val floor_removal = find("spotanim_wardens_tiles01")
    val zebak_magic_rise = find("zebak_mage_projanim_initial")
    val zebak_ranged_rise = find("zebak_range_projanim_initial")
    val zebak_magic_split = find("zebak_mage_projanim_split")
    val zebak_ranged_split = find("zebak_ranged_fragment01")
    val akkha_magic = find("akkha_magic_travel")
    val akkha_ranged = find("akkha_ranged_travel")
    val kephri_launch = find("vorkath_area_travel")
    val kephri_bomb = find("vorkath_area_travel_small")
    val kephri_explode = find("vfx_scarab_explosion02")
}

/** The two Wardens, the side each stands on and the way each faces: in, at the other (TSPS). */
enum class Warden(val spot: CoordGrid, val orbSpawn: CoordGrid, val facing: Direction) {
    Elidinis(CoordGrid(3792, 5152, 1), CoordGrid(3806, 5154, 1), Direction.East),
    Tumeken(CoordGrid(3820, 5152, 1), CoordGrid(3810, 5154, 1), Direction.West);

    val other: Warden
        get() = if (this == Elidinis) Tumeken else Elidinis
}

/**
 * Shared bits of the two Wardens rooms: flat tile damage that the raid level scales, protection
 * prayers switched off, and a shove off a tile.
 */
abstract class WardensRuntimeBase(env: ToaRoomEnv, raid: ToaRaid, room: ToaRoom) :
    ToaRoomRuntime(env, raid, room) {
    /** Unblockable tile damage, scaled for the raid level, plus up to [spread] more. */
    fun tileHit(player: Player, base: Int, spread: Int = 0) {
        hurtFlat(player, maxHit(base) + if (spread > 0) env.random.of(spread + 1) else 0)
    }

    /** Unblockable tile damage between [low] and [high], both scaled for the raid level. */
    fun rangeHit(player: Player, low: Int, high: Int) {
        val top = maxHit(high)
        hurtFlat(player, env.random.of(minOf(maxHit(low), top), top))
    }

    fun disablePrayers(player: Player) {
        for (varbit in
            listOf(
                varbits.protect_from_melee,
                varbits.protect_from_missiles,
                varbits.protect_from_magic,
            )) {
            VarPlayerIntMapSetter.set(player, varbit, 0)
        }
        player.overheadIcon = null
        player.mes("<col=ff3045>Your protection prayers have been disabled!</col>")
    }

    /** Pushes [player] off their tile to the nearest free one, one or two tiles away. */
    fun shove(player: Player) {
        val at = raid.realOf(player.coords) ?: return
        for (radius in 1..2) {
            for (dx in -radius..radius) {
                for (dz in -radius..radius) {
                    if (abs(dx) != radius && abs(dz) != radius) {
                        continue
                    }
                    val tile = at.translate(dx, dz)
                    if (walkable(tile) && room.inChallenge(tile)) {
                        player.anim(wardens_seqs.pushed)
                        knockback(player, tile, cycles = 30)
                        return
                    }
                }
            }
        }
    }

    fun standingOn(player: Player, real: CoordGrid): Boolean = raid.realOf(player.coords) == real

    fun chebyshev(a: CoordGrid, b: CoordGrid): Int = max(abs(a.x - b.x), abs(a.z - b.z))
}

/**
 * The Wardens, first room (Amascut's Promise). Osmumten waits until everyone chooses "Begin" (or
 * two minutes after the first does). Phase one: the obelisk is attacked while charging orbs flow to
 * the two Wardens' platforms (a player standing on an orb takes it, for 3 damage); a full platform
 * calls rotating blades or an energy ball (spread out for Elidinis, stack for Tumeken). Phase two:
 * the more charged Warden fights, praying melee and one other style; breaking its shield exposes
 * its core, whose damage passes through five-fold, while the obelisk casts beams, skull bombs and
 * the wheel in turn. Its fall sends the party to the final room.
 *
 * The wiki gives the phases, the 3 per orb, the alternating specials and how the balls punish
 * spacing, the phase-two prayers and specials, the shield (140) and core rules, the core exposure
 * times. TSPS (Near-Reality) gives the tiles (generated into [WardensData]), the timings and the
 * damage numbers.
 */
class WardensRuntime(env: ToaRoomEnv, raid: ToaRaid) :
    WardensRuntimeBase(env, raid, ToaRoom.WardensFirst) {
    private class Orb(val npc: Npc, val path: List<CoordGrid>, val warden: Warden) {
        var index = 0
        var charged = false
    }

    private class WardenState(val warden: Warden) {
        var npc: Npc? = null
        /** The platform's charge in hundredths of a percent. */
        var hundredths = 0
        val percent: Int
            get() = hundredths / 100

        var chargeTicks = 3
        var fullCharges = 0
        var legs = false
    }

    /** 0 the obelisk, 1 the Warden, 2 on the way to the final room. */
    var phase = 0
        private set

    var obelisk: Npc? = null
        private set

    /** The Warden fighting in phase two, and which one it is. */
    var fighting: Npc? = null
        private set

    var fightingWarden: Warden? = null
        private set

    var core: Npc? = null
        private set

    /** The tests turn the Warden's own attacks off to work on one rule at a time. */
    var fightEnabled = true

    private var osmumten: Npc? = null
    private val ready = HashSet<Int>()
    private var readyDeadline = -1
    private val orbs = ArrayList<Orb>()
    private val orbIndex = IntArray(2)
    private var orbTicks = 2
    private val states = Warden.entries.associateWith { WardenState(it) }
    private val trapsLive = BooleanArray(2)
    private val stoned = HashMap<Int, Int>()
    private var down = false
    private var canAttack = false

    /** Whether hits reach the shield: 16 ticks after the Warden rises, 4 after it stands (TSPS). */
    private var hittable = false
    private var shieldHp = 0

    /** The last tick a hit got through to the shield; left alone, the shield slowly comes back. */
    private var lastShieldHit = 0
    private var realHp = 0
    private var realTotal = 0
    private var magicForm = true
    private var nextAttack = 0
    private var canDoSpecial = false
    private var downCycles = 0

    /**
     * The obelisk in phase two: the ticks of its three charging stages, how far through them it is,
     * whether an attack is running or it is paused (the core is out), the next attack, and a token
     * that a stopped attack's scheduled steps check.
     */
    private var obeliskStages = IntArray(0)
    private var obeliskElapsed = 0
    private var obeliskBusy = false
    private var obeliskPaused = false
    private var obeliskAttack = 0
    private var obeliskToken = 0

    val isDown: Boolean
        get() = down

    fun percentOf(warden: Warden): Int = states.getValue(warden).percent

    fun isStoned(player: Player): Boolean = (stoned[player.accountId] ?: -1) > now

    // Lifecycle
    // ---------------------------------------------------------------------------------------

    override fun build() {
        phase = 0
        ready.clear()
        readyDeadline = -1
        down = false
        canAttack = false
        hittable = false
        fighting = null
        fightingWarden = null
        core = null
        osmumten =
            spawn(
                wardens_npcs.osmumten,
                OSMUMTEN_SPOT,
                scale = false,
                points = 0.0,
                facing = Direction.South,
            )
        obelisk =
            spawn(
                wardens_npcs.obelisk_inactive,
                OBELISK_SPOT,
                points = ToaPoints.Multiplier.OBELISK,
            )
        for (state in states.values) {
            state.hundredths = 0
            state.chargeTicks = 3
            state.fullCharges = 0
            state.legs = false
            val type =
                if (state.warden == Warden.Elidinis) wardens_npcs.elidinis_inactive
                else wardens_npcs.tumeken_inactive
            state.npc =
                spawn(
                    type,
                    state.warden.spot,
                    scale = false,
                    points = 0.0,
                    facing = state.warden.facing,
                )
            setPlatform(state)
        }
    }

    private fun setPlatform(state: WardenState) {
        val stage = (state.percent / 5).coerceIn(0, 20)
        swapLoc(
            state.warden.spot,
            listOf(wardens_locs.platform) + wardens_locs.platforms,
            wardens_locs.platforms[stage],
        )
    }

    override fun onIdle() {
        if (readyDeadline > 0 && now >= readyDeadline) {
            start()
        }
    }

    /**
     * Osmumten's "Begin": the fight starts once every player in the room is ready. Returns the box
     * the player then sees (TSPS's captures): the two-minute notice on a new ready-up, the short
     * one on a repeat, nothing when the fight starts.
     */
    fun setReady(player: Player): String? {
        if (stage != Stage.Idle) {
            return null
        }
        val fresh = ready.add(player.accountId)
        if (readyDeadline < 0) {
            readyDeadline = now + READY_TIMEOUT
        }
        val inRoom = roomPlayers()
        val count = inRoom.count { it.accountId in ready }
        if (count >= inRoom.size) {
            start()
            return null
        }
        if (!fresh) {
            return READY_WAITING
        }
        for (other in inRoom) {
            other.mes("$count/${inRoom.size} party members are now ready.")
        }
        return READY_NOTICE
    }

    override fun onStart() {
        readyDeadline = -1
        sound(toa_synths.wardens_start, roomPlayers())
        osmumten?.let { npc ->
            npc.anim(wardens_seqs.osmumten_leave)
            osmumten = null
            later(ticksOf(wardens_seqs.osmumten_leave)) { despawn(npc) }
        }
        obelisk?.let {
            it.transmog(env.npcTypes[wardens_npcs.obelisk], Int.MAX_VALUE)
            bossBar = it
        }
        states
            .getValue(Warden.Elidinis)
            .npc
            ?.transmog(env.npcTypes[wardens_npcs.elidinis_charging], Int.MAX_VALUE)
        states
            .getValue(Warden.Tumeken)
            .npc
            ?.transmog(env.npcTypes[wardens_npcs.tumeken_charging], Int.MAX_VALUE)
    }

    override fun onReset() {
        for (npc in npcs.toList()) {
            despawn(npc)
        }
        orbs.clear()
        stoned.clear()
        restoreLocs()
        clear()
        build()
    }

    // Hits
    // --------------------------------------------------------------------------------------------

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (source != null && isStoned(source)) {
            hit.damage = 0
            return
        }
        when {
            npc === obelisk -> {
                if (phase != 0) {
                    hit.damage = 0
                } else if (hit.damage >= npc.hitpoints) {
                    hit.damage = npc.hitpoints - 1
                    later(0) { startWardenPhase() }
                }
            }
            npc === fighting -> {
                if (down || !hittable) {
                    hit.damage = 0
                    return
                }
                // Only the style its form does not pray against breaks the shield, and every hit
                // lands (wiki: 100% accuracy on the shield). The engine has already rolled
                // accuracy, so a miss is turned into a hit of 1 up to the player's max hit. How the
                // real game scales that damage with accuracy bonuses is not published.
                val wanted = if (magicForm) HitType.Magic else HitType.Ranged
                if (hit.type != wanted) {
                    // The prayed-against styles still get the part that combat mastery passive 6
                    // (prayer penetration) lets through.
                    val through = source?.let(env.masteries::prayerPenetration) ?: 0
                    hit.damage = hit.damage * through / 100
                    if (hit.damage > 0) {
                        lastShieldHit = now
                    }
                    if (hit.damage >= npc.hitpoints) {
                        hit.damage = npc.hitpoints - 1
                        later(0) { wardenDown() }
                    }
                    return
                }
                if (hit.damage <= 0 && source != null) {
                    val max = source.vars[varps.com_maxhit]
                    if (max > 0) {
                        hit.damage = env.random.of(1, max)
                    }
                }
                if (hit.damage > 0) {
                    lastShieldHit = now
                }
                if (hit.damage >= npc.hitpoints) {
                    hit.damage = npc.hitpoints - 1
                    later(0) { wardenDown() }
                }
            }
            npc === core -> {
                // Players always land their max hit on the core with melee (wiki).
                if (source != null && hit.type == HitType.Melee) {
                    hit.damage = max(hit.damage, source.vars[varps.com_maxhit])
                }
                // The Warden takes the damage as the hit lands (see landing), once everything that
                // changes a queued hit has had its say: the points are what it should pass on.
                val warden = fighting
                val owed = minOf(hit.damage * CORE_MULTIPLIER, realHp.coerceAtLeast(0))
                if (source != null && warden != null && down && owed > 0) {
                    damageDealt(source, warden, owed)
                }
                // The hitsplat shows the whole hit, however big: the core is topped up as it lands
                // (see landing), so it never dies and nobody's attack on it stops.
            }
        }
    }

    /**
     * A hit landing on the core passes to the kneeling Warden five-fold (see [coreHit]). It is
     * taken here, as the hit lands, so it is the hit's final damage, after anything that changed it
     * once it was queued. The core holds the Warden's real health, so it never runs out before the
     * Warden does (a dead core would end everyone's attack on it).
     */
    override fun landing(npc: Npc, hit: Hit, damage: Int): Int {
        if (npc !== core) {
            return landingDamage(npc, damage)
        }
        val dealt = coreHit(damage)
        // The core shows the Warden's real health (its own bar and the boss bar alike): what is
        // left once this hit is through, which the hit then takes it down to.
        npc.hitpoints = (realHp.coerceAtLeast(0) + damage).coerceAtMost(npc.baseHitpointsLvl)
        val warden = fighting
        if (warden != null && dealt > 0) {
            val passed = dealt.coerceAtMost(Hitmark.DAMAGE_BIT_MASK.toInt())
            warden.showHitmark(hit.hitmark.copy(damage = passed))
        }
        return damage
    }

    /**
     * Hits are trimmed when they are queued, so two in flight at once (two players, a multi-hit
     * special) can still take the last hitpoint: the obelisk then falls as it would have from the
     * one that should have killed it, and the Warden goes down, instead of either standing on at no
     * health where nobody can attack it.
     */
    override fun hitpointsGone(npc: Npc) {
        if (npc.hitpoints < 1) {
            npc.hitpoints = if (npc === core) realHp.coerceAtLeast(1) else 1
        }
        when {
            npc === obelisk && phase == 0 -> startWardenPhase()
            npc === fighting -> wardenDown()
        }
    }

    // The tick
    // ----------------------------------------------------------------------------------------

    override fun onTick() {
        tickStoned()
        when (phase) {
            0 -> {
                tickOrbSpawns()
                moveOrbs()
                chargeWardens()
                checkTraps()
            }
            1 -> {
                tickObelisk()
                tickFighting()
                for (state in states.values) {
                    if (state.legs) {
                        state.npc?.spotanim(wardens_spotanims.warden_legs)
                    }
                }
            }
        }
    }

    private fun tickStoned() {
        for ((id, until) in stoned.toList()) {
            val player = roomPlayers().firstOrNull { it.accountId == id }
            if (player == null) {
                stoned.remove(id)
                continue
            }
            val left = until - now
            if (left > 0) {
                player.abortRoute()
                player.anim(if (left <= 6) wardens_seqs.entomb_loop else wardens_seqs.entomb)
                continue
            }
            player.anim(wardens_seqs.entomb_end)
            stoned.remove(id)
        }
    }

    // Phase one
    // ----------------------------------------------------------------------------------------

    private fun tickOrbSpawns() {
        if (orbTicks <= 0 || --orbTicks % 2 != 0) {
            return
        }
        for (warden in Warden.entries) {
            val paths = ORB_PATHS.getValue(warden)
            val path = walkTiles(warden.orbSpawn, paths[orbIndex[warden.ordinal]])
            orbIndex[warden.ordinal] = (orbIndex[warden.ordinal] + 1) % paths.size
            // The orbs set off away from their warden (TSPS), the other way to the warden's face.
            val npc =
                spawn(
                    wardens_npcs.energy,
                    warden.orbSpawn,
                    scale = false,
                    points = 0.0,
                    facing = warden.other.facing,
                    passThrough = true,
                )
            orbs += Orb(npc, path, warden)
        }
        if (orbTicks <= 0) {
            obelisk?.anim(wardens_seqs.obelisk_cast)
            orbTicks = 4
        }
    }

    private fun moveOrbs() {
        for (orb in orbs.toList()) {
            if (orb.charged) {
                orbs.remove(orb)
                despawn(orb.npc)
                continue
            }
            if (orb.index >= orb.path.size) {
                // Most of a Warden's charge comes down the troughs, so blocking orbs holds its
                // special back a good deal without stopping it (wiki: blocking "will significantly
                // reduce, although not prevent" the energy gain). The split is a guess; unblocked
                // the total is what it was (3% every two ticks).
                charge(
                    states.getValue(orb.warden),
                    if (raid.settings.isActive(Inv.ANCIENT_HASTE)) ORB_CHARGE_HASTE else ORB_CHARGE,
                )
                orb.npc.anim(wardens_seqs.energy_charge)
                orb.charged = true
                continue
            }
            val here = raid.realOf(orb.npc.coords)
            val victim = challengePlayers().firstOrNull { here != null && standingOn(it, here) }
            if (victim != null) {
                // A player who blocks an orb takes 3 (wiki).
                hurtFlat(victim, ORB_DAMAGE)
                orbs.remove(orb)
                despawn(orb.npc)
                continue
            }
            orb.npc.walk(raid.regionOf(orb.path[orb.index++]))
        }
    }

    private fun chargeWardens() {
        for (state in states.values) {
            if (state.chargeTicks > 0) {
                state.chargeTicks--
                continue
            }
            val haste = raid.settings.isActive(Inv.ANCIENT_HASTE)
            charge(state, if (haste) PASSIVE_CHARGE_HASTE else PASSIVE_CHARGE)
        }
    }

    /** A full platform fires the Warden's special: blades and the energy ball in turn (wiki). */
    private fun charge(state: WardenState, amount: Int) {
        val npc = state.npc ?: return
        if (phase != 0) {
            return
        }
        state.hundredths = minOf(10_000, state.hundredths + amount)
        if (state.hundredths < 10_000) {
            setPlatform(state)
            return
        }
        npc.anim(wardens_seqs.warden_special)
        if (state.fullCharges % 2 == 0) {
            npc.spotanim(wardens_spotanims.special_traps)
            sendTraps(state.warden)
        } else {
            npc.spotanim(wardens_spotanims.special_ball)
            sendBall(state)
        }
        state.fullCharges++
        state.hundredths = 0
        state.chargeTicks = AFTER_SPECIAL
        setPlatform(state)
    }

    private fun totalCharged(state: WardenState): Int = state.fullCharges * 100 + state.percent

    private fun sendTraps(warden: Warden) {
        val tiles =
            if (warden == Warden.Elidinis) WardensData.elidinis_traps else WardensData.tumeken_traps
        val load =
            if (warden == Warden.Elidinis) wardens_locs.elidinis_trap_load
            else wardens_locs.tumeken_trap_load
        val trap =
            if (warden == Warden.Elidinis) wardens_locs.elidinis_trap else wardens_locs.tumeken_trap
        later(2) { tiles.forEach { placeLoc(it, load, LocShape.CentrepieceStraight, LocAngle[0]) } }
        later(3) {
            tiles.forEach { placeLoc(it, trap, LocShape.CentrepieceStraight, LocAngle[0]) }
            sound(toa_synths.wardens_trap_land)
        }
        later(5) { trapsLive[warden.ordinal] = true }
        later(6) { tiles.forEach { animLoc(it, trap, wardens_seqs.trap_attack) } }
        later(10) {
            tiles.forEach { animLoc(it, trap, wardens_seqs.trap_leave) }
            trapsLive[warden.ordinal] = false
        }
        later(12) { tiles.forEach { removeLoc(it) } }
    }

    private fun checkTraps() {
        for (warden in Warden.entries) {
            if (!trapsLive[warden.ordinal]) {
                continue
            }
            val tiles =
                if (warden == Warden.Elidinis) WardensData.elidinis_traps
                else WardensData.tumeken_traps
            for (player in challengePlayers()) {
                val at = raid.realOf(player.coords) ?: continue
                if (tiles.any { at.x in it.x..it.x + 2 && at.z in it.z..it.z + 2 }) {
                    tileHit(player, TRAP_DAMAGE, 2)
                }
            }
        }
    }

    /** Elidinis' ball punishes standing beside others; Tumeken's punishes standing apart (wiki). */
    private fun sendBall(state: WardenState) {
        val npc = state.npc ?: return
        val players = challengePlayers()
        if (players.isEmpty()) {
            return
        }
        val elidinis = state.warden == Warden.Elidinis
        for (player in players) {
            player.mes(
                (if (elidinis) "<col=3366ff>" else "<col=ff8e32>") +
                    "A large ball of energy is shot your way...</col>"
            )
            player.soundSynth(
                if (elidinis) toa_synths.wardens_elidinis_ball else toa_synths.wardens_tumeken_ball
            )
            val from = raid.realOf(npc.coords)?.translate(2, 2) ?: continue
            val to = raid.realOf(player.coords) ?: continue
            projectile(
                from,
                to,
                if (elidinis) wardens_spotanims.elidinis_ball else wardens_spotanims.tumeken_ball,
                toa_projanims.orb,
            )
        }
        later(BALL_TICKS) {
            if (phase != 0) {
                return@later
            }
            val targets = challengePlayers().filter { it in players }
            val solo = teamSize <= 1
            for (player in targets) {
                player.spotanim(wardens_spotanims.ball_land)
                player.soundSynth(toa_synths.wardens_ball_land)
                val at = raid.realOf(player.coords) ?: continue
                val near =
                    targets.count { other ->
                        val there = raid.realOf(other.coords) ?: return@count false
                        other !== player && chebyshev(there, at) <= 1
                    }
                // TSPS's fit of the captures: Elidinis' ball hits once more for each player
                // beside you; Tumeken's is a pool, growing with the party, cut to a third for each.
                if (elidinis) {
                    val base = maxHit(if (solo) ELIDINIS_BALL_SOLO else ELIDINIS_BALL_PARTY)
                    repeat(near + 1) { hurtFlat(player, base) }
                } else {
                    val pool =
                        maxHit(TUMEKEN_BALL) * (1.0 + TUMEKEN_BALL_PER_EXTRA * (teamSize - 1))
                    var damage = pool
                    repeat(near) { damage /= 3.0 }
                    hurtFlat(player, damage.toInt())
                }
            }
        }
    }

    // Phase two
    // ----------------------------------------------------------------------------------------

    /** The obelisk falls: the more charged Warden rises to fight, the other collapses (wiki). */
    fun startWardenPhase() {
        if (phase != 0) {
            return
        }
        phase = 1
        obelisk?.let {
            it.transmog(env.npcTypes[wardens_npcs.obelisk_p2], Int.MAX_VALUE)
            it.anim(wardens_seqs.obelisk_idle)
        }
        for (orb in orbs) {
            despawn(orb.npc)
        }
        orbs.clear()
        val elidinisFights =
            totalCharged(states.getValue(Warden.Elidinis)) >
                totalCharged(states.getValue(Warden.Tumeken))
        val warden = if (elidinisFights) Warden.Elidinis else Warden.Tumeken
        fightingWarden = warden
        raid.finalWarden = warden.other
        bossBar = null
        // It charges from the start of the phase, beginning on a random one of its attacks (TSPS).
        obeliskAttack = env.random.of(OBELISK_ATTACKS)
        obeliskPaused = false
        obeliskToken++
        startCharging(first = true)
        downCycles = 0
        canDoSpecial = false
        later(1) { raiseWarden(warden) }
    }

    private fun mageForm(warden: Warden): NpcType =
        if (warden == Warden.Elidinis) wardens_npcs.elidinis_mage else wardens_npcs.tumeken_mage

    private fun rangeForm(warden: Warden): NpcType =
        if (warden == Warden.Elidinis) wardens_npcs.elidinis_range else wardens_npcs.tumeken_range

    private fun exposedForm(warden: Warden): NpcType =
        if (warden == Warden.Elidinis) wardens_npcs.elidinis_exposed
        else wardens_npcs.tumeken_exposed

    private fun raiseWarden(warden: Warden) {
        val alive = states.getValue(warden)
        val fallen = states.getValue(warden.other)
        // Elidinis first prays against ranged (weak to magic), Tumeken against magic (wiki).
        magicForm = warden == Warden.Elidinis
        alive.npc?.let(::despawn)
        alive.npc = null
        restoreLocs()
        val npc =
            spawn(
                if (magicForm) mageForm(warden) else rangeForm(warden),
                warden.spot,
                points = ToaPoints.Multiplier.WARDENS_P2,
                facing = warden.facing,
            )
        fighting = npc
        npc.anim(wardens_seqs.awake)
        shieldHp = npc.hitpoints
        realTotal = ToaScaling.coreHitpoints(EXPOSED_HITPOINTS, raid.raidLevel, teamSize)
        realHp = realTotal
        down = false
        canAttack = false
        fallen.npc?.let {
            it.transmog(
                env.npcTypes[
                        if (warden.other == Warden.Elidinis) wardens_npcs.elidinis_fallen
                        else wardens_npcs.tumeken_fallen],
                Int.MAX_VALUE,
            )
            it.anim(wardens_seqs.warden_explode)
            it.spotanim(wardens_spotanims.warden_death)
        }
        for (player in roomPlayers()) {
            player.mes(
                if (warden == Warden.Elidinis) {
                    "<col=3366ff>As Tumeken's Warden falls, Elidinis' Warden powers up!</col>"
                } else {
                    "<col=ff8e32>As Elidinis' Warden falls, Tumeken's Warden powers up!</col>"
                }
            )
        }
        bossBar = npc
        hittable = false
        // TSPS's capture (rec 14 3631-3735): the fallen Warden's legs at 10, the walk at 14, open
        // to
        // hits at 16, its first attack at 23.
        later(10) { fallen.legs = true }
        later(14) {
            val sw = raid.realOf(npc.coords) ?: return@later
            npc.walk(raid.regionOf(sw.translate(if (warden == Warden.Elidinis) 5 else -6, 0)))
        }
        later(16) {
            hittable = true
            lastShieldHit = now
        }
        later(23) {
            canAttack = true
            lastShieldHit = now
            nextAttack = now
        }
    }

    private fun wardenMax(): Int =
        if (fightingWarden == Warden.Tumeken) MAX_TUMEKEN else MAX_ELIDINIS

    /** The Warden's turn: an occasional slam up close, otherwise bolts, divine throws or stone. */
    private fun tickFighting() {
        val npc = fighting ?: return
        tickShieldRegen(npc)
        if (!canAttack || down || !fightEnabled || now < nextAttack) {
            return
        }
        nextAttack = now + if (fightingWarden == Warden.Tumeken) TUMEKEN_SPEED else ELIDINIS_SPEED
        val players = challengePlayers()
        val centre = raid.realOf(npc.coords)?.translate(2, 2) ?: return
        val target =
            players.minByOrNull { chebyshev(centre, raid.realOf(it.coords) ?: centre) } ?: return
        npc.facePlayer(target)
        val gapToTarget = gap(npc, target.coords)
        if (gapToTarget <= 1 && env.random.of(4) == 0) {
            npc.anim(wardens_seqs.melee)
            strike(
                npc,
                target,
                NpcAttack(NpcAttackStyle.Melee, maxHit = wardenMax()),
                through = WARDEN_THROUGH,
                playAnim = false,
            )
            return
        }
        // Tumeken's Warden closes in; Elidinis' stops a few tiles short (wiki).
        val keep = if (fightingWarden == Warden.Tumeken) 1 else 4
        if (gapToTarget > keep) {
            stepToward(npc, target.coords)
        }
        if (canDoSpecial && env.random.of(6) == 0) {
            canDoSpecial = false
            npc.anim(wardens_seqs.throw_magic)
            // Above 55% its health it throws divine projectiles, below it imprisons (wiki); they
            // leave 2 ticks after the throw (TSPS's capture).
            val divine = realHp * 100 > realTotal * 55
            later(2) {
                if (canAttack && !down) {
                    if (divine) sendDivine(npc) else sendImprisonment(npc)
                }
            }
            return
        }
        val magic = env.random.of(2) == 0
        npc.anim(if (magic) wardens_seqs.throw_magic else wardens_seqs.throw_ranged)
        // The bolts leave 2 ticks after the throw and land 3 later (TSPS's capture, rec 14).
        later(2) {
            if (fighting !== npc || !canAttack || down) {
                return@later
            }
            for (player in challengePlayers().filter { it in players }) {
                val to = raid.realOf(player.coords) ?: continue
                val from = raid.realOf(npc.coords)?.translate(2, 2) ?: continue
                projectile(
                    from,
                    to,
                    if (magic) wardens_spotanims.magic else wardens_spotanims.ranged,
                    toa_projanims.heavy,
                    flight = ATTACK_FLIGHT,
                )
                strike(
                    npc,
                    player,
                    NpcAttack(
                        if (magic) NpcAttackStyle.Magic else NpcAttackStyle.Ranged,
                        maxHit = wardenMax(),
                        hitDelay = 3,
                    ),
                    through = WARDEN_THROUGH,
                    playAnim = false,
                )
            }
        }
        canDoSpecial = true
    }

    /** Every protection prayer drops; only re-praying the right one in time stops the hit. */
    private fun sendDivine(npc: Npc) {
        val kind = env.random.of(3)
        val synth =
            when (kind) {
                0 -> toa_synths.wardens_divine_melee
                1 -> toa_synths.wardens_divine_magic
                else -> toa_synths.wardens_divine_ranged
            }
        val (spot, message, prayer) =
            when (kind) {
                0 ->
                    Triple(
                        wardens_spotanims.divine_melee,
                        "<col=ff3045>The warden throws an arcane scimitar.</col>",
                        varbits.protect_from_melee,
                    )
                1 ->
                    Triple(
                        wardens_spotanims.divine_magic,
                        "<col=a53fff>The warden launches an arcane spell.</col>",
                        varbits.protect_from_magic,
                    )
                else ->
                    Triple(
                        wardens_spotanims.divine_ranged,
                        "<col=229628>The warden fires an arcane arrow.</col>",
                        varbits.protect_from_missiles,
                    )
            }
        val players = challengePlayers()
        for (player in players) {
            val from = raid.realOf(npc.coords)?.translate(2, 2) ?: continue
            val to = raid.realOf(player.coords) ?: continue
            projectile(from, to, spot, toa_projanims.heavy, flight = DIVINE_FLIGHT)
            disablePrayers(player)
            player.mes(message)
            player.soundSynth(synth)
        }
        later(4) {
            if (!canAttack) {
                return@later
            }
            for (player in challengePlayers().filter { it in players }) {
                if (player.vars[prayer] != 1) {
                    tileHit(player, wardenMax(), 10)
                }
            }
        }
    }

    private fun sendImprisonment(npc: Npc) {
        val tiles = LinkedHashSet<CoordGrid>()
        for (player in challengePlayers()) {
            raid.realOf(player.coords)?.let { tiles += it }
        }
        for (tile in tiles) {
            val from = raid.realOf(npc.coords)?.translate(2, 2) ?: continue
            projectile(from, tile, wardens_spotanims.imprison, toa_projanims.heavy, IMPRISON_FLIGHT)
            graphic(wardens_spotanims.incoming, tile)
        }
        later(4) {
            if (!canAttack) {
                return@later
            }
            for (tile in tiles) {
                val victims = challengePlayers().filter { standingOn(it, tile) }
                if (victims.isEmpty()) {
                    graphic(wardens_spotanims.imprison_miss, tile)
                }
                for (victim in victims) {
                    entomb(victim)
                }
            }
        }
    }

    /** Entombed: no moving or attacking for a while, but prayers and food still work (wiki). */
    private fun entomb(player: Player) {
        player.mes("<col=ff3045>You've been entombed in stone!</col>")
        player.soundSynth(toa_synths.wardens_entombed)
        player.anim(wardens_seqs.entomb)
        player.abortRoute()
        stoned[player.accountId] = now + ENTOMB_TICKS
    }

    /**
     * Left alone, the Warden slowly restores its shield (wiki). The wiki gives no numbers: here
     * TSPS's 1% every 5 ticks, starting 20 ticks after the last hit got through.
     */
    private fun tickShieldRegen(npc: Npc) {
        if (!canAttack || down || npc.hitpoints >= npc.baseHitpointsLvl) {
            return
        }
        val idle = now - lastShieldHit
        if (idle < SHIELD_REGEN_DELAY || (idle - SHIELD_REGEN_DELAY) % SHIELD_REGEN_EVERY != 0) {
            return
        }
        val amount = (npc.baseHitpointsLvl * SHIELD_REGEN_PERCENT / 100).coerceAtLeast(1)
        npc.healHitpoints(amount)
    }

    /**
     * The shield breaks: the Warden kneels, and 5 ticks later throws out its core, which lands 2
     * after that (TSPS's capture, rec 14 3737-3766). The obelisk's attack stops and it pauses.
     */
    private fun wardenDown() {
        val npc = fighting ?: return
        val warden = fightingWarden ?: return
        if (down || !canAttack) {
            return
        }
        npc.anim(wardens_seqs.kneel)
        npc.resetMovement()
        canAttack = false
        hittable = false
        downCycles++
        stopObeliskAttack()
        later(6) { obeliskPaused = true }
        later(5) {
            down = true
            npc.transmog(env.npcTypes[exposedForm(warden)], Int.MAX_VALUE)
            npc.baseHitpointsLvl = realTotal
            npc.hitpoints = realHp
            val centre = raid.realOf(npc.coords)?.translate(2, 2) ?: return@later
            // Three tiles from its middle towards the nearest player (TSPS, about 40 kneels).
            val target =
                challengePlayers().minByOrNull {
                    chebyshev(centre, raid.realOf(it.coords) ?: centre)
                }
            val at = target?.let { raid.realOf(it.coords) }
            val dx = if (at != null) Integer.signum(at.x - centre.x) else 0
            val dz = if (at != null) Integer.signum(at.z - centre.z) else -1
            val coreTile = freeTileNear(centre.translate(dx * 3, dz * 3))
            projectile(
                centre,
                coreTile,
                wardens_spotanims.core,
                toa_projanims.splash,
                flight = 0..60,
                heights = 95 to 12,
            )
            later(2) { spawnCore(coreTile) }
        }
    }

    private fun freeTileNear(real: CoordGrid): CoordGrid {
        for (radius in 0 until 10) {
            for (dx in -radius..radius) {
                for (dz in -radius..radius) {
                    val tile = real.translate(dx, dz)
                    if (walkable(tile) && room.inChallenge(tile)) {
                        return tile
                    }
                }
            }
        }
        return real
    }

    /** How long the core stays out, by the Warden's health when it comes out (wiki). */
    private fun coreDuration(): Int {
        val total = realTotal.coerceAtLeast(1)
        return when {
            realHp * 100 > total * 80 -> 21
            realHp * 100 > total * 60 -> 29
            else -> 37
        }
    }

    /**
     * The core: it holds the Warden's real health (its hits pass on five-fold, see [coreHit]), so
     * its own bar shows how the Warden stands. It goes back a tick after its time is up.
     */
    private fun spawnCore(tile: CoordGrid) {
        val warden = fightingWarden ?: return
        if (!down) {
            return
        }
        val type =
            if (warden == Warden.Elidinis) wardens_npcs.elidinis_core else wardens_npcs.tumeken_core
        val npc = spawn(type, tile, scale = false, points = 0.0, hitpoints = realTotal)
        npc.hitpoints = realHp.coerceIn(1, realTotal)
        core = npc
        stopObeliskAttack()
        for (player in challengePlayers()) {
            if (standingOn(player, tile)) {
                shove(player)
            }
        }
        later(coreDuration() + 1) { coreReturns(npc) }
    }

    /** Damage landing on the core passes to the kneeling Warden five-fold (wiki): what it took. */
    private fun coreHit(damage: Int): Int {
        val npc = fighting ?: return 0
        if (!down || damage <= 0) {
            return 0
        }
        val dealt = minOf(damage * CORE_MULTIPLIER, realHp)
        realHp -= dealt
        npc.hitpoints = realHp.coerceAtLeast(1)
        if (realHp <= 0) {
            later(0) { killFighting() }
        }
        return dealt
    }

    /**
     * Time's up: the core flies back (TSPS's capture): it can't be hit a tick later, is gone the
     * tick after, and the Warden stands up a tick after that.
     */
    private fun coreReturns(npc: Npc) {
        if (core !== npc || !down) {
            return
        }
        sound(toa_synths.wardens_core_return, roomPlayers())
        val from = raid.realOf(npc.coords)
        val to = fighting?.let { raid.realOf(it.coords)?.translate(2, 2) }
        if (from != null && to != null) {
            projectile(
                from,
                to,
                wardens_spotanims.core,
                toa_projanims.splash,
                flight = 60..90,
                heights = 20 to 62,
            )
        }
        later(1) {
            if (core === npc) {
                core = null
            }
        }
        later(2) {
            despawn(npc)
            later(1) { revive() }
        }
    }

    /** It stands, switched to its other form, and is open to hits and attacking 4 ticks later. */
    private fun revive() {
        val npc = fighting ?: return
        val warden = fightingWarden ?: return
        if (!down || !isStarted || phase != 1) {
            return
        }
        down = false
        npc.anim(wardens_seqs.stand)
        magicForm = !magicForm
        npc.transmog(
            env.npcTypes[if (magicForm) mageForm(warden) else rangeForm(warden)],
            Int.MAX_VALUE,
        )
        npc.baseHitpointsLvl = shieldHp
        npc.hitpoints = shieldHp
        obeliskPaused = false
        later(4) {
            canAttack = true
            hittable = true
            lastShieldHit = now
            nextAttack = now
        }
    }

    // The obelisk in phase two
    // --------------------------------------------------------------------------------------
    //
    // TSPS's captures (rec 14, 1753, 1759, 101): it charges through three stages (36 ticks the
    // first time, 30 after; 30 then 22 under Acceleration), its charge animation sent every 2
    // ticks, then opens on its next attack (the beams, the wheel and the skull bombs in turn).
    // Lightning around it warns which (6, 3 and 3 strikes on the first three ticks). It closes 13,
    // 37 or 21 ticks after opening and charges again 3 ticks later. A kneel or the core's arrival
    // ends a running attack (it closes 2 ticks later), and it pauses while the core is out.

    private fun startCharging(first: Boolean) {
        val accelerated = raid.settings.isActive(Inv.ACCELERATION)
        obeliskStages =
            when {
                first && accelerated -> intArrayOf(8, 14, 8)
                first -> intArrayOf(10, 16, 10)
                accelerated -> intArrayOf(6, 8, 8)
                else -> intArrayOf(8, 12, 10)
            }
        obeliskElapsed = 0
        obeliskBusy = false
    }

    private fun tickObelisk() {
        val npc = obelisk ?: return
        if (obeliskBusy || obeliskPaused || obeliskStages.isEmpty()) {
            return
        }
        if (obeliskElapsed >= obeliskStages.sum()) {
            openObelisk(npc)
            return
        }
        if (obeliskElapsed % 2 == 0) {
            var stage = 0
            var reached = obeliskStages[0]
            while (obeliskElapsed >= reached && stage < obeliskStages.size - 1) {
                reached += obeliskStages[++stage]
            }
            npc.anim(wardens_seqs.obelisk_charging[stage])
        }
        obeliskElapsed++
    }

    private fun openObelisk(npc: Npc) {
        obeliskBusy = true
        npc.anim(wardens_seqs.obelisk_open)
        val kind = obeliskAttack
        obeliskAttack = (obeliskAttack + 1) % OBELISK_ATTACKS
        val token = ++obeliskToken
        val live = { token == obeliskToken && phase == 1 }
        val warn =
            when (kind) {
                ATTACK_BEAM -> wardens_spotanims.darkness_warn
                ATTACK_WHEEL -> wardens_spotanims.burn_warn
                else -> wardens_spotanims.lightning_warn
            }
        for ((index, count) in WARN_LIGHTNING.withIndex()) {
            later(1 + index) { if (live()) sendWarnLightning(warn, count) }
        }
        when (kind) {
            ATTACK_BEAM -> {
                later(1) { if (live()) npc.anim(wardens_seqs.obelisk_beam) }
                later(8) { if (live()) sendBeam(vertical = true, live) }
                later(14) { if (live()) sendBeam(vertical = false, live) }
            }
            ATTACK_WHEEL -> {
                later(1) { if (live()) npc.anim(wardens_seqs.obelisk_sweep) }
                later(4) { if (live()) sendWheel(live) }
            }
            else -> {
                later(2) { if (live()) npc.anim(wardens_seqs.obelisk_bomb) }
                later(3) { if (live()) sendSkullBombs(live) }
            }
        }
        later(OBELISK_CLOSES[kind]) { if (live()) closeObelisk() }
    }

    private fun closeObelisk() {
        if (phase != 1) {
            return
        }
        obelisk?.anim(wardens_seqs.obelisk_close)
        later(OBELISK_RESTART) { if (phase == 1) startCharging(first = false) }
    }

    /** A kneel or the core ends a running attack: the obelisk closes 2 ticks later. */
    private fun stopObeliskAttack() {
        if (!obeliskBusy || obelisk == null) {
            return
        }
        obeliskToken++
        obeliskBusy = true
        later(OBELISK_CLEAR) { closeObelisk() }
    }

    /**
     * Penetration: the obelisk's hits are 2 harder at the top and switch protection prayers off.
     */
    private fun obeliskHit(player: Player, low: Int, high: Int) {
        val penetration = raid.settings.isActive(Inv.PENETRATION)
        rangeHit(player, low, high + if (penetration) OBELISK_PENETRATION else 0)
        if (penetration) {
            disablePrayers(player)
        }
    }

    /** Lightning around the obelisk as an attack begins, its colour naming the attack. */
    private fun sendWarnLightning(spot: SpotanimType, count: Int) {
        val ring = ArrayList<CoordGrid>()
        for (dx in -2..2) {
            for (dz in -2..2) {
                if (abs(dx) == 2 || abs(dz) == 2) {
                    ring += OBELISK_MIDDLE.translate(dx, dz)
                }
            }
        }
        for (tile in shuffled(ring).take(count)) {
            graphic(spot, tile)
            for (player in challengePlayers()) {
                if (standingOn(player, tile)) {
                    obeliskHit(player, LIGHTNING_LOW, LIGHTNING_HIGH)
                }
            }
        }
    }

    /** Lines out from the obelisk that then close in on it: north-south, then east-west. */
    private fun sendBeam(vertical: Boolean, live: () -> Boolean) {
        val reach = if (vertical) 12 else 11
        for (distance in 2..reach) {
            for (sign in listOf(1, -1)) {
                graphic(
                    wardens_spotanims.wheel_end,
                    OBELISK_MIDDLE.translate(
                        if (vertical) 0 else distance * sign,
                        if (vertical) distance * sign else 0,
                    ),
                    delay = distance * 2,
                )
            }
        }
        var delta = reach
        fun step() {
            if (!live() || delta < 1) {
                return
            }
            val first =
                OBELISK_MIDDLE.translate(if (vertical) 0 else delta, if (vertical) delta else 0)
            val second =
                OBELISK_MIDDLE.translate(if (vertical) 0 else -delta, if (vertical) -delta else 0)
            val tiles = arrayListOf(first, second)
            for (spread in reach - delta downTo 1) {
                tiles +=
                    if (vertical) {
                        listOf(
                            first.translate(-spread, spread),
                            first.translate(spread, spread),
                            second.translate(-spread, -spread),
                            second.translate(spread, -spread),
                        )
                    } else {
                        listOf(
                            first.translate(spread, spread),
                            first.translate(spread, -spread),
                            second.translate(-spread, spread),
                            second.translate(-spread, -spread),
                        )
                    }
            }
            for (tile in tiles) {
                graphic(wardens_spotanims.isolation, tile)
                for (player in challengePlayers()) {
                    if (standingOn(player, tile)) {
                        obeliskHit(player, BEAM_LOW, BEAM_HIGH)
                    }
                }
            }
            delta--
            later(1) { step() }
        }
        later(1) { step() }
    }

    /**
     * Ten skulls, one every 2 ticks, on random tiles clear of the obelisk and the Warden (wiki).
     */
    private fun sendSkullBombs(live: () -> Boolean) {
        var count = SKULL_BOMB_COUNT
        fun step() {
            if (!live() || count-- <= 0) {
                return
            }
            val target = skullBombTile()
            projectile(
                OBELISK_MIDDLE,
                target,
                wardens_spotanims.skull_bomb,
                toa_projanims.lob,
                flight = 23..120,
                heights = 100 to 3,
            )
            graphic(wardens_spotanims.incoming, target)
            later(4) { if (live()) explodeSkullBomb(target) }
            later(2) { step() }
        }
        step()
    }

    private fun skullBombTile(): CoordGrid {
        val warden = fighting?.let { raid.realOf(it.coords) }
        repeat(20) {
            val tile =
                CoordGrid(
                    env.random.of(SKULL_BOMB_MIN.x, SKULL_BOMB_MAX.x),
                    env.random.of(SKULL_BOMB_MIN.z, SKULL_BOMB_MAX.z),
                    Z,
                )
            val underObelisk = chebyshev(tile, OBELISK_MIDDLE) <= 1
            val underWarden =
                warden != null &&
                    tile.x in warden.x until warden.x + WARDEN_SIZE &&
                    tile.z in warden.z until warden.z + WARDEN_SIZE
            if (!underObelisk && !underWarden) {
                return tile
            }
        }
        return SKULL_BOMB_MIN
    }

    /**
     * A 7x7 of lightning, but the two tiles out from the middle in each direction are safe (wiki):
     * the inner tiles strike at once, the outer ring a tick later.
     */
    private fun explodeSkullBomb(centre: CoordGrid) {
        val inner = ArrayList<CoordGrid>()
        val outer = ArrayList<CoordGrid>()
        for (dx in -3..3) {
            for (dz in -3..3) {
                if ((dx == 0 && dz != 0 && abs(dz) < 3) || (dz == 0 && dx != 0 && abs(dx) < 3)) {
                    continue
                }
                val tile = centre.translate(dx, dz)
                if (abs(dx) == 3 || abs(dz) == 3) outer += tile else inner += tile
            }
        }
        inner.forEach {
            graphic(wardens_spotanims.lightning_warn, it, delay = chebyshev(centre, it) * 10)
        }
        outer.forEach { graphic(wardens_spotanims.lightning_warn, it, delay = 30) }
        val strike = { tiles: List<CoordGrid> ->
            for (tile in tiles) {
                for (player in challengePlayers()) {
                    if (standingOn(player, tile)) {
                        obeliskHit(player, BOMB_LOW, BOMB_HIGH)
                    }
                }
            }
        }
        strike(inner)
        later(1) { strike(outer) }
    }

    /** Twelve turns, one every 3 ticks: a set of spokes glows, and strikes as the next glows. */
    private fun sendWheel(live: () -> Boolean) {
        var previous = -1
        var turns = 0
        var index = 0
        fun turn() {
            if (!live()) {
                return
            }
            if (previous != -1) {
                for (tile in WardensData.wheels[previous]) {
                    graphic(
                        wardens_spotanims.wheel_end,
                        tile,
                        delay = 2 * chebyshev(OBELISK_MIDDLE, tile),
                    )
                    for (player in challengePlayers()) {
                        if (standingOn(player, tile)) {
                            obeliskHit(player, WHEEL_LOW, WHEEL_HIGH)
                        }
                    }
                }
            }
            if (++turns > WHEEL_TURNS) {
                return
            }
            for (tile in WardensData.wheels[index]) {
                graphic(wardens_spotanims.wheel_start, tile, delay = 30)
            }
            previous = index
            index = (index + 1) % WardensData.wheels.size
            later(WHEEL_INTERVAL) { turn() }
        }
        turn()
    }

    // Into the final room
    // -------------------------------------------------------------------------------------

    /** The kneeling Warden's last strength revives the other, who rises for the final phase. */
    private fun killFighting() {
        if (phase != 1) {
            return
        }
        phase = 2
        obeliskToken++
        val warden = fightingWarden ?: return
        core?.let { npc ->
            raid.realOf(npc.coords)?.let {
                graphic(wardens_spotanims.core_explode, it, height = 50, delay = 30)
            }
            despawn(npc)
        }
        core = null
        for (player in roomPlayers()) {
            player.mes(
                if (warden == Warden.Elidinis) {
                    "<col=ff8e32>Elidinis' Warden uses the last of its power to restore Tumeken's Warden!</col>"
                } else {
                    "<col=3366ff>Tumeken's Warden uses the last of its power to restore Elidinis' Warden!</col>"
                }
            )
        }
        fighting?.anim(wardens_seqs.death)
        bossBar = null
        val revived = states.getValue(warden.other)
        revived.legs = false
        revived.npc?.anim(wardens_seqs.warden_revived)
        revived.npc?.spotanim(wardens_spotanims.warden_revive, delay = 120)
        later(5) { sound(toa_synths.wardens_revive, roomPlayers()) }
        later(8) { obelisk?.anim(wardens_seqs.obelisk_death) }
        later(11) {
            stoned.clear()
            complete()
            env.raids.advanceWardens(raid)
        }
    }

    /** For `::toaroom`: the first room is won and the party goes down to the final Warden. */
    fun skipToFinal() {
        if (phase == 0) {
            startWardenPhase()
        }
        phase = 1
        later(2) { killFighting() }
    }

    companion object {
        const val Z = 1
        val OSMUMTEN_SPOT = CoordGrid(3808, 5158, Z)
        val OBELISK_SPOT = CoordGrid(3807, 5153, Z)
        val OBELISK_MIDDLE = CoordGrid(3808, 5154, Z)

        /** Each Warden's orb paths: waypoints from its orb spawn to its platform. */
        val ORB_PATHS: Map<Warden, List<List<CoordGrid>>> =
            mapOf(
                Warden.Elidinis to
                    listOf(
                        listOf(CoordGrid(3797, 5154, Z)),
                        listOf(
                            CoordGrid(3805, 5154, Z),
                            CoordGrid(3803, 5156, Z),
                            CoordGrid(3797, 5156, Z),
                        ),
                        listOf(
                            CoordGrid(3805, 5154, Z),
                            CoordGrid(3803, 5152, Z),
                            CoordGrid(3797, 5152, Z),
                        ),
                    ),
                Warden.Tumeken to
                    listOf(
                        listOf(
                            CoordGrid(3811, 5154, Z),
                            CoordGrid(3813, 5152, Z),
                            CoordGrid(3819, 5152, Z),
                        ),
                        listOf(CoordGrid(3819, 5154, Z)),
                        listOf(
                            CoordGrid(3811, 5154, Z),
                            CoordGrid(3813, 5156, Z),
                            CoordGrid(3819, 5156, Z),
                        ),
                    ),
            )

        /**
         * The tiles a straight-then-diagonal walk takes towards each waypoint, as the orbs move.
         */
        fun walkTiles(start: CoordGrid, waypoints: List<CoordGrid>): List<CoordGrid> {
            val tiles = ArrayList<CoordGrid>()
            var x = start.x
            var z = start.z
            for (point in waypoints) {
                while (x != point.x || z != point.z) {
                    x += Integer.signum(point.x - x)
                    z += Integer.signum(point.z - z)
                    tiles += CoordGrid(x, z, Z)
                }
            }
            return tiles
        }

        const val READY_TIMEOUT = 200
        const val READY_NOTICE =
            "The challenge will either begin once everyone else in your party is<br>ready or " +
                "after 2 minutes have passed from the first ready up."
        const val READY_WAITING =
            "The challenge will begin once everyone else in your party is ready."
        const val ORB_DAMAGE = 3

        /** A Warden's charge per orb that reaches it, and on its own each tick. */
        // In hundredths of a percent (TSPS's capture of the bars: 5/3% a tick and 3% an orb;
        // Ancient Haste 2.43% a tick and about 4% an orb).
        const val ORB_CHARGE = 300
        const val ORB_CHARGE_HASTE = 400
        const val PASSIVE_CHARGE = 167
        const val PASSIVE_CHARGE_HASTE = 243

        /** No charging for 4 ticks after a special (capture). */
        const val AFTER_SPECIAL = 4
        const val TRAP_DAMAGE = 11
        const val BALL_TICKS = 12
        const val ELIDINIS_BALL_SOLO = 18
        const val ELIDINIS_BALL_PARTY = 12
        const val TUMEKEN_BALL = 12
        const val TUMEKEN_BALL_PER_EXTRA = 0.26

        /** Wiki: Elidinis' Warden attacks every 7 ticks, Tumeken's every 8; max hits 20 and 22. */
        const val ELIDINIS_SPEED = 7
        const val TUMEKEN_SPEED = 8
        const val MAX_ELIDINIS = 20
        const val MAX_TUMEKEN = 22

        /** TSPS's fit: 17% of the Warden's hit gets through protection. */
        const val WARDEN_THROUGH = 17
        const val ENTOMB_TICKS = 7
        const val EXPOSED_HITPOINTS = 4500

        /** TSPS (the wiki says only that it restores): 1% every 5 ticks after 20 untouched. */
        const val SHIELD_REGEN_DELAY = 20
        const val SHIELD_REGEN_EVERY = 5
        const val SHIELD_REGEN_PERCENT = 1

        /**
         * When the Warden's projectiles leave and land, in client cycles (TSPS's capture): its
         * magic and ranged attacks, the divine projectiles and the imprisonment.
         */
        val ATTACK_FLIGHT = 0..90
        val DIVINE_FLIGHT = 0..120
        val IMPRISON_FLIGHT = 0..120
        const val CORE_MULTIPLIER = 5

        /** The obelisk's attacks in turn, and when each closes after opening (TSPS's captures). */
        const val ATTACK_BEAM = 0
        const val ATTACK_WHEEL = 1
        const val OBELISK_ATTACKS = 3
        val OBELISK_CLOSES = intArrayOf(13, 37, 21)
        const val OBELISK_RESTART = 3
        const val OBELISK_CLEAR = 2
        val WARN_LIGHTNING = intArrayOf(6, 3, 3)
        const val WHEEL_TURNS = 12
        const val WHEEL_INTERVAL = 3
        const val SKULL_BOMB_COUNT = 10
        val SKULL_BOMB_MIN = CoordGrid(3798, 5144, Z)
        val SKULL_BOMB_MAX = CoordGrid(3818, 5164, Z)
        const val WARDEN_SIZE = 5

        /** Its damage before the raid's factor (TSPS's fits): Penetration adds 2 to the top. */
        const val BEAM_LOW = 15
        const val BEAM_HIGH = 18
        const val WHEEL_LOW = 12
        const val WHEEL_HIGH = 14
        const val BOMB_LOW = 9
        const val BOMB_HIGH = 14
        const val LIGHTNING_LOW = 9
        const val LIGHTNING_HIGH = 12
        const val OBELISK_PENETRATION = 2
    }
}
