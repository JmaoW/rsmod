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

Players carrying the orb choose it at the roof entrance; it has a roof of its own, and Dusk (Echo)
is already on it as they arrive (no bell). No spare npc types exist, so each Echo npc is a normal
Guardian type given the echo's own model through its body customisation, a name and a combat level
(`Npc.customiseBody`, `overrideName`, `overrideCombatLevel`); the wiki's "override7888/7852/7882"
ids say Jagex did the same.

| Npc | Type | Model | Level and stats (Raging Echoes wiki) |
|-----|------|-------|--------------------------------------|
| Dusk (Echo) | `gargboss_dusk_phase4` (6x6) | 55708 (cyan) | 656; 1080 hp, 345/287/187 Att/Str/Def, 262 Magic, 387 Ranged |
| Dawn (Echo) | `gargboss_dawn_spawn`, then `gargboss_dawn_phase1` | 55707 | 228; 450 hp, 140/140/100, 100 Magic, 140 Ranged |
| Definitely Not Dusk | `gargboss_dusk_spawn`, then `gargboss_dusk_phase2_attacking` | 55709 (lavender) | 248; 450 hp, 200/140/100, 140 Magic, 140 Ranged |
| Death forms | `gargboss_dusk_death` / `gargboss_dawn_death` | 55710 / 55706 | - |

55708 and 55709 are both the phase 1-3 Dusk shape (34187); their skeletons fit the enraged and
normal Dusk animations (`echo_models.py fit`). Which is which was decided by rendering them
(cyan for the Echo, matching the Raging Echoes look). The death models match the death types'
shapes exactly (`echo_models.py match`: 55710 is 34188, Dusk's; 55706 is 34182, Dawn's).

### The fight (recorded in Leagues VI; corrected 2026-11-30)

tsps measured the Echo from three Leagues VI captures (19 kills; `tsps/docs/echo-grotesque-guardians.md`,
`grotesque-guardians.json` `echo`). No Raging Echoes recording has been read (rsprox 1754 exists;
tsps only checked its loot against it). **The user's calls (2026-11-30): take every Leagues VI
timing and behaviour, the recorded thresholds (90%, about 65%, a third) and the recorded phase-2
damage**; the rest is the Raging Echoes wiki (revision 14841214). The constants in
`EchoGrotesqueGuardians` say which is which. The graphics are the `leagues_5_` copies of the
`leagues_6_` ones recorded.

- **Arrival.** The player lands at (1697, 4567) (`EchoGuardianInstance.arrival`). With no Echo
  under way, Dusk (Echo) is there that tick with his south-west tile at (1694, 4575), north of the
  middle, and never walks. A teammate arriving mid-fight joins it; after a kill the next Echo starts
  with the next arrival from the entrance. The bell is swapped for `slayer_roof_bell_noop` (no
  options) for the roof's life.
- **Dusk (Echo)** attacks 6 ticks after the arrival, then every 6, aimed at the nearest player and
  decided from their tile at the end of the last tick:
  - beside one of his sides, the **cone** (`gg_dusk_enrage_attack_slash`, 15-cycle delay): a row of
    3 then a row of 5 centred on them (`leagues_5_gg_dawn_lightning_fast` at 10 and 20 cycles); from
    a corner tile's side, a fan of 2, 3 and 4 out of that corner. Whoever is still on a lit tile at
    the next tick takes 25-32 (wiki; no prayer helps) the tick after. Phase 2's cone is the same
    single hit (recorded; the later wiki's three hits are not used).
  - diagonal or 2+ tiles away, two **orbs** (`leagues_5_gargboss_standard_ranged_projectile`),
    launched 30 and 60 cycles on, 10 + 5 cycles a tile; 21 each, the first at 21 if accurate, 10 each
    through Protect from Missiles (the Raging Echoes wiki; the later one says 12).
  - **Trample**: "You get trampled under Dusk's massive body.", 20-32 at most every 4 ticks for
    whoever is under him (the minimum and cadence are tsps's guesses).
- **Dawn (Echo)** appears on the hit that takes Dusk below 90%: `gargboss_dawn_spawn` on her plinth
  with `gg_dawn_spawn` (her statue hidden); 4 ticks on, `gg_dawn_spawn_fly` and one exact move 4 tiles
  west over 4 ticks at angle 469 (live moves a tile a tick; tsps found clients hold that inside the
  plinth); 8 ticks after appearing she becomes `gargboss_dawn_phase1` and can be hurt; 8 later her
  first `gg_dawn_attack_stun`, then every 12 (6 in phase 2): three blasts
  (`leagues_5_gargboss_stun_ranged_projectile`, launched 30 cycles on, 35 + 10 a tile), one on the
  target's tile at the end of the last tick and two within 2 tiles, each with the shortest 90/120/150
  shadow that lasts and `windwave_impact` as it lands. A blast traps a player who was on its tile at
  the end of the tick before **and** still is: up to 12 (1 through Protect from Missiles), frozen 4
  ticks, "You have been trapped in stone!" and `gargoyle_stoning_impact`. No kick (only the later
  wiki has one).
- **Definitely Not Dusk** appears on the hit that takes Dusk below 65%: `gargboss_dusk_spawn` on the
  west plinth, `gg_dusk_spawn_jump` and 4 tiles east at angle 1593, `gargboss_dusk_phase2_attacking`
  8 ticks after appearing, his first `gg_dusk_attack_forcefield` 4 later, then every 12 (6 in phase
  2): 9-11 rocks (three within 3 tiles of the target, the rest anywhere on the roof) falling as the
  normal rockfall does (`gg_falling_projectile` from a tile off, 6-9 ticks, the matching
  180/210/240/270 shadow). A rock hits whoever was on its tile at the end of the tick before it
  lands: 10-17 and knocked out for 12 ticks.
- **Phase 2** on the hit that takes Dusk below a third (360): `gg_dusk_enrage_attack_special` and an
  exact move 3 tiles south to the middle (1694, 4572) over 90 cycles; the nearest player is flung to
  (1696, 4582) over 81 cycles (`human_troll_flyback`, "Arghhh!", 3 ticks in the air) and the bell
  swings (`gg_bell_swinging`) 2 ticks later. His next attack comes 11 ticks after the leap (recorded
  9-14), then every 6. Every attack also sends a **line**: from his middle tile nearest the target, 8
  steps towards them, every tile within 0.71 of the ray (`leagues_5_gg_dusk_lightning_enraged_start`,
  10 cycles a step). `echo_gargboss_fire` rises on each tile 1 + delay/30 ticks on and stays 15
  (`gg_projectile_lightning_enraged_end` the tick before it goes); it blocks the way and does not
  hurt. Whoever is still on the line at the next tick takes two hits of 15-20 the tick after
  (recorded; the Raging Echoes wiki says "3 or 4 times for over 20", and its strategy has players
  move every 4 ticks, so Raging Echoes' walls may have come more often than Leagues VI's lines).
- **The kill.** Dusk's death (`gg_dusk_death`) is the fight's, not `NpcDeath`'s: his smash and
  death form (with model 55710) at 3 ticks; Dawn and Definitely Not Dusk die a tick after him
  (Dawn's death in `gargboss_dawn_phase3`, her smash and death form with 55706 a tick later, gone
  at 5; Definitely Not Dusk's smash and death form, gone at 4); Dusk is gone at 7, when the kill
  counts, the statues come back and the loot falls on his middle tile. Killing Dawn or Definitely
  Not Dusk first plays the same death at once and gives nothing.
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

### Guesses and choices (Echo)

- Every timing, shape and threshold above is Leagues VI's, by the user's choice; Raging Echoes'
  may differ (tsps says its cone was "different"; the wiki's strategy suggests walls every 4 ticks).
- For a team: Dusk aims at the nearest player, the leap flings only that player, and Dawn and
  Definitely Not Dusk each aim at whoever is nearest them; the cone, line, blasts and rocks hit
  anyone on their tiles.
- tsps's: the trample's minimum (20) and cadence (4 ticks), the 11 ticks after the leap (recorded
  9-14). Ours: the rocks launch at 90 cycles (recorded 90-106), the two slowest at 120 and 150 (the
  cache keeps a flight to 127 cycles past its launch).
- Left out: the passageway's message box and fade on the way in, the "Fight duration" line, the
  sounds (they need `synth.sym` names), Dawn's kick.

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
`gargboss_debris_shadow_150`: none checked in a client. The Echo's are under "Guesses and choices
(Echo)".

## Needs packCache

- `GuardianNpcEdits` (default mode, leash, hero slots on the nine fighting types).
- `timer.sym` 42 `gargboss_tick`; `varp.sym` 65111-65108 (`isle_echo_gg_kills`,
  `isle_echo_gg_gloves`, `isle_count_kill_gg_50`, `isle_count_kill_gg_150`).
- The task enum keys 649-652.
- `projanim.sym` 48-54 (`gg_echo_orb_first/second`, `gg_echo_blast`, `gg_echo_rock_6..9`): the
  Echo's flights (`GuardianProjAnimBuilder`).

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
6. With the orb: the choice, Dusk (Echo) waiting on arrival in his cyan model, the bell with no
   options; Dawn (Echo) flying and Definitely Not Dusk jumping off their plinths onto the roof (not
   into the plinth), their looks, names and levels; the cone and orb graphics; the leap, the fling
   and the bell swinging; the line of fire rising and going out; the death forms' models.
7. Gloves of the damned with Dharok's set at low hitpoints: the max hit should be about twice
   Dharok's usual bonus.
