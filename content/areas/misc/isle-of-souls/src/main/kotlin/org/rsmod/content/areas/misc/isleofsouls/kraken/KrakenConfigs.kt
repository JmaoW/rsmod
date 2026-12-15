package org.rsmod.content.areas.misc.isleofsouls.kraken

import org.rsmod.api.type.builders.varobjbit.VarObjBitBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.game.entity.npc.NpcMode

typealias kraken_npcs = KrakenNpcs

typealias kraken_locs = KrakenLocs

typealias kraken_seqs = KrakenSeqs

typealias kraken_spotanims = KrakenSpotanims

typealias kraken_objs = KrakenObjs

typealias kraken_timers = KrakenTimers

object KrakenNpcs : NpcReferences() {
    /** The big whirlpool (496, 5x5) the Kraken sleeps under: "Disturb". */
    val boss_whirlpool = find("slayer_kraken_boss_whirlpool")

    /** The Kraken (494, 4x4). The drop table, kill count, tasks and pet know it by this type. */
    val boss = find("slayer_kraken_boss")

    /** The four small whirlpools (5534) round the big one, each hiding a tentacle. */
    val tentacle_whirlpool = find("slayer_kraken_boss_tentacle_whirlpool")

    /** An Enormous Tentacle (5535, 2x2). */
    val tentacle = find("slayer_kraken_boss_tentacle")

    /**
     * A cave kraken (the cove's ordinary ones,
     * [org.rsmod.content.areas.misc.isleofsouls.dungeons.DungeonKrakenScript]).
     */
    val cave_kraken = find("slayer_kraken")

    /** Lieve McCracken, who enhances tridents with kraken tentacles. */
    val lieve = find("slayer_kraken_cove_lieve")
}

object KrakenLocs : LocReferences() {
    /** The crevice in Kraken Cove that leads to the boss pool: "Enter", "Private" and "Peek". */
    val entrance = find("slayer_cave_kraken_boss_entrance")

    /** The crevice in the boss pool that leads back to the cove: "Use". */
    val exit = find("slayer_cave_kraken_boss_exit")
}

object KrakenSeqs : SeqReferences() {
    /** The Kraken (and a cave kraken) rising out of the water. */
    val arise = find("slayer_kraken_arise")

    /** The Kraken's cast: its model's animations are named after the Swan Queen. */
    val cast = find("swan_queen_spellcast")

    /** A tentacle rising out of its whirlpool. */
    val tentacle_rise = find("tentacle_monster_spawn")

    val tentacle_attack = find("tentacle_monster_attack")

    /** A player throwing a fishing explosive. */
    val throw_explosive = find("human_throw")

    /** Squeezing through a crevice. */
    val crawl = find("human_crawling")
}

object KrakenSpotanims : SpotanimReferences() {
    /** The Kraken's spell: the wiki says it looks like Fire Wave. */
    val boss_travel = find("firewave_travel")
    val boss_impact = find("firewave_impact")

    /** A tentacle's spell: the wiki says it looks like Water Wave. */
    val tentacle_travel = find("waterwave_travel")
    val tentacle_impact = find("waterwave_impact")

    /** The fishing explosive leaving the player's hand, and flying. */
    val explosive_launch = find("vial_launch")
    val explosive_travel = find("vial_travel")
}

object KrakenObjs : ObjReferences() {
    val fishing_explosive = find("fishing_explosive")
    val kraken_tentacle = find("kraken_tentacle")
    val abyssal_whip = find("abyssal_whip")
    val abyssal_tentacle = find("abyssal_tentacle")
    val magic_fang = find("magic_fang")
    val chisel = find("chisel")
    val trident_full = find("tots")
    val trident = find("tots_charged")
    val trident_uncharged = find("tots_uncharged")
    val trident_e = find("tots_i_charged")
    val trident_e_uncharged = find("tots_i_uncharged")
    val toxic_trident = find("toxic_tots_charged")
    val toxic_trident_uncharged = find("toxic_tots_uncharged")
    val toxic_trident_e = find("toxic_tots_i_charged")
    val toxic_trident_e_uncharged = find("toxic_tots_i_uncharged")
}

/**
 * Attacks an abyssal tentacle holds beyond its own 10,000, given by combining two tentacles (up to
 * 10,000 more). They sit above `charges_16383` (the attacks made, bits 0-13) in the same var and
 * are used first. Needs a sym line in `varobj.sym`.
 */
object KrakenVarObjs : VarObjBitBuilder() {
    val tentacle_extra =
        build("abyssal_tentacle_extra_attacks") {
            startBit = 14
            endBit = 27
        }
}

object KrakenTimers : TimerReferences() {
    /** Drives a pool: every player inside has it ticking each game tick. */
    val tick = find("kraken_tick")
}

/**
 * The Kraken and its tentacles sit in the water: they cast from where they are and never move, so
 * they need a range that reaches the whole pool and no chase. They wait until a player disturbs
 * them (the run aims them). Every hit on the Kraken is kept to decide who gets the drops. Needs
 * `packCache`.
 */
internal object KrakenNpcEdits : NpcEditor() {
    init {
        edit(kraken_npcs.boss) {
            defaultMode = NpcMode.None
            attackRange = ATTACK_RANGE
            giveChase = false
            maxRange = POOL_LEASH
            heroCount = HERO_SLOTS
        }
        edit(kraken_npcs.tentacle) {
            defaultMode = NpcMode.None
            attackRange = ATTACK_RANGE
            giveChase = false
            maxRange = POOL_LEASH
        }
    }

    /** Further than any two tiles of the pool are apart. */
    const val ATTACK_RANGE = 20

    const val POOL_LEASH = 40

    const val HERO_SLOTS = 16
}
