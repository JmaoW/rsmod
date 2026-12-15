package org.rsmod.content.areas.misc.isleofsouls.event

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.rsmod.api.player.output.ChatType
import org.rsmod.api.player.output.mes
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.race.RaceAdminClaimed
import org.rsmod.content.areas.misc.isleofsouls.race.RaceClaimed
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTrigger
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskCompleted
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.stat.StatType

/**
 * Sends the league's server-wide announcements. What gets announced comes from the
 * [AnnouncementConfig] in `announcements.json`; the functions here are called by whatever notices
 * the thing: task completions, level-ups, deaths, and rare drops.
 *
 * To announce something new, add a function here and a message to [AnnouncementMessages], a switch
 * in [AnnouncementConfig], and call it from the place that sees the event.
 *
 * Task, level, death, drop and pet lines are held until the end of the game tick ([flush]), so a
 * race claim made on the same tick can replace the lines it covers (the first 99 Mining sends only
 * the race line), several claims by one team become one line, and a burst of other lines is capped
 * at [MAX_LINES_PER_WINDOW] a minute (the rest fold into "...and N more"). Race lines are never
 * capped. Admin lines (freeze, lead changes, [broadcast]) are sent at once.
 */
class LeagueAnnouncer
@Inject
constructor(
    private val players: PlayerList,
    private val teams: LeagueTeams,
    private val objTypes: ObjTypeList,
) {
    var config: AnnouncementConfig = AnnouncementConfig()
        private set

    private var dir: Path? = null

    /** What a held line is about, so a race claim on the same tick can replace it. */
    private sealed interface Subject {
        data class Level(val player: Player) : Subject

        data class Task(val player: Player) : Subject

        data class Drop(val player: Player, val item: String, val echoUnique: Boolean) : Subject

        data class Pet(val player: Player, val item: String) : Subject

        data object Death : Subject
    }

    private class Held(val text: String, val subject: Subject)

    private val held = mutableListOf<Held>()

    /** The ticks the last few capped lines went out on, oldest first. */
    private val sentTicks = ArrayDeque<Int>()
    private var folded = 0

    /**
     * Reads `announcements.json` from [dir], writing one with the default settings the first time
     * so there is something to edit. A file that exists but is invalid stops the server.
     */
    fun load(dir: Path) {
        this.dir = dir
        val file = dir.resolve(FILE)
        if (!Files.exists(file)) {
            try {
                Files.createDirectories(dir)
                LeagueFiles.writeAtomically(file, config.toJson())
            } catch (e: IOException) {
                logger.error(e) { "Could not write the default $FILE." }
            }
            return
        }
        config =
            try {
                AnnouncementConfig.parse(Files.readString(file))
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Could not read ${file.toAbsolutePath()}: ${e.message}. " +
                        "Fix or move the file and start the server again.",
                    e,
                )
            }
    }

    /** Re-reads the file. Returns `null` on success, or why it was rejected (nothing changes). */
    fun reload(): String? {
        val file = dir?.resolve(FILE) ?: return "Announcements are not saved to disk."
        if (!Files.exists(file)) {
            return "there is no $FILE yet"
        }
        return try {
            config = AnnouncementConfig.parse(Files.readString(file))
            null
        } catch (e: Exception) {
            e.message?.lineSequence()?.first()?.trim() ?: "the file could not be read"
        }
    }

    /** Sends [text] to every player online. */
    fun broadcast(text: String) {
        for (player in players) {
            player.mes(text, ChatType.Broadcast)
        }
    }

    fun taskCompleted(event: LeagueTaskCompleted) {
        val kind = config.forTask(event.taskId, event.tier, event.firstTeamToComplete) ?: return
        val who = who(event.player)
        hold(
            Subject.Task(event.player),
            when (kind) {
                TaskAnnouncement.Completed ->
                    AnnouncementMessages.taskCompleted(who, event.tier, event.taskName)
                TaskAnnouncement.FirstTeam ->
                    AnnouncementMessages.firstToComplete(who, event.tier, event.taskName)
            },
        )
    }

    fun levelReached(player: Player, stat: StatType, level: Int) {
        if (!config.announcesLevel(level)) {
            return
        }
        val skill = LeagueChat.titleCase(stat.internalNameValue)
        hold(Subject.Level(player), AnnouncementMessages.levelReached(who(player), level, skill))
    }

    fun died(player: Player) {
        if (config.deaths) {
            hold(Subject.Death, AnnouncementMessages.death(who(player)))
        }
    }

    /**
     * Announces a drop if it is [boosted] by the relics' drop rate, is a pet, is an echo boss's
     * unique ([echoUnique], always announced), or [obj] is on the configured list.
     * [LeagueEventScript] calls this for everything a monster's drop table hands out. Pets get
     * their own line. The giants' keys are boosted so they drop more often, but they are not worth
     * a broadcast unless they are on the configured list.
     */
    fun drop(
        player: Player,
        obj: ObjType,
        count: Int,
        boosted: Boolean = false,
        echoUnique: Boolean = false,
    ) {
        val type = objTypes[obj]
        val pet = LeaguePets.isPet(type.name) || LeaguePets.isPetObj(type.id)
        val quiet = type.internalName?.lowercase() in QUIET_BOOSTED_DROPS
        if (pet) {
            // The pet module announces pets as it hands them out (following, backpack, lost or
            // duplicate), so the drop itself says nothing.
            return
        } else if (
            echoUnique ||
                config.announcesDrop(boosted && !quiet, pet = false) ||
                config.announcesDrop(type.internalName)
        ) {
            hold(
                Subject.Drop(player, type.name, echoUnique),
                AnnouncementMessages.drop(who(player), type.name, count),
            )
        }
    }

    /** Announces a pet that appeared as [player]'s follower. */
    fun pet(player: Player, obj: ObjType) {
        if (config.dropPets) {
            val name = objTypes[obj].name
            hold(Subject.Pet(player, name), AnnouncementMessages.pet(who(player), name))
        }
    }

    /** Announces a pet that went into [player]'s inventory (they had a follower out). */
    fun petBackpack(player: Player, obj: ObjType) {
        if (config.dropPets) {
            val name = objTypes[obj].name
            hold(Subject.Pet(player, name), AnnouncementMessages.petBackpack(who(player), name))
        }
    }

    /** Announces a pet that [player] could not take (Probita has it) or already owned. */
    fun petLost(player: Player, obj: ObjType) {
        if (config.dropPets) {
            val name = objTypes[obj].name
            hold(Subject.Pet(player, name), AnnouncementMessages.petDuplicate(who(player), name))
        }
    }

    /** Announces a pet [player] already owned. */
    fun petDuplicate(player: Player, obj: ObjType) {
        if (config.dropPets) {
            val name = objTypes[obj].name
            hold(Subject.Pet(player, name), AnnouncementMessages.petDuplicate(who(player), name))
        }
    }

    fun leadTaken(team: TeamStanding) {
        if (config.leadChanges) {
            broadcast(AnnouncementMessages.leadTaken(team.name, team.points))
        }
    }

    /** The freeze announcement: a line saying so, then the top [TOP_COUNT] teams. */
    fun frozen(standings: List<TeamStanding>) {
        for (line in AnnouncementMessages.frozen(standings.take(TOP_COUNT))) {
            broadcast(line)
        }
    }

    fun unfrozen() {
        broadcast(AnnouncementMessages.unfrozen())
    }

    /**
     * Sends this tick's lines: the race lines for [claims] first, then every held line that no
     * claim covers, capped at [MAX_LINES_PER_WINDOW] per [WINDOW_TICKS]. [tick] is the current game
     * tick.
     */
    fun flush(claims: List<RaceClaimed>, tick: Int) {
        for (line in raceLines(claims)) {
            broadcast(line)
        }
        val lines = held.filterNot { covered(it.subject, claims) }.map(Held::text)
        held.clear()

        while (sentTicks.isNotEmpty() && tick - sentTicks.first() >= WINDOW_TICKS) {
            sentTicks.removeFirst()
        }
        if (folded > 0 && sentTicks.size < MAX_LINES_PER_WINDOW) {
            broadcast(AnnouncementMessages.held(folded))
            sentTicks.addLast(tick)
            folded = 0
        }
        for (line in lines) {
            if (sentTicks.size < MAX_LINES_PER_WINDOW) {
                broadcast(line)
                sentTicks.addLast(tick)
            } else {
                folded++
            }
        }
    }

    /**
     * Announces completions an admin made (or teams an admin added to one) the same way as a
     * player's: "Alice of Alpha completed X (+3 points).". Not held back or counted in the cap.
     */
    fun adminClaimed(claims: List<RaceAdminClaimed>) {
        for (claim in claims) {
            val byTeam = LinkedHashMap<Int, MutableList<String>>()
            for (claimant in claim.claimants) {
                byTeam.getOrPut(claimant.teamId, ::mutableListOf) += claimant.name
            }
            val who =
                AnnouncementMessages.raceWho(
                    byTeam.map { (teamId, players) ->
                        (teams.team(teamId)?.name ?: "Team $teamId") to players
                    }
                )
            broadcast(
                AnnouncementMessages.raceClaimed(
                    who = who,
                    tasks = listOf(claim.task.name),
                    points = claim.task.points,
                    eachTeam = byTeam.size > 1,
                )
            )
        }
    }

    private fun hold(subject: Subject, text: String) {
        held += Held(text, subject)
    }

    /** Whether a race claim this tick replaces the held line about [subject]. */
    private fun covered(subject: Subject, claims: List<RaceClaimed>): Boolean =
        when (subject) {
            is Subject.Level ->
                claims.any { it.player === subject.player && it.task.trigger.isLevelTrigger() }
            is Subject.Task -> claims.any { it.player === subject.player }
            is Subject.Drop ->
                claims.any { claim ->
                    claim.player === subject.player &&
                        when (val trigger = claim.task.trigger) {
                            is RaceTrigger.Item -> trigger.matches(subject.item)
                            RaceTrigger.EchoUnique -> subject.echoUnique
                            else -> false
                        }
                }
            is Subject.Pet ->
                claims.any { it.player === subject.player && it.task.trigger == RaceTrigger.Pet }
            Subject.Death -> false
        }

    private fun RaceTrigger.isLevelTrigger(): Boolean =
        this is RaceTrigger.Level ||
            this is RaceTrigger.Total ||
            this is RaceTrigger.Combat ||
            this == RaceTrigger.Maxed ||
            this == RaceTrigger.TeamSame99 ||
            this == RaceTrigger.Team126

    /**
     * One line per group of claims made by the same players: a single task, or "claimed 3 tasks:
     * ..." for several. Claims joined by more teams on the same tick are one line naming them all.
     */
    private fun raceLines(claims: List<RaceClaimed>): List<String> {
        if (claims.isEmpty()) {
            return emptyList()
        }
        // Task to the players on it this tick, in the order they claimed.
        val byTask = LinkedHashMap<String, MutableList<RaceClaimed>>()
        for (claim in claims) {
            byTask.getOrPut(claim.task.id, ::mutableListOf) += claim
        }
        // Group tasks whose claimants are the same players.
        val groups = LinkedHashMap<List<Pair<Int, String>>, MutableList<List<RaceClaimed>>>()
        for (onTask in byTask.values) {
            val key = onTask.map { it.teamId to it.player.username.lowercase() }
            groups.getOrPut(key, ::mutableListOf) += onTask
        }
        return groups.values.map { tasks ->
            val first = tasks.first()
            val byTeam = LinkedHashMap<Int, MutableList<String>>()
            for (claim in first) {
                byTeam.getOrPut(claim.teamId, ::mutableListOf) += teams.nameOf(claim.player)
            }
            val who =
                AnnouncementMessages.raceWho(
                    byTeam.map { (teamId, players) ->
                        (teams.team(teamId)?.name ?: "Team $teamId") to players
                    }
                )
            AnnouncementMessages.raceClaimed(
                who = who,
                tasks = tasks.map { it.first().task.name },
                points = tasks.sumOf { it.first().task.points },
                eachTeam = byTeam.size > 1,
            )
        }
    }

    private fun who(player: Player): String =
        AnnouncementMessages.who(teams.nameOf(player), teams.teamOf(player)?.name)

    companion object {
        const val FILE = "announcements.json"

        /** At most this many held (non-race) lines go out per [WINDOW_TICKS]. */
        const val MAX_LINES_PER_WINDOW = 6

        /** One minute. */
        const val WINDOW_TICKS = 100
        private const val TOP_COUNT = 3

        /** Boosted drops that are never announced for being boosted (the giants' keys). */
        private val QUIET_BOOSTED_DROPS = setOf("mossy_key", "hillgiant_boss_key")
        private val logger = InlineLogger()
    }
}
