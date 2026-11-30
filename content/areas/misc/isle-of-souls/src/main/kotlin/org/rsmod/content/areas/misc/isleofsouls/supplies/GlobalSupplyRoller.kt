package org.rsmod.content.areas.misc.isleofsouls.supplies

import jakarta.inject.Inject
import kotlin.math.floor
import kotlin.math.min
import org.rsmod.api.drops.DropResult
import org.rsmod.api.random.GameRandom
import org.rsmod.content.skills.cooking.scripts.Cooking
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList

/** A kill the global supplies are rolled for. [boss] is `null` for an ordinary monster. */
class SupplyTarget(val hitpoints: Int, val combatLevel: Int, val boss: SupplyBoss?)

/**
 * What the roll needs to know about the player it is for. [foodCarried] is the food in their pack,
 * [potionsCarried] the prayer potions and super restores in it (any dose).
 */
class SupplyRecipient(
    val cookingLevel: Int,
    val herbloreLevel: Int,
    val wrangler: Boolean = false,
    val forager: Boolean = false,
    val foodCarried: Int = 0,
    val potionsCarried: Int = 0,
)

/** One player's supplies for a kill: the sustain layer and boss extras, and the stockpile. */
class SupplyRoll(val sustain: List<DropResult>, val stockpile: List<DropResult>) {
    val all: List<DropResult>
        get() = sustain + stockpile
}

/**
 * Rolls the global supplies table for one player and one kill (see [GlobalSupplies] for the rules).
 * Each list names an item once; the stockpile's items are already noted.
 */
class GlobalSupplyRoller
@Inject
constructor(private val random: GameRandom, private val objTypes: ObjTypeList) {
    fun roll(
        target: SupplyTarget,
        recipient: SupplyRecipient,
        settings: SupplySettings,
    ): SupplyRoll {
        if (target.hitpoints <= 0) {
            return EMPTY
        }
        if (target.boss == null && target.combatLevel < settings.minCombatLevel) {
            return EMPTY
        }
        val sustain = Drops()
        // Food and potions only top a player up: none while they still carry enough.
        val wantsFood = recipient.foodCarried < settings.foodBelow
        val wantsPotion = recipient.potionsCarried < settings.potionsBelow
        val perRoll = target.hitpoints / settings.hitpointsPerRoll
        val cap = if (target.boss != null) settings.bossRolls.toDouble() else 1.0
        // Tier A can be turned off on its own; the boss extras below are not part of it.
        val sustainRolls = if (settings.sustainEnabled) chanceCount(min(perRoll, cap)) else 0
        repeat(sustainRolls) {
            val food = pick(GlobalSupplyTables.sustainFood(target.combatLevel))
            val count = random.of(1, 3)
            if (wantsFood) {
                sustain.add(food, count)
            }
            if (random.randomDouble() < settings.potionChance) {
                val potions = GlobalSupplyTables.sustainPotions
                val potion = potions[random.of(potions.size)]
                if (wantsPotion) {
                    sustain.add(potion, 1)
                }
            }
        }

        target.boss?.bonuses?.forEach { bonus ->
            if (random.randomDouble() < min(1.0, bonus.chance * settings.bonusMultiplier)) {
                sustain.add(bonus.obj, 1)
            }
        }

        val stockpile = Drops()
        if (
            settings.stockpileEnabled &&
                random.randomDouble() < stockpileChance(target.hitpoints, settings)
        ) {
            stockpile(target, recipient, settings, stockpile)
        }
        return SupplyRoll(sustain.list(), stockpile.list())
    }

    /**
     * Gives the stockpile: half the time [SupplySettings.stockpileCount] noted raw fish of one
     * kind, otherwise as many of one potion kit's herb and secondary. A player whose Herblore makes
     * no kit gets the fish.
     */
    private fun stockpile(
        target: SupplyTarget,
        recipient: SupplyRecipient,
        settings: SupplySettings,
        drops: Drops,
    ) {
        val count = settings.stockpileCount
        if (random.of(2) == 1) {
            val kit = makeable(pickKit(), recipient.herbloreLevel)
            if (kit != null) {
                val herb = if (recipient.forager) kit.unfinished else kit.grimy
                drops.add(noted(herb), count)
                drops.add(noted(kit.secondary), count)
                return
            }
        }
        val picked = pick(GlobalSupplyTables.stockpileFish(target.combatLevel))
        if (recipient.wrangler) {
            // Animal Wrangler cooks fish whatever the player's level, so their fish come cooked.
            val cooked = Cooking.recipe(picked)?.cooked ?: picked
            drops.add(noted(cooked), (count * settings.wranglerFoodMultiplier).toInt())
        } else {
            drops.add(noted(cookable(picked, recipient.cookingLevel)), count)
        }
    }

    /** [raw], or the best fish below it that [level] can cook. */
    private fun cookable(raw: ObjType, level: Int): ObjType {
        val list = GlobalSupplyTables.fish
        val from = list.indexOfFirst { it.raw.id == raw.id }.coerceAtLeast(0)
        return list.drop(from).firstOrNull { it.level <= level }?.raw ?: list.last().raw
    }

    /** [kit], or the best kit below it that [level] can make; `null` if there is none. */
    private fun makeable(kit: SupplyKit, level: Int): SupplyKit? {
        val list = GlobalSupplyTables.kits
        val from = list.indexOf(kit).coerceAtLeast(0)
        return list.drop(from).firstOrNull { it.level <= level }
    }

    private fun pickKit(): SupplyKit {
        val weights = GlobalSupplyTables.kitWeights
        var roll = random.of(weights.sumOf { it.second })
        for ((kit, weight) in weights) {
            if (roll < weight) {
                return kit
            }
            roll -= weight
        }
        return weights.last().first
    }

    private fun pick(list: List<Weighted>): ObjType {
        var roll = random.of(list.sumOf { it.weight })
        for (entry in list) {
            if (roll < entry.weight) {
                return entry.obj
            }
            roll -= entry.weight
        }
        return list.last().obj
    }

    /** The whole part of [amount], and one more with the chance of its fraction. */
    private fun chanceCount(amount: Double): Int {
        if (amount <= 0.0) {
            return 0
        }
        val whole = floor(amount)
        val extra = if (random.randomDouble() < amount - whole) 1 else 0
        return whole.toInt() + extra
    }

    private fun noted(obj: ObjType): ObjType = objTypes.cert(objTypes[obj])

    /** Drops that add up when the same item is given twice. */
    private class Drops {
        private val counts = LinkedHashMap<ObjType, Int>()

        fun add(obj: ObjType, count: Int) {
            if (count > 0) {
                counts[obj] = (counts[obj] ?: 0) + count
            }
        }

        fun list(): List<DropResult> = counts.map { (obj, count) -> DropResult(obj, count) }
    }

    companion object {
        private val EMPTY = SupplyRoll(emptyList(), emptyList())

        /**
         * The chance of the stockpile for a kill of a monster with [hitpoints]: hitpoints divided
         * by [SupplySettings.hitpointsPerStockpile], at most 1.
         */
        fun stockpileChance(hitpoints: Int, settings: SupplySettings): Double =
            min(1.0, hitpoints / settings.hitpointsPerStockpile)
    }
}
