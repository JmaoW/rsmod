# Raids against tsps: what we're missing or have wrong (2026-11-30)

I compared our three raids with tsps's source in the local clone (`../tsps`, pulled 2026-11-30):
- CoX: `server/plugins/minigames/cox/`, about 12.6k lines.
- ToB: `tob/`, about 10.3k lines.
- ToA: `toa/`, about 17.4k lines.

Their docs (`docs/chambers-of-xeric.md`, `theatre-of-blood.md`, `tombs-of-amascut.md`) were read too. Their Fractured Archive raid (`tfa/`) isn't compared, since we don't have it.

How to read this:
- **tsps (capture)** means tsps took the value from an rsprox recording.
- **tsps (Wiki)** means the OSRS Wiki.
- **tsps (estimate)** means tsps fitted or guessed it. Those are no better than our guesses.

tsps's own docs say none of their fights were played at full length, apart from ToA's Zebak.

ToA matters most. Our ToA was built 22-29 Oct from an older tsps. On 2 Nov tsps reworked every ToA room against captures and the Wiki (commit `c1d6f59af`, +6.2k/-2.4k lines), and several of our numbers come from the version it replaced.

## Status after the fix pass (2026-11-30, same day)

The user asked for everything below to be fixed except logging back in, ToB boss books, Combat Achievements and the newest party-screen changes. **Done** unless listed here as left.

**Left, and why:**
- **CoX food and potion credit carried on the item.** Our raid food and potions still credit their maker when cooked or mixed. Carrying the maker on the item needs the shared eating and drinking code (the food and herblore modules) to pass the item's vars through, and every storage path to keep them.
- **CoX crab puzzle rework.** It is still our simplified puzzle; tsps's version is also partly guessed.
- **CoX Tekton's guaranteed first dragon warhammer or elder maul special.** It needs a hook in the engine's accuracy roll.
- **ToB scoreboard (363), spectating, escape crystal Configure and Auto-afk, the Mysterious Stranger's first talk, residents' dialogue variants.** These are big pieces, mostly interface or dialogue work that no tsps capture shows (scoreboard, crystal menus).
- **Exit crystals in the CoX puzzle rooms.** My first write-up was wrong: tsps has none there either. Only Mystics gained its Mark of Power.
- **Teleport block** covers the isle's home teleport only. Other teleports (spells, jewellery) are not checked.

**Changed from tsps on purpose:**
- ToB's first-time death warning keeps the real wording except the lines about losing items and logging out, which aren't true on the isle.
- The ToA retrieval chest always says it's empty, since deaths keep items here.
- The CoX Timeboard keeps its records until the server restarts (tsps saves them to a file).
- CoX unclaimed loot still goes to the bank on leaving (our earlier choice; OSRS drops it).

**Needs `packCache`:** new names in `.data/symbols/varp.sym` (65104-65106, ToB records and warning) and `jingle.sym` (250, ToB wave complete). The test sandbox was packed with them.

---

## Top of the list

These have the biggest effect on how the fights play. Each has a source behind it.

| # | Raid | What | Ours | tsps |
| --- | --- | --- | --- | --- |
| 1 | ToA | Wardens core-phase hitpoints | 4,500 × the full raid-level factor (0.4% a level) | 4,500 × (1 + **0.1%** a level) × party: the Wiki's "scaling reduced by 75%", exact over 40 captured fights. At raid level 300 ours is about 9,900 and theirs about 5,850. |
| 2 | ToB | Xarpus starting hitpoints | Starts at 75% of 5,000 (3,750) | Starts at 5,000, which is 75% of its real maximum (6,667). Damage dealt in 11 captured fights adds up to this. Ours is a quarter short. |
| 3 | ToB | Xarpus stare threshold | 25% of max | A third of its hitpoints when it rose (capture, 14 of 14) |
| 4 | ToB | Nylocas supports | 500 hitpoints; each strike takes 0-17 or 0-24 | Each strike takes **exactly 1**. Hitpoints are 130 at five players, +50 for each missing player (330 solo; exact over 16 rooms). Ours fall about 6× faster. |
| 5 | ToB | Nylocas wave pacing | A wave every 4 ticks while under the cap | Captured gaps of 4-16 ticks between waves (Normal adds up to about 226 ticks against our 124) |
| 6 | CoX | Vasa | Heals 1% every 2 ticks while siphoning and keeps it if the crystal dies. Special every 40 ticks. Flat 20-40 blast. | The siphon only shows hitsplats; the heal is one lump at the end, and **nothing if the crystal falls**. The special comes when the 66-67 tick crystal timer runs out (and on waking). It teleports half the party beside him (stunned, prayers blocked 13 ticks); the blast is the total of their hitpoints minus 5 each, shared among those within 4. Defence restores 10% + 1 every 2 ticks while siphoning. Stomp under him for up to 8. |
| 7 | CoX | Guardians' pickaxe multiplier | (50 + Mining / 2) / 100 (about 1.0 at 99) | Wiki: (50 + Mining + pickaxe level, capped at dragon's 61) / 150, which is 1.4 at 99 with a dragon pickaxe |
| 8 | CoX | Vespula's portal | A magic hit of up to 8 on a random raider, even when nobody is attacking it | Wiki and capture: while under attack, drains **3 Prayer** (3 hitpoints with no prayer) from everyone within 8 tiles of its edge, every 2 ticks |
| 9 | ToA | Het's seal stays open | 15 ticks | Strike at T, walls rise at T+25 (capture), so about 23 ticks of mining |
| 10 | ToA | Crondis waterfall refill | 128 − 18 per extra player (3 players: 92) | Capture: 1 player 129, 3: 29, 5: 19, 6: 14, 8: 4 (2 players 79 is an estimate) |

---

## Chambers of Xeric

### Wrong numbers or behaviour

**Vasa Nistirio** (see #6 above). Also wrong or missing on our side:
- Crystals: immune to ranged, a third from magic, and only hittable while he siphons from them ("The crystal is currently invulerable to damage.").
- He takes no damage during his special, with a message.
- Boulders hit the 3x3 round the target tile, with prayer letting a third through. Ours is a direct hit.
- Prayers are blocked for 13 ticks. Ours turns them off once and they can go straight back on.
- Stats restore at 1 per 10 ticks on him and 1 per 9 on the crystals.

**Tekton**:
- **Sparks bug.** Ours lands a spark on a random tile within 1 of the player and only hurts if the player is on exactly that tile, so a still player is hit about 1 time in 9. Wiki: a 3x3.
- Wiki: he goes back to the anvil when nobody is in melee range. Ours walks after the player forever.
- He hits the side in front of him and the side to his right (Wiki). Ours hits one target.
- He stomps anyone under him as he walks.
- He wakes on a 4-tick pulse, with a raider within 4 tiles. Ours wakes as soon as someone walks in.
- The anvil heal is 1% + 1 (capture: 85 at 8,400). Ours is 1%.
- The first dragon warhammer or elder maul special always lands, and failed defence specials still drain (Wiki).
- Stats restore at 1 per 15 ticks.

**Muttadiles**:
- The small one only bites in ours. It should spit (ranged 30) at range.
- The large one's single bite uses **72**. That is the stomp max: Wiki melee 48, ranged 45, magic 23, and the stomp (1.5× melee) hits everyone in melee range. It keeps one ranged style for 3 or more attacks.
- Submerged, it gives each player it sees a 1 in 3 chance of being hit. Ours hits one random player.
- Meat tree (Wiki): 5 × the party's total Woodcutting (at least 100). A chop succeeds 20% at level 1 up to 78% at 99, and takes off (level / 2) −7 to +3. Ours is 10 chunks at 1 in 3, worth 50 points a chunk (tsps estimate: 2 points).
- They walk to the tree to eat and give up after 25 ticks. Ours eat where they stand.
- Tiles differ from tsps's captured ones:
  - Small one: ours (3276,5328)/(3307,5325)/(3344,5323); tsps (3279,5317)/(3311,5317)/(3343,5318).
  - Tendrils: ours z 5314; tsps 5313.
  - Large one, east version: ours x 3336; tsps 3337.

**Vanguards**:
- Each attack is three (Wiki). Melee hits 3 × 18. Ranged and magic hit the target plus two tiles near it. Ours is one hit.
- The balance limit drops to 33.3% **in parties of five or more** (Wiki). Ours uses 33.3% once one has died.
- Out of balance, they should go into their shells:
  - They can't be hurt in their shells; a fatal hit leaves 1 hitpoint.
  - They heal 4 ticks in and stand up 9-13 ticks later, each one spot round, all the same way.
  - Drained stats restore.
- Ours heals them all to full on the same tick and keeps fighting.
- Balance is checked every 2 ticks, with swirl graphics on the healthiest and the lowest from about half the limit.
- Shells trample anyone in their path for 3-6.
- Exit crystal tile: ours (3268,5327); tsps captured (3267,5327).

**Vespula**:
- Portal: see #8.
- Grubs (Wiki 125 hitpoints): a sting drops one to 71 and it loses 1 a tick until it hatches (capture). A blossom heals 30. Ours is 100 hitpoints, 25 a sting, and a blossom heals to full.
- She isn't aggressive. Unprovoked she answers attacks with ranged (poison). Ours gives a 50% chance of a melee sting on any raider.
- Enraged, she stings only raiders in reach, for 5-20 typeless every 3 ticks. Ours stings any raider in the room.
- Soldiers heal Vespula and the portal (17 every 5 ticks), land at 20% and explode 33 ticks later. Ours only fight.
- From 20% she may land each time she's hit, and certainly at 1 hitpoint. Ours lands only at 0 and heals 20%.
- She stomps anyone under her for 2-8.
- The tendrils close when the portal is first hit and hurt anyone passing them. Ours place them at the start, at z 5280; tsps says 5281.
- The portal's fall leaves 2 overload (+), a revitalisation (+) and a prayer enhance (+) on loc 30025. Ours drops nothing.

**Guardians**:
- Pickaxe multiplier: see #7.
- Hitpoints, Wiki: 151 × (1 + team / 2) + average Mining × team. Ours is (151 + average Mining) put through the general scaling.
- Stepping on the gap's far row should get you swept and knocked back a tile, take a hit from each guardian, and give 38 points each. Ours has invisible blockers only.
- Stomp:
  - When: 1 in 4 up close, and always from further off.
  - Area: the 3x3 round the tile in front of the guardian, towards its target.
  - Base: 20.
  - Ours: the target's exact tile, base 15.
- Attack speed 4. Ours is 5.
- Each drops 3-5 of each herb seed, with "The Stone Guardian slain by X dropped seeds for all." Ours drops nothing.

**Lizardman shamans**:
- How many, by scale (Wiki): 2 at 1-4, 3 at 5-9, 4 at 10-14, 5 at 15+. Ours is always 4.
- Max hits (Wiki): ranged 21, melee 31. Ours is 24 and 24.
- Acid blob: 31-39 (Shayzien armour reduces it), poison from 12, a 2-tile reach. Ours is 10-20 on the exact tile, poison 6.
- Jump: 20-25. Ours is 15-25.
- Spawns: 3 that explode for 5-10 by distance on a 5x5. Ours is 1-3 for 5-15 within 1 tile.
- They don't attack until attacked or within 8 tiles (capture). Ours are aggressive from the start.

**Skeletal mystics**:
- How many (Wiki): 3 at 1-2, then one more every 3 up to 12 at 27+. Ours is 3 + size / 2, capped at 6.
- **Vulnerability is missing.** It's a damaging cast, 7 in 20 casts in captures; ours only casts fire.
- Range 10 (Wiki). Ours is 8.
- They aggro at 6 tiles. Ours aggro at once.
- When the last one dies, the travel portals (start, middle, end) appear. Ours has none.

**Great Olm**:
- Spheres: ours are 1 in 8 of standard attacks (tsps estimate: 1 in 20). Praying anything when one is launched turns prayers off and halves Prayer (Wiki); ours lacks that. Ours names the magic sphere "blue"; check the colour word.
- Lightning: bolts run wall to wall across columns 3228-3237, a tile a tick. There are 4 solo, 6 with four players, one more in the last phase. A hit is 5-13 and blocks protection prayers for 5 ticks. Ours hits half the raiders for 15-25.
- Crystal Burst: the crystal grows 3-4 ticks later and shunts whoever is still on it ("The crystal beneath your feet grows..."). Ours is 10-40 on the exact tile.
- Swap: a solo or unpaired player gets a lone tile and a random spot ("you are taken to a random spot"). Ours sends only the message.
- The head can be hurt in the last claw phase; before that it heals whatever is done to it. Ours only lets it be hurt after both last claws fall.
- Powers: all three are used before any repeats. Ours only avoids repeating the last one, which only matters past 8 raiders.
- Acid spray: 7-10 pools solo, 7-15 in big raids; pools last 14-15 ticks; poison from 2. Ours is 8 pools, 16 ticks, poison 4.
- Deep burn: every 8 ticks from landing, and spreading resets the host's count. Ours is every 7 with no reset.
- Crystal bombs: as many as raiders, sometimes one more (capture). Ours is 2 or 3.
- Crystals while it moves: every 2 ticks, one on a raider plus one in each third of the chamber, 16-25 under and 10-16 beside. Ours is 6 volleys 4 ticks apart, on exact tiles only.
- Its first attack is the tick after the first rise and 4 ticks after later ones.
- `skipped` is never set, because the head always faces a zone with players, so the catch-up step never happens.
- A claw hit in the last 4 ticks draws the head its way.
- "The Great Olm rises one final time." isn't in tsps's captures; the last rise has no message.

**Ice demon**:
- The freeze lasts 9 ticks and a new burst renews it (capture). Ours is 3.

**Tightrope**:
- Dispelling the barrier gives 2,000 points (capture). Ours gives 500.

### Missing

- **Exit crystals** in Ice Demon, Thieving, Tightrope, Crabs, Shamans and Mystics. tsps has every room's tiles; ours holds those rooms shut with the passage.
- **Logging back in** puts you back in the raid if it's still going (tsps; Wiki). Ours drops you from the raid.
- **Reload**: the leader can make a new layout before starting.
- Raid-only items dropped when leaving. Stats reset to base when leaving. No teleporting out ("You cannot teleport from the Chambers of Xeric.").
- Points cap per room: 5 × the room's monster hitpoints + 5% (tsps estimate).
- Every monster's own stat-restore rate (Wiki).
- Food and potion maker credit carried on the item. Ours credits at cooking or mixing time.
- Loot:
  - A third of herb rolls come as seeds (Wiki).
  - Unclaimed loot is put on the ground when leaving. Ours banks it, which was our choice.
  - Common table: our points-per-item for several entries don't match tsps's Wiki maxima. In tsps's terms:

    | Item | Ours | tsps |
    | --- | --- | --- |
    | Silver ore | 21,845 | 6,553 |
    | Coal | 21,845 | 6,553 |
    | Saltpetre | 10,922 | 4,681 |
    | Grimy toadflax | 230 | 624 |
    | Grimy irit | 283 | 194 |
    | Grimy avantoe | 452 | 389 |
    | Grimy kwuarm | 392 | 453 |
    | Grimy snapdragon | 116 | 1,560 |

    Our comment already says some of these were "from memory".
- Challenge Timeboard, camera shakes, Combat Achievements.
- Crab puzzle: both sides are simplified. tsps's orbs fizzle at the end of their path and light crystals with the captured timings.

---

## Theatre of Blood

### Wrong numbers or behaviour

- **Xarpus**: see #2 and #3.
  - Exhumed per size, ours against tsps (captured for 2-4): count 8 vs 9 for two; heal 6 vs 8 for five; every 13 vs 12 solo.
  - Absorbed exhumed should raise its stats and poison (tsps estimate: 1.4% each). Ours doesn't.
- **Nylocas**: see #4 and #5.
  - Wave table: we follow the Wiki, which tsps found wrong in three places (16 captured rooms):
    - Wave 7 east is a small melee, not a big one.
    - Wave 28 west's second is `me~mema`, not `me~mera`.
    - Wave 31 west's second is `ra~rame`, not `ra~rama`.
  - Flickers: at 5 and 7 ticks, plus a final change at 26 ticks for waves 16-31. Ours flicker every 4 ticks and have no third change.
  - Each nylocas goes for a set support. Ours picks at random from its lane's supports.
  - Nylocas live 52 ticks. Ours live 50.
  - Vasilias arrives 16-18 ticks after the last nylocas dies. Ours arrives after 3.
- **Bloat**:
  - Flies hit 10-20 (Wiki). Ours rolls 1-20.
  - Flies spread to players those victims can see, up to 6 tiles. Ours only spreads to players beside them.
  - Hands come every 6 ticks, every 4 below 30% (fit), starting when it wakes. Ours is every 5.
  - It turns round 1 time in 10 once able (fit). Ours is 1 in 20.
- **Maiden**:
  - Blood is about 30% (fit, 86 of 276). Ours is 25%.
  - Blackstorm base 36.5. Ours is 36.
  - Trails last 29 ticks (capture). Ours last 40.
  - Two extra splats land round the furthest player. Ours pick any player.
  - Stat drain is (damage + 1) / 5, on the stats of the highest attack bonus.
  - If her last target has fallen she loses the attack and waits 10 ticks.
- **Verzik**:
  - **Anyone** in the party can start her (capture). Ours lets only the leader.
  - P2 blood spell: up to 45 round its target, halved by prayer, healing half the total, used 75% of the time after the 35% call (Mod Ash). Ours is 29.
  - P2 slam: up to 50 with a stun and 3 tiles' knock-back. P2 stomp: up to 80 under her, always hitting.
  - After every third lightning ball there's a 25% chance of another nylocas call, unless an Athanatos is alive.
  - She absorbs the Matomenos still left at the next call.
  - P3 tornado respawns 16 ticks after hitting. Ours is 15.

### Missing

- **Boss books.** tsps added them on 25 Nov: drop tiles and the owner-only 200 ticks are captured.
- Logging back in rejoins your party, in the jail if the fight is on (Wiki). Ours leaves the raid.
- Teleports blocked, except by escape crystal. Ours allows them; teleporting leaves the raid.
- "You have died. Death count: N." and the party line. Completion jingle 250. Personal-best and challenge or overall time lines.
- Scoreboard (363), strategy table (459), MVP, spectating (Abigaila), Combat Achievements, Sinhaza shrouds, escape crystal Configure and Auto-afk, first-time death warning, the Stranger's first talk, residents' dialogue variants.
- Party screen updates from tsps since 23 Nov: reordering members with arrows and leadership hand-over, newest party first, U+00A0 in names.

---

## Tombs of Amascut

### Wrong numbers or behaviour

**Wardens**:
- Core-phase hitpoints: see #1.
- Final-phase slams: every 7 ticks; 5 with Overclocked, 4 with Overclocked 2, 3 with Insanity (captured by invocation). Ours start at 6.
- The P2 shield restores 1% every 5 ticks after 20 untouched (tsps estimate; the Wiki only says it restores). Ours is 5% every 5 ticks after 10, which is much harsher.
- Platform charge: 5/3% a tick passive and 3% an orb (capture). Ours is 1 and 2.
- Ball damage: base 18 (Tumeken) or 12 solo, and 12 a player in a party, split by players near (fit).
- Warden hits through prayer 17% (fit).

**Kephri**:
- Path level speeds up the **fireball's flight** (120, 90, 60 cycles), not her attack speed: she attacks every 6 ticks at every path level (all 44 captures). Ours drops her attack speed to 4.
- Egg fuse 15 ticks. Ours is 16.
- Specials: three autos, then 5 autos between specials, Dung Strike first and then eggs in turn.
- Sleeps last 54 then 51 ticks.
- Swarm trios: every 8th swarm at path 2-3 and every 6th at path 4-5.
- A swarm heals 8-11% of her max (fit).
- The soldier heals every 6 ticks from 8 after spawning. Ours heals every 8.

**Akkha**:
- Ranged and magic max 18 (tsps estimate from his stats; melee stays 22). Ours is 22 for all three.
- Captures show 5 autos before a special under Stay Vigilant (the Wiki says 6). Ours uses 6.
- Trail orbs live 7 ticks. Ours live 8.
- Unstable orbs come in batches of 3-6 after the rework. Ours is a fixed 6.
- Darkness does 2 × the damage factor a tick for 5 ticks.
- Memory gets one more iteration every 2 path levels.

**Het**:
- Seal open: see #9.
- Mining hits every 3 ticks (Wiki and capture). Ours hits every 2.
- Layouts: 3 wall layouts in a fixed cycle (40, 44, 47 walls), each with 4 random sets of fixed mirrors. Ours uses 5 layouts.
- Dirty mirrors at each rise: team size − 2, at most 4 (capture). Ours makes each fixed mirror dirty 50% of the time.
- Orb damage 8-12 × factor (fit). Ours is 5-8. The beam fires 10 ticks after the walls rise, then every 9. Orbs are warned 4 ticks ahead; ours warn 3.
- Pickaxes below rune: ours is always 5-7. The formula gives 14-16 at Mining 99.

**Zebak**:
- Enraged speed 4, 3 or 2 by path level. Ours is always 4.
- Blood barrage 8-11 (Wiki), healing about 66%, or 2× with Arterial Spray. Ours is 3-5 healing 2× always.
- Bite lands 1 tick after the animation. Ours lands after 2.
- A pushed jug rolls 11 tiles (45 captured rolls). Ours rolls 8.
- Acid ramps from 2-6 on the first tick to 2-11.7, remembered for 30 ticks.
- Blood comes first at about 77 ticks, then every 45, then every 8 attacks enraged.

**Crondis**:
- Refill: see #10.
- Trap damage: 4-7 before raid scaling (fit). Ours is 5-13 for acid and 6-14 for spears.
- Crocodiles:
  - Spawn corners: one per two players.
  - Movement: wait 5 ticks, then step every other tick.
  - On the palm: bite every 7 ticks for 3-5 solo (+1.5 or +2 an extra player).
- Filling below half run energy gives 25% more.

**Apmeken**:
- Hazards: warned 30 ticks in, judged 20 later, then warned again 30, 26, 24, 22 ticks after each judgement (capture). Sight passes 22 ticks after the second judgement.
- Missed-fix damage by kind: vents 20, roof 22, corruption 13. Ours is 22 for all.
- Waves: the first comes 16 ticks in, then a check every 2 ticks against how many baboons may be alive. Ours is 6, then 4.
- Volatile blast 17-21 × factor. Thrall hitpoints 2 × factor × party share.
- One pour cures everyone within a tile of the sighted player.

**Ba-Ba**:
- Baboons first come 42 ticks in, then every 150. Ours come every 325.
- Boulderdash: the same 10 sets, every 6 ticks instead of 8. Ours makes 15 sets.
- Slam by rings out: 24, 15, 10, 6 × factor. Boulder collision 14-21 × factor. Banana peel 6 ± 1 × factor. Rock with no cover in a party 24 × factor, half beside one other player.
- Sarcophagi shoot every 3 ticks, 2-3 at a time. Ours shoot every 4, 3 at a time.

**Scabaras**:
- Scarab waves by party size, first and then interval: 1-2 players 33/27; 3: 21/15; 5: 20/14; 6 and 8: 19/13. Ours is 30/10.
- Obelisks have no idle timeout. Ours times out after 5.
- Layout: the west pair is always {memory, obelisks} and the east {lights, addition}, or the reverse (44 of 44). Check ours keeps to that.
- Wrong memory or addition: 4-6 × factor. Rock: 14-15 × factor.

### Missing

- Logging back in (a logout mid-fight counts as a death in a party, and you rejoin). Retrieval chest. Escape crystal (22517).
- Burial chamber scoreboard: the raid summary (482).
- Combat Achievements (51).
- Wardens ready-up count (tsps 25 Nov).
- Party panel Move up/down with leadership hand-over (tsps 26 Nov).
- Keris partisan of the sun's two raid passives (tsps 16 Nov).

---

## Where tsps is no better than us

Treat these as no stronger than our own guesses:
- tsps's own "estimate" values: the Vasa boulder base, Tekton's anvil immunity, the Olm sphere odds, and most Wardens and Ba-Ba damage fits.
- Party-UI contracts. We found tsps wrong before: the ToB 2317 int, the CoX board's 8th field, and the ToA HUD path order.
