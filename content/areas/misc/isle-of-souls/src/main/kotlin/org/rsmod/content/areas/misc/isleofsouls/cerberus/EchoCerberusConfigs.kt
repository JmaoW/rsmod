package org.rsmod.content.areas.misc.isleofsouls.cerberus

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode

typealias echo_cerberus_varps = EchoCerberusVarps

/**
 * Cerberus (Echo)'s lair as a kind of team instance: the same copy of the west lair as Cerberus',
 * but a lair of its own, so a team can have both at once. Registered by `CerberusScript`.
 */
object EchoCerberusInstance {
    const val NAME = "cerberus_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = CerberusArena.template,
            entry = CerberusArena.start,
            exit = CerberusArena.exit,
        )
}

/** What a player has done against Cerberus (Echo). Saved. */
object EchoCerberusVarps : VarpReferences() {
    /** Their kills of her: the 50th kill gives the dogsword to a player who has not had one. */
    val kills = find("isle_echo_cerberus_kills")

    /** Whether they have had the dogsword from her (1), so the 50th kill does not give another. */
    val dogsword = find("isle_echo_cerberus_dogsword")
}

internal object EchoCerberusVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_cerberus_kills") { permanent = true }
        build("isle_echo_cerberus_dogsword") { permanent = true }
    }
}

/**
 * Cerberus (Echo)'s name, level, hitpoints and colours, set on her types by [EchoCerberusNpcEdits].
 */
object EchoCerberusLook {
    const val NAME = "Cerberus (Echo)"
    const val COMBAT_LEVEL = 477
    const val HITPOINTS = 1620

    /**
     * (colour in Cerberus' model, the Echo's colour), as the client's 16-bit HSL (hue 6 bits,
     * saturation 3, lightness 7). Every colour of the model is listed; found by decoding model
     * 29270 and checked on a render against the wiki's picture with `tools/echo` (made by
     * `tools/echo/cerberus_map.py`).
     */
    val RECOLOURS: List<Pair<Int, Int>> =
        listOf(
            // Black body: dark navy.
            0 to 43294,
            4 to 43300,
            // The dark reds of her heads and back: navy to indigo.
            904 to 44321,
            908 to 44323,
            912 to 44324,
            916 to 44326,
            920 to 44328,
            922 to 44328,
            924 to 44329,
            926 to 44330,
            929 to 44331,
            931 to 44332,
            // The bright red streaks on her heads, ears and shoulders: teal to cyan.
            935 to 34728,
            939 to 34734,
            955 to 33724,
            960 to 33728,
            // The reds of her legs, top to bottom: dusky purple to magenta.
            902 to 51614,
            906 to 51618,
            957 to 54952,
            910 to 57132,
            914 to 59316,
            918 to 60346,
            // Her orange and yellow glows (eyes, mouths, the patches on her body): cyan.
            1981 to 33724,
            4029 to 33726,
            5053 to 33728,
            6069 to 33716,
            7101 to 33732,
            8125 to 33736,
            9149 to 33740,
            11200 to 33752,
        )
}

/**
 * Turns two unused Cerberus types of the cache into Cerberus (Echo), as she was in Raging Echoes
 * (the wiki's "Cerberus (Echo)", as of the league's end on 22 January 2025). Needs `packCache`.
 * - **Look.** Both use Cerberus' model (29270) with [EchoCerberusLook.RECOLOURS]: her black turns
 *   dark navy, the red of her heads and back indigo, the red of her legs dusky purple down to
 *   magenta feet, and every orange and yellow glow cyan, after the Raging Echoes picture on the
 *   wiki. Her claws share the body's black, so they stay navy (a recolour swaps a colour everywhere
 *   on the model).
 * - **The fighter** (`deadman_breach_cerberus`): combat level 477, 1,620 hitpoints, 275 Attack,
 *   Strength, Ranged and Magic, 115 Defence, an attack every 6 ticks. Her defence bonuses (stab 50,
 *   slash 100, crush 25, magic 100) and attack bonuses (magic and ranged 50) are the wiki's; the
 *   ranged defences, Slayer experience, immunities and water weakness are in `npcs.toml`. She is
 *   aimed by [EchoCerberus] like Cerberus is by [Cerberus].
 * - **The sitter** (`cerberus_resetting`): sits, has no options and is never attacked.
 */
internal object EchoCerberusNpcEdits : NpcEditor() {
    private val look = EchoCerberusLook

    init {
        edit(cerberus_npcs.echo_boss) {
            name = look.NAME
            recolours(look.RECOLOURS)
            vislevel = look.COMBAT_LEVEL
            hitpoints = look.HITPOINTS
            attack = 275
            strength = 275
            defence = 115
            ranged = 275
            magic = 275
            param[params.attackrate] = Cerberus.ATTACK_RATE
            param[params.attack_magic] = 50
            param[params.attack_ranged] = 50
            param[params.defence_stab] = 50
            param[params.defence_slash] = 100
            param[params.defence_crush] = 25
            param[params.defence_magic] = 100
            defaultMode = NpcMode.None
            maxRange = CerberusNpcEdits.LAIR_LEASH
            attackRange = CerberusNpcEdits.ATTACK_RANGE
            giveChase = true
            heroCount = CerberusNpcEdits.HERO_SLOTS
        }
        edit(cerberus_npcs.echo_sitting) {
            name = look.NAME
            recolours(look.RECOLOURS)
            vislevel = look.COMBAT_LEVEL
            readyAnim = cerberus_seqs.sit.id
            defaultMode = NpcMode.None
        }
    }
}
