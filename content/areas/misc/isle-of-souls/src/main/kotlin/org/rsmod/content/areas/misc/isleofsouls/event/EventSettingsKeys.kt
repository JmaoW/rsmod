package org.rsmod.content.areas.misc.isleofsouls.event

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumSettings
import org.rsmod.content.areas.misc.isleofsouls.cox.CoxSettings
import org.rsmod.content.areas.misc.isleofsouls.race.RaceSettings
import org.rsmod.content.areas.misc.isleofsouls.tob.TobSettings

/** When a change to an `event-settings.json` key reaches the game after a live reload. */
enum class SettingTiming(val key: String, val label: String) {
    Live("live", "Live"),
    /** Live, but team points are worked out again from completed tasks. */
    Rescale("rescale", "Live: recalculates points already earned"),
    NewRuns("new-runs", "New runs only"),
    NextRaid("next-raid", "Next party or raid"),
}

/** The kind of value a setting holds, for the admin panel's forms. */
enum class SettingKind(val key: String) {
    Number("number"),
    Whole("whole"),
    Flag("flag"),
    Choice("choice"),
    /** An object of relic tier ("1" to "8") to multiplier. */
    Tiers("tiers"),
    /** A list of whole numbers. */
    WholeList("whole-list"),
    /** The five task tiers' points. */
    TaskPoints("task-points"),
}

/** One setting in `event-settings.json`, described for the admin panel. */
data class SettingField(
    /** Dotted path, like `xpMultiplier.base`. */
    val path: String,
    val label: String,
    val group: String,
    val kind: SettingKind,
    /** The value used when the key is missing, as JSON text. */
    val default: String,
    val help: String,
    val choices: List<String> = emptyList(),
) {
    val timing: SettingTiming
        get() = EventSettingsKeys.timingOf(path)
}

/** One key whose value differs between two versions of the file. */
data class SettingChange(
    val path: String,
    val old: String?,
    val new: String?,
    val timing: SettingTiming,
)

/**
 * Every key `event-settings.json` understands, when a change to each reaches the game, and a diff
 * of two versions of the file. Shared by the server's live reload ([EventSettingsReloader]) and the
 * admin panel, so both describe a change the same way.
 */
object EventSettingsKeys {
    /** The keys that change how many points completed tasks are worth, or what those points buy. */
    val RESCALE_KEYS: Set<String> =
        setOf("taskPoints", "relicPointThresholds", "masteryPointsPerTask")

    private val NEW_RUN_KEYS = setOf("fightCaveMode", "infernoMode")
    private val RAID_KEYS = setOf("toa", "tob", "cox")

    /**
     * The Colosseum's Glory gates are checked when used; its waves are copied when a run starts.
     */
    private val COLOSSEUM_LIVE = setOf("colosseum.bankChestGlory", "colosseum.ringGlory")

    fun timingOf(path: String): SettingTiming {
        val top = path.substringBefore('.')
        return when {
            top in RESCALE_KEYS -> SettingTiming.Rescale
            path.startsWith("race.points.") -> SettingTiming.Rescale
            top in NEW_RUN_KEYS -> SettingTiming.NewRuns
            top in RAID_KEYS -> SettingTiming.NextRaid
            top == "colosseum" && path !in COLOSSEUM_LIVE -> SettingTiming.NewRuns
            else -> SettingTiming.Live
        }
    }

    /** Whether any of [changes] touches a key that changes points already earned. */
    fun rescales(changes: List<SettingChange>): Boolean =
        changes.any { it.timing == SettingTiming.Rescale }

    /** Flattens a settings object into dotted paths. Lists and tier maps stay whole values. */
    fun flatten(root: JsonNode?): Map<String, String> {
        val out = linkedMapOf<String, String>()
        fun walk(prefix: String, node: JsonNode) {
            val wholeValue =
                !node.isObject || prefix in WHOLE_OBJECTS || prefix.endsWith(".byRelicTier")
            if (wholeValue && prefix.isNotEmpty()) {
                out[prefix] = canonical(node)
                return
            }
            for ((name, child) in node.properties()) {
                walk(if (prefix.isEmpty()) name else "$prefix.$name", child)
            }
        }
        if (root != null && root.isObject) {
            walk("", root)
        }
        return out
    }

    /**
     * [node] as JSON text, with numbers written by value, so `10`, `10.0` and `1e1` all read the
     * same (the panel's form writes whole numbers without the `.0` a hand-edited file may have).
     */
    private fun canonical(node: JsonNode): String =
        when {
            node.isNumber -> node.decimalValue().stripTrailingZeros().toPlainString()
            node.isObject ->
                node.properties().joinToString(",", "{", "}") { (key, value) ->
                    mapper.writeValueAsString(key) + ":" + canonical(value)
                }
            node.isArray -> node.joinToString(",", "[", "]") { canonical(it) }
            else -> mapper.writeValueAsString(node)
        }

    /** The keys whose value differs between [old] and [new]; a missing key shows as `null`. */
    fun diff(old: JsonNode?, new: JsonNode?): List<SettingChange> {
        val before = flatten(old)
        val after = flatten(new)
        val paths =
            LinkedHashSet<String>().apply {
                addAll(before.keys)
                addAll(after.keys)
            }
        return paths
            .filter { before[it] != after[it] }
            .map { SettingChange(it, before[it], after[it], timingOf(it)) }
    }

    fun parseTree(text: String): JsonNode = mapper.readTree(text)

    private val WHOLE_OBJECTS = setOf("taskPoints")

    private val mapper = ObjectMapper()

    private const val XP = "XP"
    private const val DROPS = "Drops"
    private const val POINTS = "Points and relics"
    private const val RAIDS = "Raids"
    private const val MINIGAMES = "Minigames"
    private const val PVP = "PvP areas"
    private const val SUPPLIES = "Global supplies"
    private const val WORLD = "World"
    private const val RACE = "Team tasks"

    private fun json(value: Any): String = mapper.writeValueAsString(value)

    private val tierDefaults = { map: Map<Int, Double> -> json(map.mapKeys { it.key.toString() }) }

    /** Every setting, in the order the panel shows them. */
    val FIELDS: List<SettingField> =
        listOf(
            SettingField(
                "baseXpRate",
                "Base XP rate",
                XP,
                SettingKind.Number,
                "null",
                "Set on every character at login (and on everyone online after a reload). " +
                    "Leave empty to keep each character's own rate.",
            ),
            SettingField(
                "xpMultiplier.base",
                "XP multiplier",
                XP,
                SettingKind.Number,
                json(EventSettings.DEFAULT_XP_BASE),
                "The league XP multiplier before any relic tier is reached.",
            ),
            SettingField(
                "xpMultiplier.byRelicTier",
                "XP multiplier by relic tier",
                XP,
                SettingKind.Tiers,
                tierDefaults(EventSettings.DEFAULT_XP_TIERS),
                "The multiplier from each relic tier on (tiers numbered from 1).",
            ),
            SettingField(
                "xpMultiplier.combatBonus",
                "Combat XP bonus",
                XP,
                SettingKind.Number,
                json(EventSettings.DEFAULT_COMBAT_BONUS),
                "Extra multiplier for combat skills once the bonus tier is reached.",
            ),
            SettingField(
                "xpMultiplier.combatBonusTier",
                "Combat bonus from tier",
                XP,
                SettingKind.Whole,
                json(EventSettings.DEFAULT_COMBAT_BONUS_TIER),
                "The relic tier (1 to 8) that turns the combat bonus on.",
            ),
            SettingField(
                "dropMultiplier.byRelicTier",
                "Drop multiplier by relic tier",
                DROPS,
                SettingKind.Tiers,
                tierDefaults(EventSettings.DEFAULT_DROP_TIERS),
                "Drop-rate boost from each relic tier on. Never applies to pets.",
            ),
            SettingField(
                "revenantEtherMultiplier",
                "Revenant ether multiplier",
                DROPS,
                SettingKind.Number,
                json(EventSettings.DEFAULT_ETHER_MULTIPLIER),
                "Revenant ether drops are multiplied by this.",
            ),
            SettingField(
                "zulrahScaleMultiplier",
                "Zulrah scale multiplier",
                DROPS,
                SettingKind.Number,
                json(EventSettings.DEFAULT_SCALE_MULTIPLIER),
                "Zulrah's scale drops are multiplied by this.",
            ),
            SettingField(
                "gauntletShardMultiplier",
                "Gauntlet shard multiplier",
                DROPS,
                SettingKind.Number,
                json(EventSettings.DEFAULT_SHARD_MULTIPLIER),
                "The crystal shards in the Gauntlet's reward chest are multiplied by this.",
            ),
            SettingField(
                "petOdds",
                "Pet odds",
                DROPS,
                SettingKind.Number,
                json(EventSettings.DEFAULT_PET_ODDS),
                "Every pet is this many times as likely (1 = the game's own odds).",
            ),
            SettingField(
                "taskPoints",
                "Points per task tier",
                POINTS,
                SettingKind.TaskPoints,
                json(EventSettings.DEFAULT_TASK_POINTS),
                "Team points are worked out from completed tasks, so changing these changes " +
                    "points already earned. Client screens keep the cache's numbers.",
            ),
            SettingField(
                "relicPointThresholds",
                "Relic tier thresholds",
                POINTS,
                SettingKind.WholeList,
                json(EventSettings.DEFAULT_THRESHOLDS),
                "Points needed for each of the 8 relic tiers. Relics already picked are kept.",
            ),
            SettingField(
                "masteryPointsPerTask",
                "Mastery points per task",
                POINTS,
                SettingKind.Whole,
                json(EventSettings.DEFAULT_MASTERY_POINTS),
                "Combat mastery points each completed mastery task gives.",
            ),
            SettingField(
                "toa.pathsRequired",
                "ToA paths required",
                RAIDS,
                SettingKind.Whole,
                "4",
                "How many paths a Tombs of Amascut raid needs before the Wardens.",
            ),
            SettingField(
                "toa.uniqueMultiplier",
                "ToA unique multiplier",
                RAIDS,
                SettingKind.Number,
                "1.0",
                "Multiplies the chance of a ToA unique.",
            ),
            SettingField(
                "toa.teamUniquesFromLevel",
                "ToA team uniques from level",
                RAIDS,
                SettingKind.Whole,
                "0",
                "Raid level from which a unique goes to the whole team.",
            ),
            SettingField(
                "toa.guaranteedUnique",
                "ToA guaranteed unique",
                RAIDS,
                SettingKind.Flag,
                "true",
                "Whether every completed ToA raid gives a unique.",
            ),
            SettingField(
                "tob.partyCap",
                "ToB party cap",
                RAIDS,
                SettingKind.Whole,
                json(TobSettings.DEFAULT_PARTY_CAP),
                "Most players in a Theatre of Blood party.",
            ),
            SettingField(
                "tob.uniqueMultiplier",
                "ToB unique multiplier",
                RAIDS,
                SettingKind.Number,
                "1.0",
                "Multiplies the chance of a ToB unique.",
            ),
            SettingField(
                "tob.teamUniques",
                "ToB team uniques",
                RAIDS,
                SettingKind.Flag,
                "true",
                "Whether a ToB unique goes to the whole team.",
            ),
            SettingField(
                "tob.guaranteedUnique",
                "ToB guaranteed unique",
                RAIDS,
                SettingKind.Flag,
                "true",
                "Whether every completed ToB raid gives a unique.",
            ),
            SettingField(
                "cox.partyCap",
                "CoX party cap",
                RAIDS,
                SettingKind.Whole,
                json(CoxSettings.DEFAULT_PARTY_CAP),
                "Most players in a Chambers of Xeric party.",
            ),
            SettingField(
                "cox.uniqueMultiplier",
                "CoX unique multiplier",
                RAIDS,
                SettingKind.Number,
                "1.0",
                "Multiplies the chance of a CoX unique.",
            ),
            SettingField(
                "cox.teamUniques",
                "CoX team uniques",
                RAIDS,
                SettingKind.Flag,
                "true",
                "Whether a CoX unique goes to the whole team.",
            ),
            SettingField(
                "cox.teamUniquesFromPoints",
                "CoX team uniques from points",
                RAIDS,
                SettingKind.Whole,
                "0",
                "Raid points from which a unique goes to the whole team.",
            ),
            SettingField(
                "cox.guaranteedUnique",
                "CoX guaranteed unique",
                RAIDS,
                SettingKind.Flag,
                "true",
                "Whether every completed CoX raid gives a unique.",
            ),
            SettingField(
                "fightCaveMode",
                "Fight Cave mode",
                MINIGAMES,
                SettingKind.Choice,
                "\"full\"",
                "Which waves a Fight Cave run plays.",
                listOf("full", "shortened"),
            ),
            SettingField(
                "infernoMode",
                "Inferno mode",
                MINIGAMES,
                SettingKind.Choice,
                "\"full\"",
                "Which waves an Inferno run plays.",
                listOf("full", "shortened"),
            ),
            SettingField(
                "colosseum.mode",
                "Colosseum mode",
                MINIGAMES,
                SettingKind.Choice,
                "\"full\"",
                "Which waves a Fortis Colosseum run plays.",
                listOf("full", "shortened"),
            ),
            SettingField(
                "colosseum.shortenedWaves",
                "Colosseum shortened waves",
                MINIGAMES,
                SettingKind.WholeList,
                json(ColosseumSettings.DEFAULT_SHORTENED),
                "The waves a shortened run plays (1 to 12).",
            ),
            SettingField(
                "colosseum.bankChestGlory",
                "Colosseum bank chest Glory",
                MINIGAMES,
                SettingKind.Whole,
                "0",
                "Glory needed to use the lobby bank chest.",
            ),
            SettingField(
                "colosseum.ringGlory",
                "Colosseum ring Glory",
                MINIGAMES,
                SettingKind.Whole,
                "0",
                "Glory needed for the ring.",
            ),
            SettingField(
                "gauntletNodesDeplete",
                "Gauntlet nodes deplete",
                MINIGAMES,
                SettingKind.Flag,
                "false",
                "Whether Gauntlet resource nodes run out.",
            ),
            SettingField(
                "godWarsCrossingItems",
                "God Wars crossings need items",
                MINIGAMES,
                SettingKind.Flag,
                "false",
                "Whether the God Wars crossings ask for the items the Wiki lists.",
            ),
            SettingField(
                "pvp.soulWarsArena",
                "Soul Wars arena",
                PVP,
                SettingKind.Flag,
                "false",
                "Players may fight each other in the Soul Wars arena.",
            ),
            SettingField(
                "pvp.revenantCaves",
                "Revenant caves",
                PVP,
                SettingKind.Flag,
                "false",
                "Players may fight each other in the Revenant Caves.",
            ),
            SettingField(
                "pvp.wildernessBossLairs",
                "Wilderness boss lairs",
                PVP,
                SettingKind.Flag,
                "false",
                "Players may fight each other in the wilderness boss lairs.",
            ),
            SettingField(
                "pvp.escapeCaves",
                "Escape Caves",
                PVP,
                SettingKind.Flag,
                "false",
                "Players may fight each other in the Escape Caves.",
            ),
            supply(
                "enabled",
                "Enabled",
                SettingKind.Flag,
                "true",
                "Turns the global supplies table on.",
            ),
            supply(
                "sustainEnabled",
                "Tier A (sustain) enabled",
                SettingKind.Flag,
                "false",
                "The unnoted food and potions under the player. Boss extras and the crate stay on.",
            ),
            supply(
                "stockpileEnabled",
                "Tier B (stockpile) enabled",
                SettingKind.Flag,
                "true",
                "The rare noted stockpile: raw fish or a potion kit, 50/50.",
            ),
            supply(
                "hitpointsPerRoll",
                "Hitpoints per roll",
                SettingKind.Number,
                "150.0",
                "Monster hitpoints per supplies roll.",
            ),
            supply(
                "bossRolls",
                "Boss rolls",
                SettingKind.Whole,
                "2",
                "Extra rolls for a boss kill.",
            ),
            supply(
                "minCombatLevel",
                "Lowest combat level",
                SettingKind.Whole,
                "50",
                "Monsters below this combat level give no supplies.",
            ),
            supply(
                "minDamageShare",
                "Lowest damage share",
                SettingKind.Number,
                "0.1",
                "Share of the damage a player must deal to get a roll.",
            ),
            supply(
                "potionChance",
                "Potion chance",
                SettingKind.Number,
                "0.25",
                "Chance a roll gives a potion.",
            ),
            supply(
                "foodBelow",
                "Food only below",
                SettingKind.Whole,
                "3",
                "Supplies give food only while the player carries fewer than this many.",
            ),
            supply(
                "potionsBelow",
                "Potions only below",
                SettingKind.Whole,
                "2",
                "Supplies give a prayer potion or super restore only below this many carried.",
            ),
            supply(
                "hitpointsPerStockpile",
                "Hitpoints per stockpile",
                SettingKind.Number,
                "25000.0",
                "Stockpile chance is the monster's hitpoints divided by this.",
            ),
            supply(
                "stockpileCount",
                "Stockpile count",
                SettingKind.Whole,
                "50",
                "How many of each item a stockpile drop gives.",
            ),
            supply(
                "wranglerFoodMultiplier",
                "Animal Wrangler food multiplier",
                SettingKind.Number,
                "1.5",
                "Food multiplier with the Animal Wrangler relic.",
            ),
            supply(
                "bonusMultiplier",
                "Bonus multiplier",
                SettingKind.Number,
                "1.0",
                "Multiplies every supplies roll.",
            ),
            supply(
                "crateEvery",
                "Crate every N kills",
                SettingKind.Whole,
                "10",
                "A supply crate every this many boss kills.",
            ),
            supply(
                "rationMinutes",
                "Ration wait (minutes)",
                SettingKind.Whole,
                "60",
                "Minutes between Nurse Milo's rations.",
            ),
            SettingField(
                "respawnSpeed",
                "Respawn speed",
                WORLD,
                SettingKind.Number,
                "1.0",
                "How many times faster npcs, rocks, trees, stalls and spawns come back (1 = off).",
            ),
            SettingField(
                "farmingGrowthMultiplier",
                "Farming growth multiplier",
                WORLD,
                SettingKind.Number,
                json(EventSettings.DEFAULT_FARMING_MULTIPLIER),
                "Crops grow this many times faster. Stages already scheduled keep their time.",
            ),
            SettingField(
                "autosave.intervalTicks",
                "Autosave interval (ticks)",
                WORLD,
                SettingKind.Whole,
                json(EventSettings.DEFAULT_AUTOSAVE_INTERVAL),
                "Each player is saved at least this often (100 ticks = 1 minute).",
            ),
            SettingField(
                "autosave.requestDelayTicks",
                "Autosave request delay (ticks)",
                WORLD,
                SettingKind.Whole,
                json(EventSettings.DEFAULT_AUTOSAVE_REQUEST_DELAY),
                "How soon a save asked for by an event (a drop, a task) happens.",
            ),
            SettingField(
                "teamBankSimultaneous",
                "Teammates bank at the same time",
                WORLD,
                SettingKind.Flag,
                "true",
                "Off: one teammate in the team bank at a time (\"is using this bank\"). " +
                    "Players already in keep their screen open.",
            ),
            SettingField(
                "race.open",
                "Team tasks open",
                RACE,
                SettingKind.Flag,
                "false",
                "On: team tasks can be completed. Turn on when the event starts; nothing done " +
                    "before counts.",
            ),
            racePoints("easy", "Easy", RaceSettings.DEFAULT_EASY),
            racePoints("medium", "Medium", RaceSettings.DEFAULT_MEDIUM),
            racePoints("hard", "Hard", RaceSettings.DEFAULT_HARD),
        )

    private fun racePoints(key: String, label: String, default: Int) =
        SettingField(
            "race.points.$key",
            "$label team task points",
            RACE,
            SettingKind.Whole,
            json(default),
            "Team points for each $key team task. Team totals are worked out from completions, so " +
                "changing this changes points already earned.",
        )

    private fun supply(
        key: String,
        label: String,
        kind: SettingKind,
        default: String,
        help: String,
    ) = SettingField("supplies.$key", label, SUPPLIES, kind, default, help)
}
