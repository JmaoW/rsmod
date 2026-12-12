package org.rsmod.content.areas.misc.isleofsouls.relics

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.invs
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.player.stat.WorkStations
import org.rsmod.api.player.stat.basePrayerLvl
import org.rsmod.api.player.stat.prayerLvl
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.content.areas.misc.isleofsouls.construction.HouseAgentsScript
import org.rsmod.content.areas.misc.isleofsouls.construction.poh_npcs
import org.rsmod.content.areas.misc.isleofsouls.construction.poh_objs
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.skills.cooking.scripts.Cooking
import org.rsmod.content.skills.crafting.configs.CraftingRecipes
import org.rsmod.content.skills.crafting.configs.CraftingStation
import org.rsmod.content.skills.crafting.scripts.Crafting
import org.rsmod.content.skills.crafting.scripts.Stations
import org.rsmod.content.skills.prayer.scripts.Altars
import org.rsmod.content.skills.smithing.scripts.Smelting
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap

@Execution(ExecutionMode.SAME_THREAD)
class LeaguePocketWorkshopTest {
    private object WorkshopModule : AbstractModule() {
        override fun configure() {
            bind(WorldQueueList::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val workshop: PocketWorkshop,
        val teams: LeagueTeams,
        val collision: CollisionFlagMap,
        val locRepo: LocRepository,
        val invTypes: InvTypeList,
    )

    private lateinit var invTypeList: InvTypeList

    @AfterEach
    fun removeRule() {
        WorkStations.rule = null
    }

    /** Somewhere on the isle with open ground all round (7 by 7). */
    private val spot = CoordGrid(2170, 2910, 0)

    private fun GameTestState.runWorkshopTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            WorkshopModule,
            LeaguePocketWorkshop::class,
            HeldOpScript::class,
            Smelting::class,
            Cooking::class,
            Stations::class,
            Crafting::class,
            Altars::class,
            HouseAgentsScript::class,
        ) { deps ->
            invTypeList = deps.invTypes
            player.username = "alice"
            player.clearInv()
            bankOf(player).fillNulls()
            player.teleport(spot)
            choose(player, chosen = true)
            advance(1)
            try {
                body(deps)
            } finally {
                deps.workshop.remove(player, effect = false)
            }
        }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.bankOf(player: Player): Inventory =
        player.invMap.getOrPut(invTypeList[invs.bank])

    private fun GameTestScope.bankCount(internal: String): Int = bankOf(player).count(obj(internal))

    private fun GameTestScope.choose(player: Player, chosen: Boolean) {
        val relic = RelicItem.PocketWorkshop
        VarPlayerIntMapSetter.set(
            player,
            RelicVarBits.selection[relic.tier],
            if (chosen) relic.option else 0,
        )
    }

    /** Clicks option [op] (1 or 2) of the item in inventory slot 0; messages are this tick's. */
    private fun GameTestScope.option(op: Int) {
        val obj = objTypes[player.inv[0]!!]
        val button = if (op == 1) IfButtonOp.Op2 else IfButtonOp.Op3
        eventBus.publish(IfOverlayButton(player, components.inv_items, 0, obj, button))
    }

    private fun GameTestScope.bound(station: PlacedStation): BoundLocInfo {
        val loc = checkNotNull(station.loc)
        return BoundLocInfo(loc, checkNotNull(locTypes[loc.id]))
    }

    /** Waits for the make-x menu, then clicks its [index]th item with [quantity]. */
    private fun GameTestScope.makeX(index: Int, quantity: Int) {
        advanceUntil({ player.ui.containsModal(interfaces.skillmulti) }, timeoutTicks = 10)
        player.resumePauseButton(components.skillmulti_buttons[index], quantity)
    }

    /** Messages are captured per tick, so this looks for [text] after each one. */
    private fun GameTestScope.advanceUntilMessage(text: String, timeoutTicks: Int = 10) {
        repeat(timeoutTicks) {
            advance()
            if (runCatching { assertMessageSent(text) }.isSuccess) {
                return
            }
        }
        assertMessageSent(text)
    }

    private fun GameTestScope.place(deps: Deps, kind: WorkshopStation): PlacedStation =
        checkNotNull(deps.workshop.place(player, kind)) { "No room for the $kind." }

    private fun GameTestScope.flags(deps: Deps, tile: CoordGrid): Int =
        deps.collision[tile.x, tile.z, tile.level]

    @Test
    fun GameTestState.`set up picks a station from the menu and Last-station repeats it`() =
        runWorkshopTest { deps ->
            player.inv[0] = InvObj(isle_objs.pocket_workshop)
            option(1)
            advance(1)
            player.resumePauseButton(components.menu_list, WorkshopStation.Anvil.ordinal)
            advanceUntilMessage("You set up your ${LeagueChat.blue("anvil")}.")
            val first = checkNotNull(deps.workshop.stationOf(player))
            assertEquals(WorkshopStation.Anvil, first.kind)
            assertEquals(1, first.tile.chebyshevDistance(player.coords))
            assertNotNull(deps.locRepo.findExact(first.tile, PocketWorkshopLocs.anvil))

            option(2)
            val second = checkNotNull(deps.workshop.stationOf(player))
            assertTrue(second !== first, "set up again")
            assertEquals(WorkshopStation.Anvil, second.kind)
            val near = (-2..2).flatMap { dx -> (-2..2).map { dz -> spot.translate(dx, dz) } }
            val anvils = near.count { deps.locRepo.findExact(it, PocketWorkshopLocs.anvil) != null }
            assertEquals(1, anvils, "only one station at a time")
        }

    @Test
    fun GameTestState.`the item does nothing without the relic`() = runWorkshopTest { deps ->
        choose(player, chosen = false)
        player.inv[0] = InvObj(isle_objs.pocket_workshop)
        option(2)
        assertNull(deps.workshop.stationOf(player))
        assertMessageSent("Only someone with the Pocket Workshop relic can use this.")
    }

    @Test
    fun GameTestState.`stations never change the collision of their tiles`() =
        runWorkshopTest { deps ->
            for (kind in listOf(WorkshopStation.Furnace, WorkshopStation.Altar)) {
                val tiles = (-2..2).flatMap { dx -> (-2..2).map { dz -> spot.translate(dx, dz) } }
                val before = tiles.associateWith { flags(deps, it) }
                val station = place(deps, kind)
                assertEquals(before, tiles.associateWith { flags(deps, it) }, "$kind standing")
                deps.workshop.remove(player)
                assertEquals(before, tiles.associateWith { flags(deps, it) }, "$kind removed")
                assertNull(deps.locRepo.findExact(station.tile, checkNotNull(kind.loc)))
            }
        }

    @Test
    fun GameTestState.`a loc replacing a station leaves the tile's collision as it was`() =
        runWorkshopTest { deps ->
            val station = place(deps, WorkshopStation.Anvil)
            val before = flags(deps, station.tile)
            // A real (blocking) loc in the station's slot, then gone again.
            val solid =
                deps.locRepo.add(
                    station.tile,
                    locTypes[PocketWorkshopLocs.furnace],
                    Int.MAX_VALUE,
                    LocAngle.West,
                    LocShape.CentrepieceStraight,
                )
            assertTrue(flags(deps, station.tile) != before, "the real furnace blocks")
            deps.locRepo.del(solid, Int.MAX_VALUE)
            assertEquals(before, flags(deps, station.tile))
            deps.workshop.remove(player)
            assertEquals(before, flags(deps, station.tile))
        }

    @Test
    fun GameTestState.`only the owner and their teammate may use a station`() =
        runWorkshopTest { deps ->
            // The test's player is an outsider, carol; bob owns the station, alice is his teammate.
            player.username = "carol"
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            val alice = registerPlayer(player = Player().apply { username = "alice" })
            bob.teleport(spot.translateX(3))
            alice.teleport(spot.translateX(-3))
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            choose(bob, chosen = true)
            advance(1)
            val station = checkNotNull(deps.workshop.place(bob, WorkshopStation.Furnace))
            try {
                assertNull(WorkStations.refusal(bob, station.tile))
                assertNull(WorkStations.refusal(alice, station.tile))
                assertEquals(PocketWorkshop.REFUSAL, WorkStations.refusal(player, station.tile))
                assertTrue(WorkStations.bankLinked(alice, station.tile))
                assertTrue(!WorkStations.bankLinked(player, station.tile))

                player.opLoc2(bound(station))
                advance(1)
                assertMessageSent(PocketWorkshop.REFUSAL)
                assertTrue(!player.ui.containsModal(interfaces.skillmulti), "no smelting menu")
            } finally {
                deps.workshop.remove(bob, effect = false)
            }
        }

    @Test
    fun GameTestState.`workshop stations work at double speed`() = runWorkshopTest { deps ->
        val station = place(deps, WorkshopStation.Furnace)
        // Smelting waits 3 ticks plus one (4), smithing 4 plus one (5), a queued craft 3 ticks.
        assertEquals(1, WorkStations.delay(player, station.tile, 3))
        assertEquals(2, WorkStations.delay(player, station.tile, 4))
        assertEquals(2, WorkStations.ticks(player, station.tile, 3))
        val elsewhere = spot.translate(6, 6)
        assertEquals(3, WorkStations.delay(player, elsewhere, 3))
        assertEquals(3, WorkStations.ticks(player, elsewhere, 3))
    }

    @Test
    fun GameTestState.`a furnace smelts the bank's ore into bars in the bank`() =
        runWorkshopTest { deps ->
            player.stats[stats.smithing] = 1
            bankOf(player)[0] = InvObj(obj("copper_ore"), 30)
            bankOf(player)[1] = InvObj(obj("tin_ore"), 30)
            val station = place(deps, WorkshopStation.Furnace)
            player.opLoc2(bound(station))
            makeX(index = 0, quantity = 28)
            advanceUntil({ bankCount("bronze_bar") == 30 }, timeoutTicks = 200)
            assertEquals(0, bankCount("copper_ore"))
            assertEquals(0, bankCount("tin_ore"))
            assertEquals(0, player.count(obj("bronze_bar")))
        }

    @Test
    fun GameTestState.`a range cooks the bank's raw food into the bank`() =
        runWorkshopTest { deps ->
            player.stats[stats.cooking] = 99
            bankOf(player)[0] = InvObj(obj("raw_shrimp"), 40)
            val station = place(deps, WorkshopStation.Range)
            player.opLoc1(bound(station))
            advanceUntil(
                { bankCount("raw_shrimp") == 0 && player.count(obj("raw_shrimp")) == 0 },
                timeoutTicks = 200,
            )
            advance(2)
            assertEquals(40, bankCount("shrimp") + bankCount("burnt_shrimp"))
        }

    @Test
    fun GameTestState.`a spinning wheel spins the bank's flax into the bank`() =
        runWorkshopTest { deps ->
            player.stats[stats.crafting] = 99
            bankOf(player)[0] = InvObj(obj("flax"), 30)
            val station = place(deps, WorkshopStation.SpinningWheel)
            val recipes = CraftingRecipes.at(CraftingStation.SpinningWheel)
            val index = recipes.indexOfFirst { it.product.id == obj("bow_string").id }
            player.opLoc2(bound(station))
            makeX(index, quantity = 28)
            advanceUntil({ bankCount("bow_string") == 30 }, timeoutTicks = 200)
            assertEquals(0, bankCount("flax"))
        }

    @Test
    fun GameTestState.`the altar recharges prayer`() = runWorkshopTest { deps ->
        player.stats[stats.prayer] = 70
        player.statSub(stats.prayer, constant = 50, percent = 0)
        val station = place(deps, WorkshopStation.Altar)
        player.opLoc1(bound(station))
        advanceUntil({ player.prayerLvl == player.basePrayerLvl }, timeoutTicks = 10)
    }

    @Test
    fun GameTestState.`the sawmill turns the bank's logs into planks in the bank`() =
        runWorkshopTest { deps ->
            bankOf(player)[0] = InvObj(obj("logs"), 10)
            bankOf(player)[1] = InvObj(objs.coins, 100_000)
            val station = place(deps, WorkshopStation.Sawmill)
            val npc = checkNotNull(station.npc)
            val ops = npcTypes[poh_npcs.sawmill_operator].op
            val op =
                ops.indexOfFirst {
                    it.equals("Buy-plank", ignoreCase = true) || it.equals("Trade", true)
                } + 1
            if (op == 3) player.opNpc3(npc) else player.opNpc4(npc)
            makeX(index = 0, quantity = 10)
            val plank = objTypes[poh_objs.plank]
            advanceUntil({ bankOf(player).count(plank) == 10 }, timeoutTicks = 20)
            assertEquals(0, bankCount("logs"))
            assertTrue(bankOf(player).count(objTypes[objs.coins]) < 100_000, "fees paid")
        }

    @Test
    fun GameTestState.`a station packs away when its owner walks off`() = runWorkshopTest { deps ->
        val station = place(deps, WorkshopStation.Range)
        player.teleport(spot.translateX(PocketWorkshop.MAX_DISTANCE + 2))
        advanceUntilMessage("Your range packs itself away.")
        assertNull(deps.workshop.stationOf(player))
        assertNull(deps.locRepo.findExact(station.tile, PocketWorkshopLocs.range))
    }

    @Test
    fun GameTestState.`a station packs away after five minutes unused`() = runWorkshopTest { deps ->
        val station = place(deps, WorkshopStation.Anvil)
        station.lastUsed -= PocketWorkshop.IDLE_TICKS
        advanceUntilMessage("Your anvil packs itself away.")
        assertNull(deps.workshop.stationOf(player))
    }
}
