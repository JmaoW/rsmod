package org.rsmod.content.areas.misc.isleofsouls.kingblackdragon

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.proj.ProjAnimBuilder
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.proj.ProjAnimReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.util.CompactableIntArray

typealias echo_kbd_npcs = EchoKbdNpcs

typealias echo_kbd_objs = EchoKbdObjs

typealias echo_kbd_locs = EchoKbdLocs

typealias echo_kbd_spotanims = EchoKbdSpotanims

typealias echo_kbd_projanims = EchoKbdProjAnims

typealias echo_kbd_varps = EchoKbdVarps

/**
 * The Echo's lair as a kind of team instance: the same copy of the lair as the King Black Dragon's,
 * but a lair of its own, so a team can have both at once. Registered by `KbdScript`.
 */
object EchoKbdInstance {
    const val NAME = "king_black_dragon_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = KbdArena.template,
            entry = KbdArena.start,
            exit = KbdArena.exit,
        )
}

object EchoKbdNpcs : NpcReferences() {
    /**
     * The cache's unused Clan Cup copy of the King Black Dragon (the same models and anims), turned
     * into the Echo by [EchoKbdNpcEdits]. The drops, kill count and tasks know it by this type.
     */
    val boss = find("clancup_king_dragon")

    /**
     * The Echo's black dragons, which the cache still has from Raging Echoes: already recoloured
     * (pale blue with cyan), and with a normal black dragon's stats (level 227, 190 hitpoints).
     * They fight as `DragonScript`'s echo black dragons.
     */
    val dragon = find("black_dragon_echokbd")
}

object EchoKbdObjs : ObjReferences() {
    /** The Wilderness echo orb, a drop of the King Black Dragon's: it leads to the Echo. */
    val orb = find("draconic_echoing_orb")

    /** The Echo's two uniques: the thunder khopesh and the thousand-dragon ward. */
    val khopesh = find("thunder_khopesh")
    val ward = find("thousand_bone_door")
}

object EchoKbdLocs : LocReferences() {
    /**
     * A pool of venom left by the toxic breath (Vorkath's acid pool, the closest the cache has).
     */
    val venom = find("vorkath_acid")
}

/**
 * The Echo's breaths. The cache keeps only one effect of its own from Raging Echoes
 * (`dragon_ranged_echo_attack`, its black dragons' breath); the others are the dragons' own.
 */
object EchoKbdSpotanims : SpotanimReferences() {
    val fire_travel = find("dragon_ranged_fire_attack")
    val fire_impact = find("firesurge_impact")
    val shock_travel = find("dragon_ranged_lightning_attack")

    /** One tile of the shocking breath's electricity, played again each tick it lasts. */
    val shock_tile = find("echo_akkha_lightning")
    val ice_travel = find("dragon_ranged_ice_attack")
    val ice_impact = find("ice_barrage_impact")
    val toxic_travel = find("dragon_ranged_venom_attack")
    val toxic_impact = find("dragon_venom_impact")
    val corrupt_travel = find("dragon_ranged_corrupting_attack")
    val corrupt_impact = find("dragon_corrupting_impact")

    /** The black dragons' long-range breath. */
    val dragon_breath = find("dragon_ranged_echo_attack")

    /** Where a black dragon appears. */
    val summon = find("echo_kalphite_queen_glow")
}

/** The flights of the Echo's breaths (see [EchoKbdProjAnimBuilder]). */
object EchoKbdProjAnims : ProjAnimReferences() {
    /** Every breath but the dragonfire: aimed at a tile, so it ends on the floor. */
    val breath = find("echo_kbd_breath")

    /** The dragonfire: slow, so it can be walked away from. */
    val fireball = find("echo_kbd_fireball")
}

/**
 * The Echo's projectile flights (guesses: the wiki says only that the dragonfire is slow). Flight
 * time is `delay + lengthAdjustment + stepMultiplier * distance` client cycles (30 to a tick).
 * Needs `packCache` (new `projanim.sym` ids).
 */
internal object EchoKbdProjAnimBuilder : ProjAnimBuilder() {
    init {
        build("echo_kbd_breath") {
            startHeight = 120
            endHeight = 0
            delay = 30
            angle = 16
            lengthAdjustment = 30
            progress = 64
            stepMultiplier = 5
        }
        build("echo_kbd_fireball") {
            startHeight = 120
            endHeight = 0
            delay = 30
            angle = 30
            lengthAdjustment = 60
            progress = 64
            stepMultiplier = 9
        }
    }
}

/** What a player has done against the Echo. Saved. */
object EchoKbdVarps : VarpReferences() {
    /** Their kills of it: the 50th gives each unique they have not had. */
    val kills = find("isle_echo_kbd_kills")

    /** Whether they have had the thunder khopesh (1) and the thousand-dragon ward (1) from it. */
    val khopesh = find("isle_echo_kbd_khopesh")
    val ward = find("isle_echo_kbd_ward")
}

internal object EchoKbdVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_kbd_kills") { permanent = true }
        build("isle_echo_kbd_khopesh") { permanent = true }
        build("isle_echo_kbd_ward") { permanent = true }
    }
}

/** The Echo's name, level, stats and model, set on its type by [EchoKbdNpcEdits]. */
object EchoKbdLook {
    const val NAME = "King Black Dragon (Echo)"
    const val COMBAT_LEVEL = 414
    const val HITPOINTS = 840

    /**
     * The Echo's own model from Raging Echoes (55554), still in the cache though its npc type is
     * not: the King Black Dragon's five parts as one model in slate navy, cyan and magenta, rigged
     * for its animations (found with `tools/echo/echo_models.py`).
     */
    const val MODEL = 55554
}

/**
 * Turns the cache's unused Clan Cup King Black Dragon into the Echo, as it was in Raging Echoes
 * (wiki, "King Black Dragon (Echo)", as the league ended): renamed, given the Echo's model, combat
 * level 414, 840 hitpoints, 300 Attack, Strength and Defence, 252 Magic, 1 Ranged, and the wiki's
 * defences (stab 60, slash 90, crush 90, magic 80, ranged 70). Its weakness, immunities and Slayer
 * xp are in `npcs.toml`. It is moved and aimed by [EchoKingBlackDragon], never by the engine. Needs
 * `packCache`.
 */
internal object EchoKbdNpcEdits : NpcEditor() {
    init {
        edit(echo_kbd_npcs.boss) {
            name = EchoKbdLook.NAME
            models = CompactableIntArray(intArrayOf(EchoKbdLook.MODEL))
            vislevel = EchoKbdLook.COMBAT_LEVEL
            hitpoints = EchoKbdLook.HITPOINTS
            attack = 300
            strength = 300
            defence = 300
            magic = 252
            ranged = 1
            param[params.attackrate] = EchoKingBlackDragon.ATTACK_RATE
            param[params.defence_stab] = 60
            param[params.defence_slash] = 90
            param[params.defence_crush] = 90
            param[params.defence_magic] = 80
            param[params.defence_ranged] = 70
            defaultMode = NpcMode.None
            maxRange = KbdNpcEdits.LAIR_LEASH
            heroCount = KbdNpcEdits.HERO_SLOTS
        }
        edit(echo_kbd_npcs.dragon) {
            defaultMode = NpcMode.None
            maxRange = KbdNpcEdits.LAIR_LEASH
            giveChase = true
        }
    }
}
