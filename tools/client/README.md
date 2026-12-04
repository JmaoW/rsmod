# The Nest RSPS client and launcher

A one-click Windows client for players: no Java install, no RSProx, no setup script. It's RuneLite 1.11.19
(the last RuneLite build for revision 233), patched to talk to our server, behind a small launcher that can
update the client later without a reinstall.

Background, decisions and the spike results are in `docs/isle_of_souls_client_launcher_plan.md`.

## What a player gets

`The Nest RSPS.exe` (from the zip, or later `TheNest-Setup.exe`). Each time it starts, it:

1. Fetches `bootstrap.json` + `bootstrap.json.sig` from `updateUrl` and checks the signature against the
   public key built into the launcher. If that fails for any reason (no host yet, offline, bad signature,
   bootstrap needs a newer launcher), it uses the signed bootstrap bundled in the install.
2. Brings `%USERPROFILE%\.thenest\repository` (client jars), `plugins` and `launcher` (jav_config
   template) in line with the bootstrap:
   - files whose SHA-256 already matches are kept;
   - the rest are copied from the bundle when it has the same file, or downloaded from next to the
     bootstrap;
   - every file is hash-checked.

   If a remote update fails part-way, it falls back to the bundled client.
3. On first run, writes a RuneLite profile with `config/profile-defaults.properties` and the plugin list.
4. Serves jav_config and the world list on `127.0.0.1:<random port>`. RuneLite only accepts an http(s)
   jav_config URL, so the launcher hosts it locally and no web server is needed anywhere else. The same
   server hands RuneLite the GE price snapshot (see "GE prices" below).
5. Starts the client with the bundled Java 21 and waits for it to exit.
6. While the client runs, asks the game server for its cache index every `cachePollSeconds` (default 10).
   It's a short JS5 request on port 43594 with no login (`CacheWatcher`).
   - **If the index changed, the launcher closes and reopens the client** so it loads the new cache.
   - The index only changes after a `packCache` and a server restart. That restart has already
     disconnected everyone, and the server refuses logins from clients that still hold the old index, so
     the client can't be in game when this happens.
   - Players see "connection lost", then the client reopens by itself a few seconds after the server is
     back, and they log in again. They don't have to close and reopen it themselves.
   - A server restart without a cache change triggers nothing.
   - Turn it off with `restartOnCacheChange=false`.

Everything RuneLite writes lives in `%USERPROFILE%\.thenest`: settings, plugins, the game cache and
logs. The patched client uses that folder instead of `.runelite`, so it never touches a real RuneLite or
RSProx install.

Logs for support:
- `.thenest\logs\launcher.log`;
- `.thenest\logs\client-console.log`.

## Building

Needs a JDK 21+ with `jlink` and `jpackage`. The script finds Gradle's JDK 21 download on its own, or you can
pass `-Jdk`. It also needs the RuneLite 1.11.19 jars, which RSProx already put in `~/.runelite/repository2`.
Each one is hash-checked against `runelite/runelite-1.11.19.json`. Pass `allowDownload=true` in
`client.properties` to fetch any missing jars from repo.runelite.net.

```powershell
.\tools\client\build.ps1 -GameHost thenest.duckdns.org
```

Options:
- `-UpdateUrl <url>`;
- `-SkipZip`;
- `-Installer`, which needs Inno Setup 6;
- `-AppVersion 1.0.1`;
- `-BuildDir <folder>`, to build somewhere else while a client started from `build\dist` is running
  (its files are locked, so the normal build can't clear the folder).

Output goes to `tools\client\build\`, which git ignores:

| Path | What it is |
|---|---|
| `dist\The Nest RSPS\The Nest RSPS.exe` | the app image: launcher, bundled client, Java runtime |
| `TheNest-Windows.zip` | the same, zipped for players (about 66 MB) |
| `TheNest-Setup.exe` | per-user installer (with `-Installer`) |
| `publish\` | `bootstrap.json(.sig)` + artifacts, to upload to the update host |

### What the build tool patches

`src/buildtool/isleofsouls/buildtool/IsleBuild.java` rewrites class-file constants. No ASM is needed: constant-pool
entries are referenced by index, not offset.

- **Injected client:** the login RSA modulus becomes the one in `.data/client.key`. That's the one long hex
  constant, and the build fails unless exactly one is found.
- **Injected client, host check:** the gamepack refuses to start (`error_game_invalidhost`) unless the
  jav_config codebase is a Jagex host, ends in `127.0.0.1` or is `192.168.1.x`. So a client built for a
  public IP or a DuckDNS name fails, while local tests pass. The `"127.0.0.1"` constant, used only in
  `host.endsWith("127.0.0.1")`, is blanked so every host passes. The build fails unless exactly one is
  found.
- **Client:**
  - `ClientLoader`'s `.jagex.com` jav_config host check is blanked (the same thing RSProx does);
  - `RuneLite`'s `.runelite` home folder becomes `homeDir`;
  - `runelite.title` becomes `appName`.
- **Jar signature:** RuneLite's signature is stripped from the client jar, because the edited classes no
  longer match it. Nothing in RuneLite checks it when the client is started directly.

The build fails loudly if a patch doesn't apply exactly, for example on a different RuneLite version.

## GE prices (loot beams)

RuneLite's Ground Items plugin gets GE values from api.runelite.net, and its value colours and loot beams
depend on them. That site only serves prices to the newest RuneLite version: 1.11.19's address
(`/runelite-1.11.19/item/prices.js`) returns 404, so without help the client has no GE prices at all.

- `config/item-prices.json` is a snapshot of the real price list: id, name, GE price and wiki price for
  about 4,700 tradeable items. Prices above 2,147,483,647 are capped, because 1.11.19 reads prices as
  int and rejects the whole list on one overflow.
- The build ships it as a `config` artifact, so a bootstrap update can refresh prices without a reinstall.
- The launcher serves it at `http://127.0.0.1:<port>/runelite-api/item/prices.js` and starts the client with
  `-Drunelite.http-service.url=http://127.0.0.1:<port>/runelite-api`, a setting RuneLite reads itself, so no
  jar patch is needed.
- Every other RuneLite API call now gets a 404 from the launcher instead of going to api.runelite.net:
  the world list, XTEA key uploads, loot tracker sync, RuneLite account config sync. None of them matter on
  our server, and private-server data stays on the player's PC. The client logs one harmless
  "Error looking up worlds" warning at startup.

To refresh prices, run this, then rebuild. It reads the newest RuneLite version from static.runelite.net
and downloads that version's price list.

```powershell
.\tools\client\update-prices.ps1
```

## The signing key (back it up)

The first build creates `.data/client-signing/bootstrap-signing.pk8` (private) and `bootstrap-signing.pub`.
`.data` is git-ignored.
- The public key is built into every launcher, and launchers accept only bootstraps signed with the
  private key.
- **If `bootstrap-signing.pk8` is lost, installed launchers can never be updated again**, and every player
  has to reinstall.
- Keep a copy somewhere safe, off this PC.

## Settings (`client.properties`)

Settings marked `[launcher]` are baked into the launcher, so changing them means everyone reinstalls:
- `appName`;
- `homeDir`;
- `updateUrl`.

Everything else goes into the signed bootstrap, so it can change with an update:
- `gameHost`;
- the world settings;
- the plugins;
- the profile defaults;
- the client jars.

**`updateUrl` must point at a hostname you control before the first installer reaches players.** The
placeholder `.invalid` address never resolves, which is fine for testing because the launcher falls back to
the bundle. The build prints a warning while the placeholder is in place.

## Publishing an update later

1. Change what you need: a client patch, plugins, `gameHost`, profile defaults.
2. Run `build.ps1` with the real `-UpdateUrl` and `-GameHost`.
3. Upload the contents of `build\publish\` so that `bootstrap.json` sits exactly at `updateUrl`.
   Upload the artifacts first and `bootstrap.json` + `.sig` last, so players never see a bootstrap that
   points at missing files.

Players pick up the update the next time they start the launcher. Every build gets a new serial (Unix time),
and a launcher uses the remote bootstrap only when its serial is at least the bundled one.

## Tested (2026-11-28, against a sandbox server)

- **Fresh install, no update host:** falls back to the bundle, installs 34 files, seeds the profile, starts
  the client, downloads the cache over JS5 and loads the three plugins.
- **Second launch:** nothing copied.
- **Update host with a newer bootstrap:** downloads only the one changed jar; the window title showed the
  v2 change.
- **Tampered bootstrap on the host:** signature rejected, bundle used.
- **Corrupted jar on the host:** hash mismatch, falls back to the bundle.
- **An old client jar still in use:** left in place and logged.
- **Login on the launcher-built client:** worked, which confirms the build tool's own modulus patch.
- **Automatic restart:**
  - The server was restarted with a different JS5 cache (the sandbox's `js5` swapped for vanilla). The
    launcher noticed 3 seconds after the server came up and reopened the client, which connected to the
    new server.
  - A server restart on the same cache left the client alone.
  - Login on the reopened client worked, so it really loaded the new cache: the server refuses clients
    holding an old cache index.
  - Each poll takes about 27 ms.

Not tested yet:
- the Inno Setup installer (Inno Setup isn't installed here);
- a clean Windows machine (use Windows Sandbox);
- play from outside the home network.
