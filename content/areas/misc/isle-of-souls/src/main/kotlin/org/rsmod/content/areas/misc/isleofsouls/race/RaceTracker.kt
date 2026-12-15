package org.rsmod.content.areas.misc.isleofsouls.race

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.Team
import org.rsmod.content.areas.misc.isleofsouls.teams.TeamRoster
import org.rsmod.game.entity.Player

/** A claim made or joined this game tick, waiting for the announcer. */
data class RaceClaimed(val task: RaceTask, val player: Player, val teamId: Int)

/** An admin completion (or a team added to one) waiting for the announcer. */
data class RaceAdminClaimed(val task: RaceTask, val claimants: List<RaceClaimant>)

/** What an admin change to a team task did. */
enum class RaceAdminResult {
    Done,
    NoSuchTask,
    NoSuchTeam,
    AlreadyClaimed,
    NotClaimed,
    TeamAlreadyOnTask,
    NoSuchReopen,
    FutureTime,
}

/**
 * The race: who claimed each race task first. The rules (see `docs/isle_of_souls_race_tasks.md`):
 * - only players on a team can claim, and only while `race.open` is on;
 * - a task is claimed once; claims made in the same game tick share it, so a raid party (or two
 *   teams finishing together) are all named and every team on it earns the points;
 * - team totals are worked out from the claims, so changing a tier's points rescales them.
 *
 * Claims are saved to `race-claims.json` next to the other league files. Until [load] is called
 * nothing touches the disk, so tests use it in memory. Everything here runs on the game thread.
 */
class RaceTracker(private val teams: LeagueTeams, private val clock: () -> Long) {
    @Inject constructor(teams: LeagueTeams) : this(teams, System::currentTimeMillis)

    private var store = RaceClaimStore()
    private var dir: Path? = null
    private val listeners = mutableListOf<() -> Unit>()
    private val pending = mutableListOf<RaceClaimed>()
    private val adminPending = mutableListOf<RaceAdminClaimed>()

    /** Every change, written to `race-history.log` once [load] has been called. */
    var history = RaceHistory(null)
        private set

    /** The game tick each claim was made on, to let others join it on the same tick. */
    private val claimCycles = hashMapOf<String, Int>()

    /** The game tick count, moved on by [newCycle]. */
    var cycle = 0
        private set

    /** Whether claims can be made right now (`race.open` in `event-settings.json`). */
    val open: Boolean
        get() = EventSettings.current.race.open

    val claims: Collection<RaceClaim>
        get() = store.all

    fun claimOf(taskId: String): RaceClaim? = store[taskId]

    /**
     * Starts saving to [dir] and reads the saved claims. A file that exists but cannot be read
     * stops the server rather than starting the race again from nothing.
     */
    fun load(dir: Path) {
        this.dir = dir
        history = RaceHistory(dir.resolve(RaceHistory.FILE))
        val file = dir.resolve(FILE)
        if (Files.exists(file)) {
            store =
                try {
                    RaceClaimStore.parse(Files.readString(file))
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "Could not read ${file.toAbsolutePath()}: ${e.message}. " +
                            "Fix or move the file and start the server again.",
                        e,
                    )
                }
        }
        logger.info { "Loaded ${store.all.size} team task completions." }
    }

    /**
     * Called at the start of every game tick: a claim can only be joined on the tick it is made.
     */
    fun newCycle() {
        cycle++
    }

    /** The team [player] would claim for, or `null` when they cannot claim (closed, no team). */
    fun claimingTeam(player: Player): Team? = if (open) teams.teamOf(player) else null

    /**
     * Tries every task whose trigger [matches] for [player]. Returns how many it claimed or joined.
     */
    fun trigger(player: Player, matches: (RaceTrigger) -> Boolean): Int {
        if (claimingTeam(player) == null) {
            return 0
        }
        var count = 0
        for (task in RaceTasks.all) {
            if (matches(task.trigger) && attempt(player, task)) {
                count++
            }
        }
        return count
    }

    /**
     * Claims [task] for [player]'s team, or adds them to a claim made earlier this same tick.
     * Returns whether anything changed.
     */
    fun attempt(player: Player, task: RaceTask): Boolean {
        val team = claimingTeam(player) ?: return false
        val username = TeamRoster.normalize(player.username)
        val claimant = RaceClaimant(team.id, username, teams.nameOf(player))
        val existing = store[task.id]
        val claim: RaceClaim
        if (existing == null) {
            claim = RaceClaim(task.id, clock(), listOf(claimant))
        } else {
            val sameTick = claimCycles[task.id] == cycle
            if (!sameTick || existing.claimants.any { it.username == username }) {
                return false
            }
            claim = existing.copy(claimants = existing.claimants + claimant)
        }
        store.put(claim)
        val kind = if (existing == null) RaceHistoryKind.Completed else RaceHistoryKind.Joined
        history.record(RaceHistoryEntry(clock(), kind, task.id, BY_GAME, claim = claim))
        claimCycles[task.id] = cycle
        pending += RaceClaimed(task, player, team.id)
        save()
        changed()
        return true
    }

    /** Claims made or joined since the last call, oldest first, for the announcer. */
    fun takeClaimed(): List<RaceClaimed> {
        if (pending.isEmpty()) {
            return emptyList()
        }
        val taken = pending.toList()
        pending.clear()
        return taken
    }

    /** The race points [teamId] has: the points of every task it is named on. */
    fun points(teamId: Int): Int =
        store.all.filter { teamId in it.teamIds }.sumOf { RaceTasks.byId[it.taskId]?.points ?: 0 }

    /** How many race tasks [teamId] is named on. */
    fun claimCount(teamId: Int): Int =
        store.all.count { teamId in it.teamIds && it.taskId in RaceTasks.byId }

    /** When [teamId] made its latest claim, for the "reached its total first" tie-break. */
    fun reachedAt(teamId: Int): Long? =
        store.all.filter { teamId in it.teamIds }.maxOfOrNull { it.at }

    /** A team counter (only counted while the race is open), such as its boss kills. */
    fun teamCounter(teamId: Int, key: String): Int = store.teamCounter(teamId, key)

    /** Adds [amount] to [team]'s [key] counter and returns the new total. */
    fun addTeamCounter(team: Team, key: String, amount: Int = 1): Int {
        val total = store.addTeamCounter(team.id, key, amount)
        save()
        return total
    }

    /** Adds one to [player]'s [key] counter and returns the new total. */
    fun addPlayerCounter(player: Player, key: String): Int {
        val total = store.addPlayerCounter(TeamRoster.normalize(player.username), key, 1)
        save()
        return total
    }

    /**
     * Admin completions and added teams since the last call, for the announcer. Reopens and
     * restores are not announced.
     */
    fun takeAdminClaimed(): List<RaceAdminClaimed> {
        if (adminPending.isEmpty()) {
            return emptyList()
        }
        val taken = adminPending.toList()
        adminPending.clear()
        return taken
    }

    /**
     * An admin gives [taskId] to [teamId], naming [username] (the team's first member when it is
     * `null`). [at] backdates the completion (for a trigger that was missed); it defaults to now.
     * [by] and [reason] go to the history.
     */
    fun adminClaim(
        taskId: String,
        teamId: Int,
        username: String?,
        by: String = BY_ADMIN,
        reason: String? = null,
        at: Long? = null,
    ): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        val team = teams.team(teamId) ?: return RaceAdminResult.NoSuchTeam
        if (store[task.id] != null) {
            return RaceAdminResult.AlreadyClaimed
        }
        val now = clock()
        if (at != null && at > now) {
            return RaceAdminResult.FutureTime
        }
        val claimant = claimantFor(team, username)
        val claim = RaceClaim(task.id, at ?: now, listOf(claimant))
        store.put(claim)
        save()
        history.record(
            RaceHistoryEntry(now, RaceHistoryKind.AdminCompleted, task.id, by, reason, claim)
        )
        adminPending += RaceAdminClaimed(task, claim.claimants)
        changed()
        return RaceAdminResult.Done
    }

    /**
     * An admin adds [teamId] to the completion of [taskId], as if it had been in on it, keeping the
     * completion's time. For a team a trigger missed, such as one in a raid party.
     */
    fun adminAddTeam(
        taskId: String,
        teamId: Int,
        username: String?,
        by: String = BY_ADMIN,
        reason: String? = null,
    ): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        val team = teams.team(teamId) ?: return RaceAdminResult.NoSuchTeam
        val existing = store[task.id] ?: return RaceAdminResult.NotClaimed
        if (team.id in existing.teamIds) {
            return RaceAdminResult.TeamAlreadyOnTask
        }
        val claimant = claimantFor(team, username)
        val claim = existing.copy(claimants = existing.claimants + claimant)
        store.put(claim)
        save()
        history.record(
            RaceHistoryEntry(clock(), RaceHistoryKind.TeamAdded, task.id, by, reason, claim)
        )
        adminPending += RaceAdminClaimed(task, listOf(claimant))
        changed()
        return RaceAdminResult.Done
    }

    /**
     * An admin takes [taskId] back off whoever claimed it, so it is open again. The history keeps
     * the completion, so [adminRestore] can put it back.
     */
    fun adminUnclaim(taskId: String, by: String = BY_ADMIN, reason: String? = null): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        val removed = store.remove(task.id) ?: return RaceAdminResult.NotClaimed
        claimCycles.remove(task.id)
        save()
        history.record(
            RaceHistoryEntry(clock(), RaceHistoryKind.Reopened, task.id, by, reason, removed)
        )
        changed()
        return RaceAdminResult.Done
    }

    /**
     * Puts back the completion of [taskId] that the reopen made at [reopenedAt] took away (its
     * latest reopen when `null`), with its original players and time. The task has to be open.
     */
    fun adminRestore(
        taskId: String,
        reopenedAt: Long?,
        by: String = BY_ADMIN,
        reason: String? = null,
    ): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        if (store[task.id] != null) {
            return RaceAdminResult.AlreadyClaimed
        }
        val reopen = history.reopen(task.id, reopenedAt) ?: return RaceAdminResult.NoSuchReopen
        val claim = checkNotNull(reopen.claim).copy(taskId = task.id)
        store.put(claim)
        save()
        history.record(
            RaceHistoryEntry(clock(), RaceHistoryKind.Restored, task.id, by, reason, claim)
        )
        changed()
        return RaceAdminResult.Done
    }

    private fun claimantFor(team: Team, username: String?): RaceClaimant {
        val login = username?.let(TeamRoster::normalize) ?: team.members.firstOrNull() ?: ""
        val name = if (login.isEmpty()) team.name else teams.nameOf(login)
        return RaceClaimant(team.id, login, name)
    }

    /** Clears every claim and counter, backing the file up first. Returns how many claims went. */
    fun resetAll(by: String = BY_ADMIN, reason: String? = null): Int {
        val copy = backup()
        val cleared = store.clear()
        claimCycles.clear()
        pending.clear()
        adminPending.clear()
        save()
        val note = "$cleared completion(s) cleared" + copy?.let { ", backup $it" }.orEmpty()
        history.record(
            RaceHistoryEntry(clock(), RaceHistoryKind.Reset, null, by, reason, note = note)
        )
        changed()
        return cleared
    }

    /** Runs [listener] after every claim, unclaim and reset. */
    fun onChange(listener: () -> Unit) {
        listeners += listener
    }

    private fun changed() {
        for (listener in listeners) {
            try {
                listener()
            } catch (e: Exception) {
                logger.error(e) { "A team task change listener failed." }
            }
        }
    }

    private fun save() {
        val file = dir?.resolve(FILE) ?: return
        try {
            LeagueFiles.writeAtomically(file, store.toJson())
        } catch (e: IOException) {
            logger.error(e) { "Could not save the team task completions to $file." }
        }
    }

    /** Copies the claims file aside; returns the copy's name, or `null` when there was none. */
    private fun backup(): String? {
        val file = dir?.resolve(FILE) ?: return null
        if (!Files.exists(file)) {
            return null
        }
        val stamp = LocalDateTime.now().format(BACKUP_STAMP)
        val copy = file.resolveSibling("race-claims.$stamp.bak.json")
        return try {
            Files.copy(file, copy, REPLACE_EXISTING)
            copy.fileName.toString()
        } catch (e: IOException) {
            logger.error(e) { "Could not back up the team task completions to $copy." }
            null
        }
    }

    companion object {
        const val FILE = "race-claims.json"

        /** [RaceHistoryEntry.by] for completions players made. */
        const val BY_GAME = "game"

        /** [RaceHistoryEntry.by] when the caller does not say who. */
        const val BY_ADMIN = "admin"

        /** [RaceHistoryEntry.by] for the admin panel. */
        const val BY_PANEL = "panel"

        private val logger = InlineLogger()
        private val BACKUP_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
