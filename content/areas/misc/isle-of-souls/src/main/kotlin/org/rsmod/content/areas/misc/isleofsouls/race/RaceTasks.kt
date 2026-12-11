package org.rsmod.content.areas.misc.isleofsouls.race

import com.fasterxml.jackson.databind.JsonNode
import org.rsmod.api.combat.mastery.MasteryStyle
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.teams.teamJson

/** A race task's tier. Its points come from `race.points` in `event-settings.json`. */
enum class RaceTier(val key: String, val label: String) {
    Easy("easy", "Easy"),
    Medium("medium", "Medium"),
    Hard("hard", "Hard");

    val points: Int
        get() = EventSettings.current.race.pointsFor(this)

    companion object {
        fun of(key: String): RaceTier? = entries.firstOrNull { it.key == key }
    }
}

/**
 * What completes a race task, parsed from its `trigger` text in `race_tasks.json`.
 *
 * |Text                                               |Meaning                                                                   |
 * |---------------------------------------------------|--------------------------------------------------------------------------|
 * |`level:<stat>:<n>`                                 |the player reaches level n in a skill (the stat's internal name)          |
 * |`combat:<n>`, `total:<n>`                          |combat level / total level n                                              |
 * |`maxed`                                            |99 in every league skill (Construction left out)                          |
 * |`teamSame99`, `team126`                            |both members of a team: 99 in the same skill / 126 combat                 |
 * |`kc:<a,b>`                                         |one of these collection log kill counts goes up (names without `clog_kc_`)|
 * |`kcTotal:<n>`                                      |the team's kills of the bosses on the list reach n                        |
 * |`echo:<key>`                                       |an echo boss is killed (keys from `EchoBosses`)                           |
 * |`item:<a\|b>`                                      |the player gets an item whose name starts with one of these (any case)    |
 * |`equip:<a\|b>`, `equipAll:<a\|b>`                  |the player wears one of / all of these (name starts)                      |
 * |`pet`, `echoUnique`                                |any pet / any echo boss unique drop                                       |
 * |`clue:<tier>`                                      |a reward casket of that tier is opened                                    |
 * |`slayerMaster:<key>`, `slayerTasks:<n>`, `superior`|Slayer: a task from that master, n tasks, a superior                      |
 * |`mastery:<style>:<tier>`                           |that combat mastery style (melee, ranged, magic) reaches that tier        |
 * |`relicTier:<n>`                                    |the team unlocks relic tier n                                             |
 * |`clogSlots:<n>`                                    |n collection log slots filled                                             |
 * |`pvpKill`                                          |a player from another team is killed in an open PvP zone                  |
 */
sealed interface RaceTrigger {
    data class Level(val stat: String, val level: Int) : RaceTrigger

    data class Combat(val level: Int) : RaceTrigger

    data class Total(val level: Int) : RaceTrigger

    data object Maxed : RaceTrigger

    data object TeamSame99 : RaceTrigger

    data object Team126 : RaceTrigger

    data class KillCount(val counters: Set<String>) : RaceTrigger

    data class KillTotal(val kills: Int) : RaceTrigger

    data class Echo(val key: String) : RaceTrigger

    data class Item(val names: List<String>) : RaceTrigger {
        fun matches(name: String): Boolean = names.any { name.startsWith(it, ignoreCase = true) }
    }

    data class Equip(val names: List<String>, val all: Boolean) : RaceTrigger

    data object Pet : RaceTrigger

    data object EchoUnique : RaceTrigger

    data class Clue(val tier: String) : RaceTrigger

    data class SlayerMaster(val key: String) : RaceTrigger

    data class SlayerTasks(val tasks: Int) : RaceTrigger

    data object Superior : RaceTrigger

    data class Mastery(val style: MasteryStyle, val tier: Int) : RaceTrigger

    data class RelicTier(val tier: Int) : RaceTrigger

    data class ClogSlots(val slots: Int) : RaceTrigger

    data object PvpKill : RaceTrigger

    companion object {
        fun parse(text: String): RaceTrigger {
            val kind = text.substringBefore(':')
            val arg = text.substringAfter(':', "")
            fun number(): Int =
                requireNotNull(arg.toIntOrNull()?.takeIf { it > 0 }) {
                    "\"$text\" needs a whole number above 0 after the colon"
                }
            fun names(separator: Char): List<String> {
                val list = arg.split(separator).map(String::trim).filter(String::isNotEmpty)
                require(list.isNotEmpty()) { "\"$text\" needs at least one name" }
                return list
            }
            return when (kind) {
                "level" -> {
                    val parts = arg.split(':')
                    require(parts.size == 2 && parts[1].toIntOrNull() != null) {
                        "\"$text\" must look like level:<skill>:<level>"
                    }
                    Level(parts[0], parts[1].toInt())
                }
                "combat" -> Combat(number())
                "total" -> Total(number())
                "maxed" -> Maxed
                "teamSame99" -> TeamSame99
                "team126" -> Team126
                "kc" -> KillCount(names(',').map { it.removePrefix(KC_PREFIX) }.toSet())
                "kcTotal" -> KillTotal(number())
                "echo" -> Echo(names(',').single())
                "item" -> Item(names('|'))
                "equip" -> Equip(names('|'), all = false)
                "equipAll" -> Equip(names('|'), all = true)
                "pet" -> Pet
                "echoUnique" -> EchoUnique
                "clue" -> Clue(names(',').single())
                "slayerMaster" -> SlayerMaster(names(',').single())
                "slayerTasks" -> SlayerTasks(number())
                "superior" -> Superior
                "mastery" -> {
                    val parts = arg.split(':')
                    val style = MasteryStyle.entries.firstOrNull { it.name.equals(parts[0], true) }
                    require(parts.size == 2 && style != null && (parts[1].toIntOrNull() ?: 0) > 0) {
                        "\"$text\" must look like mastery:<melee|ranged|magic>:<tier>"
                    }
                    Mastery(style, parts[1].toInt())
                }
                "relicTier" -> RelicTier(number())
                "clogSlots" -> ClogSlots(number())
                "pvpKill" -> PvpKill
                else -> throw IllegalArgumentException("\"$text\" is not a known trigger")
            }
        }

        /** The collection log's kill-count varps all start with this. */
        const val KC_PREFIX = "clog_kc_"
    }
}

/** One race task, as `race_tasks.json` describes it. */
data class RaceTask(
    val id: String,
    val name: String,
    val tier: RaceTier,
    val category: String,
    val trigger: RaceTrigger,
    val description: String,
) {
    val points: Int
        get() = tier.points
}

/** Every race task, read once from `race_tasks.json` in this package's resources. */
object RaceTasks {
    const val RESOURCE = "race_tasks.json"

    val all: List<RaceTask> by lazy {
        val stream =
            RaceTasks::class.java.getResourceAsStream(RESOURCE)
                ?: error("$RESOURCE is missing from the isle module's resources.")
        parse(stream.bufferedReader().use { it.readText() })
    }

    val byId: Map<String, RaceTask> by lazy { all.associateBy { it.id } }

    /** The kill-count varps (without [RaceTrigger.KC_PREFIX]) that count as boss kills. */
    val bossCounters: Set<String> by lazy {
        all.mapNotNull { it.trigger as? RaceTrigger.KillCount }.flatMap { it.counters }.toSet()
    }

    /** Parses the task file, throwing [IllegalArgumentException] with the reason. */
    fun parse(json: String): List<RaceTask> {
        val root = teamJson.readTree(json)
        val array = root?.get("tasks")
        require(array != null && array.isArray) { "The file needs a top-level \"tasks\" list." }
        val tasks = array.map(::parseTask)
        val repeated = tasks.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(repeated.isEmpty()) { "Task ids used more than once: $repeated" }
        return tasks
    }

    private fun parseTask(node: JsonNode): RaceTask {
        fun text(field: String): String {
            val value = node.get(field)
            require(value != null && value.isTextual && value.asText().isNotBlank()) {
                "Every task needs a \"$field\" ($node)"
            }
            return value.asText()
        }
        val id = text("id")
        val tier = text("tier")
        return RaceTask(
            id = id,
            name = text("name"),
            tier = requireNotNull(RaceTier.of(tier)) { "Task $id has an unknown tier \"$tier\"" },
            category = text("category"),
            trigger =
                try {
                    RaceTrigger.parse(text("trigger"))
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("Task $id: ${e.message}", e)
                },
            description = text("description"),
        )
    }
}
