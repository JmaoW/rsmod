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

/** What an admin claim or unclaim did. */
enum class RaceAdminResult {
    Done,
    NoSuchTask,
    NoSuchTeam,
    AlreadyClaimed,
    NotClaimed,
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
        if (existing == null) {
            store.put(RaceClaim(task.id, clock(), listOf(claimant)))
        } else {
            val sameTick = claimCycles[task.id] == cycle
            if (!sameTick || existing.claimants.any { it.username == username }) {
                return false
            }
            store.put(existing.copy(claimants = existing.claimants + claimant))
        }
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

    /** An admin gives [taskId] to [teamId], naming [username] (or nobody in particular). */
    fun adminClaim(taskId: String, teamId: Int, username: String?): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        val team = teams.team(teamId) ?: return RaceAdminResult.NoSuchTeam
        if (store[task.id] != null) {
            return RaceAdminResult.AlreadyClaimed
        }
        val login = username?.let(TeamRoster::normalize) ?: team.members.firstOrNull() ?: ""
        val name = if (login.isEmpty()) team.name else teams.nameOf(login)
        store.put(RaceClaim(task.id, clock(), listOf(RaceClaimant(team.id, login, name))))
        save()
        changed()
        return RaceAdminResult.Done
    }

    /** An admin takes [taskId] back off whoever claimed it, so it is open again. */
    fun adminUnclaim(taskId: String): RaceAdminResult {
        val task = RaceTasks.byId[taskId.uppercase()] ?: return RaceAdminResult.NoSuchTask
        store.remove(task.id) ?: return RaceAdminResult.NotClaimed
        claimCycles.remove(task.id)
        save()
        changed()
        return RaceAdminResult.Done
    }

    /** Clears every claim and counter, backing the file up first. Returns how many claims went. */
    fun resetAll(): Int {
        backup()
        val cleared = store.clear()
        claimCycles.clear()
        pending.clear()
        save()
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

    private fun backup() {
        val file = dir?.resolve(FILE) ?: return
        if (!Files.exists(file)) {
            return
        }
        val stamp = LocalDateTime.now().format(BACKUP_STAMP)
        val copy = file.resolveSibling("race-claims.$stamp.bak.json")
        try {
            Files.copy(file, copy, REPLACE_EXISTING)
        } catch (e: IOException) {
            logger.error(e) { "Could not back up the team task completions to $copy." }
        }
    }

    companion object {
        const val FILE = "race-claims.json"

        private val logger = InlineLogger()
        private val BACKUP_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
