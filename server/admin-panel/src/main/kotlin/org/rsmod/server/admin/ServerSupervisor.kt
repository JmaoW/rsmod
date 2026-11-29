package org.rsmod.server.admin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.github.michaelbull.logging.InlineLogger
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.nio.file.Path
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.HexFormat
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class ServerState {
    Stopped,
    Building,
    Starting,
    Running,
    Stopping,
}

/** How the server process last ended. */
data class ExitInfo(val atMillis: Long, val code: Int?, val expected: Boolean, val message: String)

/** The outcome of the last Build. */
data class BuildInfo(val atMillis: Long, val ok: Boolean, val message: String)

/**
 * Runs the game server as a child process of the panel and keeps track of it.
 * - **Start** launches the built distribution (`gradlew :server:app:installDist`) with the same JVM
 *   options and working directory as `gradlew run`, plus the control API's port and a new random
 *   token. The server's output goes to a log file in `.data/admin/logs/` (so it keeps running and
 *   logging if the panel is closed), which the panel follows.
 * - **Stop** always asks the server to shut down through its API, now or after a countdown, so
 *   players are logged out and saved. Killing the process is a separate, explicit action.
 * - An exit nobody asked for is a crash: with auto-restart on, the panel starts it again, up to
 *   [MAX_CRASHES] times in [CRASH_WINDOW_MILLIS].
 * - The running server's pid, API port and token are kept in `.data/admin/server-session.json`
 *   while it runs, so a panel opened later can pick it up again.
 */
class ServerSupervisor(
    private val paths: PanelPaths,
    private val config: () -> PanelConfig,
    private val audit: AuditLog,
    private val beforeCrashRestart: () -> Unit,
) {
    private val logger = InlineLogger()
    private val scheduler =
        Executors.newScheduledThreadPool(2) { r ->
            Thread(r, "supervisor").apply { isDaemon = true }
        }

    val log = LogBuffer()
    val buildLog = LogBuffer(3000)

    @Volatile
    var state: ServerState = ServerState.Stopped
        private set

    @Volatile
    var lastStatus: JsonNode? = null
        private set

    @Volatile
    var lastStatusAtMillis: Long = 0
        private set

    @Volatile
    var lastExit: ExitInfo? = null
        private set

    @Volatile
    var lastBuild: BuildInfo? = null
        private set

    @Volatile
    var startedAtMillis: Long? = null
        private set

    /** Set while a stop has taken longer than its countdown plus the timeout. */
    @Volatile
    var stopOverdue: Boolean = false
        private set

    /** Why auto-restart gave up, until the next manual start. */
    @Volatile
    var autoRestartPaused: String? = null
        private set

    @Volatile
    var stopCountdownEndsAtMillis: Long? = null
        private set

    @Volatile
    var restartPending: Boolean = false
        private set

    @Volatile
    var logFile: Path? = null
        private set

    private var handle: ProcessHandle? = null
    private var child: Process? = null
    private var api: ServerApi? = null
    private var tailer: LogTailer? = null
    private var stopRequested = false
    private var stopRequestedAtMillis = 0L
    private var stopDeadlineMillis = 0L
    private val crashes = ArrayDeque<Long>()

    val pid: Long?
        get() = handle?.pid()

    fun startPolling() {
        scheduler.scheduleWithFixedDelay(::poll, 1, 2, TimeUnit.SECONDS)
    }

    /** The running server's API, or a refusal when the server is not up. */
    fun api(): ServerApi {
        val current = api
        if (current == null || (state != ServerState.Running && state != ServerState.Stopping)) {
            throw PanelException("the server is not running", 409)
        }
        return current
    }

    fun isUp(): Boolean = state == ServerState.Running || state == ServerState.Stopping

    // ---- Picking up a server a previous panel started ----

    fun attachExisting(): Boolean {
        val session = readSession() ?: return false
        val process = ProcessHandle.of(session.pid).filter(ProcessHandle::isAlive).orElse(null)
        val command = process?.info()?.command()?.orElse("")?.lowercase().orEmpty()
        if (process == null || !command.contains("java")) {
            Files.deleteIfExists(paths.session)
            return false
        }
        synchronized(this) {
            handle = process
            api = ServerApi(session.apiPort, session.token)
            startedAtMillis = session.startedAtMillis
            logFile = Path.of(session.logFile)
            state = ServerState.Starting
            follow(Path.of(session.logFile), fromStart = true)
            process.onExit().thenRun { exited(null) }
        }
        logger.info { "Picked up the running server (pid ${session.pid})." }
        return true
    }

    // ---- Start ----

    @Synchronized
    fun start(): String {
        if (state != ServerState.Stopped) {
            throw PanelException("the server is ${state.name.lowercase()}, not stopped", 409)
        }
        if (!Files.exists(paths.installScript)) {
            throw PanelException("the server is not built yet: use Build first")
        }
        if (!portFree(GAME_PORT)) {
            throw PanelException(
                "port $GAME_PORT is already in use: another game server is running " +
                    "(started from IntelliJ or gradlew run?). Stop that one first."
            )
        }
        val apiPort = config().apiPort
        if (!portFree(apiPort)) {
            throw PanelException(
                "the control API port $apiPort is in use; change apiPort in panel.json"
            )
        }
        val classpath = InstallClasspath.read(paths.installScript, paths.install)
        val token = HexFormat.of().formatHex(ByteArray(32).also(SecureRandom()::nextBytes))
        val java = ProcessHandle.current().info().command().orElse("java")
        // The classpath goes in an argument file: written out in full, the server's jars make a
        // command line close to Windows' 32k limit.
        Files.createDirectories(paths.admin)
        val argFile = paths.admin.resolve("server-classpath.args")
        // Forward slashes: a backslash is an escape character inside a quoted argument file value.
        Files.writeString(argFile, "-cp \"${classpath.replace('\\', '/')}\"\n")
        val command = buildList {
            add(java)
            addAll(config().jvmArgs)
            add("@$argFile")
            add(MAIN_CLASS)
        }
        Files.createDirectories(paths.logs)
        val file = paths.logs.resolve("server-${LocalDateTime.now().format(STAMP)}.log")
        val builder =
            ProcessBuilder(command)
                .directory(paths.root.toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(file.toFile()))
        builder.environment()[API_PORT_ENV] = apiPort.toString()
        builder.environment()[API_TOKEN_ENV] = token
        log.clear()
        val process =
            try {
                builder.start()
            } catch (e: Exception) {
                throw PanelException("could not start java: ${e.message}")
            }
        process.outputStream.close()
        child = process
        handle = process.toHandle()
        api = ServerApi(apiPort, token)
        startedAtMillis = System.currentTimeMillis()
        logFile = file
        stopRequested = false
        stopOverdue = false
        stopCountdownEndsAtMillis = null
        autoRestartPaused = null
        lastStatus = null
        state = ServerState.Starting
        writeSession(Session(process.pid(), apiPort, token, file.toString(), startedAtMillis!!))
        follow(file, fromStart = true)
        process.onExit().thenRun { exited(process.exitValue()) }
        logger.info { "Started the server (pid ${process.pid()}), logging to $file." }
        return "Starting the server (pid ${process.pid()})."
    }

    // ---- Stop ----

    /**
     * Asks the server to shut down after [seconds] (0 = now). With [restart], the panel starts it
     * again once it has exited.
     */
    @Synchronized
    fun stop(seconds: Int, message: String?, restart: Boolean): String {
        if (state != ServerState.Running && state != ServerState.Stopping) {
            throw PanelException(
                if (state == ServerState.Starting) {
                    "the server is still starting and cannot be stopped cleanly yet; wait, or kill it"
                } else {
                    "the server is not running"
                },
                409,
            )
        }
        val body = mutableMapOf<String, Any>("seconds" to seconds)
        message?.takeIf { it.isNotBlank() }?.let { body["message"] = it }
        val answer = api().post("/shutdown", body).asText()
        stopRequested = true
        stopRequestedAtMillis = System.currentTimeMillis()
        restartPending = restart
        state = ServerState.Stopping
        stopOverdue = false
        stopCountdownEndsAtMillis =
            if (seconds > 0) System.currentTimeMillis() + seconds * 1000L else null
        stopDeadlineMillis =
            System.currentTimeMillis() + (seconds + config().stopTimeoutSeconds) * 1000L
        return answer
    }

    @Synchronized
    fun cancelStop(): String {
        if (state != ServerState.Stopping) {
            throw PanelException("there is no countdown to cancel", 409)
        }
        val answer = api().post("/shutdown/cancel").asText()
        stopRequested = false
        restartPending = false
        stopCountdownEndsAtMillis = null
        state = ServerState.Running
        return answer
    }

    /** Ends the process without saving anyone. Only for a server that will not stop cleanly. */
    @Synchronized
    fun kill(): String {
        val process = handle ?: throw PanelException("the server is not running", 409)
        stopRequested = true
        restartPending = false
        process.descendants().forEach { it.destroyForcibly() }
        process.destroyForcibly()
        logger.warn { "Killed the server (pid ${process.pid()}) from the panel." }
        return "Killed the server process. Players since the last autosave were not saved."
    }

    // ---- Build ----

    @Synchronized
    fun build(): String {
        if (state != ServerState.Stopped) {
            throw PanelException("stop the server before building (its files are in use)", 409)
        }
        state = ServerState.Building
        buildLog.clear()
        val command =
            if (PanelPaths.isWindows) {
                listOf("cmd", "/c", paths.gradlew.toString(), BUILD_TASK, "--console=plain")
            } else {
                listOf(paths.gradlew.toString(), BUILD_TASK, "--console=plain")
            }
        buildLog.add("> ${command.joinToString(" ")}")
        val process =
            try {
                ProcessBuilder(command)
                    .directory(paths.root.toFile())
                    .redirectErrorStream(true)
                    .start()
            } catch (e: Exception) {
                state = ServerState.Stopped
                throw PanelException("could not run Gradle: ${e.message}")
            }
        process.outputStream.close()
        Thread(
                {
                    process.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach(buildLog::add)
                    }
                    val code = process.waitFor()
                    val ok = code == 0
                    lastBuild =
                        BuildInfo(
                            System.currentTimeMillis(),
                            ok,
                            if (ok) "Build finished."
                            else "Build failed (exit code $code); see the build log.",
                        )
                    buildLog.add(lastBuild!!.message)
                    audit.record("server.build", "", ok, lastBuild!!.message)
                    synchronized(this) { state = ServerState.Stopped }
                },
                "build",
            )
            .apply { isDaemon = true }
            .start()
        return "Build started."
    }

    // ---- Internals ----

    private fun exited(code: Int?) {
        var restartIn: Long? = null
        synchronized(this) {
            val expected = stopRequested
            val now = System.currentTimeMillis()
            Files.deleteIfExists(paths.session)
            handle = null
            child = null
            api = null
            state = ServerState.Stopped
            stopCountdownEndsAtMillis = null
            stopOverdue = false
            val codeText = code?.let { " (exit code $it)" }.orEmpty()
            if (expected) {
                lastExit = ExitInfo(now, code, true, "Stopped$codeText.")
                if (restartPending) {
                    restartPending = false
                    restartIn = RESTART_DELAY_MILLIS
                }
            } else {
                crashes.addLast(now)
                while (crashes.isNotEmpty() && now - crashes.first() > CRASH_WINDOW_MILLIS) {
                    crashes.removeFirst()
                }
                val message = "The server stopped on its own$codeText."
                audit.record("server.crash", "", false, message)
                logger.warn { message }
                if (!config().autoRestart) {
                    lastExit = ExitInfo(now, code, false, "$message Auto-restart is off.")
                } else if (crashes.size > MAX_CRASHES) {
                    autoRestartPaused =
                        "it stopped on its own ${crashes.size} times in ${CRASH_WINDOW_MILLIS / 60000} minutes"
                    lastExit =
                        ExitInfo(
                            now,
                            code,
                            false,
                            "$message Auto-restart gave up: $autoRestartPaused.",
                        )
                } else {
                    lastExit = ExitInfo(now, code, false, "$message Restarting it automatically.")
                    restartIn = CRASH_RESTART_DELAY_MILLIS
                }
            }
        }
        // Let the tailer catch the last lines before it stops.
        scheduler.schedule(
            { synchronized(this) { if (handle == null) tailer?.stop() } },
            3,
            TimeUnit.SECONDS,
        )
        val delay = restartIn ?: return
        scheduler.schedule(
            {
                try {
                    if (lastExit?.expected == false) {
                        beforeCrashRestart()
                    }
                    start()
                    audit.record("server.start", "automatic", true, "Started again automatically.")
                } catch (e: Exception) {
                    audit.record("server.start", "automatic", false, e.message ?: e.toString())
                    logger.error { "Could not start the server again: ${e.message}" }
                }
            },
            delay,
            TimeUnit.MILLISECONDS,
        )
    }

    private fun poll() {
        val current = synchronized(this) { api.takeIf { handle != null } } ?: return
        try {
            val status = current.get("/status", timeoutSeconds = 3)
            lastStatus = status
            lastStatusAtMillis = System.currentTimeMillis()
            synchronized(this) {
                // The API answers while plugins load; the server is up once the game is ticking.
                if (state == ServerState.Starting && (status.get("cycles")?.asLong(0) ?: 0L) > 0L) {
                    state = ServerState.Running
                    audit.record("server.up", "", true, "The server is up.")
                }
                // A countdown cancelled outside the panel (or by hand through the API): the server
                // reports none while ours still has well over a few seconds to go. Answers sent
                // before the stop request can still arrive just after it, so only trust ones polled
                // a few seconds later.
                val ends = stopCountdownEndsAtMillis
                val left = status.get("countdownSeconds")
                val now = System.currentTimeMillis()
                if (
                    state == ServerState.Stopping &&
                        ends != null &&
                        (left == null || left.isNull) &&
                        now - stopRequestedAtMillis > STALE_STATUS_MILLIS &&
                        ends - now > STALE_STATUS_MILLIS
                ) {
                    stopRequested = false
                    restartPending = false
                    stopCountdownEndsAtMillis = null
                    state = ServerState.Running
                }
            }
        } catch (_: Exception) {
            // Not up yet, shutting down, or stuck: the page shows how long since the last answer.
        }
        synchronized(this) {
            if (state == ServerState.Stopping && System.currentTimeMillis() > stopDeadlineMillis) {
                stopOverdue = true
            }
        }
    }

    private fun follow(file: Path, fromStart: Boolean) {
        tailer?.stop()
        tailer = LogTailer(file, log, fromStart).also(LogTailer::start)
    }

    private fun portFree(port: Int): Boolean =
        try {
            ServerSocket().use {
                it.reuseAddress = false
                it.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port))
            }
            true
        } catch (_: Exception) {
            false
        }

    private data class Session(
        val pid: Long,
        val apiPort: Int,
        val token: String,
        val logFile: String,
        val startedAtMillis: Long,
    )

    private fun writeSession(session: Session) {
        val node = mapper.createObjectNode()
        node.put("pid", session.pid)
        node.put("apiPort", session.apiPort)
        node.put("token", session.token)
        node.put("logFile", session.logFile)
        node.put("startedAtMillis", session.startedAtMillis)
        PanelFiles.writeAtomically(paths.session, mapper.writeValueAsString(node))
    }

    private fun readSession(): Session? =
        try {
            if (!Files.exists(paths.session)) {
                null
            } else {
                val node = mapper.readTree(Files.readString(paths.session))
                Session(
                    pid = node.get("pid").asLong(),
                    apiPort = node.get("apiPort").asInt(),
                    token = node.get("token").asText(),
                    logFile = node.get("logFile").asText(),
                    startedAtMillis = node.get("startedAtMillis").asLong(),
                )
            }
        } catch (_: Exception) {
            null
        }

    companion object {
        const val GAME_PORT = 43594
        const val MAIN_CLASS = "org.rsmod.server.app.GameServerKt"
        const val BUILD_TASK = ":server:app:installDist"
        const val API_PORT_ENV = "ISLE_ADMIN_API_PORT"
        const val API_TOKEN_ENV = "ISLE_ADMIN_API_TOKEN"
        const val MAX_CRASHES = 3
        const val CRASH_WINDOW_MILLIS = 10 * 60 * 1000L
        const val CRASH_RESTART_DELAY_MILLIS = 5_000L
        const val RESTART_DELAY_MILLIS = 2_000L
        private const val STALE_STATUS_MILLIS = 6_000L
        private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        private val mapper = ObjectMapper()
    }
}

/** Reads the classpath, in order, from the start script Gradle's `installDist` writes. */
object InstallClasspath {
    fun read(script: Path, installDir: Path): String {
        val line =
            Files.readAllLines(script).firstOrNull { it.startsWith("set CLASSPATH=") }
                ?: return installDir.resolve("lib").toString() + File.separator + "*"
        return line
            .removePrefix("set CLASSPATH=")
            .split(';')
            .filter(String::isNotBlank)
            .joinToString(File.pathSeparator) { it.replace("%APP_HOME%", installDir.toString()) }
    }
}
