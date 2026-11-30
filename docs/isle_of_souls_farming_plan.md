# Isle of Souls: Farming plan

Planned with the user on 2026-11-26 and **built the same day** (see "What is built"). Not yet seen in a
real client: the user has to run `packCache` first (see "What the user has to do").

**Sources.** The crop tables come from tsps (`server/plugins/skills/data/farming-data.json` in
`RSPSApp/tsps`, BSD-2). Its patch-state values and crop timings are taken from RuneLite's
`PatchImplementation.java` and `Produce.java` (BSD-2). The file holds, for 23 patch types, which
value of the patch's transmit varbit means weeds, growing stage N, watered, diseased, dead or
harvestable, plus each crop's minutes per stage, stage count, regrowth and lives. Levels, XP, seed
counts and yields come from the Wiki "Seeds" tables (tsps `Data.Farming.js` holds them as rows).
tsps targets revision 237 and this cache is 233, so every item, loc and npc is checked against
`.data/symbols` when imported.

## Decisions (user)

1. **Scope:** the patch types and mechanics in the scope table below.
2. **Patches are per player.** Each player has their own crops, like birdhouses. A teammate
   standing at the same patch sees their own crop.
3. **Location:** anywhere on the isle with room. The user will look in game and move pieces
   about once it is built.
4. **Growth speed: 20x for every patch** (`farmingGrowthMultiplier` 20 in event settings).
5. **Hespori grows the moment it is planted.** The hespori patch is not in the farm: an entrance
   near the farm leads to the Hespori cave (the Farming Guild basement copy), and the patch is
   there. The boss fight is built later; until then the grown plant just stands there.
6. **Overgrown:** keep the rework below as written.
7. **Shop:** Sarah (the farming shop south of Falador), roaming around the farm.
8. **Location:** the north clearing below.

## Scope

| Part | In |
| --- | --- |
| Patches | 2 allotments, flower, herb, bush, tree, fruit tree, cactus, celastrus, hespori, plus the big compost bin |
| Mechanics | Rake, plant (seed dibber, spade for trees, trowel for pots), compost / supercompost / ultracompost, watering allotments, disease and plant cure, dead crops cleared with a spade, harvest lives with the Wiki yield formula (compost and magic secateurs), flowers protecting the allotment beside them, gardener payments, health checks, chopping a grown tree through the woodcutting module, picking fruit, berries and cactus spines, leprechaun noting |
| Saplings | Plant pot (filled with a trowel), seed on the pot, water it, and it is a sapling at once (no waiting) |
| Shop | Tools, compost, plant cure, pots, buckets. No seeds: seeds keep coming from drops, the Master Farmer, caskets and nests |
| Hooks | Tangleroot pet, Friendly Forager, league tasks, Overgrown |
| Out | Tithe Farm, Farming contracts, the Guild's level tiers, spirit trees and their travel, anima, redwood, the seed vault screen, hops, grapes, seaweed, belladonna, mushroom, calquat, hardwood, crystal tree, coral |

## Growth speed

The Wiki's crops grow in fixed cycles, and all crops of a type move on the same clock (a herb
grows a stage every 20 minutes on the 20-minute mark). The proposal: divide every cycle by one
`farmingGrowthMultiplier` in `event-settings.json` and keep the clock alignment. So the first stage
can be up to one cycle shorter than the rest, as in the real game. Weeds coming back keep
their normal speed (the compost bin was sped up too when it was built). Growth carries on while the player is logged out (the patch
keeps the real-world minute it was planted, like birdhouses).

Total time from planting to harvest (minutes per stage × stages):

| Crop | Normal | 5x | 10x | 20x |
| --- | --- | --- | --- | --- |
| Flowers (marigold, limpwurt, white lily...) | 20 min | 4 min | 2 min | 1 min |
| Potato, onion, cabbage, tomato | 40 min | 8 min | 4 min | 2 min |
| Sweetcorn, strawberry | 60 min | 12 min | 6 min | 3 min |
| Snape grass, potato cactus | 70 min | 14 min | 7 min | 3.5 min |
| Watermelon | 80 min | 16 min | 8 min | 4 min |
| **Every herb** (guam to torstol) | 80 min | 16 min | **8 min** | 4 min |
| Redberry bush | 100 min | 20 min | 10 min | 5 min |
| Whiteberry, poison ivy bush | 160 min | 32 min | 16 min | 8 min |
| Oak tree | 160 min | 32 min | 16 min | 8 min |
| Willow tree | 4 h | 48 min | 24 min | 12 min |
| Maple tree | 5 h 20 | 64 min | 32 min | 16 min |
| Yew tree | 6 h 40 | 80 min | 40 min | 20 min |
| Magic tree | 8 h | 96 min | **48 min** | 24 min |
| Cactus | 9 h 20 | 112 min | 56 min | 28 min |
| Celastrus | 13 h 20 | 2 h 40 | 80 min | 40 min |
| **Every fruit tree** (apple to dragonfruit) | 16 h | 3 h 12 | **96 min** | 48 min |
| Hespori | 32 h | 6 h 24 | 3 h 12 | 96 min |

Regrowth once grown (also divided):

| What | Normal | 10x |
| --- | --- | --- |
| One berry on a bush (4 on a full bush) | 20 min | 2 min |
| One fruit on a fruit tree (6 on a full tree) | about 45 min | about 4.5 min, so a full tree in about 27 min |
| One cactus spine (3) | 20 min | 2 min |

What 10x means for an 8-10 hour event: a herb run every 8 minutes; a magic tree about once
an hour; five or six fruit tree crops per patch; two or three hespori. If the long crops still feel
slow, the settings can take an override per patch type (for example fruit trees and hespori at
20x, everything else at 10x).

## Location and layout

The isle is crowded: a scan of every walkable level-0 tile with no loc on it (terrain flags, loc
footprints, ground decoration allowed) found only a few clear areas bigger than 12 × 9. Two are
good, and both can be reached on foot from the lobby with no doors (`tools/dungeons/collision.py`
flood fill):

| Spot | Clear ground | Nearby | Notes |
| --- | --- | --- | --- |
| **North clearing (proposed)** | about 33 × 9 at x 2182-2214, z 2954-2962, with more open ground north at x 2192-2202 up to z 2980 | woodland birds (hunter), butterflies, squirrels | North of the Soul Wars arena (which ends at z 2942), about 110 tiles north of the lobby, 40 tiles west of the Karamja Dungeon entrance (2253, 2955). Grass and flowers only, so no map locs to remove |
| East of the lobby (fallback) | about 16 × 10 at x 2266-2282, z 2846-2856 | imps, squirrels | About 60 tiles east of the lobby. Fits the patches more tightly |

Ruled out: x 2168-2178, z 2905-2920 (inside the Soul Wars arena, a PvP zone); the beach south of
the arena hut (sand crabs, and the Brimhaven Dungeon entrance at 2243, 2781 is in the other beach
spot); the north-east clearings (pyrefiends).

**Layout in the north clearing** (restarted 2026-11-30: every patch was taken out and the farm is
being rebuilt piece by piece, starting with the Falador farm's block of allotments, flower and herb,
read from the cache at 3050-3059, 3303-3312 and moved to 2200-2209, 2955-2964; its ring of border
stones fills the clear 12 x 12 at x 2199-2210, z 2954-2965):

| Piece | Size | At |
| --- | --- | --- |
| North-west allotment | L-shape in 5 x 6, bar along the top | 2200, 2959 |
| South-east allotment | L-shape in 5 x 6, bar along the bottom | 2205, 2955 |
| Flower | 2 x 2, between the allotments | 2204, 2959 |
| Herb | 2 x 2, north-east | 2208, 2963 |
| Big compost bin | 2 x 2 | 2211, 2955 (no border) |
| Fountain | 2 x 2 | 2186, 2961 |
| Tool leprechaun, Sarah (shop, roams the farm), gardener | npcs | 2185, 2954 / 2197, 2954 / 2198, 2957 |

Placed round the block by a script, to be fine-tuned with the map editor: tree 2189, 2956 (3 x 3),
fruit tree 2191, 2961, bush 2194, 2956, celastrus 2198, 2967 (3 x 3), cactus 2199, 2972.

The allotments are Falador's 18-tile L shapes (offsets and angles read from the cache; they use the Farming Guild's loc types, whose varbits the farming skill already drives).
The new block stands clear of the map tree at 2197,2956, so nothing is deleted at startup.

**Dirt and border stones** (`IsleFarm.decorations`, `PatchBorders`): every patch tile gets
`farming_dirtpatch` (ground decoration), and every tile beside a patch gets a
`farming_border_straight` (or `farming_border_corner` on the inside corner of an L) plus a
`farming_patch_shadow` wall on the side next to the patch. The rules are read from the farm north of
Ardougne and a unit test checks they reproduce all 66 of its stones exactly. Jagex never shares a
border tile between two patches, so patches must stand two tiles apart; a test fails if two rings
would meet (`IsleFarm.crowdedTiles`). Moving a patch only needs its coordinate changed: the dirt and
border follow. These are runtime locs with existing names, so no `packCache` is needed.

Fences, gates and a scarecrow are decoration and can be added when the user has seen it.

## How patches are drawn (engine facts from the cache)

- Each patch is a multiloc driven by one of the player's `farming_transmit_*` varbits (one byte,
  value 0-255 picks the picture). Two patches on the same varbit always show the same thing, which
  is why OSRS reuses `a`-`d` in every farming area.
- The Farming Guild's patch types each use a different varbit, so using those loc types lets every
  patch sit together with no swapping by area:

| Patch | Loc (Guild copy) | Varbit |
| --- | --- | --- |
| Allotment | 33693 `farming_veg_patch_13` | `farming_transmit_d` |
| Allotment | 33694 `farming_veg_patch_12` | `farming_transmit_c` |
| Flower | 33649 `farming_flower_patch_6` | `farming_transmit_h` |
| Herb | 33979 `farming_herb_patch_7` | `farming_transmit_e` |
| Bush | 34006 `farming_bush_patch_5` | `farming_transmit_b` |
| Tree | 33732 `farming_tree_patch_6` | `farming_transmit_g` |
| Fruit tree | 34007 `farming_fruit_tree_patch_6` | `farming_transmit_k` |
| Cactus | 33761 `farming_cactus_patch_2` | `farming_transmit_f` |
| Celastrus | 34629 `farming_celastrus_patch_1` | `farming_transmit_l` |
| Hespori | 34630 (Guild basement) | `farming_transmit_j` |
| Big compost bin | 34631 `farming_compost_bigbin_guild` | `farming_transmit_n` |

- Nothing else in the repo uses these varbits, so the server just sets them at login and on every
  change.
- The leprechaun npc is 0 `farming_tools_leprechaun`.
- Seeds already in the cache include the `*_seed` items and the watering-can stages (e.g.
  `potato_seed_2..5`).

## State per patch

Each patch keeps a few per-player varps (new symbols, so `packCache`):
- crop id, current stage, compost level, flags (watered, diseased, dead, protected), lives left
- the real-world minute of the next growth cycle

A growth step runs on login and on a periodic timer for online players. It moves each patch
forward by the cycles it has passed, rolls disease once per cycle (Wiki rates, lowered by compost)
and refreshes the transmit varbit from the tsps state table.

## What is built

| Piece | Where | What it does |
| --- | --- | --- |
| Crop table | `tools/farming/generate.py` -> `configs/FarmingCrops.kt` | 52 crops of the 9 patch kinds from tsps (source files and licence in `tools/farming/`); every item name checked against the cache at startup and by a test |
| Growth model | `model/FarmingModel.kt`, `PatchState.kt`, `CompostBin.kt` | Port of tsps's model: cycle grid divided by the multiplier, disease (compost, watering, protection), death, regrowth, stumps, weeds coming back, the picture value for every state. 11 unit tests |
| Patches and saving | `Farms.kt` (farming module) | Two varps per patch (state + next-change second, real time, so crops grow offline), the transmit varbit redrawn on every change, a 5-tick timer while anything is due, pictures re-sent the tick after login |
| Actions | `scripts/FarmingScript.kt` | Every child loc of the 11 Guild patches is registered; the option's name decides: rake, plant (dibber or spade, 3 seeds for allotments), compost, water, cure, prune, inspect, check health, pick/harvest (with the Wiki's chance to save a life), chop (woodcutting's axes and rates, Lumberjack's CutRoll applies), clear/dig up (asks first while growing), the big compost bin (fill, rot, open, take, compost potion, volcanic ash) |
| Helpers | `scripts/FarmingHelpers.kt` | Seed on a filled plant pot (trowel) -> seedling; watering it -> sapling at once; empty pot on a weeded patch -> filled pot; fountain fills watering cans and buckets; tool leprechaun notes produce; gardener Alain protects crops for the Wiki's payment; `::farmkit`, `::farmgrow` |
| The farm | `isleofsouls/farm/IsleFarm.kt`, `IsleFarmScript.kt` | Placed at startup in the north clearing (ground decoration under each piece removed); Sarah (npc 501) with her shop roams 8 tiles; leprechaun; Alain; a fountain |
| Hespori cave | `Dungeon.HESPORI_CAVE` | The Farming Guild's cave entrance at (2211, 2959) leads to the real cave (arrival 1247,10081); the cave exit leads back. `::dungeon hespori` |
| Relics | `relics/LeagueFarmingRelics.kt` | Overgrown as reworked below; Friendly Forager rolls on every harvest |
| Tasks | `tasks/LeagueFarmingTasks.kt`, `LeagueSkillTasks` | 15 tasks (enum keys 624-638): 280-285, 516, 779, 576, 858, 703 and the 99 / 25M / 35M / 50M tasks 270, 271, 1482, 1505. Five renamed so they no longer name a place |
| Settings | `event-settings.json` `farmingGrowthMultiplier` | 20 (also the default), pushed to `FarmingSettings` at startup |

Events for other content: `FarmingEvents.SeedUse/GrowthRules/Grown` (mutable) and
`Raked/Planted/Composted/Watered/Cured/Protected/Checked/Harvested/Replanted/CompostTaken/Sapling`.

Tests: farming module 11 unit + 6 integration; isle `IsleFarmTest` (placement, Overgrown replant,
no replant without it, a task) and the updated `DungeonTest`; the full server boots in a sandbox with
371 scripts.

## Guesses and deviations (say if any should change)

- **Planting experience waits** until the health check, or the last harvest (tsps follows the
  Wiki's June 2026 change). The Hespori gives its planting experience at once.
- **The compost bin also rots 20x faster** (90 minutes becomes 4.5), unlike the plan's "normal
  speed": a 90-minute bin seemed too slow for a one-day event.
- **What rots into supercompost** is a rule of thumb: produce of crops from level 32 up, cactus
  spines and celastrus bark; weeds and the rest make compost; flowers and logs do not compost.
- **Disease** rates the Wiki does not publish use tsps's estimate (16/128 a cycle).
- **Trees**: a farmed tree comes down to a stump on one log in eight; the stump grows back after one
  growth cycle; clearing a stump gives no roots. A fruit tree with no fruit and a bare celastrus
  come down in one swing.
- **Flowers** give one each, woad three, limpwurt three plus a level roll (tsps).
- **Saplings**: planting one does not give the plant pot back (unchecked against the Wiki).
- **Water** comes from a fountain placed by the farm (nothing else on the isle fills cans).
- **The leprechaun** only notes produce (no tool storage screen); "Exchange" says so.
- **Sarah** sells the Wiki's stock plus supercompost and volcanic ash (so ultracompost does not need
  ash the isle cannot mine); she buys at 40% (a guess).
- **The Hespori**: built 2026-11-27 (`isle_of_souls_hespori.md`): "Harvest" with a spade wakes
  it in the player's own cave, and the dead plant is cleared for the drops. Hespori seeds now
  come from farming (1 in 25 per finished harvest or health check).
- **Layout**: the coordinates, the angle of each piece (bin, cactus, celastrus), the cave entrance's
  angle and the npc spots are first guesses for the user to move in game (`IsleFarm.kt`,
  `Dungeon.HESPORI_CAVE`).
- **Left out**: "Create a Compost Potion" (task 1367): Herblore has no compost potion recipe.

## What the user has to do

Stop the server and run `./gradlew packCache` (new: 22 varps in `varp.sym`, timer `farming_tick`,
5 task structs in `struct.sym`, Sarah's shop stock and wander, task enum and task texts), then
start it again.

## Client checklist (not seen in a real client)

1. Walk to the farm (north of the Soul Wars arena, about 2198, 2958). Every patch should be weedy.
2. Allotments: the two L-shapes look like the Farming Guild's (tile angles copied from it).
3. Rake, compost, plant, water an allotment; plant a herb; at 20x a herb is grown in about 4 minutes.
4. Sarah wanders and her shop opens (Talk-to and Trade); the fountain fills cans and buckets.
5. Leprechaun notes produce; Alain asks to protect a growing allotment, bush or tree.
6. Compost bin pictures while filling, rotting, open; taking compost.
7. Tree: check health, chop to a stump, stump grows back; fruit tree picking; celastrus bark.
8. Hespori cave: enter by the cave beside the farm, plant a hespori seed, leave by the cave exit.
9. Leagues task list shows the 15 farming tasks, the five renamed ones with their new text.
10. Dev commands: `::farmkit`, `::farmgrow`, `::dungeon hespori`.

## Relic: Overgrown (tier 7), as built

The Raging Echoes version is built on the seed vault, which the isle does not have. Proposal:
- Crops never get diseased or die.
- A planted seed has a 75% chance not to be used up.
- When a crop is fully grown and the team bank has another seed of the same kind, the patch
  harvests itself into the team bank and replants, with ultracompost added for free.

## League tasks (what was considered)

Raging Echoes tasks that fit as written: Rake a Farming Patch, Plant Seeds in an Allotment Patch,
Protect Your Crops, Harvest an Irit Leaf, Fill a Bucket With Supercompost, Check a grown Fruit Tree,
Reach Level 99 Farming, the 25/35/50 million XP tasks (plus the level milestones in
`LeagueSkillTasks`). Island ones to add: harvest a ranarr / snapdragon / torstol, check a magic
tree, grow a celastrus, grow a hespori, plant 100 seeds, harvest 500 herbs, get Tangleroot.

## Settled questions

1. Growth speed: 20x for everything.
2. Hespori: instant growth, the patch in a cave behind an entrance near the farm, the fight later.
3. Overgrown: keep the rework above.
4. Shop keeper: Sarah, roaming the farm.
