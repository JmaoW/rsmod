package org.rsmod.content.areas.misc.isleofsouls.barrows

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.inv.InvReferences
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.game.entity.npc.NpcMode

typealias barrows_npcs = BarrowsNpcs

typealias barrows_locs = BarrowsLocs

typealias barrows_objs = BarrowsObjs

typealias barrows_varps = BarrowsVarps

typealias barrows_varbits = BarrowsVarbits

typealias barrows_timers = BarrowsTimers

typealias barrows_interfaces = BarrowsInterfaces

typealias barrows_seqs = BarrowsSeqs

typealias barrows_spotanims = BarrowsSpotanims

object BarrowsNpcs : NpcReferences() {
    val ahrim = find("barrows_ahrim")
    val dharok = find("barrows_dharok")
    val guthan = find("barrows_guthan")
    val karil = find("barrows_karil")
    val torag = find("barrows_torag")
    val verac = find("barrows_verac")

    /** Cyreg Paddlehorn, the boatman of the Swamp Boaty. */
    val cyreg = find("route_cyreg_paddlehorn")

    // The crypt creatures that come out of the tunnel doors.
    val skeleton_armed = find("barrows_skeleton_armed")
    val skeleton_armed_2 = find("barrows_skeleton_armed2")
    val skeleton_unarmed = find("barrows_skeleton_unarmed")
    val skeleton_unarmed_2 = find("barrows_skeleton_unarmed2")
    val bloodworm = find("barrows_bloodworm")
    val rat = find("barrows_rat")
    val giant_rat = find("barrows_giantrat")
    val giant_rat_2 = find("barrows_giantrat2")
    val giant_rat_3 = find("barrows_giantrat3")
    val spider = find("barrows_spider")
    val giant_spider = find("barrows_giantspider")
}

object BarrowsLocs : LocReferences() {
    /** The Swamp Boaty at Mort'ton ("Board", "Quick-board"). The isle has a copy of it. */
    val boat = find("route_rowboat_mortton")

    // The crypt's staircases up to the mounds.
    val stairs_ahrim = find("barrows_stairs_ahrim")
    val stairs_dharok = find("barrows_stairs_dharok")
    val stairs_guthan = find("barrows_stairs_guthan")
    val stairs_karil = find("barrows_stairs_karil")
    val stairs_torag = find("barrows_stairs_torag")
    val stairs_verac = find("barrows_stairs_verac")

    val sarcophagus_ahrim = find("barrow_ahrim_sarcophagus")
    val sarcophagus_dharok = find("barrow_dharok_sarcophagus")
    val sarcophagus_guthan = find("barrow_guthan_sarcophagus")
    val sarcophagus_karil = find("barrow_karil_sarcophagus")
    val sarcophagus_torag = find("barrow_torag_sarcophagus")
    val sarcophagus_verac = find("barrow_verac_sarcophagus")

    /**
     * The tunnels' four exit ladders. They are one loc each in the cache, all four shown by the one
     * `barrows_ladder_visible` varbit, so every corner room has its way out.
     */
    val ladder_a = find("barrows_ladder_a")
    val ladder_c = find("barrows_ladder_c")
    val ladder_g = find("barrows_ladder_g")
    val ladder_i = find("barrows_ladder_i")

    /** What the ladders show as: "Climb-up". */
    val ladder = find("barrows_ladder")

    /** The chest in the middle: the multiloc, its closed state ("Open") and its open one. */
    val chest = find("barrows_stone_chest")
    val chest_closed = find("barrows_stone_chest_closed")
    val chest_open = find("barrows_stone_chest_open")

    /** The dry stone wall round the hill; three more pieces of it close the north gate. */
    val drystone_wall = find("barrows_drystonewall+grass")

    /** The doors' unlocked states: the only ones with an "Open" option. */
    val door_unlocked_r = find("barrows_door_unlocked_r")
    val door_unlocked_l = find("barrows_door_unlocked_l")

    /** The doors as the map has them: one multiloc per corridor and leaf, a to p. */
    val doors_r = ('a'..'p').map { find("barrows_door_${it}_r") }
    val doors_l = ('a'..'p').map { find("barrows_door_${it}_l") }

    /** A crossing's open leaves, and the invisible wall that stands in each doorway meanwhile. */
    val door_inactive_r = find("barrows_door_inactive_r")
    val door_inactive_l = find("barrows_door_inactive_l")
    val inviswall = find("inviswall")
}

object BarrowsObjs : ObjReferences() {
    val coins = find("coins")
    val mind_rune = find("mindrune")
    val chaos_rune = find("chaosrune")
    val death_rune = find("deathrune")
    val blood_rune = find("bloodrune")
    val bolt_rack = find("barrows_karil_ammo")
    val loop_half = find("keyhalf2")
    val tooth_half = find("keyhalf1")
    val dragon_med_helm = find("dragon_med_helm")
    val clue_box_elite = find("league_clue_box_elite")
    val spade = find("spade")
}

object BarrowsVarps : VarpReferences() {
    /** Bit n is set once brother n (0 Ahrim ... 5 Verac) has been killed this run. */
    val killed = find("isle_barrows_killed")

    /** The brother whose crypt leads to the tunnels, plus 1: 0 until the run's first dig. */
    val tunnel = find("isle_barrows_tunnel")

    /** The crypt monsters' combat levels so far, up to 1000. */
    val points = find("isle_barrows_points")

    /**
     * The tunnels' layout: the random seed shifted left 4 bits, plus the room the layout leads away
     * from. 0 before the tunnels are first entered.
     */
    val layout = find("isle_barrows_layout")

    /** Bit 0 the puzzle door is solved, bit 1 the chest has been looted. */
    val flags = find("isle_barrows_flags")

    /** The brothers' gear wear: 3 pieces of 10 bits in each of 8 varps. */
    val wear = (0 until 8).map { find("isle_barrows_wear_$it") }
}

internal object BarrowsVarpBuilder : VarpBuilder() {
    init {
        build("isle_barrows_killed") { permanent = true }
        build("isle_barrows_tunnel") { permanent = true }
        build("isle_barrows_points") { permanent = true }
        build("isle_barrows_layout") { permanent = true }
        build("isle_barrows_flags") { permanent = true }
        for (index in 0 until 8) {
            build("isle_barrows_wear_$index") { permanent = true }
        }
    }
}

object BarrowsVarbits : VarBitReferences() {
    val killed_ahrim = find("barrows_killed_ahrim")
    val killed_dharok = find("barrows_killed_dharok")
    val killed_guthan = find("barrows_killed_guthan")
    val killed_karil = find("barrows_killed_karil")
    val killed_torag = find("barrows_killed_torag")
    val killed_verac = find("barrows_killed_verac")

    /** The reward potential the overlay shows as a percentage of 1012. */
    val points = find("barrows_killed_monster")
    val killed_count = find("barrows_killed_count")

    /** The 16 doors, a to p: 0 unlocked, 1 locked. */
    val doors = ('a'..'p').map { find("barrows_door_$it") }

    /** 1 shows the exit ladders. */
    val ladder_visible = find("barrows_ladder_visible")

    /** 1 shows the chest open. */
    val chest_open = find("barrows_chest_open")
}

object BarrowsTimers : TimerReferences() {
    /** Runs on every player every tick, to watch whether they are in the Barrows. */
    val tick = find("barrows_tick")
}

object BarrowsInterfaces : InterfaceReferences() {
    /** The progress overlay: the six brothers and the reward potential. */
    val overlay = find("barrows_overlay")

    /** The pattern on the door into the chest room. */
    val puzzle = find("barrows_puzzle")

    /** The chest's rewards. */
    val reward = find("barrows_reward")
}

object BarrowsComponents : ComponentReferences() {
    /** The slot the puzzle opens in, over the middle of the game view (tsps). */
    val puzzle_target = find("toplevel_osrs_stretch:viewport_tracker_back")

    /** The three shapes of the pattern. */
    val puzzle_sequence =
        listOf(find("barrows_puzzle:1"), find("barrows_puzzle:2"), find("barrows_puzzle:3"))

    /** The three answers: the buttons, and the shapes on them. */
    val puzzle_buttons =
        listOf(find("barrows_puzzle:a"), find("barrows_puzzle:b"), find("barrows_puzzle:c"))
    val puzzle_pics =
        listOf(
            find("barrows_puzzle:pic_a"),
            find("barrows_puzzle:pic_b"),
            find("barrows_puzzle:pic_c"),
        )

    val reward_frame = find("barrows_reward:frame")
    val reward_items = find("barrows_reward:items")
}

object BarrowsInvs : InvReferences() {
    /** The reward screens' shared inventory, which the Barrows reward screen draws. */
    val reward = find("trail_rewardinv")
}

object BarrowsSeqs : SeqReferences() {
    val dig = find("human_dig")
    val climb = find("human_reachforladder")

    // The brothers' attacks and blocks, as tsps's rsprox captures show them (npc 1672-1677).
    val ahrim_attack = find("human_castwave_staff")
    val dharok_attack = find("barrow_dharok_crush")
    val guthan_attack = find("barrows_war_spear_stab")
    val karil_attack = find("barrows_repeating_crossbow_fire")
    val torag_attack = find("barrow_torag_crush")
    val verac_attack = find("barrow_guthan_crush")
    val ahrim_defend = find("barrows_quarterstaff_defend")
    val unarmed_defend = find("human_unarmedblock")
    val guthan_defend = find("human_spear_block")
    val verac_defend = find("barrow_guthan_defend")
}

object BarrowsSpotanims : SpotanimReferences() {
    /** Ahrim's casting graphic and its flight (Fire Wave's, as in the real game). */
    val ahrim_cast = find("firewave_casting")
    val ahrim_travel = find("firewave_travel")
    val ahrim_impact = find("firewave_impact")

    /** Karil's bolt. */
    val karil_travel = find("crossbowbolt_travel")

    /** Guthan's heal and Torag's drain, shown on the brother and the player. */
    val guthan_heal = find("barrows_guthan_effect")
    val torag_drain = find("barrows_torag_effect")
    val karil_drain = find("barrows_karil_tainted_shot")
}

/**
 * What the brothers and the crypt creatures need. A brother is only set on a player by [Barrows]
 * (it spawns beside whoever searched the sarcophagus and fights only them), so none of them wander
 * or move on their own; Ahrim and Karil shoot from a distance. Needs `packCache`.
 */
internal object BarrowsNpcEdits : NpcEditor() {
    init {
        // The cache gives the brothers no attack or block anims (only Verac had a block).
        val anims =
            mapOf(
                BarrowsNpcs.ahrim to (BarrowsSeqs.ahrim_attack to BarrowsSeqs.ahrim_defend),
                BarrowsNpcs.dharok to (BarrowsSeqs.dharok_attack to BarrowsSeqs.unarmed_defend),
                BarrowsNpcs.guthan to (BarrowsSeqs.guthan_attack to BarrowsSeqs.guthan_defend),
                BarrowsNpcs.karil to (BarrowsSeqs.karil_attack to BarrowsSeqs.unarmed_defend),
                BarrowsNpcs.torag to (BarrowsSeqs.torag_attack to BarrowsSeqs.unarmed_defend),
                BarrowsNpcs.verac to (BarrowsSeqs.verac_attack to BarrowsSeqs.verac_defend),
            )
        for ((type, seqs) in anims) {
            val ranged = type == BarrowsNpcs.ahrim || type == BarrowsNpcs.karil
            edit(type) {
                defaultMode = NpcMode.None
                wanderRange = 0
                maxRange = LEASH
                if (ranged) {
                    attackRange = RANGED_ATTACK_RANGE
                }
                giveChase = true
                param[params.attack_anim] = seqs.first
                param[params.defend_anim] = seqs.second
            }
        }
        for (type in
            listOf(
                BarrowsNpcs.skeleton_armed,
                BarrowsNpcs.skeleton_armed_2,
                BarrowsNpcs.skeleton_unarmed,
                BarrowsNpcs.skeleton_unarmed_2,
                BarrowsNpcs.bloodworm,
                BarrowsNpcs.rat,
                BarrowsNpcs.giant_rat,
                BarrowsNpcs.giant_rat_2,
                BarrowsNpcs.giant_rat_3,
                BarrowsNpcs.spider,
                BarrowsNpcs.giant_spider,
            )) {
            edit(type) {
                defaultMode = NpcMode.None
                wanderRange = 0
                maxRange = LEASH
                giveChase = true
            }
        }
    }

    /** Further than any two tiles of the crypt are apart, so a brother never gives up. */
    const val LEASH = 40

    const val RANGED_ATTACK_RANGE = 8
}
