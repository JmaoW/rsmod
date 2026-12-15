# Isle of Souls race tasks (design, 2026-12-04)

Status: **built 2026-12-04** (section 10 has the build notes); not tried in the game yet. 111 tasks:
O04 and O06 are out.

**Player-facing names (decided 2026-12-04):** players see **team tasks**, **team points** and
"completed" (never "race" or "claimed"). The wiki page is **Leaderboards** (`wiki/leaderboards.html`,
no intro or status line, foldable sections, open tasks first then by points). Commands are
`::teamtasks`, and for admins `::teamtaskcomplete` / `::teamtaskreopen`. Broadcasts have no prefix:
"Alice of Alpha completed Reach 99 Attack (+1 point)." This doc and the code still say race and
claim (RaceTracker, race-claims.json and so on).

## 1. What changes

The competition stops being "most League Points". League tasks keep doing what they do now (League
Points unlock relic tiers and masteries, both teammates share them). A **second, separate list** of
race tasks decides the winner:

- Each race task can be claimed **once in the whole league**. The first team to do it gets its
  points; nobody else ever does. A claimed task stays on the list, showing who claimed it.
- The team ranking becomes **race points first**. Decided 2026-12-04: ties are broken by League
  Points, then by whoever reached their race total first (the time rule `TeamRanking` uses now),
  then by name.
- Claims are broadcast server-wide with their own prefix, and the announcer is tightened so the new
  lines replace old ones instead of piling on top of them (section 5).
- A wiki page lists every race task, its points and, once claimed, the player and team who claimed it
  and when (section 6).

Many race tasks overlap league tasks (first Vorkath kill is both). That is fine: the league task still
completes for every team that does it, and the race task only for the first.

## 2. Tiers and points

Three tiers. The points per tier live in `event-settings.json` (`racePoints`, live reload, admin panel
group League), so the numbers can change on the day without touching the list.

| Tier | Points |
| --- | --- |
| Easy | 1 |
| Medium | 3 |
| Hard | 5 |

**Decided 2026-12-04: 1 / 3 / 5 for every task**, bosses and everything else alike (1/2/3 was the
alternative). One scale is easier to explain, broadcast and show on the wiki, and a hard kill stays
worth more than a handful of 99s.

## 3. Rules

1. **Rostered players only.** Only players on a team in `teams.json` can claim. Admins and testers
   who are not on a team never take a task by accident.
2. **Only while the race is open.** `race.open` in `event-settings.json` (live). Off before the start,
   on when the event starts. Nothing done before it opens counts, and nothing is back-filled when it
   opens (a 99 reached during testing does not claim). `::teamreset all confirm` also clears claims
   (backed up first, like progress).
3. **Same tick, same task.** The first one processed wins. In practice only party content (raids)
   can tie, and that is handled by rule 4.
4. **Parties with more than one team (ToB, CoX, ToA).** Decided 2026-12-04: every team with a member
   in the party at the finish shares the claim and **each gets the full points**; the broadcast and
   the wiki name them all. Mixed parties do happen: the ToB, CoX and ToA party code never looks at
   teams (checked 2026-12-04), so any players can raid together.
5. **Who is named.** The player who triggered it (killing blow, the level-up, the equip), plus their
   team. For team kills the wiki can add "with Bob" for teammates in the fight.
6. **Freeze.** `::leaguefreeze` keeps working. Decided 2026-12-04: while frozen, claims are made,
   saved and broadcast as normal, team and player named, and the wiki's task table shows them as
   usual. Only the standings freeze: `::teams`, the scoreboard, the wiki's standings box and the
   lead-change broadcasts keep the snapshot until `::leagueunfreeze`. Players can add the claims up
   themselves; that is accepted.
7. **Admin fixes.** `::teamtaskcomplete <task> <team>`, `::teamtaskreopen <task>` (and the same in the admin
   panel), logged to the audit log, for disputes and bugs.

## 4. How it is built (outline)

New package `race/` in the isle module.

- **Task list**: one data file in the module's resources, `race_tasks.json`: id, name, description,
  tier, category, trigger, and optional wiki links (boss page id, skill id). The server and the wiki
  generator both read it, so the wiki can never drift from the game.
- **Claims**: `.data/league/race-claims.json` (temp file + move, like the other league files):
  task id, claiming team ids, player, time, frozen flag.
- **`RaceTracker`**: listens for triggers, checks "open, rostered, unclaimed", records, then
  hands the claim to the announcer, standings and scoreboard.

Trigger kinds. Most come free from hooks that already exist:

| Trigger | Fires from | Covers |
| --- | --- | --- |
| `level:<skill>:<n>` | the level-up script (`LevelUpScript`) | 99s |
| `combat:<n>`, `total:<n>`, `maxed` | the same | 126 combat, total level milestones |
| `kc:<clog kc varp>` | wherever `clog_kc_*` is increased | every boss, raid and cave, one hook for all |
| `kcTotal:<n>` | the same, summed per team | kill-count milestones |
| `item:<obj or clog category>` | `CollectionLog.receive` (only writer of the log) | pets, uniques, purples, casket rewards |
| `equip:<obj list>` | the wear event | made gear: blowpipe, zenyte, boots, slayer helm, graceful |
| `league:<task id>` | `LeagueTaskCompleted` | anything a league task already detects |
| `relicTier:<n>` | team points changing | first team to a relic tier |
| `custom:<key>` | a call from content code | ToA raid level, team "both members" tasks |

`kc` is preferred over `league:` for kills: every boss already bumps a kill-count varp, and raids
know their whole party there, which rule 4 needs.

Other pieces: ranking switches to race points (`TeamRanking`, `LeagueStandings`, `::teams`,
scoreboard gets Race points, Claims and League points columns, lead-change broadcast on race points),
`::race` for players (team's race points, rank, last few claims, link to the wiki page), and an
admin-panel API route for claims.

## 5. Broadcast changes

Today the announcer sends task completions (elite/master tiers, first team on hard), every 99,
every death, boosted/configured drops, echo uniques, pets and lead changes. Adding claims on top
would double up: the first 99 Mining would give a level line, a league "first to complete" line and
a race line.

Proposed changes:

1. **No prefix.** Race lines start with who claimed (League lines keep blue `League:`; the gold
   `Race:` prefix was dropped 2026-12-04), and say the points: "Alice of Alpha completed Reach 99
   Mining (+1 point)."
2. **One line per event (supersede).** The announcer collects its lines during a game cycle instead
   of sending at once, each tagged with what it is about (`level:mining:99`, `task:612`,
   `obj:tanzanite_fang`, `kc:vorkath`). At the end of the cycle a race claim removes the lines it
   covers. The 99 line, the league first-completion line and the drop line for the same thing vanish;
   only the race line is sent.
3. **One line per batch.** Several claims by one team in the same cycle (a ToB finish can claim the
   raid, a purple and a relic tier at once) become one line: "Alice of Alpha completed 3 tasks: Theatre
   of Blood, Theatre of Blood unique, Relic tier 6 (+13 points)". Shared raid claims name every team.
4. **New defaults in `announcements.json`** (decided 2026-12-04):
   - League task lines **off** (`announceTiers` and `firstCompletionTiers` empty); race tasks replace
     them. Admins can switch them back on.
   - 99s stay on: the first per skill becomes the race line, later ones keep the level line.
   - Deaths stay **on** (unchanged). They are the noisiest line in raids and caves, so the safety
     valve below matters most for them.
   - Drops, pets, echo uniques, lead changes unchanged.
5. **Safety valve.** At most N non-race lines per minute (say 6); beyond that they fold into
   "...and 4 more announcements". Race lines are never folded.
6. **Optional:** `::broadcasts all | race | off` per player, for anyone who only wants claims.
   Skip unless people ask.

## 6. Wiki page

`wiki/leaderboards.html`, "Leaderboards" in the top nav.

- **Top**: race standings (rank, team, race points, claims), the same data as the scoreboard.
- **Table**: every race task with tier, points, category, description, and **Claimed by** (player,
  team, time) or "Open". Filters: category, tier, open/claimed, team; search box. Boss and skill rows
  use the existing boss and skill icons and link to their pages.
- **Static half**: `tools/wiki/gen_race.py` writes `wiki/data/race-generated.js` from
  `race_tasks.json` and the tier points in `event-settings.json`.
- **Live half**: the server writes `race-claims.js` (`window.ISLE_RACE_CLAIMS = {...}`) and
  `race-claims.json`. The page reloads it every 30 seconds by re-adding the script tag, which works
  from `file://` and any static host on the server PC, the same `.js`-data pattern the wiki
  already uses. Before the event every task shows "Open".
- **Hosting, decided 2026-12-04: the server PC.** The wiki folder is served by a static web server
  on the same PC as the game server, and the game server writes `race-claims.js` straight into
  `wiki/data/` (path configurable). Players need to reach that web server the same way they reach
  the game (a port open to them). Which web server is still to pick: a plain static server, or the
  HTTP server the client launcher already runs for `jav_config` and the price snapshot.

## 7. The task list (first draft)

Tier: E easy, M medium, H hard. Every task was checked against the code on 2026-12-04: each one has
a source on the isle (notes say where it was not obvious).

### 7.1 Skills and levels

| ID | Task | Tier | Trigger |
| --- | --- | --- | --- |
| S01-S22 | First to 99 in each league skill: Attack, Strength, Defence, Ranged, Prayer, Magic, Hitpoints, Runecraft, Agility, Herblore, Thieving, Crafting, Fletching, Slayer, Hunter, Mining, Smithing, Fishing, Cooking, Firemaking, Woodcutting, Farming (22, no Construction) | E each | `level` |
| S23 | First to 126 Combat | E | `combat:126` |
| S24 | Reach Total Level 1500 | E | `total:1500` |
| S25 | Reach Total Level 2000 | M | `total:2000` |
| S26 | Reach Total Level 2277 (99 in every league skill) | H | `maxed` |
| S27 | First team whose two members both have 99 in the same skill | M | `custom` |
| S28 | First team whose two members are both 126 Combat | E | `custom` |

### 7.2 Bosses: first kill (your rule)

| Tier | Bosses |
| --- | --- |
| E (13) | Obor, Bryophyta, Scurrius, King Black Dragon, Barrows (open the chest), Kraken, Hespori, Dagannoth Rex, Dagannoth Prime, Dagannoth Supreme, Artio, Spindel, Calvar'ion |
| M (16) | Kalphite Queen, Zulrah, Vorkath, Callisto, Venenatis, Vet'ion, Kree'arra, General Graardor, Commander Zilyana, K'ril Tsutsaroth, TzTok-Jad (Fight Caves), Cerberus, Grotesque Guardians, Thermonuclear smoke devil, Crystalline Hunllef (Gauntlet), Tombs of Amascut (any raid level) |
| H (9) | Corporeal Beast, Alchemical Hydra, Corrupted Hunllef, TzKal-Zuk (Inferno), Sol Heredit (Colosseum), Theatre of Blood, Chambers of Xeric, Chambers of Xeric Challenge Mode, Tombs of Amascut at raid level 300+ (Expert) |

All `kc` triggers except ToA 300+ (`custom`, from the raid's level at the finish) and Barrows
(the chest opening).

Placement notes: the Slayer-locked bosses go up a tier for their level gate (Cerberus 91,
Thermonuclear 93, Hydra 95). Kraken stays easy despite 87 Slayer because the fight is trivial. Corp is
hard because two players is a small team for it. Moving any boss is just changing one field.

### 7.3 Echo bosses: first kill

| Tier | Echo bosses |
| --- | --- |
| M (4) | Echo King Black Dragon, Echo Hespori, Echo Kalphite Queen, Echo Dagannoth Kings |
| H (5) | Echo Cerberus, Echo Thermonuclear smoke devil, Echo Grotesque Guardians, Echo Corrupted Hunllef, Echo Sol Heredit |

### 7.4 Drops and luck

| ID | Task | Tier | Trigger |
| --- | --- | --- | --- |
| D01 | First pet (any) | M | `item` (pet category) |
| D02 | First echo boss unique | M | `item` |
| D03 | First godsword hilt | M | `item` |
| D04 | First master clue casket opened | M | `item` / casket hook |
| D05 | First third-age item from a casket | H | `item`. Kept as a jackpot: master caskets give one only a few times in a million rolls |
| D06 | First spirit shield sigil (Arcane, Spectral or Elysian) | H | `item` |
| D07 | First Tombs of Amascut unique | H | `item` |
| D08 | First Theatre of Blood unique | H | `item` |
| D09 | First Chambers of Xeric unique | H | `item` |
| D10 | First revenant weapon (Craw's/Webweaver bow, Thammaron's/Accursed sceptre, Viggora's/Ursine chainmace) | M | `item` |

Decided 2026-12-04: this section and 7.5 sit one tier higher than first drafted (easy to medium,
medium to hard), and the near-impossible jackpots stay in.

### 7.5 Gear made or earned (first to equip)

| ID | Task | Tier | Notes |
| --- | --- | --- | --- |
| G01 | Toxic blowpipe | M | Zulrah fang + Fletching 78 |
| G02 | Slayer helmet | M | |
| G03 | Full Graceful | M | all six pieces worn |
| G04 | Ferocious gloves | H | Hydra leather + the machine |
| G05 | Primordial or Pegasian boots | H | Checked: recipe in `CerberusItemsScript`; dragon boots drop from spiritual mages (1/128), ranger boots only from medium caskets (about 1/1,100 a roll). No infinity boots source, so no Eternal |
| G06 | Any zenyte jewellery (torture, anguish, tormented, suffering) | H | Checked: zenyte shard from demonic gorillas (1/300), uncut onyx in the Mor Ul Rek gem shop (stock 1), cutting, jewellery and enchanting all built |
| G07 | Blade of Saeldor or Bow of Faerdhinen | H | Checked: enhanced seed + crystal singing (`CrystalSinging.kt`) |
| G08 | Equip a Voidwaker (added 2026-12-04) | H | `equip:Voidwaker`. Checked: the three Wilderness boss pieces combine (`VoidwakerScript.kt`) |
| G09 | Equip a mega-rare weapon (added 2026-12-04) | H | `equip:` twisted bow, Tumeken's shadow, Scythe of vitur or its Holy / Sanguine kits (uncharged counts too, as a name match) |

### 7.6 Slayer, skilling and other

| ID | Task | Tier | Trigger |
| --- | --- | --- | --- |
| O01 | First Slayer task from Duradel completed | E | `custom` (slayer task done) |
| O02 | Slay a Superior Slayer Monster (renamed 2026-12-04) | E | `superior` |
| O03 | First to complete 25 Slayer tasks | M | `custom` |
| O05 | First blood shard pickpocketed | E | `item`. 8 vyres at Ver Sinhaza; the shard is 1/5,000 a pickpocket and is **not** boosted today. Decided: it must get the league drop multipliers (build step 2) |
| ~~O06~~ | ~~First anti-venom+ made~~ | ~~M~~ | **Dropped (decided 2026-12-04).** The earlier "recipe in `MinigamePotions.kt`" check was wrong: anti-venom+ cannot be made on the isle. IDs are not renumbered |
| O07 | Unlock the sixth Melee mastery (split per style 2026-12-04) | M | `mastery:melee:6` |
| O14 | Unlock the sixth Ranged mastery | M | `mastery:ranged:6` |
| O15 | Unlock the sixth Magic mastery | M | `mastery:magic:6` |
| O08 | First team to 100 boss kills (all bosses, both members summed) | M | `kcTotal:100` |
| O16 | First team to relic tier 2 (added 2026-12-04: every tier but 1) | E | `relicTier:2` |
| O09 | First team to relic tier 3 | E | `relicTier:3` |
| O17 | First team to relic tier 4 | M | `relicTier:4` |
| O18 | First team to relic tier 5 | M | `relicTier:5` |
| O10 | First team to relic tier 6 | M | `relicTier:6` |
| O19 | First team to relic tier 7 | H | `relicTier:7` |
| O11 | First team to relic tier 8 | H | `relicTier:8` |
| O12 | Kill a Player (renamed 2026-12-04; still another team's player in an open PvP zone) | E | PvP death hook |
| O13 | First to 100 collection log slots | M | the collection log's own count (`collection_count_highscores`) |

### 7.7 Totals

| | Tasks | Points |
| --- | --- | --- |
| Easy | 44 | 44 |
| Medium | 39 | 117 |
| Hard | 28 | 140 |
| **All** | **111** | **301** |

(After O06 was dropped and the relic tier / per-style mastery / Voidwaker / mega-rare tasks were added on 2026-12-04; the
shares below were worked out before that.)

Where the points sit: bosses and echoes about 52% (143), drops and gear about 25% (69), skills
about 13% (36), the rest about 10% (28). That follows your starting ideas (bosses heavy). If skilling should count for more, the cheapest
lever is the total-level and maxed tasks, not the 99s.

## 8. Open decisions

1. ~~Point scale~~ **Decided: 1/3/5 everywhere.**
2. ~~Mixed-team raid parties~~ **Decided: every team in the party gets the full points.**
3. ~~Ranking tie-break~~ **Decided: race points, then League Points, then earliest to reach the race total.**
4. ~~Freeze~~ **Decided: claims stay fully visible during a freeze; only the standings freeze.**
5. ~~Wiki hosting~~ **Decided: the server PC.** (Which web server: still to pick when building.)
6. ~~Broadcast defaults~~ **Decided: deaths on, league task lines off.**
7. ~~PvP first kill~~ **Decided: kept (O12, easy).**
8. ~~Task list review~~ **Done 2026-12-04:** every task checked against the code; drops and gear
   moved up a tier; third-age and blood shard kept; revenant weapon (D10) and 100 collection log
   slots (O13) added. O04 (first dragon impling) removed: no implings spawn anywhere reachable
   (only Puro-Puro and the mainland, and no dragon implings even there); IDs are not renumbered. ToA stays one any-level task plus 300+ (split not wanted); no all-combat-99s
   task. Later ideas if wanted: Brimhaven arena, Colosseum waves, ToB hard mode if it gets built.

## 9. Build order

1. `race/` core: task file, claims store, `RaceTracker`, rules 1-7, `::race`, admin commands; unit
   tests.
2. Triggers: level/combat/total, kc hook, clog item, clog slot count, equip, relic tier, league
   link, the `custom` calls (ToA level, raid party teams, slayer, masteries). Also: apply the league
   drop multipliers to the pickpocket rare rolls (blood shard), which skip them today.
3. Ranking switch: standings, `::teams`, scoreboard columns, lead changes, frozen standings.
4. Announcer: cycle batching + supersede, race line format, new defaults, safety valve.
5. Wiki: `gen_race.py`, `leaderboards.html`, live `race-claims.js`; tracker row.
6. Integration tests for a full claim (kill, broadcast, file, ranking), then a real-client check.

## 10. Build notes (2026-12-04)

Everything in section 9 is built except the integration test and the client check. Code is in the
isle module's `race/` package unless named otherwise.

**Pieces**

| Piece | Where |
| --- | --- |
| Task list | `resources/.../race/race_tasks.json`; parsed by `RaceTasks.kt` (trigger syntax in its KDoc) |
| Settings | `race.open` (off by default: nothing is claimed until an admin opens it) and `race.points.easy/medium/hard` in `event-settings.json`, live-reloadable, in the admin panel's "Race tasks" group (`RaceSettings.kt`) |
| Claims | `RaceTracker` + `RaceClaimStore` -> `.data/league/race-claims.json`, also holding the counters (team boss kills, player Slayer tasks), counted only while the race is open. Team totals are worked out from the claims, so changing the points rescales them |
| Triggers | `RaceTriggers` (one function per kind of event), wired up in `RaceScript`; level ups come from `LeagueEventScript`, mastery unlocks from `LeagueMasteryScript` |
| Commands | `::teamtasks` (team points, rank, latest 5 completed tasks, how many are completed); admin `::teamtaskcomplete <task> <team-id> [player] [- reason]`, `::teamtaskaddteam <task> <team-id> [player] [- reason]`, `::teamtaskreopen <task> [- reason]`, `::teamtaskrestore <task> [- reason]` and `::teamtaskhistory [task]` (latest 5 changes) |
| Admin changes | `RaceAdmin` (shared by the commands, the control API and the panel while the server is stopped). Complete (time defaults to now, can be backdated, never in the future), Add team (adds a missed team, keeps the completion's time), Reopen, Restore (puts back exactly what a reopen took away, original players and time; only while the task is open). Admin completes and added teams are broadcast like a player's completion; reopens and restores are silent. Reasons are optional everywhere (decided 2026-12-13) |
| History | `RaceHistory` -> `.data/league/race-history.log`, one JSON line per change, never trimmed: player completions and same-tick joins (`by: game`), admin completes, added teams, reopens (holding the removed completion), restores and resets (count + backup name). `by` is `panel`, the admin's login, or `game` |
| Admin panel | "Team tasks" tab: every task with filter/search, Complete / Add team forms (team, player from its members, optional time and reason), Reopen (prompt with the points lost and an optional reason), and the history with a Restore button on the newest reopen of a task that is still open. Online through the control API (`/race/tasks`, `/race/complete`, `/race/addteam`, `/race/reopen`, `/race/restore`); stopped through `OfflineTeams`. The history is read straight from the file in both cases. Each panel change also lands in the panel's own audit log |
| Ranking | `TeamRanking`: race points, then League Points, then earliest latest-claim. `::teams`, `::myteam`, the scoreboard files, `event.json` freezes and the admin panel all show race points, claims and League Points |
| Broadcasts | `LeagueAnnouncer` holds non-race lines until the end of the tick, drops the ones a claim covers, and caps the rest at 6 per 100 ticks (then "...and N more announcements") |
| Resets | `::teamreset all confirm` and the admin panel's reset-all (online and offline) also clear race claims, after a `race-claims.<time>.bak.json` backup |
| Wiki | `tools/wiki/gen_race.py` -> `wiki/data/race-generated.js`; `wiki/leaderboards.html` + `wiki/assets/race.js`; the server writes `wiki/data/race-claims.js` and `.json` (`RaceWikiFeed`, only when that folder exists relative to the server's working directory; gitignored). Nav link on every page, home page card, tracker row |
| Blood shard | `Pickpocketing.Modifiers.rareMultipliers` (new), set by `LeagueDropMod` to the player's league drop multiplier |

**How each trigger is detected** (differs from the section 4 outline: no `league:` or `custom:`
triggers were needed)

- Levels: only the stat that just levelled is checked (no back-fill); combat, total and maxed use
  "at least". Maxed and the team 99 leave Construction out. Team tasks need every member online and
  are tried again at any member's next level up.
- Kill counts: `CollectionKillCounts` is now an injected singleton that publishes
  `CollectionKillCountAdded`; Barrows chests and the Gauntlet were moved onto it. `kcTotal` adds a
  boss counter once per team per tick, so a duo kill counts once.
- Items, pets and collection log slots: `CollectionLogSlotFilled` (first copy only), plus
  pickpocket loot for the blood shard. Echo uniques: `NpcDropEvents.Rolled` with `EchoPromises.isUnique`.
- Equip: every wear change re-reads what is worn (name prefixes, so charged and (i) variants count).
- Clue caskets, Slayer tasks and superiors: the existing clue and Slayer events.
- Relic tiers: when a team completes a league task, its League Points against the relic thresholds.
- PvP kill: on a player's death, the top damage dealer claims it if they are on another team, the
  two fought in the last 100 ticks (`PvpFights.recentlyFought`, since player hero points are never
  cleared) and the victim died in an open PvP zone.

**Not done / to check**

- The live `.data/league/announcements.json` had the old task-line tiers; they were emptied to
  match decision 6. A fresh file gets the new defaults.
- ~~The admin panel has no claim/unclaim buttons; claim changes are not audited~~: built
  2026-12-13 (Team tasks tab, `race-history.log`, see the pieces table). Not yet clicked through in
  a browser against a running server.
- Which web server serves the wiki is still to pick.
- No integration test yet for a full claim, and nothing has been seen in the client.

