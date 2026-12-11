package org.rsmod.content.areas.misc.isleofsouls.race

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.mastery.MasteryStyle

class RaceTasksTest {
    @Test
    fun `the task file parses with every tier and unique ids`() {
        val tasks = RaceTasks.all

        assertEquals(111, tasks.size)
        assertEquals(tasks.size, tasks.map { it.id }.toSet().size)
        assertEquals(44, tasks.count { it.tier == RaceTier.Easy })
        assertEquals(39, tasks.count { it.tier == RaceTier.Medium })
        assertEquals(28, tasks.count { it.tier == RaceTier.Hard })
    }

    @Test
    fun `left-out tasks stay out`() {
        // O04 (dragon impling) cannot be done on the isle; O06 (anti-venom+) cannot be made.
        assertFalse("O04" in RaceTasks.byId)
        assertFalse("O06" in RaceTasks.byId)
    }

    @Test
    fun `every kind of trigger parses`() {
        assertEquals(RaceTrigger.Level("attack", 99), RaceTrigger.parse("level:attack:99"))
        assertEquals(RaceTrigger.Combat(126), RaceTrigger.parse("combat:126"))
        assertEquals(RaceTrigger.Total(2000), RaceTrigger.parse("total:2000"))
        assertEquals(RaceTrigger.Maxed, RaceTrigger.parse("maxed"))
        assertEquals(RaceTrigger.TeamSame99, RaceTrigger.parse("teamSame99"))
        assertEquals(RaceTrigger.Team126, RaceTrigger.parse("team126"))
        assertEquals(
            RaceTrigger.KillCount(setOf("zulrah_kills", "vorkath_kills")),
            RaceTrigger.parse("kc:clog_kc_zulrah_kills,vorkath_kills"),
        )
        assertEquals(RaceTrigger.KillTotal(100), RaceTrigger.parse("kcTotal:100"))
        assertEquals(RaceTrigger.Echo("cerberus"), RaceTrigger.parse("echo:cerberus"))
        assertEquals(RaceTrigger.Item(listOf("A", "B c")), RaceTrigger.parse("item:A| B c "))
        assertEquals(RaceTrigger.Equip(listOf("X"), all = false), RaceTrigger.parse("equip:X"))
        assertEquals(
            RaceTrigger.Equip(listOf("X", "Y"), all = true),
            RaceTrigger.parse("equipAll:X|Y"),
        )
        assertEquals(RaceTrigger.Pet, RaceTrigger.parse("pet"))
        assertEquals(RaceTrigger.EchoUnique, RaceTrigger.parse("echoUnique"))
        assertEquals(RaceTrigger.Clue("master"), RaceTrigger.parse("clue:master"))
        assertEquals(RaceTrigger.SlayerMaster("duradel"), RaceTrigger.parse("slayerMaster:duradel"))
        assertEquals(RaceTrigger.SlayerTasks(25), RaceTrigger.parse("slayerTasks:25"))
        assertEquals(RaceTrigger.Superior, RaceTrigger.parse("superior"))
        assertEquals(
            RaceTrigger.Mastery(MasteryStyle.Ranged, 6),
            RaceTrigger.parse("mastery:Ranged:6"),
        )
        assertEquals(RaceTrigger.RelicTier(3), RaceTrigger.parse("relicTier:3"))
        assertEquals(RaceTrigger.ClogSlots(100), RaceTrigger.parse("clogSlots:100"))
        assertEquals(RaceTrigger.PvpKill, RaceTrigger.parse("pvpKill"))
    }

    @Test
    fun `bad triggers are refused`() {
        for (text in
            listOf(
                "nope",
                "level:attack",
                "combat:0",
                "combat:x",
                "item:",
                "echo:a,b",
                "mastery:6",
                "mastery:prayer:6",
            )) {
            assertThrows(IllegalArgumentException::class.java) { RaceTrigger.parse(text) }
        }
    }

    @Test
    fun `items match by name start in any case`() {
        val trigger = RaceTrigger.parse("item:3rd age|Blood shard") as RaceTrigger.Item

        assertTrue(trigger.matches("3rd age platebody"))
        assertTrue(trigger.matches("blood shard"))
        assertFalse(trigger.matches("Robe of 3rd age"))
    }

    @Test
    fun `every relic tier but the first has a task, and each combat style a mastery task`() {
        val relicTiers = RaceTasks.all.mapNotNull { (it.trigger as? RaceTrigger.RelicTier)?.tier }
        val styles = RaceTasks.all.mapNotNull { (it.trigger as? RaceTrigger.Mastery)?.style }

        assertEquals((2..8).toList(), relicTiers.sorted())
        assertEquals(MasteryStyle.entries.toSet(), styles.toSet())
    }

    @Test
    fun `the boss counters cover the kill-count tasks`() {
        assertTrue("barrows_chests_opened" in RaceTasks.bossCounters)
        assertTrue("tzkal_zuk_kills" in RaceTasks.bossCounters)
        assertFalse(RaceTasks.bossCounters.any { it.startsWith(RaceTrigger.KC_PREFIX) })
    }

    @Test
    fun `a repeated id or unknown tier is refused`() {
        val task =
            """{"id":"A1","name":"n","tier":"easy","category":"c","trigger":"pet","description":"d"}"""
        assertThrows(IllegalArgumentException::class.java) {
            RaceTasks.parse("""{"tasks":[$task,$task]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RaceTasks.parse("""{"tasks":[${task.replace("easy", "elite")}]}""")
        }
    }
}
