# Corrupted Hunllef (Echo)

Built 2026-11-27, the fifth echo boss; its fight corrected on 2026-11-30 from recordings of the real
thing (via tsps, see below). The Raging Echoes version: the wiki's "Corrupted Hunllef (Echo)" page
as the league ended (revision 14841218, 22 January 2025), the "Crystal blessing" page (revision
14841231), and the Raging Echoes picture for its colours.

Code: `content/areas/misc/isle-of-souls/.../gauntlet/` (`EchoHunllef.kt`, `EchoHunllefConfigs.kt`,
and hooks in `Gauntlet.kt`, `GauntletRun.kt`, `GauntletHunllef.kt`, `GauntletHunllefScript.kt`,
`GauntletRewards.kt`, `GauntletScript.kt`), `tasks/LeagueEchoTasks.kt`, the crystal dagger's
special in `content/other/special-attacks/.../DaggerSpecials.kt` (+ `SpecialPlayerEvents`), the
crystal blessing in `api/combat/combat-formulas` (melee attributes, accuracy, max hit), and
`NpcAttack.extraHitSpacing` (both hits of an attack on one tick). Tests: `EchoHunllefTest` (20).
Model: found with `tools/echo/echo_models.py`.

## Sources of the fight

tsps (`C:\Users\Jamie\Documents\GitHub\tsps`, `docs/echo-corrupted-hunllef.md`, pulled 2026-11-30
at `f024b5b0`) measured the Echo from two sets of recordings:

- **Raging Echoes (Leagues V)**: private captures 2000289, 2000290, 2000291, 2000295, 2000485,
  2000498, 2000597, 2000661 (rev 227, 38 kills). Ported as they are: marked **(Leagues V)** below.
- **Demonic Pacts (Leagues VI)**: public rsprox 1158 (rev 237, 111 kills). Not proof for our league,
  but the user agreed on 2026-11-30 to take its timings and patterns: marked **(Leagues VI)** below.
  Its player had pacts, so its damage numbers are not used.

## Decided with the user

- **Duo**, like the normal Gauntlet: the Hunllef takes turns between the two, 1,100 hitpoints
  unchanged.
- **Each of the two hits** of an attack can reach the Corrupted maximum without prayer (35 in
  perfected armour); with the right prayer the cap is **7** in perfected armour, as recorded in
  Leagues V (changed from the normal 8 on 2026-11-30), and hits land as rarely as recorded.
- **The crystal blessing's passive is built.**
- **One orb brings the team**: the player carrying it picks the echo, and their partner joins that
  run without an orb.
- **The Leagues VI timings and patterns** listed below are used (2026-11-30).

## The way in

- Beating the Corrupted Hunllef puts a **Tirannwn echo orb** in every Corrupted chest (the
  event's rule, 2026-11-29; the cache's `leagues_echo_bosses` rate is 1 in 15). Not for a player who
  already has one in their pack or bank (it is never used up).
- Echo orbs are the one thing a player may carry into the Gauntlet. They stay in the pack through
  any run and are never taken on the way out.
- At **either entrance** (Enter or Enter-corrupted: Leagues V asked at both, 14 times at Enter in one
  recording), a player carrying the orb who may enter the Corrupted Gauntlet and whose team has no
  run going is asked "Fight the Echo of the Hunllef?" (Yes. / No., the recorded prompt). Their partner
  then joins the echo run through either entrance.
- **The echo run:** the start room and the Hunllef's room only (any node says "There is only the
  echo hunllef in this Gauntlet. It awaits you."), no clock, no monsters or resources. The kit, as
  recorded: the perfected corrupted helm, body, legs and **halberd worn**; in the pack, in order, the
  perfected bow, 2 paddlefish, an Egniol potion (4), the perfected staff, 2 paddlefish, an Egniol
  potion (4), the perfected crystal dagger and 10 paddlefish. No tools. The barrier starts the fight
  as usual.

## Its looks

- It is the normal Corrupted Hunllef shown **per npc** (as Sol Heredit (Echo) is) with the Echo's
  own model from Raging Echoes, 55535 (`EchoHunllefLook.MODELS`), which the cache still has though no
  npc uses it: model 38595 in navy slate with magenta crystals, rigged the same (2026-11-28; it
  replaced a per-npc recolour). With it go the name "Corrupted Hunllef (Echo)" and combat level
  1,117. They are sent again after each change of form, in case the client drops them with the
  transmog.
- **Its death form** (`crystal_hunllef_death_hm`) wears the Echo's death pose 55538 (2026-11-30): the
  same vertex and face counts as the Corrupted death model 38585, magenta and navy like 55535. The
  cyan copies (55536, 55539) are not used.
- **Raging Echoes graphics** (`league_5_`, whose models are in the league's 55512-55710 range): its
  ranged and magic shots, the magic impact, the inversion and its impact, and the hit of its own
  tornadoes. The crystal dagger's special plays `league5_attack_puncture_spotanim` (Leagues V).

## The fight (recorded)

The Corrupted Hunllef's fight (`GauntletHunllef`: forms, the six-hit prayer rule, the stomp), with:

- **Arrival** (Leagues VI): it appears with `hunllef_spawn` as the first player arrives; 5 ticks
  later it shows the triple prayer icon and the first route tornado comes. Its first attack is 3
  ticks after the barrier.
- **Attacks** (Leagues VI): one every 4 ticks, Ranged first, 4 to a style. 2 ticks after a style's
  4th attack it plays `hunllef_attack_transition_magic_lowprio` (or `_ranged_lowprio`), and its next
  attack comes 5 ticks after the 4th. Each Ranged or Magic attack is two projectiles from its tile
  nearest the target (launched at cycles 19 and 29, landing at 49 and 54, 5 more a tile) and **two
  hits on the tick the first lands**.
- **Hit sizes** (Leagues V, perfected armour): up to 35 without the right prayer, up to 7 with it.
  With the prayer 75-77% of hits are 0, without about half. Ours reads that as a 53% chance to land
  a roll, and two rolls against the right prayer (`EchoHunllef.HIT_PERCENT`, tsps's "two accuracy
  rolls"). Other armour tiers keep the Corrupted caps (16 / 13 / 10 with prayer, 68 / 55 / 45
  without).
- **The prayer inversion**: the last attack of a Ranged run is, **71%** of the time (Leagues V, 168 of
  238), a striped orb landing 3 ticks later. With an overhead protection prayer on it hits **19-33**
  (Leagues V, 80 hits), turns prayers off with "Your sacred connection is painfully severed!" and
  drains 25-30 Prayer (the wiki; Leagues VI drained the damage). Without one it does nothing.
- **The prayer-disabling shot** (Leagues VI): the first Magic attack after a Ranged run that ended
  in a plain shot, 77% of the time; never after one that ended in the inversion; 12% for a later
  Magic attack. One projectile, one hit, prayers off.
- **Its tornado summon** (Leagues VI): counts as an attack, never a style's 4th (it passes to the
  next); the first 6-11 attacks in, then every 9-14. 3 ticks after it, its **own tornadoes**
  (`crystal_hunllef_crystals_echo_crystals`, the Echo type) appear, 2 / 3 / 4 by its hitpoints'
  thirds, and chase a player for 20 ticks. One catching a player hits as a Crystalline tornado does
  (5-10 in perfected armour, recorded) and leaves prayer on.
- **Route tornadoes** (the normal `crystal_hunllef_crystals`; recorded in both leagues) walk an
  88-tile loop a tile a tick: up the west edge, across to the south-east corner, west along the south
  edge, across to the north-east, down the east edge, across to the north-west, east along the north
  edge, and back across to the south-west. The first starts a step up the west edge (Leagues VI);
  each later one joins 44, then 66, then 22 steps ahead of the first, a tick after each mark
  (Leagues VI), and starts walking the tick after it appears. They walk from the arrival, before the
  barrier. One catching a player hits **17-26** and turns their prayers off (Leagues V).
- **Contact** (Leagues VI): a tornado or an orange tile hurts a player who ended the tick before on
  it, the splat a tick later; a tile turning orange this tick hurts next tick.
- **The floor** (Leagues VI): starts 7 ticks after the barrier; each pattern starts as the last
  clears. Crimson then orange for 8 then 14 ticks (the fight's first), then 7 / 10 above two thirds,
  5 / 10 above a third, 3 / 6 below. The recorded patterns: the eight 6x6 squares; the four middle
  6x6 squares, the four 4-wide edge strips and the two 3-wide pairs; the four 4x4 corners, the four
  inset 4x4 squares, the 3x3 corners with a 4x4 middle, the 2-wide ring and a middle 6x6. Orange
  hurts as a Corrupted tornado does (7-15 in perfected armour).
- **Triple prayer**: from 5 ticks in it prays against all three styles (overhead icon 9 of
  `headicons_prayer`). The combat mastery's 60% prayer penetration goes through it.
- **The crystal dagger's special** (Leagues V, 192 of 192): `puncture` with
  `league5_attack_puncture_spotanim`, 25% energy (the cache's); hit or miss it puts
  `fx_khopesh_lightning_special` on the Hunllef and clears its head icon. Its own two hits land on
  the next two ticks and meet no prayer. The Hunllef then prays against the style of the player's
  **next attack, as that attack is made** (190 of 190), so that attack does nothing; after that the
  six-hit rule applies.
- **The marks** (Leagues VI): once its hitpoints pass 75%, 50% and 25%, at a player's next attack it
  plays `hunllef_spawn`, prays against all three again **even if it was never broken** (333 of 333;
  the wiki says only if broken) and makes its next attack 6 ticks later; a route tornado joins a tick
  later for each mark passed. That attack meets the triple prayer.

## Rewards and tasks

- The chest has the normal Corrupted completion loot (7-12 shards, the cape if not owned, exactly
  three rolls, tertiaries: what both leagues' recordings show), plus the **crystal blessing** 1 in 15,
  always given on the 30th kill to a player who has not had one from it (`isle_echo_hunllef_kills`,
  `isle_echo_hunllef_blessing`). The kill count is read when the chest is opened.
- The Echo kill does not count as a Corrupted Hunllef kill: its kill count, completion count, best
  time, the scoreboard and the Corrupted pet unlock stay as they were. Each player is told their
  Echo kill count.
- League tasks: the wiki has it count as a Corrupted Gauntlet completion, so it completes 535 and
  counts towards 547 and 548 (once per team). It is echo boss bit 4 in `EchoBosses`
  (`EchoBossKilled`, published once per team), so it counts for "Kill 1/2/3 unique Echo Bosses",
  "Kill 25/75 Echo Bosses" and mastery tasks 7-9. Raging Echoes had no tasks of its own for it.
- **Crystal blessing** (ammo slot): crystal armour gives melee the accuracy and damage bonus it
  gives the crystal bow (helm 5% / 2.5%, body 15% / 7.5%, legs 10% / 5%), barehanded included.
  Player against npc formulas only (the PvP melee formulas do not read melee attributes this way).

## Guesses and choices

- The hit chance (53% a roll, two rolls with the right prayer) is our reading of Leagues V's zeros;
  the caps below perfected armour are the Corrupted Hunllef's.
- The route tornadoes' damage (17-26) was recorded in perfected armour; it is not scaled for other
  tiers (the kit is always perfected).
- The inversion always hits 19-33 on a player praying (no accuracy roll) and drains the wiki's
  25-30; it is always a Ranged run's 4th attack.
- The crystal dagger's two hits have the dragon dagger's 15% more accuracy and damage (the wiki: "similar to the dragon dagger's special attack").
- A hit queued on the special's own cycle is one of its hits (a partner's hit that same cycle lands
  too); the duo is ours.
- A mark is checked at any player's attack, whoever's damage passed it.
- The prayer-disabling shot keeps the Corrupted graphic, as Leagues VI plays it.
- Where its summoned tornadoes and floor patterns appear: at random.
- Sounds are the cache defaults (tsps lists the recorded ones; not sent).
- No fade on the way in or out; its death keeps the normal Corrupted death's timing.
- The orb not being given to a player who already has one; no relic boost on the blessing.

## Needs `packCache`

- `GauntletHunllefEdits`: `defaultMode = None` on both tornado types.
- Varps 65120-65121 (`isle_echo_hunllef_kills`, `isle_echo_hunllef_blessing`).

## Client checklist

- [ ] The normal Corrupted Hunllef still looks red, unchanged.
- [ ] A Corrupted completion puts the Tirannwn echo orb in the chest.
- [ ] With the orb, both entrances ask "Fight the Echo of the Hunllef?"; Yes starts the echo run
      with the halberd worn and no clock.
- [ ] The Echo looks navy and magenta (compare with the wiki picture), is named "Corrupted Hunllef
      (Echo)", level 1,117; it plays its spawn animation, and the three-prayer icon shows 5 ticks in.
- [ ] Its shots are the `league_5_` ones, two at a time, both splats at once.
- [ ] The dagger's special shows lightning on it and clears the icon; the next attack sets one
      style's icon.
- [ ] The Echo's model stays after it changes form, and its animations play on it.
- [ ] The striped orb shows and punishes an overhead prayer.
- [ ] Route tornadoes walk the edges and diagonals smoothly; its own (coloured) tornadoes chase.
- [ ] The floor patterns look right and turn orange on time.
- [ ] Its death form shows the Echo's death pose.
- [ ] Chest: Corrupted loot, and the blessing on the 30th kill at the latest.
