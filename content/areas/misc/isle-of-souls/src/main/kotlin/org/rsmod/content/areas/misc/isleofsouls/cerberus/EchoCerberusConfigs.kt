package org.rsmod.content.areas.misc.isleofsouls.cerberus

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.util.CompactableIntArray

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
 * Cerberus (Echo)'s name, level, hitpoints and model, set on her types by [EchoCerberusNpcEdits].
 */
object EchoCerberusLook {
    const val NAME = "Cerberus (Echo)"
    const val COMBAT_LEVEL = 477
    const val HITPOINTS = 1620

    /**
     * The Echo's own model from Raging Echoes (55567), still in the cache though its npc types are
     * not: Cerberus' model (29270) in navy, cyan and magenta, rigged the same, so her animations
     * fit (found with `tools/echo/echo_models.py`).
     */
    const val MODEL = 55567
}

/**
 * Turns two unused Cerberus types of the cache into Cerberus (Echo), as she was in Raging Echoes
 * (the wiki's "Cerberus (Echo)", as of the league's end on 22 January 2025). Needs `packCache`.
 * - **Look.** Both show the Echo's own model ([EchoCerberusLook.MODEL]).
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
            models = CompactableIntArray(intArrayOf(look.MODEL))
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
            models = CompactableIntArray(intArrayOf(look.MODEL))
            vislevel = look.COMBAT_LEVEL
            readyAnim = cerberus_seqs.sit.id
            defaultMode = NpcMode.None
        }
    }
}
