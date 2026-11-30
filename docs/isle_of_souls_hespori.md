# Hespori and Hespori (Echo)

Built 2026-11-27 in one session (scoped with the user the same day). Code:
`content/areas/misc/isle-of-souls/.../hespori/`, hooks in the farming skill, tests in
`HesporiTest` (13, all passing in the sandbox). Read `isle_of_souls_echo_bosses_guide.md` for the
echo pattern and `isle_of_souls_farming_plan.md` for the patch.

## User decisions (2026-11-27)

1. **The cave is a team instance** (changed 2026-11-29; it was personal before). A team shares one
   copy of the cave, like the other bosses' lairs. Each player in it still sees their own farm's
   patch. A Hespori belongs to whoever woke it (dug at their grown plant) or, for the Echo, whoever
   brought the orb (`HesporiRun.owner`): its dead plant goes on their patch and they clear it for
   the drops. Every other teammate in the cave at the kill gets their own kill count (collection
   log, and the Echo's) and their own roll of the table straight into the pack
   (`HesporiRewards.giveShare`); their patches are left alone. The kill's tasks are the owner's,
   so a team counts it once. The orb only offers the Echo when the team has no cave going; a
   teammate who follows joins whatever is there, the Echo included, with no orb.
2. **Hespori seeds come from farming:** a roll of 1 in 25 (`HesporiSeeds.CHANCE`, a first guess)
   each time a player finishes harvesting a patch or checks a crop's health. Seeds are meant to come
   in steadily while training Farming. An Overgrown auto-harvest rolls too (into the bank).
3. **Nature's reprisal is the full weapon** (all three styles, range 7, charges with runes).
4. **Five island tasks** were added as new task structs (ids 1876-1880, structs 6276-6280).

## Sources

- Hespori: the current wiki page and its strategy page (nothing that matters changed after Raging
  Echoes).
- Hespori (Echo): revision 14844610 and `Hespori (Echo)/Strategies` as of 2024-12-20.
- Nature's reprisal: revision 14841229.
- The echo picture: `Hespori (Echo, Raging Echoes League).png`.

## The way in

- The farm's cave entrance (2211, 2959) needs 65 Farming (boosts count, wiki) and takes the player
  into their own copy of the cave. `Dungeon.HESPORI_CAVE` is now `selfHandled`: `DungeonScript`
  still places the entrance, but `HesporiScript` handles the entrance and the cave's exit.
- With the Kourend echo orb in the pack, the entrance asks "Hespori." or "Hespori (Echo): your
  patch is emptied.". The orb is never used up.
- `::dungeon hespori` still teleports into the real (shared) cave, for looking around.

## Normal Hespori (`HesporiFights`)

- **Waking:** "Harvest" on the grown plant (or a spade used on it) needs a spade, plays the dig and
  publishes `FarmingEvents.HesporiWake`; the cave wakes it. The patch loc is taken away while the
  Hespori (npc `hespori`, 8583) stands on it, and comes back when it dies.
- **Attacks** every 6 ticks, ranged or magic at random: two spores (max 8 each, the second a tick
  later) or a wave (max 14). The right protection prayer lets a quarter through (8 to 2, 14 to 3).
  Accuracy rolls are the engine's npc formulas.
- **The entangle** every 50 ticks: the wiki's message, the player is frozen 10 ticks and takes 40-48
  typeless damage unless they click to move or attack: five "loosen" messages, the sixth click frees
  them. Clicks are read from the player's route request and interaction each tick (and cleared, so
  they do nothing else).
- **The buds** open at the start, at 66% and at 33%. While one is open it takes no damage
  (`NpcHitEvents.ModifyAny` and `Landing`); a hit that would carry it past the next mark stops at it
  and opens them. Any hit kills a bud (its 10 hitpoints); a killed bud closes and lives on (its own
  death queue, on both the shut and open types).
- **Death:** it counts the kill (`NpcDeathEvents.Killed`), plays its death and the patch shows the
  dead plant (`Farms.defeatHespori`, a new `CropStatus.Dead` picture for the Hespori: value 8,
  "Clear"). It can be woken again only once a new seed has grown.
- **Clearing** the dead plant with a spade gives 12,600 Farming experience, the farming skill's
  Tangleroot roll, and the drops (`FarmingEvents.HesporiCleared` -> `HesporiRewards`): the Hespori's
  table, rolled like a monster's (boosts, promises, the loot tracker), into the pack or under the
  player. Tangleroot is removed from the table's roll (the farming roll is the wiki's formula). The
  **Kourend echo orb** is added to every clear for a player with none in pack or bank (the cache's
  rate is 1).

## Hespori (Echo)

- **Type:** the cache's unused A Night at the Theatre Hespori (`tobquest_hespori`, 11192, the same
  shape) renamed "Hespori (Echo)", 900 hitpoints, combat 426, defence 120, magic 250, ranged 200,
  the wiki's bonuses, with the Echo's own model from Raging Echoes (55530), which the cache still
  has though no npc uses it. Its flowers are the quest's flowers (11193/11194) with the Echo's
  flower model (55675; a second one, 55676, is not used). Made by `HesporiNpcEdits` (2026-11-28 the
  models replaced 31 and 5 recolour pairs; found with `tools/echo/echo_models.py`).
- **Choosing it** empties the patch (a planted seed is lost, wiki) and it rises 6 ticks after the
  player arrives. No seed needed.
- **Attacks:** spores like the normal one's (a quarter through the prayer); its magic is the large
  projectile (max 52) that the right prayer stops completely if it is on as it lands. With its spores
  it sometimes (1 in 3) lobs a slow seed (`hespori_vine_proj_echo`, a new projanim `hespori_seed`) at
  the quarter of the cave the player stands in; it bursts for 30-38 typeless on whoever is in that
  quarter as it lands. No magic while flowers are open. No entangle.
- **14 flowers:** a W of five on the north, a W of five on the south, four on the east wall. At 75%
  and 25% all open: north/south pray against magic and missiles (they die to melee), east against
  melee. At 50% the four east ones and 4-6 random others open, all praying against melee. A flower
  dies to one hit of a style it does not pray against, and its attacker's attack delay is reset
  (wiki: "no attack delay"). Head icons show the prayer.
- **Death:** like the normal one's, the patch shows the dead plant and `isle_hespori_echo_dead` is
  set, so clearing it rolls the Echo's table (`Echo Hespori` in `osrs.toml`: the Hespori's drops
  plus Nature's reprisal 1/15, attached to `tobquest_hespori` in `isle.toml`). A player without a
  spade can come back and choose the normal Hespori to clear it (wiki). The 30th kill promises the
  reprisal (`EchoPromises.HESPORI`). `EchoBosses` bit 3 counts it for the shared echo tasks.

## Nature's reprisal (`NaturesReprisal.kt`)

- Fights with a salamander's styles (`NaturesReprisalObjEdits` sets weapon category 6): the first
  style melee, the second ranged, the third magic. Range 7 and speed 5 come from the cache data
  (enricher). Each attack, whatever the style, uses a charge; the last one makes it the uncharged
  item again, which cannot attack.
- Melee: the standard melee roll. Ranged: no ammo, its own ranged strength. Magic: a built-in spell
  of max `(Magic - 15) / 3 + 3` (its 12% magic damage applies through the staff roll).
- Runes used on it charge as many as the pack allows (1 nature + 5 earth each, up to 5,000).
  "Check" and "Uncharge" are found by their names in the cache's held options; worn op 2 checks.
- `WeaponRegistry` now keeps one weapon per kind (melee, ranged, magic) for each obj, so one obj
  can have all three.

## Tasks (`LeagueHesporiTasks`, Kourend area)

| Id | Tier | Task | Completes on |
|----|------|------|--------------|
| 1876 | Hard | Defeat the Hespori | the kill |
| 1877 | Hard | Obtain a Bottomless Compost Bucket | a clear that gives one |
| 1878 | Elite | Obtain the Tangleroot Pet | its collection log slot filling |
| 1879 | Elite | Defeat the Hespori (Echo) | the kill |
| 1880 | Elite | Obtain Nature's Reprisal | a clear that gives one |

Task enum keys 644-648. The echo also completes 1790-1792 / counts 1796-1797 (echo bit 3).

## Symbols (all added to `.data/symbols`)

- varps 65124 `isle_echo_hespori_kills`, 65123 `isle_echo_hespori_reprisal`, 65122
  `isle_hespori_echo_dead` (next free: 65121 down)
- timer 41 `hespori_tick`, projanim 45 `hespori_seed`, structs 6276-6280

## Guesses and deviations

- The 14 flowers' tiles (`HesporiCave.echoNorth/South/East`), the seed bomb's rate (1 in 3 with the
  spores), damage (30-38) and flight, the Echo's ranged max (the normal 8), and no entangle for it.
- The entangle every 50 ticks; its damage 40-48 (wiki: "40+").
- Rise delays (4 ticks to the first attack, the Echo 6 ticks after entry).
- The combined magic-and-missiles head icon is index 6 of group 440.
- Nature's reprisal's attack graphics are the Hespori's spores and wave, and its cast is the staff
  animation (the cache has no graphics of its own); the uncharged one cannot attack.
- The reprisal drops uncharged: `osrs.toml`'s `Echo Hespori` line was hand-edited to
  "Nature's reprisal (uncharged)" (`tools/drops/wiki_import.py` still writes the charged name; fix
  it there before the next import).
- Loot goes to the pack (the wiki only says the patch is cleared for it).
- The seed rate from farming (1 in 25 per finished harvest or health check).

## What the user has to do

Stop the server, run `./gradlew packCache` (new npc/obj edits, struct/varp/timer/projanim symbols),
restart, and check in the client.

## Client checklist

- [ ] The farm's cave entrance: 65 Farming, a cave of your own (a teammate entering gets their own).
- [ ] Plant a seed, "Harvest" with a spade: it rises, the four buds open, kill them, fight it.
- [ ] The entangle: rooted, six clicks free you, or the hit after 10 ticks.
- [ ] 66% and 33%: the buds again; the death; the dead plant; "Clear" gives XP, seeds, the orb.
- [ ] With the orb: choose the Echo; the patch empties; the Echo's model and its flowers' model.
- [ ] 75% / 50% / 25% flowers with their head icons; flower prayers; seed bursts in your quarter.
- [ ] Clear the dead Echo; Nature's reprisal: charge, check, uncharge, all three styles at range 7.
- [ ] Hespori seeds turn up while farming.
- [ ] The five tasks in the task list with their text.
