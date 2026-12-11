# Corporeal Beast

Built 2026-12-04. Sources: the OSRS Wiki ("Corporeal Beast", "Corporeal Beast/Strategies", "Dark energy core", the spirit shield and sigil pages) and tsps (`tsps/docs/corporeal-beast.md`, `tsps/server/plugins/bosses/corporealbeast/`), which has a live rsprox capture for ids and timings.

## Decisions (scoped with the user)

| Question | Choice |
| --- | --- |
| Lair | Team instance, like the KBD and the Kraken. |
| Entrance | The real cave (loc 678), placed in the Revenant Caves. |
| Fight | The full tsps fight, with the dark energy core. |
| Extras | League tasks 1004-1010, spirit shield making, the spectral passive, kill count and pet. |

Defaults the user accepted:

- Loot goes to the top damager.
- The respawn is 50 ticks, scaled by the event's respawn speed.
- The cave can't be entered while in combat.
- Not built: the ironman room, the private clan portal and Abbot Langley.

## Code

The fight is in `content/areas/misc/isle-of-souls/.../corp/`:

| File | What it does |
| --- | --- |
| `CorpConfigs.kt` | Refs and `CorpNpcEdits` (the NpcEditor). |
| `CorporealBeast.kt` | The arena, the cave spot and the instance. Also the run and the director (a `WaveDirector`): the 7-tick timer, the stomp, the heals, stat restore and the dark core. |
| `CorpAttacks.kt` | The four attacks, the Protect from Magic rule, the elysian proc, and the drain with the spectral passive. |
| `CorpScript.kt` | The cave, the exit, the passage and Peek, the room overlay, the timer, the deaths, and hit counting through `NpcHitEvents.Landing`. |
| `SpiritShieldsScript.kt` | Blessing a shield and attaching sigils on any anvil. |

The tasks are in `tasks/LeagueCorpTasks.kt` (the three equip tasks) and `LeagueKillTasks` (1004-1007, with the counters `isle_count_kill_corp_50/150/250`).

The tests are in `src/integration/.../corp/CorpRunTest.kt` (17, all passing against a packed sandbox cache). Test worlds load no map locs, so the passage test places the passage itself.

Changes outside the module:

- **`NpcAttacks.attack`:** has a new `presetDamage` parameter. A script that rolls accuracy itself can pass in the damage. The draining spell needs this because it drains on any hit that landed, a 0 included.
- **Isle module build:** now depends on `spell-attacks`. The dark core checks `NpcPoison.isPoisoned`, and only the Smoke spells poison npcs.
- **`BaseNpcs.corp_beast`:** its hash is updated, because `CorpNpcEdits` changes the type. The old hash fails every test and server start after packCache.
- **`underground.toml`:** the two real Corp spawns are removed (`npc 319` is in `tools/spawns/exclusions.txt`).
- **`isle.toml`:** the sigils are added as tertiary lines (spectral and arcane 3/4095, elysian 1/4095). The wiki import had lost them, and the 512ths already fill the main table.

## Map

**Lair:** the southern (normal) copy, on **level 2**.

- The instance copies the 5x4 zones x 2960-2999, z 4240-4271. Its map square, 46_66, has an xtea key.
- The lobby is the west end. The cave exit (679) is at 2963,4254, and players arrive at 2964,4254.
- The passage (677) is at x 2971-2973. Go-through moves you 2970 → 2974 a tick later, and back.
- The room is everything at x ≥ 2974. The Beast spawns with its south-west tile at 2993,4254, facing south.

**Entrance:** a copy of the real cave (5x5, block flags 27).

- South-west tile 3213,10091, at `LocAngle.East` (rot 2), so the mouth opens north.
- Its back is against the south wall of the big cavern west of Spindel's door.
- The front tile, 3215,10096, is also where you land when you leave.
- I picked the spot with a collision search: a free 5x5 against a wall, at least 16 tiles from the other boss entrances.
- You can move it with the map editor, or by editing `CorpCave`.

## The fight

**Attacks:** one every 4 ticks, from up to 15 tiles away. It only targets players in the room, and stays idle while the room is empty.

| Attack | When | Max hit | Ids and timing |
| --- | --- | --- | --- |
| Melee swipe | 40% when you're beside one of its sides (not a corner) | 33; Protect from Melee blocks it | anim 1683 |
| Magic | otherwise, a third each (20% each when in melee reach) | 65 | anim 1680, projectile 316 |
| Draining magic | | 55 | anim 1681, projectile 314 |
| Splitting magic | | 40 on the tile, 30 beside it; then 6 splits within 3 tiles, 30 / 20 | anim 1679, projectile 315, splash 1836 |

- **Projectiles:** they leave the Beast's middle tile at cycle 21 and take 10 cycles a tile. Heights are 190 → 124, or 190 → 0 for the split.
- **Draining magic:** any hit that landed, 0 included, drains Magic or Prayer by 1-2 and heals the Beast by half the damage. "Your Prayer/Magic has been slightly drained!"
- **Splits:** they leave from the landing tile (start 10, landing at 31 + 10 a tile). They hit anyone standing there, not only the target.
- **Protect from Magic:** takes only a third off any spell, the splits included. The spells are rolled as magic and hit as typeless.
- **Elysian proc:** the engine applies it only inside its npc max-hit formulas, and every Corp hit has a fixed max. So `CorpAttacks` applies it itself: a 70% chance to take a quarter off.
- **Spectral passive:** halves the Beast's prayer drain. An odd point is kept half the time.

**Every 7 ticks:**

- **Stomp:** anyone under the Beast takes 30-51 (anim 1686), whatever their prayer. "You get trampled under the Beast's massive legs."
- **Empty room:** it heals 75, then 85, 95 and so on. Everyone's damage count and its hero points are wiped.
- **Crowd:** with 8 or more players in the room, it heals 5 a player.

**Stat restore:** drained stats come back a level every 20 ticks. The engine's normal npc regen still runs as well.

**Damage reduction:** melee and ranged do half unless the hit is a stab with a corpbane weapon. This was already in the combat formulas.

**Overlay:** interface 13 opens on `overlay_hud` in the room and closes everywhere else. Varbit 999 shows the player's damage. It's capped at what the varbit can hold, and the client shows "Lots!" from 4,000.

**Dark energy core:**

- **Spawning:** 1/8 on a hit of 32 or more, or on each attack while the Beast is below 1,000 HP. The Beast's next attack then waits 4 ticks.
- **Jumping:** it jumps to the player furthest north (east breaks ties) when nobody is beside it, every other tick. In flight it waits out of sight a level up.
- **Leeching:** every 2 ticks it takes 5-13 from each player beside it and heals the Beast by as much.
- **Poison:** a poisoned core is stunned until it next hops, only once, and leeches every 10 ticks while stunned (an estimate).
- **Removal:** it goes when the Beast dies or the room empties.

## Guesses and estimates

- **Melee type:** crush, the `NpcAttack` default; the source doesn't say.
- **Crawl animation:** `human_crawling` going in and out of the cave. The capture used a games necklace.
- **Split hits:** queued a tick before they show, as the Echo Thermy's orbs are. So someone who steps off a tile on the very last tick is still hit.
- **Stunned core:** leeches every 10 ticks. The wiki only says "very slowly".
- **Spirit shield messages:** the sigil and level messages are tsps estimates.

## What you need to do

- **`./gradlew packCache`** for:
  - the NpcEditor changes (`CorpNpcEdits`)
  - the spawn removal
  - the hand-added symbols: varps 65076-65078 `isle_count_kill_corp_*` and timer 46 `corp_tick`
  - the task enum keys 664-670
- **Client check:**
  - the cave looks right and opens north
  - you arrive by the exit
  - the passage crossing and the overlay
  - the attack animations and projectiles: the plain attack's 1680/316 come from RuneLite, not the capture
  - the core's jump
  - the stomp animation
