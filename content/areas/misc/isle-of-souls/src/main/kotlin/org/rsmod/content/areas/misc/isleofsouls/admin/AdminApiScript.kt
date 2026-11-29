package org.rsmod.content.areas.misc.isleofsouls.admin

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import jakarta.inject.Provider
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.realm.Realm
import org.rsmod.api.script.onEvent
import org.rsmod.game.entity.PlayerList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Starts the control API the admin panel drives (`server/admin-panel`), but only when the panel
 * launched this server: it passes the port and a one-time token in [AdminApiConfig]'s environment
 * variables. The API listens on 127.0.0.1 only.
 *
 * Every cycle this runs the queued API work at the start ([GameThreadQueue.drain]), and at the end
 * records the cycle time and ends the process once a panel countdown has run out.
 */
class AdminApiScript
@Inject
constructor(
    private val actions: Provider<AdminActions>,
    private val players: PlayerList,
    private val realm: Realm,
) : PluginScript() {
    private val logger = InlineLogger()
    private val queue = GameThreadQueue()
    private val stats = ServerStats()
    @Volatile private var countdownTicks: Int? = null
    private var http: AdminHttpServer? = null

    override fun ScriptContext.startup() {
        val config = AdminApiConfig.fromEnv()
        if (config == null) {
            logger.info { "Control API is off (the server was not started by the admin panel)." }
            return
        }
        val admin by lazy { actions.get() }

        onEvent<GameLifecycle.StartCycle> {
            stats.cycleStarted()
            queue.drain()
        }
        onEvent<GameLifecycle.EndCycle> {
            admin.checkCountdown()
            countdownTicks = admin.countdownTicksLeft()
            stats.cycleEnded(players.count())
        }
        onEvent<GameLifecycle.Shutdown> { http?.stop() }

        val server = AdminHttpServer(config)
        AdminRoutes.register(server, queue, actions = { admin }, status = ::status)
        try {
            server.start()
            http = server
        } catch (e: Exception) {
            logger.error(e) { "Control API could not listen on 127.0.0.1:${config.port}." }
        }
    }

    private fun status(): ServerStatus {
        val times = stats.tickTimes()
        return ServerStatus(
            apiVersion = AdminRoutes.API_VERSION,
            realm = realm.name,
            playersOnline = stats.playersOnline,
            cycles = stats.cycles,
            averageTickMillis = times.averageMillis,
            maxTickMillis = times.maxMillis,
            overruns = stats.overruns,
            millisSinceLastCycle = stats.millisSinceLastCycle(),
            startedAtMillis = stats.startedAtMillis,
            countdownSeconds = countdownTicks?.let { it * 600 / 1000 },
        )
    }
}
