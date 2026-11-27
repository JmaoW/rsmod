package org.rsmod.content.areas.misc.isleofsouls.cerberus

import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.game.entity.npc.NpcMode

typealias cerberus_npcs = CerberusNpcs

typealias cerberus_locs = CerberusLocs

typealias cerberus_seqs = CerberusSeqs

typealias cerberus_spotanims = CerberusSpotanims

typealias cerberus_objs = CerberusObjs

typealias cerberus_timers = CerberusTimers

object CerberusNpcs : NpcReferences() {
    /**
     * Cerberus awake: the one with "Attack". The drop table, the tasks and the collection log know
     * her by this type.
     */
    val boss = find("cerberus_attacking")

    /** Cerberus asleep in the middle of her chamber: no options, cannot be attacked. */
    val sitting = find("cerberus_sitting")

    /** The three Summoned Souls, one a style. None of them can be attacked. */
    val soul_melee = find("cerberus_spectre_melee")
    val soul_ranged = find("cerberus_spectre_ranged")
    val soul_magic = find("cerberus_spectre_magic")

    /** The Key Master, at the crossing of the gates' room: "Talk-to" and "Listen". */
    val key_master = find("keeper_of_keys")

    /**
     * Cerberus (Echo) awake, made from the cache's unused Deadman Cerberus (the same model and
     * animations, with "Attack"): renamed, recoloured and given the Echo's stats by
     * [EchoCerberusNpcEdits]. Her drop table and tasks know her by this type.
     */
    val echo_boss = find("deadman_breach_cerberus")

    /**
     * Cerberus (Echo) asleep, made from the cache's unused "resetting" Cerberus (no options): it
     * sits and is recoloured like the Echo by [EchoCerberusNpcEdits].
     */
    val echo_sitting = find("cerberus_resetting")
}

object CerberusLocs : LocReferences() {
    /** The cave in the Taverley Dungeon's hellhound area that leads to the Key Master: "Crawl". */
    val taverley_cave_a = find("hellhound_cave_entrance_a_01")
    val taverley_cave_b = find("hellhound_cave_entrance_b_02")
    val taverley_cave_c = find("hellhound_cave_entrance_c_03")

    /** The cave in the Key Master's room back to the Taverley Dungeon: "Crawl". */
    val lair_cave_1 = find("hellhound_cave_entrance_01")
    val lair_cave_2 = find("hellhound_cave_entrance_02")
    val lair_cave_3 = find("hellhound_cave_entrance_03")

    /** The three iron winches that open the gates to the lairs: "Turn" and "Peek". */
    val winch = find("hellhound_winch")

    /** The portcullis at the south end of a lair, which leads back to the Key Master: "Exit". */
    val portcullis = find("hellhound_iron_gate_active")

    /** The wall of flames across a lair's passage while Cerberus is awake: "Pass", "Quick Pass". */
    val flames = find("hellhound_firewall")
}

object CerberusSeqs : SeqReferences() {
    val sit = find("cerberus_idle_sitting")
    val stand_up = find("cerberus_idle_to_stand")
    val sit_down = find("cerberus_stand_to_sit")
    val bite = find("cerberus_bite")
    val ranged = find("cerberus_attack_range")
    val magic = find("cerberus_fire_breath")
    val howl = find("cerberus_howl")
    val lava = find("cerberus_special_attack_spray")
    val soul_melee = find("spectre_ghost_melee_attack")
    val soul_ranged = find("spectre_ghost_range_attack")
    val soul_magic = find("spectre_ghost_mage_attack")
    val crawl = find("human_crawling")
    val winch = find("human_turn_iron_winch")
}

object CerberusSpotanims : SpotanimReferences() {
    /** The magic attack's smooth black ball, and where it lands. */
    val magic_travel = find("hh_hellfire_burst")
    val magic_impact = find("hh_hellfire_hit")

    /** The ranged attack's ball of spikes, and where it lands. */
    val ranged_travel = find("hh_bone_ball_spin")
    val ranged_impact = find("hh_bone_ball_burst")

    /** A lava ball in flight, and the pool of fire it leaves on its tile. */
    val lava_travel = find("fire_liquid")
    val lava_pool = find("cerberus_special_attack_flame")

    /**
     * The melee soul's projectile. The cache names no projectile for the other two souls; they use
     * Cerberus' own ranged and magic balls (a guess).
     */
    val soul_melee_travel = find("spectre_melee_proj")

    /**
     * The Echo's versions of the above: the cache keeps Raging Echoes' recoloured copies under
     * `league_5_`.
     */
    val echo_magic_travel = find("league_5_hh_hellfire_burst")
    val echo_magic_impact = find("league_5_hh_hellfire_hit")
    val echo_ranged_travel = find("league_5_hh_bone_ball_spin")
    val echo_ranged_impact = find("league_5_hh_bone_ball_burst")
    val echo_lava_travel = find("league_5_fire_liquid")
    val echo_lava_pool = find("league_5_cerberus_special_attack_flame")
    val echo_soul_melee_travel = find("league_5_spectre_melee_proj")

    /** A smouldering stone fusing with a tool. */
    val smoulder = find("smoulderstone_create_tools")
}

object CerberusObjs : ObjReferences() {
    val primordial_crystal = find("primordial_crystal")
    val pegasian_crystal = find("pegasian_crystal")
    val eternal_crystal = find("eternal_crystal")
    val smouldering_stone = find("smouldering_stone")

    val dragon_boots = find("dragon_boots")
    val ranger_boots = find("boots_ranger")
    val infinity_boots = find("magictraining_infinityboots")
    val primordial_boots = find("primordial_boots")
    val pegasian_boots = find("pegasian_boots")
    val eternal_boots = find("eternal_boots")

    val dragon_axe = find("dragon_axe")
    val dragon_pickaxe = find("dragon_pickaxe")
    val dragon_harpoon = find("dragon_harpoon")
    val infernal_axe = find("infernal_axe")
    val infernal_pickaxe = find("infernal_pickaxe")
    val infernal_harpoon = find("infernal_harpoon")

    /** The spectral shield halves a soul's prayer drain; the elysian lowers its damage to 22. */
    val spectral_spirit_shield = find("spectral")
    val elysian_spirit_shield = find("elysian")

    /** The Key master teleport, a drop of Cerberus': "Teleport" takes you to the Key Master. */
    val key_master_teleport = find("teleportscroll_cerberus")

    /**
     * The Asgarnia echo orb, a drop of Cerberus': carried through a winch, it leads to Cerberus
     * (Echo). It is not used up.
     */
    val echo_orb = find("infernal_echoing_orb")

    /** The dogsword, Cerberus (Echo)'s unique drop. */
    val dogsword = find("echo_godsword")
}

object CerberusTimers : TimerReferences() {
    /** Drives a lair: every player inside has it ticking each game tick. */
    val tick = find("cerberus_tick")
}

/**
 * What Cerberus and her souls need in a team's lair: [Cerberus] aims her at the players (she never
 * hunts or turns on her own), she follows them anywhere in the chamber and attacks from up to
 * [ATTACK_RANGE] tiles, and every hit on her is counted for whoever did the most damage. The souls
 * stand where they are put. Needs `packCache`.
 */
internal object CerberusNpcEdits : NpcEditor() {
    init {
        edit(cerberus_npcs.boss) {
            defaultMode = NpcMode.None
            maxRange = LAIR_LEASH
            attackRange = ATTACK_RANGE
            giveChase = true
            heroCount = HERO_SLOTS
        }
        edit(cerberus_npcs.sitting) { defaultMode = NpcMode.None }
        for (soul in listOf(cerberus_npcs.soul_melee, cerberus_npcs.soul_ranged)) {
            edit(soul) { defaultMode = NpcMode.None }
        }
        edit(cerberus_npcs.soul_magic) { defaultMode = NpcMode.None }
    }

    /** Further than any two tiles of the lair are apart, so a chase is never dropped. */
    const val LAIR_LEASH = 40

    /**
     * How far she attacks from (the wiki: "from a greater distance, to discourage safe-spotting").
     * The chamber is 19 tiles wide; 10 is a guess.
     */
    const val ATTACK_RANGE = 10

    /** How many players' damage is kept to decide who gets the drops. */
    const val HERO_SLOTS = 16
}
