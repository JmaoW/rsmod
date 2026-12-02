package org.rsmod.content.areas.misc.isleofsouls.event

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat

class SettingBroadcastsTest {
    private fun messages(old: String, new: String): List<String> =
        EventSettingsKeys.diff(EventSettingsKeys.parseTree(old), EventSettingsKeys.parseTree(new))
            .mapNotNull(SettingBroadcasts::message)

    private fun message(old: String, new: String): String = messages(old, new).single()

    @Test
    fun `every panel setting but the autosave timings has a message`() {
        val silent = setOf("autosave.intervalTicks", "autosave.requestDelayTicks")
        for (field in EventSettingsKeys.FIELDS) {
            val sample = sampleChange(field)
            val text = SettingBroadcasts.message(sample)
            if (field.path in silent) {
                assertNull(text, field.path)
            } else {
                assertNotNull(text, field.path)
            }
        }
    }

    /** A change away from [field]'s default, whatever kind of value it holds. */
    private fun sampleChange(field: SettingField): SettingChange {
        val new =
            when (field.kind) {
                SettingKind.Number -> "3.5"
                SettingKind.Whole -> "7"
                SettingKind.Flag -> if (field.default == "true") "false" else "true"
                SettingKind.Choice ->
                    if (field.default == "\"full\"") "\"shortened\"" else "\"full\""
                SettingKind.Tiers -> """{"1":99}"""
                SettingKind.WholeList -> "[1,2,3,4,5,6,7,8]"
                SettingKind.TaskPoints -> """{"hard":1}"""
            }
        return SettingChange(field.path, null, new, field.timing)
    }

    @Test
    fun `multipliers show now and was`() {
        assertEquals(
            "League XP multiplier is now 5x (was 4x).",
            message("""{"xpMultiplier":{"base":4}}""", """{"xpMultiplier":{"base":5.0}}"""),
        )
        assertEquals(
            "Pets are now 5x as likely (was 3x).",
            message("""{"petOdds":3}""", """{"petOdds":5}"""),
        )
    }

    @Test
    fun `a removed key reports the default it falls back to`() {
        assertEquals(
            "Revenant ether drops are now 10x (was 5x).",
            message("""{"revenantEtherMultiplier":5}""", "{}"),
        )
    }

    @Test
    fun `writing out the default is not announced`() {
        assertEquals(emptyList<String>(), messages("{}", """{"respawnSpeed":1}"""))
        assertEquals(emptyList<String>(), messages("{}", """{"pvp":{"escapeCaves":false}}"""))
    }

    @Test
    fun `relic tier maps list only the tiers whose multiplier changed`() {
        assertEquals(
            "Relic tier XP multipliers updated: T5-T6 14x (was 12x).",
            message(
                """{"xpMultiplier":{"byRelicTier":{"2":8,"5":12,"7":16}}}""",
                """{"xpMultiplier":{"byRelicTier":{"2":8,"5":14,"7":16}}}""",
            ),
        )
        assertEquals(
            "Relic tier drop multipliers updated: T1 2x (was 1x).",
            message(
                """{"dropMultiplier":{"byRelicTier":{"2":5}}}""",
                """{"dropMultiplier":{"byRelicTier":{"1":2,"2":5}}}""",
            ),
        )
    }

    @Test
    fun `task points and thresholds list what changed`() {
        assertEquals(
            "Task points updated: Hard 100 (was 80). Team points recalculated.",
            message("{}", """{"taskPoints":{"hard":100}}"""),
        )
        assertEquals(
            "Relic thresholds updated: T4 2,600 (was 2,500). Chosen relics are kept.",
            message(
                """{"relicPointThresholds":[0,750,1500,2500,5000,8000,16000,25000]}""",
                """{"relicPointThresholds":[0,750,1500,2600,5000,8000,16000,25000]}""",
            ),
        )
    }

    @Test
    fun `flags, modes and percentages read naturally`() {
        assertEquals(
            "PvP is now ${LeagueChat.red("ON")} in the Revenant Caves.",
            message("{}", """{"pvp":{"revenantCaves":true}}"""),
        )
        assertEquals(
            "The Inferno is now shortened, from the next run.",
            message("{}", """{"infernoMode":"shortened"}"""),
        )
        assertEquals(
            "You now need 5% of the damage for a supply roll (was 10%).",
            message("{}", """{"supplies":{"minDamageShare":0.05}}"""),
        )
        assertEquals(
            "Respawns are back to normal speed.",
            message("""{"respawnSpeed":3}""", """{"respawnSpeed":1}"""),
        )
        assertEquals(
            "Base XP rate cleared; everyone keeps their current rate.",
            message("""{"baseXpRate":5}""", "{}"),
        )
    }

    @Test
    fun `lines carry the prefix and past five the rest are summed up`() {
        val prefix = LeagueChat.blue("Server:")
        val old = "{}"
        val new =
            """{"petOdds":2,"respawnSpeed":2,"revenantEtherMultiplier":2,
               "zulrahScaleMultiplier":2,"gauntletShardMultiplier":2,"farmingGrowthMultiplier":2,
               "autosave":{"intervalTicks":5}}"""
        val changes =
            EventSettingsKeys.diff(
                EventSettingsKeys.parseTree(old),
                EventSettingsKeys.parseTree(new),
            )

        val lines = SettingBroadcasts.lines(changes)

        assertEquals(5, lines.size)
        assertTrue(lines.all { it.startsWith("$prefix ") })
        assertEquals("$prefix ...and 2 more settings changed.", lines.last())
    }

    @Test
    fun `keys the panel does not list are not announced`() {
        assertEquals(emptyList<String>(), messages("{}", """{"somethingNew":3}"""))
    }
}
