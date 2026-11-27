package org.rsmod.content.skills.farming.configs

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences

typealias farming_objs = FarmingObjs

typealias farming_locs = FarmingLocs

typealias farming_seqs = FarmingSeqs

typealias farming_npcs = FarmingNpcs

/** The tools and supplies farming uses. The names are the cache's internal names. */
object FarmingObjs : ObjReferences() {
    val rake = find("rake")
    val seed_dibber = find("dibber")
    val spade = find("spade")
    val gardening_trowel = find("gardening_trowel")
    val secateurs = find("secateurs")
    val magic_secateurs = find("fairy_enchanted_secateurs")
    val watering_can_0 = find("watering_can_0")
    val watering_can_1 = find("watering_can_1")
    val watering_can_2 = find("watering_can_2")
    val watering_can_3 = find("watering_can_3")
    val watering_can_4 = find("watering_can_4")
    val watering_can_5 = find("watering_can_5")
    val watering_can_6 = find("watering_can_6")
    val watering_can_7 = find("watering_can_7")
    val watering_can_8 = find("watering_can_8")
    val bucket = find("bucket_empty")
    val bucket_of_water = find("bucket_water")
    val compost = find("bucket_compost")
    val supercompost = find("bucket_supercompost")
    val ultracompost = find("bucket_ultracompost")
    val compost_potion_4 = find("supercompost_potion_4")
    val compost_potion_3 = find("supercompost_potion_3")
    val compost_potion_2 = find("supercompost_potion_2")
    val compost_potion_1 = find("supercompost_potion_1")
    val volcanic_ash = find("fossil_volcanic_ash")
    val vial = find("vial_empty")
    val plant_cure = find("plant_cure")
    val plant_pot_empty = find("plantpot_empty")
    val plant_pot_filled = find("plantpot_compost")
    val weeds = find("weeds")
    val coins = find("coins")

    /** Watering cans from empty (index 0) to full (index 8). */
    val watering_cans =
        listOf(
            watering_can_0,
            watering_can_1,
            watering_can_2,
            watering_can_3,
            watering_can_4,
            watering_can_5,
            watering_can_6,
            watering_can_7,
            watering_can_8,
        )

    val compost_potions =
        listOf(compost_potion_1, compost_potion_2, compost_potion_3, compost_potion_4)
}

/** Every patch base loc the isle's farm uses: the Farming Guild's, each on a varbit of its own. */
object FarmingLocs : LocReferences() {
    val allotment_west = find("farming_veg_patch_13")
    val allotment_east = find("farming_veg_patch_12")
    val flower = find("farming_flower_patch_6")
    val herb = find("farming_herb_patch_7")
    val bush = find("farming_bush_patch_5")
    val tree = find("farming_tree_patch_6")
    val fruit_tree = find("farming_fruit_tree_patch_6")
    val cactus = find("farming_cactus_patch_2")
    val celastrus = find("farming_celastrus_patch_1")
    val hespori = find("hespori_patch")
    val compost_bin = find("farming_compost_bigbin_guild")

    /** A plain fountain: watering cans and buckets are filled at it. */
    val fountain = find("fountain")
}

object FarmingNpcs : NpcReferences() {
    val tool_leprechaun = find("farming_tools_leprechaun")

    /** Alain, a tree gardener in the cache; on the isle he looks after every patch he can. */
    val gardener = find("farming_gardener_tree_1")
}

object FarmingSeqs : SeqReferences() {
    val rake = find("farming_raking")
    val dibber = find("farming_seed_dibbing")
    val dig = find("human_dig")
    val water = find("farming_watering")
    val pour = find("farming_pour_water")
    val cure = find("farming_plant_cure")
    val prune = find("pruning_mid_high")
    val pick_low = find("picking_low")
    val pick_high = find("picking_high")
    val pick_flower = find("farming_pick_mushroom")
    val fill_pot = find("farming_filling_plantpot")
    val take = find("human_pickuptable")
}

object FarmingTimers : TimerReferences() {
    /** Ticks on every player with something growing, so crops grow while they play. */
    val tick = find("farming_tick")
}

/** The client's picture of each patch. */
object FarmingVarBits : VarBitReferences() {
    val transmit_b = find("farming_transmit_b")
    val transmit_c = find("farming_transmit_c")
    val transmit_d = find("farming_transmit_d")
    val transmit_e = find("farming_transmit_e")
    val transmit_f = find("farming_transmit_f")
    val transmit_g = find("farming_transmit_g")
    val transmit_h = find("farming_transmit_h")
    val transmit_j = find("farming_transmit_j")
    val transmit_k = find("farming_transmit_k")
    val transmit_l = find("farming_transmit_l")
    val transmit_n = find("farming_transmit_n")
}

/**
 * Server-side state kept on the player, two varps per patch (see
 * [org.rsmod.content.skills.farming.model.PatchState]) and two for the compost bin. Needs
 * `packCache` and a line in `varp.sym` each.
 */
object FarmingVarps : VarpReferences() {
    val allotment_west_state = find("farming_allotment_west_state")
    val allotment_west_time = find("farming_allotment_west_time")
    val allotment_east_state = find("farming_allotment_east_state")
    val allotment_east_time = find("farming_allotment_east_time")
    val flower_state = find("farming_flower_state")
    val flower_time = find("farming_flower_time")
    val herb_state = find("farming_herb_state")
    val herb_time = find("farming_herb_time")
    val bush_state = find("farming_bush_state")
    val bush_time = find("farming_bush_time")
    val tree_state = find("farming_tree_state")
    val tree_time = find("farming_tree_time")
    val fruit_tree_state = find("farming_fruit_tree_state")
    val fruit_tree_time = find("farming_fruit_tree_time")
    val cactus_state = find("farming_cactus_state")
    val cactus_time = find("farming_cactus_time")
    val celastrus_state = find("farming_celastrus_state")
    val celastrus_time = find("farming_celastrus_time")
    val hespori_state = find("farming_hespori_state")
    val hespori_time = find("farming_hespori_time")
    val bin_state = find("farming_bin_state")
    val bin_time = find("farming_bin_time")
}

internal object FarmingVarpBuilder : VarpBuilder() {
    /** Declared before `init`, which runs in source order and reads it. */
    val VARP_NAMES: List<String> =
        listOf(
                "allotment_west",
                "allotment_east",
                "flower",
                "herb",
                "bush",
                "tree",
                "fruit_tree",
                "cactus",
                "celastrus",
                "hespori",
                "bin",
            )
            .flatMap { listOf("farming_${it}_state", "farming_${it}_time") }

    init {
        for (name in VARP_NAMES) {
            build(name) {}
        }
    }
}
