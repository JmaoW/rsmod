# Thermonuclear smoke devil (Echo)

Built 2026-11-27, the third echo boss (after Cerberus and Sol Heredit). The Raging Echoes version:
the wiki's "Thermonuclear smoke devil (Echo)" page as it stood at the league's end (revision of 30
January 2025, its "Fight overview"), and the Raging Echoes picture in the page's gallery for its
colours. The later league's version (a 3x3 boss, Thorns, other numbers) is not used.

Code: `content/areas/misc/isle-of-souls/.../smokedevil/` (`EchoThermy.kt`, `EchoThermyConfigs.kt`,
hooks in `Thermy.kt`, `ThermyScript.kt`, `ThermyConfigs.kt`), `tasks/EchoPromises.kt` (shared with
Cerberus (Echo) now), `tasks/LeagueEchoTasks.kt`. Tests: `EchoThermyTest` (8) and one case in the
drop-tables module's `OsrsDropDataTest`. Model: found with `tools/echo/echo_models.py`.

## The way in

- The Thermonuclear smoke devil drops the **Kandarin echo orb** (1 in 10 and always by the 10th kill to a player who has none (the event's rate, 2026-11-29; the cache's is 1 in 50); not boosted.
- A player carrying it who uses the crevice (93 Slayer, as for the boss) is asked "What will you
  face?": the Thermonuclear smoke devil, or its Echo. The orb is not used up.
- The Echo has a **lair of its own** per team (`thermonuclear_smoke_devil_echo`), the same room with
  the same smoke and four smoke devils. Peek counts both lairs.

## Its look

- Made from the cache's unused Deadman Thermonuclear smoke devil (model 36012), renamed and given
  the Echo's own model from Raging Echoes, 55684, which the cache still has though no npc uses it:
  the smoke devil in slate, cyan and magenta with cyan crystals added, on its skeleton (2026-11-28;
  it replaced 21 recolour pairs). Two smaller models on the same skeleton (55682, 55683) are not
  used: what they were for is not known.
- Its attacks are the cache's Raging Echoes effects: the "lore dust devil" ranged, magic and
  special projectiles, and the smoke devil "pools" (spawn, glow, used up, shield) for the resonance
  tiles. Its charge and launch are `lore_dust_devil_attack_special_01/02`.

## The fight

- **Stats** (wiki): combat 602, 1,200 hitpoints, 230 Attack, 220 Strength, 324 Defence, 15 Magic,
  387 Ranged; stab 11, slash 4, crush 9, magic 800, ranged 900 defence; poison and venom immune.
  Its air weakness and Slayer experience are the normal boss's (the wiki's page gives none).
- It is **aggressive and stands still**. 8 ticks after it appears it raises a **ring of 12
  resonance tiles**, a group of three on each side, one tile out from it.
- **Twelve orbs** in four groups of three at its target (the nearest player): ranged ranged ranged,
  magic magic magic, and again. Below half its hitpoints every group is magic-ranged-magic or
  ranged-magic-ranged, whichever its first orb after that is, for the rest of the fight.
- An orb is worked out **as it lands**: nothing on a resonance tile with the right protection
  prayer, half on a tile with the wrong prayer or none, all of it off a tile whatever the prayer.
  The tile an orb lands on is used up.
- **The special** after the twelfth orb: it charges for 6 ticks, then blasts every player in the
  lair with typeless damage worked out as it lets go: 130 under it, 13 less for each tile away,
  never under 8 (the wiki: 8 at the edge).
- After the special it **prays against the style of the last attack on it** (a hit of 0 counts)
  for the next 12 orbs, with the overhead icon; hits of that style do nothing. Then the ring comes
  back and the cycle starts again.

## Drops and tasks

- Its table is osrs.toml's "Echo Thermonuclear smoke devil": the boss's table plus the **devil's
  element** at 1 in 25 (fixed rate). It does not drop the orb.
- **The 50th kill** always gives the devil's element to a player who has not had one
  (`isle_echo_thermy_kills`, `isle_echo_thermy_element`). The promise code is shared with Cerberus
  (Echo) in `tasks/EchoPromises.kt`; add each echo boss with a table there.
- It is the third unique echo boss, so "Kill 3 unique Echo Bosses" and mastery task 9 can now be
  done. Its kills count for "Kill 25 / 75 Echo Bosses" and not for the normal boss's tasks.

## Guesses (the wiki is silent)

- The ring's exact tiles (one tile out, two apart, a group a side).
- Timings: 8 ticks to the ring, 3 to the first orb, 2 between orbs in a group, 5 between groups,
  6 to charge the special, 4 before the next cycle. Its 2-tick attack speed is the wiki's.
- An orb hits 25-51 (the wiki: max 51, "approximately 50" off a tile).
- Only its target (the nearest player) gets the orbs; the special hits everyone.
- The smoke devils and the lair's smoke stay in its lair.

## Needs `packCache`

- `EchoThermyNpcEdits` (name, stats, the Echo's model, NoMove), `npcs.toml` for `deadman_breach_smoke_devil`.
- Varps 65125-65126.

## Client checklist

- [ ] With the orb, the crevice asks; the Echo stands in its own model, crystals included.
- [ ] The ring of 12 glowing tiles appears round it and stays lit.
- [ ] Orbs: purple ranged and light blue magic in the right groups; on a tile with the right prayer
      the tile shields you and goes; off a tile they hit.
- [ ] The special charges and hits less the further away you stand (8 at the far wall).
- [ ] After the special it shows the overhead prayer of your last style, and that style does
      nothing to it.
- [ ] Kill 50 gives the devil's element; tasks 1790-1792 and 1796's progress.
