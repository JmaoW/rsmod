# Cerberus on the Isle of Souls

Built 2026-11-25. Code: `content/areas/misc/isle-of-souls/.../cerberus/` and
`tasks/LeagueCerberusTasks.kt`. Tests: `CerberusRunTest` (isle integration) and one case in the
drop-tables module's `OsrsDropDataTest`.

## What you decided

- Each team fights in its own copy of a lair (like the King Black Dragon, the Dagannoth Kings and
  Vorkath).
- The full fight from the wiki.
- The crystal boots, the smouldering stone tools, the league tasks, the Hellpuppy and the Key Master
  are all in.
- Echo Cerberus is left for later, with the other echo bosses. *(Built 2026-11-26: see
  `isle_of_souls_echo_cerberus.md`. Cerberus now drops the Asgarnia echo orb, 1 in 10 (always by
  the 10th kill), and a winch
  asks a player carrying it which Cerberus to face.)*

## The way in

1. **Taverley Dungeon.** The real cave in the hellhound area (2874, 9846-9848) leads to the
   Key Master's room. To go back, crawl through the cave in that room (1309-1311, 1236).
2. **The Key Master's room** is the real map, shared by everyone. Nothing is needed to get in. The
   Key Master stands at (1310, 1251), placed by the script because the map's spawn list leaves him
   out. He has two options:
   - **Talk-to**: a short version of his story from the wiki, written in our own words, not the
     transcript.
   - **Listen**: says how many of your team are in your lair.
3. **The winches.** Each of the three iron winches (1291,1254; 1307,1269; 1328,1254) has two
   options:
   - **Turn**: needs 91 Slayer (boosts count) but no Slayer task, as in Raging Echoes. It takes the
     team into its lair.
   - **Peek**: counts your team inside.
   All three winches lead to the same lair: the west one, copied as zones 152/152, 6x6.
4. **Inside.** You arrive at the south end of the passage (1240, 1227). The portcullis behind you
   ("Exit") takes you back to the Key Master.
5. **The Key master teleport** (her drop): "Teleport" uses one scroll and takes you to the Key Master.

## The fight (`Cerberus.kt`, `CerberusAttacks.kt`)

- **Waking and resetting.**
  - She sits and cannot be attacked until a player steps into the chamber
    (x 1231-1249, z 1243-1256).
  - She then stands up (3 ticks) and the flames go up across the passage, on the row z 1242.
  - Passing the flames ("Pass" or "Quick Pass") takes you across and burns you for 5.
  - If nobody is in the chamber for 10 ticks, she sits back down with full hitpoints and the flames
    go down.
- **Standard attacks.** She attacks every 6 ticks, from up to 10 tiles away, and walks after her
  target. Her ranged and magic attacks hit up to 23 and are blocked by prayer. From next to her
  target she can bite too (stab, 23).
- **Pattern.** The order of her moves is in `Cerberus.nextMove`:
  - Her first attack, and every tenth after it, is the **triple**: magic, then ranged 2 ticks later,
    then a bite 2 ticks after that. The bite reaches you at any distance.
  - Under 400 hitpoints, every seventh attack is **Summoned Souls**. She howls, and three souls rise
    behind her in random order. They attack her target west to east, 2 ticks apart.
    - Praying against a soul's style drains 30 prayer instead of dealing damage. A spectral spirit
      shield halves the drain.
    - Not praying takes 30 damage, or 22 with an elysian spirit shield. Eating before it lands does
      not save you.
  - Under 200 hitpoints, every fifth attack is **lava**. She growls and spits three pools: one on
    her target and two at random on the chamber floor.
    - A pool hits for 10 when it lands, then 15 every second tick for 10 ticks.
    - The burn follows the wiki's dragonfire table (`Breath.CerberusLava`): an anti-dragon shield or
      a regular antifire brings it to 12, a super antifire to 11.
  - When two specials fall on the same attack, the triple wins, then the souls. A souls or lava
    turn has a 1 in 10 chance of being a standard attack instead.
- **Death.**
  - The drops fall at her middle. The flames, souls and pools go.
  - She sits down again 15 ticks later (scaled by the event's respawn speed).
  - Everyone in the chamber gets "Defeat Cerberus Before She Summons Souls" if her souls never came
    out in that fight.

## Items (`CerberusItemsScript.kt`)

- **Crystal boots.** Use a crystal on its boots:
  - primordial crystal on dragon boots
  - pegasian crystal on ranger boots
  - eternal crystal on infinity boots

  This needs 60 Magic and 60 Runecraft (no boosts) and gives 200 experience in each.
- **Infernal tools.** Use the smouldering stone on a dragon tool, no boosts. It gives 200 experience
  in the tool's skill and 350 in the other, and the tool starts with 5,000 charges:
  - axe: 61 Woodcutting and 85 Firemaking
  - pickaxe: 61 Mining and 85 Smithing
  - harpoon: 75 Fishing and 85 Cooking

## Infernal tools (`InfernalTools.kt`, `InfernalToolEffects.kt`)

- **Charges.** Kept in the item's own var (`charges_16383`, bits 0-13), so they travel with it. A
  charged tool with nothing stored counts as full (one spawned or dropped as the charged item).
- **Burning.** While a charged tool is wielded or carried, each log, ore or fish it gathers has a 1/3
  chance to go, spending a charge:
  - axe: half the Firemaking experience of the logs, no Firemaking level needed. Logs that
    `Firemaking.logXp` doesn't know are kept.
  - pickaxe: the wiki's Smithing table (copper and tin 3.6, blurite 4, iron and silver 5.5, coal 6,
    gold 9, mithril 12, adamantite 18.75, runite 25). Clay, amethyst and gems are kept.
  - harpoon: half the Cooking experience, only for fish caught with a harpoon (`CatchRoll.harpoon`).
- **Running out.** The last charge turns it into the uncharged form, with a red message. The
  uncharged form works like the dragon tool. The uncharged axe was not an axe here before, so it is
  now in `WoodcuttingAxes` and every rate enum.
- **Recharging.** A smouldering stone or the dragon tool on either form adds 5,000 charges at any
  time (the 14 October 2026 update), up to 16,383. It needs the same levels and gives the same
  experience as making the tool.
- **Check / Toggle.** The rev 233 cache has only Check (3rd option of a charged tool). Toggle (the
  same 2026 update) is added: the 4th option of a charged tool, the 3rd of an uncharged one, and the
  worn options to match (`InfernalToolEdits`). The switch is bit 14 of the item var
  (`infernal_burn_off`, varobj 65525).
- **Relics first.** `LeagueGatheringRelics` hands each roll to `InfernalToolEffects` after its own
  relic logic, so Power Miner's auto-smelt, Lumberjack's auto-burn or auto-fletch and Animal
  Wrangler's auto-cook win (full experience, no charge spent).
- **Skill hooks.** `Mining.MineRoll` and `Fishing.CatchRoll` got a `consume` flag (Woodcutting's
  `CutRoll` already had one), and `CatchRoll.harpoon` says whether the catch was with a harpoon.
- **Guesses.** Every message's wording; recharge experience in Smithing/Cooking (the wiki says
  Firemaking on all three pages, which looks copied from the axe page); the 16,383 cap; iron's 5.5
  (the wiki's own cost column uses 6.25). The tool only needs to be carried, not be the one in use.
- **Not built.** Unsmeltable rocks giving experience "by the level of the rock"; the Pyromancer
  outfit bonus (no outfit in the league); Wilderness death conversion to coins.

## Drops

- The table is the wiki's, from `osrs.toml`. It includes the Hellpuppy (1/3000) and the jar of souls
  (1/2000) as tertiary drops.
- **Boost fix.** The generated `boosted.toml` lists her crystals as "Primordial", "Pegasian crystals"
  and "Eternal boots". None of those match an item she drops, so until now only her smouldering
  stone was boosted. `isle.toml` now boosts the three crystals by their real names.
- The pet system turns a Hellpuppy drop into the pet, as it does for every other pet.

## Tasks

| Id | Task | Tier |
|----|------|------|
| 807 | Defeat Cerberus | Hard |
| 1392 / 1393 | Defeat Cerberus 50 / 150 times | Hard |
| 1394 | Defeat Cerberus 300 times | Elite |
| 799 | Equip Some Primordial, Pegasian or Eternal Boots | Elite |
| 767 | Equip an Infernal Tool | Elite |
| 1872 | Defeat Cerberus Before She Summons Souls (the isle's own, struct 6272) | Elite |

## Guesses (tune in the companion objects)

- **Where things are.** The flames' row (z 1242) and the soul spots (the wiki's map, the back row).
- **Timings.**
  - Her first attack comes 2 ticks after she stands up.
  - The first soul attacks 5 ticks after the howl, and the souls linger 4 ticks after the last
    attack.
  - She resets after 10 empty ticks.
  - The lava burns for 10 ticks.
- **Attack range** is 10 tiles. The wiki only says she attacks "from a greater distance".
- **Standard style.** Next to her target she picks bite, ranged or magic at random. Further away she
  picks ranged or magic.
- **Graphics.** The ranged and magic souls borrow Cerberus' own projectiles, because the cache names
  only the melee soul's projectile. A pool is one spotanim (`cerberus_special_attack_flame`) when it
  lands.
- **Prayer timing.** Protection prayers against her standard attacks are checked when the hit lands,
  as in the rest of the engine. The wiki says they count when the attack is launched. A soul's
  prayer check is made when it attacks, as the wiki says.

## Needs `packCache`

- `npcs.toml`: her stab attack type, 690 Slayer experience, defences, the venom and poison immunity,
  and her water weakness.
- `CerberusNpcEdits`: her chase, attack range and hero slots, and the sitting Cerberus and the souls
  set to stand still.
- `timer.sym` 38 `cerberus_tick`.
- Varps 65161-65159 `isle_count_kill_cerberus_*`.
- Struct 6272 `isle_task_cerberus_before_souls`.
- Task enum keys 579-585.
- `InfernalToolEdits`: Check/Toggle options on the infernal tools; `varobj.sym` 65525
  `infernal_burn_off`.
- `WoodcuttingAxes` / `WoodcuttingRates`: the uncharged infernal axe as an axe.

`tools/spawns/exclusions.txt` now drops `cerberus_sitting` (5863), and the three real-lair spawns
were taken out of `surface.toml`.

## Client checklist

- [ ] Crawl in from the Taverley Dungeon's hellhound area; the Key Master is there; Talk-to and
      Listen work.
- [ ] A winch with under 91 Slayer is refused. At 91 it takes you to the passage, with Cerberus
      sitting.
- [ ] She stands up when you step into the chamber, and the flames appear behind you.
- [ ] Check the animations: stand-up, bite, ranged, magic, howl, the lava spit, death. Check that
      the projectiles look right.
- [ ] Souls: three rise behind her, attack in order and leave saying their lines. Check the prayer
      drain and the 30 damage.
- [ ] Lava: three pools, one under you. Check the damage while standing in them.
- [ ] Passing the flames burns for 5.
- [ ] Leave the chamber and she sits down again with full hitpoints.
- [ ] A kill drops loot at her middle and counts the tasks. She sits down again about 9 seconds
      later.
- [ ] Crystal boots and infernal tools can be made; the equip tasks complete.
- [ ] Infernal tools: Check and Toggle show in the inventory and when worn; logs, ore and fish get
      burnt now and then with a message and experience; an uncharged axe still chops.
- [ ] Your team's lair is separate from another team's.
