package org.rsmod.content.areas.misc.isleofsouls.hydra

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.synth.SynthReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.game.entity.npc.NpcMode

typealias hydra_npcs = HydraNpcs

typealias hydra_locs = HydraLocs

typealias hydra_seqs = HydraSeqs

typealias hydra_spotanims = HydraSpotanims

typealias hydra_synths = HydraSynths

typealias hydra_objs = HydraObjs

typealias hydra_timers = HydraTimers

typealias hydra_varps = HydraVarps

/**
 * The Alchemical Hydra's forms. The cache numbers them out of phase order: by the Wiki's infobox
 * `hydraboss_4` (8619) is the electric form and `hydraboss_2` (8621) the enraged one (tsps).
 */
object HydraNpcs : NpcReferences() {
    /** The serpentine form (8615, 6x6): the type it spawns as, and its drops are rolled for. */
    val serpentine = find("hydraboss")
    val electric = find("hydraboss_4")
    val flame = find("hydraboss_3")
    val enraged = find("hydraboss_2")

    /** The forms it shows while a head falls off, one after each of the first three phases. */
    val to_electric = find("hydraboss_p1_transition")
    val to_flame = find("hydraboss_p2_transition")
    val to_enraged = find("hydraboss_p3_transition")

    /** The last form, while it dies. */
    val dead = find("hydraboss_finaldeath")

    /** Otto Godblessed, who swaps Zamorakian spears and hastae (the isle's copy, see HastaSwap). */
    val otto = find("brut_otto")
}

object HydraLocs : LocReferences() {
    /** The two halves of the Alchemical door into the chamber: "Open", "Quick-open". */
    val door = find("karuulm_hydra_room_door")
    val door_m = find("karuulm_hydra_room_door_m")

    /** The three chemical vents (1x1 centrepieces) that erupt every 8 ticks. */
    val vent_red = find("karuulm_hydra_room_floor_vent_geyser_red")
    val vent_green = find("karuulm_hydra_room_floor_vent_geyser_green")
    val vent_blue = find("karuulm_hydra_room_floor_vent_geyser_blue")

    /** What covers the Hydra's footprint while the flame phase's fires stand (rsprox). */
    val blocking = find("invisible_type8_blocking")

    /** The Lithkren Vault's machinery, finished (Dragon Slayer II done): ferocious gloves. */
    val gloves_machine = find("ds2_lithkren_vault_machine01_complete")
}

object HydraSeqs : SeqReferences() {
    val ranged =
        listOf(
            find("hydra_stage_1_attack_ranged"),
            find("hydra_stage_2_attack_ranged"),
            find("hydra_stage_3_attack_ranged"),
            find("hydra_stage_4_attack_ranged"),
        )
    val magic =
        listOf(
            find("hydra_stage_1_attack_magic"),
            find("hydra_stage_2_attack_magic"),
            find("hydra_stage_3_attack_magic"),
            find("hydra_stage_4_attack_magic"),
        )

    /** The specials' sequences; the enraged form throws its poison with its ranged one (tsps). */
    val special =
        listOf(
            find("hydra_stage_1_attack_special"),
            find("hydra_stage_2_attack_special"),
            find("hydra_stage_3_attack_special"),
            find("hydra_stage_4_attack_ranged"),
        )

    /** The heads sway back, 3 ticks after the third attack of a style. */
    val switch =
        listOf(
            find("hydra_stage_1_switch_attack"),
            find("hydra_stage_2_switch_attack"),
            find("hydra_stage_3_switch_attack"),
        )

    /** A head falls off (out of a phase) and the next form rises (into the next). */
    val phase_out =
        listOf(
            find("hydra_stage_1_death"),
            find("hydra_stage_2_death"),
            find("hydra_stage_3_death"),
        )
    val phase_in =
        listOf(
            find("hydra_stage_2_spawn"),
            find("hydra_stage_3_spawn"),
            find("hydra_stage_4_spawn"),
        )

    val death_start = find("hydra_stage_4_death")
    val death = find("hydra_death")

    val geyser = find("hydra_geyser")
    val geyser_off = find("hydra_geyser_off")

    /** Feeding leather through the Lithkren machinery, then the machine working (tsps). */
    val smithing = find("human_smithing")
    val casting = find("human_casting")
    val machine_active = find("fi_dkl_shield_machine_active")
    val machine_inactive = find("fi_dkl_shield_machine_inactive")

    /** Combining the claw and the hasta (tsps, capture 1532). */
    val enchant_tips = find("human_xbow_enchant_arrowtip")
}

object HydraSpotanims : SpotanimReferences() {
    val magic = find("hydraboss_magic_proj")
    val ranged = find("hydraboss_ranged_proj")
    val poison_flight = find("hydraboss_pools_proj")
    val poison_splash = find("hydraboss_pools_splash")
    val poison_landing =
        listOf(
            find("hydraboss_pools_landing_0"),
            find("hydraboss_pools_landing_45"),
            find("hydraboss_pools_landing_90"),
            find("hydraboss_pools_landing_135"),
            find("hydraboss_pools_landing_180"),
            find("hydraboss_pools_landing_225"),
            find("hydraboss_pools_landing_270"),
            find("hydraboss_pools_landing_315"),
        )
    val poison_landed =
        listOf(
            find("hydraboss_pools_landed_0"),
            find("hydraboss_pools_landed_45"),
            find("hydraboss_pools_landed_90"),
            find("hydraboss_pools_landed_135"),
            find("hydraboss_pools_landed_180"),
            find("hydraboss_pools_landed_225"),
            find("hydraboss_pools_landed_270"),
            find("hydraboss_pools_landed_315"),
        )
    val lightning_caster = find("hydraboss_lightning_caster")
    val lightning = find("hydraboss_lightning_travel")
    val shock = find("hydraboss_shockwave")
    val fire_travel = find("hydraboss_fire_travel")
    val fire = find("hydraboss_fire")

    /** The claw and hasta combining (tsps, capture 1532). */
    val enchant_tips = find("xbows_enchanting_tips_spot")
}

/**
 * The Hydra's sounds, with the ids the tsps rsprox captures give (names hand-added to synth.sym).
 */
object HydraSynths : SynthReferences() {
    val magic = find("hydraextra_magic")
    val ranged = find("hydraextra_ranged")
    val switch = find("hydraextra_switch")
    val roar = find("hydraextra_roar")
    val geyser = find("hydraextra_geyser")
    val poison = find("hydraextra_poison")
    val poison_land = find("hydraextra_poison_land")
    val shock = find("cox_olm_lightning")
    val fire = find("hydraextra_fire")
    val fire_track = find("hydraextra_fire_track")
    val death = find("hydraextra_death")
    val door = find("hydraextra_door")
    val door_close = find("hydraextra_door_close")
    val machine = find("enchant_dragon_ring")
}

object HydraObjs : ObjReferences() {
    val hydra_eye = find("hydra_eye")
    val hydra_fang = find("hydra_fang")
    val hydra_heart = find("hydra_heart")
    val brimstone_ring = find("brimstone_ring")
    val hydra_claw = find("hydra_claw")
    val hydra_tail = find("hydra_tail")
    val hydra_bones = find("hydra_bones")
    val hydra_leather = find("hydra_leather")
    val ferocious_gloves = find("ferocious_gloves")
    val dragonhunter_lance = find("dragonhunter_lance")
    val zamorak_spear = find("zamorak_spear")
    val zamorak_hasta = find("zamorak_hasta")
    val boots_of_stone = find("boots_of_stone")
    val boots_of_brimstone = find("boots_of_brimstone")
    val granite_boots = find("granite_boots")
    val drake_claw = find("drake_claw")
    val bonecrusher = find("bonecrusher")
    val bonecrusher_necklace = find("bonecrusher_necklace")
    val dragonbone_necklace = find("dragonbone_necklace")
    val hydra_heads = find("poh_alchemical_hydra_head")
    val slayer_helm = find("slayer_helm")
    val slayer_helm_i = find("slayer_helm_i")
    val slayer_helm_hydra = find("slayer_helm_hydra")
    val slayer_helm_i_hydra = find("slayer_helm_i_hydra")
    val hammer = find("hammer")
    val coins = find("coins")
}

object HydraTimers : TimerReferences() {
    /** Drives a chamber: every player inside has it ticking each game tick. */
    val tick = find("hydra_tick")

    /** The Karuulm Slayer Dungeon's floor burning a player without the right boots. */
    val heat = find("karuulm_heat")
}

object HydraVarps : VarpReferences() {
    /**
     * The brimstone ring pieces the player has been given by the Hydra, in order (eye, fang,
     * heart).
     */
    val ring_pieces = find("isle_hydra_ring_pieces")

    /** The player's fastest Hydra kill, in ticks from its first attack; 0 for none. */
    val best_ticks = find("isle_hydra_best_ticks")
}

internal object HydraVarpBuilder : VarpBuilder() {
    init {
        build("isle_hydra_ring_pieces") {}
        build("isle_hydra_best_ticks") {}
    }
}

/**
 * The Hydra's forms in a team's chamber: the fight ([AlchemicalHydra]) moves and aims it, so the
 * engine never sets it on anyone, walks it about or lets it fight back on its own. Needs
 * `packCache`.
 */
internal object HydraNpcEdits : NpcEditor() {
    init {
        for (form in
            listOf(
                hydra_npcs.serpentine,
                hydra_npcs.electric,
                hydra_npcs.flame,
                hydra_npcs.enraged,
                hydra_npcs.to_electric,
                hydra_npcs.to_flame,
                hydra_npcs.to_enraged,
                hydra_npcs.dead,
            )) {
            edit(form) {
                defaultMode = NpcMode.None
                wanderRange = 0
                giveChase = false
                maxRange = LEASH
                heroCount = HERO_SLOTS
            }
        }
        edit(hydra_npcs.otto) { wanderRange = 0 }
    }

    /** Further than any two tiles of the chamber are apart. */
    const val LEASH = 60

    const val HERO_SLOTS = 16
}
