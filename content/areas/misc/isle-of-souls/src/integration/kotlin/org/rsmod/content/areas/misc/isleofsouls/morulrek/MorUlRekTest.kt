package org.rsmod.content.areas.misc.isleofsouls.morulrek

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.shops.ShopScript
import org.rsmod.api.shops.Shops
import org.rsmod.api.shops.config.ShopComponents
import org.rsmod.api.shops.operation.ShopOperationMap
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.cave_objs
import org.rsmod.content.areas.misc.isleofsouls.inferno.Inferno
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoArena
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoScript
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoUnlock
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoWaves
import org.rsmod.content.areas.misc.isleofsouls.inferno.inferno_locs
import org.rsmod.content.areas.misc.isleofsouls.inferno.inferno_objs
import org.rsmod.content.areas.misc.isleofsouls.inferno.inferno_varbits
import org.rsmod.content.areas.misc.isleofsouls.inferno.inferno_vars
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid

class MorUlRekTest {
    private object MorUlRekModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Inferno::class.java).`in`(Scopes.SINGLETON)
            bind(ShopOperationMap::class.java).`in`(Scopes.SINGLETON)
            bind(Shops::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val city: MorUlRekScript,
        val unlock: InfernoUnlock,
        val inferno: Inferno,
        val infernoScript: InfernoScript,
    )

    private fun GameTestState.runCityTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            MorUlRekModule,
            MorUlRekScript::class,
            InfernoScript::class,
            ShopScript::class,
        ) { deps ->
            deps.inferno.waveLoader = { InfernoWaves.parse(TEST_WAVES, "test waves") }
            body(deps)
        }

    /**
     * Clicks through whatever dialogue [player] has open: "continue" on every chat box, and the
     * next of [choices] on every option menu.
     */
    private fun GameTestScope.talkThrough(player: Player, vararg choices: Int) {
        var next = 0
        repeat(DIALOGUE_TICKS) {
            advance(ticks = 1)
            when {
                player.ui.containsModal(interfaces.chatmenu) -> {
                    check(next < choices.size) { "an option menu with no choice left to pick" }
                    player.resumePauseButton(components.chatmenu_pbutton, choices[next++])
                }
                player.ui.containsModal(interfaces.chat_left) ->
                    player.resumePauseButton(components.chat_left_pbutton)
                player.ui.containsModal(interfaces.chat_right) ->
                    player.resumePauseButton(components.chat_right_pbutton)
            }
        }
        assertEquals(choices.size, next, "not every choice was offered")
    }

    // The hot vent doors -------------------------------------------------------------------------

    private fun GameTestScope.placeDoor(door: HotVentDoor) {
        allocZoneCollision(door.coords)
        allocZoneCollision(door.outside)
        allocZoneCollision(door.inside)
        placeMapLoc(door.coords, morulrek_locs.hot_vent_door, angle = LocAngle.West)
    }

    private fun GameTestScope.useDoor(door: HotVentDoor) {
        val loc = checkNotNull(findLoc(door.coords, morulrek_locs.hot_vent_door))
        player.opLoc1(BoundLocInfo(loc, locTypes[morulrek_locs.hot_vent_door]))
        advance(ticks = 5)
    }

    private val southDoor = HotVentDoor.all.first()

    @Test
    fun GameTestState.`every door has an outside and an inside tile on opposite sides`() =
        runCityTest {
            assertEquals(5, HotVentDoor.all.size)
            for (door in HotVentDoor.all) {
                assertEquals(1, door.coords.chebyshevDistance(door.outside), "$door")
                assertEquals(1, door.coords.chebyshevDistance(door.inside), "$door")
                assertEquals(2, door.outside.chebyshevDistance(door.inside), "$door")
                assertEquals(door, HotVentDoor.at(door.coords))
            }
        }

    @Test
    fun GameTestState.`without a fire cape the door stays shut`() = runCityTest {
        placeDoor(southDoor)
        player.placeAt(southDoor.outside)
        useDoor(southDoor)
        assertEquals(southDoor.outside, player.coords)
    }

    @Test
    fun GameTestState.`a fire cape in the pack lets the player through and is kept`() =
        runCityTest {
            placeDoor(southDoor)
            player.placeAt(southDoor.outside)
            player.inv[0] = InvObj(cave_objs.fire_cape, 1)
            useDoor(southDoor)
            assertEquals(southDoor.inside, player.coords)
            assertEquals(1, player.inv.count(cave_objs.fire_cape))
        }

    @Test
    fun GameTestState.`a worn fire cape lets the player through`() = runCityTest {
        placeDoor(southDoor)
        player.placeAt(southDoor.outside)
        player.worn[Wearpos.Back.slot] = InvObj(cave_objs.fire_cape, 1)
        useDoor(southDoor)
        assertEquals(southDoor.inside, player.coords)
    }

    @Test
    fun GameTestState.`having given up a cape is enough to pass`() = runCityTest { deps ->
        player.inv[0] = InvObj(cave_objs.fire_cape, 1)
        assertTrue(deps.unlock.sacrifice(player))
        placeDoor(southDoor)
        player.placeAt(southDoor.outside)
        useDoor(southDoor)
        assertEquals(southDoor.inside, player.coords)
    }

    @Test
    fun GameTestState.`the way out is always open`() = runCityTest {
        val east = HotVentDoor.all.last()
        placeDoor(east)
        player.placeAt(east.inside)
        useDoor(east)
        assertEquals(east.outside, player.coords)
    }

    @Test
    fun GameTestState.`an infernal cape alone does not open the doors`() = runCityTest {
        placeDoor(southDoor)
        player.placeAt(southDoor.outside)
        player.inv[0] = InvObj(inferno_objs.infernal_cape, 1)
        useDoor(southDoor)
        assertEquals(southDoor.outside, player.coords)
    }

    // TzHaar-Ket-Keh -----------------------------------------------------------------------------

    private fun GameTestScope.spawnKetKeh(): Npc {
        val at = CoordGrid(2494, 5113, 0)
        allocZoneCollision(at)
        player.placeAt(at.translateZ(1))
        return spawnNpc(at, npcTypes[morulrek_npcs.ket_keh])
    }

    @Test
    fun GameTestState.`Ket-Keh takes a fire cape and opens the Inferno for good`() =
        runCityTest { deps ->
            val ketKeh = spawnKetKeh()
            player.inv[0] = InvObj(cave_objs.fire_cape, 1)
            player.opNpc1(ketKeh)
            talkThrough(player, 1)

            assertTrue(deps.unlock.isUnlocked(player))
            assertEquals(0, player.inv.count(cave_objs.fire_cape))
            assertEquals(InfernoUnlock.PIT_OPEN, player.vars[inferno_varbits.sacrificed_firecape])
        }

    @Test
    fun GameTestState.`saying no to Ket-Keh keeps the cape`() = runCityTest { deps ->
        val ketKeh = spawnKetKeh()
        player.inv[0] = InvObj(cave_objs.fire_cape, 1)
        player.opNpc1(ketKeh)
        talkThrough(player, 2)

        assertFalse(deps.unlock.isUnlocked(player))
        assertEquals(1, player.inv.count(cave_objs.fire_cape))
        assertEquals(0, player.vars[inferno_varbits.sacrificed_firecape])
    }

    @Test
    fun GameTestState.`without a cape Ket-Keh asks for nothing`() = runCityTest { deps ->
        val ketKeh = spawnKetKeh()
        player.opNpc1(ketKeh)
        talkThrough(player)
        assertFalse(deps.unlock.isUnlocked(player))
    }

    @Test
    fun GameTestState.`exchange takes an infernal cape for a pet roll`() = runCityTest { deps ->
        // "Exchange" only shows (and so only works) once the player has killed Zuk.
        VarPlayerIntMapSetter.set(player, inferno_vars.zuk_kills, 1)
        deps.unlock.syncClient(player)
        val ketKeh = spawnKetKeh()
        player.inv[0] = InvObj(inferno_objs.infernal_cape, 2)
        player.opNpc3(ketKeh)
        talkThrough(player, 1)
        assertEquals(1, player.inv.count(inferno_objs.infernal_cape))
    }

    @Test
    fun GameTestState.`exchange without an infernal cape takes nothing`() = runCityTest { deps ->
        VarPlayerIntMapSetter.set(player, inferno_vars.zuk_kills, 1)
        deps.unlock.syncClient(player)
        val ketKeh = spawnKetKeh()
        player.inv[0] = InvObj(cave_objs.fire_cape, 1)
        player.opNpc3(ketKeh)
        talkThrough(player)
        assertEquals(1, player.inv.count(cave_objs.fire_cape))
    }

    @Test
    fun GameTestState.`the client vars follow the saved ones at login`() = runCityTest { deps ->
        VarPlayerIntMapSetter.set(player, inferno_vars.unlocked, 1)
        VarPlayerIntMapSetter.set(player, inferno_vars.zuk_kills, 3)
        deps.unlock.syncClient(player)
        assertEquals(InfernoUnlock.PIT_OPEN, player.vars[inferno_varbits.sacrificed_firecape])
        assertEquals(3, player.vars[inferno_vars.total_zuk_kills])
    }

    // The Inferno pit ----------------------------------------------------------------------------

    private fun GameTestScope.placePit() =
        placeMapLoc(InfernoArena.pit, inferno_locs.pit).also {
            for (dx in 0 until 6) {
                for (dz in -6 until 6) {
                    allocZoneCollision(InfernoArena.pit.translate(dx, dz))
                }
            }
        }

    @Test
    fun GameTestState.`the pit shows Jump-in only after the sacrifice`() = runCityTest { deps ->
        val pit = locTypes[inferno_locs.pit]
        assertEquals(6, pit.width)
        assertEquals(6, pit.length)
        assertEquals("Jump-in", locTypes[inferno_locs.entrance].op[0])
        assertNull(pit.op[0])

        player.inv[0] = InvObj(cave_objs.fire_cape, 1)
        deps.unlock.sacrifice(player)
        assertTrue(player.vars[inferno_varbits.sacrificed_firecape] >= InfernoUnlock.PIT_OPEN)
    }

    @Test
    fun GameTestState.`jumping in from the end of the corridor starts a run`() =
        runCityTest { deps ->
            val pit = placePit()
            player.inv[0] = InvObj(cave_objs.fire_cape, 1)
            deps.unlock.sacrifice(player)
            player.placeAt(InfernoArena.exit)
            player.opLoc1(pit)
            advance(ticks = 5)
            val run = deps.inferno.runOf(player)
            assertNotNull(run, "no run started from ${player.coords}")
            assertTrue(checkNotNull(run).instance.contains(player.coords))
        }

    @Test
    fun GameTestState.`the pit does nothing before the sacrifice`() = runCityTest { deps ->
        val pit = placePit()
        player.placeAt(InfernoArena.exit)
        player.opLoc1(pit)
        advance(ticks = 5)
        assertNull(deps.inferno.runOf(player))
    }

    @Test
    fun GameTestState.`a Zuk win counts a kill and gives Ket-Keh his exchange option`() =
        runCityTest { deps ->
            assertEquals(0, deps.unlock.zukKills(player))
            VarPlayerIntMapSetter.set(player, inferno_vars.zuk_kills, 1)
            deps.unlock.syncClient(player)
            assertEquals(1, player.vars[inferno_vars.total_zuk_kills])
            assertEquals("Exchange", npcTypes[morulrek_npcs.ket_keh_exchange].op[2])
            assertNull(npcTypes[morulrek_npcs.ket_keh_talk].op[2])
        }

    // Shops and banks ----------------------------------------------------------------------------

    private fun GameTestScope.openShopOf(type: NpcType) = run {
        val at = CoordGrid(2490, 5070, 0)
        allocZoneCollision(at)
        val npc = spawnNpc(at, npcTypes[type])
        player.placeAt(at.translateZ(1))
        player.opNpc3(npc)
        advance(ticks = 3)
        checkNotNull(player.openedShop) { "no shop opened" }
    }

    @Test
    fun GameTestState.`Hur-Zal sells obsidian for Tokkul at 150 percent`() = runCityTest { deps ->
        deps.city.registerCurrency()
        val shop = openShopOf(morulrek_npcs.hur_zal)
        assertEquals(MorUlRekCurrencies.tokkul.id, shop.currency.id)

        val ring = morulrek_objs.toktz_xil_ul
        val price = objTypes[ring].cost * 3 / 2
        val slot = shop.inv.indexOfFirst { it?.id == ring.id }
        assertNotEquals(-1, slot, "Toktz-xil-ul is stocked")

        player.inv[0] = InvObj(cave_objs.tokkul, price)
        player.ifButton(
            ShopComponents.shop_inv,
            comsub = slot + 1,
            obj = ring.id,
            op = IfButtonOp.Op2,
        )
        advance(ticks = 1)
        assertEquals(1, player.inv.count(ring))
        assertEquals(0, player.inv.count(cave_objs.tokkul))
    }

    @Test
    fun GameTestState.`Hur-Rin stocks ore and gems`() = runCityTest { deps ->
        deps.city.registerCurrency()
        val shop = openShopOf(morulrek_npcs.hur_rin)
        assertEquals(MorUlRekCurrencies.tokkul.id, shop.currency.id)
        for (obj in listOf(morulrek_objs.runite_ore, morulrek_objs.uncut_onyx)) {
            assertNotEquals(-1, shop.inv.indexOfFirst { it?.id == obj.id }, "$obj")
        }
    }

    @Test
    fun GameTestState.`the TzHaar bankers are bankers`() = runCityTest {
        for (banker in listOf(morulrek_npcs.banker_west, morulrek_npcs.banker_east)) {
            assertTrue(npcTypes[banker].isContentType(content.banker), "$banker")
        }
    }

    private companion object {
        const val DIALOGUE_TICKS = 25

        val TEST_WAVES =
            """
            [[wave]]
            number = 1
            monsters = ["bat"]

            [[wave]]
            number = 2
            monsters = ["zuk"]
            boss = true
            """
                .trimIndent()
    }
}
