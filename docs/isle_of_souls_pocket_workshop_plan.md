# Pocket Workshop (tier 7 relic) — scope

Replaces Raging Echoes' Pocket Kingdom (no Miscellania). Tier 7 (16,000 points), against Grimoire
and Overgrown. Scoped and **built 2026-12-12** (see "As built" at the end); not committed, not yet
checked in a real client.

## Decided (2026-12-12)

| Question | Answer |
|----------|--------|
| How stations appear | A real station is spawned next to the player, so the existing skill scripts run unchanged |
| Stations | Furnace, anvil, range, spinning wheel, sawmill (planks), altar (recharge prayer). No loom, no pottery |
| Who can use one | The owner and their teammate. Other players get "This isn't your workshop." |
| Extra power | Both: **bank-linked** (materials from the bank, products back to it) and **faster** (half the ticks) |
| Collision | **None.** Stations are visible to everyone but never block anyone (decided later on 2026-12-12; team-only locs were considered and turned down) |

## How it plays

1. Confirming the relic hands out the **Pocket workshop** (cache obj `league_relic_pocket_kingdom_item`,
   renamed by an obj edit). It joins `RelicItem` (tier index 6, option 1), so it is re-granted like
   the other relic items.
2. Item ops: **Set up** (menu: Furnace / Anvil / Range / Spinning wheel / Sawmill / Altar),
   **Last-station** (sets up the last one picked), Destroy.
3. The station appears on the nearest free tile next to the player, with the cache's
   `league_5_pocket_kingdom_open` spotanim; `..._close` plays when it goes.
4. One station per player. It goes when the owner sets up another, walks more than ~15 tiles
   away, logs out, or leaves it unused for 5 minutes.
5. The relic screen text (struct name/description params) is rewritten to match.

## Stations

| Station | What spawns | Existing code it reuses |
|---------|-------------|-------------------------|
| Furnace | Smallest cache loc named "Furnace" with a "Smelt" op | `Smelting` (smithing), molten glass in crafting `Stations` |
| Anvil | Cache loc "Anvil" with "Smith" | `Smithing` |
| Range | A cache range that `Cooking.heatSource` sees as a range | `Cooking` |
| Spinning wheel | Cache loc "Spinning wheel" | crafting `Stations` |
| Sawmill | The **sawmill operator NPC** (there is no sawmill loc), standing beside you | `HouseAgentsScript` plank menu, the usual coin fees |
| Altar | Cache loc "Altar" with "Pray-at" | prayer `Altars` (bone offering works too, at the normal altar rate) |

## Bank-linked

- Uses the team bank (`TeamBanks.bankOf`), or the player's own bank when they have no team.
- Starting a job counts materials in the inventory **plus the bank**, so menus and the smithing
  screen offer what the bank can make.
- When the inventory runs out mid-job, the station deposits the products and withdraws the next
  load (hammer and coins stay put), then carries on until the bank runs out.
- Sawmill fees come out of the bank as well.
- Each skill loop needs a small hook at its "ran out of materials" point (smelting, smithing,
  cooking, spinning/glass, planks). Only pocket stations answer it.

## Faster

- Each action at a pocket station takes half the usual ticks (rounded up, minimum 1).
- One speed hook (single static slot, like `ProductionBatch.rule`) read by the same five loops,
  answered only for pocket stations.
- Stacks with Production Master: that relic already does a whole inventory per action, so
  for Production Master players the gain is mainly bank-linking.

## Engine and code work

- `relics/LeaguePocketWorkshop.kt`: item ops, spawn/despawn, owner tracking, station registry
  (by loc/NPC), and the answers to the hooks below.
- No-collision spawn: a `LocRepository`/`LocRegistry` add + delete that skips the collision map.
  Both ends must skip it, or removing a station would clear collision that belongs to the tile.
  The loc still goes in the spawned-loc store, so it is sent to everyone and clicks validate as
  usual. A station only goes in an empty loc slot (never replacing a map loc). The sawmill
  operator NPC needs nothing: players already walk through NPCs.
- Access hook in the player loc/NPC interaction path, so all six stations refuse other teams
  in one place instead of in each skill.
- Speed + restock hooks in smithing (2 loops), cooking, crafting stations, sawmill.
- Obj edit (name, desc, iops) + struct edit (relic name/description). Needs `packCache` + a
  client check.
- Integration tests: one per station (spawn, use, despawn), access refusal, bank restock, half
  speed, placement with no room, tile collision unchanged after spawn and despawn, using a
  station while standing next to (or on) it.

## Still open

1. ~~Altar balance~~ **Decided 2026-12-12: the altar works everywhere**, bosses, instances and
   raids included, with no cooldown (like the teleport relics).
2. ~~Where it can't be set up~~ **Decided 2026-12-12: anywhere with room.** The only refusal is
   no free tile next to the player ("There isn't enough room here."); raids, Fight Caves, the
   Inferno and the POH are all allowed.
3. ~~Lifetime~~ **Decided 2026-12-12: 5 minutes unused, or the owner more than 15 tiles away**
   (plus setting up another or logging out).

Nothing is open; ready to build.

## As built (2026-12-12)

Code:
- `relics/LeaguePocketWorkshop.kt`: item ops (Set up menu, Last-station), logout clean-up, installs
  the `WorkStations` rule.
- `relics/PocketWorkshop.kt`: the stations (one per player), placement, team access, the despawn
  check every 2 ticks (idle 500 ticks, owner over 15 tiles away or on another level).
- `relics/PocketWorkshopConfigs.kt`: loc/spotanim/struct refs, relic text, item edit.
- `construction/HouseAgentsScript.kt`: a workshop sawmill operator is team-only and bank-linked.
- 13 integration tests in `LeaguePocketWorkshopTest` (sandbox, all pass).

Engine pieces (reusable):
- `GhostLocs` + `collision = false` on `LocRegistry.add` / `LocRepository.add`: a loc with no
  collision. Taking it away (delete, or another loc replacing it in its slot) never clears the
  tile's real collision; a test covers the replacement case.
- `WorkStations` (api/player): `refusal` (checked in `OpLocHandler`/`OpLocTHandler`, before the
  player walks), `delay`/`ticks` (half speed), `restock` (banks products, withdraws whole sets of
  materials that fit). Called by Smelting, Smithing, Cooking, CraftingMaker/Stations.
- `ProtectedAccess.ocStackable`.

The locs: furnace `wilderness_resource_furnace`, anvil `anvil`, range `piscarilius_range`,
spinning wheel `spinningwheel` (all 1 by 1), altar `altar` (2 by 1). Placed facing west, sides
before corners, up to 2 tiles out, only on walkable tiles with no loc in the centrepiece slot.

My calls (tell the user if questioned):
- "All" (28) at a bank-linked furnace, spinning wheel or molten glass means everything in the bank;
  a smaller number is that many.
- The anvil still needs a hammer in the inventory; it fetches bars of the clicked metal (or the
  best banked metal) and banks what is smithed.
- A range with nothing raw carried cooks the first banked food the player can cook there.
- The sawmill is instant anyway, so only bank-linking applies; it says how many planks went to the
  bank. Fees as usual, from the inventory first, then the bank.
- The altar only recharges prayer and takes bone offerings as a normal altar; no bank or speed
  change.
- Last-station is remembered until the server restarts (not saved).
- Clicks from other teams are refused with "This isn't your workshop." Teammates count as users
  for the idle timer.

Needs `packCache` (struct `1126` added to `.data/symbols/struct.sym` as
`league_relic_pocket_kingdom`; item name/ops; relic name and description), then a client check:
item options, relic screen text, the open/close graphics, and how the stations look.
