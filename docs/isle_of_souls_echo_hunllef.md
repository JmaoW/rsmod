# Corrupted Hunllef (Echo)

Built 2026-11-27, the fifth echo boss. The Raging Echoes version: the wiki's "Corrupted Hunllef
(Echo)" page as the league ended (revision 14841218, 22 January 2025), the "Crystal blessing" page
(revision 14841231), and the Raging Echoes picture for its colours.

Code: `content/areas/misc/isle-of-souls/.../gauntlet/` (`EchoHunllef.kt`, `EchoHunllefConfigs.kt`,
and hooks in `Gauntlet.kt`, `GauntletRun.kt`, `GauntletHunllef.kt`, `GauntletHunllefScript.kt`,
`GauntletRewards.kt`, `GauntletScript.kt`), `tasks/LeagueEchoTasks.kt`, the crystal dagger's
special in `content/other/special-attacks/.../DaggerSpecials.kt` (+ `SpecialPlayerEvents`), and the
crystal blessing in `api/combat/combat-formulas` (melee attributes, accuracy, max hit). Tests:
`EchoHunllefTest` (13). Model: found with `tools/echo/echo_models.py`.

## Decided with the user

- **Duo**, like the normal Gauntlet: the Hunllef takes turns between the two, 1,100 hitpoints
  unchanged.
- **Each of the two hits** of an attack can reach the normal Corrupted maximum (8 with the right
  prayer in perfected armour, 35 without).
- **The crystal blessing's passive is built.**
- **One orb brings the team**: the player carrying it picks the echo, and their partner joins that
  run without an orb.

## The way in

- Beating the Corrupted Hunllef puts a **Tirannwn echo orb** in every Corrupted chest (the
  event's rule, 2026-11-29; the cache's `leagues_echo_bosses` rate is 1 in 15). Not for a player who already has one in their pack or bank (it is
  never used up).
- Echo orbs are the one thing a player may carry into the Gauntlet. They stay in the pack through
  any run and are never taken on the way out.
- At the Corrupted entrance, a player carrying the orb whose team has no run going is asked "What
  will you face?": the Corrupted Gauntlet or Corrupted Hunllef (Echo). Their partner then joins the
  echo run through the Corrupted entrance as usual.
- **The echo run:** the start room and the Hunllef's room only (any node says "There is only the
  echo hunllef in this Gauntlet. It awaits you."), no clock, no monsters or resources. Each player
  starts with the perfected corrupted helm, body and legs worn, the perfected bow wielded, the
  perfected halberd and staff, the perfected crystal dagger, 14 paddlefish and two Egniol potions
  (4). No tools. The barrier starts the fight as usual.

## Its looks

- It is the normal Corrupted Hunllef shown **per npc** (as Sol Heredit (Echo) is) with the Echo's
  own model from Raging Echoes, 55535 (`EchoHunllefLook.MODELS`), which the cache still has though no
  npc uses it: model 38595 in navy slate with magenta crystals, rigged the same (2026-11-28; it
  replaced a per-npc recolour). With it go the name "Corrupted Hunllef (Echo)" and combat level
  1,117. They are sent again after each change of form, in case the client drops them with the
  transmog.
- The cache also has a cyan copy (55536) and two death poses (55538, 55539); what they were for is
  not known. The death here is played on the same npc, so they are not used.
- The purple tornadoes are the cache's `crystal_hunllef_crystals_echo_crystals`, already coloured.

## The fight

All of the Corrupted Hunllef's fight (style cycle, chasing tornadoes, floor, stomp, the
prayer-disabling magic shot), with:

- **1,100 hitpoints**, an attack **every 4 ticks**, and every standard attack **hits twice** (the
  second lands a tick after the first).
- **Triple prayer**: from the start it prays against all three styles (overhead icon 9 of
  `headicons_prayer`, the melee + missiles + magic icon). The **crystal dagger's special** (when it
  hits) breaks it, and the special's own hit still meets it. The next hit of a style makes it pray
  against that style, and that hit does nothing. After that the normal six-hit rule applies. At 75%,
  50% and 25% it prays against all three again, if it had been broken. The combat mastery's 60%
  prayer penetration goes through the triple prayer too.
- **Prayer inversion**: the last attack of a ranged cycle is, half the time, a striped orb
  (`echo_hunllef_antiprayer_travel/_impact`). If the player has an overhead protection prayer on
  when it lands: up to 35 damage, prayers disabled and 25-30 prayer points drained. Otherwise it
  does nothing.
- **Purple tornadoes** walk a fixed route: up the west edge, across to the south-east corner, west
  along the south edge, across to the north-east, down the east edge, across to the north-west,
  east along the north edge, and back across to the south-west. That is every edge clockwise and
  both diagonals, the wiki's "dangerous tiles". One starts at a corner when the fight begins, and
  one more comes at each of 75%, 50% and 25%, at the corner of the route farthest from the others.
  One catching a player deals normal Corrupted tornado damage and disables their prayers.

## Rewards and tasks

- The chest has the normal Corrupted completion loot (shards, the cape if not owned, three rolls,
  tertiaries), plus the **crystal blessing** 1 in 15, always given on the 30th kill to a player who
  has not had one from it (`isle_echo_hunllef_kills`, `isle_echo_hunllef_blessing`). The kill
  count is read when the chest is opened.
- The Echo kill does not count as a Corrupted Hunllef kill: its kill count, completion count, best
  time, the scoreboard and the Corrupted pet unlock stay as they were. Each player is told their
  Echo kill count.
- League tasks: the wiki has it count as a Corrupted Gauntlet completion, so it completes 535 and
  counts towards 547 and 548 (once per team). It is echo boss bit 4 in `EchoBosses`
  (`EchoBossKilled`, published once per team), so it counts for "Kill 1/2/3 unique Echo Bosses",
  "Kill 25/75 Echo Bosses" and mastery tasks 7-9. Raging Echoes had no tasks of its own for it.
- **Crystal blessing** (ammo slot): crystal armour gives melee the accuracy and damage bonus it
  gives the crystal bow (helm 5% / 2.5%, body 15% / 7.5%, legs 10% / 5%), barehanded included.
  Player against npc formulas only (the PvP melee formulas do not read melee attributes this way).

## Guesses (the wiki is silent)

- The tornado route's order, a tile per tick, and where a new one starts.
- That the inversion does nothing when it finds no overhead prayer.
- That the hit that decides the new prayer after a pierce is itself stopped.
- That the dagger's special has to hit to pierce (as the player-locking part already needed).
- The bow wielded in the kit, and no tools.
- The orb not being given to a player who already has one; no relic boost on the blessing.

## Needs `packCache`

- `GauntletHunllefEdits`: `defaultMode = None` on the purple tornado.
- Varps 65120-65121 (`isle_echo_hunllef_kills`, `isle_echo_hunllef_blessing`).

## Client checklist

- [ ] The normal Corrupted Hunllef still looks red, unchanged.
- [ ] A Corrupted completion sometimes puts the Tirannwn echo orb in the chest.
- [ ] With the orb, the Corrupted entrance asks; the echo run starts with the kit and no clock.
- [ ] The Echo looks navy and magenta (compare with the wiki picture), is named "Corrupted Hunllef
      (Echo)", level 1,117, shows the three-prayer icon.
- [ ] The dagger's special clears the icon; the next hit sets one style's icon.
- [ ] The Echo's model stays after it changes form, and its animations play on it.
- [ ] The striped orb shows and punishes an overhead prayer.
- [ ] Purple tornadoes show (coloured) and walk the edges and diagonals.
- [ ] Chest: Corrupted loot, and the blessing on the 30th kill at the latest.
