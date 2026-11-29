# Dagannoth Kings (Echo)

Built 2026-11-28, the eighth echo boss (after Cerberus, Sol Heredit, the Thermonuclear smoke devil,
Hespori, the Corrupted Hunllef, the Kalphite Queen and the King Black Dragon). The Raging Echoes
version: the wiki's "Dagannoth Kings (Echo)" page as it stood at the league's end (revision
14841208, 22 January 2025, its infobox and "Mechanics"), "Amulet of the monarchs" (14841224),
"Emperor ring" (14841227) and "Fremennik echo orb" (14822879).

Scoped with the user (2026-11-28):
- **All three kings go for one player** (the 5-tick cycle the wiki fight is built round), the one
  who has done the most damage to them, or the nearest; they switch only when that player dies or
  leaves. Teammates can hit freely.
- **All three come back together** after the kings' respawn, at full health, so a team can farm
  kills without leaving.
- **Loot per king plus one unique roll**: each king drops its normal table to whoever did the most
  damage to it (a king nobody hit drops nothing, the wiki's rule), and the kill's one roll for the
  uniques, the 50th-kill promise, the kill count and the echo tasks go to whoever did the most damage
  to the three.

Code: `content/areas/misc/isle-of-souls/.../dagannothkings/` (`EchoDagannothKings.kt` with
`EchoDkRewards`, `EchoDkConfigs.kt`, hooks in `DagannothKings.kt` (now `open`, the run has an `echo`
fight and `echoSpinolyps`), `DkScript.kt` and `DkAttacks.echoKing`), `tasks/EchoPromises.kt`
(`DAGANNOTH_KINGS`, and `countKill` is now public), `tasks/LeagueEchoTasks.kt` (bit 7). Tests:
`EchoDagannothKingsTest`, and a drop-data check in the drop-tables module's `OsrsDropDataTest`.

## The way in

- Each of the three kings drops the **Fremennik echo orb** (`kingly_echoing_orb`, 1 in 10 and
  always by a player's 10th kill of that king if they have none: the event's rate, 2026-11-29; the
  cache's and the Raging Echoes wiki's are 1 in 30; not boosted). Only the normal types have it, so the Echo kings (which inherit their tables) do not.
- A player carrying it who climbs down the Kings' ladder on the isle ("Standard" or "Slayer") is
  asked "What will you face?": the Dagannoth Kings, or the Dagannoth Kings (Echo). The orb is not
  used up.
- The Echo kings have a **lair of their own** per team (`dagannoth_kings_echo`), the same copy of
  the real lair. One timer runs both lairs; the ladder up and logging out go to the right one;
  "Peek" counts the team in both.

## Their look

- Made from the cache's unused Clan Cup copies of the kings (`clancup_dagcave_melee_boss` 6498,
  `_magic_boss` 6497, `_ranged_boss` 6496: the same models, anims, stats and Dagannoth Slayer task
  as the kings), renamed "Dagannoth Rex (Echo)", "Dagannoth Prime (Echo)" and "Dagannoth Supreme
  (Echo)", and given each Echo's own model, which the cache still has though no npc uses it:
  **Rex 55515** (the same face count as Rex's 9941), **Prime 55512** (Prime's body with its fins),
  **Supreme 55514** (exactly Supreme's 9941 + 9943). The guide had 55514 down as a Prime model; a
  render showed it is Supreme. All three are slate navy with cyan and magenta feet.
- The Clan Cup Rex and Prime keep the cache's four recolour pairs each, but none of the source
  colours is on the Echo models, so they change nothing (checked).
- The lair's spinolyps are the cache's `dagannoth_water_creature_echo` (14140): no "Attack" option.
  The poison is the cache's `echo_dagboss_poison_proj` / `_splash` and its pool
  `echo_boss_dagboss_poison` ("Acid pool", walkable), lobbed with Vorkath's acid flight. Prime's
  magic is `echo_waterwave_travel`, Supreme's spine `echo_dagannoth_spine_spotanim_travel`.

## The fight

Stats are the wiki's: 1,800 hitpoints each (the shared pool), combat 454 (Rex, Prime) and 681
(Supreme); Rex 400 Attack and Strength, 255 Defence and Ranged; Prime 255 Attack, Strength and
Defence, 400 Magic; Supreme 255 Attack, Defence and Magic, 128 Strength, 550 Ranged. Defences: Rex
255 melee and ranged, 10 magic; Prime 255 melee and magic, 10 ranged; Supreme 10 melee, 255 magic,
550 ranged. All immune to venom. Max hits are the normal kings' times 1.5 (the user's call,
2026-11-28): Rex 39, Prime 75, Supreme 45.

- **One pool**: every hit on any king comes off the 1,800 shared hitpoints, and every king's
  health bar follows it. When it is empty all three die.
- **One target**: all three go for the same player wherever they are in the lair (Rex walks over,
  Prime and Supreme shoot across it). The three do not block each other (`blockWalk = None`): the
  first test showed Rex stuck behind Supreme on his way to a player by the ladder.
- **The cycle** (5 ticks): Prime attacks on the first tick, Supreme on the second, Rex on the
  third, then two quiet ticks, so a player can pray against all three. A king that cannot reach
  its target on its tick (Rex still walking) waits for its tick of the next cycle. Prime and
  Supreme keep the normal kings' splash (Prime the 3x3 round its target, Supreme 3 tiles round it).
- **Prayers**: Prime and Rex pray against every style (the triple head icon) and take nothing from
  melee, ranged or magic; Supreme does not pray.
- **The rumble**: every 250 damage (at 1,550, 1,300, 1,050, 800 and 550) the cave rumbles. The
  spinolyps throw **10 lobs** of poison: one always at the tile each player stands on, the rest at
  different random tiles of the lair's main floor (x 2899-2929, z 4435-4463). Every lob lands the
  tick after it is thrown. The kings swap prayers: the next one stops praying (Rex, then Prime, then Supreme, and
  round again) and the one that was not praying starts.
- **Enrage** at 350: all three stop praying, and the cycle's two quiet ticks become the poison: Prime,
  Supreme, Rex, the spinolyps throw **15 lobs** (one at each player, the rest random), the poison
  lands, and again (the user's description, 2026-11-28).
- **Poison**: a lob lands as a pool that **stays until the three die** (the user's call). Whoever
  stands in one takes 6-7 a tick (lowered by the combat mastery's damage reduction) and is poisoned
  (starting at 2). Every volley puts one pool under each player.
- **The kill**: each king drops its own table at the middle of its 3x3 to whoever did the most
  damage to it. The kill's uniques fall at the middle of the king that took the last of the pool.
  The next three appear 150 ticks later (scaled by the event's respawn speed), with the pool full and
  the prayers reset.

## Drops and tasks

- Each Echo king's table inherits its normal king's (`isle.toml`: "Echo Dagannoth Rex/Prime/
  Supreme"), boosted rings included.
- osrs.toml's "Echo Dagannoth Kings" (the amulet of the monarchs and the emperor ring at 1 in 25
  each) is held by the Echo lair's unused suspicious water (`dagannoth_water_creature_echo_invis`,
  as the Scurrius non-MVP table is held by an unused npc) and rolled once a kill by `EchoDkRewards`.
- **The 50th kill** gives each unique the player has not had (`EchoPromises.DAGANNOTH_KINGS`,
  varps `isle_echo_dk_kills` 65114, `isle_echo_dk_amulet` 65113, `isle_echo_dk_ring` 65112). The
  kill count is told as "Your Dagannoth Kings (Echo) kill count is: N."
- `EchoBosses` bit 7 (no npc type: the lair publishes `EchoBossKilled` once a kill): it counts for
  "Kill 1/2/3 unique Echo Bosses", "Kill 25/75 Echo Bosses" and the mastery tasks. By name the Echo
  kings count for none of the normal kings' kill tasks, kill counts or collection log; they do count
  on a Dagannoth Slayer task (the Clan Cup types carry it). Raging Echoes had no task of its own for
  them.

## The uniques

Both are plain stat items (no passive), and the cache already has their stats: the **amulet of the
monarchs** (+30 every attack and defence, +15 strength and ranged strength, +10% magic damage, +10
prayer) and the **emperor ring** (+30 every attack and defence, +15 strength and ranged strength,
+5% magic damage, +10 prayer). No code was needed.

## Guesses (the wiki is silent)

- The first cycle starts 4 ticks after they appear.
- The wiki's strategy text says the poison does "5 damage per tick"; the mechanics text says 6-7,
  which is used. (The lob counts, 10 and 15, are the user's.)
- Prime's and Supreme's splash round the target (kept from the normal kings).
- Slayer XP, the 30% bonus XP and the earth weakness are the normal kings' (the wiki's 2,475 Slayer
  XP for Prime alone was left out).
- The target in a team: the top damage so far, else the nearest to Prime.
- The lines ("Enough!") and messages are made up.

## Needs `packCache`

- `EchoDkNpcEdits` (names, models, levels, stats, leash, no walk blocking on the three Clan Cup
  kings; the spinolyps' mode),
  `npcs.toml` for them.
- Varps 65112-65114 (`varp.sym`).

## Client checklist

- [ ] With the orb the ladder asks; the three stand in their own models, moving without twisting.
- [ ] Prime and Rex show the triple prayer icon, Supreme none; after a rumble the icons move.
- [ ] The cycle: Prime, Supreme, Rex on three ticks in a row, then two quiet ticks.
- [ ] The three health bars move together on any hit.
- [ ] The rumble message, the lobs from the spinolyps, the acid pools and their damage and poison.
- [ ] At 350: the shout, no icons; poison thrown on the cycle's 4th tick lands on its 5th.
- [ ] The pools stay until the kill and vanish with it.
- [ ] The kill: three drops (one per king that was hit), the uniques at the last king, kill count
      message; they come back together.
- [ ] Kill 50 gives both uniques; tasks 1790-1792 and 1796's progress.
