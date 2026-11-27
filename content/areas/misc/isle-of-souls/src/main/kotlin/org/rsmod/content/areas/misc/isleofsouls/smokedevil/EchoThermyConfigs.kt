package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.movement.MoveRestrict

typealias echo_thermy_spotanims = EchoThermySpotanims

typealias echo_thermy_varps = EchoThermyVarps

/**
 * The Echo's lair as a kind of team instance: the same copy of the lair as the Thermonuclear smoke
 * devil's, but a lair of its own, so a team can have both at once. Registered by `ThermyScript`.
 */
object EchoThermyInstance {
    const val NAME = "thermonuclear_smoke_devil_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = ThermyArena.template,
            entry = ThermyArena.start,
            exit = ThermyArena.exit,
        )
}

/**
 * The Echo's effects. The cache keeps Raging Echoes' under `league_5_` (its resonance tiles are the
 * smoke devil "pools") and as the "lore dust devil" attacks, which the Echo throws.
 */
object EchoThermySpotanims : SpotanimReferences() {
    val ranged_travel = find("league_5_vfx_lore_dust_devil_attack_ranged_projanim")
    val ranged_impact = find("league_5_vfx_lore_dust_devil_attack_ranged_impactanim")
    val magic_travel = find("league_5_vfx_lore_dust_devil_attack_magic_projanim")
    val magic_impact = find("league_5_vfx_lore_dust_devil_attack_magic_impactanim")
    val special_travel = find("league_5_vfx_lore_dust_devil_attack_special_projanim")
    val special_impact = find("league_5_vfx_lore_dust_devil_attack_special_impactanim")

    /** A resonance tile appearing, glowing (sent again while it lasts), and used up. */
    val tile_spawn = find("league_5_vfx_smoke_devil_pool_spawn")
    val tile_idle = find("league_5_vfx_smoke_devil_pool_idle_01")
    val tile_despawn = find("league_5_vfx_smoke_devil_pool_despawn")

    /** A tile's shield as it stops an orb. */
    val tile_shield = find("vfx_smoke_devil_pool_shield")
}

object EchoThermySeqs : SeqReferences() {
    /** The Echo's throw (the type the Echo is made from attacks with it). */
    val attack = find("lore_dust_devil_attack")

    /** Charging its special, and letting it go. */
    val special_charge = find("lore_dust_devil_attack_special_01")
    val special_launch = find("lore_dust_devil_attack_special_02")
}

object EchoThermyObjs : ObjReferences() {
    /** The Kandarin echo orb, a drop of the Thermonuclear smoke devil's: it leads to the Echo. */
    val orb = find("explosive_echoing_orb")

    /** Devil's element, the Echo's unique drop. */
    val devils_element = find("devils_element")
}

/** What a player has done against the Echo. Saved. */
object EchoThermyVarps : VarpReferences() {
    /** Their kills of it: the 50th gives the devil's element to a player who has not had one. */
    val kills = find("isle_echo_thermy_kills")

    /** Whether they have had the devil's element from it (1). */
    val element = find("isle_echo_thermy_element")
}

internal object EchoThermyVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_thermy_kills") { permanent = true }
        build("isle_echo_thermy_element") { permanent = true }
    }
}

/** The Echo's name, level, stats and colours, set on its type by [EchoThermyNpcEdits]. */
object EchoThermyLook {
    const val NAME = "Thermonuclear smoke devil (Echo)"
    const val COMBAT_LEVEL = 602
    const val HITPOINTS = 1200

    /**
     * (colour in model 36012, the Echo's colour), as the client's 16-bit HSL, after the Raging
     * Echoes picture: the grey body slate purple, the yellow tips and rings cyan, the dark green
     * legs magenta with pink edges. The disc at its base shares the tips' yellow, so it turns cyan
     * (pink in the picture). Made by `tools/echo/thermy_map.py`.
     */
    val RECOLOURS: List<Pair<Int, Int>> =
        listOf(
            37925 to 45355,
            37929 to 45359,
            37933 to 45363,
            37937 to 45367,
            45 to 45363,
            61 to 45379,
            43051 to 45361,
            7341 to 45363,
            9519 to 45365,
            10541 to 45363,
            41143 to 42301,
            41149 to 42307,
            41154 to 42312,
            41162 to 42320,
            11222 to 33746,
            32798 to 53672,
            21530 to 57896,
            16532 to 60204,
            14734 to 60060,
            11090 to 60232,
            11200 to 60224,
        )
}

/**
 * Turns the cache's unused Deadman Thermonuclear smoke devil (the same model) into the Echo, as it
 * was in Raging Echoes (wiki, "Thermonuclear smoke devil (Echo)", as the league ended): renamed,
 * recoloured, combat level 602, 1,200 hitpoints, 230 Attack, 220 Strength, 324 Defence, 15 Magic,
 * 387 Ranged; stab 11, slash 4, crush 9, magic 800 defence (ranged 900, immunities and its air
 * weakness are in `npcs.toml`). It stands where it is (its resonance tiles ring it) and is aimed by
 * [EchoThermy], never by the engine. Needs `packCache`.
 */
internal object EchoThermyNpcEdits : NpcEditor() {
    init {
        edit(thermy_npcs.echo_boss) {
            name = EchoThermyLook.NAME
            recolours(EchoThermyLook.RECOLOURS)
            vislevel = EchoThermyLook.COMBAT_LEVEL
            hitpoints = EchoThermyLook.HITPOINTS
            attack = 230
            strength = 220
            defence = 324
            magic = 15
            ranged = 387
            param[params.attackrate] = Thermy.ATTACK_RATE
            param[params.defence_stab] = 11
            param[params.defence_slash] = 4
            param[params.defence_crush] = 9
            param[params.defence_magic] = 800
            defaultMode = NpcMode.None
            moveRestrict = MoveRestrict.NoMove
            maxRange = ThermyNpcEdits.LAIR_LEASH
            heroCount = ThermyNpcEdits.HERO_SLOTS
        }
    }
}
