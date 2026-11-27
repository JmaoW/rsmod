package org.rsmod.content.skills.farming.configs

import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.varbit.VarBitType
import org.rsmod.game.type.varp.VarpType

/**
 * The isle's patches. Each is one of the Farming Guild's patch locs, and each of those is drawn
 * from a transmit varbit of its own, so they can all stand together. A player's crop in a patch is
 * kept in [state] and [time] (see [org.rsmod.content.skills.farming.model.PatchState]); the
 * client's picture of it is [varbit]. Every copy of a patch's loc shows the same crop.
 */
enum class FarmingPatch(
    val key: String,
    val kind: PatchKind,
    val loc: LocType,
    val varbit: VarBitType,
    val state: VarpType,
    val time: VarpType,
) {
    AllotmentWest(
        "allotment_west",
        PatchKind.Allotment,
        FarmingLocs.allotment_west,
        FarmingVarBits.transmit_d,
        FarmingVarps.allotment_west_state,
        FarmingVarps.allotment_west_time,
    ),
    AllotmentEast(
        "allotment_east",
        PatchKind.Allotment,
        FarmingLocs.allotment_east,
        FarmingVarBits.transmit_c,
        FarmingVarps.allotment_east_state,
        FarmingVarps.allotment_east_time,
    ),
    Flower(
        "flower",
        PatchKind.Flower,
        FarmingLocs.flower,
        FarmingVarBits.transmit_h,
        FarmingVarps.flower_state,
        FarmingVarps.flower_time,
    ),
    Herb(
        "herb",
        PatchKind.Herb,
        FarmingLocs.herb,
        FarmingVarBits.transmit_e,
        FarmingVarps.herb_state,
        FarmingVarps.herb_time,
    ),
    Bush(
        "bush",
        PatchKind.Bush,
        FarmingLocs.bush,
        FarmingVarBits.transmit_b,
        FarmingVarps.bush_state,
        FarmingVarps.bush_time,
    ),
    Tree(
        "tree",
        PatchKind.Tree,
        FarmingLocs.tree,
        FarmingVarBits.transmit_g,
        FarmingVarps.tree_state,
        FarmingVarps.tree_time,
    ),
    FruitTree(
        "fruit_tree",
        PatchKind.FruitTree,
        FarmingLocs.fruit_tree,
        FarmingVarBits.transmit_k,
        FarmingVarps.fruit_tree_state,
        FarmingVarps.fruit_tree_time,
    ),
    Cactus(
        "cactus",
        PatchKind.Cactus,
        FarmingLocs.cactus,
        FarmingVarBits.transmit_f,
        FarmingVarps.cactus_state,
        FarmingVarps.cactus_time,
    ),
    Celastrus(
        "celastrus",
        PatchKind.Celastrus,
        FarmingLocs.celastrus,
        FarmingVarBits.transmit_l,
        FarmingVarps.celastrus_state,
        FarmingVarps.celastrus_time,
    ),
    Hespori(
        "hespori",
        PatchKind.Hespori,
        FarmingLocs.hespori,
        FarmingVarBits.transmit_j,
        FarmingVarps.hespori_state,
        FarmingVarps.hespori_time,
    );

    companion object {
        fun ofLoc(id: Int): FarmingPatch? = entries.firstOrNull { it.loc.id == id }
    }
}
