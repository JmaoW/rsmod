package org.rsmod.content.areas.misc.isleofsouls.supplies

/**
 * What the event file (`event-settings.json`, the `supplies` object) sets for the global supplies
 * table (see [GlobalSupplies]). Every key is optional:
 * ```
 * "supplies": {
 *   "enabled": true, "sustainEnabled": false, "stockpileEnabled": true,
 *   "hitpointsPerRoll": 150, "bossRolls": 2, "minCombatLevel": 50, "minDamageShare": 0.1,
 *   "potionChance": 0.25, "foodBelow": 3, "potionsBelow": 2,
 *   "hitpointsPerStockpile": 25000, "stockpileCount": 50, "wranglerFoodMultiplier": 1.5,
 *   "bonusMultiplier": 1.0,
 *   "crateEvery": 10,
 *   "rationMinutes": 60
 * }
 * ```
 * - `enabled`: `false` turns the whole table off (both tiers, boss extras, the crate).
 * - `sustainEnabled`: tier A, the unnoted food and potions under the player. Off by default. The
 *   boss extras and the supply crate are not part of it and stay on.
 * - `stockpileEnabled`: tier B, the rare noted stockpile on the loot tile.
 * - `hitpointsPerRoll`: a kill rolls the table with a chance of the monster's hitpoints divided by
 *   this, capped at one roll for most monsters and at `bossRolls` rolls for a boss.
 * - `minCombatLevel`: monsters below this combat level give nothing (bosses are never below it).
 * - `minDamageShare`: a player must have done at least this share of the monster's hitpoints in
 *   damage to get a roll of their own.
 * - `potionChance`: the chance of a prayer potion or super restore with each sustain roll.
 * - `foodBelow`: the sustain layer gives food only while the player carries fewer than this many
 *   pieces of food. `potionsBelow`: it gives a prayer potion or super restore only while they carry
 *   fewer than this many of the two (any dose). 0 turns that part off.
 * - `hitpointsPerStockpile`: a kill gives the stockpile with a chance of the monster's hitpoints
 *   divided by this (1 in `hitpointsPerStockpile / hitpoints`).
 * - `stockpileCount`: how many of each item a stockpile drop gives. A stockpile is either raw fish
 *   or a potion kit (herb and secondary), half the time each.
 * - `wranglerFoodMultiplier`: multiplies the stockpile's fish for a player with Animal Wrangler.
 * - `bonusMultiplier`: multiplies every boss bonus chance (capped at 100%).
 * - `crateEvery`: a supply crate every this many boss kills (all bosses together); 0 turns it off.
 * - `rationMinutes`: how many minutes of playtime a Nurse Milo ration takes to be ready.
 */
data class SupplySettings(
    val enabled: Boolean = true,
    val sustainEnabled: Boolean = false,
    val stockpileEnabled: Boolean = true,
    val hitpointsPerRoll: Double = 150.0,
    val bossRolls: Int = 2,
    val minCombatLevel: Int = 50,
    val minDamageShare: Double = 0.1,
    val potionChance: Double = 0.25,
    val foodBelow: Int = 3,
    val potionsBelow: Int = 2,
    val hitpointsPerStockpile: Double = 25_000.0,
    val stockpileCount: Int = 50,
    val wranglerFoodMultiplier: Double = 1.5,
    val bonusMultiplier: Double = 1.0,
    val crateEvery: Int = 10,
    val rationMinutes: Int = 60,
) {
    companion object {
        val KEYS =
            setOf(
                "enabled",
                "sustainEnabled",
                "stockpileEnabled",
                "hitpointsPerRoll",
                "bossRolls",
                "minCombatLevel",
                "minDamageShare",
                "potionChance",
                "foodBelow",
                "potionsBelow",
                "hitpointsPerStockpile",
                "stockpileCount",
                "wranglerFoodMultiplier",
                "bonusMultiplier",
                "crateEvery",
                "rationMinutes",
            )
    }
}
