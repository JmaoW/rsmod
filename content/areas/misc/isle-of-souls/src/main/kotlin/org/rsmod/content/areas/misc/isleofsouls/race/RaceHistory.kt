package org.rsmod.content.areas.misc.isleofsouls.race

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import com.github.michaelbull.logging.InlineLogger
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.nio.file.StandardOpenOption.CREATE
import org.rsmod.content.areas.misc.isleofsouls.teams.teamJson

/** What a line of the team task history records. */
enum class RaceHistoryKind(val key: String, val label: String) {
    /** A player completed the task first. */
    Completed("completed", "Completed"),
    /** Another player joined a completion on the same game tick. */
    Joined("joined", "Joined"),
    /** An admin marked the task completed. */
    AdminCompleted("admin-completed", "Completed by an admin"),
    /** An admin added another team to a completion. */
    TeamAdded("team-added", "Team added"),
    /** An admin reopened the task; the line keeps the completion that was taken away. */
    Reopened("reopened", "Reopened"),
    /** An admin put a reopened completion back as it was. */
    Restored("restored", "Restored"),
    /** Every completion and counter was cleared. */
    Reset("reset", "Reset all");

    companion object {
        fun of(key: String): RaceHistoryKind? = entries.firstOrNull { it.key == key }
    }
}

/**
 * One change to the team tasks. [claim] is the completion after the change, or for [Reopened] the
 * completion that was removed (so it can be restored). [by] is `game` for completions players
 * made, `panel` for the admin panel, or the admin's login for an in-game command.
 */
data class RaceHistoryEntry(
    val at: Long,
    val kind: RaceHistoryKind,
    val taskId: String?,
    val by: String,
    val reason: String? = null,
    val claim: RaceClaim? = null,
    val note: String? = null,
)

/**
 * Every change to the team tasks, oldest first, one JSON object per line in `race-history.log`.
 * Nothing is ever removed from it, so a reopened completion can always be found again. Without a
 * file (tests) the lines are kept in memory.
 */
class RaceHistory(private val file: Path?) {
    private val memory = mutableListOf<RaceHistoryEntry>()

    @Synchronized
    fun record(entry: RaceHistoryEntry) {
        if (file == null) {
            memory += entry
            return
        }
        try {
            Files.createDirectories(file.toAbsolutePath().parent)
            Files.writeString(file, teamJson.writeValueAsString(toJson(entry)) + "\n", CREATE, APPEND)
        } catch (e: IOException) {
            logger.error(e) { "Could not write to the team task history $file." }
        }
    }

    /** The newest [limit] lines (only those about [taskId] when it is given), newest first. */
    @Synchronized
    fun recent(limit: Int = DEFAULT_LIMIT, taskId: String? = null): List<RaceHistoryEntry> {
        val wanted = taskId?.uppercase()
        return all().asReversed().asSequence().filter { wanted == null || it.taskId == wanted }.take(limit).toList()
    }

    /**
     * The reopen of [taskId] made at [at], or its latest reopen when [at] is `null`: the
     * completion an admin can restore.
     */
    @Synchronized
    fun reopen(taskId: String, at: Long?): RaceHistoryEntry? =
        all().lastOrNull {
            it.kind == RaceHistoryKind.Reopened &&
                it.taskId == taskId &&
                it.claim != null &&
                (at == null || it.at == at)
        }

    private fun all(): List<RaceHistoryEntry> {
        if (file == null) {
            return memory.toList()
        }
        if (!Files.exists(file)) {
            return emptyList()
        }
        return try {
            Files.readAllLines(file).mapNotNull(::parseLine)
        } catch (e: IOException) {
            logger.error(e) { "Could not read the team task history $file." }
            emptyList()
        }
    }

    companion object {
        const val FILE = "race-history.log"
        const val DEFAULT_LIMIT = 300

        private val logger = InlineLogger()

        fun toJson(entry: RaceHistoryEntry): ObjectNode {
            val node = teamJson.createObjectNode()
            node.put("at", entry.at)
            node.put("kind", entry.kind.key)
            entry.taskId?.let { node.put("task", it) }
            node.put("by", entry.by)
            entry.reason?.let { node.put("reason", it) }
            entry.claim?.let { claim ->
                val claimNode = node.putObject("claim")
                claimNode.put("at", claim.at)
                val array = claimNode.putArray("claimants")
                for (claimant in claim.claimants) {
                    val item = array.addObject()
                    item.put("team", claimant.teamId)
                    item.put("player", claimant.username)
                    item.put("name", claimant.name)
                }
            }
            entry.note?.let { node.put("note", it) }
            return node
        }

        /** One line of the file, or `null` when it cannot be read (the rest still loads). */
        fun parseLine(line: String): RaceHistoryEntry? {
            if (line.isBlank()) {
                return null
            }
            return try {
                val node = teamJson.readTree(line)
                val kind = RaceHistoryKind.of(node.get("kind").asText()) ?: return null
                val taskId = node.get("task")?.asText()
                RaceHistoryEntry(
                    at = node.get("at").asLong(),
                    kind = kind,
                    taskId = taskId,
                    by = node.get("by")?.asText() ?: "",
                    reason = node.get("reason")?.asText(),
                    claim = node.get("claim")?.let { parseClaim(taskId ?: "", it) },
                    note = node.get("note")?.asText(),
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun parseClaim(taskId: String, node: JsonNode): RaceClaim? {
            val claimants =
                node.get("claimants")?.map { item ->
                    val player = item.get("player").asText()
                    RaceClaimant(
                        teamId = item.get("team").asInt(),
                        username = player,
                        name = item.get("name")?.asText() ?: player,
                    )
                }
            if (claimants.isNullOrEmpty()) {
                return null
            }
            return RaceClaim(taskId, node.get("at").asLong(), claimants)
        }
    }
}
