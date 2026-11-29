package org.rsmod.server.admin

import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import org.rsmod.api.pw.hash.argon2.Argon2PasswordHashing

data class RealmRow(
    val id: Int,
    val name: String,
    val description: String?,
    val loginMessage: String?,
    val loginBroadcast: String?,
    val spawnCoord: String,
    val respawnCoord: String,
    val devMode: Boolean,
    val requireRegistration: Boolean,
    val ignorePasswords: Boolean,
    val autoAssignDisplayNames: Boolean,
    val playerXpRate: Double,
    val globalXpRate: Double,
)

data class AccountRow(
    val id: Int,
    val login: String,
    val displayName: String?,
    val modLevel: String?,
    val createdAt: String?,
    val lastLogin: String?,
    val characters: Int,
)

/**
 * The panel's direct access to `game.db`, for realm rows and accounts. SQLite in WAL mode lets this
 * run next to the server; writes wait up to 10 seconds for the server's own writes.
 *
 * Only realm rows and password hashes are written here while the server runs (it reads both fresh
 * at the next login). A mod level is written here only while the server is stopped: a running
 * server writes each player's mod level back when they log out.
 */
class PanelDatabase(private val file: Path) {
    private val hashing = Argon2PasswordHashing()

    private fun <T> connect(block: (Connection) -> T): T {
        if (!Files.exists(file)) {
            throw PanelException(
                "there is no game database yet: start the server once to create it",
                409,
            )
        }
        return DriverManager.getConnection("jdbc:sqlite:$file").use { connection ->
            connection.createStatement().use { it.execute("PRAGMA busy_timeout = 10000") }
            block(connection)
        }
    }

    fun realms(): List<RealmRow> = connect { connection ->
        connection.prepareStatement("SELECT * FROM realms ORDER BY id").use { statement ->
            statement.executeQuery().use { row ->
                buildList {
                    while (row.next()) {
                        add(
                            RealmRow(
                                id = row.getInt("id"),
                                name = row.getString("name"),
                                description = row.getString("description"),
                                loginMessage = row.getString("login_message"),
                                loginBroadcast = row.getString("login_broadcast"),
                                spawnCoord = row.getString("spawn_coord"),
                                respawnCoord = row.getString("respawn_coord"),
                                devMode = row.getBoolean("dev_mode"),
                                requireRegistration = row.getBoolean("require_registration"),
                                ignorePasswords = row.getBoolean("ignore_passwords"),
                                autoAssignDisplayNames =
                                    row.getBoolean("auto_assign_display_names"),
                                playerXpRate = row.getInt("player_xp_rate_in_hundreds") / 100.0,
                                globalXpRate = row.getInt("global_xp_rate_in_hundreds") / 100.0,
                            )
                        )
                    }
                }
            }
        }
    }

    /** Throws a [PanelException] saying what is wrong with [row], if anything. */
    fun validateRealm(row: RealmRow) {
        validateCoord(row.spawnCoord, "spawn point")
        validateCoord(row.respawnCoord, "respawn point")
        if (row.playerXpRate <= 0.0 || row.globalXpRate <= 0.0) {
            throw PanelException("XP rates must be above 0")
        }
    }

    fun updateRealm(row: RealmRow) {
        validateRealm(row)
        val updated = connect { connection ->
            connection
                .prepareStatement(
                    """
                        UPDATE realms SET description = ?, login_message = ?, login_broadcast = ?,
                            spawn_coord = ?, respawn_coord = ?, dev_mode = ?, require_registration = ?,
                            ignore_passwords = ?, auto_assign_display_names = ?,
                            player_xp_rate_in_hundreds = ?, global_xp_rate_in_hundreds = ?
                        WHERE name = ?
                        """
                        .trimIndent()
                )
                .use {
                    it.setString(1, row.description)
                    it.setString(2, row.loginMessage?.ifBlank { null })
                    it.setString(3, row.loginBroadcast?.ifBlank { null })
                    it.setString(4, row.spawnCoord.trim())
                    it.setString(5, row.respawnCoord.trim())
                    it.setBoolean(6, row.devMode)
                    it.setBoolean(7, row.requireRegistration)
                    it.setBoolean(8, row.ignorePasswords)
                    it.setBoolean(9, row.autoAssignDisplayNames)
                    it.setInt(10, Math.round(row.playerXpRate * 100).toInt())
                    it.setInt(11, Math.round(row.globalXpRate * 100).toInt())
                    it.setString(12, row.name)
                    it.executeUpdate()
                }
        }
        if (updated == 0) {
            throw PanelException("there is no realm called ${row.name}", 404)
        }
    }

    fun realmNames(): List<String> = realms().map(RealmRow::name)

    fun accounts(): List<AccountRow> = connect { connection ->
        connection
            .prepareStatement(
                """
                    SELECT a.id, a.login_username, a.display_name, a.modlevel, a.created_at,
                        MAX(c.last_login) AS last_login, COUNT(c.id) AS characters
                    FROM accounts a LEFT JOIN characters c ON c.account_id = a.id
                    GROUP BY a.id ORDER BY a.login_username
                    """
                    .trimIndent()
            )
            .use { statement ->
                statement.executeQuery().use { row ->
                    buildList {
                        while (row.next()) {
                            add(
                                AccountRow(
                                    id = row.getInt("id"),
                                    login = row.getString("login_username"),
                                    displayName = row.getString("display_name"),
                                    modLevel = row.getString("modlevel"),
                                    createdAt = row.getString("created_at"),
                                    lastLogin = row.getString("last_login"),
                                    characters = row.getInt("characters"),
                                )
                            )
                        }
                    }
                }
            }
    }

    /** Only while the server is stopped (see the class comment). */
    fun setModLevel(login: String, level: String) {
        require(level in MOD_LEVELS) { "the mod level must be one of ${MOD_LEVELS.joinToString()}" }
        val updated = connect { connection ->
            connection
                .prepareStatement("UPDATE accounts SET modlevel = ? WHERE login_username = ?")
                .use {
                    it.setString(1, level)
                    it.setString(2, login.trim().lowercase())
                    it.executeUpdate()
                }
        }
        if (updated == 0) {
            throw PanelException("there is no account \"$login\"", 404)
        }
    }

    /** Hashes [password] the way the login server checks it (Argon2) and stores it. */
    fun setPassword(login: String, password: String) {
        if (password.length < MIN_GAME_PASSWORD) {
            throw PanelException("game passwords need at least $MIN_GAME_PASSWORD characters")
        }
        val hash = hashing.hash(password.toCharArray())
        val updated = connect { connection ->
            connection
                .prepareStatement("UPDATE accounts SET password_hash = ? WHERE login_username = ?")
                .use {
                    it.setString(1, hash)
                    it.setString(2, login.trim().lowercase())
                    it.executeUpdate()
                }
        }
        if (updated == 0) {
            throw PanelException("there is no account \"$login\"", 404)
        }
    }

    private fun validateCoord(text: String, what: String) {
        val parts = text.trim().split('_')
        if (parts.size != 5 || parts.any { it.toIntOrNull() == null }) {
            throw PanelException(
                "the $what must look like level_mx_mz_lx_lz, for example 0_50_50_21_18"
            )
        }
    }

    companion object {
        val MOD_LEVELS = listOf("player", "moderator", "admin", "owner")
        const val MIN_GAME_PASSWORD = 5
    }
}
