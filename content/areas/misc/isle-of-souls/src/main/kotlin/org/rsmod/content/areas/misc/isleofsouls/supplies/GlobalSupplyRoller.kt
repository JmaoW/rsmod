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

/** What the roll needs to know about the player it is for. */
class SupplyRecipient(
    val cookingLevel: Int,
    val herbloreLevel: Int,
    val wrangler: Boolean = false,
    val forager: Boolean = false,
)

/**
 * Rolls the global supplies table for one player and one kill (see [GlobalSupplies] for the rules).
 * The result lists each item once; the stockpile's items are already noted.
 */
class GlobalSupplyRoller
@Inject
constructor(private val random: GameRandom, private val objTypes: ObjTypeList) {
    fun roll(
        target: SupplyTarget,
        recipient: SupplyRecipient,
        settings: SupplySettings,
    ): List<DropResult> {
        if (target.hitpoints <= 0) {
            return emptyList()
        }
        if (target.boss == null && target.combatLevel < settings.minCombatLevel) {
            return emptyList()
        }
        val drops = LinkedHashMap<ObjType, Int>()
        fun add(obj: ObjType, count: Int) {
            if (count > 0) {
                drops[obj] = (drops[obj] ?: 0) + count
            }
        }

        val perRoll = target.hitpoints / settings.hitpointsPerRoll
        val cap = if (target.boss != null) settings.bossRolls.toDouble() else 1.0
        repeat(chanceCount(min(perRoll, cap))) {
            add(pick(GlobalSupplyTables.sustainFood(target.combatLevel)), random.of(1, 3))
            if (random.randomDouble() < settings.potionChance) {
                val potions = GlobalSupplyTables.sustainPotions
                add(potions[random.of(potions.size)], 1)
            }
        }

        if (random.randomDouble() < min(perRoll, 1.0)) {
            stockpile(target, recipient, settings, ::add)
        }

        target.boss?.bonuses?.forEach { bonus ->
            if (random.randomDouble() < min(1.0, bonus.chance * settings.bonusMultiplier)) {
                add(bonus.obj, 1)
            }
        }
        return drops.map { (obj, count) -> DropResult(obj, count) }
    }

    private fun stockpile(
        target: SupplyTarget,
        recipient: SupplyRecipient,
        settings: SupplySettings,
        add: (ObjType, Int) -> Unit,
    ) {
        val fishFactor = if (recipient.wrangler) settings.wranglerFoodMultiplier else 1.0
        val fish = chanceCount(target.hitpoints / settings.hitpointsPerFish * fishFactor)
        if (fish > 0) {
            val picked = pick(GlobalSupplyTables.stockpileFish(target.combatLevel))
            // Animal Wrangler cooks fish whatever the player's level, so their fish come cooked.
            val obj =
                if (recipient.wrangler) {
                    Cooking.recipe(picked)?.cooked ?: picked
                } else {
                    cookable(picked, recipient.cookingLevel)
                }
            add(noted(obj), fish)
        }

        val kits = chanceCount(target.hitpoints / settings.hitpointsPerKit)
        repeat(kits) {
            val kit = makeable(pickKit(), recipient.herbloreLevel) ?: return@repeat
            val herb = if (recipient.forager) kit.unfinished else kit.grimy
            add(noted(herb), 1)
            add(noted(kit.secondary), 1)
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
}
