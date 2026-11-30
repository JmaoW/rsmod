# Kalphite Queen (Echo)

Built 2026-11-27, the sixth echo boss (after Cerberus, Sol Heredit, the Thermonuclear smoke devil,
Hespori and the Corrupted Hunllef). The Raging Echoes version: the wiki's "Kalphite Queen (Echo)"
page as it stood at the league's end (revision 14844608, 30 January 2025, its "Fight overview"),
the 2024-12 uploads of "Kalphite Queen (Echo).png" and "Kalphite Queen (Echo) 2nd form.png" for her
colours, and "Drygore blowpipe" (revision 14841223) for the unique.

**Corrected from recordings 2026-11-30:** the fight's timings, spacing, movement, special and
molt now follow the two public Raging Echoes recordings of her (rsprox 227/95 and 227/96, 40 Echo
kills by one character), as read and measured by tsps (`docs/echo-kalphite-queen.md` and the
`echo` block of `server/plugins/bosses/data/kalphite-queen.json` in the tsps repo, pulled
2026-11-30). tsps builds the Leagues VI Echo but took her fight from these Leagues V recordings, so
the numbers are Raging Echoes'. Where the recordings say nothing, the wiki still decides.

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
- Her effects and animations are the ones the recordings show:
  - magic: crawling `kalphite_lightning` with `echo_kalphite_glow` on her, airborne
    `kalphite_queen_lightning` with the normal `kalphite_queen_glow`; then `echo_kalphite_glow_travel`
    and `echo_kalphite_glow_impact`;
  - melee: `kalphite_update_queen_jaws_attack`, or `kalphite_attack_claws` half as often;
  - spines: `echo_kalphite_queen_spine` (airborne), `kalphite_queen_echo_ranged` (the piercing
    spine, from `kalphite_update_queen_ranged_attack` or the airborne ranged animation);
  - the special: crawling casts `kalphite_lightning_dupe` + `echo_kalphite_glow`, airborne casts
    `kalphite_queen_ranged_attack_dupe` + `echo_kalphite_queen_glow`, the airborne line's shadow
    `gargboss_debris_shadow_60_small`, the strike `echo_akkha_lightning` (spreading 3 client cycles a
    ring from her middle), `echo_kalphite_glow_impact` on a player struck;
  - the molt: `kalphite_update_queen_death`, then `kalphite_update_flying_queen_emerge_echo_spotanim`
    and her shed legs, the loc `kalphite_update_queen_emerging_legs_echo` on her tile for 9 ticks,
    turned to the side of her the nearest player is on (rotation south 0, west 1, north 2, east 3).
- Projectiles leave from her middle tile with the recorded timings: magic 60-90 client cycles;
  spines from 30 to 20 + 8 a tile (40 at least). Their heights are the projectile type's, not the
  recorded ones (the units were not checked).
- Not sent: the sounds the recordings play (557, 559, 555, 563, 574, 552).

## The fight

Both forms and the molt are the Kalphite Queen's (`KalphiteQueen`, now `open`, with hooks for the
Echo's molt and drop timing): one npc, the airborne form shown by transmog, 561 hitpoints each. Her
stats are the wiki's: 375 Attack and Strength, 300 Defence, 165 Magic, combat 499 crawling and 748
airborne. "Recorded" below means the Raging Echoes recordings.

- **Movement** (recorded): she walks up to her target for her first attack, until she is within 8
  tiles, and then **holds her ground** for the rest of the fight (both forms), punishing distance
  from anywhere in the chamber. Under her crawling form a player is out of reach, so she steps off,
  as the normal queen does (the recordings, as tsps reports them, say nothing either way; tsps lets
  her bite a player under her, its own choice).
- **Attack speed** (recorded): every 4 ticks, 5 after a magic attack.
- **Magic** (both forms): never two in a row (recorded): crawling it comes after 1-3 other attacks,
  airborne after 2-4, picked evenly, the count starting again after each special and with the
  airborne form. It only replaces an attack on a player in reach (beside her crawling, within 7
  airborne). The hit lands 3 ticks after the cast (recorded) and is decided as it lands, so a player
  can switch to Protect from Magic while it flies. Landing on a player without that prayer, it hits
  0-49 and drains 10 Prayer (recorded), shown as a prayer-drain hitsplat.
- **Crawling:** beside her target, melee (up to 38, stab), the jaws twice as often as the claws.
  Further away, the **piercing spine**: up to 33 (recorded) whatever the prayer, with "The Queen
  punishes your distance with a piercing attack!" in purple. A piercing spine counts towards her next
  magic attack like any other.
- **Airborne:** spines (up to 35, never miss, Protect from Missiles stops them) on a player within 7
  tiles (wiki); further away the piercing spine. The spine's hit comes on the whole tick 16 client
  cycles before it lands (recorded), so 1-2 ticks after the shot in the chamber. She can attack a
  player standing under her.
- **Her special** (recorded): a yellow charge bar (the cache's `charge_*` headbar as wide as her
  health bar, `charge_60` for her) fills over **24 ticks** from her first attack in a form, or from
  her first attack after a special. Full, she says "Bzzzz!", the bar empties, and she casts:
  - crawling, **five casts 2 ticks apart from the screech**, each striking 2 ticks later:
    alternately round her (every tile 3-6 from her middle, i.e. 1-4 out from her 5x5) and under her
    (0-2 from her middle), starting and ending round her. She attacks again **13 ticks** after the
    screech;
  - airborne, **six casts 3 ticks apart, from 2 ticks after the screech**. Each faces a point **5
    tiles past the target**, in the one of eight directions nearest the way the target is from her
    middle, and marks a 3-wide line from her middle to it with shadows; it is struck 2 ticks later
    on the same tiles. She attacks again **23 ticks** after the screech.
  A player on a struck tile takes **12-33** (typeless, through prayer). The molt empties the bar and
  ends anything she was casting.
- **Her molt** (recorded): the crawling form falls (death animation 4 ticks after the killing hit),
  splits open 4 ticks later and leaves her legs for 9 ticks; the airborne form attacks 14 ticks
  after the molt starts.
- **Her death:** the drops fall on her middle tile 6 ticks after the airborne death animation
  (recorded).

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

## Guesses and choices (neither the wiki nor the recordings say)

- The airborne line's exact tiles: each step from her middle to its end and the two beside it
  across the line (tsps's rule, which matches live's tiles exactly in 39 of 243 recorded casts and
  leaves out at most 3 in 138). Her middle tile is left out of every line: the Raging Echoes wiki
  (revision 14844608) says standing "directly under her on the centre tile" avoids the attack, and
  the recordings as tsps reports them say nothing about it (tsps includes the tile, a guess of its
  own).
- When live's recordings had a spare tick or two (35 of 40 kills, 38 of 40...), the common case is
  used.
- The airborne piercing spine (beyond 7 tiles) is the wiki's; the recordings never show one.
- She steps off a player under her crawling form instead of biting them (the normal queen's rule;
  not in the recordings either way).
- In a team, the legs turn to the nearest player and her target is the one she is after.
- Live's recorded chamber also had its six larvae and two guardians, and guardians bit the player
  in all 40 fights, with workers hatching; her lightning killed any of them it struck. The isle
  keeps the user's call of no workers or guardians.
- The magic's prayer-drain hitsplat is the cache's `prayer_drain_lit` (live sent hitsplat 59).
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
- [ ] The yellow bar shows under her health bar and fills in about 14 seconds; "Bzzzz!" and the
      lightning: round her, under her, alternating, 2 ticks apart (crawling); shadowed lines past
      you that you can sidestep or avoid on her middle tile (airborne).
- [ ] She walks to you once and then stays put; stepping away brings the piercing spine.
- [ ] The magic's prayer-drain hitsplat shows when unprayed.
- [ ] The molt: she falls, splits open, and her shed legs lie on her tile turned towards you.
- [ ] Airborne beyond 7 tiles: the piercing spine.
- [ ] Kill 40 gives the Drygore blowpipe; tasks 1790-1792 and 1796's progress.
- [ ] The blowpipe: use darts on it, Check, wield, fire (the dart's projectile, the blowpipe
      animation), the count goes down, Unload.
