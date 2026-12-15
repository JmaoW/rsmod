# Isle of Souls admin panel: plan

Status: planned and built 2026-11-28. See "As built" at the end for where the build differs from
the plan, and `server/admin-panel/README.md` for how to run it.

A control panel for running the server during the event: start, stop and restart it, manage teams,
edit realm and event settings (live wherever that is safe), manage accounts, and take backups.

## Decisions (2026-11-28)

| Question | Decision |
| --- | --- |
| Where the panel is used | The server PC only. It listens on `127.0.0.1`, and its port is never forwarded (only 43594 is). |
| Who starts the server | The panel. It runs the server as its own child process, so it can restart it and bring it back after a crash. |
| Settings that need a restart | Make as many live as possible. The audit below sorts every setting into "already live", "small work" and "not worth it". |
| Ban and mute | Not now. The `characters.banned_until` / `muted_until` columns exist, but nothing checks them yet. |
| v1 extras | Backups, players and accounts (mod level, password reset, kick, send home), broadcast, audit log. |

## Architecture

```
 browser (127.0.0.1:<panel port>)
        |
        v
 admin panel process  (server/admin-panel, plain Kotlin/JVM)
   - starts/stops the server child process, keeps its console log
   - serves the web page (static HTML/JS, same style as wiki/)
   - edits config files and game.db directly while the server is DOWN
   - takes backups
        |  HTTP on 127.0.0.1, secret token (made by the panel, passed to the server at launch)
        v
 game server: control API (new, small; JDK com.sun.net.httpserver, no new dependency)
   - every request is queued onto the game thread, like a :: command
   - used for everything live: clean shutdown, reloads, teams, players, broadcast
```

Why it is split this way:

- **Restarting needs something outside the server.** `::reboot` only ends the process
  (`SafeServiceExit.terminate()`).
- **A clean stop must be requested from inside.** On Windows, killing the child process skips the
  JVM shutdown hook, so players would not be saved. The panel asks the server's API to shut down
  (now, or with the `slowreboot` countdown), waits for it to exit, and only kills it if it hangs
  past a timeout, after warning you.
- **Changes to online players have to go through the server.** For example, the character save
  writes `accounts.modlevel` back when a player logs out, which would undo a direct database edit.

Running the server: the panel launches the built distribution (`gradlew :server:app:installDist`
output) with the working directory set to the repo root, so `.data/` resolves exactly as it does for
`gradlew run`. A "Build" button reruns `installDist`, and only while the server is down (the jars are
locked while it runs). It never runs `packCache`; that stays manual for now.

## Live-settings audit

Checked in the code on 2026-11-28.

### Already live: needs only a reload trigger

Content reads `EventSettings.current` each time it needs a number, and `EventSettingsScript.apply()`
already pushes the few values kept elsewhere. A "reload event-settings.json" API call (parse; if that
fails, keep the old settings and report why; then `apply()`) makes all of these live:

| Key | Takes effect |
| --- | --- |
| `xpMultiplier` (base, byRelicTier, combatBonus, combatBonusTier) | next XP drop |
| `dropMultiplier.byRelicTier` | next kill |
| `revenantEtherMultiplier`, `zulrahScaleMultiplier` | next kill |
| `petOdds` | next roll |
| `pvp` (all four areas) | next tick: `PvpScript.tick` refreshes the Attack option and overlay |
| `supplies` | next kill / ration |
| `toa`, `tob`, `cox` (party caps, paths, unique multipliers) | next party / raid / loot roll |
| `gauntletNodesDeplete` | next node gathered (pushed by `apply()`) |
| `gauntletShardMultiplier` | next reward chest opened |
| `farmingGrowthMultiplier` | next growth stage (pushed by `apply()`); stages already scheduled keep their time |
| `autosave` (intervalTicks, requestDelayTicks) | next tick (pushed by `apply()`) |
| `announcements.json` | live today via `::announcereload` (`LeagueAnnouncer.reload()`) |
| `teams.json` | live today via `::teamreload` (`LeagueTeams.reloadRoster()`) |

Realm settings are also already live: `RealmConfigUpdater` swaps `Realm.config` on the game thread,
and `::realm` writes the row to `game.db`. The login code reads `realm.config` for each new connection.

| Realm field | Takes effect |
| --- | --- |
| `login_message`, `login_broadcast` | next login |
| `require_registration`, `ignore_passwords`, `dev_mode`, `auto_assign_display_names` | next login (`dev_mode` also changes dev teleport-click speed at once) |
| `player_xp_rate_in_hundreds` | new characters only, and `baseXpRate` in event-settings overrides it at every login |
| `spawn_coord` | new characters only, and the Soul Wars lobby spawn hook overrides it |
| `respawn_coord`, `global_xp_rate_in_hundreds` | **nothing reads these.** The panel shows them as "no effect" |

### Small work: a line or a few each

Each of these is copied into its own holder when the server starts. The reload re-pushes them.

| Key | Holder | Takes effect |
| --- | --- | --- |
| `fightCaveMode` | `FightCaves.settings` | new runs (a run copies its mode in `createRun`) |
| `infernoMode` | `Inferno.settings` | new runs |
| `colosseum` | `Colosseum.settings` | new runs (waves copied at entry); the Glory gates apply at once |
| `respawnSpeed` | `RespawnSpeed.speed` | next death/depletion (same as `::respawnspeed`) |
| `godWarsCrossingItems` | `GodWarsCrossingItems.required` | at once (same as `::gwditems`) |
| `baseXpRate` | `player.xpRate` | today applied at login only. The reload also sets it on everyone online |

### Medium work: worth it, with care

`taskPoints`, `relicPointThresholds` and `masteryPointsPerTask` are already read live, but team
points are **recalculated** from completed tasks (`LeagueTaskTracker.points`). So changing
`taskPoints` rescales every team's points after the fact: standings, the leader, and relic tiers
reached. To make that clean, the reload has to:

1. refresh every online member's league varps (`TeamMembership.refresh`), so the points counter and
   relic screen update;
2. re-sync the leader (`LeagueStandings.syncLeader`) and rewrite the leaderboard files;
3. warn in the panel before saving: "this changes points already earned".

Lowering a threshold or a tier's points never takes away a relic that has already been picked
(they are checked only when choosing). The existing caveat still applies: the numbers printed on
client screens come from the cache, so labels can show the old values.

### Not worth it: restart only

| Setting | Why |
| --- | --- |
| `server.toml` `realm` | Swapping realms means a different set of characters; everyone has to be logged out anyway. The panel saves it and offers a restart. |
| `server.toml` `world` | Same: restart only. |
| Anything that needs `packCache` (symbols, cache edits) | Changes the cache that clients download; a restart is unavoidable. Connected launcher clients already restart themselves when the cache changes. |

The panel marks every field **Live**, **New runs/logins** or **Restart** so it is clear what a save
does.

## Features by section

**Server**
- Start / stop / restart. Stop and restart choose "now" or "countdown N minutes" (`slowreboot` timer
  plus a broadcast). Stop always shuts down cleanly through the API, and the panel kills the process
  only after a timeout, and asks before it does.
- Bring the server back if it crashes (on by default during the event; the panel says it happened).
- Status: up/down, uptime, players online, tick time (shows "running slow" when cycles overrun).
- Console: live log tail with errors and warnings highlighted, search, download.
- Build (server down only): `installDist`, with its output shown.

**Teams and event**
- Teams with members, points, task count, rank. Create, rename, delete. Move players between teams.
- Reset one team's or every team's progress (typed confirmation, backup taken first).
- Freeze / unfreeze the standings (`LeagueEvent`).
- Live through the API when the server is up; edits `teams.json` directly when it is down.

**Settings**
- One form per source: event settings (grouped: XP, drops, relics/points, raids, minigames, PvP,
  supplies, farming, autosave, respawn), announcements, realm rows, `server.toml`.
- Checked against the same parsers the server uses before saving (a shared validation step, so the
  panel and the server never disagree). A raw JSON view for anything the forms miss.
- Saving writes the file (after a backup), then calls the reload if the server is up, and shows the
  result: which keys changed and when each takes effect.

**Players and accounts**
- Online players: name, team, location, time online. Kick; send home (Soul Wars lobby).
- All accounts: mod level (player / moderator / admin / owner), reset password, last login. Online
  players are changed through the API, offline ones in `game.db`.
- Flag "every account is owner" as a warning before an online playtest.

**Broadcast**: a message to everyone online, in the league chat style.

**Backups**
- Snapshot `game.db` (SQLite online backup, safe while the server runs) plus `.data/league/*` into
  `.data/backups/<timestamp>-<reason>/`.
- Taken automatically before every restart, team reset, settings save and account change; also on a
  timer (for example every 30 minutes) and on demand. Keep the last N.
- Restore only while the server is down, after taking a backup of the current state first.

**Audit log**: every panel action with time, what changed (old to new) and the result, kept as JSON
lines in `.data/admin/audit.log` and shown in the panel.

## Security

- The panel binds to `127.0.0.1` only. The server's control API binds to `127.0.0.1` only and
  refuses requests without the token. The panel creates a new token at every server launch and passes
  it in an environment variable, never on the command line or in a file.
- The panel page has a password (a hash stored in `.data/admin/`), so other programs or other
  Windows users on the PC cannot drive it, and its requests are protected against cross-site use
  (Origin check plus a CSRF token).
- If the server is started without the panel (IntelliJ, `gradlew run`), the control API stays off.

## Phases

1. **Supervisor**: `tools/admin-panel` module, launch/stop/kill of the child process, log capture,
   status, crash restart, backups, audit log, the page shell and login.
2. **Control API in the server**: endpoint and token, game-thread queue, clean shutdown and
   countdown, status (players, tick time), broadcast, kick, send home.
3. **Live settings**: the reload for event settings (already-live keys plus the small-work holders and
   `baseXpRate`), the medium-work points resync, realm updates through `RealmConfigUpdater`,
   announcements and teams reloads.
4. **Settings UI**: the forms, shared validation, Live/New/Restart labels, the warnings.
5. **Teams and event UI**: the roster, moves, resets, freeze, live and offline paths.
6. **Accounts**: mod levels and password resets, online and offline.
7. **Testing**: unit tests for parsing, validation and backups; integration tests for every API call
   (game thread, reload results); a sandbox run of the whole panel against a copy of `.data` (never
   the real one); then a walk-through with you on the real server.

Later, if wanted: ban and mute (needs the login and chat checks), scheduled restarts, a pack-cache
button, a leaderboard view, moving the currently hard-coded numbers (mining/woodcutting deplete
chance, God Wars kill count and respawn, dungeon timers, Brimhaven fee, Hunllef multiplier) into
event-settings.

## Things to watch

- Never kill Java processes by name: the panel tracks its own child process only.
- Tests and sandbox runs use a copy of `.data`; port 43594 is hard-coded, so a sandbox server cannot
  run next to the real one.
- `EventSettings.current` is static; tests that reload it must put it back.
- Every API handler runs on the game thread; long work (backups, file writes) happens in the panel,
  not in the server.

## As built (2026-11-28)

Run it with `.\admin-panel.ps1` from the repository root (details in `server/admin-panel/README.md`).

**Where the code is**

| Part | Where |
| --- | --- |
| Panel (supervisor, page, backups, audit, sign-in) | `server/admin-panel/` (Gradle `:server:admin-panel`), page in `src/main/resources/panel/` |
| Control API in the server | `content/areas/misc/isle-of-souls/.../admin/` (`AdminApiScript`, `AdminActions`, `AdminRoutes`, `AdminHttpServer`, `GameThreadQueue`, `ServerStats`, `RealmRows`) |
| Live settings reload | `event/EventSettingsReloader.kt`, plus `::eventreload` (`EventReloadScript`) |
| Settings schema shared by both | `event/EventSettingsKeys.kt`: every key, its kind, default, help and timing, and the diff |
| Team rename and delete | `TeamRoster.rename/delete`, `LeagueTeams.renameTeam/deleteTeam` (delete clears that team's progress after a backup) |
| Team tasks tab (2026-12-13) | Complete / Add team / Reopen / Restore and the team task history. Server side in `race/RaceAdmin.kt` + `RaceHistory.kt` (`.data/league/race-history.log`), API `/race/*` in `AdminRoutes`, stopped-server path in `OfflineTeams`. Details in `docs/isle_of_souls_race_tasks.md` section 10 |

**Where it differs from the plan**

- The module lives in `server/admin-panel`, not `tools/admin-panel`: the Gradle build only
  includes `api/`, `content/`, `engine/` and `server/`, and the panel reuses the server's own
  parsers and `LeagueTeams` for checks and offline team edits.
- The server's console goes to a file, `.data/admin/logs/server-<time>.log`, rather than a pipe
  to the panel. That way the server keeps running and logging when the panel is closed. For the same
  reason the running server's pid, API port and token are kept in `.data/admin/server-session.json`
  (deleted when it stops), so a panel opened later picks the server up again. The plan said the token
  would never be written to a file; it is now, inside `.data/`, which git ignores.
- First-run setup needs a one-time code printed in the panel's console, so another program on the
  PC cannot set the password first.
- Ports: panel 8095, control API 43610 (both in `.data/admin/panel.json`).
- Event settings saved from the form are written pretty-printed, so hand-made blank lines and key
  order in the file are not kept.
- `godWarsCrossingItems` was missing from `EventSettings`' known keys, so it was logged as an
  unknown setting; fixed.

**Live settings, as built**

- The reload parses the whole file with all five parsers (`EventSettings`, `FightCaveSettings`,
  `InfernoSettings`, `RespawnSettings`, `GodWarsSettings`) before changing anything, then pushes
  `EventSettings.current`, the Gauntlet, farming and autosave values, the Fight Cave, Inferno and
  Colosseum settings (new runs), respawn speed, God Wars crossing items, and the base XP rate on
  everyone online.
- A change to `taskPoints`, `relicPointThresholds` or `masteryPointsPerTask` refreshes every online
  team member (`TeamMembership.refresh`), re-syncs the leader without announcing it, and rewrites
  the scoreboard files. The panel previews the change and asks before saving.
- Realm rows: the panel writes the row to `game.db`, then asks the server to re-read it
  (`/reload/realm`, applied through `RealmConfigUpdater` on the game thread). This takes effect
  from the next login.
- Mod levels: while the server runs, these go through the API (an online player changes at once,
  and the database is updated too). While it is stopped, the panel writes them to `game.db`. Game
  passwords are hashed with the server's Argon2 settings and written straight to `game.db`.

**Launch details**

- The server is started with its classpath in an argument file (`.data/admin/server-classpath.args`).
  Written out in full, its 228 jars make a command line close to Windows' 32k limit.
- The panel's own Windows start script uses `lib\*`: Gradle's generated one lists every jar on a
  single `set CLASSPATH=` line, which cmd refuses ("The input line is too long").

**Tested (2026-11-28)**

- Unit tests: the settings schema and diff (every field's default is accepted by the server's
  parsers; numbers compare by value), team rename and delete, the API's HTTP layer, queue, tick stats
  and config, and the panel's sign-in, CSRF and Host checks, backups (VACUUM INTO, prune, restore),
  settings checks, `game.db` access, offline teams and the classpath reader.
- Integration tests (run on a copy of `.data`): `EventSettingsReloaderTest` (pushes, a bad file
  changes nothing, task points recalculate team members' points), `AdminActionsTest` (teams,
  freeze, kick, countdown and cancel, broadcast), plus `EventSettingsScriptTest`,
  `LeagueTeamTasksTest` and `TeamCommandsTest`, which still pass.
- An end-to-end run of the panel and server on a copy of `.data` in the browser: first-run setup;
  start; live event settings save (the server reported the changes and recalculated points); team
  create/add/rename/reset/delete; freeze; a mod level change through the API; a realm login message
  applied live; broadcast; countdown stop and cancel; restart; closing and reopening the panel (it
  picked up the running server); a killed server restarted automatically after a backup; stop; team
  edits, a settings save and server.toml written with the server stopped; Build failing cleanly;
  restore; audit log.
- Not tested: a real game client logged in during any of this (kick, send home, mod level on an
  online player, broadcast reaching a player), and Build in the real repository.
