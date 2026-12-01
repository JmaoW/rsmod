# Isle of Souls: audio pass plan

Written 2026-12-01. Nothing here is built yet. Each numbered step is sized for one session.

## Where audio stands today

The engine side is complete: `soundSynth` (one player), `soundArea` (everyone within a radius),
`midiSong` and `midiJingle` all work, and so do the music player (unlocks, fades, the timer, shuffle,
the "Now playing" text) and the audio settings screen. The content uses it unevenly:

- **Player combat** has sounds: weapon swings (weapon params or a default per stance), magic cast and
  hit sounds, and player hit/block sounds by body type and shield or body armour.
- **Monster combat** is silent almost everywhere. `npcs.toml` gives attack, hit and death sounds to
  about 50 of its 12,638 entries, all of them old starter-area monsters (chickens, cows, goblins,
  men and women, rats, frogs). The league's monsters have none unless a boss script sets its own.
- **Area music plays only in Lumbridge.** `MusicAreaScript` starts music from the `music_modern` and
  `music_classic` tables, and the only row is `LumbridgeDbRows.music_modern_lumbridge`. There are
  5 areas in `area.sym` in total. Nowhere on the Isle plays music.
- **Jingles**: only player death, the ToB wave-complete jingle and the air guitar emote play one.
  `jingle.sym` has 4 entries. **Levelling up plays nothing**: no jingle, no sound.
- **Skills with sounds**: woodcutting, mining, fishing, pickpocketing, utility spells.
  **Silent**: firemaking, cooking, smithing, crafting, fletching, herblore, burying bones, agility,
  runecraft, hunter, farming, slayer.
- **League content with sounds**: God Wars, Obor/Bryophyta, most of ToA, parts of ToB, Callisto,
  Total Recall. **Silent apart from player sounds**: CoX, Fight Caves, Inferno, Zulrah, Vorkath, KBD,
  KQ, DKs, Cerberus, Scurrius, Grotesque Guardians, Thermy, the Gauntlet, the Colosseum, the other
  wilderness bosses, Soul Wars, the Brimhaven arena and all the echo bosses.

## The source: tsps

tsps (github.com/RSPSApp/tsps, BSD-2, the licence is already copied in `tools/food/TSPS_LICENSE`)
has done most of this work from rsprox captures of live worlds. These are the files that matter:

| File | What it gives us |
| --- | --- |
| `server/data/definitions/npc-combat-sounds.json` + `docs/npc-combat-sounds.md` | hit/attack/death sounds for 1,013 npc ids, mined from 6,589 recordings (revisions 223-243) |
| `server/data/definitions/music-areas.json` (+ `-classic`) + `server/docs/music.md` | the wiki's music maps, tile by tile: 612 areas, run-length encoded per region and level |
| `server/plugins/interface/SkillLevelUp.plugin.js` | level-up sounds and every skill's two jingle ids |
| `server/plugins/skills/<skill>/` | skill sound ids (all 12 silent skills have some; agility 314 lines, hunter 119, farming 63) |
| `server/plugins/bosses/<boss>/`, `server/plugins/minigames/<name>/` | boss and minigame sounds and music hooks |
| `docs/equipment-sounds.md`, `docs/door-sounds.md`, `docs/special-attack-sounds.md` | captured per-item, per-door and per-special sounds, for step 7's checks |

Fetch with `curl https://raw.githubusercontent.com/RSPSApp/tsps/main/<path>`. Check tsps's git log
before each step, since it changes often.

## The plan

### 1. Monster combat sounds (biggest gain)

**Coverage.** Of the 1,692 attackable npc types we spawn (14,295 spawns), tsps has sounds for 500
types covering 6,471 spawns (45%): 424 have a hit sound, 319 a death sound and 225 an attack sound.
The busiest uncovered ones are monkey archers (189 spawns), poison spiders, shadow beasts, small
spiders, ducks, jungle spiders, rabbits, deadly red spiders, giant spiders, snakes and black
knights.

**Build:**
- `tools/npc-sounds/import_tsps.py`: read the tsps file, turn npc ids into names with
  `.data/symbols/npc.sym` and write `api/cache-enricher/.../npc/npc_sounds.toml`, laid out like
  `npc_anims.toml`. `DefaultNpcCacheEnricher` reads it the same way, and values set in `npcs.toml`
  still win.
- tsps keeps a list of `[sound, delay]` per event, but only 16 npcs have more than one choice and
  49 entries have a delay other than 0. Take the first entry and keep the single param. Add
  `attack_sound_delay` etc. only if a delay turns out to be audible.
- Who hears it, as live does (from the tsps doc): the hit sound goes to the player who hit the
  monster, the attack sound to its target, and the death sound to **every player who damaged it**.
  `NpcDeath` currently plays the death sound only to the killer, so fix that from the hero points.
- Boss scripts that set `NpcAttack.sound` keep their own sound, because it already wins over the
  param.
- **Optional guess layer** (needs your OK): give uncovered monsters the sounds of a covered monster
  with the same ready and walk seqs, the way `derive_anims.py` fills in anims. Write it to a
  separate section so it's easy to take out.
- Tests: an integration test that a hit, an attack and a death on a covered monster send the right
  `SynthSound` to the right players. **Needs packCache.**

### 2. Area music

**Don't model music areas as engine areas.** Engine areas have to be packed by `packCache`, take at
most 5 per key per tier (coordinate, zone, map square), and get ids counting down from 32767. The
wiki's maps have 612 areas, many of them overlapping.

**Build:**
- Import tsps's `music-areas.json` as a server resource (it's generated from the OSRS Wiki's music
  maps). Its track numbers are song archive ids: Harmony is 76, and the Lumbridge row lists the same
  six tracks. Map them to our `music_*` rows in `dbrow.sym` (852 of them) by name.
- `MusicMap.tracksAt(coord)`, decoding a region the first time it's asked for, as tsps does.
  `MusicPlayer.enterArea` then works from a music area rather than an `AreaType`, and runs whenever
  the player's music area changes.
- **Instances already work:** `PlayerAreaProcessor` normalises instance coords back to the copied
  map through `RegionRegistry.normalizeCoords`. So God Wars rooms, raids and lairs built from real
  map chunks play their real tracks. Content built on the Isle itself (the arena hut, the farm) plays
  the Isle's music.
- A per-player override hook for content that changes music by state (boss arrival vs fight, CoX
  floors, Inferno), matching tsps's `getMusicTrack`. It only plays in Area mode.
- Keep the Lumbridge row working, or drop it once the map covers Lumbridge.
- Decision: **Modern maps only** (recommended; Classic is a second file and easy to add later).
- No packCache, as long as every track already has a row.

### 3. Level-up jingles and sounds (small, quick)

- Add the jingles to `jingle.sym`: each skill's pair from `SkillLevelUp.plugin.js` (Attack 29/30,
  Defence 37/38 ... Farming 10/11, Agility 28 only; Hitpoints and Strength switch at 50,
  Construction every 10th level, Hunter by odd/even) and combat 299.
- Play two area sounds at the player, radius 1: 2396, then 2384 after a 25-cycle delay. Then the
  jingle: the "unlocks" one when the level unlocks something, otherwise the plain one. For the
  event, use the plain one unless we have unlock data.
- Hook it into the existing `onAdvanceStat` in `LeagueEventScript` (only one handler per event is
  allowed). A combat level change plays 299.
- **Needs packCache** (jingle.sym).

### 4. Skill sounds (two sessions)

Port the sound calls from each tsps skill folder into our modules:

- **4a**: firemaking, cooking, smithing, crafting, fletching, herblore, burying bones.
- **4b**: agility (courses, shortcuts, the Brimhaven arena), runecraft, hunter, farming.

Name the sounds in `synth.sym`. **Needs packCache.**

### 5. Boss and minigame sounds (two or three sessions)

Where tsps has sounds and ours are silent, ordered by how much tsps has:

- **5a, raids**: CoX (271 tsps sound lines), then fill the gaps in ToA (207) and ToB (70) against
  what we already play.
- **5b, bosses**: Vorkath (43), Scurrius (38), the Gauntlet (31), DKs (21), Zulrah (21),
  Thermy (17), the Inferno (16), Grotesque Guardians (13), KQ (12), the other wilderness bosses
  (12), the giant lairs (11).
- **5c, minigames**: Soul Wars (21), the Brimhaven arena (49).

tsps has nothing for Cerberus, KBD, the Fight Caves or the Colosseum, so those get step 1's monster
sounds only. Echo bosses reuse the sounds of the boss they're based on. **Needs packCache** for new
`synth.sym` names.

### 6. Monster sounds tsps doesn't cover

What's left after step 1 (and the guess layer, if you take it). Use the boss-plugin sounds in
step 5, then the captures index, and hand-pick from synth names last. List what's still silent
in this doc.

### 7. Small checks

- Equipment sounds: we read `equipment_sound` and fall back to a single default. tsps has 699
  captured items plus per-type rules (`equipment-sounds.json`). Compare the two and import.
- Door sounds against `docs/door-sounds.md`, and special attack sounds against
  `docs/special-attack-sounds.md`.
- League task completion: check whether live plays a sound or jingle there. We play none.

## Recommended order

1, 3, 2, then 4a/4b and 5a-5c in any order, then 6 and 7. Steps 1, 2 and 3 touch different files,
so they can run in parallel sessions. Steps 4 and 5 share `synth.sym`, so give each session its own
lines and pack once at the end.

## Verification

Tests can check the packets (`SynthSound`, `MidiSong`, `MidiJingle`) and who receives them. Whether
a sound is actually right can only be heard in the client, so every step ends with a short list of
things to listen for there.

## Status (2026-12-01, end of first pass)

Built, compiled, packed in a sandbox, server loads (393 scripts); NOT unit/integration tested and NOT heard in the client. Needs `packCache` (jingle.sym, synth.sym, npc_sounds.toml).

- Step 1 monsters: `tools/npc-sounds/import_tsps.py` -> `npc_sounds.toml` (captured + `guessed_*` sections, delete those to drop guesses); death sound goes to every damager (`NpcDeath`).
- Step 2 area music: `MusicMap` (tsps wiki map, `tools/music/convert_music_areas.py`), checked each cycle in `MusicTimerScript`; old dbtable/AreaType path removed. Boss override hook NOT built.
- Step 3: `LevelUpFx` (2 sounds + jingle), league task jingle 283 in `LeagueEventScript`.
- Step 4 (partial): firemaking light, cooking, bury bones, smelting, potion mix, herb clean.
- Equipment sounds: already covered (2,307 items; WearposChange plays on wear and remove).
- NOT done: boss/raid-specific sounds, doors, special attacks, smithing anvil, crafting, fletching, agility, hunter, farming, runecraft, slayer.

### Boss sounds added (second pass)
`event/BossSynths.kt` + `synth.sym` names: Vorkath (melee, ranged/magic, fire/venom/prayer breaths, ice), Zulrah (ranged, magic, cloud spit, snakeling orb), Scurrius (ranged, magic, stomp x2, rat summon), Dagannoth Prime's cast (sound 213). Only the first launch sound of each attack is played; tsps's follow-up/impact sounds, Vorkath wake/acid/spawn, Zulrah tail/rise and Scurrius debris are left out. Still silent beyond the generic monster sounds: the raids, Inferno, Gauntlet, KQ, Thermy, Guardians, wilderness bosses, all Echoes (their ids sit in tsps data files). Needs packCache (synth.sym).

### Special attacks, skills and doors (third pass)
- **Special attacks**: `SpecialSounds.kt` in the special-attacks module sets a weapon-to-sound table
  from tsps's `special-attack-sounds.md` (godswords, dragon and burning claws, rune claws, dragon
  scimitar/halberd/warhammer/dagger/longsword/mace/spear, granite maul, bludgeon, whips and
  tentacle, anchor, brine sabre, magic longbow/shortbow, Excalibur, Armadyl crossbow, Emberlight,
  Voidwaker, rune thrownaxe, blowpipe's second sound). `SpecialAttackRegistry.playSounds` plays them
  after the special succeeds, from `PlayerCommons`. All are private to the attacker (live sends some
  as area sounds), and the normal swing sound still plays too. Left out: Seercull (not registered),
  Noxious halberd, Fang and Tonalztics (tsps marks them unverified), Dark bow/battleaxe/axe (already
  play their own).
- **Skills**: crafting (gem cutting, glassblowing, spinning, weaving, pottery wheel, furnace/oven, by
  recipe animation), runecrafting, crossbow limbs, hunter bird/box/net/deadfall laying and trap going
  off. Anvil smithing and fletching cutting need nothing, since their animations carry the sound in
  the cache (tsps says so). Not done: agility (tsps sounds are per course step, ours are simplified),
  farming, slayer, pitfalls, birdhouses, impling catching, prayer toggle sounds.
- **Doors**: nothing to port. tsps's door sounds are per-door overrides for Darkmeyer, Neitiznot,
  Jatizso, Arceuus and the Goblin outpost; none of those doors are in our door system, which has
  plain doors (62/60) and the nicedoor pair already.
- New `synth.sym` names (needs packCache): see the git diff; ids 800, 2520, 2528, 2533, 2534, 2536,
  2537, 2539-2541, 2544, 2545, 2713, 2715, 3473, 3481, 3869, 3892, 4138, 4140, 4141, 5027, 6182,
  9316, 9319-9321 (specials), 2587, 2588, 2590, 2710, 2724, 2922 (skills), 739, 2627, 2631, 2636,
  2637, 2644-2646, 2652 (hunter).

### Boss sounds added (fourth pass)
All in `event/BossSynths.kt`, played as `NpcAttack.sound` (launch sound to the target) unless noted:
Jad in the Fight Caves and the Inferno (melee, ranged, magic launch), Thermonuclear smoke devil, Kalphite Queen Echo (jaws, claws, spine, orb cast + impact to the target, lightning impact), Grotesque Guardians (bell, rockfall area sound, stun), Corrupted Hunllef Echo (ranged, magic, prayer disable, inversion, with tsps's delays), CoX (Olm magic/ranged, Vanguards, Muttadiles, Guardians, Shamans, Mystics, Vespula sting). Left out: Echo Thermy spawn/pool/orb sounds, KQ molt and special, Guardians Echo, normal Hunllef, wilderness bosses and giant lairs (tsps has nothing beyond what we already play), Tekton, Vasa, Ice demon, Crabs, Tightrope and the other CoX room sounds, Inferno monsters other than Jad, ToA and ToB gaps, Soul Wars, the Brimhaven arena. New names need packCache.

### Everything tsps has (fifth pass, 2026-12-01)
Each area has a generated sound object (`event/*Synths.kt`, or in the skill's own `configs`) built from a table of tsps ids; names for ids that had none are `<group>_<name>` in `synth.sym`. Needs packCache. Nothing is tested or heard.

**Added:** CoX (every room: Tekton, Vasa, Ice demon, Muttadiles, Vanguards, Vespula, Guardians, Shamans, Mystics, Crabs, Tightrope, Thieving, Scavengers, Olm, resource gathering, raid enter/leave, herb cleaning, room-complete crystals), ToA (Zebak, Het, Apmeken, Crondis, Scabaras, Akkha, Ba-Ba, Kephri, invocation board), ToB (Bloat, Nylocas, Xarpus, Verzik), Vorkath (every launch/impact/special/wake), Zulrah (impacts, clouds, snakelings, rise, tail), Scurrius (impacts, debris, eating, climb), Dagannoth Kings (and Echo), Thermy Echo, KQ Echo, Grotesque Guardians Echo, Corrupted Hunllef Echo, Gauntlet gathering, Hespori, Cerberus Echo howl/spit, Bryophyta impact, Jad, Brimhaven arena (obstacles, traps, falls), farming, hunter (traps, pitfalls, nets, birdhouses), runecrafting abyss, wine, fletching/bolt tips, special attacks.

**Guesses and approximations to check in game:**
- Special attacks, Vorkath, KQ, Thermy and the wildernesss/giant lairs play their sounds only to the attacker or the target. Live sends many as area sounds (tsps ranges are in the tables).
- CoX Mystics' landing sound plays 80 cycles after the cast, not by distance; Vanguards' first impact 60 cycles. CoX poison-chest sound 2138 is used for bat chests (`thieving_unknown`).
- Tightrope crossing, ledges, monkey bars, hand holds and logs play one sound per tile in tsps; here they play on fixed delays (tile counts vary), and the arena sounds are shared with any other shortcut of that kind.
- ToB Bloat flies use a random one of tsps's six sounds per target.
- Brimhaven Saw edges use the spinning-blades jump sound (1377); timed Blade hits use 1376.
- Supreme's normal attack plays 227 (tsps calls it an impact sound) at launch.
- Farming: bin open/close, scarecrow, fill-can, crystal tree shatter and Hespori harvest sounds exist but are not placed.

**tsps has these, not placed:** CoX Ice demon icefiends (531/532), crab bursts (1294/223), Muttadiles tendrils (3728), Scavengers climb (2451), sleeping beast snore (869), Olm burn (585) and swap pairing; ToA Zebak hit (6590) and crocodile death (387), Scabaras memory done (6549); Vorkath ice impact (168); Cerberus souls gone (274); Agility saw proximity (1386); Hunter broav bait, herbiboar and impling release (7870) and miss (1999); Soul Wars (no module here); Prayer ash scatter (2444, the ash module has no scatter hook); the Smithing superheat fail.
