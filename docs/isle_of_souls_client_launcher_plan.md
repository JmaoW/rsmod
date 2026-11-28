# Isle of Souls: one-click, self-updating client plan

Goal: a friend downloads one `Setup.exe`, double-clicks **Isle of Souls**, and lands on the login screen of our
server. They don't install Java or RSProx, run a script or pick a target. When the client changes later, it
updates itself the next time they start it, with no reinstall.

## Status (2026-11-28)

**Built, in `tools/client/` (see its README):**
- the build tool (patches, signed bootstrap, signing key);
- the launcher (remote bootstrap with bundled fallback, hash-checked sync, profile seeding, local
  jav_config server);
- `build.ps1` (jlink runtime + jpackage app image + zip, about 66 MB);
- an Inno Setup script;
- **automatic client restart after a cache change** (added 2026-11-28). The launcher polls the server's
  JS5 master index every 10 seconds and reopens the client when it changes, so players no longer close
  and reopen it themselves after a `packCache` and server restart.

**Tested against a sandbox server:**
- the fallback;
- an update from a local test host;
- rejection of a tampered bootstrap;
- fallback after a corrupted download;
- login on the launcher-built client.

**Still open:**
- picking the real hostname and `updateUrl`;
- compiling the installer, which needs Inno Setup;
- a clean-machine test;
- an outside-network test;
- choosing the default plugins.

## Online playtest checklist (2026-11-28)

**Done in the repo:**
- **`playtest` realm** (migration `V8__add_playtest_realm.sql`). It's a copy of `dev` (auto
  registration, display names, spawn points, XP rate) with `dev_mode = 0` and `ignore_passwords = 0`:
  - new accounts get no mod level;
  - passwords are checked (the one typed when the account was created).

  Switch with `realm = 'playtest'` in `.data/server.toml`, and back with `realm = 'dev'`.
  Tested on a sandbox copy:
  - the migration applied;
  - a new login worked, and the account was created with mod level `player`;
  - a wrong password was refused.
  - **Characters are per realm**, so everyone starts fresh there and dev characters stay in `dev`.
  - Accounts and their mod levels are shared. The five accounts made in `dev` (`jmao`, `noob`,
    `lil jmao`, `holysaint21321`, `baby jmao`) are all `owner`; lower any that belong to friends.
  - League files (`.data/league/*.json`: teams, progress, event) are **not** per realm. Back them up,
    and reset with `::teamreset all` before a playtest if dev progress shouldn't carry over.
- **Wiki Play page** (`wiki/play.html`, settings in `wiki/data/play.js`), linked from every page's nav
  and the home page.

**Still to do:**
1. Forward TCP 43594 on the router to this PC (with a DHCP reservation), allow it in Windows Firewall,
   and set up a DuckDNS name with its updater.
2. Build with
   `.\tools\client\build.ps1 -GameHost <name>.duckdns.org -UpdateUrl http://<name>.duckdns.org/client/bootstrap.json`.
   Back up `.data\client-signing\bootstrap-signing.pk8`.
3. Upload the zip (Google Drive or Dropbox), paste the link into `wiki/data/play.js`, and host `wiki/`
   (GitHub Pages, Netlify or Cloudflare Pages).
4. Test from outside the house, run `packCache`, switch the realm, back up `.data/saves`, set up teams.

## Why auto-update goes in now

The only thing a player can't get without a reinstall is **the launcher they installed**. Everything else
can change later if that launcher already knows where to look for updates:
- the client jars;
- the plugins;
- the server address;
- the Java options.

If v1 ships a fixed client, the first client change means everyone reinstalls once. Then we build auto-update
anyway.

**Decided 2026-11-28:** no real update host yet, and no client changes during the event. So v1 works like
this:
- The launcher has the full update path built in: it fetches a signed bootstrap, checks hashes and downloads
  only what changed.
- The installer **also bundles** the patched client jars, plus a bootstrap that lists them.
- At start-up the launcher tries the remote bootstrap URL first. If that URL isn't reachable or returns 404,
  which is the case today, it uses the bundled copy.
- The remote URL is fixed now, under a hostname you control, for example `http://<your DuckDNS name>/client/`.
- When you later put a bootstrap at that URL (from this PC or any static host), every installed launcher
  starts updating with no reinstall.
- Test the fallback both ways before the event: once with no host, and once with a throwaway local host that
  serves an update.

Extra cost compared with a fixed bundle: about 3-5 h, for the launcher fork, the fallback, the signing key and
a publish script. Hosting is deferred.

## What players have to do today

1. Install Java 21.
2. Install RSProx.
3. Run `docs/friend-setup/setup-rsprox-target.ps1 -ServerIp ... -Modulus ...`. It downloads Blurite's rev 233
   jav_config and world list, rewrites the host, and adds a target to `~/.rsprox/proxy-targets.yaml`.
4. Restart RSProx, pick "Isle of Souls", and launch RuneLite.
5. Copy plugin jars (ToA, NPC highlight, metronome) into `~/.rlcustom/plugins` if they want them.

## What RSProx does for us (and what we have to do instead)

Notes from `~/.rsprox` and `~/.runelite` on this PC:

- RSProx launches **RuneLite 1.11.19**, the last RuneLite build for rev 233. Every jar it needs (about 50 MB)
  is already on this machine in `~/.runelite/repository2`. That includes `client-1.11.19.jar` and
  `injected-client-1.11.19.jar`, and the injected client holds the rev 233 gamepack. The matching launcher is
  `~/.rsprox/runelite-launcher/launcher-2.7.4-SNAPSHOT.jar`.
- At launch, RSProx writes `client-…-patched.jar` and `injected-client-…-patched.jar`. Those patches swap the
  login RSA modulus for RSProx's own key (`~/.rsprox/key.rsa`) and point the client at a local proxy port. It
  starts the client with `jav_config=http://127.0.0.1:<port>/javconfig.ws`.
- It keeps RuneLite's files in a separate home (`~/.rlcustom`).
- The server sends cache data over JS5 on the game port (43594). Cache changes (`packCache`, patched cs2,
  new symbols) reach players without any client update. Auto-update is for the client, plugins and launch
  settings only.

So a direct client needs three things RSProx does today: a client patched with **our** modulus
(`.data/client.key`), a jav_config whose `codebase` is our server, and a self-contained RuneLite home.

`NestRSPS-Client` (the OpenOSRS fork) isn't an option. Its jav_config points at `gamepack_8363289`, an older
revision than rev 233, and OpenOSRS stopped following RuneLite years ago.

## How another server does it: AugustRSPS (checked 2026-11-28)

`AugustRSPSSetup.exe` (29.5 MB) was unpacked without running it.

- **Installer:** Inno Setup 6.3, built from RuneLite's own installer script with the name swapped. It installs
  per user to `%LOCALAPPDATA%\AugustRSPS`, so no admin prompt, and adds shortcuts and an uninstall entry.
- **Contents:** about 128 MB unpacked:
  - `AugustRSPS.exe` + `launcher_amd64.dll` + `config.json`: RuneLite's packr exe stub;
  - `jre\`: a full Java 11 runtime;
  - `AugustRSPS.jar`: a renamed fork of the **RuneLite launcher 2.6.9**. `config.json` starts
    `net.runelite.launcher.Launcher` with `-Xmx768m -Xss2m`.
- **The game client isn't in the installer.** When it starts, the launcher fetches
  `https://august-rsps.com/assets/bootstrap-openosrs.json`, a list of client jars with hashes. It downloads
  them into `~/.augustrunelite/repository2`, checks the hashes and starts `net.runelite.client.RuneLite`.
- So they push a new client to every player by changing one JSON file on their website. The installer never
  changes.

We copy this design. One thing to do differently: their jar still carries RuneLite's own signing certificate
(`CN=runelite`, valid to 2027), so they either never check bootstrap signatures or turned the check off. We
sign with **our own key**.

## How the RuneLite launcher updates a client

The launcher is open source (BSD, runelite/launcher) and already does everything we need:

1. Downloads `bootstrap.json` and `bootstrap.json.sha256`. The second file is a SHA256withRSA signature, which
   it checks against the certificate built into the launcher jar.
2. Reads the artifact list: name, URL, size and SHA-256 hash for each jar. It downloads only the jars whose
   hash changed, into `<home>/repository2`, and checks every hash.
3. Starts the client with the JVM arguments and client arguments listed in the bootstrap.
4. Optional: the bootstrap's `updates` block can tell the launcher to download and run a newer installer.
   This is how the launcher updates itself.

Because the bootstrap carries the client arguments, **`--jav_config <url>` can point at a hosted file.**
Changing the server address then means editing `jav_config.ws` on the update host. Nobody rebuilds or
reinstalls.

## Recommended approach

```
Installed once (Setup.exe, about 40-50 MB)      Fetched and kept up to date by the launcher
%LOCALAPPDATA%\IsleOfSouls\                     https://<update host>/
  Isle of Souls.exe    packr exe stub             bootstrap.json + bootstrap.json.sha256 (signed)
  IsleOfSouls.jar      forked RuneLite launcher   client/*.jar    RuneLite 1.11.19, patched for our server
  config.json          launcher JVM settings      plugins/*.jar   ToA etc.
  jre\                 jlink'd Java runtime       jav_config.ws   codebase = our host
                                                  world_list.ws
~/.isleofsouls/   launcher's home: repository2 (client jars), RuneLite settings, plugins, jagexcache
```

**Launcher fork:** start from the RuneLite launcher version that goes with client 1.11.19 (2.7.x, the same
generation RSProx uses). The changes are small:
- the name and icon;
- the bootstrap URL in `launcher.properties`;
- the home directory (`~/.isleofsouls`, so it never touches a real RuneLite install);
- our certificate in place of `runelite.crt`;
- the uninstall registry key name in `Updater`;
- the `--jav_config` and plugin paths passed through to the client.

**Signing key:** a new RSA key pair, made once.
- The certificate goes into the launcher.
- The private key stays **out of git**: in `.data/` (already ignored), with a backup somewhere safe.
- If the key is lost, nobody can publish updates any more and everyone has to reinstall.

**Update host:** any static HTTPS host works. The bootstrap is signed and every jar is hash-checked, so the
host doesn't need to be trusted, only reachable. Options:
- **Cloudflare R2 or Pages:** free tier, fast, unlisted URL. Recommended.
- **The game server PC itself:** a tiny file server next to rsmod. It's online whenever the game is, but you
  need a certificate for HTTPS and a second open port.
- **A public GitHub release:** not this one. It would publish Jagex's gamepack publicly.

Keep the URL unlisted, because the client jars contain Jagex's game client.

## Step 0 results (spike run 2026-11-28)

Setup:
- a sandbox copy of the server (real `.data` untouched);
- a local HTTP server for jav_config and the world list;
- the test client started directly with `java -cp … net.runelite.client.RuneLite`, with no RSProx and no
  launcher, in an isolated `user.home`.

The scripts are in the session scratchpad (`spike/`).

**What worked:**
- The client started, fetched our jav_config, connected to `127.0.0.1:43594` and downloaded the whole cache
  over JS5 from our server. The "Isle of Souls" window reached the login screen at World 255.
- Java 21 (Temurin) and RSProx's Java 11 both run RuneLite 1.11.19.
- Plugin-hub plugins (ToA, better-npc-highlight, visual-metronome) load from
  `<home>/.rlcustom/plugins` plus `runelite.externalPlugins=…` in the profile. The hub still serves the
  1.11.19 manifest. That's a risk if it ever stops; developer-mode sideloading is the fallback.
- **Login works.** The user logged in on the test client with a fresh account (2026-11-28), which proves the
  patched modulus matches our server key end to end.

**How RSProx really works:**
- RSProx doesn't patch the client itself. It runs its own **fork of the RuneLite launcher**
  (`~/.rsprox/runelite-launcher/launcher-2.7.4-SNAPSHOT.jar`) with:
  - `--rsa=<modulus> --port=<proxy port> --world_client_port=<port> --socket_id=<id> --varp_count=5000`;
  - a bootstrap URL pinned to an old RuneLite commit: `raw.githubusercontent.com/runelite/static.runelite.net/
    cea91b99…/bootstrap.json`. That's how it gets 1.11.19, and every 1.11.19 jar is still on
    `repo.runelite.net`.
- That launcher **can't be used without RSProx running**. It reports the old modulus to RSProx over a local
  socket, which crashes without one, and it requires the RSProx-specific ports.
- **RuneLite 1.11.19 doesn't download a gamepack.** The injected-client jar holds the whole rev 233 client.
  Nothing has to be hosted for it.

**The patches we actually need** (route (a) works; route (b) is moot):
1. **Injected client:** replace the RSA modulus with ours from `.data/client.key`. Keep `varp_count=5000`
   like RSProx does. The port stays at 43594.
2. **Client:** `ClientLoader` refuses any jav_config host that doesn't end in `.jagex.com` or
   `.runescape.com`. RSProx blanks that constant.
3. **Nice to have, also in RSProx's patcher:**
   - rename the RuneLite home folder (RSProx uses `.rlcustom`; we want `.isleofsouls`);
   - set the window title;
   - point `WorldClient` away from RuneLite's live world API, so the world hopper doesn't list real Jagex
     worlds.
4. **Not needed:** dev tools (they need RSProx's extra runelite-api patch). Don't pass `--developer-mode`.

RSProx's `net.rsprox.patch.runelite.RuneLitePatcher` (inside that launcher jar) works fine as a library.
`patch(injected, modulus, 43594, 5000)` and `patchLocalHostSupport(client, port, name, true)` produced
working jars. It re-signs the client jar with a key from `~/.rsprox/signkey`, which a direct launch doesn't
need. Our build tool can either call that class (after checking RSProx's licence) or reimplement the two real
patches with ASM. They're two constant swaps, so reimplementing is small and removes the RSProx dependency.

**One design change:**
- RuneLite reads `--jav_config` with okhttp, so it must be **an http(s) URL. `file:` won't work.**
- RSProx solves this by serving it from its own local HTTP server. Our launcher should do the same: start a
  tiny HTTP server on `127.0.0.1:<random port>` that serves the bundled jav_config and world list, then pass
  that URL to the client.
- That needs no extra port on your router and works with no update host. Later the update host can serve
  jav_config instead.
- The game connects to the **codebase** host from jav_config on port 43594. The world list (param 17) wasn't
  even fetched until the world switcher opened.

## Steps

### 0. Spike: DONE 2026-11-28, login confirmed (see "Step 0 results")

### 1. Server reachability (30 min)

- **Decided:** the server runs on this PC, with TCP 43594 forwarded on the router.
- Still to do:
  - pick a **hostname** (for example a free DuckDNS name with its updater), so a new home IP needs no new
    download;
  - open 43594 in Windows Firewall;
  - test from outside the house.
- The same hostname goes into the launcher's update URL (see "Why auto-update goes in now").

### 2. Launcher fork + signing key (2-3 h)

- Copy the launcher source into `tools/client-launcher/`, or a separate repo if you'd rather keep rsmod
  clean, and make the changes listed above.
- Make the key pair and a `sign-bootstrap` step.
- Test it on this PC against a local folder served over HTTP before any real hosting exists.

### 3. Publish script: `tools/client-bundle/publish.ps1` (2-3 h)

One command, for example `.\tools\client-bundle\publish.ps1 -Host isleofsouls.duckdns.org`, that:

1. Takes the pinned RuneLite 1.11.19 jar set. Snapshot it outside git, because it's third-party binaries.
2. Patches the client with the modulus read from `.data/client.key` (route chosen in step 0).
3. Writes `jav_config.ws` and `world_list.ws`. The world-list byte layout is already in
   `setup-rsprox-target.ps1`. Build them from scratch so nothing depends on Blurite.
4. Adds the plugin jars and a default RuneLite profile:
   - GPU on;
   - the event's useful plugins on;
   - plugins that call live Jagex or RuneLite services off (hiscore lookups, XP updater, loot tracker sync).
5. Writes `bootstrap.json` with sizes, hashes, the JVM arguments and `--jav_config https://<host>/jav_config.ws`,
   then signs it.
6. Uploads only the changed files. Upload jars first and the bootstrap last, so players never see a bootstrap
   that points at missing jars.

A client update later is: change something, run `publish.ps1`, and players get it on their next launch.

### 4. Installer (1-2 h)

- Use packr + Inno Setup with RuneLite's own `.iss` script, as AugustRSPS does, or `jpackage` +
  Inno Setup. Either way, install per user to `%LOCALAPPDATA%\IsleOfSouls` with no admin prompt and add
  shortcuts.
- The installer holds only the launcher and a jlink'd Java runtime, so it rarely needs rebuilding.

### 5. Test on a clean machine (1-2 h)

- **Windows Sandbox** (built into Windows 11 Pro) stands in for a friend's PC: install, launch, log in.
- Publish a trivial client change (for example a new default setting), relaunch, and check that it updates.
- Break a hash on purpose, and break the signature on purpose. The launcher must refuse both.
- Test from outside the house (for example a laptop on a phone hotspot) to prove the port forward and DNS.
- Check that the cache downloads on first run, a `packCache` change arrives without a client update, plugins
  load, and the ToA plugin still sees its rooms.

### 6. Distribution

- Put a Download button on the event wiki (`wiki/`) that links to `Setup.exe` on the update host. The
  installer is too big for Discord.
- Short instructions: unsigned exes trigger SmartScreen, so players click **More info → Run anyway**.

### 7. Keep RSProx for development

The developer setup doesn't change: RSProx stays useful for packet inspection. `docs/friend-setup` can be
retired once the launcher works.

## Later (not needed for v1)

- **Launcher self-update** through the bootstrap's `updates` block. The code is already in the fork; it just
  stays unused until a launcher change is needed.
- **Diff updates:** the launcher supports patch files so small changes don't re-download whole jars. Jars here
  are only about 40 MB, so whole downloads are fine.
- **Release channels:** a second bootstrap URL for testing a client change on your own PC first.
- **Mac and Linux:** the update host and bootstrap are shared. Each OS needs its own installer and Java
  runtime.
- **Code-signing certificate** for the installer, to get rid of the SmartScreen warning. It costs money
  yearly.
- **Moving off rev 233** to a newer revision someday: publish a new client through the same path. The launcher
  stays the same.

## Decisions

- **Game server:** this PC, port 43594 opened on the router (decided 2026-11-28). The hostname is still to
  pick.
- **Update host:** deferred. v1 bundles the client and falls back to it, and the remote URL is fixed in the
  launcher now.
- **Platforms:** Windows only (decided 2026-11-28).
- **Plugins:** decide later which ones are on by default. ToA, better-npc-highlight and visual-metronome are
  proven to load.
- **Patcher:** reimplement the two required patches with ASM (recommended), or call RSProx's
  `RuneLitePatcher` after checking its licence.
