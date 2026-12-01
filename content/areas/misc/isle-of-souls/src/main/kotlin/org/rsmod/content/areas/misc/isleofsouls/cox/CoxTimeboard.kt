package org.rsmod.content.areas.misc.isleofsouls.cox

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.game.MapClock
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Challenge Timeboard (TSPS; wiki): the "Score board" on Mount Quidamortem keeps this world's
 * five fastest Challenge Mode times with their team leaders, and the best time for each of the
 * wiki's team sizes (Solo, 2-10, 11-15, 16-23, 24+). A team that makes the five is told "Your team
 * has made it onto this world's Challenge Timeboard!" (TSPS's capture, word for word).
 *
 * The cache has no interface for it and no recording reads it, so Read shows a message box (TSPS
 * guessed the same). Records last until the server restarts.
 */
@Singleton
class CoxTimeboard @Inject constructor() {
    data class Entry(val ticks: Int, val leader: String, val size: Int)

    private val top = ArrayList<Entry>()
    private val bestBySize = HashMap<String, Entry>()

    /** Records a finished Challenge Mode raid; true if it made the five. */
    fun record(entry: Entry): Boolean {
        val bracket = bracket(entry.size)
        val previous = bestBySize[bracket]
        if (previous == null || entry.ticks < previous.ticks) bestBySize[bracket] = entry
        top += entry
        top.sortBy { it.ticks }
        while (top.size > TOP) top.removeAt(top.size - 1)
        return entry in top
    }

    fun lines(): List<String> {
        val out = ArrayList<String>()
        if (top.isEmpty()) {
            out += "No Challenge Mode raid has been completed on this world yet."
            return out
        }
        top.forEachIndexed { i, e -> out += "${i + 1}. ${time(e.ticks)} - ${e.leader} (${e.size})" }
        for (bracket in BRACKETS) {
            bestBySize[bracket]?.let { out += "$bracket: ${time(it.ticks)} - ${it.leader}" }
        }
        return out
    }

    companion object {
        const val TOP = 5
        val BRACKETS =
            listOf("Solo", "2-10 players", "11-15 players", "16-23 players", "24+ players")

        fun bracket(size: Int): String =
            when {
                size <= 1 -> BRACKETS[0]
                size <= 10 -> BRACKETS[1]
                size <= 15 -> BRACKETS[2]
                size <= 23 -> BRACKETS[3]
                else -> BRACKETS[4]
            }

        fun time(ticks: Int): String {
            val centis = ticks * 60
            val seconds = centis / 100
            return "%d:%02d.%02d".format(seconds / 60, seconds % 60, centis % 100)
        }
    }
}

object CoxTimeboardLocs : LocReferences() {
    val board = find("raids_challenge_scores")
}

class CoxTimeboardScript
@Inject
constructor(private val board: CoxTimeboard, private val clock: MapClock) : PluginScript() {
    override fun ScriptContext.startup() {
        onOpLoc1(CoxTimeboardLocs.board) { read() }
        onEvent<CoxEvents.OlmDefeated> {
            if (!raid.challenge) return@onEvent
            val leader = raid.party.leader?.displayName ?: "Unknown"
            val ticks = clock.cycle - raid.startCycle
            val made = board.record(CoxTimeboard.Entry(ticks, leader, raid.scaling.size))
            if (made) {
                for (member in raid.active) {
                    member.player.mes(
                        "Your team has made it onto this world's Challenge Timeboard!"
                    )
                }
            }
        }
    }

    private suspend fun ProtectedAccess.read() {
        val lines = board.lines()
        startDialogue {
            for (chunk in lines.chunked(LINES_PER_BOX)) mesbox(chunk.joinToString("<br>"))
        }
    }

    private companion object {
        const val LINES_PER_BOX = 4
    }
}
