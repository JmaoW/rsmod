package org.rsmod.content.areas.misc.isleofsouls.event

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.areas.misc.isleofsouls.dungeons.GodWarsSettings
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveSettings
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoSettings

class EventSettingsKeysTest {
    private val mapper = ObjectMapper()

    private fun tree(json: String) = EventSettingsKeys.parseTree(json)

    @Test
    fun `every field's default is a value the server's parsers accept, under a known key`() {
        val root = mapper.createObjectNode()
        for (field in EventSettingsKeys.FIELDS) {
            if (field.default == "null") continue
            val parts = field.path.split('.')
            var node: ObjectNode = root
            for (part in parts.dropLast(1)) {
                node = (node.get(part) as? ObjectNode) ?: node.putObject(part)
            }
            node.set<ObjectNode>(parts.last(), mapper.readTree(field.default))
        }
        val text = mapper.writeValueAsString(root)

        val settings = EventSettings.parse(text)
        FightCaveSettings.parse(text)
        InfernoSettings.parse(text)
        RespawnSettings.parse(text)
        GodWarsSettings.parse(text)

        assertEquals(emptyList<String>(), settings.unknownKeys)
    }

    @Test
    fun `field paths are unique`() {
        val paths = EventSettingsKeys.FIELDS.map { it.path }
        assertEquals(paths.size, paths.toSet().size)
    }

    @Test
    fun `the God Wars key is no longer reported as unknown`() {
        val settings = EventSettings.parse("""{ "godWarsCrossingItems": true }""")
        assertEquals(emptyList<String>(), settings.unknownKeys)
    }

    @Test
    fun `timings follow what each setting needs`() {
        assertEquals(SettingTiming.Live, EventSettingsKeys.timingOf("xpMultiplier.base"))
        assertEquals(SettingTiming.Live, EventSettingsKeys.timingOf("pvp.revenantCaves"))
        assertEquals(SettingTiming.Rescale, EventSettingsKeys.timingOf("taskPoints"))
        assertEquals(SettingTiming.Rescale, EventSettingsKeys.timingOf("relicPointThresholds"))
        assertEquals(SettingTiming.Rescale, EventSettingsKeys.timingOf("masteryPointsPerTask"))
        assertEquals(SettingTiming.NewRuns, EventSettingsKeys.timingOf("fightCaveMode"))
        assertEquals(SettingTiming.NewRuns, EventSettingsKeys.timingOf("colosseum.mode"))
        assertEquals(SettingTiming.Live, EventSettingsKeys.timingOf("colosseum.ringGlory"))
        assertEquals(SettingTiming.NextRaid, EventSettingsKeys.timingOf("tob.partyCap"))
    }

    @Test
    fun `the diff lists changed, added and removed keys only`() {
        val old =
            tree(
                """{ "petOdds": 1, "pvp": { "soulWarsArena": true, "escapeCaves": false },
                     "xpMultiplier": { "byRelicTier": { "2": 8 } }, "taskPoints": { "easy": 10 } }"""
            )
        val new =
            tree(
                """{ "petOdds": 2, "pvp": { "soulWarsArena": true },
                     "xpMultiplier": { "byRelicTier": { "2": 9 } }, "taskPoints": { "easy": 10 },
                     "respawnSpeed": 3 }"""
            )

        val changes = EventSettingsKeys.diff(old, new).associateBy { it.path }

        assertEquals(
            setOf("petOdds", "pvp.escapeCaves", "xpMultiplier.byRelicTier", "respawnSpeed"),
            changes.keys,
        )
        assertEquals("1", changes.getValue("petOdds").old)
        assertEquals("2", changes.getValue("petOdds").new)
        assertEquals(null, changes.getValue("pvp.escapeCaves").new)
        assertEquals(null, changes.getValue("respawnSpeed").old)
        assertEquals("""{"2":9}""", changes.getValue("xpMultiplier.byRelicTier").new)
        assertFalse(EventSettingsKeys.rescales(changes.values.toList()))
    }

    @Test
    fun `a task points change is flagged as rescaling`() {
        val changes =
            EventSettingsKeys.diff(
                tree("""{"taskPoints":{"easy":10}}"""),
                tree("""{"taskPoints":{"easy":20}}"""),
            )
        assertEquals(listOf("taskPoints"), changes.map { it.path })
        assertTrue(EventSettingsKeys.rescales(changes))
    }

    @Test
    fun `numbers compare by value, so 10 and 10 point 0 are not a change`() {
        val old =
            tree(
                """{ "respawnSpeed": 10.0, "xpMultiplier": { "byRelicTier": { "2": 8.0 } }, "list": [1.0] }"""
            )
        val new =
            tree(
                """{ "respawnSpeed": 10, "xpMultiplier": { "byRelicTier": { "2": 8 } }, "list": [1] }"""
            )
        assertEquals(emptyList<SettingChange>(), EventSettingsKeys.diff(old, new))
    }

    @Test
    fun `no baseline means every key counts as new`() {
        val changes = EventSettingsKeys.diff(null, tree("""{ "petOdds": 2 }"""))
        assertEquals(1, changes.size)
        assertEquals(null, changes.single().old)
    }
}
