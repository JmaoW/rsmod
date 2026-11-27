package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.movement.MoveRestrict

typealias thermy_npcs = ThermyNpcs

typealias thermy_locs = ThermyLocs

typealias thermy_seqs = ThermySeqs

typealias thermy_spotanims = ThermySpotanims

typealias thermy_objs = ThermyObjs

typealias thermy_timers = ThermyTimers

object ThermyNpcs : NpcReferences() {
    /**
     * The Thermonuclear smoke devil (499, 4x4). The drop table, the kill tasks, the collection log
     * and the pet know it by this type.
     */
    val boss = find("smoke_devil_boss")

    /** The smoke devils that share its lair (the real room has four). */
    val smoke_devil = find("smoke_devil")

    /**
     * The Thermonuclear smoke devil (Echo), made from the cache's unused Deadman copy of the boss
     * (the same model) by `EchoThermyNpcEdits`. Its drop table and the echo tasks know it by this.
     */
    val echo_boss = find("deadman_breach_smoke_devil")
}

object ThermyLocs : LocReferences() {
    /** The crevice in the Smoke Devil Dungeon that leads to the boss: "Use" and "Peek". */
    val entrance = find("slayer_cave_smokedevil_boss_entrance")

    /** The crevice inside the lair that leads back to the dungeon: "Use". */
    val exit = find("slayer_cave_smokedevil_boss_exit")
}

object ThermySeqs : SeqReferences() {
    /** Squeezing through a crevice (the crawl Cerberus' tunnels use too). */
    val crawl = find("human_crawling")
}

object ThermySpotanims : SpotanimReferences() {
    /**
     * The ball of smoke it throws. A guess: the cache's smoke devil projectile, which the boss is a
     * bigger copy of.
     */
    val smoke_travel = find("smoke_devil_smoke_proj")
}

object ThermyObjs : ObjReferences() {
    /** For the "Equip an Occult Necklace" task. */
    val occult_necklace = find("occult_necklace")
    val occult_necklace_ornament = find("occult_necklace_ornament")
}

object ThermyTimers : TimerReferences() {
    /** Drives a lair: every player inside has it ticking each game tick. */
    val tick = find("thermy_tick")
}

/**
 * What the Thermonuclear smoke devil needs to fight in a team's lair: it waits until someone hits
 * it (it is not aggressive), it walks through players and other monsters (wiki: so it cannot be
 * safespotted behind them), throws its smoke from up to [ATTACK_RANGE] tiles away, and every hit on
 * it is counted for whoever did the most damage. Needs `packCache`.
 */
internal object ThermyNpcEdits : NpcEditor() {
    init {
        edit(thermy_npcs.boss) {
            defaultMode = NpcMode.None
            moveRestrict = MoveRestrict.PassThru
            maxRange = LAIR_LEASH
            attackRange = ATTACK_RANGE
            giveChase = true
            heroCount = HERO_SLOTS
        }
    }

    /** The wiki's attack range. */
    const val ATTACK_RANGE = 8

    /** Further than any two tiles of the lair are apart, so a chase is never dropped. */
    const val LAIR_LEASH = 40

    /** How many players' damage is kept to decide who gets the drops. */
    const val HERO_SLOTS = 16
}
