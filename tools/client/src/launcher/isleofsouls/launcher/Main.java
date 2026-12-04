package isleofsouls.launcher;

import isleofsouls.common.Json;
import isleofsouls.common.Signing;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * The Nest RSPS launcher.
 *
 * <ol>
 *   <li>Reads the signed bootstrap from the update URL; if that fails (no host yet, offline, bad
 *       signature, too new for this launcher) uses the signed bootstrap bundled in the install.
 *   <li>Brings {@code ~/<homeDir>/repository} and {@code plugins} in line with it: files whose
 *       hash already matches are kept, others are copied from the bundle or downloaded.
 *   <li>Seeds a RuneLite profile on first run.
 *   <li>Serves jav_config and the world list on 127.0.0.1 and starts the client with this
 *       install's Java runtime, then waits for it to exit.
 * </ol>
 */
public final class Main {
    static final int LAUNCHER_VERSION = 1;
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._+-]+");
    /** Config artifact holding RuneLite's GE price list (built from tools/client/config/item-prices.json). */
    static final String PRICES_FILE = "item-prices.json";

    private final String appName;
    private final Path home;
    private final Path bundle;
    private final URI updateUrl;
    private final PublicKey key;
    private final Splash splash;
    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    /** A verified bootstrap and the base URI its artifact paths are relative to. */
    private record Source(String label, URI base, Map<String, Object> boot) {
        long serial() {
            return ((Number) boot.get("serial")).longValue();
        }
    }

    private Main(Properties lp, PublicKey key, Splash splash) {
        this.appName = lp.getProperty("appName", "The Nest RSPS");
        this.home = Path.of(System.getProperty("user.home"), lp.getProperty("homeDir", ".thenest"));
        this.bundle = bundleDir();
        this.updateUrl = URI.create(lp.getProperty("updateUrl"));
        this.key = key;
        this.splash = splash;
    }

    public static void main(String[] args) {
        Properties lp = new Properties();
        PublicKey key;
        try (InputStream in = Main.class.getResourceAsStream("launcher.properties");
             InputStream kin = Main.class.getResourceAsStream("signing.pub")) {
            lp.load(in);
            key = Signing.publicKey(kin.readAllBytes());
        } catch (Exception e) {
            throw new IllegalStateException("Launcher is missing its built-in settings", e);
        }
        String name = lp.getProperty("appName", "The Nest RSPS");
        Path homeDir = Path.of(System.getProperty("user.home"), lp.getProperty("homeDir", ".thenest"));
        Log.init(homeDir.resolve("logs/launcher.log"));
        Log.info("=== " + name + " launcher v" + LAUNCHER_VERSION + ", Java " + System.getProperty("java.version")
            + ", home " + homeDir);
        Splash splash = Splash.show(name);
        Main m = new Main(lp, key, splash);
        try {
            int exit = m.run();
            System.exit(exit);
        } catch (Throwable t) {
            Log.error("Launch failed", t);
            splash.error(name, name + " could not start:\n" + t.getMessage()
                + "\n\nDetails are in " + Log.file());
            System.exit(1);
        }
    }

    private static Path bundleDir() {
        String prop = System.getProperty("isleofsouls.bundle");
        if (prop != null && !prop.isBlank()) {
            return Path.of(prop);
        }
        try {
            Path jar = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return jar.getParent().resolve("bundle");
        } catch (Exception e) {
            return Path.of("bundle");
        }
    }

    private int run() throws Exception {
        splash.status("Checking for updates...");
        Source bundled = readBundled();
        Source remote = readRemote();
        Source chosen;
        if (remote != null && (bundled == null || remote.serial() >= bundled.serial())) {
            chosen = remote;
        } else if (bundled != null) {
            chosen = bundled;
        } else {
            throw new IllegalStateException("No usable client files: the update server could not be reached"
                + " and this install has no bundled copy.");
        }
        Log.info("Using " + chosen.label() + " bootstrap, serial " + chosen.serial());

        try {
            sync(chosen, bundled);
        } catch (Exception e) {
            if (chosen == remote && bundled != null) {
                Log.error("Update from " + chosen.label() + " failed; falling back to the bundled client", e);
                chosen = bundled;
                sync(chosen, bundled);
            } else {
                throw e;
            }
        }

        seedProfile(chosen.boot());
        return launch(chosen.boot());
    }

    private Source readBundled() {
        Path json = bundle.resolve("bootstrap.json");
        Path sig = bundle.resolve("bootstrap.json.sig");
        if (!Files.isRegularFile(json) || !Files.isRegularFile(sig)) {
            Log.info("No bundled bootstrap in " + bundle);
            return null;
        }
        try {
            return verified("bundled", bundle.toUri(), Files.readAllBytes(json), Files.readAllBytes(sig));
        } catch (Exception e) {
            Log.error("Bundled bootstrap unusable", e);
            return null;
        }
    }

    private Source readRemote() {
        try {
            byte[] json = get(updateUrl);
            byte[] sig = get(URI.create(updateUrl + ".sig"));
            Source s = verified("remote", updateUrl.resolve("."), json, sig);
            Log.info("Update server answered: serial " + s.serial());
            return s;
        } catch (Exception e) {
            Log.info("No update from " + updateUrl + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
            return null;
        }
    }

    private Source verified(String label, URI base, byte[] json, byte[] sig) throws IOException {
        if (!Signing.verify(key, json, sig)) {
            throw new IOException(label + " bootstrap signature does not match this launcher's key");
        }
        Map<String, Object> boot = Json.parseObject(new String(json, StandardCharsets.UTF_8));
        long needed = ((Number) boot.getOrDefault("minimumLauncherVersion", 1L)).longValue();
        if (needed > LAUNCHER_VERSION) {
            throw new IOException(label + " bootstrap needs launcher v" + needed + ", this is v" + LAUNCHER_VERSION);
        }
        return new Source(label, base, boot);
    }

    private byte[] get(URI uri) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).GET().build(),
            HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) {
            throw new IOException("HTTP " + r.statusCode() + " for " + uri);
        }
        return r.body();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> artifacts(Map<String, Object> boot) {
        return (List<Map<String, Object>>) (List<?>) boot.get("artifacts");
    }

    private Path destination(Map<String, Object> a) {
        String name = (String) a.get("name");
        if (!SAFE_NAME.matcher(name).matches() || name.startsWith(".")) {
            throw new IllegalStateException("Unsafe artifact name " + name);
        }
        String type = (String) a.get("type");
        switch (type) {
            case "client": return home.resolve("repository").resolve(name);
            case "plugin": return home.resolve("plugins").resolve(name);
            case "config": return home.resolve("launcher").resolve(name);
            default: throw new IllegalStateException("Unknown artifact type " + type);
        }
    }

    private void sync(Source src, Source bundled) throws Exception {
        List<Map<String, Object>> list = artifacts(src.boot());
        long total = 0;
        for (Map<String, Object> a : list) {
            total += ((Number) a.get("size")).longValue();
        }
        long done = 0;
        int fetched = 0;
        for (Map<String, Object> a : list) {
            String name = (String) a.get("name");
            String hash = (String) a.get("hash");
            long size = ((Number) a.get("size")).longValue();
            Path dest = destination(a);
            splash.progress("Checking " + name, done, total);
            if (Files.isRegularFile(dest) && Files.size(dest) == size && hash.equals(Signing.sha256(dest))) {
                done += size;
                continue;
            }
            Files.createDirectories(dest.getParent());
            Path tmp = dest.resolveSibling(name + ".part");
            Path local = bundled == null ? null : bundleFileFor(bundled, name, hash);
            if (local != null) {
                splash.progress("Installing " + name, done, total);
                Files.copy(local, tmp, StandardCopyOption.REPLACE_EXISTING);
            } else {
                URI uri = src.base().resolve((String) a.get("path"));
                splash.progress("Downloading " + name, done, total);
                Log.info("Downloading " + uri);
                Files.write(tmp, get(uri));
            }
            String got = Signing.sha256(tmp);
            if (!hash.equals(got)) {
                Files.deleteIfExists(tmp);
                throw new IOException("Hash mismatch for " + name + ": expected " + hash + ", got " + got);
            }
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            fetched++;
            done += size;
        }
        Log.info("Files up to date (" + fetched + " of " + list.size() + " installed or updated)");
        removeStale(list);
    }

    /** The bundle's copy of an artifact, if the bundle has one with the same name and hash. */
    private Path bundleFileFor(Source bundled, String name, String hash) throws IOException {
        for (Map<String, Object> a : artifacts(bundled.boot())) {
            if (name.equals(a.get("name")) && hash.equals(a.get("hash"))) {
                Path p = Path.of(bundled.base().resolve((String) a.get("path")));
                if (Files.isRegularFile(p) && hash.equals(Signing.sha256(p))) {
                    return p;
                }
            }
        }
        return null;
    }

    /** Deletes client jars the bootstrap no longer lists (plugins are left alone: players may add their own). */
    private void removeStale(List<Map<String, Object>> list) {
        Set<String> keep = new HashSet<>();
        for (Map<String, Object> a : list) {
            keep.add((String) a.get("name"));
        }
        Path repo = home.resolve("repository");
        if (!Files.isDirectory(repo)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(repo)) {
            for (Path p : ds) {
                if (!keep.contains(p.getFileName().toString())) {
                    try {
                        Files.delete(p);
                        Log.info("Removed old " + p.getFileName());
                    } catch (IOException e) {
                        Log.info("Could not remove " + p.getFileName() + " (in use?)");
                    }
                }
            }
        } catch (IOException e) {
            Log.info("Could not list " + repo + ": " + e);
        }
    }

    /** First run only: a RuneLite "default" profile holding the bootstrap's profile defaults. */
    @SuppressWarnings("unchecked")
    private void seedProfile(Map<String, Object> boot) throws IOException {
        Path dir = home.resolve("profiles2");
        if (Files.exists(dir)) {
            return;
        }
        Files.createDirectories(dir);
        long id = new SecureRandom().nextLong() & 0x000F_FFFF_FFFF_FFFFL;
        String profiles = "{\"profiles\":[{\"id\":" + id + ",\"name\":\"default\",\"sync\":false,\"active\":true,"
            + "\"rev\":-1,\"defaultForRsProfiles\":[]}]}";
        Files.writeString(dir.resolve("profiles.json"), profiles);
        Properties p = new Properties();
        Map<String, Object> defaults = (Map<String, Object>) boot.getOrDefault("profileDefaults", Map.of());
        defaults.forEach((k, v) -> p.setProperty(k, String.valueOf(v)));
        try (Writer w = Files.newBufferedWriter(dir.resolve("default-" + id + ".properties"))) {
            p.store(w, "RuneLite configuration");
        }
        Log.info("Created RuneLite profile with " + p.size() + " default settings");
    }

    @SuppressWarnings("unchecked")
    private int launch(Map<String, Object> boot) throws Exception {
        splash.status("Starting " + appName + "...");
        Map<String, Object> game = (Map<String, Object>) boot.get("game");
        Map<String, Object> client = (Map<String, Object>) boot.get("client");
        // Jagex's jav_config is not UTF-8 (its msg= lines hold Latin-1 text); ISO-8859-1 round-trips the bytes.
        String template = Files.readString(home.resolve("launcher/jav_config.template"), StandardCharsets.ISO_8859_1);
        String host = (String) game.get("host");
        // GE price snapshot for RuneLite (Ground Items values, loot beams); older bootstraps have none.
        Path pricesFile = home.resolve("launcher/" + PRICES_FILE);
        byte[] prices = Files.isRegularFile(pricesFile) ? Files.readAllBytes(pricesFile) : null;
        try (ConfigServer config = new ConfigServer(template, String.valueOf(boot.get("name")), host,
            num(game, "worldId", 255), num(game, "worldFlags", 1), String.valueOf(game.getOrDefault("worldActivity", appName)),
            num(game, "worldLocation", 0), prices)) {
            List<String> cp = new ArrayList<>();
            for (Map<String, Object> a : artifacts(boot)) {
                if ("client".equals(a.get("type"))) {
                    cp.add(destination(a).toString());
                }
            }
            boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
            Path javaExe = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
            List<String> cmd = new ArrayList<>();
            cmd.add(javaExe.toString());
            for (Object arg : (List<Object>) client.get("jvmArgs")) {
                cmd.add(String.valueOf(arg));
            }
            if (prices != null) {
                cmd.add("-Drunelite.http-service.url=" + config.apiBaseUrl());
            }
            cmd.add("-cp");
            cmd.add(String.join(java.io.File.pathSeparator, cp));
            cmd.add(String.valueOf(client.get("mainClass")));
            for (Object arg : (List<Object>) client.get("args")) {
                cmd.add(String.valueOf(arg));
            }
            cmd.add("--jav_config=" + config.javConfigUrl());
            Log.info("Game host " + host + ", starting client: " + String.join(" ", cmd.subList(0, cmd.indexOf("-cp")))
                + " ... " + String.join(" ", cmd.subList(cmd.indexOf("-cp") + 2, cmd.size())));
            Path stdout = home.resolve("logs/client-console.log");
            Files.createDirectories(stdout.getParent());

            boolean watch = !Boolean.FALSE.equals(client.get("restartOnCacheChange"));
            int pollSeconds = Math.max(3, num(client, "cachePollSeconds", 10));
            int port = num(game, "port", 43594);
            int revision = num(game, "revision", 233);
            // Hash of the cache the client is about to load; null while the server is unreachable.
            String baseline = watch ? cacheHash(host, port, revision) : null;

            Process proc = startClient(cmd, stdout);
            // Keep the splash up briefly so a fast crash is visible, then get out of the way.
            if (proc.waitFor(4, TimeUnit.SECONDS)) {
                int code = proc.exitValue();
                if (code != 0) {
                    throw new IllegalStateException("The client stopped straight away (exit code " + code + "). See " + stdout);
                }
                return 0;
            }
            splash.close();

            while (true) {
                if (proc.waitFor(watch ? pollSeconds : Long.MAX_VALUE, TimeUnit.SECONDS)) {
                    Log.info("Client exited with code " + proc.exitValue());
                    return 0;
                }
                String now = cacheHash(host, port, revision);
                if (now == null) {
                    continue; // server down (restarting?); look again next time
                }
                if (baseline == null) {
                    baseline = now;
                    continue;
                }
                if (now.equals(baseline)) {
                    continue;
                }
                // The server only serves a new cache after a restart, which disconnects everyone, and it
                // refuses logins from clients holding the old cache, so the client cannot be in game here.
                Log.info("The server's game cache changed; restarting the client so it loads the new one");
                Splash notice = Splash.show(appName);
                notice.status("The game was updated. Restarting...");
                stopClient(proc);
                proc = startClient(cmd, stdout);
                baseline = now;
                if (proc.waitFor(4, TimeUnit.SECONDS) && proc.exitValue() != 0) {
                    notice.error(appName, appName + " could not restart after the update (exit code "
                        + proc.exitValue() + ").\nPlease start it again. Details are in " + stdout);
                    return 1;
                }
                notice.close();
            }
        }
    }

    private static Process startClient(List<String> cmd, Path stdout) throws IOException {
        return new ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(stdout.toFile()))
            .start();
    }

    private static void stopClient(Process proc) throws InterruptedException {
        proc.destroy();
        if (!proc.waitFor(5, TimeUnit.SECONDS)) {
            proc.destroyForcibly();
            proc.waitFor(5, TimeUnit.SECONDS);
        }
    }

    private static String cacheHash(String host, int port, int revision) {
        try {
            return CacheWatcher.masterIndexHash(host, port, revision);
        } catch (IOException e) {
            return null;
        }
    }

    private static int num(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).intValue() : def;
    }
}
