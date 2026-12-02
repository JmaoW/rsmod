# Echo bosses: how to build one

Everything learned building all nine echo bosses (the Grotesque Guardians last, 2026-11-28, see
`isle_of_souls_grotesque_guardians.md`; before them Cerberus, Sol Heredit, Thermonuclear smoke
devil, 2026-11-26/27, Hespori with its normal fight, Corrupted Hunllef, Kalphite Queen and King
Black Dragon, 2026-11-27, Dagannoth Kings, 2026-11-28), written so
each remaining echo can be built in its own session. Read this first, then the doc of the echo closest to yours:

- `isle_of_souls_echo_cerberus.md`: own npc type (a spare cache copy), a fight that reuses the
  normal fight's moves, a team lair entered through the normal boss's door.
- `isle_of_souls_echo_sol.md`: no spare type, so given the echo's models per npc; entered through a minigame
  (the Colosseum), rewards in a chest.
- `isle_of_souls_echo_thermy.md`: own npc type, an entirely new fight in the normal lair.
- `isle_of_souls_hespori.md`: the normal boss and its echo built together; a team cave (personal
  until 2026-11-29) where helpers get their own roll; the
  drops rolled when the dead plant is cleared (not on death); a three-style unique weapon.
- `isle_of_souls_echo_hunllef.md`: inside a minigame (the Gauntlet), given the echo's model per npc across
  transmogged forms, an orb that may be carried into the minigame, a boss that prays against all
  three styles, a special attack that talks to the boss (`SpecialPlayerEvents.PrayerPierced`), a
  unique with a combat-formula passive.
- `isle_of_souls_echo_kalphite_queen.md`: two forms (a transmog) on two spare types, a director
  subclass that reuses the normal molt and death, a special charge bar (`charge_*` headbar),
  ground telegraphs, and a unique weapon built from nothing (loading, its own ranged `Weapon`, a
  formula passive).
- `isle_of_souls_echo_kbd.md`: a spare type, a self-driven fight of tile-aimed breaths (landings,
  lingering ground: electricity and venom pools), a phase at half (immune via `NpcHitEvents.Landing`,
  summoned monsters run by an existing npc script), two uniques promised on one kill, an on-hit
  weapon passive (`MeleeWeapon` + combat mastery echoes) and an armour immunity hooked into shared
  systems.
- `isle_of_souls_echo_dagannoth_kings.md`: three npcs as one boss: a shared HP pool kept in step
  from `NpcHitEvents.Landing`, attack handlers gated by a global tick cycle, rotating triple prayers
  (`NpcHitEvents.ModifyAny`), ground pools lobbed from spinolyps, per-king drops plus one unique roll
  held by an unused npc's table (`EchoDkRewards`, the kill counted with `EchoPromises.countKill`).

## 1. Decisions the user has made

- **Raging Echoes, not the later league.** Every echo is the version from Raging Echoes (Leagues V,
  27 Nov 2024 - 22 Jan 2025): its mechanics, stats and look. Today's wiki pages mostly describe the
  Demonic Pacts league (April 2026) version, with other uniques and changed mechanics. Ignore those.
- **Drops = the cache.** The orb and the uniques are the ones in the rev 233 cache's
  `leagues_echo_bosses` table (they match the Raging Echoes wiki pages), not Demonic Pacts' uniques.
- **Looks = the echo's own model from the cache** (section 3), found 2026-11-28 and used by all
  seven done. Only an echo with no model there is recoloured to match the Raging Echoes picture on the wiki. The shared scheme is a navy/slate/lavender body, cyan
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
14844609, Hespori (Echo) 14844610, Corrupted Hunllef (Echo) 14841218, Kalphite Queen (Echo) 14844608,
King Black Dragon (Echo) 14841220. "Promised kill" = the wiki's "players will always receive X on their Nth kill if they
haven't received one yet".

### Recordings of the real fights (via tsps, 2026-11-30)
tsps (`C:\Users\Jamie\Documents\GitHub\tsps`) builds the **Leagues VI** Echoes, but several of its
fights were measured from public **Leagues V (Raging Echoes, rev 227)** RSProx recordings, which
beat the wiki on timings. Its docs give the measured numbers, and its boss data json the values:
- Kalphite Queen: rsprox 227/95 and 227/96 (40 kills): `docs/echo-kalphite-queen.md`,
  `server/plugins/bosses/data/kalphite-queen.json` `echo`. **Ported to ours 2026-11-30.**
- Dagannoth Kings: rsprox 89 and 86 (155 kills with private captures): the "Echo Dagannoth Kings"
  section of `docs/dagannoth-kings.md` ("Recorded difference" is the Leagues V enraged poison).
  **Ported to ours 2026-11-30**, with the Leagues V enraged poison.
- Grotesque Guardians: rsprox 1754 (Leagues V, 158 Echo kills) exists but tsps built the Leagues VI
  fight from other captures; only its loot was checked against 1754. **Ported to ours 2026-11-30**
  with the user's OK for all of its Leagues VI timings, thresholds and phase-2 damage.
- Corrupted Hunllef: mostly Leagues VI (rsprox 1158); `docs/echo-corrupted-hunllef.md`
  "Recorded differences" lists Leagues V facts (inversion 71%, 19-33; orange tornadoes 17-26).
  **Ported to ours 2026-11-30**, with the user's OK for its Leagues VI timings and patterns.
Read each value's league before using it: tsps follows the Leagues VI wiki where the leagues differ.
**What is left to take, boss by boss (one session each): `isle_of_souls_echo_tsps_updates.md`.**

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
| Dagannoth Kings | `kingly_echoing_orb` (Fremennik echo orb) | 30 | `amulet_of_kings`, `ring_of_kings` 25 | - |
| Grotesque Guardians | `stonebound_echoing_orb` (Morytania echo orb) | 30 | `damned_gloves` 25 | 75 Slayer |
| Corrupted Hunllef | `bestial_echoing_orb` (Tirannwn echo orb) | 15 | `crystal_blessing` 15 | Gauntlet completion |
| (done) King Black Dragon | `draconic_echoing_orb` (Wilderness echo orb) | 30 | `thunder_khopesh`, `thousand_bone_door` (Thousand-dragon ward) 25 | - |
| Hespori | `tangled_echoing_orb` (Kourend echo orb) | 1 | `tangled_lizard_*` (Nature's reprisal) 15 | 65 Farming |
| (done) Kalphite Queen | `queenly_echoing_orb` | 30 | `drygore_blowpipe` 20 | - |
| (done) Cerberus | `infernal_echoing_orb` | 50 | `echo_godsword` (The dogsword) 25 | 91 Slayer |
| (done) Thermy | `explosive_echoing_orb` | 50 | `devils_element` 25 | 93 Slayer |
| (done) Sol Heredit | `solar_echoing_orb` | 1 (guaranteed) | `weapon_of_sol`, `sunlight_cuffs` | - |

**The event's orb rates differ from the cache (2026-11-29):** every normal boss with an orb in
`isle.toml` (Cerberus, Thermy, Kalphite Queen, King Black Dragon, each Dagannoth King, Grotesque
Guardians) drops it at **1 in 10**, and `EchoOrbPromiseScript` (`tasks/EchoOrbPromises.kt`) gives
one on the **10th kill** and every kill after it to a player with none in their pack or bank (the
kill count is the collection log's, per king for the Dagannoth Kings). The Corrupted Hunllef's
Tirannwn orb is **guaranteed** in every Corrupted chest; Sol and Hespori were already guaranteed.
All three skip a player who already has one.

- **There are no echo npc types** (the cache stops at npc 14792; the wiki's echo ids are 15000+),
  **but their models are still there** (section 3).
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

## 3. The look: the echo's own model

The echo npc types were removed from the cache, but their **models were not**: no config uses them,
and they sit in the league 5 block next to the echo effects' models (55516-55717) and the Guardian's
(55746-55789). Each was matched to its normal boss by identical vertex and face counts or by vertex
label groups, and every one has all its label groups moved by the normal boss's stand animation's
frame base, so the normal animations drive it (not yet seen in a client).

| Echo | Echo models | Normal model | Used |
|------|-------------|--------------|------|
| Cerberus | 55567; souls: ranged 55565, magic 55564 (no melee soul) | 29270; 29267, 29268 | boss (souls left normal) |
| King Black Dragon | 55554 (its five parts as one) | 17414 + 17415 + 17429 + 17422 + 17423 | yes |
| Kalphite Queen | crawling 55542, airborne 55544 | 24597 + 24598; 24602 + 24605 + 24606 | yes |
| Thermonuclear smoke devil | 55684 (with crystals); 55682, 55683 (smaller, role unknown) | 36012 | 55684 |
| Hespori | 55530; flowers 55675, 55676 (role unknown) | 36173; 36463 | 55530, 55675 |
| Corrupted Hunllef | 55535; 55536 (cyan, role unknown); death pose 55538 (on the death form since 2026-11-30), 55539 (cyan) | 38595 | 55535 |
| Sol Heredit | 55551 (body, spear and shield as one); 55550 body, 55549 spear, 55552 shield | 52580 + 52582 + 52578 | 55551, 55550 |
| Dagannoth Kings | Rex 55515, Prime 55512, Supreme 55514 (rendered 2026-11-28: 55514 is Supreme, 9941 + 9943) | 9941; 9940 + 9943 + 9942; 9941 + 9943 | yes |
| **Grotesque Guardians** | Dawn 55707, Dusk 55708 / 55709, deaths 55706 / 55710 | 34183, 34187, 34182, 34188 | not built |

- **Find them:** `python -I tools/echo/echo_models.py unused 55300 55900` lists the models no config
  uses; render them with `render.py`, then `echo_models.py match <model>` (same vertex and face counts
  as an npc model) and `echo_models.py fit <seq>=<model>` (how many of its label groups a seq's
  skeleton moves). Use the boss's ready seq for `fit`.
- **A spare type:** `models = CompactableIntArray(intArrayOf(MODEL))` in its `NpcEditor` edit, and no
  recolours. Check the spare type has no cache recolours of its own first (`modelcolours.py`): an
  edit's empty list keeps the cache's, so they would land on the echo model.
- **Per npc** (no spare type): `Npc.customiseBody(models = ...)` sends the models in the client's
  body customisation (the per-npc list replaces the type's whole model list, so keep any part the
  echo model lacks, as Sol keeps his throne). Re-send it after a transmog.

## 3b. Fallback: recolouring (an echo with no model in the cache)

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
  2. **No spare type: recolour per npc**: `Npc.customiseBody(recolours = colours)`,
     `Npc.overrideName(name)`, `Npc.overrideCombatLevel(level)` (new engine API -> rsprot body
     customisation, name change, level change; they persist for players who see the npc later, and
     `NetworkScript.createNpcAvatar` re-sends ones set before the npc was registered). The client
     reads **one colour per recolour source of the npc's type**, so the type must first get every
     colour as a source mapped to itself (`recolours(SOURCES)` in its editor), and the per-npc list
     must be in the same order. The wiki's id "overrideNNNNN" for an echo means Jagex did exactly
     this (Sol and the Hunllef were recoloured this way before their models were found). Per-npc stats (hitpoints, defence...) are set on the `Npc` fields
     (`baseHitpointsLvl`, `hitpoints`, `defenceLvl`, `baseDefenceLvl`...). **Not yet seen in a real
     client** (the deobfuscated client on disk is older than rev 233).
- **Spare types for the remaining echoes** (same models, checked):

| Echo | Normal type(s) | Spare type(s) |
|------|----------------|---------------|
| Kalphite Queen (done) | `kalphite_queen` (963), `kalphite_flyingqueen` (965) | `clancup_kalphite_queen` (6500), `clancup_kalphite_flyingqueen` (6501), used |
| King Black Dragon (done) | `king_dragon` (239) | `clancup_king_dragon` (6502), used; `deadman_breach_king_black_dragon` (12440) is still spare (other stats) |
| Dagannoth Kings | `dagcave_melee_boss` Rex 2267, `dagcave_magic_boss` Prime 2266, `dagcave_ranged_boss` Supreme 2265 | `deadman_breach_dks_melee/_magic/_range` (12439/12442/12441), `clancup_dagcave_*_boss` (6496-6498) |
| Corrupted Hunllef (done) | `crystal_hunllef_*_hm` (9035-9037, three style forms, transmogged) | none: per npc, the same 17 sources on each form, colours re-sent after each transmog |
| Hespori (done) | `hespori` (8583) | `tobquest_hespori` (11192, A Night at the Theatre: its own model 42856, a recoloured copy of the same shape) and its flowers 11193/11194 |
| Grotesque Guardians | Dusk and Dawn are a type per phase (`gargboss_*`) | none spare (pets are other sizes): per npc |

  Before using a spare, grep the repo (`content`, `tools/spawns`, the drop tables) to be sure it is
  unused, and check its `npc_anims.toml` / `npc_attributes.toml` lines (they come along).

## 4. The code pattern

### Entry and lair
- **An orb in the pack offers the choice** at the normal boss's door: `choice2(normal, false, "<Name>
  (Echo).", true, title = "The echo orb hums. ...")` inside `startDialogue {}` (Cerberus winch,
  Thermy crevice, Colosseum tunnel). The orb is **never used up**. Keep the normal boss's
  requirement (Slayer level...).
- **A teammate inside lets the team in without an orb.** Offer the same choice when
  `echo.teamInside(player)` (`WaveDirector`) is true, titled "Your team is facing the Echo. ...",
  so the rest of a team can join a fight one player started (KBD, Cerberus, Kings, Guardians,
  Queen, Thermy). Starting a new Echo lair still needs the orb. Echoes inside a minigame keep the
  minigame's own team run: a teammate joins Sol's run or the Hunllef's with no orb, but only
  before the fight starts (user's call, 2026-11-29). Hespori's cave, which is one per team for
  both fights, joins whatever is going.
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
  (0 melee, 1 ranged, 2 magic, 6 ranged + magic, 7 melee + ranged, 8 melee + magic, 9 all three;
  `(0, -1, -1)` clears). Hits are modified when queued, not when they land.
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
  type>"]`, `tertiary = [{ item = "<Region> echo orb", chance = "1/10" }]` (the event's rate),
  not boosted. Only the normal type, so the echo (which inherits) never drops it. Add the type to
  `EchoOrbPromises.ALL` for the 10th-kill promise. Chest bosses put the orb in the chest (Sol,
  Hunllef: every win, unless one is in the pack or bank).
- **The guaranteed unique:** add an `EchoPromise` to `tasks/EchoPromises.kt` (name, echo type, kill
  count varp, "had it" varp, unique). Every kill guarantees the unique to each player who has not had one
  from the echo yet: the hero through the roll (`EchoPromiseScript` on `NpcDropEvents.Modify`), and everyone
  else who took part (`npc.heroPoints`) through `EchoParticipantRewards` when the echo dies (for the holder
  npcs, `EchoDkRewards` and `EchoGuardianRewards` do it). A unique that comes from a roll sets its "had it"
  varp. Two uniques (KBD, DKs) take `more` on the same promise, each with its own "had it" varp. Chest
  bosses do it in their reward code (Sol: every kill, each member; Hunllef's blessing: every run).

### Tasks
- Add the echo to `EchoBosses.all` in `tasks/LeagueEchoTasks.kt` with the **next bit** (0 Cerberus,
  1 Sol, 2 Thermy, 3 Hespori, 4 Corrupted Hunllef, 5 Kalphite Queen, 6 King Black Dragon, 7
  Dagannoth Kings, 8 Grotesque Guardians, so 9 is next) and its npc type, or `null` if it shares the normal type (then
  publish `EchoBossKilled`). That completes "Kill 1/2/3 unique Echo Bosses" (1790-1792), counts
  "Kill 25/75 Echo Bosses" (1796/1797) and the mastery tasks 7-9.
- Name the echo `<Boss> (Echo)`: `LeagueKillTasks` and the collection log match monsters by name, so
  this keeps the normal boss's kill tasks and kill count clean.
- Raging Echoes' own echo tasks in `docs/raging_echoes_tasks.json` (search the name): add any that fit
  to `LeagueTaskList` **and** the task enum (`IsleOfSoulsTaskEnums`: values are **struct ids**, not
  task ids; next free key after 652). New task structs of the isle's own go in
  `IsleOfSoulsTaskStructs` (next task id 1881, struct 6281).

### Symbols
- New varps go in `.data/symbols/varp.sym` (CRLF lines) and a `VarpBuilder`
  (`build("name") { permanent = true }` for per-player saved data). The echoes use 65115-65133.
  **Next free: 65107 downwards** (65108-65111 are the Grotesque Guardians', 65112-65114 the Dagannoth Kings (Echo)'s) (check with `awk -F'\t' '$1>=65100' varp.sym`).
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
  recolours.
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
- **The test server loads no map locs**, and `placeMapLoc` does not register locs at instance
  coordinates: spawn what a test clicks with `locRepo.add(...)`, and only after a tick in the
  instance (the copy is built as the player arrives and drops what was there). Hespori's test does
  this for the patch.
- The whole isle suite also has a timing-flaky `EchoCerberusRunTest` lava test (36 for 4-5 burns
  once in a full run; it passed on its own).
- A weapon passive that waits in the `WorldQueueList` needs `bind(WorldQueueList::class.java)` as a
  singleton in the test module, or the queue the test adds to is never processed.
- A director that both lands new ground effects and ticks the old ones each tick should tick the
  old first, or a fresh one acts twice on its first tick.
- Finish with `spotlessApply` on the isle module only (check `find ... -mmin -3` that it touched only
  your files), `spotlessCheck`, and compile the integration sources.
- An echo with **no spare type that shares the normal boss's types** (the Grotesque Guardians):
  its deaths must not publish `NpcDeathEvents.Killed` (`deathNoDrops`), or the normal boss's kill
  count, kill tasks and collection log move; roll its table from an unused holder npc instead
  (`EchoGuardianRewards`, like `EchoDkRewards`), and exempt it from rules matched by name
  (`SlayerFinishing.exempt`).
- `placeMapLoc` at a tile where `locDel` removed a map loc counts as removed: put the second loc
  elsewhere. Npc hitpoints regenerate during long tests: assert a small range, not an exact number.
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
- `tools/echo/README.md`: any new script.
- Memory: a `project-echo-<boss>.md` file and its line in `MEMORY.md`.
- Tell the user: they must run `packCache` themselves (server stopped) and check the look in the
  client.

## 7. All built

The last, the **Grotesque Guardians** and their Echo, were built 2026-11-28 with the Slayer Tower
(`isle_of_souls_grotesque_guardians.md`): the normal fight first, then the Echo as per-npc models on
the normal types (no spares), rewards from a holder npc.

Done before it: **Hespori** (2026-11-27, `isle_of_souls_hespori.md`), normal fight and Echo together;
**Corrupted Hunllef** (2026-11-27, `isle_of_souls_echo_hunllef.md`); **Kalphite Queen** (2026-11-27,
`isle_of_souls_echo_kalphite_queen.md`); **King Black Dragon** (2026-11-27, `isle_of_souls_echo_kbd.md`);
**Dagannoth Kings** (2026-11-28, `isle_of_souls_echo_dagannoth_kings.md`).
