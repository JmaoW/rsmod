# Echo bosses: what is left to take from tsps

Written 2026-11-30, after tsps (`C:\Users\Jamie\Documents\GitHub\tsps`, pulled that day to
`f024b5b0`) built its own Echo bosses. Two of ours have already been corrected from it:

- **Kalphite Queen (Echo)**: done, commit `9980991d`.
- **Dagannoth Kings (Echo)**: done, commits `393a4ed8` and `97e0e7bc` (tsps's max hits, the
  user's call).
- **Corrupted Hunllef (Echo)**: done 2026-11-30 (section 1): every Leagues V fact, and all the
  Leagues VI items with the user's OK; the prayed cap is now 7.
- **Grotesque Guardians (Echo)**: done 2026-11-30 (section 2): all the Leagues VI timings and
  behaviour, the recorded thresholds and the recorded phase-2 damage, with the user's OK.
- **Thermonuclear smoke devil (Echo)**: done 2026-11-30 (section 3): the Leagues VI timings,
  pool tiles and spot, pool and prayer rules, miss chance and charge bar, with the user's OK; the
  wiki's 50% enrage and 51 max hit kept.

This doc lists what is left, **one section per boss, for one session each**. Each section says
where tsps's facts are, which league they come from, what differs from ours, and what the user has
to decide first. Read `isle_of_souls_echo_bosses_guide.md` and the boss's own doc before starting.

## Rules for every session

1. **Raging Echoes (Leagues V) wins.** Ours are the Raging Echoes Echoes. tsps builds the Leagues VI
   (Demonic Pacts) Echoes, but it measured some of them from **Leagues V** recordings (rev 227),
   and those are the best source we have. Use a value only after checking its league:
   - **Leagues V recording**: port it.
   - **Leagues VI recording or Leagues VI wiki**: not proof for us. Port it only if the user agrees
     (ask at the start), and say in our doc that it is a Leagues VI value.
   - Where tsps follows the Leagues VI wiki against a Leagues V recording (it did for the Kings'
     enraged poison), take the recording.
2. **The user's earlier calls stand** unless the user changes them. Each boss's doc lists them.
3. **Where to read tsps:** the boss's doc in `tsps/docs/` (its "What live does" or "recorded"
   parts, and its "Ours" and "Recorded difference" parts, which say what tsps guessed), the
   boss's `echo` block in `tsps/server/plugins/bosses/data/<boss>.json` where there is one (exact
   numbers, ids and cycles), and the fight in `tsps/server/plugins/.../EchoFight.<Boss>.js` or
   similar. tsps has no tool to read the raw recordings; work from its written measurements.
4. **Follow the two done ones.** `git show 9980991d` and `git show 393a4ed8` show the shape:
   constants named and commented "Recorded", tests for each recorded rule, the boss doc's fight
   section marked "(recorded)", a "Guesses and choices" list, `wiki/data/bosses.js` text,
   `wiki/data/content.js` tracker row, the content plan's paragraph, the memory note.
5. **Testing** is in a sandbox only (guide section 5, memory `feedback-testing-and-process-safety`):
   copy `.data/{cache,symbols,*.key,server.toml}` to the scratchpad, run `packCache` there with a
   `pack-init.gradle`, then the boss's tests with an `it-init.gradle`. Check port 43594 first.
   The full isle suite currently has 3 failures that are not Echo ones (`IsleThievingSpawnsTest`,
   two `RangedGuardsTest` cases).
6. **Committing:** the working copy usually holds other sessions' uncommitted work, sometimes in
   the same files (`wiki/data/bosses.js`, `wiki/data/content.js`, `DagannothKings.kt` had some on
   2026-11-30), and a staged rename (`tools/client/installer/IsleOfSouls.iss -> TheNest.iss`).
   Commit only your own hunks: `git diff -U0 -- <file>`, keep your hunks, and
   `git apply --cached --unidiff-zero`; set the staged rename aside with
   `git diff --cached -M -- tools/client/installer > patch`, `git restore --staged` its two paths,
   and `git apply --cached patch` after the commit. Never `git checkout` a file (memory
   `feedback-never-git-checkout-files`).

## Suggested order

1. Corrupted Hunllef (Echo): has Leagues V captures, and one likely real bug (the tornado types).
2. Grotesque Guardians (Echo): Leagues VI recordings only, but the wiki pages for this Echo date
   from Leagues V; needs the user's decisions first.
3. Thermonuclear smoke devil (Echo): Leagues VI only, and that league's version is said to be a
   different fight; probably small or nothing.
4. Nothing to take: Cerberus, King Black Dragon, Hespori (tsps placeholders), Sol Heredit (no
   Leagues VI Echo).

---

## 1. Corrupted Hunllef (Echo) (done 2026-11-30)

**Ours:** `docs/isle_of_souls_echo_hunllef.md`; `gauntlet/EchoHunllef.kt`, `EchoHunllefConfigs.kt`,
hooks in `Gauntlet*.kt`, `GauntletRewards.kt`; the dagger special in
`content/other/special-attacks/.../DaggerSpecials.kt`; tests `EchoHunllefTest`. User's calls:
duo; each of the two hits can reach the normal Corrupted max; the blessing's passive built; one
orb brings the team.

**tsps:** `docs/echo-corrupted-hunllef.md` (read all of it, especially "Recorded differences",
"Calibration" and "Ours"), `server/plugins/minigames/gauntlet/EchoHunllef.Gauntlet.js` and
`Echo.Gauntlet.js`. Sources: public rsprox 1158 (**Leagues VI**, 111 kills) and private captures
2000289, 2000290, 2000291, 2000295, 2000485, 2000498, 2000597, 2000661 (**Leagues V**, 38 kills).
Most of the doc's numbers are 1158's (Leagues VI); the Leagues V ones are named as such.

### Leagues V facts (port)

- **The tornado types look swapped in ours.** tsps: the tornadoes that walk the fixed loop are the
  normal `crystal_hunllef_crystals` ("orange"), and `crystal_hunllef_crystals_echo_crystals` are
  the **homing** ones its tornado summon makes. Ours puts `_echo_crystals` on the route walkers
  (`EchoHunllefConfigs.tornado`) and keeps the normal fight's homing tornadoes. Leagues V
  contacts with the route walkers are recorded (24), so they existed in Leagues V too. Check
  which type each is in tsps's code and its sources before changing; if confirmed, swap them.
- **Route walkers' damage (Leagues V):** 17-26, and prayer turned off (14 of 24 contacts with
  prayer on). The wiki: normal tornado damage, prayer disabled.
- **The inversion (Leagues V):** 168 of 238 four-attack Ranged runs (71%), always the run's last
  attack, hitting 19-33 (80 hits). Ours: half the time, up to 35, drain 25-30. tsps keeps the
  wiki's ~50% and 35 with 19 as the least; for Raging Echoes the 71% and 19-33 are recorded.
- **The dagger's special (Leagues V, 192 of 192):** `puncture` with
  `league5_attack_puncture_spotanim` on the player, 25% energy, `fx_khopesh_lightning_special` on
  the Hunllef, and its head icon cleared. Its own two hits land on the next two ticks and set
  nothing; the Hunllef then takes the form and prayer of the player's **next attack, as that
  attack starts** (190 of 190). Compare with ours ("the next hit of a style makes it pray against
  that style, and that hit does nothing"; "the special's own hit still meets it").
- **Hit sizes in perfected armour (Leagues V):** at most 7 against the right prayer (ours 8),
  about 35 without; with the prayer 75-77% of hits are 0. tsps reads the prayed hit as two
  accuracy rolls that must both succeed ("Calibration"). Ours: each hit up to the normal
  Corrupted max (8 / 35), the user's call; a 7 cap would change that call, so ask.
- **Loot (both leagues):** every Echo chest has 7-12 crystal shards and exactly three Corrupted
  rolls. Check ours matches.
- **The way in (Leagues V):** the prompt came at the normal **Enter** as well as Enter-corrupted
  (14 times in one recording). Ours asks only at the Corrupted entrance.

### Leagues VI facts (ask before porting)

- Attack cycle: every 4 ticks, Ranged first, 4 to a style; the transition animation 2 ticks after
  the 4th, the next attack 3 after that. Each attack is two projectiles (launched at 19 and 29
  cycles, landing at 49 and 54 + 5 a tile) with **both splats on the tick the first lands** (ours:
  the second a tick later).
- Prayer-disabling magic: never right after a Ranged run that ended in the inversion (0 of 196);
  the first Magic attack after a plain Ranged run in 73 of 95.
- The tornado summon: the first 6-11 attacks in, then every 9-15, never a style's 4th; 2/3/4
  tornadoes by its hitpoints' thirds, 3 ticks after the summon, lasting 20 ticks; a hit is 5-10
  with prayer left on.
- Route walkers: the first starts at arena offset (2, 3); each later one joins 44, then 66, then
  22 steps ahead of the first, appearing a tick after the threshold; a new one starts walking the
  tick after it appears. Ours: a corner, the farthest from the others.
- Contact timing: a tornado or orange tile hurts a player who **ended the previous tick** on it,
  with the splat the next tick.
- Thresholds (75/50/25%): `hunllef_spawn`, head icon 9 again **even if the prayer was never
  broken** (333 of 333; the wiki says only if disabled, and ours follows the wiki), its next
  attack 6 ticks later, the next orange tornado a tick after.
- The floor: starts 7 ticks into the fight; each pattern as the last clears; crimson then orange
  for 8 then 14 ticks (the first), 7/10 above two thirds, 5/10 above a third, 3/6 below; the
  patterns by third are listed in tsps's doc. Ours uses the normal Corrupted floor.
- Start: the Hunllef appears with `hunllef_spawn`; 5 ticks after the arrival the triple icon and
  the first orange tornado; first attack 3 ticks after the barrier.
- Kit: helm, body, legs and **halberd worn**; bow, staff, dagger carried; 14 paddlefish, 2 egniol.
  Ours wields the bow.
- Death: `hunllef_death_part_a`, 3 ticks later `part_b` and the death form with a death model
  (Leagues VI's stub 60374). Our cache has two unused Raging Echoes death models, 55538 and 55539
  (guide section 3): worth trying on `crystal_hunllef_death_hm` at the death.

### Decide with the user first

Which Leagues VI items to take (the attack cycle's double splat and the floor patterns are the
big ones); whether the prayed cap drops to 7.

---

## 2. Grotesque Guardians (Echo) (done 2026-11-30)

**Done:** the user took every Leagues VI timing and behaviour, the recorded thresholds (90%, 65%,
a third) and the recorded phase-2 damage (one cone hit, two line hits of 15-20); the orbs keep the
Raging Echoes wiki's 10 through prayer, and Dawn has no kick (only the later wiki has one). The
`leagues_5_` graphics, the unused echo death models 55710/55706 on the death forms, and the Raging
Echoes wiki's levels for Dawn and Definitely Not Dusk. See `isle_of_souls_grotesque_guardians.md`,
"The fight (recorded in Leagues VI)".

**Ours:** `docs/isle_of_souls_grotesque_guardians.md` ("The Echo" section);
`grotesque/EchoGrotesqueGuardians.kt` (constants at its end); tests `GrotesqueGuardiansTest`.
Per-npc models (55708 Dusk, 55707 Dawn, 55709 Definitely Not Dusk), rewards from a holder npc.

**tsps:** `docs/echo-grotesque-guardians.md`, `server/plugins/bosses/grotesqueguardians/EchoFight.GrotesqueGuardians.js`,
`data/grotesque-guardians.json` `echo`. Built from private captures 2001338, 2001339, 2001341
(**Leagues VI**, 19 kills). A public **Leagues V** recording exists, **rsprox.net 1754** (rev 227,
158 Echo kills with private captures), which tsps used only to check loot. tsps says Leagues V's
Echo has "the same fire loc and projectiles under `leagues_5_` names but a different cone", and
that the wiki's Echo Guardians pages date from Leagues V.

**So nothing here is recorded for our league.** Ask the user whether to port Leagues VI timings
(likely shared) while keeping the wiki's shapes and damage.

### Leagues VI facts

- **Entry:** no bell; the player is on the roof 4 ticks after the message box at (1697, 4567),
  Dusk already there at (1694, 4575) facing south, turning to the player the next tick. Ours: the
  bell starts it.
- **Dusk:** never walks; first attack **6 ticks after the arrival**, then every 6 (ours: 4 ticks after he
  is spawned, then 6). Cone when the player is beside one of his sides on the tick before; orbs when diagonal or
  further. The cone's tiles: a row of 3 then a row of 5 centred on the player (from a corner, a fan
  of 2, 3, 4), lit 10 and 20 cycles on; a player still on a lit tile the tick after is hit the tick
  after that. Orbs: two, launched 30 and 60 cycles on, flight about 10 + 5 cycles a tile.
- **Dawn:** appears on the hit below 90%; 4 ticks later flies a tile a tick west for 4 ticks;
  attackable 8 ticks after appearing; first blast 8 ticks after that. Three blasts, one on the
  player's tile; a blast traps only a player who was on its tile at the end of the tick before
  **and** is still there as it lands.
- **Definitely Not Dusk:** appears on the hit below about 65% (wiki 60%); attackable 8 ticks
  later; first rockfall 4 ticks after that: 8-11 rocks, 6-9 ticks falling, a few near the player.
  His Echo stats (from his wiki infobox, so possibly Leagues V's): level 248, 450 hitpoints,
  Attack 200, Magic 140, +0 magic defence, 40% earth weakness.
- **Phase 2:** on the hit below a third (wiki 30%); Dusk moves 3 tiles south to (1694, 4572) over
  90 cycles, the player is flung to (1696, 4582) (ours uses the same tile), the bell swings 2 ticks
  later; his next attack 9-14 ticks after the leap, then every 6. Each attack also sends a fire
  **line**: 8 steps from his middle towards the player, every tile within about 0.7 of the ray;
  `echo_gargboss_fire` rises on each tile 1 + delay/30 ticks on and stays 15 ticks; it blocks the
  way and hurts nothing to stand on; a player still on the line the tick after takes two hits of
  15-20. Ours (from the wiki): a ring at the target's distance within 3 tiles, burning 20-24 a tick
  for 4 ticks. tsps's damage follows the wiki ("20 x 4"; the cone hits three times in phase 2).
- **The kill:** Dusk's death takes the others a tick later; loot and the kill count 7 ticks after,
  on his middle tile (1697, 4575); killing Dawn or Definitely Not Dusk first gives nothing.

### Worth checking whatever the user decides

- Our cache has the **Leagues V Echo graphics for this fight**: `leagues_5_gg_dusk_lightning_1..8`,
  `leagues_5_gg_dawn_lightning_1..8`, `_fast`, `_death`, `leagues_5_gg_dusk_lightning_enraged`
  (spotanims 3088-3107) and `leagues_5_gargboss_*` (3110-3117). Check which ours sends; the
  `leagues_5_` ones are the Raging Echoes look.

---

## 3. Thermonuclear smoke devil (Echo) (done 2026-11-30)

**Done:** the user took the recorded timeline, the recorded pool tiles (and so the Echo's
recorded spot, (2362, 9448)), the small touches (the pool's message, the charge bar, the charge
animation every 2 ticks, the pool glow every tick), half off a pool with the right prayer, a
quarter through its prayer and the flat 1-in-7 miss. Not taken: the enrage below 660 (ours: the
wiki's 50%) and the 48-62 hits (ours: 25-51, special minimum 8). The recorded fight turned out
to be the same as ours, a 4x4 boss (its pools fit a 4x4 on that spot). See
`isle_of_souls_echo_thermy.md`, "The fight" and "Guesses and choices".

**Ours:** `docs/isle_of_souls_echo_thermy.md`; `smokedevil/EchoThermy.kt`; tests `EchoThermyTest`.
Our doc says the later league's version is a different fight ("a 3x3 boss, Thorns, other
numbers"), so treat everything here with care.

**tsps:** the "Leagues VI Echo Thermonuclear smoke devil" section of
`docs/thermonuclear-smoke-devil.md`, `EchoFight.ThermonuclearSmokeDevil.js`, and
`data/thermonuclear-smoke-devil.json` `echo`. Source: rsprox 1161 (**Leagues VI**, 31 kills). No
Leagues V recording.

The fight tsps recorded has the same parts as ours (12 pools, sets of shots, a charged special, a
prayer against the last style, an enrage that alternates styles), so the session should first
check tsps's doc against our wiki revision, then ask the user. Differences:

- Timeline from the spawn: pools at 3, sets at 6, 18, 30, 42, three shots 2 ticks apart, each
  landing 5 ticks after it is fired; the special charges at 54 for 8 ticks (head bar 34), blasts
  at 62; pools back at 68; next set at 72. Ours: ring at 8, first orb 3 later, 5 between groups,
  6 to charge.
- **Off a pool with the right prayer: half** (816 protected on a pool, 22 halved on a pool with
  the wrong prayer). Ours: all of it off a tile, whatever the prayer.
- A shot is 48-62 (Leagues VI players had pacts; the wiki's max is 51); about 1 in 7 miss flat.
- Its prayer after the special: the prayed style does **a quarter** of its damage. Ours: nothing.
- Enrage below 660 hitpoints, checked when a set is decided (wiki: 50%).
- The special: 13 x (11 - tiles), at least 9 (recorded at 4-12 tiles); ours 130 under, 13 less a
  tile, at least 8: the same curve.
- It never moves, not even off a player under it; first shot 6 ticks after it appears wherever
  the player stands; the next Echo 25 ticks after a kill while the player stays.

---

## 4. Nothing to take

- **Cerberus (Echo)**, **King Black Dragon (Echo)**, **Hespori (Echo)**: tsps runs the normal fight
  with the Echo's stats (`docs/echo-cerberus-kalphite-dagannoth-placeholder.md`,
  `docs/king-black-dragon.md` "The Leagues VI Echo placeholder", `Hespori.Farming.js`). Ours are
  fuller. No recordings.
- **Sol Heredit (Echo)**: no Leagues VI Echo, nothing in tsps.
- **Amoxliatl (Echo)**: a Leagues VI Echo only; not one of ours.

## Across all Echoes (optional)

From the Leagues VI recordings (`tsps/docs/echo-bosses.md`): the completion message is
"Your <col=a53fff>`<Boss> (Echo)`</col> kill count is:<col=ff3045>N</col>" (no space after "is:" on
the first kill, a space after), then "You have set a new personal best" or "Duration". Live sends
the Echo's look as body customisation, name and level changes on the normal npc, which is what our
per-npc Echoes do. Not checked for Leagues V.
