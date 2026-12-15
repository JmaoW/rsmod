package org.rsmod.server.admin

import com.fasterxml.jackson.databind.JsonNode
import com.github.michaelbull.logging.InlineLogger
import java.awt.Desktop
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettingsKeys
import org.rsmod.content.areas.misc.isleofsouls.event.SettingChange

/**
 * The Nest RSPS admin panel: a page at `http://127.0.0.1:<panelPort>/` that runs the game server,
 * edits its settings (live where the server allows it), manages teams and accounts, and keeps
 * backups. See `docs/isle_of_souls_admin_panel_plan.md`.
 *
 * Arguments: `--root <dir>` (the repository root; defaults to the working directory),
 * `--no-browser` (do not open the page).
 */
fun main(args: Array<String>) {
    val root =
        args.indexOf("--root").takeIf { it >= 0 }?.let { Path.of(args[it + 1]) } ?: Path.of("")
    val panel = AdminPanel(PanelPaths(root.toAbsolutePath().normalize()))
    panel.start(openBrowser = "--no-browser" !in args)
}

class AdminPanel(private val paths: PanelPaths) {
    private val logger = InlineLogger()

    @Volatile private var config: PanelConfig = PanelConfig.load(paths.panelConfig)
    private val audit = AuditLog(paths.audit)
    private val backups = Backups(paths) { config.keepBackups }
    private val auth = PanelAuth(config.passwordHash)
    private val db = PanelDatabase(paths.database)
    private val settings = PanelSettings(paths)
    private val offlineTeams = OfflineTeams(paths.league)
    private val supervisor =
        ServerSupervisor(paths, { config }, audit) {
            runCatching { backups.create("before-crash-restart", automatic = true) }
        }
    private val http = PanelHttp(config.panelPort, auth)
    private val scheduler =
        Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "panel-timer").apply { isDaemon = true }
        }

    fun start(openBrowser: Boolean) {
        Files.createDirectories(paths.admin)
        if (!Files.exists(paths.data)) {
            logger.warn { "No .data folder under ${paths.root}: is --root the repository root?" }
        }
        supervisor.attachExisting()
        supervisor.startPolling()
        routes()
        http.start()
        schedulePeriodicBackups()
        val url = "http://127.0.0.1:${config.panelPort}/"
        logger.info { "Admin panel: $url" }
        if (auth.setupNeeded) {
            logger.info {
                "First start: the page asks for a password and this setup code: ${auth.setupCode}"
            }
        }
        if (openBrowser) {
            runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(url)) }
        }
        Runtime.getRuntime()
            .addShutdownHook(
                Thread {
                    if (supervisor.isUp() || supervisor.state == ServerState.Starting) {
                        logger.info {
                            "The panel is closing; the game server keeps running. Open the panel again to manage it."
                        }
                    }
                }
            )
    }

    private fun schedulePeriodicBackups() {
        val minutes = config.backupIntervalMinutes.toLong()
        if (minutes <= 0) {
            return
        }
        scheduler.scheduleWithFixedDelay(
            {
                if (supervisor.isUp()) {
                    runCatching { backups.create("periodic", automatic = true) }
                        .onFailure { logger.error { "Periodic backup failed: ${it.message}" } }
                }
            },
            minutes,
            minutes,
            TimeUnit.MINUTES,
        )
    }

    /** Runs [block] and writes the outcome to the audit log. */
    private fun <T> audited(action: String, detail: String, block: () -> T): T {
        try {
            val result = block()
            audit.record(action, detail, true, describe(result))
            return result
        } catch (e: Exception) {
            audit.record(action, detail, false, e.message ?: e.toString())
            throw e
        }
    }

    private fun describe(result: Any?): String =
        when (result) {
            null -> ""
            is String -> result
            is JsonNode -> if (result.isTextual) result.asText() else result.toString().take(500)
            is Map<*, *> -> (result["message"] ?: result).toString().take(500)
            else -> result.toString().take(500)
        }

    private fun backup(reason: String) {
        backups.create(reason, automatic = true)
    }

    private fun changeView(change: SettingChange) =
        mapOf(
            "path" to change.path,
            "old" to change.old,
            "new" to change.new,
            "timing" to change.timing.key,
            "timingLabel" to change.timing.label,
        )

    private fun routes() {
        // ---- Sign-in ----
        http.get("/api/session", public = true) { req ->
            val csrf = auth.csrfFor(req.sessionId)
            mapOf("signedIn" to (csrf != null), "setupNeeded" to auth.setupNeeded, "csrf" to csrf)
        }
        http.post("/api/setup", public = true) { req ->
            val hash = auth.setUp(req.raw("code"), req.raw("password"))
            config = config.copy(passwordHash = hash)
            config.save(paths.panelConfig)
            audit.record("panel.setup", "", true, "Panel password set.")
            val id = auth.newSession()
            PanelHttp.SetCookie(http.sessionCookie(id), mapOf("csrf" to auth.csrfFor(id)))
        }
        http.post("/api/login", public = true) { req ->
            val id =
                try {
                    auth.login(req.raw("password"))
                } catch (e: PanelException) {
                    audit.record("panel.login", "", false, e.message)
                    throw e
                }
            PanelHttp.SetCookie(http.sessionCookie(id), mapOf("csrf" to auth.csrfFor(id)))
        }
        http.post("/api/logout") { req ->
            auth.logout(req.sessionId)
            PanelHttp.SetCookie(http.clearedCookie(), null)
        }
        http.post("/api/password") { req ->
            if (!auth.verifyPassword(req.raw("old"))) {
                throw PanelException("the current password is wrong", 403)
            }
            audited("panel.password", "") {
                config = config.copy(passwordHash = auth.changePassword(req.raw("new")))
                config.save(paths.panelConfig)
                "Panel password changed; sign in again."
            }
        }

        // ---- Overview and server control ----
        http.get("/api/overview") { overview() }
        http.get("/api/log") { req ->
            supervisor.log.since(req.query["after"]?.toLongOrNull() ?: 0)
        }
        http.get("/api/buildlog") { req ->
            supervisor.buildLog.since(req.query["after"]?.toLongOrNull() ?: 0)
        }
        http.post("/api/server/start") { audited("server.start", "") { supervisor.start() } }
        http.post("/api/server/stop") { req ->
            val seconds = (req.intOrNull("seconds") ?: 0).coerceIn(0, 3600)
            audited("server.stop", "in ${seconds}s") {
                supervisor.stop(seconds, req.textOrNull("message"), restart = false)
            }
        }
        http.post("/api/server/restart") { req ->
            val seconds = (req.intOrNull("seconds") ?: 0).coerceIn(0, 3600)
            audited("server.restart", "in ${seconds}s") {
                backup("before-restart")
                supervisor.stop(seconds, req.textOrNull("message"), restart = true)
            }
        }
        http.post("/api/server/cancel") { audited("server.cancel", "") { supervisor.cancelStop() } }
        http.post("/api/server/kill") { req ->
            if (!req.flag("confirm")) throw PanelException("killing needs \"confirm\": true")
            audited("server.kill", "") { supervisor.kill() }
        }
        http.post("/api/server/build") { audited("server.build.start", "") { supervisor.build() } }
        http.post("/api/panel/options") { req ->
            audited("panel.options", req.body.toString()) {
                val autoRestart = req.body.get("autoRestart")?.asBoolean() ?: config.autoRestart
                val interval =
                    req.intOrNull("backupIntervalMinutes") ?: config.backupIntervalMinutes
                val keep = req.intOrNull("keepBackups") ?: config.keepBackups
                if (interval !in 0..1440 || keep !in 1..10_000) {
                    throw PanelException("backup interval 0-1440 minutes, keep 1-10000")
                }
                config =
                    config.copy(
                        autoRestart = autoRestart,
                        backupIntervalMinutes = interval,
                        keepBackups = keep,
                    )
                config.save(paths.panelConfig)
                "Saved. A new backup interval takes effect when the panel restarts."
            }
        }
        http.post("/api/broadcast") { req ->
            audited("broadcast", req.text("message")) {
                supervisor.api().post("/broadcast", mapOf("message" to req.text("message")))
            }
        }

        // ---- Players and accounts ----
        http.get("/api/players") {
            if (supervisor.isUp()) supervisor.api().get("/players") else emptyList<Any>()
        }
        http.post("/api/players/kick") { req ->
            audited("players.kick", req.text("username")) {
                supervisor.api().post("/players/kick", mapOf("username" to req.text("username")))
            }
        }
        http.post("/api/players/home") { req ->
            audited("players.home", req.text("username")) {
                supervisor.api().post("/players/home", mapOf("username" to req.text("username")))
            }
        }
        http.get("/api/accounts") {
            mapOf("accounts" to db.accounts(), "levels" to PanelDatabase.MOD_LEVELS)
        }
        http.post("/api/accounts/modlevel") { req ->
            val login = req.text("username")
            val level = req.text("level")
            audited("accounts.modlevel", "$login -> $level") {
                backup("before-modlevel")
                if (supervisor.isUp()) {
                    supervisor
                        .api()
                        .post("/accounts/modlevel", mapOf("username" to login, "level" to level))
                } else {
                    db.setModLevel(login, level)
                    "$login is now $level."
                }
            }
        }
        http.post("/api/accounts/password") { req ->
            val login = req.text("username")
            audited("accounts.password", login) {
                backup("before-password")
                db.setPassword(login, req.raw("password"))
                "New password set for $login. It is checked from their next login."
            }
        }

        // ---- Realms and server.toml ----
        http.get("/api/realms") {
            val running =
                runCatching { if (supervisor.isUp()) supervisor.api().get("/realm") else null }
                    .getOrNull()
            mapOf(
                "realms" to db.realms(),
                "serverToml" to settings.serverToml(),
                "running" to running,
            )
        }
        http.post("/api/realms/update") { req ->
            val name = req.text("name")
            audited("realms.update", name) {
                val current =
                    db.realms().firstOrNull { it.name == name }
                        ?: throw PanelException("there is no realm called $name", 404)
                fun bool(key: String, old: Boolean) = req.body.get(key)?.asBoolean() ?: old
                fun dbl(key: String, old: Double) =
                    req.body.get(key)?.takeIf(JsonNode::isNumber)?.asDouble() ?: old
                fun str(key: String, old: String?) =
                    if (req.body.has(key)) req.body.get(key)?.takeUnless(JsonNode::isNull)?.asText()
                    else old
                val updated =
                    current.copy(
                        description = str("description", current.description),
                        loginMessage = str("loginMessage", current.loginMessage),
                        loginBroadcast = str("loginBroadcast", current.loginBroadcast),
                        spawnCoord = str("spawnCoord", current.spawnCoord) ?: current.spawnCoord,
                        respawnCoord =
                            str("respawnCoord", current.respawnCoord) ?: current.respawnCoord,
                        devMode = bool("devMode", current.devMode),
                        requireRegistration =
                            bool("requireRegistration", current.requireRegistration),
                        ignorePasswords = bool("ignorePasswords", current.ignorePasswords),
                        autoAssignDisplayNames =
                            bool("autoAssignDisplayNames", current.autoAssignDisplayNames),
                        playerXpRate = dbl("playerXpRate", current.playerXpRate),
                        globalXpRate = dbl("globalXpRate", current.globalXpRate),
                    )
                db.validateRealm(updated)
                backup("before-realm-change")
                db.updateRealm(updated)
                val active = settings.serverToml().realm == name
                if (active && supervisor.isUp()) {
                    supervisor.api().post("/reload/realm")
                    "Saved realm $name; the running server uses it from the next login."
                } else if (active) {
                    "Saved realm $name; it applies when the server starts."
                } else {
                    "Saved realm $name (not the realm the server uses)."
                }
            }
        }
        http.post("/api/settings/server") { req ->
            val toml = ServerToml(req.text("realm"), req.int("world"))
            audited("settings.server", "${toml.realm} world ${toml.world}") {
                val known = runCatching { db.realmNames() }.getOrNull()
                settings.validateServerToml(toml, known)
                backup("before-server-toml")
                settings.writeServerToml(toml, known)
                if (supervisor.isUp()) {
                    "Saved server.toml. It takes effect at the next restart."
                } else {
                    "Saved server.toml."
                }
            }
        }

        // ---- Event settings and announcements ----
        http.get("/api/settings/event") {
            mapOf(
                "text" to settings.eventText(),
                "fields" to
                    EventSettingsKeys.FIELDS.map {
                        mapOf(
                            "path" to it.path,
                            "label" to it.label,
                            "group" to it.group,
                            "kind" to it.kind.key,
                            "default" to it.default,
                            "help" to it.help,
                            "choices" to it.choices,
                            "timing" to it.timing.key,
                            "timingLabel" to it.timing.label,
                        )
                    },
            )
        }
        http.post("/api/settings/event/check") { req ->
            val check = settings.checkEvent(req.raw("text"))
            mapOf(
                "error" to check.error,
                "changes" to check.changes.map(::changeView),
                "unknownKeys" to check.unknownKeys,
                "rescales" to EventSettingsKeys.rescales(check.changes),
            )
        }
        http.post("/api/settings/event") { req ->
            val text = req.raw("text")
            val check = settings.checkEvent(text)
            check.error?.let { throw PanelException("not saved: $it") }
            audited("settings.event", check.changes.joinToString { it.path }) {
                backup("before-event-settings")
                settings.writeEvent(text)
                if (supervisor.isUp()) {
                    val reload = supervisor.api().post("/reload/event-settings")
                    mapOf(
                        "message" to "Saved and applied to the running server.",
                        "live" to true,
                        "reload" to reload,
                        "changes" to check.changes.map(::changeView),
                    )
                } else {
                    mapOf(
                        "message" to "Saved. It applies when the server starts.",
                        "live" to false,
                        "changes" to check.changes.map(::changeView),
                    )
                }
            }
        }
        http.get("/api/settings/announcements") { mapOf("text" to settings.announcementsText()) }
        http.post("/api/settings/announcements") { req ->
            val text = req.raw("text")
            settings.checkAnnouncements(text).error?.let { throw PanelException("not saved: $it") }
            audited("settings.announcements", "") {
                backup("before-announcements")
                settings.writeAnnouncements(text)
                if (supervisor.isUp()) {
                    supervisor.api().post("/reload/announcements")
                    "Saved and applied to the running server."
                } else {
                    "Saved. It applies when the server starts."
                }
            }
        }

        // ---- Teams and event ----
        http.get("/api/teams") {
            if (supervisor.isUp()) supervisor.api().get("/teams") else offlineTeams.view()
        }
        teamCall("/api/teams/create", "teams.create") { req ->
            val body = mapOf("id" to req.int("id"), "name" to req.text("name"))
            live("/teams/create", body) { offlineTeams.create(req.int("id"), req.text("name")) }
        }
        teamCall("/api/teams/rename", "teams.rename") { req ->
            val body = mapOf("id" to req.int("id"), "name" to req.text("name"))
            live("/teams/rename", body) { offlineTeams.rename(req.int("id"), req.text("name")) }
        }
        teamCall("/api/teams/delete", "teams.delete", backupFirst = true) { req ->
            if (!req.flag("confirm"))
                throw PanelException("deleting a team needs \"confirm\": true")
            live("/teams/delete", mapOf("id" to req.int("id"), "confirm" to true)) {
                offlineTeams.delete(req.int("id"))
            }
        }
        teamCall("/api/teams/assign", "teams.assign") { req ->
            val body =
                mapOf(
                    "username" to req.text("username"),
                    "teamId" to req.int("teamId"),
                    "displayName" to req.textOrNull("displayName"),
                )
            live("/teams/assign", body) {
                offlineTeams.assign(
                    req.text("username"),
                    req.int("teamId"),
                    req.textOrNull("displayName"),
                )
            }
        }
        teamCall("/api/teams/remove", "teams.remove") { req ->
            live("/teams/remove", mapOf("username" to req.text("username"))) {
                offlineTeams.remove(req.text("username"))
            }
        }
        teamCall("/api/teams/reset", "teams.reset", backupFirst = true) { req ->
            if (!req.flag("confirm"))
                throw PanelException("resetting progress needs \"confirm\": true")
            val all = req.flag("all")
            val teamId = if (all) null else req.int("teamId")
            val body =
                if (all) mapOf("all" to true, "confirm" to true)
                else mapOf("teamId" to teamId, "confirm" to true)
            live("/teams/reset", body) { offlineTeams.reset(teamId) }
        }
        // ---- Team tasks ----
        http.get("/api/teamtasks") {
            if (supervisor.isUp()) supervisor.api().get("/race/tasks") else offlineTeams.raceTasks()
        }
        http.get("/api/teamtasks/history") { offlineTeams.raceHistory() }
        teamCall("/api/teamtasks/complete", "teamtasks.complete") { req ->
            val body =
                mapOf(
                    "task" to req.text("task"),
                    "teamId" to req.int("teamId"),
                    "username" to req.textOrNull("username"),
                    "reason" to req.textOrNull("reason"),
                    "at" to req.longOrNull("at"),
                )
            live("/race/complete", body) {
                offlineTeams.raceComplete(
                    req.text("task"),
                    req.int("teamId"),
                    req.textOrNull("username"),
                    req.textOrNull("reason"),
                    req.longOrNull("at"),
                )
            }
        }
        teamCall("/api/teamtasks/addteam", "teamtasks.addteam") { req ->
            val body =
                mapOf(
                    "task" to req.text("task"),
                    "teamId" to req.int("teamId"),
                    "username" to req.textOrNull("username"),
                    "reason" to req.textOrNull("reason"),
                )
            live("/race/addteam", body) {
                offlineTeams.raceAddTeam(
                    req.text("task"),
                    req.int("teamId"),
                    req.textOrNull("username"),
                    req.textOrNull("reason"),
                )
            }
        }
        teamCall("/api/teamtasks/reopen", "teamtasks.reopen") { req ->
            val body = mapOf("task" to req.text("task"), "reason" to req.textOrNull("reason"))
            live("/race/reopen", body) {
                offlineTeams.raceReopen(req.text("task"), req.textOrNull("reason"))
            }
        }
        teamCall("/api/teamtasks/restore", "teamtasks.restore") { req ->
            val body =
                mapOf(
                    "task" to req.text("task"),
                    "reopenedAt" to req.longOrNull("reopenedAt"),
                    "reason" to req.textOrNull("reason"),
                )
            live("/race/restore", body) {
                offlineTeams.raceRestore(
                    req.text("task"),
                    req.longOrNull("reopenedAt"),
                    req.textOrNull("reason"),
                )
            }
        }
        http.post("/api/event/freeze") {
            audited("event.freeze", "") { supervisor.api().post("/event/freeze") }
        }
        http.post("/api/event/unfreeze") {
            audited("event.unfreeze", "") { supervisor.api().post("/event/unfreeze") }
        }

        // ---- Backups and audit ----
        http.get("/api/backups") { backups.list() }
        http.post("/api/backups/create") { req ->
            val label = req.textOrNull("label") ?: "manual"
            audited("backups.create", label) { backups.create(label, automatic = false).name }
        }
        http.post("/api/backups/restore") { req ->
            val name = req.text("name")
            if (!req.flag("confirm")) throw PanelException("restoring needs \"confirm\": true")
            if (supervisor.state != ServerState.Stopped)
                throw PanelException("stop the server before restoring", 409)
            audited("backups.restore", name) {
                val safety = backups.restore(name)
                "Restored $name. The state before it was saved as $safety."
            }
        }
        http.get("/api/audit") { audit.recent() }
    }

    private fun teamCall(
        path: String,
        action: String,
        backupFirst: Boolean = false,
        block: (PanelRequest) -> Any?,
    ) {
        http.post(path) { req ->
            audited(action, req.body.toString().take(200)) {
                if (backupFirst) backup("before-$action")
                block(req)
            }
        }
    }

    /** Through the running server's API when it is up, otherwise straight on the files. */
    private fun live(apiPath: String, body: Any, offline: () -> Any?): Any? =
        if (supervisor.isUp()) {
            supervisor.api().post(apiPath, body)
        } else if (supervisor.state == ServerState.Starting) {
            throw PanelException("the server is starting; try again in a moment", 409)
        } else {
            offline()
        }

    private fun overview(): Map<String, Any?> {
        val status = supervisor.lastStatus
        val warnings = mutableListOf<String>()
        val toml = runCatching { settings.serverToml() }.getOrNull()
        runCatching {
            val realms = db.realms()
            val active = realms.firstOrNull { it.name == toml?.realm }
            if (active != null && active.devMode && active.ignorePasswords) {
                warnings +=
                    "Realm '${active.name}' is in dev mode with passwords ignored: anyone can log in as " +
                        "anyone and every account is made owner. Use the 'playtest' realm for players online."
            }
            val accounts = db.accounts()
            if (
                accounts.isNotEmpty() &&
                    accounts.all { it.modLevel == "owner" } &&
                    active?.devMode == false
            ) {
                warnings += "Every account is owner. Set players' mod levels on the Accounts page."
            }
            if (toml != null && active == null && realms.isNotEmpty()) {
                warnings +=
                    "server.toml names realm '${toml.realm}', which is not in the database yet."
            }
        }
        if (!Files.exists(paths.installScript)) {
            warnings +=
                "The server is not built yet. Use Build (it runs gradlew :server:app:installDist)."
        }
        supervisor.autoRestartPaused?.let {
            warnings += "Auto-restart is paused: $it. Start the server by hand."
        }
        val installed =
            runCatching { Files.getLastModifiedTime(paths.installScript).toMillis() }.getOrNull()
        return mapOf(
            "state" to supervisor.state.name,
            "pid" to supervisor.pid,
            "startedAtMillis" to supervisor.startedAtMillis,
            "status" to status,
            "statusAgeMillis" to
                if (supervisor.lastStatusAtMillis == 0L) null
                else System.currentTimeMillis() - supervisor.lastStatusAtMillis,
            "lastExit" to supervisor.lastExit,
            "lastBuild" to supervisor.lastBuild,
            "builtAtMillis" to installed,
            "stopOverdue" to supervisor.stopOverdue,
            "stopCountdownEndsAtMillis" to supervisor.stopCountdownEndsAtMillis,
            "restartPending" to supervisor.restartPending,
            "logFile" to supervisor.logFile?.toString(),
            "serverToml" to toml,
            "options" to
                mapOf(
                    "autoRestart" to config.autoRestart,
                    "backupIntervalMinutes" to config.backupIntervalMinutes,
                    "keepBackups" to config.keepBackups,
                    "panelPort" to config.panelPort,
                    "apiPort" to config.apiPort,
                ),
            "warnings" to warnings,
        )
    }
}
