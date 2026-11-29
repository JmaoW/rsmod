# Kalphite Queen (Echo)

Built 2026-11-27, the sixth echo boss (after Cerberus, Sol Heredit, the Thermonuclear smoke devil,
Hespori and the Corrupted Hunllef). The Raging Echoes version: the wiki's "Kalphite Queen (Echo)"
page as it stood at the league's end (revision 14844608, 30 January 2025, its "Fight overview"),
the 2024-12 uploads of "Kalphite Queen (Echo).png" and "Kalphite Queen (Echo) 2nd form.png" for her
colours, and "Drygore blowpipe" (revision 14841223) for the unique.

Scoped with the user: **no workers** in her chamber (the wiki calls it a fight you can finish
without taking damage), and the **Drygore blowpipe works** (loading, Check, Unload, its shot and
its passive), not only drops.

Code: `content/areas/misc/isle-of-souls/.../kalphite/` (`EchoKalphiteQueen.kt`,
`EchoKalphiteConfigs.kt`, `DrygoreBlowpipe.kt`, hooks in `KalphiteQueen.kt`, `KalphiteScript.kt`,
`KalphiteCombatScript.kt`), `tasks/EchoPromises.kt`, `tasks/LeagueEchoTasks.kt`; the blowpipe's
passive in `api/combat/combat-formulas` (`CombatRangedAttributes.DrygoreBlowpipe`, the collector,
`PvNRangedAccuracy`, `PvPRangedAccuracy`) and `objs.drygore_blowpipe_loaded` in `BaseObjs`. Tests:
`EchoKalphiteQueenTest` (11) and one case in the drop-tables module's `OsrsDropDataTest`. Models:
found with `tools/echo/echo_models.py`.

## The way in

- The Kalphite Queen drops the **Desert echo orb** (`queenly_echoing_orb`, 1 in 10 and always by the 10th kill to a player who has none (the event's rate, 2026-11-29; the cache's is 1 in 30); not boosted. Only her type has it, so the Echo (who inherits her table) does not.
- A player carrying it who climbs down the rope is asked "What will you face?": the Kalphite Queen,
  or her Echo. The orb is not used up.
- The Echo has a **chamber of her own** per team (`kalphite_queen_echo`), the same room. One timer
  runs both chambers; the rope up and logging out go to the right one.

## Her look

- Made from the cache's unused Clan Cup copies of both forms (`clancup_kalphite_queen` 6500,
  `clancup_kalphite_flyingqueen` 6501: byte for byte the normal types, so the same models, params
  and stab/slash/crush/magic defences), renamed "Kalphite Queen (Echo)" and given the Echo's own
  models from Raging Echoes, which the cache still has though no npc uses them: 55542 crawling and
  55544 airborne, each form's parts as one model in navy, cyan and magenta, on the Queen's skeletons
  (2026-11-28; they replaced 14 and 43 recolour pairs). The crawling model's label numbers differ
  from the normal model's, though all are on the Queen's current skeleton: check it moves right.
- Her effects are the cache's Raging Echoes ones: `echo_kalphite_queen_glow` (the orb charging at
  her mouth), `echo_kalphite_glow_travel` / `_impact` (her magic), `echo_kalphite_queen_spine` (her
  ranged), `kalphite_queen_echo_ranged` (the piercing spine), `echo_akkha_lightning` (the special,
  a one-tick Hallowed Sepulchre strike) and `kalphite_update_flying_queen_emerge_echo_spotanim` (the
  molt). The loc `kalphite_update_queen_emerging_legs_echo` (her shed legs) is not placed: its
  rotation would have to match her facing, and the normal queen sheds no legs either.

## The fight

Both forms and the molt are the Kalphite Queen's (`KalphiteQueen`, now `open`): one npc, the
airborne form shown by transmog, 561 hitpoints each. Her stats are the wiki's: 375 Attack and
Strength, 300 Defence, 165 Magic, combat 499 crawling and 748 airborne. Every 4 ticks:

- **Magic** (both forms): she charges an orb and fires it; whether it hurts is decided as it lands
  (a tick before the hit shows), so a player can switch to Protect from Magic while it flies. Landing
  on a player without that prayer, it hits 0-49 and drains 10 Prayer.
- **Crawling:** beside her target, melee (up to 38, stab) or magic, half each. Anywhere else she
  walks towards them and fires the **piercing spine**, 15-35 whatever the prayer, with "The Queen
  punishes your distance with a piercing attack!". Under her she steps off first (as the normal
  queen does).
- **Airborne:** ranged (up to 35, never misses, Protect from Missiles stops it) or magic, half each,
  from any distance up to 7 tiles; further away the piercing spine (and she closes in). She can
  attack a player standing under her.
- **Her special:** a yellow charge bar (the cache's `charge_*` headbar as wide as her health bar)
  fills over 40 ticks of fighting. Full, she says "Bzzzz!" and stops attacking while she casts:
  - crawling, five strikes 3 ticks apart, the first 2 ticks after the screech: every tile 1-4 out
    from her 5x5, then every tile under her, round, under, round;
  - airborne, six 3-wide lines from her middle tile towards her target, 3 ticks apart, each aimed
    at where the target stands as it is cast; the middle tile is never in a line.
  Each tile hits anyone on it for 20-40 (typeless). The bar empties and she attacks again after
  her attack delay. The molt empties the bar and ends anything she was casting.

Players in a team: her target is the one she is after (as the normal queen); her lightning hits
everyone on its tiles. Her spine and magic do not splash or bounce, unlike the normal queen's.

## Drops and tasks

- Her table is osrs.toml's "Echo Kalphite Queen" (the Kalphite Queen's table plus the **Drygore
  blowpipe (empty)** at 1 in 20; the importer's item name "Drygore blowpipe" was fixed to the
  cache's). It is attached to the crawling type, the one she dies as.
- **The 40th kill** always gives the blowpipe to a player who has not had one (`EchoPromises`,
  varps `isle_echo_kq_kills` 65119 and `isle_echo_kq_blowpipe` 65118).
- `EchoBosses` bit 5: she counts for "Kill 1/2/3 unique Echo Bosses", "Kill 25/75 Echo Bosses" and
  the mastery tasks, and (by name) not for the Kalphite Queen's kill tasks or kill count. Raging
  Echoes had no task of its own for her.

## The Drygore blowpipe

- The empty one ("Drop" only) and the loaded one ("Wield", "Check", "Unload") are the cache's two
  objs. Unpoisoned darts (bronze to dragon, amethyst and black included) used on either load it: one
  kind at a time, up to 16,383; a different kind needs an Unload first. **Check** (held, or the worn
  item's first option) tells what it holds; **Unload** gives the darts back and leaves it empty.
- It is registered as a ranged `Weapon`: each shot plays its attack animation, fires the dart's own
  projectile, rolls with the normal ranged formulas and spends a dart. With no darts it stops and
  says so. Its stats are the cache's (+50 ranged attack, +10 ranged strength loaded, speed 3, range
  6, no level to wield). The loaded dart's own ranged strength is added on top of the +10, as the
  toxic blowpipe does, and the quiver is ignored while it is wielded (`WornBonuses`, so the
  equipment stats screen shows it too).
- **Passive:** with the loaded blowpipe in hand the ranged hit chance uses Osmumten's fang's
  two-attack-rolls formula (PvM and PvP).
- The darts are kept in the toxic blowpipe's obj var bits (kind as an index into
  `BlowpipeDarts.DARTS` in `api/player`, count).

## Guesses (the wiki is silent)

- Charge bar: 40 ticks of fighting to fill; only while she fights (not while she casts or molts).
- Lightning: 20-40 a tile, the first strike 2 ticks after the screech, the airborne lines 20 tiles
  long and stepped along the aim, the crawling strike round her reaching 1-4 tiles from her edge.
  She does not attack while casting.
- The piercing spine hits 15-35 (the wiki: "extremely damaging", ranged max 35); her magic drains 10
  Prayer.
- Crawling melee or magic half each; airborne ranged or magic half each.
- Which cache spines are which (`echo_kalphite_queen_spine` her ranged, `kalphite_queen_echo_ranged`
  the punish), and the projanim used for all of them.
- Slayer xp 856.8 (wiki); fire weakness 40% and venom immunity copied from the queen / the wiki.
- Blowpipe: no Ava's device dart saving. (The dart's ranged strength is added on top of the +10 by
  choice, 2026-11-27; the wiki gives the loaded blowpipe +10 and says nothing about darts.)

## Needs `packCache`

- `EchoKalphiteNpcEdits` (names, stats, the Echo's models on both Clan Cup types), `npcs.toml` for both.
- Varps 65118-65119 (`varp.sym`).

## Client checklist

- [ ] With the orb, the rope asks; the Echo stands in its own models in both forms, moving without
      twisting (the crawling form most of all), and the emerge effect plays on the molt.
- [ ] Crawling: melee and the charging orb beside her; stepping away brings the piercing spine and
      its message even with prayers on.
- [ ] Switching to Protect from Magic while the orb flies blocks it; without it you lose 10 Prayer.
- [ ] The yellow bar shows under her health bar and fills; "Bzzzz!" and the lightning: round her,
      under her, alternating (crawling); lines at you that you can sidestep or avoid on her middle
      tile (airborne).
- [ ] Airborne beyond 7 tiles: the piercing spine.
- [ ] Kill 40 gives the Drygore blowpipe; tasks 1790-1792 and 1796's progress.
- [ ] The blowpipe: use darts on it, Check, wield, fire (the dart's projectile, the blowpipe
      animation), the count goes down, Unload.
