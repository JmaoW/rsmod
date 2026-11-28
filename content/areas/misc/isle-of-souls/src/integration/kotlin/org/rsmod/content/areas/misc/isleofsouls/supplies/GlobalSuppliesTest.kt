package org.rsmod.content.areas.misc.isleofsouls.supplies

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.BaseInvs
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varps
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicItem
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicVarBits
import org.rsmod.content.areas.misc.isleofsouls.supplies.SupplyObjs as o
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.skills.cooking.scripts.Cooking
import org.rsmod.game.entity.Npc
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.npc.UnpackedNpcType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid

/**
 * The global supplies table, its boss bonuses and crate, and Nurse Milo. The names, the store and
 * Nurse Milo's look need `packCache` (the new varps and the npc and inv edits).
 */
class GlobalSuppliesTest {
    private object TeamsModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            // The server's CoreModule makes it a singleton; the test injector does not install it,
            // so without this the script and the game cycle would each have their own list.
            bind(WorldQueueList::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(val supplies: GlobalSupplies, val nurse: NurseMilo, val invTypes: InvTypeList)

    /** Every roll lands as low as it can: every chance hits, every pick takes the first entry. */
    private object Low : GameRandom {
        override fun of(maxExclusive: Int): Int = 0

        override fun of(minInclusive: Int, maxInclusive: Int): Int = minInclusive

        override fun randomDouble(): Double = 0.0
    }

    /** Every roll lands as high as it can: no chance hits, every pick takes the last entry. */
    private object High : GameRandom {
        override fun of(maxExclusive: Int): Int = maxExclusive - 1

        override fun of(minInclusive: Int, maxInclusive: Int): Int = maxInclusive

        override fun randomDouble(): Double = 0.999
    }

    private val settings = SupplySettings()

    private val vorkath = GlobalSupplyTables.boss("Vorkath")

    private fun GameTestScope.roll(
        random: GameRandom,
        target: SupplyTarget,
        recipient: SupplyRecipient = SupplyRecipient(cookingLevel = 99, herbloreLevel = 99),
        settings: SupplySettings = this@GlobalSuppliesTest.settings,
    ): Map<Int, Int> =
        GlobalSupplyRoller(random, objTypes).roll(target, recipient, settings).associate {
            it.obj.id to it.count
        }

    private fun GameTestScope.noted(obj: ObjType): Int = objTypes.cert(objTypes[obj]).id

    private fun GameTestState.runSuppliesTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(Deps::class, TeamsModule, GlobalSupplies::class, NurseMilo::class) {
            val before = EventSettings.current
            try {
                EventSettings.current = EventSettings()
                // Ground items for a player need the id real logins give them.
                player.observerUUID = player.uuid
                body(this, it)
            } finally {
                EventSettings.current = before
            }
        }

    private fun GameTestScope.typeNamed(name: String): UnpackedNpcType =
        npcTypes.values.filter { it.name == name && it.hitpoints > 0 }.maxBy { it.hitpoints }

    private fun GameTestScope.groundAt(coords: CoordGrid): Map<Int, Int> =
        objRepo
            .findAll(coords)
            .groupBy { it.type }
            .mapValues { (_, list) -> list.sumOf { it.count } }

    // The roller ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`monsters below combat level 50 give nothing`() = runSuppliesTest {
        assertTrue(
            roll(Low, SupplyTarget(hitpoints = 400, combatLevel = 49, boss = null)).isEmpty()
        )
    }

    @Test
    fun GameTestState.`an ordinary kill rolls the sustain layer once and the stockpile`() =
        runSuppliesTest {
            val drops = roll(Low, SupplyTarget(hitpoints = 150, combatLevel = 124, boss = null))
            // Sustain: one roll of 1 monkfish (low pick) and a prayer potion (the 25% hit).
            assertEquals(1, drops[o.monkfish.id])
            assertEquals(1, drops[o.prayer_potion.id])
            // Stockpile: 150 / 125 = 1.2 -> 2 noted raw monkfish; 150 / 500 -> 1 prayer kit.
            assertEquals(2, drops[noted(o.raw_monkfish)])
            assertEquals(1, drops[noted(o.grimy_ranarr)])
            assertEquals(1, drops[noted(o.snape_grass)])
            assertEquals(5, drops.size, "nothing else: $drops")
        }

    @Test
    fun GameTestState.`a weak monster usually rolls nothing`() = runSuppliesTest {
        // 60 hitpoints: a 40% roll, which the high random misses.
        assertTrue(
            roll(High, SupplyTarget(hitpoints = 60, combatLevel = 70, boss = null)).isEmpty()
        )
        // The low random hits it: lobster tier for combat 50-99.
        val drops = roll(Low, SupplyTarget(hitpoints = 60, combatLevel = 70, boss = null))
        assertEquals(1, drops[o.lobster.id])
        assertEquals(1, drops[noted(o.raw_lobster)])
    }

    @Test
    fun GameTestState.`a boss rolls the sustain layer at most twice and adds its bonuses`() =
        runSuppliesTest {
            val target = SupplyTarget(hitpoints = 750, combatLevel = 732, boss = vorkath)
            val low = roll(Low, target)
            assertEquals(2, low[o.shark.id], "two rolls of one shark")
            assertEquals(2, low[o.prayer_potion.id])
            assertEquals(6, low[noted(o.raw_shark)], "750 / 125 raw fish")
            assertEquals(2, low[noted(o.grimy_ranarr)], "1.5 kits, the half hit")
            assertEquals(1, low[o.extended_super_antifire.id])
            assertEquals(1, low[o.anti_venom.id])

            val high = roll(High, target)
            assertEquals(6, high[o.karambwan.id], "two rolls of three (last pick)")
            assertNull(high[o.prayer_potion.id])
            assertNull(high[o.super_restore.id])
            assertEquals(6, high[noted(o.raw_manta_ray)])
            assertEquals(1, high[noted(o.grimy_toadflax)], "1.5 kits, the half missed: a brew")
            assertEquals(1, high[noted(o.crushed_nest)])
            assertNull(high[o.extended_super_antifire.id])
        }

    @Test
    fun GameTestState.`fish and kits step down to what the player can cook and make`() =
        runSuppliesTest {
            val target = SupplyTarget(hitpoints = 750, combatLevel = 732, boss = vorkath)
            val low = roll(Low, target, SupplyRecipient(cookingLevel = 50, herbloreLevel = 99))
            assertNull(low[noted(o.raw_shark)])
            assertEquals(6, low[noted(o.raw_swordfish)], "shark (80) steps to swordfish (45)")

            val high = roll(High, target, SupplyRecipient(cookingLevel = 99, herbloreLevel = 40))
            assertNull(high[noted(o.grimy_toadflax)])
            assertEquals(1, high[noted(o.grimy_ranarr)], "brew (81) steps to prayer (38)")

            val none = roll(High, target, SupplyRecipient(cookingLevel = 1, herbloreLevel = 2))
            assertEquals(6, none[noted(o.raw_shrimps)], "shrimps at Cooking 1")
            assertTrue(
                GlobalSupplyTables.kits.none { none.containsKey(noted(it.grimy)) },
                "no kit below Herblore 3",
            )
        }

    @Test
    fun GameTestState
        .`animal wrangler gets more fish, cooked, and forager gets unfinished potions`() =
        runSuppliesTest {
            val target = SupplyTarget(hitpoints = 750, combatLevel = 732, boss = vorkath)
            val relics =
                SupplyRecipient(
                    cookingLevel = 1,
                    herbloreLevel = 99,
                    wrangler = true,
                    forager = true,
                )
            val drops = roll(Low, target, relics)
            val cooked = Cooking.recipe(o.raw_shark)!!.cooked
            assertEquals(9, drops[noted(cooked)], "6 x 1.5, cooked whatever the level")
            assertNull(drops[noted(o.raw_shark)])
            assertEquals(2, drops[noted(o.ranarr_unf)])
            assertNull(drops[noted(o.grimy_ranarr)])
            assertEquals(2, drops[noted(o.snape_grass)], "the secondaries still come")
        }

    @Test
    fun GameTestState.`the bonus multiplier scales the bonus chances`() = runSuppliesTest {
        val target = SupplyTarget(hitpoints = 750, combatLevel = 732, boss = vorkath)
        val off = roll(Low, target, settings = SupplySettings(bonusMultiplier = 0.0))
        assertNull(off[o.extended_super_antifire.id])
    }

    // The bosses ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`every boss of the table is an npc of the cache`() = runSuppliesTest {
        val names = npcTypes.values.map { it.name.lowercase() }.toSet()
        for (boss in GlobalSupplyTables.bosses) {
            for (name in boss.names - "dagannoth kings") {
                assertTrue(name in names, "no npc is called \"$name\"")
            }
        }
        assertNotNull(GlobalSupplyTables.boss("Cerberus (Echo)"), "an Echo is its boss")
        assertNull(GlobalSupplyTables.boss("Abyssal demon"))
    }

    // The script ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`every player with a tenth of the damage gets a roll under them`() =
        runSuppliesTest { deps ->
            val at = CoordGrid(0, 50, 50, 10, 10)
            player.placeAt(at)
            val helper = registerPlayer(at.translateX(3)).apply { observerUUID = uuid }
            val tagger = registerPlayer(at.translateX(6)).apply { observerUUID = uuid }
            val demon = spawnNpc(at.translateZ(2), typeNamed("Abyssal demon"))
            demon.heroPoints(player, 100)
            demon.heroPoints(helper, 40)
            demon.heroPoints(tagger, 14)

            // Only the top damager is sent the kill's own loot.
            deps.supplies.onRolled(demon, player, listOf(DropResult(objs.bones, 1)))
            assertTrue(groundAt(player.coords).isNotEmpty(), "the hero's roll lands at once")
            advance(ticks = 2)
            assertTrue(groundAt(helper.coords).isNotEmpty(), "the helper's roll lands next tick")
            assertTrue(groundAt(tagger.coords).isEmpty(), "14 of 150 is under a tenth")
        }

    @Test
    fun GameTestState.`a player is rolled for once however many loot rolls they get`() =
        runSuppliesTest { deps ->
            val at = CoordGrid(0, 50, 50, 10, 10)
            player.placeAt(at)
            val demon = spawnNpc(at.translateZ(2), typeNamed("Abyssal demon"))
            demon.heroPoints(player, 150)
            deps.supplies.onRolled(demon, player, emptyList())
            val first = groundAt(player.coords)
            deps.supplies.onRolled(demon, player, emptyList())
            advance(ticks = 2)
            assertEquals(first, groundAt(player.coords))
        }

    @Test
    fun GameTestState.`the event published after a kill hands out the supplies`() =
        runSuppliesTest {
            val at = CoordGrid(0, 50, 50, 10, 10)
            player.placeAt(at)
            val demon = spawnNpc(at.translateZ(2), typeNamed("Abyssal demon"))
            demon.heroPoints(player, 150)
            eventBus.publish(NpcDropEvents.Rolled(demon, player, emptyList()))
            assertTrue(groundAt(player.coords).isNotEmpty())
        }

    @Test
    fun GameTestState.`turning the table off stops it`() = runSuppliesTest { deps ->
        EventSettings.current = EventSettings.parse("""{ "supplies": { "enabled": false } }""")
        val at = CoordGrid(0, 50, 50, 10, 10)
        player.placeAt(at)
        val demon = spawnNpc(at.translateZ(2), typeNamed("Abyssal demon"))
        demon.heroPoints(player, 150)
        deps.supplies.onRolled(demon, player, emptyList())
        advance(ticks = 2)
        assertTrue(groundAt(player.coords).isEmpty())
    }

    @Test
    fun GameTestState.`the tenth boss kill brings a supply crate`() = runSuppliesTest { deps ->
        val at = CoordGrid(0, 50, 50, 10, 10)
        player.placeAt(at)
        VarPlayerIntMapSetter.set(player, supply_varps.boss_kills, 8)
        // A stand-in with no damage record (as Hespori's loot is rolled) goes to the hero.
        val first = Npc(typeNamed("Vorkath"), at)
        deps.supplies.onRolled(first, player, emptyList())
        assertEquals(9, player.vars[supply_varps.boss_kills])
        assertNull(groundAt(player.coords)[noted(o.shark)])

        deps.supplies.onRolled(Npc(typeNamed("Vorkath"), at), player, emptyList())
        assertEquals(10, player.vars[supply_varps.boss_kills])
        assertEquals(20, groundAt(player.coords)[noted(o.shark)])
        assertEquals(4, groundAt(player.coords)[noted(o.prayer_potion)])
        assertEquals(2, groundAt(player.coords)[noted(o.super_restore)])
    }

    @Test
    fun GameTestState.`relic holders get their boosts from the script`() = runSuppliesTest { deps ->
        val at = CoordGrid(0, 50, 50, 10, 10)
        player.placeAt(at)
        player.setBaseLevel(stats.cooking, 1)
        player.setCurrentLevel(stats.cooking, 1)
        val wrangler = RelicItem.AnimalWrangler
        VarPlayerIntMapSetter.set(player, RelicVarBits.selection[wrangler.tier], wrangler.option)
        // Vorkath always rolls the stockpile (750 hitpoints), so his fish always come.
        deps.supplies.onRolled(Npc(typeNamed("Vorkath"), at), player, emptyList())
        val ground = groundAt(player.coords)
        assertFalse(GlobalSupplyTables.fish.any { ground.containsKey(noted(it.raw)) }, "$ground")
        assertTrue(
            listOf(o.raw_shark, o.raw_anglerfish, o.raw_manta_ray).any {
                ground.containsKey(noted(Cooking.recipe(it)!!.cooked))
            },
            "cooked fish despite Cooking 1: $ground",
        )
    }

    // Nurse Milo ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`nurse milo gives a ration once an hour of playtime has passed`() =
        runSuppliesTest { deps ->
            player.clearInv()
            VarPlayerIntMapSetter.set(player, varps.playtime, 5_999)
            assertFalse(deps.nurse.collect(player), "one tick short")
            assertEquals(0, player.count(o.shark))

            VarPlayerIntMapSetter.set(player, varps.playtime, 6_000)
            assertTrue(deps.nurse.collect(player))
            assertEquals(20, player.count(o.shark))
            assertEquals(4, player.count(o.prayer_potion))
            assertEquals(2, player.count(o.super_restore))
            assertEquals(6_000, player.vars[supply_varps.ration_at])

            VarPlayerIntMapSetter.set(player, varps.playtime, 20_000)
            player.clearInv()
            player.fillInv()
            assertFalse(deps.nurse.collect(player), "no room even for the notes")
            player.inv[0] = null
            player.inv[1] = null
            player.inv[2] = null
            assertTrue(deps.nurse.collect(player), "noted when it does not fit")
            assertEquals(20, player.count(objTypes.cert(objTypes[o.shark])))
            // A ration not collected for hours is still only one.
            assertTrue(deps.nurse.ticksLeft(player) > 0)
        }

    @Test
    fun GameTestState.`nurse milo is a renamed pale a'abla with a collect option`() =
        runSuppliesTest {
            val type = npcTypes[supply_npcs.nurse_milo]
            assertEquals("Nurse Milo", type.name)
            assertEquals("Collect", type.op[2])
            val skin = type.recolS.indexOf(NurseMiloLook.SKIN.toShort())
            assertTrue(skin >= 0, "the skin colour is recoloured")
            assertEquals(NurseMiloLook.PALE_SKIN, type.recolD[skin].toInt() and 0xFFFF)
        }

    @Test
    fun GameTestState.`the general store sells vials of water`() = runSuppliesTest { deps ->
        val stock =
            deps.invTypes[BaseInvs.generalshop1].stock?.filterNotNull()?.map { it.obj }
                ?: emptyList()
        assertTrue(objs.vial_water.id in stock, "$stock")
    }

    // Settings -----------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the supplies settings are read and checked`() = runSuppliesTest {
        val read =
            EventSettings.parse(
                """{ "supplies": { "bossRolls": 3, "potionChance": 0.5, "crateEvery": 0,
                     "rationMinutes": 30, "typo": 1 } }"""
            )
        assertEquals(3, read.supplies.bossRolls)
        assertEquals(0.5, read.supplies.potionChance)
        assertEquals(0, read.supplies.crateEvery)
        assertEquals(30, read.supplies.rationMinutes)
        assertEquals(150.0, read.supplies.hitpointsPerRoll)
        assertEquals(listOf("supplies.typo"), read.unknownKeys)
        assertThrows(IllegalArgumentException::class.java) {
            EventSettings.parse("""{ "supplies": { "potionChance": 2 } }""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EventSettings.parse("""{ "supplies": { "bossRolls": 0 } }""")
        }
    }
}
