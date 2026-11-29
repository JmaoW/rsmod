package org.rsmod.server.admin

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Where everything the panel touches lives, relative to the repository root. */
class PanelPaths(val root: Path) {
    val data: Path = root.resolve(".data")
    val league: Path = data.resolve("league")
    val admin: Path = data.resolve("admin")
    val logs: Path = admin.resolve("logs")
    val backups: Path = data.resolve("backups")
    val database: Path = data.resolve("saves").resolve("game.db")
    val serverToml: Path = data.resolve("server.toml")
    val eventSettings: Path = league.resolve("event-settings.json")
    val announcements: Path = league.resolve("announcements.json")
    val panelConfig: Path = admin.resolve("panel.json")
    val session: Path = admin.resolve("server-session.json")
    val audit: Path = admin.resolve("audit.log")
    val install: Path =
        root.resolve("server").resolve("app").resolve("build").resolve("install").resolve("app")
    val installScript: Path = install.resolve("bin").resolve("app.bat")
    val gradlew: Path = root.resolve(if (isWindows) "gradlew.bat" else "gradlew")

    companion object {
        val isWindows: Boolean = System.getProperty("os.name").lowercase().contains("win")
    }
}

/**
 * The panel's own settings, in `.data/admin/panel.json`. A missing file means the defaults; the
 * file is written the first time anything here changes (the password, auto-restart).
 */
data class PanelConfig(
    val panelPort: Int = 8095,
    val apiPort: Int = 43610,
    val autoRestart: Boolean = true,
    val backupIntervalMinutes: Int = 30,
    val keepBackups: Int = 48,
    /** How long a clean stop may take after its countdown before the panel offers to kill it. */
    val stopTimeoutSeconds: Int = 120,
    val jvmArgs: List<String> = listOf("-XX:AutoBoxCacheMax=65535", "-Xms1g"),
    /** `pbkdf2$<iterations>$<salt>$<hash>`, or `null` before the first-run setup. */
    val passwordHash: String? = null,
) {
    fun save(file: Path) {
        val node = mapper.createObjectNode()
        node.put("panelPort", panelPort)
        node.put("apiPort", apiPort)
        node.put("autoRestart", autoRestart)
        node.put("backupIntervalMinutes", backupIntervalMinutes)
        node.put("keepBackups", keepBackups)
        node.put("stopTimeoutSeconds", stopTimeoutSeconds)
        val args = node.putArray("jvmArgs")
        jvmArgs.forEach(args::add)
        if (passwordHash == null) node.putNull("passwordHash")
        else node.put("passwordHash", passwordHash)
        Files.createDirectories(file.parent)
        PanelFiles.writeAtomically(
            file,
            mapper.writerWithDefaultPrettyPrinter().writeValueAsString(node),
        )
    }

    companion object {
        private val mapper = ObjectMapper()

        fun load(file: Path): PanelConfig {
            if (!Files.exists(file)) {
                return PanelConfig()
            }
            val node =
                mapper.readTree(Files.readString(file)) as? ObjectNode
                    ?: error("$file must hold a JSON object")
            val defaults = PanelConfig()
            fun int(key: String, default: Int, range: IntRange): Int {
                val value = node.get(key) ?: return default
                require(value.canConvertToInt() && value.asInt() in range) {
                    "$file: \"$key\" must be a whole number from ${range.first} to ${range.last}"
                }
                return value.asInt()
            }
            return PanelConfig(
                panelPort = int("panelPort", defaults.panelPort, 1..65535),
                apiPort = int("apiPort", defaults.apiPort, 1..65535),
                autoRestart =
                    node.get("autoRestart")?.asBoolean(defaults.autoRestart)
                        ?: defaults.autoRestart,
                backupIntervalMinutes =
                    int("backupIntervalMinutes", defaults.backupIntervalMinutes, 0..1440),
                keepBackups = int("keepBackups", defaults.keepBackups, 1..10_000),
                stopTimeoutSeconds =
                    int("stopTimeoutSeconds", defaults.stopTimeoutSeconds, 10..3600),
                jvmArgs =
                    node.get("jvmArgs")?.takeIf { it.isArray }?.map { it.asText() }
                        ?: defaults.jvmArgs,
                passwordHash = node.get("passwordHash")?.takeIf { it.isTextual }?.asText(),
            )
        }
    }
}

object PanelFiles {
    /** Writes [text] to a temporary file next to [file], then moves it into place. */
    fun writeAtomically(file: Path, text: String) {
        Files.createDirectories(file.toAbsolutePath().parent)
        val temp = file.resolveSibling(file.fileName.toString() + ".tmp")
        Files.writeString(temp, text)
        try {
            Files.move(
                temp,
                file,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
