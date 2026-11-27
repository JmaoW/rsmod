# Echo bosses: how to build one

Everything learned building the first three echo bosses (Cerberus, Sol Heredit, Thermonuclear smoke
devil, 2026-11-26/27), written so each remaining echo can be built in its own session. Read this
first, then the doc of the echo closest to yours:

- `isle_of_souls_echo_cerberus.md`: own npc type (a spare cache copy), a fight that reuses the
  normal fight's moves, a team lair entered through the normal boss's door.
- `isle_of_souls_echo_sol.md`: no spare type, so recoloured per npc; entered through a minigame
  (the Colosseum), rewards in a chest.
- `isle_of_souls_echo_thermy.md`: own npc type, an entirely new fight in the normal lair.

## 1. Decisions the user has made

- **Raging Echoes, not the later league.** Every echo is the version from Raging Echoes (Leagues V,
  27 Nov 2024 - 22 Jan 2025): its mechanics, stats and look. Today's wiki pages mostly describe the
  Demonic Pacts league (April 2026) version, with other uniques and changed mechanics. Ignore those.
- **Drops = the cache.** The orb and the uniques are the ones in the rev 233 cache's
  `leagues_echo_bosses` table (they match the Raging Echoes wiki pages), not Demonic Pacts' uniques.
- **Colours = the Raging Echoes picture** on the wiki. The shared scheme is a navy/slate/lavender body, cyan
  glows and accents, and magenta legs or feet fading from purple.
- **The normal boss must exist first.** Its orb leads to the echo.
- The user wants **one echo per session**. Each session scopes its own boss: ask the user only about
  real design choices (for example whether an echo with a minigame skips it), and put guesses in the doc.

## 2. Sources

### The wiki, as Raging Echoes ended
Plain curl of oldschool.runescape.wiki is Cloudflare-blocked; the API with a descriptive
User-Agent works (`rsmod-league-dev/1.0 (personal dev project)`; never put the user's details in it).

```
# the page as it stood before 1 Feb 2025 (Raging Echoes ended 22 Jan 2025)
api.php?action=query&prop=revisions&titles=<Page>&rvlimit=1&rvstart=2025-02-01T00:00:00Z
  &rvdir=older&rvprop=ids|timestamp|content&rvslots=main&format=json&formatversion=2
```

Raging Echoes revisions of the remaining pages (already checked; uniques and promised kills read from
them):

| Page | Revision | HP / combat | Uniques (rate) | Promised kill |
|------|----------|-------------|----------------|---------------|
| Kalphite Queen (Echo) | 14844608 | 561 / - | Drygore blowpipe (empty) 1/20 | 40th |
| King Black Dragon (Echo) | 14841220 | 840 / 414 | Thunder khopesh 1/25, Thousand-dragon ward 1/25 | 50th each |
| Dagannoth Kings (Echo) | 14841208 | - | Amulet of the monarchs 1/25, Emperor ring 1/25 | 50th each |
| Grotesque Guardians (Echo) | 14841214 | - | Gloves of the damned 1/25 | 50th |
| Corrupted Hunllef (Echo) | 14841218 | 1100 / 1117 | Crystal blessing 1/15 | 30th |
| Hespori (Echo) | 14844610 | 900 / 426 | Nature's reprisal 1/15 | 30th |

Done: Cerberus (Echo) 14841206, Sol Heredit (Echo) 14841219, Thermonuclear smoke devil (Echo)
14844609. "Promised kill" = the wiki's "players will always receive X on their Nth kill if they
haven't received one yet".

### The picture
Many `<Boss> (Echo).png` files were **overwritten in April 2026** with the Demonic Pacts look. The
Raging Echoes look is either:
- a separate file `<Boss> (Echo, Raging Echoes League).png` (exists for Cerberus, Thermy, Hespori,
  Corrupted Hunllef, King Black Dragon), or
- the 2024 upload in the file's history: `prop=imageinfo&iiprop=timestamp|url&iilimit=10` lists the
  versions, and the old one is under `images/archive/...` (Kalphite Queen, Dagannoth Prime/Rex/Supreme,
  Dusk, Dawn all have a 2024-12 version).

Download thumbnails into the scratchpad (`iiurlwidth=500` gives a `thumburl`), put the normal and
echo pictures side by side with Pillow, and look at them with the Read tool.

### The cache
- `leagues_echo_bosses` (dbtable 85) holds each echo's orb, uniques, rates, region and requirements.
  Summary (rates are "1 in N"):

| Echo | Orb obj (name) | Orb rate | Uniques (obj) | Requirement |
|------|----------------|----------|---------------|-------------|
| Kalphite Queen | `queenly_echoing_orb` (Desert echo orb) | 30 | `drygore_blowpipe` 20 | - |
| Dagannoth Kings | `kingly_echoing_orb` (Fremennik echo orb) | 30 | `amulet_of_kings`, `ring_of_kings` 25 | - |
| Grotesque Guardians | `stonebound_echoing_orb` (Morytania echo orb) | 30 | `damned_gloves` 25 | 75 Slayer |
| Corrupted Hunllef | `bestial_echoing_orb` (Tirannwn echo orb) | 15 | `crystal_blessing` 15 | Gauntlet completion |
| King Black Dragon | `draconic_echoing_orb` (Wilderness echo orb) | 30 | `thunder_khopesh`, `thousand_bone_door` 25 | - |
| Hespori | `tangled_echoing_orb` (Kourend echo orb) | 1 | `tangled_lizard_*` (Nature's reprisal) 15 | 65 Farming |
| (done) Cerberus | `infernal_echoing_orb` | 50 | `echo_godsword` (The dogsword) 25 | 91 Slayer |
| (done) Thermy | `explosive_echoing_orb` | 50 | `devils_element` 25 | 93 Slayer |
| (done) Sol Heredit | `solar_echoing_orb` | 1 (guaranteed) | `weapon_of_sol`, `sunlight_cuffs` | - |

- **There are no echo npc types** (the cache stops at npc 14792; the wiki's echo ids are 15000+).
  Leftover echo parts that do exist: npcs `dagannoth_water_creature_echo` (14140, +`_invis`),
  `crystal_hunllef_crystals_echo_crystals` (14142), `black_dragon_echokbd` (14146, the echo King
  Black Dragon's minion dragon, already recoloured); locs `kalphite_update_queen_emerging_legs_echo`,
  `echo_boss_dagboss_poison`, `echo_gargboss_fire`, `colosseum_holy_fire_echo`.
- **Echo effects** are in the cache. Search `spotanim.sym` / `seq.sym` for `echo`, `league_5_` and
  `leagues_5_`. Found so far: `echo_kalphite_*`, `kalphite_queen_echo_ranged`,
  `kalphite_update_flying_queen_emerge_echo_spotanim`, `echo_akkha_lightning` (KQ's lightning?),
  `echo_dagboss_poison_proj/_splash`, `echo_dagannoth_spine_spotanim_travel`,
  `echo_waterwave_travel`, `echo_failedspell_impact`, `echo_dagannoth_whirlpool`,
  `echo_hunllef_antiprayer_travel/_impact`, `hespori_*_echo` (range/magic/vine), `dragon_ranged_echo_attack`,
  `leagues_5_gargboss_*` (3110-3117: healing spheres, ranged/stun projectiles), plus the ones
  already used (`league_5_hh_*` Cerberus, `league_5_vfx_lore_dust_devil_*` and smoke devil pools
  Thermy, `vfx_colosseum_*_echo` Sol). Some echo effects are named after another monster (Thermy's
  are "lore dust devil"), so search broadly.
- A seq or spotanim's length: decode the spotanim (config group 13: opcode 2 = anim) and the seq
  (group 12: opcode 1 = frame count then u16 delays in client cycles; 30 cycles = 1 game tick). There
  is a small reader pattern in the echo docs; `tools/cs2/js5.py` reads config groups
  (`JS5_CACHE=<cache dir>` for the packed sandbox cache).

## 3. The look: recolouring

### Tools (`tools/echo/`, see its README)
- `python -I tools/echo/modelcolours.py <npc name or id> ...`: an npc type's models, its current
  recolour pairs, and every face colour of every model with face counts, as 16-bit HSL
  (`(hue << 10) | (sat << 7) | lightness`, hue 0-63, sat 0-7, lightness 0-127).
- `python tools/echo/render.py <model[,model...]> out.png <yaw> <map.json>` (needs Pillow, so no
  `-I`): draws the model flat-shaded, as it is and recoloured, side by side. Only the newest model
  format (`FF FD`); textures are drawn as plain colour. Render at yaw ~20 (front) and ~200 (back).
- `cerberus_map.py`, `sol_map.py`, `thermy_map.py`: the three maps, written as small Python files that
  build the map and print the Kotlin pairs. Copy one for the next boss.
- **Where a colour sits:** decode the model (copy `decode3` from `render.py`) and print each colour's
  face count and min/median/max height (`y`; 0 is the floor, negative is up). Low colours are legs
  and feet. To find a small part (eyes), render a big crop with distinct "probe" colours.

### Rules learned
- **Map every colour of the model** (every colour `modelcolours.py` lists), so nothing keeps the old
  hue.
- A recolour swaps one colour **everywhere** on the model. A colour shared by two parts gets one new
  colour: Cerberus' claws stay navy (shared with its body), Sol's eyes stay lavender (shared with his
  face), Thermy's base disc turns cyan (shared with its tips). Note such limits in the doc. A model
  edit would be needed to go further, which has not been tried.
- Colours a type **already recolours** (Dagannoth Rex and Prime have 4 pairs each, sharing Supreme's
  model): the client recolours raw model colours, so the echo's pairs replace the type's. Start from
  the raw model colours and decide every colour's echo colour, including the ones the type was
  recolouring.
- Typical targets from the three done: body h42-44 s1-3; cyan h32-33 s7 (l 60-88); purple h50-53;
  magenta h57-58 s6-7. Keep lightness close to the original so shading reads the same; lift very dark
  colours (l < 20) a bit or they render black.
- **Where the colours go**, two ways:
  1. **A spare npc type with the same model** (best): an `NpcEditor` edit renames it, sets stats and
     calls `recolours(list)` (new in `NpcPluginBuilder`; the `recol1s..15s` setters stop at 15, the
     cache allows 255). Cerberus used `deadman_breach_cerberus` + `cerberus_resetting`, Thermy used
     `deadman_breach_smoke_devil`.
  2. **No spare type: recolour per npc** (Sol Heredit): `Npc.recolourBody(colours)`,
     `Npc.overrideName(name)`, `Npc.overrideCombatLevel(level)` (new engine API -> rsprot body
     customisation, name change, level change; they persist for players who see the npc later, and
     `NetworkScript.createNpcAvatar` re-sends ones set before the npc was registered). The client
     reads **one colour per recolour source of the npc's type**, so the type must first get every
     colour as a source mapped to itself (`recolours(SOURCES)` in its editor), and the per-npc list
     must be in the same order. The wiki's id "overrideNNNNN" for an echo means Jagex did exactly
     this. Per-npc stats (hitpoints, defence...) are set on the `Npc` fields
     (`baseHitpointsLvl`, `hitpoints`, `defenceLvl`, `baseDefenceLvl`...). **Not yet seen in a real
     client** (the deobfuscated client on disk is older than rev 233).
- **Spare types for the remaining echoes** (same models, checked):

| Echo | Normal type(s) | Spare type(s) |
|------|----------------|---------------|
| Kalphite Queen | `kalphite_queen` (963), `kalphite_flyingqueen` (965) | `clancup_kalphite_queen` (6500), `clancup_kalphite_flyingqueen` (6501) |
| King Black Dragon | `king_dragon` (239) | `deadman_breach_king_black_dragon` (12440), `clancup_king_dragon` (6502) |
| Dagannoth Kings | `dagcave_melee_boss` Rex 2267, `dagcave_magic_boss` Prime 2266, `dagcave_ranged_boss` Supreme 2265 | `deadman_breach_dks_melee/_magic/_range` (12439/12442/12441), `clancup_dagcave_*_boss` (6496-6498) |
| Corrupted Hunllef | `crystal_hunllef_*_hm` (9035-9037, three style forms, transmogged) | none: per npc (mind the transmog: each form needs the same sources) |
| Hespori | `hespori` (8583) | none: per npc |
| Grotesque Guardians | Dusk and Dawn are a type per phase (`gargboss_*`) | none spare (pets are other sizes): per npc |

  Before using a spare, grep the repo (`content`, `tools/spawns`, the drop tables) to be sure it is
  unused, and check its `npc_anims.toml` / `npc_attributes.toml` lines (they come along).

## 4. The code pattern

### Entry and lair
- **An orb in the pack offers the choice** at the normal boss's door: `choice2(normal, false, "<Name>
  (Echo).", true, title = "The echo orb hums. ...")` inside `startDialogue {}` (Cerberus winch,
  Thermy crevice, Colosseum tunnel). The orb is **never used up**. Keep the normal boss's
  requirement (Slayer level...).
- **A lair of its own:** a second `TeamInstanceType` with the same template, registered beside the
  normal one, so a team can have both at once.
- **Subclass the normal director.** Make the normal `WaveDirector` subclass `open` (`protected`
  constructor vals, an open `bossType`/`sitterType`, open hooks: `onBossSpawned`, `onBossDied`,
  `attack`, `wantsMelee`, `onFightTick`, `tickPools`, `endSpecials`...), and write `EchoX :
  NormalX(...)` overriding `instanceType`, the types and the moves. The run class gets nullable echo
  fields or an `echo` state object. Bind it with `bindInstance<EchoX>()` in `IsleOfSoulsModule`.
- **One soft timer runs both lairs:** `normal.tick(player) || echo.tick(player)` (each director
  only knows its own runs; `tick` returns false for the other's player). Logout sweeps both.
- **Leaving must call the right director** (`if (echo.runOf(player) != null) echo.leave(...) else
  normal.leave(...)`), or the run is never swept. Peek/Listen counts add both lairs.
- **Handlers for the echo type:** its own `onAiApPlayer2`/`onAiOpPlayer2` (or none if the fight
  runs itself), retaliate, and death (`die(director)` calling that director's `bossDied`).
- A fight that is all new can run entirely from `retargetExtras` (called every tick while players
  are in) with a `NoMove` type and no engine attack handlers (Thermy). A fight close to the normal
  one reuses the normal flow with hooks (Cerberus).
- **A boss that prays:** subscribe to `NpcHitEvents.ModifyAny` (many scripts already do; fine) to
  read `hit.type` and zero `hit.damage`; show it with `npc.infoProtocol.setHeadIcon(0, 440, index)`
  (0 melee, 1 ranged, 2 magic; `(0, -1, -1)` clears).
- **Inside a minigame** (Sol, and likely Hunllef): a flag on the run (`ColosseumRun.echo`), the run
  skips to the boss, no modifiers/Glory/minigame tasks, and the echo is not counted as the normal
  boss (publish `EchoBossKilled(hero, key)` instead of `NpcDeathEvents.Killed`, so the normal boss's
  kill count, collection log and kill tasks do not move).

### Drops, orb, promise
- `osrs.toml` already has an `Echo <Boss>` table for every echo (the importer's
  `wiki_import.py`), inheriting the normal boss's table plus the uniques. Attach it in `isle.toml`:
  `source = "Echo <Boss>"`, `npcs = ["<echo type>"]`, `attach = true`. Exceptions: `Echo Dagannoth
  Kings` and `Echo Corrupted Hunllef` have **no inherit** (the kings' tables are per king; Hunllef's
  loot is the Gauntlet chest), and Sol/Hunllef rewards come from their chest instead.
  Check the names resolve (the loader warns in `DropDataReport`): `Drygore blowpipe` vs the cache's
  `Drygore blowpipe (empty)`, `Gloves of the Damned` vs `Gloves of the damned`.
- **The orb on the normal boss**, in `isle.toml`: a monster with its own `source` (not the boss's
  name, which would overwrite the source draft the echo inherits from), `npcs = ["<normal awake
  type>"]`, `tertiary = [{ item = "<Region> echo orb", chance = "1/N" }]`, not boosted. Only the
  normal type, so the echo (which inherits) never drops it. Chest bosses put the orb in the chest
  (Sol: every win, unless one is in the pack).
- **The promised unique:** add an `EchoPromise` to `tasks/EchoPromises.kt` (name, echo type, kill
  count varp, "had it" varp, unique, promised kill): `EchoPromiseScript` counts the hero's kills,
  tells the kill count, guarantees the unique on the promised kill (`NpcDropEvents.Modify.guaranteed`)
  and remembers a unique once received. Two uniques (KBD, DKs) need two promises or a small
  extension (Sol's `EchoSolUniques` shows a list with bits). Chest bosses do it in their reward code.

### Tasks
- Add the echo to `EchoBosses.all` in `tasks/LeagueEchoTasks.kt` with the **next bit** (0 Cerberus,
  1 Sol, 2 Thermy, so 3 is next) and its npc type, or `null` if it shares the normal type (then
  publish `EchoBossKilled`). That completes "Kill 1/2/3 unique Echo Bosses" (1790-1792), counts
  "Kill 25/75 Echo Bosses" (1796/1797) and the mastery tasks 7-9.
- Name the echo `<Boss> (Echo)`: `LeagueKillTasks` and the collection log match monsters by name, so
  this keeps the normal boss's kill tasks and kill count clean.
- Raging Echoes' own echo tasks in `docs/raging_echoes_tasks.json` (search the name): add any that fit
  to `LeagueTaskList` **and** the task enum (`IsleOfSoulsTaskEnums`: values are **struct ids**, not
  task ids; next free key after 643).

### Symbols
- New varps go in `.data/symbols/varp.sym` (CRLF lines) and a `VarpBuilder`
  (`build("name") { permanent = true }` for per-player saved data). The echoes use 65125-65133.
  **Next free: 65124 downwards** (check with `awk -F'\t' '$1>=65100' varp.sym`).
- Integration tests cannot see `internal` classes: keep looks/constants in a public object
  (`EchoXLook`) and the editor `internal`.
- In an editor object, vals used by `init` must be declared **above** it (or packCache throws an
  NPE). Reference `.id` (e.g. `seq.id`) works inside an editor's `init`.

## 5. Testing (sandbox only)

- **Never** pack or test against the real `.data`, and never kill java by name: the user's server is
  often running on 43594.
- Sandbox: copy `.data/{cache,symbols,*.key,server.toml}` to `<scratchpad>/sandbox/.data`, and use two init
  scripts (see memory `feedback-testing-and-process-safety`):
  - `pack-init.gradle`: `gradle.projectsEvaluated { allprojects { tasks.matching { it.name ==
    'packCache' || (it.name == 'run' && project.path == ':server:app') }.all { workingDir =
    file('<sandbox>') } } }`
  - `it-init.gradle`: the same for `it.name == 'integration'`, plus `systemProperty
    'junit.jupiter.execution.parallel.enabled', 'false'`.
- **After editing any `.sym` file, copy `.data/symbols/*.sym` into the sandbox again** before
  `packCache` (it reads the sandbox's copy; otherwise "names that are not defined in a .sym file").
- Verify the packed type: decode npc config group 9 from `<sandbox>/.data/cache/game` with
  `tools/cs2/js5.py` (`JS5_CACHE=...`) and the `decode_npc` in `modelcolours.py`: name, models and
  the recolour count.
- With the user's server up, the first test class per JVM fails on the port: add a throwaway
  `A0SacrificialTest` (`@Test fun GameTestState.\`warm up\`() = runGameTest {}`) in the test's package
  and module, and **delete it afterwards**.
- Run with `-I it-init.gradle :content:areas:misc:isle-of-souls:integration --tests "*EchoXTest"
  --no-parallel --continue` (background, ~30 s warm). Then the whole isle suite: it has 3 failures
  that already failed before this work (GauntletPrepTest shards, ZulrahLobbyTest, ZulrahRunTest scales).
- Test gotchas: hits queued with delay 1 land a tick later, so sum damage over a few ticks; other
  monsters in a lair (Thermy's smoke devils) hurt the player, so clear them when asserting exact
  damage; `objRepo.findAll(tile)` objs expose their id as `type`; set saved varps with
  `VarPlayerIntMapSetter.set`; tasks need `LeagueEchoTasks::class` (and `EchoPromiseScript::class`)
  in the injected scripts.
- Finish with `spotlessApply` on the isle module only (check `find ... -mmin -3` that it touched only
  your files), `spotlessCheck`, and compile the integration sources.
- Bash heredocs containing an apostrophe break in this shell: write patch scripts with the Write
  tool and run them; edit CRLF files with byte-safe scripts (`newline=''`).

## 6. Docs and the event wiki
For each echo:
- `docs/isle_of_souls_echo_<boss>.md`: the way in, the look (and its limits), the fight, drops and
  tasks, guesses, what needs packCache, a client checklist (copy the structure of the three done).
- `docs/isle_of_souls_content_plan.md` section 3.4: a short "built" paragraph, and the suggested order.
- The normal boss's doc: a line that the echo is built and the boss now drops the orb.
- `wiki/data/bosses.js`: the boss page's `echo:` entry (name `<Boss> (Echo)`, a paragraph on how it
  differs and its drops). `wiki/data/content.js`: its tracker row (`built: 90`, `doc:`).
- `tools/echo/README.md`: the new map script.
- Memory: a `project-echo-<boss>.md` file and its line in `MEMORY.md`.
- Tell the user: they must run `packCache` themselves (server stopped) and check the colours in the
  client.

## 7. The six left

| Echo | Normal boss | Notes |
|------|-------------|-------|
| **Kalphite Queen** | built (`kalphite/`, `docs/isle_of_souls_kalphite_queen_plan.md`): two forms by transmog | Spares for both forms. The Raging Echoes fight is "significantly different": magic that hits on impact (prayable, drains prayer if not), a piercing punish at range, lightning specials. Many `echo_kalphite_*` effects in the cache. |
| **Dagannoth Kings** | built (`dagannothkings/`, `docs/isle_of_souls_dagannoth_kings.md`) | Three kings with one shared HP pool, a 5-tick cycle, prayers that rotate, spinolyp spines (`echo_dagboss_poison*`, loc `echo_boss_dagboss_poison`), enrage at 350. Deadman/clancup spares for all three (Rex/Prime already recolour 4 pairs). Table has no inherit. Two uniques. |
| **King Black Dragon** | built (`kingblackdragon/`, `docs/isle_of_souls_king_black_dragon.md`) | No melee; six breaths; four echo black dragons at 50% (use the cache's `black_dragon_echokbd`, already recoloured); enrage. Two spares. Two uniques. |
| **Corrupted Hunllef** | built inside the Gauntlet (`gauntlet/`) | Like Sol: skips preparation (starts with perfected gear), chest rewards, needs a Gauntlet completion for the orb. Transmogged style forms with no spare: recolour per npc (each form's type needs the same sources). Effects `echo_hunllef_antiprayer_*`, `crystal_hunllef_crystals_echo_crystals`. |
| **Hespori** | **not built** (only the farming patch and cave: `farm/`, `docs/isle_of_souls_farming_plan.md`) | Build the normal Hespori fight first. Orb rate 1 (guaranteed, not used up); choosing the echo resets the patch. `hespori_*_echo` effects. No spare type. |
| **Grotesque Guardians** | **not built** | Build the normal Guardians first (Slayer Tower roof, brittle key, 75 Slayer). A type per phase, no spares. `leagues_5_gargboss_*` effects, loc `echo_gargboss_fire`. |
