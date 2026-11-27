package org.rsmod.content.other.cluescrolls

import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.inv.InvReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.varp.VarpType

typealias clue_objs = ClueObjs

object ClueObjs : ObjReferences() {
    /** The scroll boxes (the cache's Leagues "clue boxes"): stackable, opened for a clue scroll. */
    val box_beginner = find("league_clue_box_beginner")
    val box_easy = find("league_clue_box_easy")
    val box_medium = find("league_clue_box_medium")
    val box_hard = find("league_clue_box_hard")
    val box_elite = find("league_clue_box_elite")
    val box_master = find("league_clue_box_master")

    val casket_beginner = find("trail_reward_casket_beginner")
    val casket_easy = find("trail_reward_casket_easy")
    val casket_medium = find("trail_reward_casket_medium")
    val casket_hard = find("trail_reward_casket_hard")
    val casket_elite = find("trail_reward_casket_elite")
    val casket_master = find("trail_reward_casket_master")

    val geode_beginner = find("mining_clue_geode_beginner")
    val geode_easy = find("mining_clue_geode_easy")
    val geode_medium = find("mining_clue_geode_medium")
    val geode_hard = find("mining_clue_geode_hard")
    val geode_elite = find("mining_clue_geode_elite")

    val nest_beginner = find("wc_clue_nest_beginner")
    val nest_easy = find("wc_clue_nest_easy")
    val nest_medium = find("wc_clue_nest_medium")
    val nest_hard = find("wc_clue_nest_hard")
    val nest_elite = find("wc_clue_nest_elite")

    val bottle_beginner = find("fishing_clue_bottle_beginner")
    val bottle_easy = find("fishing_clue_bottle_easy")
    val bottle_medium = find("fishing_clue_bottle_medium")
    val bottle_hard = find("fishing_clue_bottle_hard")
    val bottle_elite = find("fishing_clue_bottle_elite")

    val bird_nest_empty = find("bird_nest_empty")
}

object ClueInterfaces : InterfaceReferences() {
    /** The reward screen: its onload script draws the items of [ClueInvs.reward]. */
    val reward_screen = find("trail_rewardscreen")
}

object ClueComponents : ComponentReferences() {
    val reward_close = find("trail_rewardscreen:com_4")
}

object ClueInvs : InvReferences() {
    val reward = find("trail_rewardinv")
}

object ClueVarBits : VarBitReferences() {
    /** Arthur the Clue Hunter's switch: set, the skills hand out no geodes, nests or bottles. */
    val vessels_disabled = find("vesseled_clues_disabled")
}

/** The collection log's "<tier> clues completed" counters, bumped as each casket is opened. */
object ClueVarps : VarpReferences() {
    val beginner_completed = find("clog_kc_beginner_clues_completed")
    val easy_completed = find("clog_kc_easy_clues_completed")
    val medium_completed = find("clog_kc_medium_clues_completed")
    val hard_completed = find("clog_kc_hard_clues_completed")
    val elite_completed = find("clog_kc_elite_clues_completed")
    val master_completed = find("clog_kc_master_clues_completed")
    val total_completed = find("clog_kc_total_clues_completed")

    fun completed(tier: ClueTier): VarpType =
        when (tier) {
            ClueTier.Beginner -> beginner_completed
            ClueTier.Easy -> easy_completed
            ClueTier.Medium -> medium_completed
            ClueTier.Hard -> hard_completed
            ClueTier.Elite -> elite_completed
            ClueTier.Master -> master_completed
        }
}

/** The items of one clue tier. Master has no geode, nest or bottle. */
class ClueTierObjs(
    val tier: ClueTier,
    val box: ObjType,
    val casket: ObjType,
    val geode: ObjType?,
    val nest: ObjType?,
    val bottle: ObjType?,
) {
    val vessels: List<ObjType>
        get() = listOfNotNull(geode, nest, bottle)

    companion object {
        private val o = ClueObjs

        val all: List<ClueTierObjs> =
            listOf(
                ClueTierObjs(
                    ClueTier.Beginner,
                    o.box_beginner,
                    o.casket_beginner,
                    o.geode_beginner,
                    o.nest_beginner,
                    o.bottle_beginner,
                ),
                ClueTierObjs(
                    ClueTier.Easy,
                    o.box_easy,
                    o.casket_easy,
                    o.geode_easy,
                    o.nest_easy,
                    o.bottle_easy,
                ),
                ClueTierObjs(
                    ClueTier.Medium,
                    o.box_medium,
                    o.casket_medium,
                    o.geode_medium,
                    o.nest_medium,
                    o.bottle_medium,
                ),
                ClueTierObjs(
                    ClueTier.Hard,
                    o.box_hard,
                    o.casket_hard,
                    o.geode_hard,
                    o.nest_hard,
                    o.bottle_hard,
                ),
                ClueTierObjs(
                    ClueTier.Elite,
                    o.box_elite,
                    o.casket_elite,
                    o.geode_elite,
                    o.nest_elite,
                    o.bottle_elite,
                ),
                ClueTierObjs(ClueTier.Master, o.box_master, o.casket_master, null, null, null),
            )

        fun of(tier: ClueTier): ClueTierObjs = all[tier.ordinal]
    }
}

/**
 * Geodes, nests and bottles stack, like the scroll boxes, so a skiller can carry any number of each
 * tier (the game lets you hold only one). Needs `packCache`.
 */
internal object ClueVesselEdits : ObjEditor() {
    init {
        for (tier in ClueTierObjs.all) {
            for (vessel in tier.vessels) {
                edit(vessel) { stackable = true }
            }
        }
    }
}
