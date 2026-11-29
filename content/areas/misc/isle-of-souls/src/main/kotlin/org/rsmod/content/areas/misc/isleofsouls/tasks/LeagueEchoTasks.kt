package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_npcs
import org.rsmod.content.areas.misc.isleofsouls.kalphite.echo_kalphite_npcs
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.echo_kbd_npcs
import org.rsmod.content.areas.misc.isleofsouls.masteries.LeagueMasteryTasks
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.thermy_npcs
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.type.npc.NpcType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * One echo boss, for the tasks that count echo bosses. [bit] is its place in the saved record.
 * [npc] is its own npc type, whose kills count by themselves; an echo boss that shares its normal
 * boss's type ([npc] `null`, Sol Heredit) is counted by its content publishing [EchoBossKilled].
 */
class EchoBoss(val key: String, val bit: Int, val npc: NpcType?)

/** An echo boss with no npc type of its own was killed, by [hero]: see [EchoBoss.npc]. */
data class EchoBossKilled(val hero: Player, val key: String) : UnboundEvent

/** The echo bosses on the isle so far. Add each new one here (a new [EchoBoss.bit] each). */
object EchoBosses {
    const val CERBERUS = "cerberus"
    const val SOL_HEREDIT = "sol_heredit"
    const val THERMY = "thermonuclear_smoke_devil"
    const val HESPORI = "hespori"
    const val CORRUPTED_HUNLLEF = "corrupted_hunllef"
    const val KALPHITE_QUEEN = "kalphite_queen"
    const val KING_BLACK_DRAGON = "king_black_dragon"
    const val DAGANNOTH_KINGS = "dagannoth_kings"
    const val GROTESQUE_GUARDIANS = "grotesque_guardians"

    val all: List<EchoBoss> =
        listOf(
            EchoBoss(CERBERUS, 0, cerberus_npcs.echo_boss),
            EchoBoss(SOL_HEREDIT, 1, null),
            EchoBoss(THERMY, 2, thermy_npcs.echo_boss),
            EchoBoss(HESPORI, 3, hespori_npcs.echo_boss),
            // Shares the Corrupted Hunllef's types: the Gauntlet publishes its kill.
            EchoBoss(CORRUPTED_HUNLLEF, 4, null),
            EchoBoss(KALPHITE_QUEEN, 5, echo_kalphite_npcs.crawling),
            EchoBoss(KING_BLACK_DRAGON, 6, echo_kbd_npcs.boss),
            // Three npcs, one kill: the lair publishes it once for the top damage.
            EchoBoss(DAGANNOTH_KINGS, 7, null),
            // Shares the Guardians' types: the roof publishes the kill for Dusk (Echo)'s top
            // damage.
            EchoBoss(GROTESQUE_GUARDIANS, 8, null),
        )

    fun of(npcId: Int): EchoBoss? = all.firstOrNull { it.npc?.id == npcId }

    fun of(key: String): EchoBoss? = all.firstOrNull { it.key == key }
}

/**
 * Completes the tasks for killing echo bosses, for the player who did the most damage and their
 * team, as with any task:
 * - the league tasks "Kill 1 / 2 / 3 unique Echo Bosses" and the counted "Kill 25 / 75 Echo
 *   Bosses";
 * - the combat mastery tasks "Defeat an Echo Boss", "Defeat two unique Echo Bosses" and "Defeat
 *   three unique Echo Bosses".
 *
 * Which echo bosses have been killed is a team counter per boss (a player with no team keeps it in
 * the [league_progress.echo_bosses] bits), so a kill by either partner counts for both.
 */
class LeagueEchoTasks
@Inject
constructor(
    private val tracker: LeagueTaskTracker,
    private val masteries: LeagueMasteryTasks,
    private val teams: LeagueTeams,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDeathEvents.Killed> {
            val hero = hero ?: return@onEvent
            val boss = EchoBosses.of(npc.type.id) ?: return@onEvent
            kill(hero, boss)
        }
        onEvent<EchoBossKilled> { EchoBosses.of(key)?.let { kill(hero, it) } }
    }

    internal fun kill(player: Player, boss: EchoBoss) {
        tracker.addProgress(player, TASK_KILL_25, league_progress.echo_kills_25, 25)
        tracker.addProgress(player, TASK_KILL_75, league_progress.echo_kills_75, 75)
        val unique = recordUnique(player, boss)
        for ((index, task) in UNIQUE_TASKS.withIndex()) {
            if (unique >= index + 1) {
                tracker.complete(player, task)
                masteries.complete(player, UNIQUE_MASTERY_SLOTS[index])
            }
        }
    }

    /** Records that [player] (and their team) killed [boss]. Returns how many unique are done. */
    private fun recordUnique(player: Player, boss: EchoBoss): Int {
        val team = teams.teamOf(player)
        if (team != null) {
            teams.incrementCounter(team, counterName(boss), 1)
            return EchoBosses.all.count { teams.counter(team, counterName(it)) >= 1 }
        }
        val bits = player.vars[league_progress.echo_bosses] or (1 shl boss.bit)
        VarPlayerIntMapSetter.set(player, league_progress.echo_bosses, bits)
        return Integer.bitCount(bits)
    }

    private fun counterName(boss: EchoBoss): String = "echo_boss_${boss.key}"

    companion object {
        const val TASK_KILL_25 = 1796
        const val TASK_KILL_75 = 1797

        /** "Kill 1 / 2 / 3 unique Echo Bosses". */
        val UNIQUE_TASKS = listOf(1790, 1791, 1792)

        /** The combat mastery tasks for one, two and three unique echo bosses (slots 7 to 9). */
        val UNIQUE_MASTERY_SLOTS = listOf(7, 8, 9)
    }
}
