package org.rsmod.content.areas.misc.isleofsouls.thieving

import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.content.skills.thieving.configs.ThievingLocs
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.map.CoordGrid

/**
 * Pickpocket targets placed where the league goes, since the world spawn list has none on the isle.
 * They are the ordinary cache npcs, so the thieving skill robs them by name and they keep the
 * cache's wander range (5). Every tile was picked free and reachable on the cache map, off walls
 * and doorways, and spread out within its area; move them here. Each area cycles through its
 * [types][Spawn.type] so a crowd has a few looks.
 */
object IsleThievingSpawns {
    data class Spawn(val type: NpcType, val coords: CoordGrid)

    private val n = IsleThievingNpcs

    private fun spread(
        types: List<NpcType>,
        level: Int,
        vararg tiles: Pair<Int, Int>,
    ): List<Spawn> =
        tiles.mapIndexed { i, (x, z) -> Spawn(types[i % types.size], CoordGrid(x, z, level)) }

    /**
     * Men and women (Thieving 1) round the Soul Wars lobby, outside the two graveyards. The second
     * and fifth stood by the trees in the north-west; the user moved them near the bank.
     */
    val LOBBY =
        spread(
            listOf(n.man, n.woman, n.man2, n.woman2, n.man3),
            0,
            2209 to 2840,
            2208 to 2858,
            2201 to 2842,
            2216 to 2843,
            2212 to 2858,
        )

    /** Guards (Thieving 40) in the broken-down building with the general store's shop keeper. */
    val GENERAL_STORE =
        spread(
            listOf(n.guard_1, n.guard_2, n.guard_3, n.guard_4, n.guard_5),
            0,
            2155 to 2806,
            2157 to 2801,
            2161 to 2809,
            2166 to 2805,
            2163 to 2801,
        )

    /** Knights of Ardougne (Thieving 55) in the west ruins round (2165, 2928). */
    val WEST_RUINS =
        spread(
            listOf(n.knight_of_ardougne, n.knight_of_ardougne_f),
            0,
            2165 to 2928,
            2172 to 2928,
            2158 to 2928,
            2165 to 2921,
            2163 to 2935,
            2170 to 2935,
            2171 to 2922,
            2157 to 2922,
            2158 to 2934,
            2168 to 2928,
        )

    /** Paladins (Thieving 70) in the middle ruins round (2198, 2936). */
    val MIDDLE_RUINS =
        spread(
            listOf(n.paladin, n.paladin_f, n.paladin2, n.paladin_f_variant01, n.paladin_variant01),
            0,
            2198 to 2936,
            2198 to 2930,
            2204 to 2935,
            2192 to 2935,
            2203 to 2940,
            2203 to 2930,
            2193 to 2930,
            2198 to 2933,
        )

    /** Heroes (Thieving 80) in the east ruins round (2217, 2932). */
    val EAST_RUINS =
        spread(
            listOf(n.hero, n.hero_f, n.hero_variant01),
            0,
            2216 to 2932,
            2222 to 2932,
            2220 to 2927,
            2212 to 2932,
            2216 to 2928,
            2212 to 2928,
        )

    /** The farm north of the Soul Wars arena (Thieving 38), on the grass north of the patches. */
    val FARM =
        spread(
            listOf(n.master_farmer_1, n.master_farmer_1_f, n.master_farmer_2, n.master_farmer_2_f),
            0,
            2192 to 2964,
            2201 to 2965,
            2209 to 2963,
            2185 to 2965,
            2210 to 2968,
            2197 to 2966,
            2205 to 2965,
            2198 to 2963,
        )

    /** Ver Sinhaza (Thieving 82): the square by the notice board, the bank and the east yard. */
    val VER_SINHAZA =
        spread(
            listOf(
                n.vlad_bechstein,
                n.diphylla_bechstein,
                n.valentin_rasputin,
                n.lasenna_rasputin,
                n.mort_nightshade,
                n.von_van_von,
                n.vallessia_dracyula,
                n.grigor_rasputin,
            ),
            0,
            3655 to 3222,
            3655 to 3218,
            3651 to 3208,
            3671 to 3220,
            3675 to 3228,
            3671 to 3205,
            3656 to 3233,
            3644 to 3231,
        )

    /** The Gauntlet lobby (Thieving 85), upstairs at (3032, 6127, 1) round Bryn's room. */
    val GAUNTLET_LOBBY =
        spread(
            listOf(
                n.elf_miriel,
                n.elf_glorfindel,
                n.elf_celebrian,
                n.elf_curufin,
                n.elf_idril,
                n.elf_thingol,
                n.elf_nellas,
                n.elf_elladan,
            ),
            1,
            3029 to 6121,
            3036 to 6120,
            3037 to 6127,
            3035 to 6123,
            3030 to 6124,
            3033 to 6120,
            3035 to 6125,
            3031 to 6121,
        )

    /** A stall [loc] whose south-west tile is [coords]. */
    data class StallSpot(
        val loc: LocType,
        val coords: CoordGrid,
        val angle: LocAngle = LocAngle.West,
    )

    private val l = ThievingLocs

    /** The way a stall faces is [angle]: West, North, East or South (a `LocAngle`). */
    private fun stall(loc: LocType, x: Int, z: Int, angle: LocAngle = LocAngle.West) =
        StallSpot(loc, CoordGrid(x, z, 0), angle)

    /**
     * Stalls matched to the npcs round them. Each sits on open ground with a walkable ring round
     * it, off the npcs' spawn tiles, and leaves room for a 2x2 stall (some, like the Ape Atoll
     * ones, are 1x1). None of them cuts a tile off. Add a fourth argument to turn one, e.g.
     * `stall(l.tea_stall, 2170, 2808, LocAngle.North)`.
     */
    val STALLS =
        listOf(
            // The west ruins, with the knights: Ardougne's market.
            stall(l.cakethiefstall, 2156, 2927, LocAngle.South),
            stall(l.silkthiefstall, 2159, 2921, LocAngle.West),
            stall(l.furthiefstall, 2163, 2929, LocAngle.West),
            stall(l.silverthiefstall, 2173, 2923, LocAngle.North),
            // The middle ruins, with the paladins.
            stall(l.hos_fruit_stall_02, 2192, 2932, LocAngle.West),
            stall(l.seed_stall, 2199, 2939, LocAngle.West),
            stall(l.misc_fish_market, 2202, 2937, LocAngle.North),
            stall(l.xbows_dwarf_market, 2190, 2934, LocAngle.South),
            // The east ruins, with the heroes: the high level stalls.
            stall(l.spicethiefstall, 2218, 2929, LocAngle.East),
            stall(l.mm_stall_magic, 2222, 2934),
            stall(l.mm_stall_scimitar, 2224, 2934),
            stall(l.gemthiefstall, 2215, 2933, LocAngle.West),
            // Round the general store, with the guards: the beginner stalls.
            stall(l.misc_veg_market, 2157, 2803, LocAngle.East),
            stall(l.tea_stall, 2157, 2807),
            stall(l.dwarf_market_crafting, 2165, 2806, LocAngle.North),
        )

    val all: List<Spawn> =
        LOBBY +
            GENERAL_STORE +
            WEST_RUINS +
            MIDDLE_RUINS +
            EAST_RUINS +
            FARM +
            VER_SINHAZA +
            GAUNTLET_LOBBY
}

object IsleThievingNpcs : NpcReferences() {
    val man = find("man")
    val man2 = find("man2")
    val man3 = find("man3")
    val woman = find("woman")
    val woman2 = find("woman2")

    val guard_1 = find("fai_falador_guard1")
    val guard_2 = find("fai_falador_guard2")
    val guard_3 = find("fai_falador_guard3")
    val guard_4 = find("fai_falador_guard4")
    val guard_5 = find("fai_falador_guard5")

    val knight_of_ardougne = find("knight_of_ardougne")
    val knight_of_ardougne_f = find("knight_of_ardougne_f")

    val paladin = find("paladin")
    val paladin2 = find("paladin2")
    val paladin_variant01 = find("paladin_variant01")
    val paladin_f = find("paladin_f")
    val paladin_f_variant01 = find("paladin_f_variant01")

    val hero = find("hero")
    val hero_variant01 = find("hero_variant01")
    val hero_f = find("hero_f")

    val master_farmer_1 = find("master_farmer_1")
    val master_farmer_1_f = find("master_farmer_1_f")
    val master_farmer_2 = find("master_farmer_2")
    val master_farmer_2_f = find("master_farmer_2_f")

    val vlad_bechstein = find("vlad_bechstein")
    val diphylla_bechstein = find("diphylla_bechstein")
    val valentin_rasputin = find("valentin_rasputin")
    val lasenna_rasputin = find("lasenna_rasputin")
    val mort_nightshade = find("mort_nightshade")
    val von_van_von = find("von_van_von")
    val vallessia_dracyula = find("vallessia_dracyula")
    val grigor_rasputin = find("grigor_rasputin")

    val elf_miriel = find("prif_citizen_miriel")
    val elf_glorfindel = find("prif_citizen_glorfindel")
    val elf_celebrian = find("prif_citizen_celebrian")
    val elf_curufin = find("prif_citizen_curufin")
    val elf_idril = find("prif_citizen_idril")
    val elf_thingol = find("prif_citizen_thingol")
    val elf_nellas = find("prif_citizen_nellas")
    val elf_elladan = find("prif_citizen_elladan")
}
