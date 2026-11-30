package org.rsmod.content.areas.misc.isleofsouls.hespori

import org.rsmod.api.config.refs.params
import org.rsmod.api.repo.region.RegionTemplate
import org.rsmod.api.type.builders.proj.ProjAnimBuilder
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.proj.ProjAnimReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.api.type.script.dsl.NpcPluginBuilder
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.movement.MoveRestrict
import org.rsmod.game.type.util.CompactableIntArray
import org.rsmod.map.CoordGrid

typealias hespori_npcs = HesporiNpcs

typealias hespori_seqs = HesporiSeqs

typealias hespori_spotanims = HesporiSpotanims

typealias hespori_objs = HesporiObjs

typealias hespori_varps = HesporiVarps

typealias hespori_timers = HesporiTimers

/**
 * The Hespori's cave below the Farming Guild in ordinary map coordinates (the real map). The floor
 * is x 1240-1254 by z 10079-10095 round the 3x3 patch at (1246, 10086); the cave's way out is at
 * (1242, 10081). Each player fights in a copy of their own: the 4x4 zones x 1232-1263, z
 * 10072-10103, which hold the whole cave. Read from the cache with `tools/dungeons/census.py` and
 * `collision.py`.
 */
object HesporiCave {
    val template: RegionTemplate =
        RegionTemplate.create {
            copyAllLevels(copyZoneX = 154, copyZoneZ = 1259) {
                zoneWidth = 4
                zoneLength = 4
            }
        }

    /** Where players appear: in front of the cave's way out, south of the patch. */
    val start = CoordGrid(1247, 10081, 0)

    /** The patch (the south-west tile of its 3x3), where the Hespori grows and stands. */
    val patch = CoordGrid(1246, 10086, 0)

    const val SIZE = 3

    /** The middle of the patch: the cave's quarters are told apart round it. */
    val middle = CoordGrid(1247, 10087, 0)

    /** The Hespori's four flower buds, where the cache's spawn list has them. */
    val flowers =
        listOf(
            CoordGrid(1243, 10083, 0),
            CoordGrid(1251, 10083, 0),
            CoordGrid(1243, 10091, 0),
            CoordGrid(1251, 10091, 0),
        )

    /**
     * The Echo's 14 flowers (wiki: two W shapes of five on the north and south sides and four on
     * the east wall). Where exactly each stands is a guess.
     */
    val echoNorth =
        listOf(
            CoordGrid(1243, 10092, 0),
            CoordGrid(1245, 10090, 0),
            CoordGrid(1247, 10092, 0),
            CoordGrid(1249, 10090, 0),
            CoordGrid(1251, 10092, 0),
        )

    val echoSouth =
        listOf(
            CoordGrid(1243, 10082, 0),
            CoordGrid(1245, 10084, 0),
            CoordGrid(1247, 10082, 0),
            CoordGrid(1249, 10084, 0),
            CoordGrid(1251, 10082, 0),
        )

    val echoEast =
        listOf(
            CoordGrid(1254, 10084, 0),
            CoordGrid(1254, 10086, 0),
            CoordGrid(1254, 10088, 0),
            CoordGrid(1254, 10090, 0),
        )
}

/**
 * The cave as a kind of team instance: one copy per team, like the other bosses' lairs. Each player
 * in it sees their own farm's Hespori patch. Registered by `HesporiScript`.
 */
object HesporiInstance {
    const val NAME = "hespori_cave"

    /** [exit] is set when the script registers it: the tile in front of the farm's entrance. */
    fun type(exit: CoordGrid): TeamInstanceType =
        TeamInstanceType(
            name = NAME,
            template = HesporiCave.template,
            entry = HesporiCave.start,
            exit = exit,
        )
}

object HesporiNpcs : NpcReferences() {
    /**
     * The Hespori (8583, 3x3). Its drop table, the kill tasks and the collection log know it by
     * this type.
     */
    val boss = find("hespori")

    /** Its flower buds: shut, and open (when they keep it from harm). */
    val flower_closed = find("hespori_healer_inactive")
    val flower_open = find("hespori_healer_active")

    /**
     * The Hespori (Echo) and its flowers, made from the cache's unused copies from A Night at the
     * Theatre (the same shapes) by [EchoHesporiNpcEdits].
     */
    val echo_boss = find("tobquest_hespori")
    val echo_flower_closed = find("tobquest_hespori_healer_inactive")
    val echo_flower_open = find("tobquest_hespori_healer_active")
}

object HesporiSeqs : SeqReferences() {
    /** Rising out of the patch. */
    val spawn = find("hespori_spawn")

    val attack_ranged = find("hespori_attack_ranged")
    val attack_special = find("hespori_attack_special")

    /** A flower bud opening, and closing again when it is killed. */
    val flower_open = find("hespori_healer_dead_to_alive")
    val flower_close = find("hespori_healer_alive_to_dead")
}

object HesporiSpotanims : SpotanimReferences() {
    val range_travel = find("hespori_range_proj")
    val magic_travel = find("hespori_magic_proj")
    val magic_impact = find("hespori_magic_impact")
    val vine_travel = find("hespori_vine_proj")
    val vine_impact = find("hespori_vine_impact")

    /** The Echo's versions (Raging Echoes' own, in the cache). */
    val echo_range_travel = find("hespori_range_proj_echo")
    val echo_magic_travel = find("hespori_magic_proj_echo")
    val echo_magic_impact = find("hespori_magic_impact_echo")
    val echo_vine_travel = find("hespori_vine_proj_echo")
    val echo_vine_impact = find("hespori_vine_impact_echo")
}

object HesporiObjs : ObjReferences() {
    val spade = find("spade")
    val seed = find("hespori_seed")

    /** The Kourend echo orb: every Hespori kill gives one to a player who has none. */
    val orb = find("tangled_echoing_orb")

    /** Nature's reprisal, the Echo's unique, charged and not. */
    val reprisal = find("tangled_lizard_charged")
    val reprisal_uncharged = find("tangled_lizard_uncharged")

    val nature_rune = find("naturerune")
    val earth_rune = find("earthrune")

    /** For the "Obtain a Bottomless Compost Bucket" task. */
    val bottomless_bucket = find("bottomless_compost_bucket")

    /** Tangleroot comes from the farming skill's own roll when the patch is cleared. */
    val tangleroot = find("skillpetfarming")
}

object HesporiTimers : TimerReferences() {
    /** Drives a player's cave while they are in it. */
    val tick = find("hespori_tick")
}

/**
 * The slow seed the Echo lobs at a quarter of the cave (wiki: "a small, slow-moving projectile").
 * Its flight is a guess. Needs `packCache` (a new `projanim.sym` id).
 */
object HesporiProjAnims : ProjAnimReferences() {
    val seed = find("hespori_seed")
}

internal object HesporiProjAnimBuilder : ProjAnimBuilder() {
    init {
        build("hespori_seed") {
            startHeight = 120
            endHeight = 0
            delay = 30
            angle = 40
            lengthAdjustment = 90
            progress = 0
            stepMultiplier = 10
        }
    }
}

/** What a player has done against the Echo. Saved. */
object HesporiVarps : VarpReferences() {
    /**
     * Their kills of the Echo: the 30th gives Nature's reprisal to a player who has not had one.
     */
    val echo_kills = find("isle_echo_hespori_kills")

    /** Whether they have had Nature's reprisal from it (1). */
    val echo_reprisal = find("isle_echo_hespori_reprisal")

    /** 1 while the dead Hespori in their patch is the Echo's (its table is rolled when cleared). */
    val echo_dead = find("isle_hespori_echo_dead")
}

internal object HesporiVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_hespori_kills") { permanent = true }
        build("isle_echo_hespori_reprisal") { permanent = true }
        build("isle_hespori_echo_dead") { permanent = true }
    }
}

/**
 * The Hespori stays in its patch and is aimed by [HesporiFights], never by the engine: it does not
 * move or wander, and every player's damage is kept for the drops. Its flowers do not move either.
 * Needs `packCache`.
 */
internal object HesporiNpcEdits : NpcEditor() {
    init {
        edit(hespori_npcs.boss) { stayPut(boss = true) }
        edit(hespori_npcs.flower_closed) { stayPut(boss = false) }
        edit(hespori_npcs.flower_open) { stayPut(boss = false) }
        edit(hespori_npcs.echo_boss) {
            stayPut(boss = true)
            name = EchoHesporiLook.NAME
            models = CompactableIntArray(intArrayOf(EchoHesporiLook.MODEL))
            vislevel = EchoHesporiLook.COMBAT_LEVEL
            hitpoints = EchoHesporiLook.HITPOINTS
            attack = 1
            strength = 1
            defence = 120
            magic = 250
            ranged = 200
            param[params.attackrate] = HesporiFights.ATTACK_RATE
            param[params.attack_magic] = 150
            param[params.attack_ranged] = 150
            param[params.defence_stab] = 60
            param[params.defence_slash] = 20
            param[params.defence_crush] = 60
            param[params.defence_magic] = 80
            param[params.defence_ranged] = 80
        }
        edit(hespori_npcs.echo_flower_closed) {
            stayPut(boss = false)
            models = CompactableIntArray(intArrayOf(EchoHesporiLook.FLOWER_MODEL))
        }
        edit(hespori_npcs.echo_flower_open) {
            stayPut(boss = false)
            models = CompactableIntArray(intArrayOf(EchoHesporiLook.FLOWER_MODEL))
        }
    }

    private fun NpcPluginBuilder.stayPut(boss: Boolean) {
        defaultMode = NpcMode.None
        moveRestrict = MoveRestrict.NoMove
        wanderRange = 0
        if (boss) {
            maxRange = LEASH
            heroCount = HERO_SLOTS
        } else {
            hitpoints = HesporiFights.FLOWER_HITPOINTS
        }
    }

    /** Further than any two tiles of the cave are apart. */
    const val LEASH = 40

    /** How many players' damage is kept to decide who gets the drops. */
    const val HERO_SLOTS = 4
}
