# Cerberus (Echo)

Built 2026-11-26, the first echo boss. As decided: every echo boss is the **Raging Echoes** version
(its look and the drops in the cache's `leagues_echo_bosses` table), not the later league's version
on today's wiki page. The fight follows the wiki's "Cerberus (Echo)" page as it stood when Raging
Echoes ended (revision of 22 January 2025).

Code: `content/areas/misc/isle-of-souls/.../cerberus/` (`EchoCerberus.kt`, `EchoCerberusConfigs.kt`,
`tasks/EchoPromises.kt` (the 50th-kill dogsword), and small hooks in `Cerberus.kt`, `CerberusAttacks.kt`,
`CerberusScript.kt`), `tasks/LeagueEchoTasks.kt`. Tests: `EchoCerberusRunTest` (isle integration)
and two cases in the drop-tables module's `OsrsDropDataTest`.

## The way in

- Cerberus drops the **Asgarnia echo orb** (1 in 50, the cache's rate; not boosted by the relics).
- A player carrying the orb who turns a winch (91 Slayer, as for Cerberus) is asked "Which Cerberus
  will you face?": Cerberus, or Cerberus (Echo). The orb is not used up.
- The Echo has a **lair of her own** per team (`cerberus_echo` team instance), the same copy of the
  west lair. A team can have both lairs at once; the portcullis takes you back to the Key Master
  from either. The winch's Peek and the Key Master's Listen count both lairs.

## Her look

- She is made from two unused Cerberus types of the cache, so no new npc ids were needed:
  `deadman_breach_cerberus` (13657) fights, `cerberus_resetting` (5866) sits. Both get the name
  "Cerberus (Echo)" and 30 recolour pairs (`EchoCerberusLook.RECOLOURS`).
- The colours are the Raging Echoes picture from the wiki gallery: dark navy body, indigo on her
  heads and back, cyan eyes, mouths and body patches, dusky purple legs down to magenta feet. Every
  colour of model 29270 is mapped.
- **Limit:** her claws are the same black as her body, so they stay navy (in the picture they are
  magenta). A recolour swaps one colour everywhere on the model, so this can't be fixed without a
  new model.
- Her attacks use the cache's Raging Echoes copies of Cerberus' effects (`league_5_hh_*`,
  `league_5_fire_liquid`, `league_5_cerberus_special_attack_flame`, `league_5_spectre_melee_proj`).
- The souls are Cerberus' own souls (the cache has no echo souls).
- How the colours were found: `tools/echo/modelcolours.py` (a decoder ported from the client's
  `ModelData.java`) lists every face colour of model 29270, and `tools/echo/render.py` draws the
  model before and after the recolour to compare with the wiki picture. `tools/echo/cerberus_map.py`
  makes the map. See `tools/echo/README.md`.

## The fight

Everything outside her moves is Cerberus': she sits until someone walks into the chamber, the
flames go up, she resets when the chamber is empty for 10 ticks, and she sits down again 15 ticks
after she dies.

- **Stats** (wiki): combat 477, 1,620 hitpoints, 275 Attack, Strength, Ranged and Magic, 115
  Defence; stab 50, slash 100, crush 25, magic 100, ranged 100 defence; magic and ranged attack +50;
  water weakness 40%; poison and venom immune; 2,106 Slayer experience; an attack every 6 ticks.
- **Blocks of eight attacks**, one style each: magic, then ranged, then melee, and round again. For
  melee she walks up and bites from next to her target.
- **Lava** on the 4th and 8th attack of each block: two pools land 5 tiles from her target (in two
  of the eight directions) and spread one tile a tick back to where the target stood. The lava
  **stays for the rest of the fight** and burns 12 every tick.
- **Summoned Souls** after the 8th attack of every block (she howls, and her style changes), and
  once more the first time she drops under half her hitpoints: three rows of three souls (a melee,
  a ranged and a magic one in each row, in random order). The front row attacks west to east, then
  the next row, then the back row, 2 ticks apart. A soul hits for 30 unless its style is prayed
  against when it attacks; then it does nothing. **They do not drain prayer.** She keeps attacking
  while they do.

## Drops and rewards

- Her table is osrs.toml's "Echo Cerberus": Cerberus' whole table plus **the dogsword** at 1 in 25
  (fixed rate). She does not drop the orb.
- **The 50th kill** always gives the dogsword to a player who has not had one from her. The count is
  the hero's (the player who gets the drops), in `isle_echo_cerberus_kills`; a dogsword from her is
  remembered in `isle_echo_cerberus_dogsword`. Each kill tells the hero their count.
- The dogsword's special attack (all five godsword specials) was already built.

## Tasks

| Id | Task | Notes |
|----|------|-------|
| 1790 | Kill 1 unique Echo Boss | done by the first Echo kill |
| 1791 / 1792 | Kill 2 / 3 unique Echo Bosses | wait for more echo bosses |
| 1796 / 1797 | Kill 25 / 75 Echo Bosses | counted, shown one at a time |
| mastery 7 | Defeat an Echo Boss | combat mastery task |
| mastery 8 / 9 | Defeat two / three unique Echo Bosses | wait for more echo bosses |

Unique echo bosses are a team counter per boss (`echo_boss_<key>`), or bits in
`isle_count_echo_bosses` for a player with no team. **Add each new echo boss to `EchoBosses.all`**
(in `LeagueEchoTasks.kt`) with the next bit.

## Guesses (the wiki is silent)

- Her standard max hit: **28**, from the npc max hit formula on her 275 Strength (the same formula
  gives Cerberus' real 23). The wiki's "max hit 79" names no attack.
- Lava: 12 a tick, 5 tiles out, spreading a tile a tick; the pools start nearer when the chamber
  ends sooner and stop at walls or at her.
- Souls: rise 3 ticks after her 8th attack, first attack 5 ticks after the howl, 2 ticks apart,
  rows behind her at the back of the chamber (z 1254-1256, x 1239-1241).
- Melee block: a turn waits until she is next to her target.
- Kill count and promise are per hero, not for the whole team.
- The messages ("The echo orb hums...", the winch question, the kill count line).

## Needs `packCache`

- `EchoCerberusNpcEdits`: names, stats, recolours, the sitter's sitting animation.
- `npcs.toml`: `deadman_breach_cerberus` attack type, defences, Slayer experience, immunities,
  weakness.
- `NpcPluginBuilder.recolours` (new): any number of recolour pairs.
- Varps 65129-65133 (`isle_echo_cerberus_*`, `isle_count_echo_*`).

## Client checklist

- [ ] Carrying the orb, a winch asks which Cerberus; without it, it does not.
- [ ] The Echo sits in her lair, recoloured navy, cyan and magenta, and stands up when you walk in.
      Compare her with the wiki picture.
- [ ] Her magic, ranged and melee blocks, with the recoloured balls.
- [ ] Lava: two lines spread towards you and stay; the flame keeps showing on every tile; standing
      in it hurts every tick.
- [ ] Souls: nine in three rows, front row first; praying stops them and drains nothing.
- [ ] Under half hitpoints, souls come once.
- [ ] A kill drops loot at her middle and says your kill count. Kill 50 gives the dogsword.
- [ ] Tasks 1790 and 1796's progress, and mastery task 7.
