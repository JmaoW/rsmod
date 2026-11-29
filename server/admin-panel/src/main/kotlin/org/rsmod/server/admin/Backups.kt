package org.rsmod.server.admin

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.michaelbull.logging.InlineLogger
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.sql.DriverManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

data class BackupInfo(
    val name: String,
    val reason: String,
    val createdAtMillis: Long,
    val bytes: Long,
    val automatic: Boolean,
)

/**
 * Snapshots of everything the event needs: `game.db` (copied with SQLite's `VACUUM INTO`, which is
 * safe while the server is writing), every file in `.data/league/` except the server's own
 * `*.bak.json` copies, and `server.toml`. Each lives in `.data/backups/<time>-<reason>/`.
 *
 * Restoring only happens with the server stopped, and backs up the current state first.
 */
class Backups(private val paths: PanelPaths, private val keep: () -> Int) {
    private val logger = InlineLogger()

    @Synchronized
    fun create(reason: String, automatic: Boolean): BackupInfo {
        val clean =
            reason.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty {
                "manual"
            }
        val now = LocalDateTime.now()
        var dir = paths.backups.resolve("${now.format(STAMP)}-$clean")
        var suffix = 2
        while (Files.exists(dir)) {
            dir = paths.backups.resolve("${now.format(STAMP)}-$clean-${suffix++}")
        }
        Files.createDirectories(dir)
        try {
            if (Files.exists(paths.database)) {
                val target = dir.resolve("game.db")
                DriverManager.getConnection("jdbc:sqlite:${paths.database}").use { connection ->
                    connection.createStatement().use {
                        it.execute("PRAGMA busy_timeout = 10000")
                        it.execute("VACUUM INTO '${target.toString().replace("'", "''")}'")
                    }
                }
            }
            if (Files.isDirectory(paths.league)) {
                val league = Files.createDirectories(dir.resolve("league"))
                Files.list(paths.league).use { files ->
                    files
                        .filter {
                            it.isRegularFile() &&
                                !it.name.endsWith(".bak.json") &&
                                !it.name.endsWith(".tmp")
                        }
                        .forEach { Files.copy(it, league.resolve(it.name), REPLACE_EXISTING) }
                }
            }
            if (Files.exists(paths.serverToml)) {
                Files.copy(paths.serverToml, dir.resolve("server.toml"), REPLACE_EXISTING)
            }
            val manifest = mapper.createObjectNode()
            manifest.put("reason", reason)
            manifest.put("createdAtMillis", System.currentTimeMillis())
            manifest.put("automatic", automatic)
            Files.writeString(dir.resolve(MANIFEST), mapper.writeValueAsString(manifest))
        } catch (e: Exception) {
            deleteTree(dir)
            throw PanelException("the backup failed: ${e.message}", 500)
        }
        prune()
        logger.info { "Backup made: ${dir.name}" }
        return info(dir) ?: error("backup vanished: $dir")
    }

    @Synchronized
    fun list(): List<BackupInfo> {
        if (!Files.isDirectory(paths.backups)) {
            return emptyList()
        }
        return Files.list(paths.backups).use { dirs ->
            dirs
                .filter(Files::isDirectory)
                .toList()
                .mapNotNull(::info)
                .sortedWith(
                    compareByDescending<BackupInfo> { it.createdAtMillis }
                        .thenByDescending { it.name }
                )
        }
    }

    /**
     * Puts backup [name] back. The server must be stopped; the current files are backed up first.
     * Returns the name of that safety backup.
     */
    @Synchronized
    fun restore(name: String): String {
        val dir = paths.backups.resolve(name).normalize()
        require(dir.parent == paths.backups.normalize() && Files.exists(dir.resolve(MANIFEST))) {
            "there is no backup called $name"
        }
        val safety = create("before-restore", automatic = true)
        val db = dir.resolve("game.db")
        if (Files.exists(db)) {
            Files.createDirectories(paths.database.parent)
            // The write-ahead log belongs to the database being replaced; left behind, SQLite would
            // replay it on top of the restored file.
            Files.deleteIfExists(paths.database.resolveSibling("game.db-wal"))
            Files.deleteIfExists(paths.database.resolveSibling("game.db-shm"))
            Files.copy(db, paths.database, REPLACE_EXISTING)
        }
        val league = dir.resolve("league")
        if (Files.isDirectory(league)) {
            Files.createDirectories(paths.league)
            Files.list(league).use { files ->
                files.forEach { Files.copy(it, paths.league.resolve(it.name), REPLACE_EXISTING) }
            }
        }
        val toml = dir.resolve("server.toml")
        if (Files.exists(toml)) {
            Files.copy(toml, paths.serverToml, REPLACE_EXISTING)
        }
        logger.info { "Restored backup $name (the state before it is in ${safety.name})." }
        return safety.name
    }

    /** Keeps the newest [keep] automatic backups; ones made by hand are never removed. */
    private fun prune() {
        val automatic = list().filter { it.automatic }
        for (old in automatic.drop(keep())) {
            deleteTree(paths.backups.resolve(old.name))
        }
    }

    private fun info(dir: Path): BackupInfo? {
        val manifest = dir.resolve(MANIFEST)
        if (!Files.exists(manifest)) {
            return null
        }
        return try {
            val node = mapper.readTree(Files.readString(manifest))
            val bytes =
                Files.walk(dir).use { files ->
                    files.filter(Files::isRegularFile).mapToLong(Files::size).sum()
                }
            BackupInfo(
                name = dir.name,
                reason = node.get("reason")?.asText().orEmpty(),
                createdAtMillis = node.get("createdAtMillis")?.asLong() ?: 0,
                bytes = bytes,
                automatic = node.get("automatic")?.asBoolean() ?: false,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteTree(dir: Path) {
        if (!Files.exists(dir)) {
            return
        }
        Files.walk(dir).use { files ->
            files.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    private companion object {
        const val MANIFEST = "backup.json"
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val mapper = ObjectMapper()
    }
}
