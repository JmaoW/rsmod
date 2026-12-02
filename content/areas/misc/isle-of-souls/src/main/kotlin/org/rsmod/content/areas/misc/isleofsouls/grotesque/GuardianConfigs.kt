package org.rsmod.content.areas.misc.isleofsouls.grotesque

import org.rsmod.api.type.builders.proj.ProjAnimBuilder
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.proj.ProjAnimReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.game.entity.npc.NpcMode

typealias guardian_npcs = GuardianNpcs

typealias guardian_locs = GuardianLocs

typealias guardian_objs = GuardianObjs

typealias guardian_projanims = GuardianProjAnims

typealias guardian_seqs = GuardianSeqs

typealias guardian_spotanims = GuardianSpotanims

typealias guardian_timers = GuardianTimers

typealias guardian_varbits = GuardianVarBits

typealias guardian_varps = GuardianVarps

/**
 * The Grotesque Guardians: the cache keeps a type for each of their phases (`gargboss_*`), so a
 * phase change is a transmog (or, for Dusk's last phase, which is bigger, a new npc).
 */
object GuardianNpcs : NpcReferences() {
    /** Raulyn, the ghost in the Slayer Tower's basement, who takes players up into the tower. */
    val raulyn = find("slayer_tower_dungeon_ghost")

    /** The two statues waking up in the cutscene (no options, never fought). */
    val dusk_spawn = find("gargboss_dusk_spawn")
    val dawn_spawn = find("gargboss_dawn_spawn")

    /** Dusk hiding behind his wing (phases 1 and 3): nothing hurts him. */
    val dusk_defensive = find("gargboss_dusk_phase1_defensive")
    val dusk_defensive_3 = find("gargboss_dusk_phase3_defensive")

    /** Dusk fighting in the open (phase 2). */
    val dusk_attacking = find("gargboss_dusk_phase2_attacking")

    /** Dusk flying across the roof to his place for the lightning (size 6). */
    val dusk_flying = find("gargboss_dusk_phase1_flytransition")

    /** Dusk with Dawn's essence (phase 4, size 6): its spawn form, then the one that fights. */
    val dusk_enraged_spawn = find("gargboss_dusk_phase4_spawn")
    val dusk_enraged = find("gargboss_dusk_phase4")

    /** Dawn in the air (phases 1 and 3), and as she flies up out of sight. */
    val dawn = find("gargboss_dawn_phase1")
    val dawn_3 = find("gargboss_dawn_phase3")
    val dawn_leaving = find("gargboss_dawn_phase1_transition")

    /** The death forms: the last pose each leaves the world in. */
    val dawn_death = find("gargboss_dawn_death")
    val dusk_death = find("gargboss_dusk_death")
}

object GuardianLocs : LocReferences() {
    /** The roof entrance on the tower's top floor: locked until the brittle key is used on it. */
    val roof_entrance_locked = find("slayer_roof_entrance_locked")
    val roof_entrance_unlocked = find("slayer_roof_entrance_unlocked")

    /** The Cloister Bell: "Ring", and "Quick-start" once a player has five kills. */
    val bell = find("slayer_roof_bell_noquickstart")
    val bell_quickstart = find("slayer_roof_bell_quickstart")

    /** The bell as the map has it (the multiloc), and its form with no options for an Echo roof. */
    val bell_base = find("slayer_roof_bell")
    val bell_noop = find("slayer_roof_bell_noop")

    /** The way off the roof: "Escape" and "Quick-escape". */
    val roof_exit = find("slayer_roof_exit")

    /** The energy spheres Dawn sends out in phase 3, by size: "Absorb". */
    val sphere_small = find("gargboss_healsphere_small")
    val sphere_medium = find("gargboss_healsphere_med")
    val sphere_large = find("gargboss_healsphere_large")

    /** The Echo Dusk's walls of fire. */
    val echo_fire = find("echo_gargboss_fire")

    /** The tower's front doors: they stay shut, the tower is not part of the isle. */
    val tower_door = find("slayertower_door")
    val tower_door_mirror = find("slayertower_door_mirror")

    /** The top floor's broken window, and the ground floor's, both lead outside the tower. */
    val window_down = find("slayertower_window_shortcut_down")
    val window_through = find("slayertower_window_shortcut_through")

    /** The magical chest beside the roof entrance (the isle keeps no items on death). */
    val gravestone_chest = find("gargboss_gravestone_retrieval")

    /** The tower's staircases and spiked chains. */
    val stairs_1 = find("slayer_stairs_lv1")
    val stairs_1_top = find("slayer_stairs_lv1_top")
    val stairs_2 = find("slayer_stairs_lv2")
    val stairs_2_top = find("slayer_stairs_lv2_top")
    val chain_bottom = find("slayertower_sc_chainbottom")
    val chain_top = find("slayertower_sc_chaintop")
}

object GuardianObjs : ObjReferences() {
    /** Unlocks the roof entrance for good. */
    val brittle_key = find("slayer_roof_key")

    val rock_hammer = find("slayer_rock_hammer")
    val granite_hammer = find("granite_hammer")
    val granite_ring = find("granite_ring")
    val granite_dust = find("granite_dust")

    /** Used on Bandos boots it makes guardian boots. */
    val tourmaline_core = find("tourmaline_core")
    val bandos_boots = find("bandos_boots")
    val guardian_boots = find("guardian_boots")

    /** The Morytania echo orb, a drop of the Guardians: it leads to their Echo. */
    val orb = find("stonebound_echoing_orb")

    /** The Echo's unique, the gloves of the damned. */
    val damned_gloves = find("damned_gloves")
}

object GuardianSeqs : SeqReferences() {
    val dawn_spawn = find("gg_dawn_spawn")
    val dawn_attack_slash = find("gg_dawn_attack_slash")
    val dawn_attack_ranged = find("gg_dawn_attack_ranged")
    val dawn_attack_stun = find("gg_dawn_attack_stun")
    val dawn_attack_special = find("gg_dawn_attack_special")
    val dawn_fly_up = find("gg_dawn_fly_up")
    val dawn_fly_down = find("gg_dawn_fly_down")
    val dawn_death = find("gg_dawn_death")
    val dawn_death_smash = find("gg_dawn_death_smash")
    val dawn_spawn_fly = find("gg_dawn_spawn_fly")

    val dusk_spawn = find("gg_dusk_spawn")
    val dusk_retract_wing = find("gg_dusk_retract_wing")
    val dusk_extend_wing = find("gg_dusk_extend_wing")
    val dusk_attack_slash_defensive = find("gg_dusk_attack_slash_defensive")
    val dusk_attack_slash = find("gg_dusk_attack_slash")
    val dusk_attack_sweep = find("gg_dusk_attack_sweep")
    val dusk_fly_up = find("gg_dusk_fly_up")
    val dusk_fall_down = find("gg_dusk_fall_down")
    val dusk_attack_special = find("gg_dusk_attack_special")
    val dusk_enrage = find("gg_dusk_enrage")
    val dusk_enrage_attack_special = find("gg_dusk_enrage_attack_special")
    val dusk_enrage_attack_slash = find("gg_dusk_enrage_attack_slash")
    val dusk_enrage_attack_ranged = find("gg_dusk_enrage_attack_ranged")
    val dusk_attack_forcefield = find("gg_dusk_attack_forcefield")
    val dusk_death = find("gg_dusk_death")
    val dusk_death_smash = find("gg_dusk_death_smash")
    val dusk_spawn_jump = find("gg_dusk_spawn_jump")

    /** The bell swinging, and an Echo fire going out. */
    val bell_swinging = find("gg_bell_swinging")
    val echo_fire_end = find("gg_projectile_lightning_enraged_end")

    /** A player thrown through the air (the Echo's leap flings them against the bell). */
    val flyback = find("human_troll_flyback")

    /** A player knocked back by Dusk's blast, and pulling a bell rope. */
    val knocked_back = find("human_stunned")
}

object GuardianSpotanims : SpotanimReferences() {
    /** Dawn's ranged stones, her stone ball and its landing. */
    val ranged = find("gargboss_standard_ranged_projectile")
    val stone_ball = find("gargboss_stun_ranged_projectile")

    /** The rocks falling in phase 2, and the shadow a falling rock throws first. */
    val debris = find("gg_falling_projectile")
    val debris_shadow = find("gargboss_debris_shadow_150")

    /** The lightning: Dawn's blue circles and Dusk's orange ones. */
    val dawn_lightning = find("gg_dawn_lightning_1")
    val dusk_lightning = find("gg_dusk_lightning_1")

    /** Dusk's prison of flames (a guess: the cache's enraged lightning). */
    val prison_flame = find("gg_dusk_lightning_enraged")

    /** Dusk's blast round himself in phase 2. */
    val blast = find("gargboss_exploding_projectile")

    /** An energy sphere flying back to Dawn. */
    val sphere_small = find("gargboss_healing_sphere_small")
    val sphere_medium = find("gargboss_healing_sphere_med")
    val sphere_large = find("gargboss_healing_sphere_large")
    val sphere_impact = find("gargboss_healing_sphere_large_impact")

    /**
     * The Echo's graphics: the Raging Echoes (`leagues_5_`) copies of the ones the Leagues VI
     * recordings show under `leagues_6_` names (tsps `docs/echo-grotesque-guardians.md`).
     */
    val echo_orb = find("leagues_5_gargboss_standard_ranged_projectile")
    val echo_stone = find("leagues_5_gargboss_stun_ranged_projectile")
    val echo_cone = find("leagues_5_gg_dawn_lightning_fast")
    val echo_line = find("leagues_5_gg_dusk_lightning_enraged_start")

    /** Shared ones the Echo sends as they are. */
    val windwave_impact = find("windwave_impact")
    val stoning_impact = find("gargoyle_stoning_impact")
    val shadow_90 = find("gargboss_debris_shadow_90")
    val shadow_120 = find("gargboss_debris_shadow_120")
    val shadow_180 = find("gargboss_debris_shadow_180")
    val shadow_210 = find("gargboss_debris_shadow_210")
    val shadow_240 = find("gargboss_debris_shadow_240")
    val shadow_270 = find("gargboss_debris_shadow_270")

    /** A stunned player. */
    val stunned = find("stunned_thieving")
}

/** The Echo's projectile flights (see [GuardianProjAnimBuilder]). */
object GuardianProjAnims : ProjAnimReferences() {
    val echo_orb_first = find("gg_echo_orb_first")
    val echo_orb_second = find("gg_echo_orb_second")
    val echo_blast = find("gg_echo_blast")
    val echo_rock_6 = find("gg_echo_rock_6")
    val echo_rock_7 = find("gg_echo_rock_7")
    val echo_rock_8 = find("gg_echo_rock_8")
    val echo_rock_9 = find("gg_echo_rock_9")
}

/**
 * The Echo's flights, as tsps measured them from the Leagues VI recordings
 * (`grotesque-guardians.json` `echo`; heights are the client's). The engine's flight is `delay +
 * lengthAdjustment + stepMultiplier * distance` client cycles. Needs `packCache` (new
 * `projanim.sym` ids).
 * - Dusk (Echo)'s orbs: launched 30 and 60 cycles on, 10 + 5 a tile.
 * - Dawn (Echo)'s blasts: launched 30 cycles on, landing 35 + 10 a tile from the attack.
 * - Definitely Not Dusk's rocks: as the normal rockfall falls, from a tile off the one they land
 *   on, 90 cycles on (recorded 90-106) and landing at 185/215/245/275 (6, 7, 8 or 9 ticks); the
 *   slowest two launch at 120 and 150, as the cache keeps a flight to 127 cycles.
 */
internal object GuardianProjAnimBuilder : ProjAnimBuilder() {
    init {
        flight("gg_echo_orb_first", 200, 124, start = 30, end = 40, perTile = 5)
        flight("gg_echo_orb_second", 200, 124, start = 60, end = 70, perTile = 5)
        flight("gg_echo_blast", 200, 124, start = 30, end = 35, perTile = 10)
        flight("gg_echo_rock_6", 800, 8, start = 90, end = 185, perTile = 0)
        flight("gg_echo_rock_7", 800, 8, start = 90, end = 215, perTile = 0)
        // A flight is stored as at most 127 cycles past its launch: the two slowest launch later.
        flight("gg_echo_rock_8", 800, 8, start = 120, end = 245, perTile = 0)
        flight("gg_echo_rock_9", 800, 8, start = 150, end = 275, perTile = 0)
    }

    /** [end] is where a flight of no tiles would land, in cycles from the attack. */
    private fun flight(
        name: String,
        startHeight: Int,
        endHeight: Int,
        start: Int,
        end: Int,
        perTile: Int,
    ) {
        build(name) {
            this.startHeight = startHeight
            this.endHeight = endHeight
            this.delay = start
            this.angle = 0
            this.lengthAdjustment = end - start
            this.progress = 0
            this.stepMultiplier = perTile
        }
    }
}

object GuardianTimers : TimerReferences() {
    /** Drives a roof: every player on it has it ticking each game tick. */
    val tick = find("gargboss_tick")
}

/** The cache's own Guardian varbits: the roof entrance, and the statues the fight hides. */
object GuardianVarBits : VarBitReferences() {
    val roof_unlocked = find("gargboss_unlocked_roof")
    val dusk_statue_hidden = find("gargboss_dusk_statue_hidden")
    val dawn_statue_hidden = find("gargboss_dawn_statue_hidden")
}

object GuardianVarps : VarpReferences() {
    /** The cache's kill count, which turns the bell's "Quick-start" on at 5. */
    val total_kills = find("total_gargboss_kills")

    /** Their kills of the Echo, and whether they have had the gloves of the damned from it. */
    val echo_kills = find("isle_echo_gg_kills")
    val echo_gloves = find("isle_echo_gg_gloves")
}

internal object GuardianVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_gg_kills") { permanent = true }
        build("isle_echo_gg_gloves") { permanent = true }
    }
}

/**
 * What the Guardians need to fight on a team's roof: [GrotesqueGuardians] moves and aims them (they
 * never hunt or walk off on their own), and every hit is counted for whoever did the most damage.
 * Needs `packCache`.
 */
internal object GuardianNpcEdits : NpcEditor() {
    init {
        // Raulyn's travel option up the tower (see SlayerTowerScript).
        edit(guardian_npcs.raulyn) {
            op1 = "Talk-to"
            op2 = "Travel"
        }

        val fighters =
            listOf(
                guardian_npcs.dusk_defensive,
                guardian_npcs.dusk_defensive_3,
                guardian_npcs.dusk_attacking,
                guardian_npcs.dusk_flying,
                guardian_npcs.dusk_enraged_spawn,
                guardian_npcs.dusk_enraged,
                guardian_npcs.dawn,
                guardian_npcs.dawn_3,
                guardian_npcs.dawn_leaving,
            )
        for (type in fighters) {
            edit(type) {
                defaultMode = NpcMode.None
                maxRange = ROOF_LEASH
                heroCount = HERO_SLOTS
            }
        }
    }

    /** Further than any two tiles of the roof are apart. */
    const val ROOF_LEASH = 40

    /** How many players' damage is kept to decide who gets the drops. */
    const val HERO_SLOTS = 16
}
