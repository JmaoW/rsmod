# Grotesque Guardians and their Echo

Built 2026-11-28: the Slayer Tower (reached through Raulyn), the normal Grotesque Guardians and the
Grotesque Guardians (Echo), the ninth and last echo boss. Sources: the OSRS Wiki as it stood when
Raging Echoes ended (before 1 February 2025): "Grotesque Guardians", "Grotesque Guardians/
Strategies" (10 January 2025), "Dusk", "Dawn", "Brittle key", "Granite hammer", "Guardian boots",
"Gloves of the damned" (22 January 2025), "Slayer Tower", "Raulyn", and the echo page "Grotesque
Guardians (Echo)" (revision 14841214).

Scoped with the user:
- **Way in**: Raulyn in the Slayer Tower Basement teleports players inside the tower's front doors.
  The tower is not part of the isle: the doors never open.
- **The full tower**: staircases, doors, spiked chains, all its monsters.
- **Raging Echoes rules**: a brittle key (gargoyles, on or off task) unlocks the roof for good; 75
  Slayer each time; no Slayer task.
- **A team roof**, like Cerberus, the King Black Dragon and Vorkath.
- **All extras**: the uniques working, league tasks, the bell with a cutscene and Quick-start, and
  the gloves of the damned's passive where the set effects exist.

Code: `content/areas/misc/isle-of-souls/.../grotesque/` (`GuardianConfigs.kt`, `SlayerTower.kt`,
`GrotesqueGuardians.kt`, `GuardianScript.kt`, `GuardianItemsScript.kt`,
`EchoGrotesqueGuardians.kt`), the tower's stairs and chains in `dungeons/Dungeon.kt` (`links`) and
`DungeonLocs.kt`, `tasks/LeagueGuardianTasks.kt`, `tasks/EchoPromises.kt` (`GROTESQUE_GUARDIANS`),
`tasks/LeagueEchoTasks.kt` (bit 8), the kill tasks in `LeagueKillTasks`, `LeagueTaskList` and
`IsleOfSoulsTaskEnums` (keys 649-652); the slayer module's `SlayerFinishing` (the Guardians' rule,
the granite hammer, an `exempt` hook); combat formulas (`BaseObjs.gloves_of_the_damned`,
`DharoksDamned`, Torag's defence and Ahrim's chance). Drops in `isle.toml`. Tests:
`GrotesqueGuardiansTest` (17).

## The Slayer Tower

- **Raulyn** (`slayer_tower_dungeon_ghost`, already spawned at 3424,9953 on level 3 of the
  basement) has a short talk of our own: "Can you take me up into the tower?" then "Take me up."
  telejumps the player to 3428,3537 on the ground floor, just inside the front doors.
- **The front doors** (`slayertower_door` and its mirror, 3428-3429,3535) refuse: "The doors are
  sealed shut. The ladder down to the basement is the way back."
- **The way back**: the tower's own ladder down (3417,3535) already enters the isle's Slayer Tower
  Basement dungeon (`DungeonScript` handles every `slayer_tower_dungeon_laddertop`). The basement's
  ladder up returns to the isle. So the loop is basement, Raulyn, tower, ladder, basement, isle.
- **Stairs and chains** are `Dungeon.links`: ground to first floor (3434,3537 to 3433,3537 on level
  1 and back), first to top floor (3413,3540 to 3417,3540 on level 2; the top 3415,3540 back to
  3417,3540 on level 1); the spiked chains 3422,3550 (61 Agility) and 3447,3576 (71), each landing
  one tile east of the chain on the other floor. The landing tiles were picked from the cache's
  collision (a scratchpad map), not tested in the real map.
- **The small doors** inside were already wired (`DungeonDoors`).
- **The shortcuts outside** (the ivy, 81 Agility, and the east broken window, 18) start outside the
  tower, which players never reach. The windows that lead outside ("Climb-down" on the top floor,
  "Climb-through" on the ground floor) refuse.
- **The magical chest** beside the roof entrance says it is empty (the isle loses nothing on death).
- **Monsters**: the 117 spawns of the world spawn list in square 53_55 were already there.

## The roof entrance and the key

- The roof entrance (`slayer_roof_entrance`, 3426,3542 on the top floor) is a multiloc on the
  cache's `gargboss_unlocked_roof` varbit: locked ("Unlock") or unlocked ("Go-through"). Handlers sit
  on both children.
- **The brittle key** (`slayer_roof_key`): "Unlock" or the key used on the locked entrance takes the
  key and sets the varbit for good. Any monster named Gargoyle drops it 1 in 150 (wiki) to a hero
  who has not unlocked the roof and has none in their pack (`GuardianItemsScript`, through
  `NpcDropEvents.Modify.guaranteed`, not boosted). OSRS also asks for a gargoyle task and checks
  the bank; the isle does neither (the bank is the shared team bank).
- **Go-through**: 75 Slayer (boosts count, `stat`), no task. Carrying the Morytania echo orb asks
  "The echo orb hums. What will you face?": the Guardians, or their Echo. The orb is never used up.
  Players arrive at 1696,4567, just in from the Roof Exit; the Roof Exit ("Escape", "Quick-escape")
  returns them to 3427,3541 on the top floor.

## The roof (both kinds)

- The real roof map (square 26_71): the instance copies the 4x4 zones x 1680-1711, z 4560-4591 on
  all levels. The floor is x 1689-1704, z 4567-4582, with the bell's alcove north and the exit's
  south. Each team gets its own roof (`grotesque_guardians`), and another for the Echo
  (`grotesque_guardians_echo`). One timer (`gargboss_tick`) runs both.
- **The Cloister Bell** is the cache's multiloc on `total_gargboss_kills`: "Ring" below 5 kills,
  "Ring" and "Quick-start" from 5. Every player on the roof when Dusk dies gets +1 (the varp is the
  cache's own, saved). Ringing during a fight: "Concentrate on your fight!".
- **The cutscene** (6 ticks, ours): the statues on the plinths are hidden (the cache's
  `gargboss_dusk/dawn_statue_hidden` varbits) and the two waking types (`gargboss_*_spawn`) play
  their wake animations; each player's camera looks at the roof from the south and their clicks are
  held. Quick-start skips it. The statues come back after a kill and on leaving.

## The fight (normal)

The types are the cache's, one per phase (`gargboss_dusk_phase1_defensive`, `..._phase2_attacking`,
`..._phase3_defensive`, `..._phase4`; `gargboss_dawn_phase1`, `..._phase3`,
`..._phase1_transition`), with the cache's stats: 450 hitpoints each; Dusk's last form 300/250/150
and size 6. Phase changes are transmogs, except Dawn's return (a new npc with her hitpoints) and
Dusk's last form (a new 6x6 npc with his). `GuardianNpcEdits` gives them no default mode, a roof
leash and 16 hero slots. The engine never aims them: `GrotesqueGuardians.onWaveTick` moves (walks
them to a tile beside their target) and attacks for them.

- **Phase 1**: Dusk is behind his wing (no damage at all; he swipes for up to 15 at whoever stands
  next to him, Protect from Melee taking 80% off). Dawn stays within 4 tiles of her target: two
  stones of up to 9 (Protect from Missiles), or a kick of up to 15 when next to them (half the
  time), and every 4th attack her stone ball on a tile round the target: anyone within a tile is
  encased (stunned 8 ticks) and hit for up to 15. Melee cannot reach her (`NpcMeleeBlocks`, a halberd
  can). At 55% she flies up (her hitpoints stop at half) and is gone 3 ticks later.
- **Phase 2**: Dusk lowers his wing; only melee hurts him (ranged and magic: "Dusk's stone armour
  absorbs all magic and ranged based attacks."). He swipes for up to 15; whoever is under him is
  trampled for 30-40; on his 2nd attack and every 5th after he glows for 3 ticks, then blasts
  everyone next to him for 25-33, knocks them back up to 3 tiles and stuns them 3 ticks. Every 12
  ticks 10 rocks fall (one over each player): a shadow, then 3-5 ticks later up to 22 and a 4-tick
  stun within a tile.
- **Lightning**: at 55% Dusk is put on the west side, Dawn comes back on the east with her
  hitpoints. For 14 ticks, circles come down every 3 ticks (one under each player first, then 4 at
  random), alternating blue and orange; 2 ticks after one appears it hurts 5-10 a tick within a
  tile. Neither guardian can be hurt.
- **Phase 3**: as phase 1 (Dusk behind his wing). Dawn sends 3 energy spheres at the start and
  every 40 ticks: they grow small, medium, large every 6 ticks; "Absorb" removes one; a large one
  nobody took flies to her and heals her 90. Below 10 hitpoints a rock hammer (or the perk, or a
  granite hammer carried or worn) finishes her (`SlayerFinishing`, threshold 9).
- **Phase 4**: Dusk takes her essence: a new 6x6 Dusk in the middle with his hitpoints. He first
  drags a random player into a prison (and cannot be hurt until it ends), then every 30 ticks. The
  prison: the player is telejumped to a random floor tile with a clear ring round it; flames on 7 of
  the 8 tiles round them; after 5 ticks, if they are still in the 3x3 and not on the gap, 40-65
  damage that heals Dusk. Otherwise he uses melee (up to 26, 80% through prayer) or two stones (the
  first 15 if accurate, the second rolls up to what it rolled; Protect from Missiles halves both),
  with the wiki's switching (1/3 after a prayed attack, 1/6 after an unprayed one; the first attack
  twice as likely to be the unprayed style), and tramples. Below 10 hitpoints the rock hammer
  finishes him: the drops fall at his middle for the top damage.

Drops: osrs.toml's "Grotesque Guardians" table (granite dust, two rolls, Noon 1/3000, jar of stone
1/5000, elite clue 1/230), attached by the importer to every Guardian type; only Dusk's death
rolls it (`deathWithDrops`), Dawn's never does. `isle.toml` adds the **Morytania echo orb** 1 in 10
(always by the 10th kill, `EchoOrbPromiseScript`) on Dusk's last type, and boosts the black tourmaline core (the generated `boosted.toml` names it
"Guardian boots"). Kill tasks and the collection log count Dusk by name.

## The items

- **Granite hammer**: a rock hammer in the pack or worn, smashing gargoyles and the Guardians without
  the perk (`SlayerFinishing.alwaysAuto`). Its special (Hammer Blow) was already in the special
  attacks module.
- **Black tourmaline core** on Bandos boots: guardian boots, the core used up, the wiki's message.
- **Granite gloves, granite ring, granite maul, jar of stone**: cache stats; nothing more to do.
- **Noon**: already a pet (`PetCatalog`), with Midnight by Metamorphosis.

## The Echo

Players carrying the orb choose it at the roof entrance; it has a roof of its own. Ringing the bell
starts it at once (no cutscene). No spare npc types exist, so each Echo npc is a normal Guardian
type given the echo's own model through its body customisation, a name and a combat level
(`Npc.customiseBody`, `overrideName`, `overrideCombatLevel`); the wiki's "override7888/7852/7882"
ids say Jagex did the same.

| Npc | Type | Model | Name, level, hitpoints |
|-----|------|-------|------------------------|
| Dusk (Echo) | `gargboss_dusk_phase4` (6x6) | 55708 (cyan) | 656, 1080; 345/287/187 Att/Str/Def, 262 Magic, 387 Ranged |
| Dawn (Echo) | `gargboss_dawn_phase1` | 55707 | 228, 450 (cache stats) |
| Definitely Not Dusk | `gargboss_dusk_phase2_attacking` | 55709 (lavender) | 248, 450 (cache stats) |

55708 and 55709 are both the phase 1-3 Dusk shape (34187); their skeletons fit the enraged and
normal Dusk animations (`echo_models.py fit`). Which is which was decided by rendering them
(cyan for the Echo, matching the Raging Echoes look).

- **Dusk (Echo)** stays in the middle. Every style hurts him; no rock hammer (`SlayerFinishing.exempt`
  for the Echo's npcs). Every 6 ticks: next to him, a cone of flames on the target's side (the row
  beside him across the target's tile and one either side, then a row of five; off a corner, the
  2x2 and one more along each side), hurting 25-32 a tick later to whoever is still on it (no
  prayer helps); further away, two orbs of 21 (the first always 21 if accurate), 10 each through
  Protect from Missiles. Under him: trampled for up to 32.
- **At 90%** Dawn (Echo) wakes on the east (melee cannot reach her): every 12 ticks, three stone
  blasts (the target's tile and two round it): whoever is on one is frozen 4 ticks and hit up to
  12 (1 with Protect from Missiles).
- **At 60%** Definitely Not Dusk wakes on the west: every 12 ticks, three rocks the same way, 3
  ticks after their shadows: 10-17 and a 12-tick stun.
- **At 30%** Dusk slams the nearest player against the bell (telejumped to 1696,4582, 5-15 damage,
  2-tick stun) and charges for 4 ticks; then every 4 ticks a wall of fire (`echo_gargboss_fire`)
  rises on the ring of tiles at the target's distance from him, within 3 tiles of the target. A
  flame burns 20-24 a tick from the tick after it rises, for 4 ticks. The other two attack every 6.
- Killing Dawn or Definitely Not Dusk just removes them; killing Dusk ends the fight.
- **Rewards** (`EchoGuardianRewards`): the Echo's npcs share the Guardians' types, so their deaths
  never roll a table or publish a kill (no Guardians kill count, kill task or collection log).
  Instead osrs.toml's "Echo Grotesque Guardians" (the Guardians' table plus the gloves of the damned
  1/25) is held by the unused waking-statue Dawn (`gargboss_dawn_spawn`) and rolled once for the top
  damage on Dusk (Echo), with the 50th-kill promise (`EchoPromises.GROTESQUE_GUARDIANS`, varps
  65111 kills / 65110 had the gloves), the kill count message and `EchoBossKilled` (bit 8).
- **Gloves of the damned** (Barrows gloves' stats from the cache): count as an amulet of the damned
  and double the set effects. The isle has three: Dharok's damage bonus (doubled), Torag's defence
  with the amulet (doubled), Ahrim's 30% damage chance with the amulet (1 in 2 instead of 1 in 4).
  Not built because the set effects themselves are not: Verac's, Guthan's and Karil's, Torag's run
  drain, Ahrim's Strength drain, Dharok's amulet recoil, Guthan's overheal, Verac's prayer bonus,
  Karil's double hit, Ahrim's Ancient autocast.

## Tasks

- 949 "Defeat the Grotesque Guardians", 950 "... 50 Times", 951 "... 150 Times" (kill counts by
  Dusk; progress varps `isle_count_kill_gg_50/150`, 65109/65108).
- 934 "Equip a Granite Hammer or Granite Ring" (`LeagueGuardianTasks`, on wear and login).
- Echo: "Kill 1/2/3 unique Echo Bosses", "Kill 25/75 Echo Bosses" and the mastery tasks through
  `EchoBosses` (bit 8). Raging Echoes had no Echo-specific Guardians task.
- Enum keys 649-652 (structs 2462, 5198, 5199, 2443).

## Guesses

The wiki gives damage, not timings, for most of this: Dawn's stone ball every 4th attack and its
stun of 8 ticks; Dusk's blast every 5th attack, 3-tick charge, 25-33 damage, 3-tile knockback and
3-tick stun; the rocks every 12 ticks, 3-5 ticks' fall, 4-tick stun; the lightning's 14 ticks, a
wave every 3 ticks of 4 random circles and its 2-tick warning; the spheres every 40 ticks, growing
every 6; the prison every 30 ticks and 40-65 damage; Dawn staying within 4 tiles; the cutscene and
its camera; the phase pauses. The prison's flames use the cache's `gg_dusk_lightning_enraged`
spotanim, the lightning `gg_dawn/dusk_lightning_1`, the rocks `gg_falling_projectile` and
`gargboss_debris_shadow_150`: none checked in a client. Echo: the cone's shape, the walls' reach
and duration, the slam's damage and stun, the charge length.

## Needs packCache

- `GuardianNpcEdits` (default mode, leash, hero slots on the nine fighting types).
- `timer.sym` 42 `gargboss_tick`; `varp.sym` 65111-65108 (`isle_echo_gg_kills`,
  `isle_echo_gg_gloves`, `isle_count_kill_gg_50`, `isle_count_kill_gg_150`).
- The task enum keys 649-652.

## Client checklist

1. Talk to Raulyn in the basement, go up, try the front doors and a window, climb the stairs and
   both chains, and take the tower's ladder back down.
2. Kill gargoyles until a brittle key drops; unlock the roof entrance; check it stays unlocked
   after a relog.
3. Ring the bell: the statues should vanish, the two wake and the camera look at them. Check each
   phase's animations: Dawn flying, Dusk's wing, the transmogs, the flight up, the lightning
   circles, the spheres, the empowered Dusk and the prison flames.
4. Melee Dawn ("Dawn is flying too high..."), range Dusk in phase 2 (the absorb message), finish
   both with a rock hammer, then with a granite hammer in the pack.
5. Kill five times and check "Quick-start" appears on the bell.
6. With the orb: the choice, Dusk (Echo)'s cyan model on the 6x6, Dawn (Echo) and Definitely Not
   Dusk's looks, names and levels, the flame cone, the walls of fire.
7. Gloves of the damned with Dharok's set at low hitpoints: the max hit should be about twice
   Dharok's usual bonus.
