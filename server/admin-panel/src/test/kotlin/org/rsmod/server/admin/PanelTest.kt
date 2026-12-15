package org.rsmod.server.admin

import com.fasterxml.jackson.databind.ObjectMapper
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.io.path.readText
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PanelTest {
    @TempDir lateinit var root: Path

    private val paths by lazy { PanelPaths(root).also { Files.createDirectories(it.league) } }

    /** A game.db with the columns the panel reads, like the server's migrations make. */
    private fun makeDatabase() {
        Files.createDirectories(paths.database.parent)
        DriverManager.getConnection("jdbc:sqlite:${paths.database}").use { c ->
            c.createStatement().use { s ->
                s.execute(
                    """CREATE TABLE realms (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE, description TEXT,
                       login_message TEXT, login_broadcast TEXT, spawn_coord TEXT NOT NULL DEFAULT '0_50_50_21_18',
                       respawn_coord TEXT NOT NULL DEFAULT '0_50_50_21_18', dev_mode BOOLEAN NOT NULL DEFAULT 0,
                       require_registration BOOLEAN NOT NULL DEFAULT 1, ignore_passwords BOOLEAN NOT NULL DEFAULT 0,
                       auto_assign_display_names BOOLEAN NOT NULL DEFAULT 0,
                       player_xp_rate_in_hundreds INTEGER NOT NULL DEFAULT 100,
                       global_xp_rate_in_hundreds INTEGER NOT NULL DEFAULT 100)"""
                )
                s.execute(
                    "INSERT INTO realms (id, name, dev_mode, ignore_passwords) VALUES (1, 'dev', 1, 1), (3, 'playtest', 0, 0)"
                )
                s.execute(
                    """CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, login_username TEXT NOT NULL UNIQUE,
                       display_name TEXT, password_hash TEXT NOT NULL, modlevel TEXT,
                       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)"""
                )
                s.execute(
                    "CREATE TABLE characters (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id INTEGER, last_login TIMESTAMP)"
                )
                s.execute(
                    "INSERT INTO accounts (login_username, password_hash, modlevel) VALUES ('alice', 'x', 'owner'), ('bob', 'x', NULL)"
                )
                s.execute(
                    "INSERT INTO characters (account_id, last_login) VALUES (1, '2026-11-28 10:00:00')"
                )
            }
        }
    }

    // ---- Sign-in ----

    @Test
    fun `passwords hash and verify, and the setup code is needed once`() {
        val hash = PanelAuth.hash("correct horse", iterations = 1000)
        assertTrue(PanelAuth.verify(hash, "correct horse"))
        assertFalse(PanelAuth.verify(hash, "wrong"))
        assertFalse(PanelAuth.verify("garbage", "x"))

        val auth = PanelAuth(null)
        assertTrue(auth.setupNeeded)
        assertThrows(PanelException::class.java) { auth.setUp("nope", "long enough") }
        assertThrows(PanelException::class.java) { auth.setUp(auth.setupCode, "short") }
        auth.setUp(auth.setupCode.lowercase(), "long enough")
        assertFalse(auth.setupNeeded)
        assertThrows(PanelException::class.java) { auth.setUp(auth.setupCode, "another one") }
    }

    @Test
    fun `sessions carry a csrf token and end on logout, and wrong passwords lock out`() {
        val auth = PanelAuth(PanelAuth.hash("secret pass", iterations = 1000))
        val session = auth.login("secret pass")
        assertNotNull(auth.csrfFor(session))
        assertNull(auth.csrfFor("made-up"))
        auth.logout(session)
        assertNull(auth.csrfFor(session))
        repeat(5) { assertThrows(PanelException::class.java) { auth.login("bad") } }
        val locked = assertThrows(PanelException::class.java) { auth.login("secret pass") }
        assertEquals(429, locked.status)
    }

    // ---- Config, classpath, logs ----

    @Test
    fun `panel config round-trips and rejects bad numbers`() {
        val config =
            PanelConfig(panelPort = 9000, autoRestart = false, passwordHash = "pbkdf2\$1\$a\$b")
        config.save(paths.panelConfig)
        assertEquals(config, PanelConfig.load(paths.panelConfig))
        assertEquals(PanelConfig(), PanelConfig.load(root.resolve("missing.json")))
        paths.panelConfig.writeText("""{"panelPort": 0}""")
        assertThrows(IllegalArgumentException::class.java) { PanelConfig.load(paths.panelConfig) }
    }

    @Test
    fun `the classpath comes from the start script in order`() {
        val script = root.resolve("app.bat")
        script.writeText(
            "@rem\r\nset CLASSPATH=%APP_HOME%\\lib\\app.jar;%APP_HOME%\\lib\\core.jar\r\n"
        )
        val cp = InstallClasspath.read(script, Path.of("C:/install"))
        val parts = cp.split(java.io.File.pathSeparator)
        assertEquals(2, parts.size)
        assertTrue(parts[0].endsWith("app.jar") && parts[1].endsWith("core.jar"))
        assertTrue(parts.all { it.startsWith(Path.of("C:/install").toString()) })
    }

    @Test
    fun `log lines are numbered and their level is read`() {
        val log = LogBuffer(capacity = 3)
        log.add("12:00:00 [INFO] - started")
        log.add("12:00:01 [ERROR] - broken")
        log.add("\tat org.rsmod.Thing.run(Thing.kt:1)")
        log.add("12:00:02 [WARN] - careful")
        val lines = log.since(0)
        assertEquals(listOf(2L, 3L, 4L), lines.map { it.seq })
        assertEquals(listOf("ERROR", "ERROR", "WARN"), lines.map { it.level })
        assertEquals(listOf(4L), log.since(3).map { it.seq })
    }

    // ---- Settings ----

    @Test
    fun `event settings are checked with the server's parsers and diffed against the file`() {
        paths.eventSettings.writeText("""{ "petOdds": 1, "fightCaveMode": "full" }""")
        val settings = PanelSettings(paths)

        val ok = settings.checkEvent("""{ "petOdds": 2, "fightCaveMode": "full", "typo": 1 }""")
        assertNull(ok.error)
        assertEquals(listOf("petOdds", "typo"), ok.changes.map { it.path })
        assertEquals(listOf("typo"), ok.unknownKeys)

        assertNotNull(settings.checkEvent("""{ "fightCaveMode": "sideways" }""").error)
        assertNotNull(settings.checkEvent("""{ "petOdds": -2 }""").error)
        assertNotNull(settings.checkEvent("""[1, 2]""").error)
        assertNotNull(settings.checkEvent("""{ not json""").error)

        settings.writeEvent("""{"petOdds":2}""")
        assertTrue(paths.eventSettings.readText().contains("\"petOdds\" : 2"))
    }

    @Test
    fun `server toml is read and written, and unknown realms are refused`() {
        val settings = PanelSettings(paths)
        assertEquals(ServerToml("dev", 1), settings.serverToml())
        settings.writeServerToml(ServerToml("playtest", 2), listOf("dev", "playtest"))
        assertEquals(ServerToml("playtest", 2), settings.serverToml())
        assertTrue(paths.serverToml.readText().contains("first_launch = false"))
        assertThrows(PanelException::class.java) {
            settings.writeServerToml(ServerToml("main", 1), listOf("dev"))
        }
        assertThrows(PanelException::class.java) {
            settings.writeServerToml(ServerToml("Bad Name", 1), null)
        }
    }

    @Test
    fun `announcements are checked before saving`() {
        val settings = PanelSettings(paths)
        assertNull(settings.checkAnnouncements("""{ "deaths": false }""").error)
        assertNotNull(settings.checkAnnouncements("""{ "deaths": "maybe" }""").error)
    }

    // ---- Database ----

    @Test
    fun `realm rows and accounts are read and updated`() {
        makeDatabase()
        val db = PanelDatabase(paths.database)

        val dev = db.realms().first { it.name == "dev" }
        assertTrue(dev.devMode)
        db.updateRealm(dev.copy(loginMessage = "Welcome", playerXpRate = 1.5))
        val saved = db.realms().first { it.name == "dev" }
        assertEquals("Welcome", saved.loginMessage)
        assertEquals(1.5, saved.playerXpRate)
        assertThrows(PanelException::class.java) {
            db.updateRealm(dev.copy(spawnCoord = "nowhere"))
        }
        assertThrows(PanelException::class.java) { db.updateRealm(dev.copy(name = "missing")) }

        val accounts = db.accounts()
        assertEquals(listOf("alice", "bob"), accounts.map { it.login })
        assertEquals(1, accounts[0].characters)
        db.setModLevel("BOB", "moderator")
        assertEquals("moderator", db.accounts().first { it.login == "bob" }.modLevel)
        assertThrows(IllegalArgumentException::class.java) { db.setModLevel("bob", "king") }
        assertThrows(PanelException::class.java) { db.setModLevel("nobody", "player") }
    }

    @Test
    fun `a new game password is stored as an argon2 hash`() {
        makeDatabase()
        PanelDatabase(paths.database).setPassword("alice", "hunter22")
        val hash =
            DriverManager.getConnection("jdbc:sqlite:${paths.database}").use { c ->
                c.createStatement().use { s ->
                    s.executeQuery(
                            "SELECT password_hash FROM accounts WHERE login_username = 'alice'"
                        )
                        .use {
                            it.next()
                            it.getString(1)
                        }
                }
            }
        assertTrue(hash.startsWith("\$argon2"))
        assertThrows(PanelException::class.java) {
            PanelDatabase(paths.database).setPassword("alice", "abc")
        }
    }

    @Test
    fun `a missing database is explained`() {
        val error =
            assertThrows(PanelException::class.java) { PanelDatabase(paths.database).realms() }
        assertTrue(error.message.contains("start the server once"))
    }

    // ---- Backups ----

    @Test
    fun `backups copy the database and league files, prune old automatic ones and restore`() {
        makeDatabase()
        paths.eventSettings.writeText("""{"petOdds":1}""")
        paths.league.resolve("team-progress.20260101-000000.bak.json").writeText("{}")
        paths.serverToml.writeText("realm = 'dev'\n")
        val backups = Backups(paths) { 2 }

        val first = backups.create("Before Restart!", automatic = true)
        assertTrue(first.name.endsWith("-before-restart"))
        val dir = paths.backups.resolve(first.name)
        assertTrue(Files.exists(dir.resolve("game.db")))
        assertTrue(Files.exists(dir.resolve("league/event-settings.json")))
        assertFalse(Files.exists(dir.resolve("league/team-progress.20260101-000000.bak.json")))
        assertTrue(Files.exists(dir.resolve("server.toml")))

        backups.create("manual", automatic = false)
        backups.create("periodic", automatic = true)
        backups.create("periodic", automatic = true)
        val list = backups.list()
        assertEquals(2, list.count { it.automatic })
        assertEquals(1, list.count { !it.automatic })

        val keep = list.first { it.automatic }
        paths.eventSettings.writeText("""{"petOdds":9}""")
        val safety = backups.restore(keep.name)
        assertEquals("""{"petOdds":1}""", paths.eventSettings.readText())
        assertTrue(backups.list().any { it.name == safety })
        assertThrows(IllegalArgumentException::class.java) { backups.restore("../outside") }
    }

    // ---- Teams while stopped ----

    @Test
    fun `teams can be edited on the files while the server is stopped`() {
        val teams = OfflineTeams(paths.league)
        teams.create(1, "Alpha")
        teams.assign("Alice", 1, null)
        teams.rename(1, "Miners")
        val view = teams.view()
        assertEquals("Miners", view.teams.single().name)
        assertEquals(listOf("alice"), view.teams.single().members.map { it.login })
        assertTrue(paths.league.resolve("teams.json").readText().contains("Miners"))
        assertThrows(PanelException::class.java) { teams.create(1, "Again") }
        assertEquals("Alice left Miners.", teams.remove("alice"))
        teams.delete(1)
        assertTrue(teams.view().teams.isEmpty())
    }

    @Test
    fun `team tasks can be completed, reopened and restored on the files while stopped`() {
        val teams = OfflineTeams(paths.league)
        teams.create(1, "Alpha")
        teams.assign("Alice", 1, null)
        teams.create(2, "Bravo")

        assertTrue(teams.raceComplete("s01", 1, "alice", "missed", null).contains("Alpha"))
        assertThrows(PanelException::class.java) { teams.raceComplete("S01", 2, null, null, null) }
        teams.raceAddTeam("S01", 2, null, null)
        val task = teams.raceTasks().tasks.first { it.id == "S01" }
        assertEquals(listOf("Alpha", "Bravo"), task.claim?.claimants?.map { it.teamName })
        assertEquals(null, teams.raceTasks().open)
        assertEquals(1, teams.view().teams.first { it.id == 2 }.claims)

        teams.raceReopen("S01", "dispute")
        assertEquals(null, teams.raceTasks().tasks.first { it.id == "S01" }.claim)
        val reopen = teams.raceHistory().first()
        assertEquals("reopened", reopen.kind)
        assertEquals("dispute", reopen.reason)
        assertEquals("panel", reopen.by)

        teams.raceRestore("S01", reopen.at, null)
        assertEquals(2, teams.raceTasks().tasks.first { it.id == "S01" }.claim?.claimants?.size)
        assertEquals(
            listOf("restored", "reopened", "team-added", "admin-completed"),
            teams.raceHistory().map { it.kind },
        )
    }

    // ---- HTTP ----

    @Test
    fun `the page needs a session, a csrf token for changes, and a matching host`() {
        val port = ServerSocket(0).use { it.localPort }
        val auth = PanelAuth(PanelAuth.hash("panel pass", iterations = 1000))
        val http = PanelHttp(port, auth)
        http.post("/api/login", public = true) { req ->
            val id = auth.login(req.raw("password"))
            PanelHttp.SetCookie(http.sessionCookie(id), mapOf("csrf" to auth.csrfFor(id)))
        }
        http.get("/api/thing") { "thing" }
        http.post("/api/change") { "changed" }
        http.start()
        val client = HttpClient.newHttpClient()
        val mapper = ObjectMapper()
        fun send(
            method: String,
            path: String,
            body: String = "",
            cookie: String? = null,
            csrf: String? = null,
            origin: String? = null,
        ): HttpResponse<String> {
            val builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path"))
            cookie?.let { builder.header("Cookie", it) }
            csrf?.let { builder.header("X-CSRF-Token", it) }
            origin?.let { builder.header("Origin", it) }
            builder.method(method, HttpRequest.BodyPublishers.ofString(body))
            return client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        }

        assertEquals(200, send("GET", "/").statusCode())
        assertEquals(401, send("GET", "/api/thing").statusCode())
        assertEquals(403, send("POST", "/api/login", """{"password":"nope"}""").statusCode())
        assertEquals(
            403,
            send(
                    "POST",
                    "/api/login",
                    """{"password":"panel pass"}""",
                    origin = "http://evil.example",
                )
                .statusCode(),
        )
        val login = send("POST", "/api/login", """{"password":"panel pass"}""")
        assertEquals(200, login.statusCode())
        val cookie = login.headers().firstValue("Set-Cookie").get().substringBefore(';')
        assertTrue(login.headers().firstValue("Set-Cookie").get().contains("HttpOnly"))
        val csrf = mapper.readTree(login.body()).get("data").get("csrf").asText()

        assertEquals(200, send("GET", "/api/thing", cookie = cookie).statusCode())
        assertEquals(403, send("POST", "/api/change", "{}", cookie = cookie).statusCode())
        assertEquals(
            403,
            send("POST", "/api/change", "{}", cookie = cookie, csrf = "wrong").statusCode(),
        )
        assertEquals(
            200,
            send("POST", "/api/change", "{}", cookie = cookie, csrf = csrf).statusCode(),
        )

        val rebound =
            client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:$port/api/thing"))
                    .header("Cookie", cookie)
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
        assertEquals(200, rebound.statusCode())
    }
}
