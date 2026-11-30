# Thermonuclear smoke devil (Echo)

Built 2026-11-27, the third echo boss (after Cerberus and Sol Heredit). The Raging Echoes version:
the wiki's "Thermonuclear smoke devil (Echo)" page as it stood at the league's end (revision of 30
January 2025, its "Fight overview"), and the Raging Echoes picture in the page's gallery for its
colours. The later league's version (a 3x3 boss, Thorns, other numbers) is not used.

Code: `content/areas/misc/isle-of-souls/.../smokedevil/` (`EchoThermy.kt`, `EchoThermyConfigs.kt`,
hooks in `Thermy.kt`, `ThermyScript.kt`, `ThermyConfigs.kt`), `tasks/EchoPromises.kt` (shared with
Cerberus (Echo) now), `tasks/LeagueEchoTasks.kt`. Tests: `EchoThermyTest` (9) and one case in the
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
  tiles (its pools). Its charge and launch are `lore_dust_devil_attack_special_01/02`.

## The fight

On 2026-11-30 the fight was corrected from tsps's recording of the **Leagues VI** Echo
(`tsps/docs/thermonuclear-smoke-devil.md`, "Leagues VI Echo Thermonuclear smoke devil", and
`data/thermonuclear-smoke-devil.json` `echo`; rsprox.net 1161, rev 237.1, 31 kills). It is the same
fight as the Raging Echoes wiki's (12 pools, sets of three, a charged special, a prayer, an enrage
that alternates styles). No Raging Echoes recording exists, so each Leagues VI value below was taken
only with the user's OK, and is marked **(recorded in Leagues VI)**. The rest is the Raging Echoes
wiki.

- **Stats** (wiki): combat 602, 1,200 hitpoints, 230 Attack, 220 Strength, 324 Defence, 15 Magic,
  387 Ranged; stab 11, slash 4, crush 9, magic 800, ranged 900 defence; poison and venom immune.
  Its air weakness and Slayer experience are the normal boss's (the wiki's page gives none).
- It is **aggressive and stands still**, on **(2362, 9448)**, 2 east and 4 south of the normal
  boss's spot, in the middle of its pools (recorded in Leagues VI).
- **Its pools** (resonance tiles): 12 round it, **3 ticks after it appears**: two on each side
  three tiles out from its 4x4, level with its edges, and one two tiles out on each diagonal
  (recorded in Leagues VI). Each live pool's glow is sent every tick from the tick after it appears.
- **Twelve orbs** in four **sets** of three at its target (the nearest player): ranged ranged
  ranged, magic magic magic, and again (wiki). The sets come **6, 18, 30 and 42 ticks** after it
  appears, an orb every 2 ticks, and each orb **lands 5 ticks** after it is thrown, on the player
  wherever they stand (recorded in Leagues VI). Below half its hitpoints every set is
  magic-ranged-magic or ranged-magic-ranged, for the rest of the fight (wiki).
- An orb is worked out **as it lands** (recorded in Leagues VI): on a pool with the right protection
  prayer it does nothing (the pool's shield, and "The power resonating here protects you from the
  blast."); on a pool with the wrong prayer or none, or off a pool with the right prayer, half; off
  a pool without it, all. **About one in seven misses** (hits 0) whatever its style. The pool an
  orb lands on is used up. An orb hits 25-51 (wiki's max).
- **The special**, 12 ticks after the last set (**54** after it appears): the pools go, it charges
  for **8 ticks** (its charge animation every 2, a `charge_60` head bar filling over 240 cycles),
  then blasts every player in the lair with typeless damage worked out as it lets go: 130 under it,
  13 less for each tile away, never under 8 (wiki: 8 at the edge). Its flight is 10 cycles a tile
  from 6, at least 60, landing 2 to 4 ticks later (recorded in Leagues VI).
- **As the special lands** it prays against the style of the last attack on it (a hit of 0
  counts), with the overhead icon, until the next special lands: that style does **a quarter** of
  its damage (recorded in Leagues VI). Combat mastery passive 6 (60% prayer penetration) ignores
  that share of its prayer: 70% gets through.
- The pools come back **14 ticks** after the charge began and the next cycle's first set **18
  ticks** after it (recorded in Leagues VI).

## Drops and tasks

- Its table is osrs.toml's "Echo Thermonuclear smoke devil": the boss's table plus the **devil's
  element** at 1 in 25 (fixed rate). It does not drop the orb.
- **The 50th kill** always gives the devil's element to a player who has not had one
  (`isle_echo_thermy_kills`, `isle_echo_thermy_element`). The promise code is shared with Cerberus
  (Echo) in `tasks/EchoPromises.kt`; add each echo boss with a table there.
- It is the third unique echo boss, so "Kill 3 unique Echo Bosses" and mastery task 9 can now be
  done. Its kills count for "Kill 25 / 75 Echo Bosses" and not for the normal boss's tasks.

## Guesses and choices

- **Not taken from Leagues VI** (the user's call, 2026-11-30): the recorded enrage below 660
  hitpoints, decided 8 ticks before a set (ours: the wiki's 50%); the recorded 48-62 orb hits
  (Leagues VI players had pacts; ours: the wiki's max 51) and the special's recorded minimum of 9
  (ours: the wiki's 8).
- Also left as ours: the enraged pattern is picked at random once and kept (tsps alternates it by
  set: RMR, MRM, ...); it comes back 15 ticks after a kill (tsps recorded 25 in Leagues VI); its
  graphics are the cache's `league_5_` ones (Leagues VI's are `leagues_6_`); the projectile arcs
  are our `magic_spell` arcs with the recorded start and end cycles; no sounds.
- An orb's least hit, 25 (the wiki: "approximately 50" off a tile).
- An orb's hit is decided a tick before it lands and queued with a tick's delay, so it shows on the
  recorded tick; the pool and prayer are read on that earlier tick.
- Only its target (the nearest player) gets the orbs; the special hits everyone. The Leagues VI
  recording is solo.
- The smoke devils and the lair's smoke stay in its lair.

## Needs `packCache`

- `EchoThermyNpcEdits` (name, stats, the Echo's model, NoMove), `npcs.toml` for `deadman_breach_smoke_devil`.
- Varps 65125-65126.

## Client checklist

- [ ] With the orb, the crevice asks; the Echo stands in its own model, crystals included, a little
      south-east of where the normal boss stands.
- [ ] 3 ticks after it appears, 12 glowing pools round it (two a side, one on each diagonal) stay
      lit.
- [ ] Orbs: purple ranged and light blue magic in the right sets, a set every 12 ticks; on a pool
      with the right prayer the pool shields you with its message and goes; off a pool the right
      prayer halves the hit.
- [ ] The special: the pools vanish, the charge bar fills over 8 ticks, and it hits less the further
      away you stand (8 at the far wall); the pools come back soon after.
- [ ] After the special it shows the overhead prayer of your last style, and that style hits it for
      about a quarter.
- [ ] Kill 50 gives the devil's element; tasks 1790-1792 and 1796's progress.
