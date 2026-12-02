# Isle of Souls map editor

An in-game way to place, turn, move and remove locs (objects) without editing Kotlin and
restarting. Every change shows at once and is saved straight away to
`content/areas/misc/isle-of-souls/map-edits.json`, which is put back on the map each time the
server starts. The file lives in the repo, so the edits can be committed like code.

Code: `content/areas/misc/isle-of-souls/.../isleofsouls/editor/` (`MapEditor`, `MapEditorScript`,
`MapEdits`, `MapEditorConfigs`). Tests: `MapEditorTest` (integration).

## Getting started

1. Log in on an admin account and type `::editor`. It gives you the wand and prints the commands.
2. Use the wand on any loc to select it (the "Use" option, like using an item on a furnace). You
   walk up to it first, as with any item-on-loc use.
3. Click the wand's options, or type the commands below.

The wand is Surok's glowing wand from What Lies Below, renamed "Map editor wand". Its options
(Rotate, Move here, Delete, Undo) need `./gradlew packCache` to show in the client; until then the
commands do the same things, and "Use" works anyway.

## Wand options

| Option | What it does |
| --- | --- |
| Use on a loc | Selects it |
| Rotate | Turns the selection a quarter clockwise (west → north → east → south) |
| Move here | Moves the selection so its south-west tile is the tile you stand on |
| Delete | Removes the selection |
| Undo | Undoes your last change (up to 100) |

## Commands (admins only)

| Command | What it does |
| --- | --- |
| `::editor` | Gives you the wand and lists the commands |
| `::place name\|id [angle] [shape]` | Puts a new loc on your tile and selects it. Angle is 0-3 or west/north/east/south (default west). Shape defaults to the loc's own shape, or 10 (centrepiece) |
| `::sel` | Lists the locs on and next to your tile, numbered. Use this for walls, wall decor and nameless locs the client won't let you "Use" the wand on |
| `::sel n` | Selects number n from that list |
| `::rot [n]` | Turns the selection n quarter turns clockwise (default 1, -1 = anticlockwise) |
| `::move` | Moves the selection to your tile |
| `::nudge dx dz [dlevel]` | Moves the selection by tiles (east and north are positive) |
| `::shape n` | Changes the selection's shape (0 = wall, 4 = wall decor, 10 = centrepiece, 22 = ground decor) |
| `::clone` | Puts a copy of the selection on your tile and selects the copy |
| `::remove` | Removes the selection |
| `::undo` | Undoes your last change |
| `::edits` | Shows how many locs are placed and removed, and the file path |

## How edits are stored

The file holds two lists: `removed` (locs taken away from the map, or ones another script placed)
and `added` (locs the editor put down). Turning or moving a loc is one of each. Moving a loc back
to where it was cancels both, so the file only ever holds the difference from the normal map.
At startup the removed locs are taken away first, then the added ones are placed, on the first
game cycle, after every script's own startup placements (stalls, the arena hut, starter objects
and so on). So the editor can also move or delete things those scripts place.

A tile holds one loc per layer (wall, wall decor, centrepiece, ground decor). Placing or moving a
loc onto a tile whose layer is taken removes what was there, says so, and `::undo` brings it back.

Each entry has the loc's debug name beside its id, so the file can be read and edited by hand
while the server is off.

## Baked into the map files at `packCache`

A loc the server places is only sent to a player once they are about three zones (24-31 tiles)
away, so it pops into view as they walk up, while trees and other map locs are drawn across the
whole scene. To avoid that, `./gradlew packCache` writes the edits into the map files of both the
server's and the client's cache (`MapEditBake` in `api/cache-enricher`, called from
`CacheEnrichmentMaps.encodeClientMaps`):

- every `added` loc is written in, and every `removed` loc that is in the vanilla map files is
  taken out;
- left to the server: removals of locs a script places (they are not in the map files: the farm's
  patches, compost bin and fountain, the prayer altar), and placements of those same loc types,
  since those scripts track their locs at runtime.

The server still applies the file at startup and skips what the map already matches, so the file
works the same before and after a pack. Edits made in game show at once as before (spawned), and
are baked at the next `packCache`. Until then, deleting a baked placement, or undoing a baked
removal, lasts only until the server restarts; run `packCache` after such a change.

## Scripts that draw round other locs (the farm)

Some locs are drawn by a script round other locs, from positions written in Kotlin: the farm's
dirt, border stones and shadows round each patch. The editor tells such scripts about every change
through `MapEditListener` (`MapEditor.addListener`), including the saved edits it puts back at
startup.

The farm uses it (`farm/IsleFarmLayout`): when you move, turn, delete, copy or undo a farm piece
(any patch, the compost bin or the fountain), the farm works out where its pieces now stand and
redraws all the dirt and borders round them. The grass it had cleared on tiles the farm no longer
uses comes back, and grass under the new spot is cleared. If two patches end up only one tile
apart, you are told which tiles have no room for a border stone (patches need two tiles between
them). Dirt and border stones themselves are redrawn every time, so don't edit them with the wand.

The Hespori cave entrance is not part of this: `Dungeon.HESPORI_CAVE` reads its position and the
tile players come out on from `IsleFarm.HESPORI_ENTRANCE` / `HESPORI_ANGLE`, so moving the entrance
with the editor leaves players coming out at the old spot. Move it in `IsleFarm.kt` instead.

## Limits

- Only the main map: tiles in instances (raids, boss lairs, the Gauntlet) are refused.
- Until `packCache` bakes them (see above), placed locs are spawned by the server: the client
  does not draw those on a level above the player, and roofs placed that way never hide when you
  walk inside (see the arena hut notes). Roof hiding also needs the terrain's roof flag, which the
  bake does not set.
- Rotating a loc that is not square (for example 2x1) keeps its south-west tile, so it can look
  shifted: nudge it back.
- Undo lists are per player and only last until the server restarts; the saved file does not.
  An undo is refused if someone has edited the same loc since.
- If the map loc behind a `removed` entry is gone (baked, or the cache changed), the server keeps
  the entry and counts it in its startup log line.

## Engine change

`LocUAnyEvents.Op` and `onOpAnyLocU(obj)` (api/player, api/script): a handler for one item used on
any loc, checked before every other item-on-loc trigger. Before this the engine only had
item-on-loc handlers by loc type or content group, so one tool could not work on every loc.
