package org.rsmod.content.areas.misc.isleofsouls.supplies

import org.rsmod.content.areas.misc.isleofsouls.supplies.SupplyObjs as o
import org.rsmod.game.type.obj.ObjType

/** An item with a weight among the others of its list. */
class Weighted(val obj: ObjType, val weight: Int)

/** A raw fish of the stockpile and the Cooking level it needs (wiki). */
class SupplyFish(val raw: ObjType, val level: Int)

/**
 * A potion kit of the stockpile: one herb and the secondary that makes the potion, and the Herblore
 * level the potion needs (wiki). Players with Friendly Forager get [unfinished] in place of
 * [grimy].
 */
class SupplyKit(
    val name: String,
    val grimy: ObjType,
    val unfinished: ObjType,
    val secondary: ObjType,
    val level: Int,
)

/** A finished potion a boss may give on top of the table, with its chance per kill. */
class SupplyBonus(val obj: ObjType, val chance: Double)

/**
 * A boss of the global supplies: it rolls the sustain layer up to `bossRolls` times, adds its
 * [bonuses] and counts towards the supply crate. [names] are npc names in lower case, without an
 * Echo's " (echo)" ending (the Echo shares its boss's entry). [hitpoints] replaces the npc type's
 * when the kill is rolled from a stand-in type.
 */
class SupplyBoss(
    val names: Set<String>,
    val bonuses: List<SupplyBonus>,
    val hitpoints: Int? = null,
)

/** The data of the global supplies table (see [GlobalSupplies]). */
object GlobalSupplyTables {
    /** The sustain layer's cooked food, by the monster's combat level. */
    fun sustainFood(combatLevel: Int): List<Weighted> =
        when {
            combatLevel >= 200 -> listOf(Weighted(o.shark, 75), Weighted(o.karambwan, 25))
            combatLevel >= 100 -> listOf(Weighted(o.monkfish, 50), Weighted(o.shark, 50))
            else -> listOf(Weighted(o.lobster, 50), Weighted(o.swordfish, 50))
        }

    /** The sustain layer's potions, picked evenly when the potion chance hits. */
    val sustainPotions: List<ObjType> = listOf(o.prayer_potion, o.super_restore)

    /** Every dose of the sustain potions: what counts as a carried potion. */
    val sustainPotionDoses: List<ObjType> =
        listOf(
            o.prayer_potion,
            o.prayer_potion3,
            o.prayer_potion2,
            o.prayer_potion1,
            o.super_restore,
            o.super_restore3,
            o.super_restore2,
            o.super_restore1,
        )

    /** Every raw fish of the stockpile, from the highest Cooking level down. */
    val fish: List<SupplyFish> =
        listOf(
            SupplyFish(o.raw_manta_ray, 91),
            SupplyFish(o.raw_anglerfish, 84),
            SupplyFish(o.raw_shark, 80),
            SupplyFish(o.raw_monkfish, 62),
            SupplyFish(o.raw_swordfish, 45),
            SupplyFish(o.raw_lobster, 40),
            SupplyFish(o.raw_tuna, 30),
            SupplyFish(o.raw_salmon, 25),
            SupplyFish(o.raw_trout, 15),
            SupplyFish(o.raw_shrimps, 1),
        )

    /** The stockpile's raw fish, by the monster's combat level. */
    fun stockpileFish(combatLevel: Int): List<Weighted> =
        when {
            combatLevel >= 200 ->
                listOf(
                    Weighted(o.raw_shark, 50),
                    Weighted(o.raw_anglerfish, 30),
                    Weighted(o.raw_manta_ray, 20),
                )
            combatLevel >= 100 -> listOf(Weighted(o.raw_monkfish, 50), Weighted(o.raw_shark, 50))
            else -> listOf(Weighted(o.raw_lobster, 50), Weighted(o.raw_swordfish, 50))
        }

    val saradomin_brew =
        SupplyKit("Saradomin brew", o.grimy_toadflax, o.toadflax_unf, o.crushed_nest, 81)
    val super_restore =
        SupplyKit("Super restore", o.grimy_snapdragon, o.snapdragon_unf, o.red_spiders_eggs, 63)
    val prayer = SupplyKit("Prayer potion", o.grimy_ranarr, o.ranarr_unf, o.snape_grass, 38)
    val restore =
        SupplyKit("Restore potion", o.grimy_harralander, o.harralander_unf, o.red_spiders_eggs, 22)
    val strength =
        SupplyKit("Strength potion", o.grimy_tarromin, o.tarromin_unf, o.limpwurt_root, 12)
    val attack = SupplyKit("Attack potion", o.grimy_guam, o.guam_unf, o.eye_of_newt, 3)

    /** The kits the stockpile picks from, with their weights. */
    val kitWeights: List<Pair<SupplyKit, Int>> =
        listOf(prayer to 40, super_restore to 35, saradomin_brew to 25)

    /** Every kit from the highest Herblore level down: a kit steps down this list. */
    val kits: List<SupplyKit> =
        listOf(saradomin_brew, super_restore, prayer, restore, strength, attack)

    /** The supply crate (every `crateEvery` boss kills), all noted. */
    val crate: List<Pair<ObjType, Int>> =
        listOf(o.shark to 20, o.prayer_potion to 4, o.super_restore to 2)

    /** Nurse Milo's ration. */
    val ration: List<Pair<ObjType, Int>> =
        listOf(o.shark to 20, o.prayer_potion to 4, o.super_restore to 2)

    /** The hitpoints of the Echo Dagannoth Kings' shared pool, whose loot holder has none. */
    const val ECHO_DK_HITPOINTS = 1800

    private fun bonus(obj: ObjType, chance: Double) = SupplyBonus(obj, chance)

    /** Every boss with a proper drop table and its bonus drops. */
    val bosses: List<SupplyBoss> =
        listOf(
            SupplyBoss(setOf("zulrah"), listOf(bonus(o.anti_venom_plus, 0.25))),
            SupplyBoss(
                setOf("vorkath"),
                listOf(bonus(o.extended_super_antifire, 0.25), bonus(o.anti_venom, 0.15)),
            ),
            SupplyBoss(setOf("king black dragon"), listOf(bonus(o.extended_antifire, 0.25))),
            SupplyBoss(setOf("cerberus"), listOf(bonus(o.prayer_potion, 0.30))),
            SupplyBoss(setOf("kalphite queen"), listOf(bonus(o.superantipoison, 0.25))),
            SupplyBoss(
                setOf("dagannoth rex", "dagannoth prime", "dagannoth supreme"),
                listOf(bonus(o.super_restore, 0.30)),
            ),
            // The Echo kings' loot is rolled from a stand-in type ("Suspicious water").
            SupplyBoss(
                setOf("dagannoth kings"),
                listOf(bonus(o.super_restore, 0.30)),
                hitpoints = ECHO_DK_HITPOINTS,
            ),
            SupplyBoss(setOf("thermonuclear smoke devil"), listOf(bonus(o.magic_potion, 0.20))),
            SupplyBoss(setOf("hespori"), listOf(bonus(o.super_combat, 0.15))),
            SupplyBoss(setOf("scurrius"), listOf(bonus(o.prayer_potion, 0.20))),
            SupplyBoss(setOf("obor", "bryophyta"), listOf(bonus(o.super_strength, 0.20))),
            SupplyBoss(setOf("callisto", "artio"), listOf(bonus(o.super_combat, 0.20))),
            SupplyBoss(setOf("venenatis", "spindel"), listOf(bonus(o.superantipoison, 0.25))),
            SupplyBoss(setOf("vet'ion", "calvar'ion"), listOf(bonus(o.super_restore, 0.20))),
            SupplyBoss(setOf("general graardor"), listOf(bonus(o.super_combat, 0.20))),
            SupplyBoss(setOf("commander zilyana"), listOf(bonus(o.super_restore, 0.25))),
            SupplyBoss(setOf("kree'arra"), listOf(bonus(o.ranging_potion, 0.25))),
            SupplyBoss(
                setOf("k'ril tsutsaroth"),
                listOf(bonus(o.super_restore, 0.20), bonus(o.superantipoison, 0.15)),
            ),
        )

    private val bossByName: Map<String, SupplyBoss> =
        bosses.flatMap { boss -> boss.names.map { it to boss } }.toMap()

    /** The boss called [npcName] (an Echo counts as its boss), or `null` if it is not one. */
    fun boss(npcName: String): SupplyBoss? {
        val name = npcName.lowercase().removeSuffix(" (echo)").trim()
        return bossByName[name]
    }
}
