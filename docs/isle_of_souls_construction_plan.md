# Isle of Souls: Construction plan

Planned with the user on 2026-12-06. **Built the same day (all of C0-C5): see "As built" below.** This replaces the "build sites"
idea in `isle_of_souls_content_plan.md` (section 1): the isle gets real player-owned houses,
one per team.

**Sources.** tsps (`RSPSApp/tsps`, BSD-2, checked out next to this repo as `../tsps`) has a full
player-owned house: `server/plugins/skills/construction/` (about 16,000 lines of JS) and
`docs/construction.md`. Its flows, messages and client contracts come from rsprox captures of
the live game (rev 224-239), so they are the first source for how anything behaves. Its tables
in `construction/data/` (`rooms.json` 28 rooms, `hotspots.json` 146 hotspots, `furniture.json`
483 pieces with built loc ids, XP and build animation) are imported, with the coordinate fix
below. Levels, materials and names come from the cache's own tables. The Wiki fills the gaps.
tsps targets a newer cache than our rev 233, so every id is checked against `.data/symbols`.

## Decisions (user, 2026-12-06)

1. **One house per team.** Any teammate builds in it, like the shared team bank.
2. **Any teammate may remove** rooms and furniture, with the usual "Really remove it?" confirm.
3. **Only the team can enter.** No guests from other teams, no "Enter friend's house".
4. **All 28 rooms** are buildable.
5. **Furniture behaviour only where it helps the event** (list below). Everything else is built
   for XP and looks and does nothing when clicked.
6. **Planks come from a sawmill operator NPC** (logs plus coins). Plank Make (Lunar) already
   works.
7. **Entry:** a house portal in the Soul Wars lobby, the sawmill operator on one side of it and
   an estate agent (house styles) on the other. Teleport to House, house tablets and the
   Construction cape teleport work too.

Second round (open questions answered the same day):

8. **Building mode: two copies.** A normal copy and a building copy of the team house run side by
   side; each player picks their mode (see "Instances and building mode").
9. **Teams start with the garden only** (garden and exit portal), as a real new house.
10. **Room cap from the builder's own level.**
11. **Real prices.** Real plank prices, room costs and materials; the league XP rate is what
    shortens training. Tune later only if coins turn out short.
12. **House tablets only from the lectern.** Until a team has a study, players use the lobby
    portal or the Teleport to House spell.
13. **Placement:** the portal, sawmill operator and estate agent start at a temporary spot near
    the lobby bank chest; the user moves them with the map editor wand once C0 is in.

## As built (2026-12-06)

Everything in the build order went in at once. Code is in
`content/areas/misc/isle-of-souls/.../isleofsouls/construction/`; tests in the same package under
`src/integration` (`ConstructionTest`, 10 tests, all passing in the sandbox).

**Files.**

| File | What |
| --- | --- |
| `ConstructionData.kt` + `construction_data.json` | tsps rooms, hotspots, furniture (Y offset fixed), styles, filler chunks, the League hall |
| `TeamHouseStore.kt` | `TeamHouse` (rooms, style, doors option, directed portals, nexus last), JSON |
| `TeamHouses.kt` | `.data/league/team-houses.json`, the normal and building copies, redraws (`RegionRegistry.replaceZone`), furniture drawing, doors, lit burners, entry and landing tiles |
| `HouseBuilding.kt` | Build/Upgrade/Remove furniture (menu 458), rooms through doorways (room menu, rotate, preview), room cap, materials, nails, flatpacks, XP |
| `ConstructionScript.kt` | Lobby portal, enter/leave, loading screen, House Options, stairs and ladders (building a room above/below in building mode), Teleport to House, house tablet, Construction cape, logout, dev commands |
| `Stairs.kt` | Which stairs pair with which, `ROOM_ABOVE`/`ROOM_BELOW` (tsps) |
| `HouseAgentsScript.kt` | Sawmill operator (plank menu, use logs on him) and estate agent (styles) |
| `HouseFurnitureScript.kt` | Pools, altar and burners, jewellery box, mounted glory, portal chamber, nexus, larders/shelves/sinks, tool stores, workbench, lecterns, tablet breaking |
| `Workbench.kt` + `workbench.json` | The workbench's flatpack categories (tsps) |
| `ConstructionTasks.kt` | Task hooks (649, 356, 357, 358, 359, 360, 570, 572, 581) |

**Placement.** The portal is at 2216,2864 with the sawmill operator at 2214,2863 and the estate
agent at 2222,2863; players come out at 2218,2862 (`ConstructionScript` companion). The portal is
a loc, so the map editor wand moves it; the two NPCs and the return tile are constants, so moving
them means sending the new tiles.

**Dev commands.** `::pohroom KEY [x z level rot]` adds a room, `::pohclear` resets the house to
the garden, `::pohmats` gives tools and materials, `::pohstyle INDEX` sets the style.

**Engine and other modules touched.** `RegionRegistry.replaceZone` (swap one zone of a live
region), the angle of deleted static locs in `LocRegistryRegion`, an optional `labels` list on
`ProtectedAccess.skillMulti` (the plank menu's "Oak - 250gp"), house stoves and firepits in
`Cooking.heatSource`, and Teleport to House taken off `DisabledSpells`.

**Tasks.** 581 renamed to "Use Your Portal Nexus to Teleport"; 649, 356, 358 Easy; 357, 359, 360
Medium; 570 Hard; 572 Master; 240 (99 Construction) and 241/1467/1490 (XP) Elite. The task enum
and struct changes need `packCache`.

**Simplified or left out (beyond the "Not in" list).**

- Nails: a few ticks of hammering whatever the nail count, not one nail per tick.
- Rooms can't be moved or turned once built (remove and build again).
- The house viewer (422) and Expel only print a message.
- The jewellery box and nexus use a chat menu of isle places, not the real teleport screens; the
  nexus has no rune configuration. Directed portals still show the real city portal locs.
- Glory: Edgeville = Soul Wars bank, Karamja = agility arena, Al Kharid = Kalphite Queen; Draynor
  has nowhere to go.
- The lectern makes only the tablets that work on the isle (teleports with an isle destination
  and house tablets).
- Lighting one lamp space lights both burners of the pair.
- "Purchase a house" completes on first entry.
- Doors open into the next zone (an open leaf swings over the room edge).

## My defaults (say if any is wrong)

- **Real rules:** each room's and piece's level, coin cost, materials and XP as in the real game
  (cache tables, tsps data, Wiki), with XP scaled by the league XP rate like every other skill.
  Real house limits: rooms allowed per Construction level, house size, three floors (basement,
  ground, upstairs), building mode, nails used one per tick with the best nails first.
- **Levels are the acting player's.** Building a room or a piece checks the level of whoever
  builds it, and the room cap uses that player's level (decision 10).
- **The house is saved with the team**, in its own file `.data/league/team-houses.json`, like
  `team-banks.json`. Every team starts with a house (the garden with the exit portal, decision
  9), so there is nothing to buy.
- **The estate agent only changes the house style.** No relocating (the isle has one house
  location) and no buying.
- **The League hall** is in the cache (`poh_leaguehall`) and tsps leaves it out. It is added as a
  29th room, XP and looks only.
- **Out:** servants, Mahogany Homes, house adverts and the board, tip jars, the games room's
  games, the menagerie's roaming pets, costume room storage, dungeon monsters and traps, the
  throne room's trapdoor and cages, house parties and kicking.

## Why this is feasible (checked 2026-12-06)

**The room templates are in our cache and readable.** The 28 room templates and their 1,144
build hotspots sit in map squares (29,89) and (29,90) for house styles 0-3, and (30,89) and
(30,90) for styles 4-7 (twisted, deathly and so on). The four squares are in `xteas.json`, so
they cannot cause the endless scene load described in `reference-missing-xtea-squares`. Square
(29,90) also holds the portal nexus, the achievement gallery and the League hall.

**tsps's template coordinates are off by a fixed amount.** tsps reads a newer cache, where the
templates moved. Every tsps `sourceChunkY` is **168 chunks (1,344 tiles) higher** than ours; X
is the same. All 28 rooms were checked by decoding the locs at the shifted zone (for example the
parlour at tsps chunk (232, 887) is our (232, 719) and holds `poh_parlour_*` locs). Each house
style is a source level (style mod 4) and, for styles 4-7, 8 chunks further east (tsps
`Instance.Construction.js`).

**The engine already does instanced, turned rooms.** A small region is 128x128 tiles (16x16
zones), enough for a 9x9 room house plus padding. `RegionStaticTemplate` sets any template zone
on any level with any rotation (CoX uses it for its turned rooms). `RegionRegistry.registerZone`
copies the template's collision, walls included, so the house collides correctly without the
hand-made wall collision tsps had to add. Locs inside a region can be added, changed and deleted
per instance.

**One limit:** a region's zones cannot be swapped while it is live. Adding, removing or turning
a room builds a new region and moves everyone inside into it. The real game does the same: the
house rebuilds behind the `poh_loading` screen.

**The client side exists.** Interfaces in the cache: `poh_add_room` (212), `poh_furniture_creation`
(458), `poh_viewer` (422), `poh_loading` (71), `poh_options` (370), `poh_jewellery_box` (590),
`poh_bookcase` (910) and the rest. Varbits `poh_building_mode`, `poh_house_style`,
`poh_viewer_*` and friends are in `varbit.sym`. DB tables 110 `furniture`, 111 `poh_room` and 112
`poh_hotspot` are present. NPCs `poh_estate_agent` (3097) and `poh_sawmill_opp` (3101) exist.
Items: `woodplank`, `plank_oak`, `plank_teak`, `plank_mahogany`, `nails_bronze`..`nails_rune`,
`poh_tablet_teleporttohouse`; the spell is `objs.spell_poh_teleport` (currently in
`DisabledSpells`).

## Scope

### Rooms

All 28 tsps rooms plus the League hall:

| Floor | Rooms |
| --- | --- |
| Ground (outdoors) | Garden, formal garden, superior garden, outdoor menagerie |
| Ground (indoors) | Parlour, kitchen, dining room, workshop, bedroom, skill hall (down/up), quest hall (down/up), games room, combat room, study, costume room, chapel, portal chamber, throne room, achievement gallery, portal nexus, indoor menagerie, League hall |
| Basement | Dungeon stairs, corridor, junction, oubliette, treasure room |

Rooms whose furniture has no behaviour (games room, combat room, menagerie, dungeon, throne room,
costume room) are still built and furnished for XP and looks.

### Furniture with real behaviour

| Room | Furniture | What it does on the isle |
| --- | --- | --- |
| Superior garden | Restoration, revitalisation, rejuvenation, fancy rejuvenation, ornate rejuvenation pools | Restore run energy, stats, prayer, hitpoints, as on the Wiki |
| Chapel | Altars (oak to gilded), incense burners | Bones on the altar for the Wiki's XP multipliers (lit burners raise it); goes through the prayer module's offering |
| Achievement gallery | Basic, fancy, ornate jewellery box | Teleport menu (interface 590) to the isle's jewellery destinations |
| Achievement gallery | Mounted amulet of glory | Glory teleports to the isle's destinations |
| Portal chamber | Teak, mahogany, marble portals + directing focus | Each portal set to an isle destination (from the teleport places already used by spells and relics) |
| Portal nexus | Marble, gilded, crystalline nexus | Teleport menu to isle destinations; configuration as in tsps but destinations limited to the isle |
| Kitchen | Larders, shelves, sink, stoves | Larders and shelves hand out the Wiki's ingredients; stoves cook as fires/ranges (cooking module); sink fills vessels |
| Workshop | Tool stores, workbench | Tools from the racks; workbench makes flatpacks |
| Study | Lecterns | Teleport tablet making (interface 403), house tablets included |
| Bedroom | (none) | |
| Garden | Exit portal | Leaves to the lobby portal |
| Every room | Staircases, ladders, doors | Move between floors; doors open and close |

Destinations for jewellery, glory, portals and the nexus reuse the isle's existing destination
lists (`IsleTeleportDestinations.kt` for spells, `TeleportRelicPlaces.kt` for relics). A
destination the isle does not have is hidden or struck out.

### Not in

Servants, Mahogany Homes, adverts, tip jars, games-room games, menagerie pets roaming, costume
storage, dungeon guards and traps, throne room traps, scrying pool, telescope, cape hanger and
trophy behaviour, spirit tree and fairy ring travel (the isle has neither network), plank sack,
moving house.

## Design

### Team house data

`TeamHouse` per team: style, and for each of the 9x9x3 grid slots the room id, rotation and the
built furniture per hotspot (piece key, and who built it, for logs only). Saved in
`.data/league/team-houses.json` with a rolling backup, as `TeamBankStore` does. Loaded when the
first teammate enters, released when the house region empties (`RegionRegistry.isEmpty`).

### Instances and building mode

The real game toggles building mode for the whole house and rebuilds it. With a team sharing one
house, two people may want different modes at once.

**Decided (8):** at most two live instances per team, a normal one and a building-mode one, both
drawn from the same `TeamHouse`. Each player is in whichever mode they chose (`poh_building_mode`
varbit, house options 370). A piece built or removed in the building copy changes the matching
loc in the normal copy at once. A room change rebuilds both copies behind the loading screen.
Players in the normal copy keep using the pool and altar while someone builds.

### Entering and leaving

- **Lobby portal** (temporary spot near the bank chest; the user moves it with the map editor
  wand): Home (normal mode), Build mode.
- **Teleport to House** spell, house tablets (made only at a lectern), Construction cape: into the
  team's house at the exit portal. The spell leaves `DisabledSpells`.
- **Exit portal** and logging out inside: back to the lobby portal. A player who logs in inside a
  house region that no longer exists is put at the lobby portal.

### Building furniture

As tsps's "Building furniture" section: Build on a hotspot opens `poh_furniture_creation` (458)
with the hotspot's pieces; hammer and saw needed; materials taken, animation and synth 938; with
nails one nail per tick; "Really remove it?" on Remove. Flatpacks install with a hammer.

### Adding and removing rooms

As tsps's "Adding a room" and "Removing a room": a door hotspot opens `poh_add_room` (212), the
preview with Rotate clockwise / anticlockwise / Build / Cancel, coins taken, rebuild behind the
loading screen. The house viewer (422) can add, move, turn and delete rooms. Stairs build the
room above or below. Every refusal message is the captured one.

### Sawmill operator and estate agent

- **Sawmill operator** (`poh_sawmill_opp`): Buy-plank menu, using a log on him, real prices
  (plank 100, oak 250, teak 500, mahogany 1,500 coins each). tsps `npcs/Sawmill.plugin.js` has the
  captured dialogue.
- **Estate agent** (`poh_estate_agent`): Redecorate only, with the real styles and their real
  levels and costs. A style change rebuilds the house.

### League tasks

Raging Echoes tasks that fit the isle (from `docs/raging_echoes_tasks.json`): Enter your house,
Turn any logs into a plank, Build a room, Build a mahogany portal, Build an oak larder, Build a
gilded altar, Use your portal nexus to teleport (destination changed to an isle one), Reach 99
Construction, 25M / 35M / 50M Construction XP, Build a demonic throne. "Purchase a house" becomes
automatic or is dropped (teams start with one). Tasks about moving house, Prifddinas or Kourend
planks, house keys and the plank sack are dropped. New tasks can be added once it is built.

## Build order

Each step ends with tests in the sandbox. Steps C0 and C2 need a real-client check before
going further, because they are where the client could refuse what we send.

| Step | What | Done when |
| --- | --- | --- |
| C0 | Import tsps room, hotspot and furniture data with the Y offset; `TeamHouse` store; house region builder (rooms, rotations, filler chunks, three floors); lobby portal in and exit portal out; a developer command that adds a room, to check walls before C2 | A team enters its garden-only house in the real client, a room added by the command shows with colliding walls, the exit portal works |
| C1 | Building mode, the furniture menu (458), materials, nails, tools, remove; the normal and building copies kept in step | Furniture built in building mode shows in both copies and survives a restart |
| C2 | Room menu (212), preview and rotate, add and remove, house viewer (422), stairs and floors, loading screen | Rooms added from a door and from the viewer, on all three floors, in the real client |
| C3 | Sawmill operator, estate agent styles, Teleport to House, house tablets, Construction cape teleport | Planks bought, style changed, teleports land in the house |
| C4 | Furniture behaviour from the table above | Each useful piece works, with tests |
| C5 | League hall room, league tasks, XP rate check, event-settings keys if any | Tasks fire in tests; numbers agreed |

## Open questions

None left: all six were answered on 2026-12-06 (decisions 8-13 above).

## Risks

- **Client screens** 212, 422 and 458 have never been shown by this server. tsps documents what
  live sends; any mismatch shows up at C1/C2.
- **Rebuilds move people.** Every room change rebuilds the house; a teammate in the middle of an
  action is moved too. tsps shows live does the same, but a busy team house rebuilds more often
  than a solo one.
- **Data shift:** the Y offset was checked for the 28 room templates. Hotspot positions inside a
  room are relative to the room, so they should not change, but C0 checks every hotspot's loc
  against our cache.
