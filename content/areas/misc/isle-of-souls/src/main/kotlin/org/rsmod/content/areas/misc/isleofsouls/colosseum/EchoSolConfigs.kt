package org.rsmod.content.areas.misc.isleofsouls.colosseum

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.game.type.obj.ObjType

typealias echo_sol_objs = EchoSolObjs

typealias echo_sol_varps = EchoSolVarps

/**
 * Sol Heredit (Echo)'s looks and numbers, as in Raging Echoes (OSRS Wiki, "Sol Heredit (Echo)", the
 * page as the league ended on 22 January 2025).
 *
 * He is the normal Sol Heredit npc, made to look different one npc at a time: the client takes a
 * per-npc list of models ("body customisation", the wiki's id "override12821"), and the Echo is
 * sent his own models with his name and combat level.
 */
object EchoSolLook {
    const val NAME = "Sol Heredit (Echo)"
    const val COMBAT_LEVEL = 1953
    const val HITPOINTS = 1725
    const val DEFENCE = 220

    /**
     * The Echo's own models from Raging Echoes, still in the cache though no npc uses them (found
     * with `tools/echo/echo_models.py`): 55551 is Sol's body, spear and shield (52580, 52582,
     * 52578) as one model in lavender, purple and magenta, and 55550 his body alone. The fighting
     *        Sol keeps his small fourth part (52585) and the seated one his throne (52583).
     */
    val MODELS: List<Int> = listOf(55551, 52585)

    /** The seated Sol's models: the Echo's body on Sol's own throne. */
    val SEATED_MODELS: List<Int> = listOf(55550, 52583)
}

/**
 * One of Sol Heredit (Echo)'s uniques: its odds, the kill that promises it, its bit in the varp.
 */
class EchoSolUnique(val obj: () -> ObjType, val odds: Int, val promisedKill: Int, val bit: Int)

/** The wiki's drop lines: the spear 1 in 5 (promised on kill 10), the bracers 1 in 7 (kill 14). */
object EchoSolUniques {
    val SPEAR = EchoSolUnique({ echo_sol_objs.spear }, odds = 5, promisedKill = 10, bit = 1)
    val BRACERS = EchoSolUnique({ echo_sol_objs.bracers }, odds = 7, promisedKill = 14, bit = 2)
    val ALL = listOf(SPEAR, BRACERS)
}

object EchoSolObjs : ObjReferences() {
    /** The Varlamore echo orb: carried into the arena, it offers Sol Heredit (Echo). */
    val orb = find("solar_echoing_orb")

    /** His two uniques. */
    val spear = find("weapon_of_sol")
    val bracers = find("sunlight_cuffs")
}

/** What a player has done against Sol Heredit (Echo). Saved. */
object EchoSolVarps : VarpReferences() {
    /** Their kills of him (the 10th promises the spear, the 14th the bracers). */
    val kills = find("isle_echo_sol_kills")

    /** Which uniques they have had from him: bit value 1 the spear, 2 the bracers. */
    val uniques = find("isle_echo_sol_uniques")
}

internal object EchoSolVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_sol_kills") { permanent = true }
        build("isle_echo_sol_uniques") { permanent = true }
    }
}
