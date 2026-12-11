package org.rsmod.content.areas.misc.isleofsouls.corp

import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.game.entity.npc.NpcMode

typealias corp_npcs = CorpNpcs

typealias corp_locs = CorpLocs

typealias corp_seqs = CorpSeqs

typealias corp_spotanims = CorpSpotanims

typealias corp_objs = CorpObjs

typealias corp_timers = CorpTimers

typealias corp_varbits = CorpVarbits

typealias corp_interfaces = CorpInterfaces

object CorpNpcs : NpcReferences() {
    /**
     * The Corporeal Beast (319, 5x5). The drop table, kill count, tasks and pet know it by this.
     */
    val beast = find("corp_beast")

    /** The dark energy core (320): it leeches life from players beside it for the Beast. */
    val dark_core = find("dark_core")
}

object CorpLocs : LocReferences() {
    /**
     * The cave (678, 5x5) that leads into the lair: "Enter". The real one stands in the Wilderness
     * north-east of the Ferox Enclave; the isle has a copy of it in the Revenant Caves.
     */
    val cave = find("corp_cave_entrance")

    /** The lair's way back out (679), at the west end of the lobby: "Exit". */
    val cave_exit = find("corp_cave_exit")

    /**
     * The passage (677, 3 tiles wide) between the lobby and the Beast's room: "Go-through", "Peek".
     */
    val passage = find("corp_beast_entrance")
}

object CorpSeqs : SeqReferences() {
    /** The melee swipe (1683): capture. */
    val swipe = find("corpbeast_swiping_attack")

    /** The splitting magic (1679): capture. */
    val shoot_split = find("corpbeast_sprite_shoot_1")

    /** The plain magic attack (1680): RuneLite's name, by elimination (tsps). */
    val shoot_plain = find("corpbeast_sprite_shoot_2")

    /** The draining magic (1681): capture. */
    val shoot_drain = find("corpbeast_sprite_shoot_3")

    /** The stomp on players standing under it (1686, RuneLite's CORP_DOUBLE_STOMP). */
    val stomp = find("corp_double_stomp")

    /** Squeezing into the cave and out of it (a guess: the capture took a games necklace). */
    val crawl = find("human_crawling")
}

object CorpSpotanims : SpotanimReferences() {
    /** The draining magic's projectile (314): capture. */
    val drain_travel = find("corp_spirit_beast_weak_proj")

    /** The splitting magic's projectile and its splits (315): capture. */
    val split_travel = find("corp_spirit_beast_mid_proj")

    /** The plain magic attack's projectile (316): RuneLite, not captured. */
    val plain_travel = find("corp_spirit_beast_strong_proj")

    /** Where a split lands (1836): capture. */
    val split_splash = find("corp_magic_splash")

    /** The dark energy core flying to a player (319): RuneLite's DARK_CORE_JUMP. */
    val core_jump = find("dark_core_jump")
}

object CorpObjs : ObjReferences() {
    val spirit_shield = find("spirit_shield")
    val blessed_spirit_shield = find("blessed_spirit_shield")
    val holy_elixir = find("holy_elixir")
    val arcane_sigil = find("arcane_sigil")
    val spectral_sigil = find("spectral_sigil")
    val elysian_sigil = find("elysian_sigil")
    val arcane_spirit_shield = find("arcane")
    val spectral_spirit_shield = find("spectral")
    val elysian_spirit_shield = find("elysian")
    val hammer = find("hammer")
}

object CorpTimers : TimerReferences() {
    /** Drives a lair: every player inside has it ticking each game tick. */
    val tick = find("corp_tick")
}

object CorpVarbits : VarBitReferences() {
    /** The damage the overlay shows ("Damage: N", "Damage: Lots!" from 4,000; script 693). */
    val damage = find("corp_beast_damage")
}

object CorpInterfaces : InterfaceReferences() {
    /** The overlay in the Beast's room (13) that shows the damage dealt to it. */
    val overlay = find("corp_beast")
}

/**
 * What the Beast and its core need in a team's lair: [CorporealBeast] aims the Beast at the players
 * in its room (it never hunts on its own), it casts from up to [ATTACK_RANGE] tiles and walks after
 * its target, and every hit on it is counted for whoever did the most damage. The core never
 * attacks, walks or turns on anyone. Needs `packCache`.
 */
internal object CorpNpcEdits : NpcEditor() {
    init {
        edit(corp_npcs.beast) {
            defaultMode = NpcMode.None
            attackRange = ATTACK_RANGE
            giveChase = true
            maxRange = LAIR_LEASH
            heroCount = HERO_SLOTS
        }
        edit(corp_npcs.dark_core) {
            defaultMode = NpcMode.None
            giveChase = false
            wanderRange = 0
        }
    }

    /** tsps (Offline_Scape): the Beast attacks from up to 15 tiles; the capture saw 14. */
    const val ATTACK_RANGE = 15

    /** Further than any two tiles of the room are apart, so a chase is never dropped. */
    const val LAIR_LEASH = 60

    const val HERO_SLOTS = 16
}
