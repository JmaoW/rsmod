package org.rsmod.content.areas.misc.isleofsouls.admin

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.CompletableFuture
import org.rsmod.api.db.gateway.GameDbManager
import org.rsmod.api.db.gateway.model.GameDbResult
import org.rsmod.api.player.forceDisconnect
import org.rsmod.api.player.output.MiscOutput
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.random.GameRandom
import org.rsmod.api.realm.Realm
import org.rsmod.api.realm.RealmConfig
import org.rsmod.api.realm.config.updater.RealmConfigUpdater
import org.rsmod.api.utils.system.SafeServiceExit
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.event.EventReloadResult
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettingsReloader
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueStandings
import org.rsmod.content.areas.misc.isleofsouls.lobby.SoulWarsLobby
import org.rsmod.content.areas.misc.isleofsouls.race.RaceAdmin
import org.rsmod.content.areas.misc.isleofsouls.race.RaceAdminReply
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTasksView
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTracker
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.Team
import org.rsmod.content.areas.misc.isleofsouls.teams.TeamMembership
import org.rsmod.game.GameUpdate
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.mod.ModLevelTypeList
import org.rsmod.map.CoordGrid

/**
 * What the control API can do in the game. Every function here runs on the game thread (the HTTP
 * side queues it through [GameThreadQueue]); the ones that also need the database return a future
 * that completes when the database has answered.
 */
class AdminActions
@Inject
constructor(
    private val players: PlayerList,
    private val teams: LeagueTeams,
    private val membership: TeamMembership,
    private val tracker: LeagueTaskTracker,
    private val standings: LeagueStandings,
    private val event: LeagueEvent,
    private val announcer: LeagueAnnouncer,
    private val reloader: EventSettingsReloader,
    private val update: GameUpdate,
    private val realm: Realm,
    private val realmUpdater: RealmConfigUpdater,
    private val db: GameDbManager,
    private val modLevels: ModLevelTypeList,
    private val protectedAccess: ProtectedAccessLauncher,
    private val random: GameRandom,
    private val race: RaceTracker,
    private val raceAdmin: RaceAdmin,
) {
    private val logger = InlineLogger()

    /** Set while a countdown started here is running; the server exits when it reaches zero. */
    var exitWhenUpdating: Boolean = false
        private set

    // ---- Server ----

    fun countdownTicksLeft(): Int? = (update.state as? GameUpdate.State.Countdown)?.current

    /**
     * Shuts the server down after [seconds] (0 = now). Players are logged out and saved either way:
     * the JVM shutdown hook logs everyone out before the process ends.
     */
    fun shutdown(seconds: Int, reason: String?): String {
        require(seconds >= 0) { "seconds must not be negative" }
        if (update.isUpdating()) {
            return "The server is already shutting down."
        }
        if (seconds == 0) {
            logger.info {
                "Shutdown requested by the admin panel${reason?.let { ": $it" }.orEmpty()}."
            }
            // At the end of this cycle, so the panel gets its answer before the process starts
            // to exit.
            exitRequested = true
            return "Shutting down now."
        }
        val ticks = (seconds * 1000L / TICK_MILLIS).toInt().coerceIn(1, MAX_COUNTDOWN_TICKS)
        update.startCountdown(ticks)
        for (player in players) {
            MiscOutput.updateRebootTimer(player, ticks)
        }
        exitWhenUpdating = true
        val text = reason ?: "The server will restart in ${describeSeconds(seconds)}."
        announcer.broadcast("${LeagueChat.blue("Server:")} ${plain(text)}")
        logger.info { "Shutdown countdown of $ticks ticks started by the admin panel." }
        return "Countdown started: ${describeSeconds(seconds)}."
    }

    fun cancelShutdown(): String {
        if (update.state !is GameUpdate.State.Countdown) {
            return "There is no countdown to cancel."
        }
        update.clear()
        exitWhenUpdating = false
        announcer.broadcast("${LeagueChat.blue("Server:")} The restart has been called off.")
        return "Countdown cancelled."
    }

    private var exitRequested = false

    /**
     * Game thread, at the end of every cycle: ends the process after a "now" shutdown, or once a
     * countdown started here reaches zero.
     */
    fun checkCountdown() {
        if (exitRequested) {
            exitRequested = false
            exitNow()
            return
        }
        if (exitWhenUpdating && update.isUpdating()) {
            exitWhenUpdating = false
            logger.info { "Countdown finished; shutting down." }
            exitNow()
        }
    }

    private fun exitNow() {
        // Through a separate thread: exiting from the game thread would deadlock the shutdown hook.
        SafeServiceExit.terminate()
    }

    fun broadcast(message: String): String {
        val text = plain(message)
        require(text.isNotBlank()) { "the message is empty" }
        announcer.broadcast("${LeagueChat.blue("Server:")} $text")
        return "Sent to ${players.count()} player(s)."
    }

    // ---- Players ----

    fun players(): List<OnlinePlayer> =
        players.map { player ->
            val team = teams.teamOf(player)
            OnlinePlayer(
                username = player.username,
                displayName = player.displayName.ifEmpty { player.username },
                team = team?.name,
                teamId = team?.id,
                x = player.coords.x,
                z = player.coords.z,
                level = player.coords.level,
                modLevel = player.modLevel.internalName ?: "player",
                onlineMinutes = minutesSince(player.lastLogin),
            )
        }

    fun kick(username: String): String {
        val player = onlinePlayer(username)
        player.mes("You have been logged out by an admin.")
        player.forceDisconnect()
        return "${player.username} is being logged out."
    }

    /** Teleports [username] to the Soul Wars lobby, for players stuck somewhere. */
    fun sendHome(username: String): String {
        val player = onlinePlayer(username)
        val dest: CoordGrid = SoulWarsLobby.randomSpawn(random)
        val started =
            protectedAccess.launch(player) {
                mes("An admin has sent you to the Soul Wars lobby.")
                telejump(dest)
            }
        if (!started) {
            throw AdminApiException(
                409,
                "${player.username} is busy (an action or cutscene); try again, or kick them",
            )
        }
        return "${player.username} sent to the lobby."
    }

    // ---- Accounts ----

    /**
     * Sets [username]'s mod level. An online player is changed in place (and saved straight away);
     * an offline one in the database. The future completes when the database has the change.
     */
    fun setModLevel(username: String, levelName: String): CompletableFuture<String> {
        val level =
            modLevels.values.firstOrNull { it.internalName == levelName }
                ?: throw AdminApiException(400, "there is no mod level \"$levelName\"")
        val login = username.trim().lowercase()
        val online = players.firstOrNull { it.username.equals(login, ignoreCase = true) }
        online?.modLevel = level
        val warning =
            if (realm.config.devMode) {
                " Note: this realm is in dev mode, which makes every account owner at login."
            } else {
                ""
            }
        val future = CompletableFuture<String>()
        db.request(
            request = { connection ->
                connection
                    .prepareStatement("UPDATE accounts SET modlevel = ? WHERE login_username = ?")
                    .use {
                        it.setString(1, levelName)
                        it.setString(2, login)
                        GameDbResult.Ok(it.executeUpdate())
                    }
            },
            response = { result ->
                when {
                    result !is GameDbResult.Ok ->
                        future.completeExceptionally(
                            AdminApiException(500, "the database did not take the change: $result")
                        )
                    result.value == 0 && online == null ->
                        future.completeExceptionally(
                            AdminApiException(404, "there is no account \"$login\"")
                        )
                    else -> {
                        online?.mes("Your account is now: $levelName.")
                        future.complete("$login is now $levelName.$warning")
                    }
                }
            },
        )
        return future
    }

    // ---- Realm ----

    fun realmConfig(): RealmView = RealmView.of(realm.name, realm.config)

    /**
     * Re-reads this realm's row from the database (the panel writes it there) and makes it the
     * running config. Takes effect from the next login.
     */
    fun reloadRealm(): CompletableFuture<RealmView> {
        val name = realm.name
        val future = CompletableFuture<RealmView>()
        db.request(
            request = { connection -> GameDbResult.Ok(RealmRows.load(connection, name)) },
            response = { result ->
                val config = (result as? GameDbResult.Ok)?.value
                if (config == null) {
                    future.completeExceptionally(
                        AdminApiException(500, "realm '$name' could not be read: $result")
                    )
                } else {
                    realmUpdater.update(config)
                    future.complete(RealmView.of(name, config))
                }
            },
        )
        return future
    }

    // ---- Settings ----

    fun reloadEventSettings(): EventReloadResult = reloader.reload()

    fun reloadAnnouncements(): String {
        val problem = announcer.reload()
        if (problem != null) {
            throw AdminApiException(400, "announcements.json was not reloaded: $problem")
        }
        return "announcements.json reloaded."
    }

    fun reloadTeams(): String {
        val problem = teams.reloadRoster()
        if (problem != null) {
            throw AdminApiException(400, "teams.json was not reloaded: $problem")
        }
        val synced = refreshAll()
        return "teams.json reloaded: ${teams.teams.size} team(s), $synced player(s) online synced."
    }

    // ---- Teams and event ----

    fun teams(): TeamsView {
        val ranks = standings.official().associateBy { it.teamId }
        val rows =
            teams.teams.map { team ->
                val standing = ranks[team.id]
                TeamView(
                    id = team.id,
                    name = team.name,
                    points = tracker.points(team),
                    tasks = tracker.taskCount(team),
                    rank = standing?.rank,
                    racePoints = race.points(team.id),
                    claims = race.claimCount(team.id),
                    members =
                        teams.memberNames(team).zip(team.members).map { (shown, login) ->
                            TeamMemberView(login = login, name = shown.name, online = shown.online)
                        },
                )
            }
        val unassigned =
            players
                .filter { teams.teamOf(it) == null }
                .map { it.displayName.ifEmpty { it.username } }
        return TeamsView(
            frozen = event.frozen,
            teams = rows.sortedBy { it.id },
            onlineWithoutTeam = unassigned,
        )
    }

    fun createTeam(id: Int, name: String): String {
        val change = teams.createTeam(id, name)
        val team = checkNotNull(teams.team(id))
        return "Created team ${team.id} (${team.name})." + notSaved(change.saved)
    }

    fun renameTeam(id: Int, name: String): String {
        val change = teams.renameTeam(id, name)
        val team = checkNotNull(teams.team(id))
        return "Team $id is now called ${team.name}." + notSaved(change.saved)
    }

    fun deleteTeam(id: Int): String {
        val (team, change) = teams.deleteTeam(id)
        for (login in team.members) {
            teams.onlinePlayer(login)?.let(membership::refresh)
        }
        standings.syncLeader()
        return "Deleted team $id (${team.name}); ${team.members.size} member(s) left without a team." +
            notSaved(change.saved)
    }

    fun assign(username: String, teamId: Int, displayName: String?): String {
        val team = teams.team(teamId) ?: throw AdminApiException(404, "there is no team $teamId")
        val change = teams.assign(username, teamId, displayName)
        val shown = teams.nameOf(username)
        teams.onlinePlayer(username)?.let { target ->
            membership.refresh(target)
            target.mes("You are now on team ${team.name}.")
        }
        val from =
            change.previous?.takeIf { it.id != teamId }?.let { " (left ${it.name})" }.orEmpty()
        return "$shown is on ${team.name}$from." + notSaved(change.saved)
    }

    fun removeFromTeam(username: String): String {
        val shown = teams.nameOf(username)
        val change = teams.remove(username)
        val left = change.previous ?: return "$shown was not on a team."
        teams.onlinePlayer(username)?.let {
            membership.refresh(it)
            it.mes("You are no longer on a league team.")
        }
        return "$shown left ${left.name}." + notSaved(change.saved)
    }

    /** Clears one team's progress, or every team's when [teamId] is `null`. */
    fun resetProgress(teamId: Int?): String {
        val affected: List<Team>
        val cleared: Int
        var liftedFreeze = false
        var claims = 0
        if (teamId == null) {
            cleared = teams.resetAllProgress()
            claims = race.resetAll(RaceTracker.BY_PANEL)
            liftedFreeze = event.unfreeze()
            affected = teams.teams.toList()
        } else {
            val team =
                teams.team(teamId) ?: throw AdminApiException(404, "there is no team $teamId")
            cleared = teams.resetProgress(teamId)
            affected = listOf(team)
        }
        standings.syncLeader()
        for (team in affected) {
            teams.onlineMembers(team).forEach(membership::refresh)
        }
        val who = if (teamId == null) "every team" else "team $teamId"
        val raceNote = if (teamId == null) " and $claims team task completion(s)" else ""
        return "Cleared $cleared completed task(s)$raceNote for $who (backups were kept)." +
            if (liftedFreeze) " The standings freeze was lifted." else ""
    }

    // ---- Team tasks ----

    fun raceTasks(): RaceTasksView = raceAdmin.tasks()

    fun raceComplete(
        taskId: String,
        teamId: Int,
        username: String?,
        reason: String?,
        at: Long?,
    ): String =
        raceAdmin.complete(taskId, teamId, username, RaceTracker.BY_PANEL, reason, at).orThrow()

    fun raceAddTeam(taskId: String, teamId: Int, username: String?, reason: String?): String =
        raceAdmin.addTeam(taskId, teamId, username, RaceTracker.BY_PANEL, reason).orThrow()

    fun raceReopen(taskId: String, reason: String?): String =
        raceAdmin.reopen(taskId, RaceTracker.BY_PANEL, reason).orThrow()

    fun raceRestore(taskId: String, reopenedAt: Long?, reason: String?): String =
        raceAdmin.restore(taskId, reopenedAt, RaceTracker.BY_PANEL, reason).orThrow()

    private fun RaceAdminReply.orThrow(): String =
        if (ok) message else throw AdminApiException(409, message)

    fun freeze(): String {
        val snapshot = standings.live()
        if (!event.freeze(snapshot)) {
            return "The standings are already frozen."
        }
        announcer.frozen(snapshot)
        return "Standings frozen."
    }

    fun unfreeze(): String {
        if (!event.unfreeze()) {
            return "The standings are not frozen."
        }
        announcer.unfrozen()
        standings.takeLeadChange()?.let(announcer::leadTaken)
        return "Standings are live again."
    }

    private fun refreshAll(): Int {
        var synced = 0
        for (team in teams.teams) {
            for (member in teams.onlineMembers(team)) {
                membership.refresh(member)
                synced++
            }
        }
        return synced
    }

    private fun onlinePlayer(username: String): Player =
        players.firstOrNull { it.username.equals(username.trim(), ignoreCase = true) }
            ?: throw AdminApiException(404, "${username.trim()} is not online")

    private fun notSaved(saved: Boolean): String =
        if (saved) "" else " Warning: teams.json could not be saved (see the server log)."

    private fun minutesSince(time: LocalDateTime?): Long? =
        time?.let { Duration.between(it, LocalDateTime.now()).toMinutes() }

    companion object {
        private const val TICK_MILLIS = 600L
        private const val MAX_COUNTDOWN_TICKS = 65535

        /** Drops anything the client would read as a chat tag. */
        fun plain(text: String): String = text.replace("<", "").replace(">", "").trim()

        fun describeSeconds(seconds: Int): String =
            when {
                seconds % 60 == 0 -> "${seconds / 60} minute${if (seconds == 60) "" else "s"}"
                seconds < 60 -> "$seconds seconds"
                else -> "${seconds / 60}m ${seconds % 60}s"
            }
    }
}

data class OnlinePlayer(
    val username: String,
    val displayName: String,
    val team: String?,
    val teamId: Int?,
    val x: Int,
    val z: Int,
    val level: Int,
    val modLevel: String,
    val onlineMinutes: Long?,
)

data class TeamMemberView(val login: String, val name: String, val online: Boolean)

data class TeamView(
    val id: Int,
    val name: String,
    val points: Int,
    val tasks: Int,
    val rank: Int?,
    val members: List<TeamMemberView>,
    /** Race points and claims, which decide [rank]; [points] are League Points. */
    val racePoints: Int = 0,
    val claims: Int = 0,
)

data class TeamsView(
    val frozen: Boolean,
    val teams: List<TeamView>,
    val onlineWithoutTeam: List<String>,
)

/** The running realm config, as the panel shows it. */
data class RealmView(
    val name: String,
    val loginMessage: String?,
    val loginBroadcast: String?,
    val baseXpRate: Double,
    val globalXpRate: Double,
    val spawnCoord: String,
    val respawnCoord: String,
    val devMode: Boolean,
    val requireRegistration: Boolean,
    val ignorePasswords: Boolean,
    val autoAssignDisplayNames: Boolean,
) {
    companion object {
        fun of(name: String, config: RealmConfig): RealmView =
            RealmView(
                name = name,
                loginMessage = config.loginMessage,
                loginBroadcast = config.loginBroadcast,
                baseXpRate = config.baseXpRate,
                globalXpRate = config.globalXpRate,
                spawnCoord = RealmRows.coordText(config.spawnCoord),
                respawnCoord = RealmRows.coordText(config.respawnCoord),
                devMode = config.devMode,
                requireRegistration = config.requireRegistration,
                ignorePasswords = config.ignorePasswords,
                autoAssignDisplayNames = config.autoAssignDisplayNames,
            )
    }
}
