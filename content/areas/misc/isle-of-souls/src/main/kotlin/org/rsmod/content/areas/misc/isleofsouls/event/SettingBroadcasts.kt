package org.rsmod.content.areas.misc.isleofsouls.event

import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat

/**
 * The server-wide lines sent after a live reload of `event-settings.json` changes something players
 * notice. One line per changed setting, each starting with the blue `Server:` prefix the admin
 * panel's other broadcasts use; past [MAX_LINES] the rest are summed up in one closing line.
 *
 * A key missing from the file reads as its default, so taking a key out shows the value the game
 * falls back to. A change that leaves the value the game uses the same (writing out a default) and
 * keys the panel does not list are not announced; neither are the autosave timings.
 */
object SettingBroadcasts {
    const val MAX_LINES = 5

    private val PREFIX = LeagueChat.blue("Server:")

    /** Settings players never notice. */
    private val SILENT = setOf("autosave.intervalTicks", "autosave.requestDelayTicks")

    private val TASK_TIERS = listOf("easy", "medium", "hard", "elite", "master")

    private val fields = EventSettingsKeys.FIELDS.associateBy { it.path }

    /**
     * The lines to broadcast for [changes], prefix included. Empty when nothing is worth saying.
     */
    fun lines(changes: List<SettingChange>): List<String> {
        val messages = changes.mapNotNull(::message)
        if (messages.size <= MAX_LINES) {
            return messages.map { "$PREFIX $it" }
        }
        val shown = messages.take(MAX_LINES - 1).map { "$PREFIX $it" }
        val rest = messages.size - shown.size
        return shown + "$PREFIX ...and $rest more settings changed."
    }

    /** The text for one change, without the prefix, or `null` if it is not announced. */
    fun message(change: SettingChange): String? {
        if (change.path in SILENT) return null
        val field = fields[change.path] ?: return null
        val old = EventSettingsKeys.parseTree(change.old ?: field.default)
        val new = EventSettingsKeys.parseTree(change.new ?: field.default)
        if (old == new || sameNumber(old, new)) return null
        return text(change.path, old, new)
    }

    private fun text(path: String, old: JsonNode, new: JsonNode): String? =
        when (path) {
            "baseXpRate" ->
                if (new.isNull) {
                    "Base XP rate cleared; everyone keeps their current rate."
                } else {
                    "Base XP rate is now ${times(new)} (was ${if (old.isNull) "unset" else times(old)})."
                }
            "xpMultiplier.base" -> "League XP multiplier is now ${nowWas(old, new, ::times)}."
            "xpMultiplier.byRelicTier" ->
                tiers(old, new, below = "base")?.let { "Relic tier XP multipliers updated: $it." }
            "xpMultiplier.combatBonus" -> "Combat XP bonus is now ${nowWas(old, new, ::times)}."
            "xpMultiplier.combatBonusTier" ->
                "Combat XP bonus now starts at relic tier ${nowWas(old, new, ::whole)}."

            "dropMultiplier.byRelicTier" ->
                tiers(old, new, below = "1x")?.let { "Relic tier drop multipliers updated: $it." }
            "revenantEtherMultiplier" ->
                "Revenant ether drops are now ${nowWas(old, new, ::times)}."
            "zulrahScaleMultiplier" -> "Zulrah scale drops are now ${nowWas(old, new, ::times)}."
            "gauntletShardMultiplier" ->
                "Gauntlet shard rewards are now ${nowWas(old, new, ::times)}."
            "petOdds" -> "Pets are now ${times(new)} as likely (was ${times(old)})."

            "taskPoints" ->
                taskPoints(old, new)?.let { "Task points updated: $it. Team points recalculated." }
            "relicPointThresholds" ->
                listByIndex(old, new, "T")?.let {
                    "Relic thresholds updated: $it. Chosen relics are kept."
                }
            "masteryPointsPerTask" ->
                "Mastery tasks now give ${whole(new)} mastery points (was ${whole(old)})."

            "toa.pathsRequired" ->
                "ToA now needs ${whole(new)} paths before the Wardens (was ${whole(old)}), from the next raid."
            "toa.uniqueMultiplier" -> uniqueChance("ToA", old, new)
            "tob.uniqueMultiplier" -> uniqueChance("ToB", old, new)
            "cox.uniqueMultiplier" -> uniqueChance("CoX", old, new)
            "toa.teamUniquesFromLevel" ->
                if (new.asInt() == 0) {
                    "ToA uniques now go to the whole team at any raid level, from the next raid."
                } else {
                    "ToA uniques go to the whole team from raid level ${nowWas(old, new, ::whole)}, from the next raid."
                }
            "tob.partyCap" ->
                "ToB parties now hold up to ${whole(new)} players (was ${whole(old)})."
            "cox.partyCap" ->
                "CoX parties now hold up to ${whole(new)} players (was ${whole(old)})."
            "tob.teamUniques" -> teamUniques("ToB", new)
            "cox.teamUniques" -> teamUniques("CoX", new)
            "toa.guaranteedUnique" -> guaranteedUnique("ToA", new)
            "tob.guaranteedUnique" -> guaranteedUnique("ToB", new)
            "cox.guaranteedUnique" -> guaranteedUnique("CoX", new)
            "cox.teamUniquesFromPoints" ->
                if (new.asInt() == 0) {
                    "CoX uniques now go to the whole team at any points, from the next raid."
                } else {
                    "CoX uniques go to the whole team from ${whole(new)} points (was ${whole(old)}), from the next raid."
                }

            "fightCaveMode" -> mode("The Fight Caves are", new)
            "infernoMode" -> mode("The Inferno is", new)
            "colosseum.mode" -> mode("The Colosseum is", new)
            "colosseum.shortenedWaves" ->
                "Shortened Colosseum now plays waves ${new.joinToString(", ") { whole(it) }}, from the next run."
            "colosseum.bankChestGlory" -> glory("The Colosseum bank chest", old, new)
            "colosseum.ringGlory" -> glory("The Colosseum ring", old, new)
            "gauntletNodesDeplete" ->
                if (new.asBoolean()) "Gauntlet resource nodes now run out."
                else "Gauntlet resource nodes no longer run out."
            "godWarsCrossingItems" ->
                if (new.asBoolean()) "God Wars crossings now need their items."
                else "God Wars crossings no longer need items."

            "pvp.soulWarsArena" -> pvp("the Soul Wars arena", new)
            "pvp.revenantCaves" -> pvp("the Revenant Caves", new)
            "pvp.wildernessBossLairs" -> pvp("the wilderness boss lairs", new)
            "pvp.escapeCaves" -> pvp("the Escape Caves", new)

            "supplies.enabled" -> "Global supplies are now ${onOff(new)}."
            "supplies.sustainEnabled" ->
                "Sustain supplies (food and potions) are now ${onOff(new)}."
            "supplies.stockpileEnabled" -> "Stockpile supplies are now ${onOff(new)}."
            "supplies.hitpointsPerRoll" ->
                "Supplies now roll every ${number(new)} monster hitpoints (was ${number(old)})."
            "supplies.bossRolls" ->
                "Boss kills now give ${whole(new)} extra supply rolls (was ${whole(old)})."
            "supplies.minCombatLevel" ->
                "Supplies now drop from combat level ${whole(new)}+ (was ${whole(old)}+)."
            "supplies.minDamageShare" ->
                "You now need ${percent(new)} of the damage for a supply roll (was ${percent(old)})."
            "supplies.potionChance" -> "Supply potion chance is now ${nowWas(old, new, ::percent)}."
            "supplies.foodBelow" ->
                "Supplies now give food while you carry fewer than ${whole(new)} (was ${whole(old)})."
            "supplies.potionsBelow" ->
                "Supplies now give restores while you carry fewer than ${whole(new)} (was ${whole(old)})."
            "supplies.hitpointsPerStockpile" ->
                "Stockpile chance is now 1 per ${number(new)} monster hitpoints (was ${number(old)})."
            "supplies.stockpileCount" ->
                "Stockpile drops now give ${whole(new)} of each item (was ${whole(old)})."
            "supplies.wranglerFoodMultiplier" ->
                "Animal Wrangler supply food is now ${nowWas(old, new, ::times)}."
            "supplies.bonusMultiplier" -> "All supply rolls are now ${nowWas(old, new, ::times)}."
            "supplies.crateEvery" ->
                "A supply crate now comes every ${whole(new)} boss kills (was ${whole(old)})."
            "supplies.rationMinutes" ->
                "Nurse Milo's rations now come every ${whole(new)} minutes (was ${whole(old)})."

            "respawnSpeed" ->
                if (new.decimalValue().compareTo(BigDecimal.ONE) == 0) {
                    "Respawns are back to normal speed."
                } else {
                    "Respawns are now ${times(new)} faster (was ${times(old)})."
                }
            "farmingGrowthMultiplier" ->
                "Crops now grow ${times(new)} faster (was ${times(old)}). " +
                    "Growing crops finish their current stage first."
            "race.open" ->
                if (new.asBoolean()) {
                    "Team tasks are open: they can now be completed!"
                } else {
                    "Team tasks are closed: they can no longer be completed."
                }
            "race.points.easy" -> racePoints("easy", old, new)
            "race.points.medium" -> racePoints("medium", old, new)
            "race.points.hard" -> racePoints("hard", old, new)
            "teamBankSimultaneous" ->
                if (new.asBoolean()) "Teammates can now use the team bank at the same time."
                else "Only one teammate can use the team bank at a time now."

            else -> null
        }

    private fun uniqueChance(raid: String, old: JsonNode, new: JsonNode): String =
        "$raid unique chance is now ${nowWas(old, new, ::times)}, from the next raid."

    private fun guaranteedUnique(raid: String, new: JsonNode): String =
        if (new.asBoolean()) "Every $raid raid now gives a unique, from the next raid."
        else "$raid uniques are back to their normal chance, from the next raid."

    private fun teamUniques(raid: String, new: JsonNode): String =
        if (new.asBoolean()) "$raid uniques now go to the whole team, from the next raid."
        else "$raid uniques now go to one player, from the next raid."

    private fun mode(subject: String, new: JsonNode): String {
        val length = if (new.asText() == "shortened") "shortened" else "full length"
        return "$subject now $length, from the next run."
    }

    private fun glory(subject: String, old: JsonNode, new: JsonNode): String =
        if (new.asInt() == 0) "$subject no longer needs Glory."
        else "$subject now needs ${whole(new)} Glory (was ${whole(old)})."

    private fun pvp(area: String, new: JsonNode): String =
        if (new.asBoolean()) "PvP is now ${LeagueChat.red("ON")} in $area."
        else "PvP is now OFF in $area."

    private fun onOff(value: JsonNode): String = if (value.asBoolean()) "ON" else "OFF"

    /**
     * The relic tiers whose multiplier changed, as `T5-T6 14x (was 12x)`. A tier map gives the
     * multiplier from each listed tier on, so tiers below the lowest key read as [below].
     */
    private fun tiers(old: JsonNode, new: JsonNode, below: String): String? {
        fun at(map: JsonNode, tier: Int): String {
            val key = (tier downTo 1).firstOrNull { map.has(it.toString()) } ?: return below
            return times(map.get(key.toString()))
        }
        val parts = mutableListOf<String>()
        var tier = 1
        while (tier <= 8) {
            val was = at(old, tier)
            val now = at(new, tier)
            if (was == now) {
                tier++
                continue
            }
            var end = tier
            while (end < 8 && at(old, end + 1) == was && at(new, end + 1) == now) end++
            val label = if (end == tier) "T$tier" else "T$tier-T$end"
            parts += "$label $now (was $was)"
            tier = end + 1
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    /** The task tiers whose points changed, as `Hard 100 (was 80)`; missing tiers use defaults. */
    private fun taskPoints(old: JsonNode, new: JsonNode): String? {
        fun points(node: JsonNode, tier: String): Int =
            node.get(tier)?.asInt() ?: EventSettings.DEFAULT_TASK_POINTS.getValue(tier)
        return TASK_TIERS.filter { points(old, it) != points(new, it) }
            .joinToString(", ") {
                "${it.replaceFirstChar(Char::uppercaseChar)} ${format(points(new, it))} " +
                    "(was ${format(points(old, it))})"
            }
            .ifEmpty { null }
    }

    /** The positions of two lists that differ, as `T4 1,400 (was 1,200)`, counted from 1. */
    private fun listByIndex(old: JsonNode, new: JsonNode, label: String): String? {
        val size = maxOf(old.size(), new.size())
        return (0 until size)
            .mapNotNull { i ->
                val was = old.get(i)
                val now = new.get(i)
                if (was != null && now != null && sameNumber(was, now)) return@mapNotNull null
                "$label${i + 1} ${now?.let(::whole) ?: "none"} (was ${was?.let(::whole) ?: "none"})"
            }
            .joinToString(", ")
            .ifEmpty { null }
    }

    private fun nowWas(old: JsonNode, new: JsonNode, show: (JsonNode) -> String): String =
        "${show(new)} (was ${show(old)})"

    private fun sameNumber(a: JsonNode, b: JsonNode): Boolean =
        a.isNumber && b.isNumber && a.decimalValue().compareTo(b.decimalValue()) == 0

    private fun number(value: JsonNode): String {
        val decimal = value.decimalValue().stripTrailingZeros()
        return if (decimal.scale() <= 0) format(decimal.toInt()) else decimal.toPlainString()
    }

    private fun whole(value: JsonNode): String = number(value)

    private fun times(value: JsonNode): String = "${number(value)}x"

    private fun percent(value: JsonNode): String =
        value.decimalValue().movePointRight(2).stripTrailingZeros().toPlainString() + "%"

    private fun format(value: Int): String =
        NumberFormat.getIntegerInstance(Locale.US).format(value)

    private fun racePoints(tier: String, old: JsonNode, new: JsonNode): String =
        "${LeagueChat.titleCase(tier)} team tasks are now worth ${nowWas(old, new, ::whole)} " +
            "points. Team totals recalculated."
}
