# The Nest RSPS admin panel

A page at `http://127.0.0.1:8095/` for running the event server: start, stop and restart it, follow
its console, manage teams and accounts, change settings (live wherever the server can take them) and
keep backups. Design and decisions: `docs/isle_of_souls_admin_panel_plan.md`.

## Running it

From the repository root:

```powershell
.\admin-panel.ps1
```

This builds the panel (`gradlew :server:admin-panel:installDist`), starts it and opens the page. On
the first start the page asks for a password and the **setup code printed in the panel's console**.

The panel runs the game server itself, so do not also start the server from IntelliJ or
`gradlew run` (Start refuses while port 43594 is taken). The first time, press **Build** on the
Server tab: it runs `gradlew :server:app:installDist`, which is what Start launches. Build again after
pulling or changing server code (Build only runs while the server is stopped).

Closing the panel leaves the server running. Opening the panel again picks it up (the pid, control
API port and token are kept in `.data/admin/server-session.json` while the server runs).

## What it touches

| Path | What |
| --- | --- |
| `.data/admin/panel.json` | the panel's options and password hash |
| `.data/admin/logs/server-*.log` | the server's console, one file per start |
| `.data/admin/audit.log` | every panel action (JSON lines) |
| `.data/admin/server-session.json` | the running server's pid, API port and token (deleted when it stops) |
| `.data/backups/<time>-<reason>/` | backups: `game.db`, `.data/league/*`, `server.toml` |
| `.data/league/*.json`, `.data/server.toml`, `.data/saves/game.db` | the settings it edits |

## How it talks to the server

The server starts a control API (`content/areas/misc/isle-of-souls/.../admin/`) only when the panel
launched it: the panel passes `ISLE_ADMIN_API_PORT` (default 43610) and a random
`ISLE_ADMIN_API_TOKEN`. The API listens on 127.0.0.1 and every call runs on the game thread. Never
forward the panel port (8095) or the API port; only 43594 should be reachable from outside.

Options in `.data/admin/panel.json`: `panelPort`, `apiPort`, `autoRestart`, `backupIntervalMinutes`,
`keepBackups`, `stopTimeoutSeconds`, `jvmArgs`.
