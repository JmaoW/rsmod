package org.rsmod.content.areas.misc.isleofsouls.admin

import org.rsmod.api.db.DatabaseConnection
import org.rsmod.api.realm.RealmConfig
import org.rsmod.map.CoordGrid

/**
 * Reads a realm's row the same way the server's own realm loader does at startup, so a live reload
 * of the realm (after the admin panel edits the row) gives exactly what a restart would.
 */
object RealmRows {
    fun load(connection: DatabaseConnection, name: String): RealmConfig? {
        val select =
            connection.prepareStatement(
                """
                    SELECT id, login_message, login_broadcast, spawn_coord, respawn_coord,
                        dev_mode, require_registration, ignore_passwords, auto_assign_display_names,
                        player_xp_rate_in_hundreds, global_xp_rate_in_hundreds
                        FROM realms WHERE name = ?
                """
                    .trimIndent()
            )
        select.use {
            it.setString(1, name)
            it.executeQuery().use { row ->
                if (!row.next()) {
                    return null
                }
                return RealmConfig(
                    id = row.getInt("id"),
                    loginMessage = row.getString("login_message"),
                    loginBroadcast = row.getString("login_broadcast")?.takeUnless(String::isBlank),
                    baseXpRate = row.getInt("player_xp_rate_in_hundreds") / 100.0,
                    globalXpRate = row.getInt("global_xp_rate_in_hundreds") / 100.0,
                    spawnCoord = parseCoord(row.getString("spawn_coord")),
                    respawnCoord = parseCoord(row.getString("respawn_coord")),
                    devMode = row.getBoolean("dev_mode"),
                    requireRegistration = row.getBoolean("require_registration"),
                    ignorePasswords = row.getBoolean("ignore_passwords"),
                    autoAssignDisplayNames = row.getBoolean("auto_assign_display_names"),
                )
            }
        }
    }

    /** `level_mx_mz_lx_lz`, as the realms table stores coordinates. */
    fun parseCoord(text: String): CoordGrid {
        val parts = text.trim().split('_').map(String::toInt)
        require(parts.size == 5) { "a coordinate needs 5 numbers separated by '_': $text" }
        return CoordGrid(parts[0], parts[1], parts[2], parts[3], parts[4])
    }

    fun coordText(coords: CoordGrid): String =
        "${coords.level}_${coords.mx}_${coords.mz}_${coords.lx}_${coords.lz}"
}
