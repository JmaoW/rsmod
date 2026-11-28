package org.rsmod.content.areas.misc.isleofsouls.supplies

/**
 * What the event file (`event-settings.json`, the `supplies` object) sets for the global supplies
 * table (see [GlobalSupplies]). Every key is optional:
 * ```
 * "supplies": {
 *   "enabled": true,
 *   "hitpointsPerRoll": 150, "bossRolls": 2, "minCombatLevel": 50, "minDamageShare": 0.1,
 *   "potionChance": 0.25,
 *   "hitpointsPerFish": 125, "hitpointsPerKit": 500, "wranglerFoodMultiplier": 1.5,
 *   "bonusMultiplier": 1.0,
 *   "crateEvery": 10,
 *   "rationMinutes": 60
 * }
 * ```
 * - `hitpointsPerRoll`: a kill rolls the table with a chance of the monster's hitpoints divided by
 *   this, capped at one roll for most monsters and at `bossRolls` rolls for a boss.
 * - `minCombatLevel`: monsters below this combat level give nothing (bosses are never below it).
 * - `minDamageShare`: a player must have done at least this share of the monster's hitpoints in
 *   damage to get a roll of their own.
 * - `potionChance`: the chance of a prayer potion or super restore with each sustain roll.
 * - `hitpointsPerFish` and `hitpointsPerKit`: the stockpile's raw fish and potion kits are the
 *   monster's hitpoints divided by these (a fraction is a chance of one more).
 * - `wranglerFoodMultiplier`: the stockpile's fish count for a player with Animal Wrangler.
 * - `bonusMultiplier`: multiplies every boss bonus chance (capped at 100%).
 * - `crateEvery`: a supply crate every this many boss kills (all bosses together); 0 turns it off.
 * - `rationMinutes`: how many minutes of playtime a Nurse Milo ration takes to be ready.
 */
data class SupplySettings(
    val enabled: Boolean = true,
    val hitpointsPerRoll: Double = 150.0,
    val bossRolls: Int = 2,
    val minCombatLevel: Int = 50,
    val minDamageShare: Double = 0.1,
    val potionChance: Double = 0.25,
    val hitpointsPerFish: Double = 125.0,
    val hitpointsPerKit: Double = 500.0,
    val wranglerFoodMultiplier: Double = 1.5,
    val bonusMultiplier: Double = 1.0,
    val crateEvery: Int = 10,
    val rationMinutes: Int = 60,
) {
    companion object {
        val KEYS =
            setOf(
                "enabled",
                "hitpointsPerRoll",
                "bossRolls",
                "minCombatLevel",
                "minDamageShare",
                "potionChance",
                "hitpointsPerFish",
                "hitpointsPerKit",
                "wranglerFoodMultiplier",
                "bonusMultiplier",
                "crateEvery",
                "rationMinutes",
            )
    }
}
