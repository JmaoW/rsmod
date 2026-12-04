package isleofsouls.buildtool;

import isleofsouls.common.Json;
import isleofsouls.common.Signing;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Builds the signed client bundle the launcher installs from:
 *
 * <ol>
 *   <li>takes the pinned RuneLite jars (hash-checked against {@code runelite/runelite-*.json});
 *   <li>patches the injected client with our RSA modulus and no codebase host check, and the client so it accepts a
 *       non-Jagex jav_config host, uses our home folder and shows our title;
 *   <li>adds the plugin jars, the jav_config template and the GE price snapshot;
 *   <li>writes {@code bootstrap.json} and signs it.
 * </ol>
 *
 * <p>Usage: {@code IsleBuild <tools/client dir> <repo root> <output dir> [key=value overrides]}.
 */
public final class IsleBuild {
    private static final Pattern MODULUS = Pattern.compile("[0-9a-fA-F]{200,}");

    private final Path toolDir;
    private final Path repoRoot;
    private final Path out;
    private final Properties cfg;

    private IsleBuild(Path toolDir, Path repoRoot, Path out, Properties cfg) {
        this.toolDir = toolDir;
        this.repoRoot = repoRoot;
        this.out = out;
        this.cfg = cfg;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("usage: IsleBuild <tools/client dir> <repo root> <output dir> [key=value ...]");
            System.exit(2);
        }
        Path toolDir = Path.of(args[0]).toAbsolutePath().normalize();
        Path repoRoot = Path.of(args[1]).toAbsolutePath().normalize();
        Path out = Path.of(args[2]).toAbsolutePath().normalize();
        Properties cfg = new Properties();
        try (Reader r = Files.newBufferedReader(toolDir.resolve("client.properties"))) {
            cfg.load(r);
        }
        for (int k = 3; k < args.length; k++) {
            int eq = args[k].indexOf('=');
            if (eq > 0) {
                cfg.setProperty(args[k].substring(0, eq), args[k].substring(eq + 1));
            }
        }
        new IsleBuild(toolDir, repoRoot, out, cfg).run();
    }

    private String req(String key) {
        String v = cfg.getProperty(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("client.properties is missing " + key);
        }
        return v.trim();
    }

    private Path dirSetting(String key) {
        String v = req(key);
        if (v.startsWith("~")) {
            v = System.getProperty("user.home") + v.substring(1);
        }
        return Path.of(v);
    }

    @SuppressWarnings("unchecked")
    private void run() throws Exception {
        Path bundle = out.resolve("bundle");
        deleteTree(bundle);
        Files.createDirectories(bundle.resolve("client"));
        Files.createDirectories(bundle.resolve("plugins"));
        Files.createDirectories(bundle.resolve("config"));

        String modulus = readModulus(repoRoot.resolve(".data/client.key"));
        System.out.println("Server modulus: " + modulus.substring(0, 16) + "... (" + modulus.length() + " hex chars)");

        Map<String, Object> pinned = Json.parseObject(Files.readString(toolDir.resolve(req("runelitePins"))));
        String rlVersion = (String) pinned.get("version");
        Path rlSource = dirSetting("runeliteSourceDir");
        List<Object> artifacts = new ArrayList<>();

        for (Object o : (List<Object>) pinned.get("artifacts")) {
            Map<String, Object> a = (Map<String, Object>) o;
            String name = (String) a.get("name");
            byte[] jar = loadPinnedJar(rlSource, a);
            byte[] outJar;
            String outName;
            if (name.startsWith("injected-client-")) {
                outJar = patchInjectedClient(jar, modulus);
                outName = "injected-client-" + rlVersion + "-iso-" + Signing.sha256(outJar).substring(0, 8) + ".jar";
            } else if (name.startsWith("client-")) {
                outJar = patchClient(jar);
                outName = "client-" + rlVersion + "-iso-" + Signing.sha256(outJar).substring(0, 8) + ".jar";
            } else {
                outJar = jar;
                outName = name;
            }
            Files.write(bundle.resolve("client").resolve(outName), outJar);
            artifacts.add(artifact(outName, "client/" + outName, outJar, "client"));
        }

        List<String> pluginNames = new ArrayList<>();
        String pluginList = cfg.getProperty("plugins", "").trim();
        if (!pluginList.isEmpty()) {
            Path pluginSource = dirSetting("pluginSourceDir");
            for (String p : pluginList.split(",")) {
                String plugin = p.trim();
                if (plugin.isEmpty()) {
                    continue;
                }
                Path jar = findPluginJar(pluginSource, plugin);
                byte[] data = Files.readAllBytes(jar);
                String fileName = jar.getFileName().toString();
                Files.write(bundle.resolve("plugins").resolve(fileName), data);
                artifacts.add(artifact(fileName, "plugins/" + fileName, data, "plugin"));
                pluginNames.add(plugin);
            }
        }

        byte[] jav = Files.readAllBytes(toolDir.resolve("config/jav_config.template"));
        Files.write(bundle.resolve("config/jav_config.template"), jav);
        artifacts.add(artifact("jav_config.template", "config/jav_config.template", jav, "config"));

        // GE price snapshot (update-prices.ps1). The launcher serves it to RuneLite on 127.0.0.1,
        // because api.runelite.net no longer answers 1.11.19's price address.
        byte[] prices = Files.readAllBytes(toolDir.resolve("config/item-prices.json"));
        Files.write(bundle.resolve("config/item-prices.json"), prices);
        artifacts.add(artifact("item-prices.json", "config/item-prices.json", prices, "config"));

        Map<String, Object> profile = new LinkedHashMap<>();
        Properties defaults = new Properties();
        try (Reader r = Files.newBufferedReader(toolDir.resolve("config/profile-defaults.properties"))) {
            defaults.load(r);
        }
        defaults.stringPropertyNames().stream().sorted().forEach(k -> profile.put(k, defaults.getProperty(k)));
        if (!pluginNames.isEmpty()) {
            profile.put("runelite.externalPlugins", String.join(",", pluginNames));
        }

        Map<String, Object> game = new LinkedHashMap<>();
        game.put("host", req("gameHost"));
        game.put("worldId", Long.parseLong(req("worldId")));
        game.put("worldFlags", Long.parseLong(req("worldFlags")));
        game.put("worldActivity", req("worldActivity"));
        game.put("worldLocation", Long.parseLong(cfg.getProperty("worldLocation", "0").trim()));
        game.put("port", Long.parseLong(cfg.getProperty("gamePort", "43594").trim()));
        game.put("revision", Long.parseLong(cfg.getProperty("revision", "233").trim()));

        Map<String, Object> client = new LinkedHashMap<>();
        client.put("mainClass", "net.runelite.client.RuneLite");
        client.put("jvmArgs", pinned.get("clientJvmArguments"));
        client.put("args", List.of("--disable-telemetry"));
        client.put("restartOnCacheChange", Boolean.parseBoolean(cfg.getProperty("restartOnCacheChange", "true").trim()));
        client.put("cachePollSeconds", Long.parseLong(cfg.getProperty("cachePollSeconds", "10").trim()));

        long serial = cfg.containsKey("serial")
            ? Long.parseLong(cfg.getProperty("serial").trim())
            : System.currentTimeMillis() / 1000L;

        Map<String, Object> boot = new LinkedHashMap<>();
        boot.put("serial", serial);
        boot.put("name", req("appName"));
        boot.put("clientVersion", rlVersion);
        boot.put("minimumLauncherVersion", 1L);
        boot.put("game", game);
        boot.put("client", client);
        boot.put("profileDefaults", profile);
        boot.put("artifacts", artifacts);

        byte[] bootBytes = Json.write(boot).getBytes(StandardCharsets.UTF_8);
        Files.write(bundle.resolve("bootstrap.json"), bootBytes);

        Path keyDir = repoRoot.resolve(".data/client-signing");
        PrivateKey priv = loadOrCreateKeys(keyDir);
        Files.write(bundle.resolve("bootstrap.json.sig"), Signing.sign(priv, bootBytes));

        Path res = out.resolve("launcher-resources/isleofsouls/launcher");
        Files.createDirectories(res);
        Files.copy(keyDir.resolve("bootstrap-signing.pub"), res.resolve("signing.pub"), StandardCopyOption.REPLACE_EXISTING);
        Properties lp = new Properties();
        lp.setProperty("appName", req("appName"));
        lp.setProperty("homeDir", req("homeDir"));
        lp.setProperty("updateUrl", req("updateUrl"));
        lp.setProperty("downloadPage", cfg.getProperty("downloadPage", "").trim());
        try (var w = Files.newBufferedWriter(res.resolve("launcher.properties"))) {
            lp.store(w, "Generated by IsleBuild; do not edit");
        }

        System.out.println("Bundle written: " + bundle + " (" + artifacts.size() + " artifacts, serial " + serial + ")");
        System.out.println("Game host: " + req("gameHost") + "   Update URL: " + req("updateUrl"));
        if (req("updateUrl").contains(".invalid")) {
            System.out.println("WARNING: updateUrl is still the placeholder. Set it before giving the installer to players,");
            System.out.println("         because installed launchers can only ever look for updates at this address.");
        }
    }

    private static Map<String, Object> artifact(String name, String path, byte[] data, String type) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("path", path);
        m.put("size", (long) data.length);
        m.put("hash", Signing.sha256(data));
        m.put("type", type);
        return m;
    }

    private static String readModulus(Path clientKey) throws IOException {
        for (String line : Files.readAllLines(clientKey)) {
            String t = line.trim();
            if (t.regionMatches(true, 0, "Modulus:", 0, 8)) {
                String hex = t.substring(8).trim().toLowerCase();
                if (!MODULUS.matcher(hex).matches()) {
                    throw new IllegalStateException("Modulus in " + clientKey + " is not a long hex string");
                }
                return hex;
            }
        }
        throw new IllegalStateException("No 'Modulus:' line in " + clientKey);
    }

    private byte[] loadPinnedJar(Path source, Map<String, Object> a) throws IOException, InterruptedException {
        String name = (String) a.get("name");
        String hash = (String) a.get("hash");
        Path local = source.resolve(name);
        if (Files.isRegularFile(local) && hash.equals(Signing.sha256(local))) {
            return Files.readAllBytes(local);
        }
        if (!Boolean.parseBoolean(cfg.getProperty("allowDownload", "false"))) {
            throw new IllegalStateException(name + " is missing or has the wrong hash in " + source
                + ". Point runeliteSourceDir at a folder holding the RuneLite " + "jars, or pass allowDownload=true"
                + " to fetch them from " + a.get("url"));
        }
        System.out.println("Downloading " + a.get("url"));
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
        byte[] data = http.send(HttpRequest.newBuilder(URI.create((String) a.get("url"))).build(), HttpResponse.BodyHandlers.ofByteArray()).body();
        if (!hash.equals(Signing.sha256(data))) {
            throw new IllegalStateException("Downloaded " + name + " has the wrong hash");
        }
        return data;
    }

    private static Path findPluginJar(Path dir, String plugin) throws IOException {
        Path found = null;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, plugin + "_*.jar")) {
            for (Path p : ds) {
                if (found != null) {
                    throw new IllegalStateException("More than one jar for plugin " + plugin + " in " + dir);
                }
                found = p;
            }
        }
        if (found == null) {
            throw new IllegalStateException("No jar for plugin " + plugin + " (" + plugin + "_<hash>.jar) in " + dir);
        }
        return found;
    }

    /**
     * Swaps the one long hex Utf8 constant (the login RSA modulus) for ours, and lifts the
     * gamepack's own codebase host check.
     *
     * <p>The gamepack refuses to start ("error_game_invalidhost") unless the jav_config codebase
     * host is jagex.com, runescape.com, a subdomain of either, ends in {@code 127.0.0.1} or is a
     * {@code 192.168.1.x} address. That is why every local test passed and a public IP or
     * hostname fails. The only use of the {@code "127.0.0.1"} constant in rev 233 is
     * {@code host.endsWith("127.0.0.1")} in those checks (five obfuscated copies in one class),
     * so blanking it makes the test true for every host.
     */
    private static byte[] patchInjectedClient(byte[] jar, String modulus) throws IOException {
        int[] total = {0};
        int[] hostChecks = {0};
        byte[] result = rewriteJar(jar, (name, data) -> {
            if (!name.endsWith(".class")) {
                return data;
            }
            ClassPatch.Result r = ClassPatch.rewriteUtf8(data, s -> MODULUS.matcher(s).matches() ? modulus : s);
            total[0] += r.changed();
            if (r.changed() > 0) {
                System.out.println("  modulus patched in " + name);
            }
            ClassPatch.Result h = ClassPatch.rewriteUtf8(r.bytes(), s -> s.equals("127.0.0.1") ? "" : s);
            hostChecks[0] += h.changed();
            if (h.changed() > 0) {
                System.out.println("  codebase host check lifted in " + name);
            }
            return h.bytes();
        });
        if (total[0] != 1) {
            throw new IllegalStateException("Expected exactly one RSA modulus constant in the injected client, found " + total[0]);
        }
        if (hostChecks[0] != 1) {
            throw new IllegalStateException("Expected exactly one \"127.0.0.1\" constant (the codebase host check) in the injected client, found " + hostChecks[0]);
        }
        return result;
    }

    /**
     * Client patches: accept any jav_config host (ClientLoader only allowed *.jagex.com and
     * *.runescape.com), keep RuneLite's files in our home folder, and show our title.
     */
    private byte[] patchClient(byte[] jar) throws IOException {
        String homeDir = req("homeDir");
        String appName = req("appName");
        int[] hostChecks = {0};
        int[] homeDirs = {0};
        boolean[] title = {false};
        byte[] result = rewriteJar(jar, (name, data) -> {
            if (name.equals("net/runelite/client/rs/ClientLoader.class")) {
                ClassPatch.Result r = ClassPatch.rewriteUtf8(data, s -> s.equals(".jagex.com") ? "" : s);
                hostChecks[0] += r.changed();
                return r.bytes();
            }
            if (name.equals("net/runelite/client/RuneLite.class")) {
                ClassPatch.Result r = ClassPatch.rewriteUtf8(data, s -> s.equals(".runelite") ? homeDir : s);
                homeDirs[0] += r.changed();
                return r.bytes();
            }
            if (name.equals("net/runelite/client/runelite.properties")) {
                String text = new String(data, StandardCharsets.ISO_8859_1);
                String patched = text.replaceFirst("(?m)^runelite\\.title=.*$", "runelite.title=" + appName.replace("\\", "\\\\"));
                title[0] = !patched.equals(text);
                return patched.getBytes(StandardCharsets.ISO_8859_1);
            }
            return data;
        });
        if (hostChecks[0] != 1 || homeDirs[0] != 1 || !title[0]) {
            throw new IllegalStateException("Client patch did not apply cleanly (host check " + hostChecks[0]
                + ", home dir " + homeDirs[0] + ", title " + title[0] + "); is this RuneLite 1.11.19?");
        }
        System.out.println("  client patched: jav_config host check, home folder " + homeDir + ", title " + appName);
        return result;
    }

    @FunctionalInterface
    private interface EntryFn {
        byte[] apply(String name, byte[] data) throws IOException;
    }

    /**
     * Copies a jar entry by entry through {@code fn}, dropping the jar signature (the patched
     * classes would no longer match it) and the per-entry digests in the manifest.
     */
    private static byte[] rewriteJar(byte[] jar, EntryFn fn) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(jar.length + 4096);
        try (ZipInputStream zin = new ZipInputStream(new java.io.ByteArrayInputStream(jar));
             ZipOutputStream zout = new ZipOutputStream(bos)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                String upper = name.toUpperCase();
                if (upper.startsWith("META-INF/") && (upper.endsWith(".SF") || upper.endsWith(".RSA")
                    || upper.endsWith(".DSA") || upper.endsWith(".EC"))) {
                    continue;
                }
                byte[] data = zin.readAllBytes();
                if (upper.equals("META-INF/MANIFEST.MF")) {
                    Manifest m = new Manifest(new java.io.ByteArrayInputStream(data));
                    Manifest clean = new Manifest();
                    clean.getMainAttributes().putAll(m.getMainAttributes());
                    if (clean.getMainAttributes().getValue(Attributes.Name.MANIFEST_VERSION) == null) {
                        clean.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
                    }
                    ByteArrayOutputStream mb = new ByteArrayOutputStream();
                    clean.write(mb);
                    data = mb.toByteArray();
                } else if (!e.isDirectory()) {
                    data = fn.apply(name, data);
                }
                ZipEntry ne = new ZipEntry(name);
                if (e.getLastModifiedTime() != null) {
                    ne.setLastModifiedTime(e.getLastModifiedTime());
                }
                zout.putNextEntry(ne);
                zout.write(data);
                zout.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    private static PrivateKey loadOrCreateKeys(Path keyDir) throws Exception {
        Path priv = keyDir.resolve("bootstrap-signing.pk8");
        Path pub = keyDir.resolve("bootstrap-signing.pub");
        if (!Files.isRegularFile(priv) || !Files.isRegularFile(pub)) {
            if (Files.exists(priv) || Files.exists(pub)) {
                throw new IllegalStateException("Only half of the signing key pair exists in " + keyDir + "; restore the backup");
            }
            Files.createDirectories(keyDir);
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(3072);
            KeyPair kp = gen.generateKeyPair();
            Files.write(priv, kp.getPrivate().getEncoded());
            Files.write(pub, kp.getPublic().getEncoded());
            System.out.println("NEW SIGNING KEY created in " + keyDir);
            System.out.println("  Back up bootstrap-signing.pk8 somewhere safe. Installed launchers only accept updates");
            System.out.println("  signed with it; if it is lost, every player has to reinstall.");
        }
        return Signing.privateKey(Files.readAllBytes(priv));
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            for (Path p : walk.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) {
                Files.delete(p);
            }
        }
    }
}
