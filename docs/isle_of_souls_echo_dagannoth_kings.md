# Dagannoth Kings (Echo)

Built 2026-11-28, the eighth echo boss (after Cerberus, Sol Heredit, the Thermonuclear smoke devil,
Hespori, the Corrupted Hunllef, the Kalphite Queen and the King Black Dragon). The Raging Echoes
version: the wiki's "Dagannoth Kings (Echo)" page as it stood at the league's end (revision
14841208, 22 January 2025, its infobox and "Mechanics"), "Amulet of the monarchs" (14841224),
"Emperor ring" (14841227) and "Fremennik echo orb" (14822879).

**Corrected from recordings 2026-11-30:** the fight's timings, prayer changes, poison and respawn
now follow the Raging Echoes recordings of it (public rsprox 89 and 86 and private captures, rev
227, 155 kills), as read and measured by tsps (the "Echo Dagannoth Kings" section of its
`docs/dagannoth-kings.md`, its "Recorded difference", and the `echo` block of
`server/plugins/bosses/data/dagannoth-kings.json`, pulled 2026-11-30). tsps builds the Leagues VI
Echo and follows the Leagues VI wiki where the leagues differ (its enraged poison); here the Leagues
V recordings win. "Recorded" below means those recordings. Where they say nothing, the wiki and the
user's calls still decide.

Scoped with the user (2026-11-28):
- **All three kings go for one player** (the 5-tick cycle the wiki fight is built round), the one
  who has done the most damage to them, or the nearest; they switch only when that player dies or
  leaves. Teammates can hit freely.
- **All three come back together** at full health, so a team can farm kills without leaving:
  50 ticks after the kill (recorded; it was the kings' 150 until 2026-11-30), scaled by the
  event's respawn speed.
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
  Recorded: **thirteen** of them round the edge of the room (the lair's own 25 spinolyp spots are
  not used), some under the water as `dagannoth_water_creature_echo_invis` (14141), which come up
  with `watersplash` the first time they spit (30% start under: tsps's share, live's not counted).
  14141 also holds the uniques' table; these never die, so it is never rolled for them.
- The poison is the cache's `echo_dagboss_poison_proj` (110 client cycles in the air, recorded),
  a `gargboss_debris_shadow_90_small` on each tile it will land on, `echo_dagboss_poison_splash`
  and its pool `echo_boss_dagboss_poison` ("Acid pool", walkable), lobbed with Vorkath's acid
  flight. Prime's magic is `echo_waterwave_travel`, with `echo_dagannoth_whirlpool` where it hits
  and `echo_failedspell_impact` where it misses; Supreme's spine is
  `echo_dagannoth_spine_spotanim_travel`, nothing where it hits and `failedspell_impact` where it
  misses (recorded). Both fly 10 to 46 + 5 a tile client cycles (from the king's south-west tile).
- A change of prayers sends `gargboss_healing_sphere_large` from one king to another and shakes
  the camera (2-5 on each of three axes, reset the tick after), as recorded.
- Not sent: the sounds the recordings play.

## The fight

Stats are the wiki's: 1,800 hitpoints each (the shared pool), combat 454 (Rex, Prime) and 681
(Supreme); Rex 400 Attack and Strength, 255 Defence and Ranged; Prime 255 Attack, Strength and
Defence, 400 Magic; Supreme 255 Attack, Defence and Magic, 128 Strength, 550 Ranged. Defences: Rex
255 melee and ranged, 10 magic; Prime 255 melee and magic, 10 ranged; Supreme 10 melee, 255 magic,
550 ranged. All immune to venom. Max hits are tsps's (the user's call, 2026-11-30): Supreme 26, the wiki Echo profile's;
Rex 26 and Prime 50, the normal kings' (the wiki gives only "48+" and "49+").

- **One pool**: every hit on any king comes off the 1,800 shared hitpoints, and every king's
  health bar follows it. When it is empty all three die.
- **One target**: all three go for the same player wherever they are in the lair (Rex walks over,
  Prime and Supreme shoot across it). The three do not block each other (`blockWalk = None`): the
  first test showed Rex stuck behind Supreme on his way to a player by the ladder.
- **The cycle** (5 ticks, recorded): Prime attacks on the first tick, 4 ticks after they appear,
  Supreme on the second, Rex on the third, then two quiet ticks. A king that cannot reach its
  target on its tick (Rex still walking) waits for its tick of the next cycle. When they first
  appear Rex **stands for 5 ticks** before walking up (recorded); when they come back after a
  kill he walks up at once. Prime and Supreme keep the normal kings' splash (Prime the 3x3 round
  its target, Supreme 3 tiles round it).
- **Prayer flicking** (recorded): the protection prayer that counts is the one up on each king's
  **attack tick**, not when the hit lands. A prayer up on Prime's tick blocks his shot even if it
  is dropped while the shot flies; one raised after his tick is too late. So magic, missiles and
  melee on three ticks in a row block all three. Their hits are sent typeless, so the landing's
  prayer is not read, and zeroed when the prayer was up on the attack tick (`DkAttacks.echoShot`).
  Prime's and Supreme's hits land on their flight's whole ticks: from the entry, Rex's splat shows
  first and Prime's and Supreme's land together the tick after.
- **Prayers**: Prime and Rex pray against every style (the triple head icon) and take nothing from
  melee, ranged or magic; Supreme does not pray.
- **The prayers move on** (recorded): once **250 has been dealt since the last change**, they move
  on at **Prime's next tick**; damage past the 250 does not count towards the next change. At most
  6 changes (live had 4-6 before the enrage). The king who was open prays again and sends a sphere
  to the next, who stops praying (Rex, then Prime, then Supreme, and round again); the camera
  shakes and the cave rumbles.
- **The volley** (recorded): the tick after a change, the spinolyps spit poison: one glob at the
  tile each player stands on, the rest at random tiles of the lair's main floor (x 2899-2929,
  z 4435-4463). The first volley of a fight has **12-28 globs**, later ones **4-26** (drawn
  evenly). A shadow marks each tile and the glob lands **4 ticks** after it is spat.
- **Enrage** at 350: all three stop praying (the open king sends spheres to the two who prayed,
  and the camera shakes). The spinolyps spit **the tick after**, then **every cycle on Supreme's
  tick** (recorded, the Leagues V answer; tsps follows the Leagues VI wiki's "every 4th tick after
  the melee hit" instead). Each enraged volley is the same 4-26 globs.
- **Poison**: a glob lands as a pool that stays until the pool of hitpoints runs out (the user's
  call; recorded: it clears on the killing tick). Whoever stands in one takes 6-7 a tick (lowered
  by the combat mastery's damage reduction) and is poisoned (starting at 2).
- **The kill**: each king drops its own table at the middle of its 3x3 to whoever did the most
  damage to it. The kill's uniques fall at the middle of the king that took the last of the pool.
  The next three appear **50 ticks** later (recorded; scaled by the event's respawn speed), with
  the pool full and the prayers reset.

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

- The wiki's strategy text says the poison does "5 damage per tick"; the mechanics text says 6-7,
  which is used. (The lob counts were the user's 10 and 15 until 2026-11-30, when the recorded
  ranges replaced them.)
- Prime's and Supreme's splash round the target (kept from the normal kings; the recordings are
  of one player).
- In a team, a glob at every player's tile (live aimed one at its one player).
- The change of prayers is counted from the damage as it lands (live counted it as each hit was
  rolled, so a change could come a little before the bar showed the 250).
- A hit or a miss's graphic is chosen as the hit lands, by whether it did damage before any prayer
  (live decided it as the king attacked, by the accuracy roll).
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
- [ ] The cycle: Prime, Supreme, Rex on three ticks in a row, then two quiet ticks; Rex stands
      still for a few ticks at first.
- [ ] Flicking: magic, missiles, melee on three ticks in a row takes no damage.
- [ ] The three health bars move together on any hit.
- [ ] A change of prayers: the sphere between kings, the camera shake, the message; a tick later
      the spinolyps (some coming up out of the water) spit, shadows show where the globs will
      land, and they land 4 ticks later; the acid pools' damage and poison.
- [ ] At 350: the shout, no icons, spheres; poison the tick after and then on Supreme's tick.
- [ ] The pools vanish with the killing blow.
- [ ] The kill: three drops (one per king that was hit), the uniques at the last king, kill count
      message; they come back together.
- [ ] Kill 50 gives both uniques; tasks 1790-1792 and 1796's progress.
