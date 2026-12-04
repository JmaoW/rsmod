package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.player.stat.miningLvl
import org.rsmod.content.areas.misc.isleofsouls.cerberus.CerberusRoom
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumArena
import org.rsmod.content.areas.misc.isleofsouls.cox.CoxMountain
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.DkLadder
import org.rsmod.content.areas.misc.isleofsouls.dungeons.Dungeon
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveArena
import org.rsmod.content.areas.misc.isleofsouls.gauntlet.Gauntlet
import org.rsmod.content.areas.misc.isleofsouls.giants.GiantLairs
import org.rsmod.content.areas.misc.isleofsouls.grotesque.SlayerTower
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoArena
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoUnlock
import org.rsmod.content.areas.misc.isleofsouls.kalphite.KalphiteArena
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.KbdLever
import org.rsmod.content.areas.misc.isleofsouls.miningguild.MiningGuildScript
import org.rsmod.content.areas.misc.isleofsouls.scurrius.ScurriusArena
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.ThermyArena
import org.rsmod.content.areas.misc.isleofsouls.toa.ToaLobby
import org.rsmod.content.areas.misc.isleofsouls.tob.VerSinhaza
import org.rsmod.content.areas.misc.isleofsouls.vorkath.VorkathBoat
import org.rsmod.content.areas.misc.isleofsouls.wilderness.WildLair
import org.rsmod.content.areas.misc.isleofsouls.zulrah.ZulrahArena
import org.rsmod.content.skills.agility.configs.ArenaHut
import org.rsmod.content.skills.runecraft.scripts.RunecraftSites
import org.rsmod.game.entity.Player
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/**
 * One place a teleport relic can take a player.
 *
 * @property key saved as the player's last destination. Never change a key, or that saved choice is
 *   lost; the [name] and the tile can change freely.
 * @property dungeon the dungeon the place lies in, if any. Arriving there is announced like walking
 *   in (God Wars sets up its overlay, the Kalphite Lair shows its rope).
 * @property refusal why a player may not go there, or `null` when they may. Places that need a
 *   level or an item to walk into need it to teleport into too.
 */
class RelicPlace(
    val key: String,
    val name: String,
    val dungeon: Dungeon? = null,
    val refusal: (Player) -> String? = { null },
    private val target: () -> CoordGrid,
) {
    /** The tile the place names (before [TeleportRelicPlaces.landing] picks a free one by it). */
    fun target(): CoordGrid = target.invoke()
}

/** A heading in a relic's teleport menu and the places under it. */
class RelicPlaceGroup(val title: String, val places: List<RelicPlace>)

/**
 * Where the three tier 3 teleport relics go (the user's split, 2026-12-02):
 * - **Bank Heist** (banker's briefcase): every bank chest, booth and deposit box a player can reach
 *   from the isle.
 * - **Clue Compass**: the way into every boss, raid and minigame, and into each slayer dungeon.
 * - **Fairy's Flight** (fairy mushroom): the isle's skilling spots.
 *
 * Places that already have a tile in their own code (a boss's way in, a lobby's arrival, a
 * dungeon's arrival) use that tile, so they follow it when it moves. The others are tiles picked
 * from the cache's collision beside the bank, rocks, trees or shore (2026-12-02). Either way the
 * player lands on the free tile nearest to it (see [landing]), in case the server has since put
 * something there.
 */
class TeleportRelicPlaces
@Inject
constructor(
    private val sites: RunecraftSites,
    private val inferno: InfernoUnlock,
    private val collision: CollisionFlagMap,
) {
    private fun place(
        key: String,
        name: String,
        dungeon: Dungeon? = null,
        refusal: (Player) -> String? = { null },
        target: () -> CoordGrid,
    ) = RelicPlace(key, name, dungeon, refusal, target)

    private fun fixed(
        key: String,
        name: String,
        x: Int,
        z: Int,
        level: Int = 0,
        dungeon: Dungeon? = null,
        refusal: (Player) -> String? = { null },
    ): RelicPlace {
        val tile = CoordGrid(x, z, level)
        return RelicPlace(key, name, dungeon, refusal) { tile }
    }

    /** The Mining Guild asks for its level at the ladder, so the teleport asks for it too. */
    private val miningGuild: (Player) -> String? = { player ->
        val level = MiningGuildScript.GUILD_MINING_LEVEL
        if (player.miningLvl < level) {
            "You need a Mining level of $level to enter the Mining Guild."
        } else {
            null
        }
    }

    /** Mor Ul Rek's inner city lets in only players the hot vent doors would let through. */
    private val innerCity: (Player) -> String? = { player ->
        if (inferno.hasFireCape(player) || inferno.isUnlocked(player)) {
            null
        } else {
            "Only those who show a cape of fire may enter the inner city of Mor Ul Rek."
        }
    }

    val bankHeist: List<RelicPlaceGroup> =
        listOf(
            RelicPlaceGroup(
                "Banks",
                listOf(
                    fixed("bank_soul_wars", "Soul Wars lobby", 2212, 2859),
                    fixed("bank_mining_guild", "Mining Guild", 3013, 9718, refusal = miningGuild),
                    fixed("bank_mor_ul_rek", "Mor Ul Rek", 2444, 5181),
                    fixed(
                        "bank_mor_ul_rek_inner",
                        "Mor Ul Rek inner city",
                        2543,
                        5141,
                        refusal = innerCity,
                    ),
                    fixed("bank_ver_sinhaza", "Ver Sinhaza (Theatre of Blood)", 3651, 3208),
                    fixed(
                        "bank_mount_quidamortem",
                        "Mount Quidamortem (Chambers of Xeric)",
                        1253,
                        3572,
                    ),
                    fixed("bank_toa_lobby", "Tombs of Amascut lobby", 3353, 9118),
                    fixed("bank_colosseum_lobby", "Fortis Colosseum lobby", 1804, 9501),
                    fixed("bank_gauntlet_lobby", "Gauntlet lobby (deposit box)", 3037, 6129, 1),
                    // The bank chests placed around the isle (map-edits.json), each landed on the
                    // tile in front of the chest.
                    fixed("bank_isle_furnace", "Isle furnace chest", 2215, 2782),
                    fixed("bank_isle_store", "Isle general store chest", 2154, 2805),
                    fixed("bank_isle_west_shore", "Isle west shore chest", 2095, 2898),
                    fixed("bank_isle_north_west", "Isle north-west chest", 2138, 2996),
                    fixed("bank_isle_farm", "Isle farm chest", 2190, 2966),
                ),
            )
        )

    private val bosses =
        RelicPlaceGroup(
            "Bosses",
            listOf(
                place("boss_zulrah", "Zulrah") { ZulrahArena.exit },
                place("boss_vorkath", "Vorkath") { VorkathBoat.front },
                place("boss_dagannoth_kings", "Dagannoth Kings") { DkLadder.front },
                place("boss_kalphite_queen", "Kalphite Queen", Dungeon.KALPHITE_LAIR) {
                    KalphiteArena.exit
                },
                place("boss_king_black_dragon", "King Black Dragon", Dungeon.REVENANT_CAVES) {
                    KbdLever.front
                },
                place("boss_scurrius", "Scurrius", Dungeon.VARROCK) { ScurriusArena.exit },
                place("boss_obor", "Obor", Dungeon.EDGEVILLE) { GiantLairs.obor.exit },
                place("boss_bryophyta", "Bryophyta", Dungeon.EDGEVILLE) {
                    GiantLairs.bryophyta.exit
                },
                place("boss_cerberus", "Cerberus", Dungeon.TAVERLEY) { CerberusRoom.taverleyFront },
                place("boss_grotesque_guardians", "Grotesque Guardians") { SlayerTower.roofFront },
                place(
                    "boss_thermonuclear_smoke_devil",
                    "Thermonuclear smoke devil",
                    Dungeon.SMOKE_DEVIL_DUNGEON,
                ) {
                    ThermyArena.exit
                },
                place("boss_hespori", "Hespori") { Dungeon.HESPORI_CAVE.front },
                place("boss_god_wars", "God Wars Dungeon", Dungeon.GOD_WARS_DUNGEON) {
                    Dungeon.GOD_WARS_DUNGEON.arrival
                },
            ) + WildLair.entries.map { lair -> wildernessLair(lair) },
        )

    private fun wildernessLair(lair: WildLair): RelicPlace {
        val boss =
            when (lair) {
                WildLair.CALLISTO -> "Callisto"
                WildLair.HUNTERS_END -> "Artio"
                WildLair.SILK_CHASM -> "Venenatis"
                WildLair.WEB_CHASM -> "Spindel"
                WildLair.VETIONS_REST -> "Vet'ion"
                WildLair.SKELETAL_TOMB -> "Calvar'ion"
            }
        return place("boss_wild_${lair.key}", "$boss (${lair.title})", Dungeon.REVENANT_CAVES) {
            lair.entrance.front
        }
    }

    private val raids =
        RelicPlaceGroup(
            "Raids and minigames",
            listOf(
                place("raid_cox", "Chambers of Xeric") { CoxMountain.ARRIVAL },
                place("raid_tob", "Theatre of Blood") { VerSinhaza.ARRIVAL },
                place("raid_toa", "Tombs of Amascut") { ToaLobby.RETURN },
                place("minigame_fight_cave", "TzHaar Fight Cave") { FightCaveArena.exit },
                place("minigame_inferno", "The Inferno", refusal = innerCity) { InfernoArena.exit },
                place("minigame_gauntlet", "The Gauntlet") { Gauntlet.LOBBY },
                place("minigame_colosseum", "Fortis Colosseum") { ColosseumArena.lobbyArrival },
            ),
        )

    /** The dungeons not already under [bosses] (God Wars) or that only hold a boss (Hespori). */
    private val slayerDungeons =
        RelicPlaceGroup(
            "Slayer dungeons",
            Dungeon.entries
                .filter { it != Dungeon.GOD_WARS_DUNGEON && it != Dungeon.HESPORI_CAVE }
                .map { dungeon ->
                    place("dungeon_${dungeon.key}", dungeonName(dungeon), dungeon) {
                        dungeon.arrival
                    }
                },
        )

    private fun dungeonName(dungeon: Dungeon): String =
        when (dungeon) {
            // The arrival is in the Karamja Dungeon; Mor Ul Rek has its own places.
            Dungeon.KARAMJA -> "Karamja Dungeon"
            else -> dungeon.title
        }

    val clueCompass: List<RelicPlaceGroup> = listOf(bosses, raids, slayerDungeons)

    val fairysFlight: List<RelicPlaceGroup> =
        listOf(
            RelicPlaceGroup(
                "Mining and Runecraft",
                listOf(
                    fixed("skill_isle_mine", "Isle mine", 2195, 2793),
                    place("skill_mining_guild", "Mining Guild", refusal = miningGuild) {
                        MiningGuildScript.GUILD_ARRIVAL
                    },
                    place("skill_essence_mine", "Rune essence mine") { sites.mineArrival },
                    place("skill_abyss", "The Abyss") { sites.abyssArrival },
                ),
            ),
            RelicPlaceGroup(
                "Woodcutting",
                listOf(
                    fixed("skill_maples", "Maple trees", 2253, 2808),
                    fixed("skill_yews_west", "Yew trees, west of the lobby", 2165, 2861),
                    fixed("skill_yews_north_west", "Yew trees, north-west", 2148, 2972),
                    fixed("skill_teak_mahogany", "Teak and mahogany trees", 2190, 2990),
                ),
            ),
            RelicPlaceGroup(
                "Fishing",
                listOf(
                    fixed("skill_fish_west", "West shore (anglerfish)", 2086, 2895),
                    fixed("skill_fish_south_west", "South-west shore (net and bait)", 2164, 2783),
                    fixed("skill_fish_south_east", "South-east shore (karambwan)", 2265, 2787),
                    fixed("skill_fish_east", "East shore (big net and harpoon)", 2282, 2844),
                    fixed(
                        "skill_fish_north_east",
                        "North-east shore (cage and harpoon)",
                        2282,
                        2973,
                    ),
                ),
            ),
            RelicPlaceGroup(
                "Hunter",
                listOf(
                    fixed("skill_chinchompas", "Chinchompas", 2128, 2951),
                    fixed("skill_copper_longtails", "Copper longtails", 2208, 2963),
                    fixed("skill_crimson_swifts", "Crimson swifts", 2158, 2824),
                ),
            ),
            RelicPlaceGroup(
                "Other skills",
                listOf(
                    fixed("skill_farm", "Farm", 2196, 2953),
                    fixed("skill_furnace", "Furnace and anvil", 2218, 2785),
                    fixed("skill_fires", "Cooking fires", 2254, 2961),
                    fixed("skill_thieving_west", "Thieving: west ruins", 2165, 2928),
                    fixed("skill_thieving_middle", "Thieving: middle ruins", 2198, 2936),
                    fixed("skill_thieving_east", "Thieving: east ruins", 2217, 2932),
                    fixed("skill_thieving_store", "Thieving: general store", 2162, 2805),
                    place("skill_agility_arena", "Brimhaven Agility Arena") {
                        ArenaHut.DOOR.translateZ(ARENA_HUT_INSIDE)
                    },
                    fixed("skill_chaos_altar", "Chaos altar", 1927, 9447),
                ),
            ),
        )

    /** Every place of [relic], under its headings. */
    fun groups(relic: TeleportRelic): List<RelicPlaceGroup> =
        when (relic) {
            TeleportRelic.ClueCompass -> clueCompass
            TeleportRelic.BankHeist -> bankHeist
            TeleportRelic.FairysFlight -> fairysFlight
        }

    /** The place of [relic] saved under [hash] (a [RelicPlace.key]'s hash code), if any. */
    fun byKeyHash(relic: TeleportRelic, hash: Int): RelicPlace? =
        groups(relic).firstNotNullOfOrNull { group ->
            group.places.firstOrNull { it.key.hashCode() == hash }
        }

    /**
     * The tile a player lands on for [place]: its tile, or the free tile nearest to it when
     * something stands there (a loc the server placed after the tile was picked, a closed-off
     * square).
     */
    fun landing(place: RelicPlace): CoordGrid {
        val target = place.target()
        if (isFree(target)) {
            return target
        }
        var best: CoordGrid? = null
        var bestDistance = Int.MAX_VALUE
        for (dx in -LANDING_RADIUS..LANDING_RADIUS) {
            for (dz in -LANDING_RADIUS..LANDING_RADIUS) {
                val tile = target.translate(dx, dz)
                val distance = abs(dx) + abs(dz)
                if (distance < bestDistance && isFree(tile)) {
                    best = tile
                    bestDistance = distance
                }
            }
        }
        return best ?: target
    }

    private fun isFree(tile: CoordGrid): Boolean =
        (collision[tile.x, tile.z, tile.level] and BLOCKED) == 0

    private companion object {
        const val LANDING_RADIUS = 3

        /** Two tiles in from the hut's doorway, by the clerk (the hut lies north of its door). */
        const val ARENA_HUT_INSIDE = 2

        val BLOCKED = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
    }
}
