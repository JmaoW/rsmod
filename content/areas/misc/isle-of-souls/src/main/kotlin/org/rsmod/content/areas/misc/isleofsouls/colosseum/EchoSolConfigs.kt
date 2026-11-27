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
 * per-npc list of colours ("body customisation", the wiki's id "override12821"), one for each
 * recolour source of the npc's type. So `ColosseumNpcEdits` gives Sol's types every colour of his
 * model as a recolour source that keeps its own colour ([SOURCES]), and the Echo is sent [COLOURS]
 * with his name and combat level. Needs `packCache` for the sources.
 */
object EchoSolLook {
    const val NAME = "Sol Heredit (Echo)"
    const val COMBAT_LEVEL = 1953
    const val HITPOINTS = 1725
    const val DEFENCE = 220

    /**
     * (colour in Sol's models 52580/52582/52578, the Echo's colour), as the client's 16-bit HSL.
     * After the Raging Echoes picture: the gold turns pale lavender, the fur, shield star and trims
     * darker purple, the red cloak purple, and the shins fade to magenta boots. His eyes share the
     * face's dark brown, so they stay lavender (they are cyan in the picture). Made by
     * `tools/echo/sol_map.py`.
     */
    val RECOLOURS: List<Pair<Int, Int>> =
        listOf(
            3470 to 52520,
            4626 to 44341,
            3350 to 44345,
            3230 to 44354,
            3226 to 44349,
            5524 to 44343,
            5532 to 44351,
            5648 to 44339,
            5652 to 44343,
            3604 to 44343,
            3974 to 44328,
            4634 to 53678,
            4510 to 44354,
            4758 to 54832,
            4762 to 44349,
            4886 to 44345,
            4888 to 44347,
            4890 to 44349,
            4892 to 44351,
            4894 to 44354,
            4896 to 44228,
            4898 to 54836,
            4900 to 59190,
            4904 to 44236,
            4908 to 60346,
            4916 to 60352,
            4770 to 44230,
            4774 to 44234,
            5662 to 44354,
            5798 to 44234,
            5802 to 44238,
            5924 to 44232,
            5930 to 44238,
            5932 to 44240,
            5938 to 44246,
            5940 to 44249,
            6824 to 44236,
            6826 to 44238,
            6832 to 44244,
            6840 to 44253,
            6842 to 44255,
            6848 to 44261,
            6968 to 44253,
            7878 to 44268,
            8000 to 44261,
            7386 to 44287,
            7626 to 44272,
            7638 to 44284,
            39998 to 44230,
            40010 to 44242,
            40026 to 44258,
            40158 to 44262,
            41058 to 44266,
            41062 to 44270,
            41150 to 44230,
            41156 to 44236,
            41166 to 44246,
            41176 to 44256,
            41196 to 44276,
            41438 to 44262,
            43302 to 45480,
            43304 to 45480,
            43306 to 45480,
            40354 to 45480,
            680 to 46516,
        )

    /** Sol's types' recolour sources: every colour, kept as it is. */
    val SOURCES: List<Pair<Int, Int>> = RECOLOURS.map { it.first to it.first }

    /** The Echo's colours, one per source, in the sources' order. */
    val COLOURS: List<Int> = RECOLOURS.map { it.second }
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
