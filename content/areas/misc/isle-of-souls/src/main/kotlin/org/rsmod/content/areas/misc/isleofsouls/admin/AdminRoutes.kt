package org.rsmod.content.areas.misc.isleofsouls.admin

import java.util.concurrent.CompletableFuture

/** The server's answer to the panel's status poll; never waits on the game thread. */
data class ServerStatus(
    val apiVersion: Int,
    val realm: String,
    val playersOnline: Int,
    val cycles: Long,
    val averageTickMillis: Double,
    val maxTickMillis: Double,
    val overruns: Long,
    val millisSinceLastCycle: Long?,
    val startedAtMillis: Long,
    val countdownSeconds: Int?,
)

/**
 * Every control API call. Reads and writes go through [GameThreadQueue]; calls that also wait for
 * the database wait for that too. Paths are what the admin panel's `ServerApi` uses.
 */
object AdminRoutes {
    /** Bumped when a call changes in a way the panel has to know about. */
    const val API_VERSION = 1

    private const val DB_TIMEOUT_MILLIS = 15_000L

    fun register(
        http: AdminHttpServer,
        queue: GameThreadQueue,
        actions: () -> AdminActions,
        status: () -> ServerStatus,
    ) {
        fun <T> game(block: AdminActions.() -> T): T = queue.call { actions().block() }

        fun <T> gameThenDb(block: AdminActions.() -> CompletableFuture<T>): T =
            GameThreadQueue.await(game(block), DB_TIMEOUT_MILLIS)

        http.get("/status") { status() }

        http.post("/shutdown") { req ->
            val seconds = req.intOrNull("seconds") ?: 0
            game { shutdown(seconds, req.textOrNull("message")) }
        }
        http.post("/shutdown/cancel") { game { cancelShutdown() } }
        http.post("/broadcast") { req -> game { broadcast(req.text("message")) } }

        http.get("/players") { game { players() } }
        http.post("/players/kick") { req -> game { kick(req.text("username")) } }
        http.post("/players/home") { req -> game { sendHome(req.text("username")) } }

        http.post("/accounts/modlevel") { req ->
            gameThenDb { setModLevel(req.text("username"), req.text("level")) }
        }

        http.get("/realm") { game { realmConfig() } }
        http.post("/reload/realm") { gameThenDb { reloadRealm() } }
        http.post("/reload/event-settings") { game { reloadEventSettings() } }
        http.post("/reload/announcements") { game { reloadAnnouncements() } }
        http.post("/reload/teams") { game { reloadTeams() } }

        http.get("/teams") { game { teams() } }
        http.post("/teams/create") { req -> game { createTeam(req.int("id"), req.text("name")) } }
        http.post("/teams/rename") { req -> game { renameTeam(req.int("id"), req.text("name")) } }
        http.post("/teams/delete") { req ->
            requireConfirm(req)
            game { deleteTeam(req.int("id")) }
        }
        http.post("/teams/assign") { req ->
            game { assign(req.text("username"), req.int("teamId"), req.textOrNull("displayName")) }
        }
        http.post("/teams/remove") { req -> game { removeFromTeam(req.text("username")) } }
        http.post("/teams/reset") { req ->
            requireConfirm(req)
            val all = req.body.get("all")?.asBoolean() == true
            val teamId = if (all) null else req.int("teamId")
            game { resetProgress(teamId) }
        }
        http.get("/race/tasks") { game { raceTasks() } }
        http.post("/race/complete") { req ->
            game {
                raceComplete(
                    req.text("task"),
                    req.int("teamId"),
                    req.textOrNull("username"),
                    req.textOrNull("reason"),
                    req.longOrNull("at"),
                )
            }
        }
        http.post("/race/addteam") { req ->
            game {
                raceAddTeam(
                    req.text("task"),
                    req.int("teamId"),
                    req.textOrNull("username"),
                    req.textOrNull("reason"),
                )
            }
        }
        http.post("/race/reopen") { req ->
            game { raceReopen(req.text("task"), req.textOrNull("reason")) }
        }
        http.post("/race/restore") { req ->
            game {
                raceRestore(req.text("task"), req.longOrNull("reopenedAt"), req.textOrNull("reason"))
            }
        }
        http.post("/event/freeze") { game { freeze() } }
        http.post("/event/unfreeze") { game { unfreeze() } }
    }

    private fun requireConfirm(req: AdminRequest) {
        if (req.body.get("confirm")?.asBoolean() != true) {
            throw AdminApiException(400, "this call loses data; send \"confirm\": true")
        }
    }
}
