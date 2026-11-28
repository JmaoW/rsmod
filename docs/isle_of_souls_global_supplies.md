# Isle of Souls: global supplies

Built 2026-11-28. The event lasts one day, so players should spend it fighting rather than gathering
food and potions. A global table adds supplies to monster kills, bosses add bonus potions and a crate,
and Nurse Milo hands out a ration every hour. Animal Wrangler (food) and Friendly Forager (potions)
are still worth picking: the table covers part of a player's upkeep, and those two relics multiply
what it gives.

Code: `content/areas/misc/isle-of-souls/.../supplies/`. Tests: `GlobalSuppliesTest` (integration).

## Which kills roll it

- Only monsters with a **proper drop table**. The roll hangs on `NpcDropEvents.Rolled`, which a kill
  with no table never sends. That covers every path: `NpcDeath`, and the custom reward code of
  Scurrius, Obor/Bryophyta, Hespori, the Wilderness bosses and the Echo kings.
- Never in the **raids** (ToA, ToB, CoX), the **Gauntlet**, the **Fight Caves**, the **Inferno** or the
  **Colosseum** (`SupplyExclusions`). The check is on the player: in a raid region or a Gauntlet run,
  or standing in one of those team instances.
- Monsters below **combat level 50** give nothing.
- **Who:** every player with at least **10%** of the monster's hitpoints in damage (hero points) gets
  their own roll. A kill rolled from a stand-in npc that has no hero points (Hespori, the Echo
  Dagannoth Kings) rolls for the player the loot went to.

## Layer A: sustain (unnoted)

- Each roll: **1-3 cooked food**, by the monster's combat level:

  | Combat | Food |
  |---|---|
  | 50-99 | lobster or swordfish |
  | 100-199 | monkfish or shark |
  | 200+ | shark (75%) or karambwan (25%) |

  Plus a **25%** chance of one **prayer potion(4)** or **super restore(4)**.
- **Rolls per kill:** hitpoints ÷ 150. Ordinary monsters are capped at 1 roll, so a monster with
  fewer than 150 hitpoints has that fraction as its chance. Bosses are capped at **2** rolls. A
  fraction counts as the chance of one more roll.

## Layer B: stockpile (noted)

- It comes with the same chance as one roll (hitpoints ÷ 150, capped at 100%).
- **Raw fish:** hitpoints ÷ 125.

  | Combat | Fish |
  |---|---|
  | 50-99 | lobster or swordfish |
  | 100-199 | monkfish or shark |
  | 200+ | shark (50), anglerfish (30) or manta ray (20) |

  The fish **steps down** to the best one the player can cook: manta 91, anglerfish 84, shark 80,
  monkfish 62, swordfish 45, lobster 40, tuna 30, salmon 25, trout 15, shrimps 1.
- **Potion kits:** hitpoints ÷ 500. A kit is a grimy herb and its secondary: prayer (40%), super
  restore (35%) or Saradomin brew (25%). Kits **step down** by Herblore level: brew 81, super restore
  63, prayer 38, restore 22, strength 12, attack 3. Below level 3 there is no kit. Vials are not in
  the kits; the general store now sells vials of water (1,000, restocking every tick) and vial packs.
- **Animal Wrangler:** the fish arrive **cooked**, **1.5×** as many, and at any Cooking level (as the
  relic's auto-cook works).
- **Friendly Forager:** the herbs arrive as **unfinished potions**. With the relic's 90% secondary
  save and 4-dose potions, the same kits go a good deal further.

## Boss bonuses

One extra roll per kill for each bonus below, on top of the 2-roll cap. Every bonus is a finished
4-dose potion, unnoted. An Echo uses its boss's entry (the name minus " (Echo)").

| Boss | Bonus | Chance |
|---|---|---|
| Zulrah | anti-venom+ | 25% |
| Vorkath | extended super antifire / anti-venom | 25% / 15% |
| King Black Dragon | extended antifire | 25% |
| Cerberus | prayer potion | 30% |
| Kalphite Queen | superantipoison | 25% |
| Dagannoth Rex / Prime / Supreme, Echo kings | super restore | 30% |
| Thermonuclear smoke devil | magic potion | 20% |
| Hespori | super combat | 15% |
| Scurrius | prayer potion | 20% |
| Obor / Bryophyta | super strength | 20% |
| Callisto / Artio | super combat | 20% |
| Venenatis / Spindel | superantipoison | 25% |
| Vet'ion / Calvar'ion | super restore | 20% |
| General Graardor | super combat | 20% |
| Commander Zilyana | super restore | 25% |
| Kree'arra | ranging potion | 25% |
| K'ril Tsutsaroth | super restore / superantipoison | 20% / 15% |

The list is `GlobalSupplyTables.bosses`. A boss is matched by npc name, and a test checks every name
exists in the cache. The Echo kings' loot holder is called "Suspicious water", so it is matched by type
instead and uses their 1,800-hitpoint pool. Nex is not listed.

## Supply crate

Every **10th** boss kill (any bosses, per player, varp `isle_supplies_boss_kills`) adds **20 sharks,
4 prayer potion(4) and 2 super restore(4)**, all noted, with the message "You find a supply crate
among the loot."

## Nurse Milo

- A'abla (`duel_nurse1`), renamed **Nurse Milo** with a pale skin. Her skin recolour 4550 → 6705
  became 4550 → **4575** (h4 s3 l95, about #dab8a0); her other three recolours are kept. "Heal" became
  "Collect". She stands in the Soul Wars lobby at **2213, 2841**, three tiles east of Probita.
- **Ration:** 20 sharks, 4 prayer potion(4), 2 super restore(4), once per **60 minutes of playtime**
  (varp `playtime`, in ticks). A ration that isn't collected doesn't pile up: the hour restarts when
  the last one is collected (varp `isle_supplies_ration_at`). The first one is ready after the first
  hour.
- It goes into the inventory, noted if it does not fit unnoted (3 free slots needed).
- The type is A'abla's own, so the A'abla spawned at Emir's Arena by the world spawns also becomes
  Nurse Milo.

## Drops, tracker, boosts

- Supplies land **under the player they are for** (always reachable, also for Zulrah), visible to them
  first, like any drop.
- They join that kill in the **loot tracker**: `NpcDeath.sendLootTracker(..., sameKill = true)` reuses
  the kill id that was just sent. Players who earned a roll but were not given loot get theirs one
  tick later, as a kill of their own.
- **No announcements.** The relics' drop-rate boost never touches the table.

## Settings (`event-settings.json`, all optional)

```json
"supplies": {
  "enabled": true,
  "hitpointsPerRoll": 150, "bossRolls": 2, "minCombatLevel": 50, "minDamageShare": 0.1,
  "potionChance": 0.25,
  "hitpointsPerFish": 125, "hitpointsPerKit": 500, "wranglerFoodMultiplier": 1.5,
  "bonusMultiplier": 1.0,
  "crateEvery": 10,
  "rationMinutes": 60
}
```

`crateEvery: 0` turns the crate off. The startup log line "Event settings: ..." prints them.

## Needs `packCache`

New varps (`isle_supplies_boss_kills` 65183, `isle_supplies_ration_at` 65184 in `varp.sym`), Nurse
Milo's npc edit, and the general store's two new stock lines (`InvBuilds`, `BaseObjs.vial_water`,
`pack_vial_water`).

## Guesses and limits

- All rates are first guesses to tune after playtesting (the settings above).
- Bosses whose loot comes from a stand-in npc with no damage record (Hespori, the Echo kings) give
  supplies only to the player who got the loot, not to every helper.
- In the loot tracker, the Echo kings' supplies join the kill under the stand-in's npc id, while their
  loot is shown under the king that died first.
- Not checked in the real client: Nurse Milo's look and option, the lobby tile, and the store stock.
