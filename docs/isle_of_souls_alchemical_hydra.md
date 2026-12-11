# The Alchemical Hydra on the Isle of Souls

Built 2026-12-04. Code, all under `content/areas/misc/isle-of-souls/.../hydra/` unless noted:
- `AlchemicalHydra.kt`: the team chamber and the whole fight (a `WaveDirector`)
- `HydraFight.kt`: the fight's state, phases, attack count, the hazards' geometry
- `HydraScript.kt`: the door, the run timer, hit rules, the death, kill messages, ring piece order
- `HydraItemsScript.kt`: brimstone ring, lance, boots of brimstone, the Lithkren machinery
  (ferocious gloves), the Hydra slayer helmet, Otto Godblessed (hastae)
- `BonecrusherScript.kt`: the bonecrusher and the bonecrusher necklace
- `KaruulmHeatScript.kt`: the Karuulm Slayer Dungeon's extreme heat
- `HydraConfigs.kt`: references, varps, npc edits
- `tasks/LeagueHydraTasks.kt` (gear tasks); kill tasks in `tasks/LeagueKillTasks.kt`
- The bonecrusher in the Slayer shop: `content/skills/slayer/.../configs/SlayerMasterConfigs.kt`

Tests: `HydraRunTest` (isle integration, 19 cases, all passing in a sandbox on 2026-12-04).

Sources: the OSRS Wiki pages for the Alchemical Hydra (and its Strategies page), the brimstone ring
pieces, Dragon hunter lance, Ferocious gloves, Boots of brimstone, Bonecrusher, Bonecrusher
necklace, Dragonbone necklace, Hydra slayer helmet, Otto Godblessed and Extreme heat. The tsps
plugins (`server/plugins/bosses/alchemicalhydra`, `items/FerociousGloves`, `items/DragonHunterLance`,
`items/BrimstoneRing`, `items/bonecrusher`, `npcs/barbariantraining/Hastae`,
`areas/KaruulmSlayerDungeon`) and `docs/alchemical-hydra.md` supplied the rsprox timings, sounds,
animations and dialogue text.

## What you decided

- Each team gets its own copy of the chamber behind the Alchemical door at the east end of the
  Karuulm Slayer Dungeon. The public `hydraboss` spawn is gone (`underground.toml`, and `npc 8615`
  in `tools/spawns/exclusions.txt`).
- To go in you need 95 Slayer (the real level; boosts don't count). No Slayer task is needed.
- The full tsps fight.
- The extras:
  - league tasks 110-113, 123, 128, 129, 130 and 1069;
  - the item recipes;
  - Karuulm's heat;
  - the Hydra slayer helmet.
- The hasta: a new Otto Godblessed beside the God Wars Dungeon's hole on the Soul Wars island swaps
  a Zamorakian spear for a hasta.
- The ferocious gloves: the Lithkren machinery stands by the Hydra's door.
- The bonecrusher: build it and the necklace, and sell the bonecrusher in the Slayer shop for
  100,000 coins.

## The way in (`HydraScript`)

- **The Alchemical door** (`karuulm_hydra_room_door` and `_m` at 1355,10258-10259; "Open" or
  "Quick-open"):
  - Under 95 Slayer: "You need a Slayer level of 95 to face the Alchemical Hydra."
  - Otherwise the team's chamber opens (template zones 169/1281, 4x5) and you step through onto
    the door's own row.
- **Inside**, the same door says "The door is jammed." while the Hydra lives, and lets you out to
  1354,10259 once it's dead. Teleports always work.
- The old gate (`DungeonGates.hydraDoorUpper/Lower`, a plain two-way door) and its test in
  `DungeonGodWarsTest` were removed.

## The fight (`AlchemicalHydra`, `HydraFight`)

- **Spawn.** It spawns facing west at 1364,10265 (south-west tile) and starts with ranged or magic
  at random. Its first attack comes 2 ticks after it appears.
- **Movement.** It keeps one target. It stays put while the target is within 4 tiles of its 6x6,
  otherwise it walks toward them. It attacks from up to 10 tiles.
- **Attack rate.** One attack every 6 ticks, every 4 when enraged.
- **Attack order.** Three attacks of a style, then the heads sway (3 ticks after the third) and it
  switches. Enraged, it alternates every attack.
- **Specials.** The fourth attack of each phase is its special, then every tenth after.
  - **Poison** (serpentine, enraged): five blobs, the first on the target. Each makes a 3x3 splash
    that poisons and a pool that burns for 13 ticks. While the flame phase's fires still stand,
    the enraged form throws one blob.
  - **Lightning** (electric): a ball onto the room's centre, then four currents that close in on
    the target for 12 ticks. A current that reaches them hits and binds them.
  - **Fire** (flame):
    1. It walks to its spawn tile, turns solid and stuns everyone.
    2. It breathes a 4x8 wall to either side of the target's diagonal.
    3. It sends a tracking fire down that diagonal.
    The fires stand for 56 ticks. Each one burns for 5 every 5 ticks, five times.
- **Phases.**
  - At 75%, 50% and 25% a head falls off and it changes form: serpentine, then electric, then
    flame, then enraged.
  - While it changes it can't be hurt: "The Alchemical Hydra is changing its form."
  - Before it is enraged no hit can kill it. Damage stops at 1 hitpoint (capped as each hit lands)
    and it changes instead.
- **Vents and the shield.**
  - The first three forms start shielded: a hit does a quarter of its damage, with the Wiki's
    "The chemicals are absorbing the damage." message.
  - The vents erupt every 8 ticks. They are judged 2 ticks later and go off at 5.
  - A vent of the phase's colour under it removes the shield and it roars ("The chemicals
    neutralise..."). Any other vent under it empowers it (higher max hits) every eruption.
- **Death** (rsprox):
  1. The enraged death sequence plays.
  2. 3 ticks later its final form appears with its own death sequence.
  3. 7 ticks after that it is gone, and its drops fall at the middle of its 6x6.
  - Everyone in the chamber is told the fight's duration and their personal best (counted from
    its first attack; kept in `isle_hydra_best_ticks`). The hero is told the kill count.
- **Respawn.** It's back 43 ticks after a kill (scaled by the event's respawn speed) for whoever is
  still inside.
- All special hits are typeless, so prayers don't stop them (as in the real game).

## Loot and the ring's pieces

- **Drop table.** It's the drop table's "Alchemical Hydra" (ids 8615-8622). The tail, leather and
  claw drop as parts (`isle.toml`). The ring pieces are boosted by `boosted.toml`.
- **The pieces come in the Wiki's order:** eye, fang, heart, then the eye again.
  - On each kill the two pieces that aren't next are cut to 0 (`NpcDropEvents.Modify`), so only
    the next piece can drop, at its usual rate.
  - Each player's count is in `isle_hydra_ring_pieces`.

## Tasks

| Task | Tier | How it completes |
|---|---|---|
| 110 1 Alchemical Hydra Kill | Hard | `LeagueKillTasks` |
| 111 50 Alchemical Hydra Kills | Hard | `LeagueKillTasks`, varp `isle_count_kill_hydra_50` |
| 112 150 Alchemical Hydra Kills | Hard | `LeagueKillTasks`, varp `isle_count_kill_hydra_150` |
| 113 300 Alchemical Hydra Kills | Elite | `LeagueKillTasks`, varp `isle_count_kill_hydra_300` |
| 123 Equip Boots of Brimstone | Hard | `LeagueHydraTasks` |
| 128 Equip Ferocious Gloves | Hard | `LeagueHydraTasks` |
| 130 Equip a Brimstone Ring | Hard | `LeagueHydraTasks` |
| 129 Equip a Dragon Hunter Lance | Elite | `LeagueHydraTasks` |
| 1069 Equip a Bonecrusher necklace | Elite | `LeagueHydraTasks` |

- 1436 (its Combat Achievements) is left out: the event has no combat achievements.
- The client's task list (`IsleOfSoulsTaskEnums`) has keys 671-679 for structs 5566-5569, 5601,
  5606, 5608, 5607 and 3792.

## Items (`HydraItemsScript`, `BonecrusherScript`)

- **Brimstone ring:**
  - Use any two of the eye, fang and heart on each other, with the third carried.
  - You get the Wiki's warning, then "Proceed with the combination."
- **Dragon hunter lance:**
  - Use the claw on a Zamorakian hasta.
  - You get the two-item warning, then "Proceed with the alchemical combination."
  - A tick later you get the lance, with seq 4462, spotanim 759 and sound 140 (tsps capture 1532).
- **Boots of brimstone:** use a drake's claw on boots of stone. There's no level.
- **Ferocious gloves:**
  - The Lithkren machinery (`ds2_lithkren_vault_machine01_complete`) stands at 1349,10267, in the
    dead end north of the passage to the Hydra's door.
  - "Investigate", or use hydra leather or the gloves on it. You need a hammer.
  - Yes/No, then the smithing animation; 4 ticks later the casting and sound 140 with the machine's
    own animation; 3 ticks after that the swap.
  - It works both ways: leather into gloves, and gloves back into leather.
  - Hydra leather's "Inspect" has its line.
- **Hydra slayer helmet:**
  - Use Alchemical hydra heads on a Slayer helmet or its imbued form, once "Use More Head"
    (unlock 45) is bought.
  - "Disassemble" takes the heads back off.
  - Unlock 45 is now marked as working in `unlocks.tsv`, and `SlayerUnlocks.USE_MORE_HEAD` was
    added.
- **Otto Godblessed** (`brut_otto`, at 2291,2889 facing the God Wars Dungeon's hole):
  - "Talk-to" asks "Can you help me with hastae?" and lists only what you carry.
  - Spear to hasta costs 300,000 coins. Hasta to spear is free. The text is from tsps and the
    transcript.
- **Bonecrusher:**
  - In the inventory, it crushes the bones a kill gives you as the loot lands. Each bone gives half
    its burying experience (no Morytania Diary on the isle). Noted bones are left alone.
  - "Activity" turns it off and on (varobj `bonecrusher_inactive`). "Check" says which.
  - The Slayer shop sells it: 10 in stock, priced from its value, which is now 100,000.
- **Bonecrusher necklace:**
  - Made from a bonecrusher, a dragonbone necklace and a hydra tail, after the Wiki's question.
  - "Dismantle" gives the three back.
  - Worn, it crushes like the bonecrusher. It also gives back each bone's Prayer restore (1 to 5,
    Wiki table), from crushing and from burying.
- **Dragonbone necklace:** worn, it gives the same restore when burying.

## Karuulm's heat (`KaruulmHeatScript`)

- **Where.** On all three levels of the dungeon, west of the Hydra's chamber. The areas are tsps's,
  from the collision map.
- **Damage.** 4 damage every tick.
- **Safe spots.** The entrance chamber where the elevator lands (1303-1320, 10185-10214) is cool.
- **Protection.** Boots of stone, boots of brimstone or granite boots stop it.
- Every player has a once-a-tick soft timer from login. It does nothing outside the dungeon.

## Guesses and gaps

- **Guessed messages.** These have no capture or Wiki line:
  - the boots of brimstone message;
  - the Hydra slayer helmet's three messages;
  - the necklace's dismantle line;
  - Otto's line for a player carrying neither a spear nor a hasta;
  - the bonecrusher's "Uncharge" line.
- **Charges.** The bonecrusher needs no charges on the isle: ectotokens don't exist here.
  "Check" leaves out the count.
- **Otto.** He converts at once: the real one asks for Barbarian Training first and plays a
  cutscene at his anvil.
- **The machine.** It's the 1x1 working form. The real one is a 3x3 multiloc that shows this form
  after Dragon Slayer II, so its model may sit a little off its tile.
- **Heat warning.** The Wiki mentions a warning on leaving the cool chamber without boots. Its text
  isn't recorded anywhere, so none is sent.
- **The 100k price.** The bonecrusher's new 100,000 value also sets its alchemy and sell-back
  prices, as for Ava's accumulator.

## Needs `packCache`

New symbols, hand-added (CRLF):
- **varp.sym:** `isle_count_kill_hydra_50/150/300`, `isle_hydra_ring_pieces`,
  `isle_hydra_best_ticks`
- **timer.sym:** `hydra_tick`, `karuulm_heat`
- **varobj.sym:** `bonecrusher_inactive`
- **synth.sym:** the 12 `hydraextra_*` sounds

Cache edits:
- the Hydra npc edits;
- the Slayer shop stock and the bonecrusher's value;
- the client task enum.

Until it is packed:
- the server won't start (it can't resolve the new names);
- the client won't show the new tasks or the shop item.
