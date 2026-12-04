# Barrows on the Isle of Souls

Built 2026-12-03. Code: `content/areas/misc/isle-of-souls/.../isleofsouls/barrows/`.

## How you get there
- The **Swamp Boaty** (loc `route_rowboat_mortton`, "Board"/"Quick-board") and **Cyreg Paddlehorn** stand on
  the isle's shore at 2335,2890 / 2334,2891. Both take you straight (no delay) to 3565,3307, inside the
  hill's north gate; a second Cyreg stands at 3565,3308: "Take me back to the isle" or "Repair my Barrows
  equipment". A spade lies at 3568,3306 and comes back after it is taken.
- The **Barrows Teleport** spell lands on the same tile (3565,3307).
- The hill is ringed by its own dry stone wall. The gap between the north gate's pillars (3564/3566,3311)
  is closed with three more pieces of that wall (`barrows_drystonewall+grass`, south edge of
  3564-3566,3312), so the only ways off are Cyreg and teleports. Teleporting out is free; dying or
  teleporting just leaves (the brothers and creatures are removed, a looted run resets).

## The run (per player, kept in varps, survives logout)
- `isle_barrows_killed` (bit per brother), `_tunnel` (the tunnel brother + 1), `_points` (crypt monster
  levels, capped at 1000), `_layout` (seed << 4 | start room), `_flags` (1 puzzle solved, 2 looted,
  4 chest open), `_wear_0..7` (gear wear).
- Reward potential = min(points, 1000) + 2 per brother killed (max 1012). The overlay (interface 24)
  shows the brothers and the potential through the cache's own varbits.
- Dig with a spade on a mound (tsps's mound rectangles) to enter his crypt: the dig shows for 2 ticks,
  then you land on tsps's crypt tile. Digging after a looted chest starts a new run.
- Searching a sarcophagus (no delay), as tsps: the **tunnel brother's** only offers the hidden tunnel
  ("You've found a hidden tunnel, do you want to enter?" / "Yeah I'm fearless!"); he never rises there, he
  rises at the chest. Any other wakes its brother on tsps's spawn tile ("You dare disturb my rest!") unless
  he is dead or a brother is already up ("The sarcophagus appears to be empty."). The stairs lead up to
  the mound's centre tile.
- A brother's first attack is 3 ticks after he rises. He gives up once you are more than 8 tiles from
  where he rose ("We'll finish this later..." in a crypt), and when you enter the tunnels while he is up.
- A risen brother has the yellow hint arrow above him (new `HintArrows.npc`), reset when he dies or goes.
  Summoned monsters never respawn (`npcRepo.add(.., Int.MAX_VALUE)` marks an npc to respawn, which brought
  the chest's brother back after his kill until 2026-12-04).

## Tunnels
- 16 corridors a-p between 9 rooms (3x3). As tsps: a random tree of corridors joins all eight outer rooms,
  and one of the four doors into the middle room is the way in, held by the puzzle (`BarrowsLayout`). The
  doors' varbits are the cache's `barrows_door_a..p`. The tunnel lets you out south of the corner room's
  ladder (3534/3568, 9711/9677).
- Opening an unlocked door walks you one step across the edge the leaf is on (diagonally if you stood by
  the other leaf). The doors are shared map multilocs, so they are never removed: the step is a one-tile
  `teleport` at walk speed (the client draws it as a walk step), on the click's own tick and past the
  wall, so no later click can stop it (2026-12-04; a queued walk waited a tick and a click cancelled it), and
  for 2 ticks you alone see each leaf swapped for an invisible wall with its open leaf beyond it (tsps;
  private loc zone updates, `WorldRepository.locAddFor/locDelFor`). Every crossing raises something beside the tile
  you step to, rolled out of 128 as tsps: a brother 12 (not killed, none up), skeleton to 64, bloodworm to
  96, crypt rat after; at most 11 of yours in a room. After looting only brothers come.
- The puzzle door opens the real pattern puzzle (interface 25, `barrows_puzzle`) as a modal on
  `toplevel_osrs_stretch:viewport_tracker_back` (tsps): one of four patterns, its shapes and its three
  answers set with `ifSetModel` (cache models 6713-6736, tsps), the answers shuffled. A right answer only
  unlocks the door ("You hear the doors' locking mechanism grind open."); the next click crosses. A wrong
  one reshuffles the doors ("Wrong! The passages shift around you."). Moving away first voids the answer.
- Four exit ladders (one shared varbit, so all four show) climb to the tunnel brother's **crypt** (tsps);
  after looting that also ends the run.
- The chest (middle room): "Open" lifts the lid and, if the tunnel brother is not dead and none is up,
  raises him beside it ("You dare steal from us!"). "Search" gives the rewards: rolls = 1 + brothers
  killed; a roll's Barrows item (1 in 450 - 58 per brother, divided by the league drop-rate relic multiplier) is one of the **killed** brothers' pieces not yet
  won this chest; otherwise the main table, where the zero based roll sets the amount (coins roll*2+0..16,
  mind roll*2/3, chaos roll*2/9, death roll/9, blood roll/20, bolt racks roll/25: tsps). Each roll may add
  an elite clue box (1/200, at most one). "Your Barrows chest count is: N." Then the reward screen
  (interface 155, `barrows_reward`) opens as a main modal showing the loot through `trail_rewardinv` and
  cs2 1065 `barrows_reward_init` (which redraws when the inv arrives); the items are examinable and any
  click on the steelborder frame's children closes it. The loot is in the inventory either way.
- Prayer drains every 30 ticks in the crypts and tunnels (8 + brothers killed), counted per player and
  restarted on each way down, with "Your prayers have been drained!". After looting the tunnels collapse:
  1-4 damage every 10 ticks.

## Brothers
Attack and block anims from tsps's captures (cache had none): Ahrim `human_castwave_staff` /
`barrows_quarterstaff_defend`, Dharok `barrow_dharok_crush`, Guthan `barrows_war_spear_stab` /
`human_spear_block`, Karil `barrows_repeating_crossbow_fire`, Torag `barrow_torag_crush`, Verac
`barrow_guthan_crush` / `barrow_guthan_defend` (others block with `human_unarmedblock`). The attacks set the
anim themselves; the params (defend anims) need packCache. Ahrim and Karil retaliate from range
(`combatDefaultRetaliateAp`) instead of walking up. Max hits from tsps's monster data: Ahrim 20, Dharok 29
(up to double as his hitpoints fall), Guthan 24, Karil 20, Torag 23, Verac 23.
Ahrim (Fire Wave look, 25% strength drain 5), Guthan (25% heal by damage), Karil (25% agility drain 20%),
Torag (25% run energy -20%), Verac (25% typeless, always-hit).

## Engine fix: Barrows tunnels had no collision
`GameMapDecoder` moved a tile (and its locs) down a level whenever the tile's **own** flags had
LINK_BELOW. The Barrows map (square 55,151) sets that flag on every level 0 tile, so the whole tunnel
level went to "level -1" (which wraps to level 3, over the crypts) and its doors, ladders and chest were
dropped: entering the tunnel said "Invalid teleport!". It now follows the client: only the level 1 tile's
bridge flag moves a spot down. 62 map squares have level 0 tiles flagged this way.

## Gear
All 24 pieces with their 100/75/50/25/broken states. Wear is per piece per player (10 bits). Degrading is
**off** (`BarrowsGear.degrading`); `::barrowsdegrade on|off` toggles it. Repair at the hill's Cyreg costs
the piece's rate (head 60, weapon 100, body 90, legs 80) per point of wear (max 1000 = full price).

## Tasks (only ones in the real league list)
929 Equip a Barrows piece, 930 full set (`LeagueGearTasks`), 932 Loot a Barrows Chest. Struct ids 2438,
2439, 2441 are at positions 653-655 of `IsleOfSoulsTaskEnums`.

## Not done / guesses
- The puzzle's slot, its model ids and the reward frame's close child are from tsps, not checked on a
  real client.
- The overlay target component (`toplevel_target_overlay_atmosphere`) is unverified on a real client.
- Dharok scaling and creature stats are approximations. All four exit ladders show (tsps shows only the
  corner you came in at); the brothers get no hint arrow (no npc hint arrow API).
- Brothers' "faces" and the Ghommal's-hilt exceptions are skipped.
- Wiki kc varp `clog_kc_barrows_chests_opened` is bumped on each looting.

## Needs
`./gradlew packCache` (13 new varps, 1 timer; their ids are in `.data/symbols`; the brothers' anim params).
A server restart for the map decoder fix. The tunnel world spawns
were removed (`tools/spawns/exclusions.txt`, rect round the crypt).
