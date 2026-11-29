# Thermonuclear smoke devil

Built 2026-11-26. The normal boss only. The Echo version was built 2026-11-27: see
`isle_of_souls_echo_thermy.md` (the boss now drops the Kandarin echo orb, 1 in 10 and always by the 10th kill, and the crevice asks
a player carrying it which to face).

Code: `content/areas/misc/isle-of-souls/.../smokedevil/` (`ThermyConfigs.kt`, `Thermy.kt`,
`ThermyScript.kt`) and `tasks/LeagueThermyTasks.kt`. The shared mask check is `SmokeMasks` in
`dungeons/DungeonSmokeScript.kt`. The "magical ranged" accuracy is a new `NpcAttack.magicalRanged` flag
in `api/combat/combat-scripts`. Integration tests: `ThermyRunTest`.

Scope decided with the user on 2026-11-26: a team instance, 93 Slayer with no task, the wiki fight plus
harsher smoke, a Peek option, task 723 plus three kill-count tasks that mirror Cerberus', and the event
wiki page.

## How a team gets in

- The way in is the real map's crevice `slayer_cave_smokedevil_boss_entrance` at **(2378, 9452)** in the
  Smoke Devil Dungeon, north-west of the arrival. "Use" needs **93 Slayer, real level** (the wiki says
  boosts do not count), and no Slayer task. "Peek" tells how many of your team are in your lair.
- Every team gets a lair of its own (a `TeamInstance`, like the King Black Dragon and Cerberus). The lair
  is the real map copied from zone block 293/1179 (5x4 zones, x 2344-2383, z 9432-9463, all levels). The
  floor is x 2351-2376, z 9439-9459. Players arrive on (2376, 9452). The lair's own crevice
  `slayer_cave_smokedevil_boss_exit` at (2377, 9452) takes them back out to (2379, 9452), the dungeon's
  side of the wall.
- The real room's five world spawns (the boss and four smoke devils) were removed from
  `underground.toml`, and `tools/spawns/exclusions.txt` now has `rect 2351 9439 2376 9459 0` so a
  re-run of `convert.py` keeps them out.
- Anyone entering without a mask is warned.

## The fight

- The boss stands at the map's spawn tile (2360, 9452; 4x4) and is **not aggressive**. It waits until
  someone attacks it, then fights the nearest player in the lair until it dies.
- **Attack:** one "magical ranged" attack every **2 ticks** from up to **8 tiles** away. It rolls its
  Ranged level (310, +0 bonus) against the player's Magic defence, hits up to **8**, and is **typeless**,
  so protection prayers do nothing. The projectile is the cache's smoke devil smoke (a guess).
- It **walks through players and monsters** (`MoveRestrict.PassThru`), so players can't safespot it
  behind each other. Cannons are off (`cannon_immunity`), though the isle has no cannon anyway.
- **Stats** come from the cache (combat 301; HP 240, Attack 230, Strength 220, Defence 360, Ranged 310,
  Magic 1; stab 11, slash 4, crush 9, magic +800). `npcs.toml` adds the wiki's ranged defences (+900
  each), poison and venom immunity, the 20% air weakness and 240 Slayer XP.
- **Respawn:** 15 ticks after death (the wiki's figure, scaled by the event's respawn speed). Drops fall
  at the middle of its 4x4, for the player who did the most damage.
- **Smoke devils:** the lair has the real room's four (2351,9448 / 2354,9455 / 2358,9445 / 2367,9455).
  Each comes back after the smoke devil's own respawn time, and they all go when the lair closes.

## The lair's smoke

The wiki says the lair is smokier than the dungeon and drains stats without a mask, but gives no
numbers. Every **4 ticks**, a player with nothing over their face coughs and:

- takes **3** typeless damage, but never their last hitpoint (at 1 HP they only wheeze, as in the
  dungeon), and
- loses **1** level of Attack, Strength, Defence, Ranged, Magic and Agility, down to half their base
  level, never below 1.

A face mask, a **gas mask** (newly added here, for the dungeon too) or any slayer helmet keeps the smoke
out. The rest of the dungeon still does 1 damage every 4 ticks (`DungeonSmokeScript`).

## Tasks

| Id | Tier | Task | How |
|----|------|------|-----|
| 719 | Medium | Defeat the Thermonuclear Smoke Devil | Already there (`LeagueKillTasks`) |
| 1873 | Hard | Defeat the Thermonuclear Smoke Devil 50 times | Isle's own, struct 6273, counter varp 65158 |
| 1874 | Hard | Defeat the Thermonuclear Smoke Devil 150 times | Isle's own, struct 6274, counter varp 65157 |
| 1875 | Elite | Defeat the Thermonuclear Smoke Devil 300 times | Isle's own, struct 6275, counter varp 65156 |
| 723 | Elite | Equip an Occult Necklace | Raging Echoes struct 2231; necklace or its ornament version |

The three counts copy Cerberus' tiers and wording. They are in the client's task list as enum keys
586-589 (after Cerberus' 579-585) and form a series in `LeagueTaskSeries`, so only the lowest unfinished
count shows progress. Cerberus' 50/150/300 series was missing from that list and was added at the same
time. The kill counts are shared by the team, like every task.

## Guesses (the wiki says nothing)

- The smoke's numbers: 3 damage and a 1-level drain every 4 ticks, floored at half the base level.
- The projectile (`smoke_devil_smoke_proj`) and the crevice animation (`human_crawling`, 2 ticks).
- Entering asks for the real Slayer level instead of blocking damage in the lair. The engine's usual
  Slayer gate (current level 93, from the smoke devil task row) still applies to the boss and the devils.

## Needs

- `./gradlew packCache` for: `npcs.toml` (the boss's added stats), `ThermyNpcEdits` (not aggressive,
  pass-through, range 8, leash, hero slots), the timer `thermy_tick` (timer.sym 39), the three task
  structs (struct.sym 6273-6275), the counter varps (varp.sym 65158-65156) and the task enum keys
  586-589.
- A server restart.
- A client check: see below.

## Client checklist

- The crevice at (2378, 9452) shows "Use" and "Peek". Use refuses below 93 Slayer and takes you into the
  lair; the inner crevice takes you back.
- The boss and its four smoke devils are there. The boss stays put until hit.
- The smoke projectile looks right and lands; hits are never above 8 and go through prayers.
- It walks through you instead of getting stuck behind players.
- Without a face mask you cough, lose HP and stats, and never die of the smoke.
- A kill drops loot at its middle, counts the tasks and the collection log, and a new one is back about
  9 seconds later.
- The three kill-count tasks and "Equip an Occult Necklace" show in the Leagues task list.

## Not built

- The Echo Thermonuclear smoke devil (devil's element), saved for the shared echo work.
- Brimstone keys (Konar only) and the Western Provinces diary exception: the isle has neither.
