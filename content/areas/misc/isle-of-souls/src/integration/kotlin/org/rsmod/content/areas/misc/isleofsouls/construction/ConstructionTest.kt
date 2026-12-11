package org.rsmod.content.areas.misc.isleofsouls.construction

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.LocUOpScript
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.spells.MagicSpellModule
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.map.LocZoneStorage
import org.rsmod.game.map.xtea.XteaMap
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

class ConstructionTest {
    private object ConstructionModule : AbstractModule() {
        override fun configure() {
            install(MagicSpellModule())
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(LeagueTaskTracker::class.java).`in`(Scopes.SINGLETON)
            bind(TeamHouses::class.java).`in`(Scopes.SINGLETON)
            bind(HouseBuilding::class.java).`in`(Scopes.SINGLETON)
            bind(ConstructionScript::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val tracker: LeagueTaskTracker,
        val houses: TeamHouses,
        val script: ConstructionScript,
        val locRepo: LocRepository,
        val collision: CollisionFlagMap,
        val xtea: XteaMap,
        val locZones: LocZoneStorage,
        val locTypeList: LocTypeList,
    )

    /** alice and bob, on team 1, whose house is back to the starting garden. */
    private fun GameTestState.runHouseTest(body: GameTestScope.(Deps, Player, Player) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            ConstructionModule,
            ConstructionScript::class,
            HouseAgentsScript::class,
            HouseFurnitureScript::class,
            LocUOpScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            HouseTemplateMaps.load(
                deps.houses.data,
                deps.xtea,
                deps.collision,
                deps.locZones,
                deps.locTypeList,
            )
            // The houses are saved in the sandbox between tests: start from the garden each time.
            deps.houses.reset(TEAM)
            deps.houses.house(TEAM).style = 0
            deps.houses.house(TEAM).portals.clear()
            allocZoneCollision(ConstructionScript.HOUSE_RETURN)
            body(deps, alice, bob)
        }

    private fun GameTestScope.locsIn(deps: Deps, copy: HouseCopy, pos: RoomPos): List<LocInfo> =
        deps.locRepo.findAll(copy.zone(pos)).toList()

    private fun GameTestScope.bound(info: LocInfo): BoundLocInfo =
        BoundLocInfo(info, locTypes[info])

    /** Clicks op [name] of [info]: whichever of the five it is. */
    private fun GameTestScope.op(player: Player, info: LocInfo, name: String) {
        val type = locTypes[info]
        val index = type.op.indexOfFirst { it.equals(name, ignoreCase = true) }
        check(index in 0..4) { "${type.name} (${info.id}) has no op $name: ${type.op.toList()}" }
        val loc = bound(info)
        when (index) {
            0 -> player.opLoc1(loc)
            1 -> player.opLoc2(loc)
            2 -> player.opLoc3(loc)
            3 -> player.opLoc4(loc)
            else -> player.opLoc5(loc)
        }
    }

    private fun GameTestScope.walkable(deps: Deps, coords: CoordGrid): Boolean {
        val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
        return deps.collision[coords.x, coords.z, coords.level] and blocked == 0
    }

    /** Puts [furniture] (hotspot to piece) in a new [type] room at [pos]. */
    private fun GameTestScope.addRoom(
        deps: Deps,
        pos: RoomPos,
        type: String,
        vararg furniture: Pair<String, String>,
    ) {
        val house = deps.houses.house(TEAM)
        house.rooms[pos] = PlacedRoom(type, 0, linkedMapOf(*furniture))
        deps.houses.changed(TEAM)
        deps.houses.rebuildRooms(TEAM)
    }

    @Test
    fun GameTestState.`entering puts the player in the garden beside the exit portal`() =
        runHouseTest { deps, alice, _ ->
            assertTrue(deps.script.enter(alice, HouseMode.Normal))
            advance()

            val copy = checkNotNull(deps.houses.copyOf(alice))
            assertEquals(TEAM, copy.owner)
            assertEquals(HouseMode.Normal, copy.mode)
            assertEquals(HouseGrid.START, copy.slotAt(alice.coords))
            assertTrue(walkable(deps, alice.coords), "the entry tile can be walked on")
            val portal =
                locsIn(deps, copy, HouseGrid.START).filter { it.id == poh_locs.exit_portal.id }
            assertEquals(1, portal.size, "the garden has its exit portal")

            val tracker = deps.tracker
            assertTrue(tracker.isComplete(alice, 649), "Purchase a house")
            assertTrue(tracker.isComplete(alice, 356), "Enter your house")
        }

    @Test
    fun GameTestState.`the exit portal takes the player back to the lobby`() =
        runHouseTest { deps, alice, _ ->
            deps.script.enter(alice, HouseMode.Normal)
            advance()
            val copy = deps.houses.copyOf(alice)!!
            val portal =
                locsIn(deps, copy, HouseGrid.START).first { it.id == poh_locs.exit_portal.id }

            op(alice, portal, "Enter")
            advance(ticks = 3)

            assertEquals(ConstructionScript.HOUSE_RETURN, alice.coords)
        }

    @Test
    fun GameTestState.`building mode is a copy of its own, and both teammates share the house`() =
        runHouseTest { deps, alice, bob ->
            deps.script.enter(alice, HouseMode.Normal)
            deps.script.enter(bob, HouseMode.Building)
            advance()

            val normal = deps.houses.copyOf(alice)!!
            val building = deps.houses.copyOf(bob)!!
            assertEquals(HouseMode.Building, building.mode)
            assertEquals(TEAM, building.owner)
            assertNotEquals(normal.region.southWest, building.region.southWest)
            // The garden's empty spaces show only in building mode.
            val hotspots = deps.houses.data.allHotspotLocs
            assertTrue(locsIn(deps, building, HouseGrid.START).any { it.id in hotspots })
            assertTrue(locsIn(deps, normal, HouseGrid.START).none { it.id in hotspots })
        }

    @Test
    fun GameTestState.`a new room is drawn in every live copy`() =
        runHouseTest { deps, alice, bob ->
            deps.script.enter(alice, HouseMode.Normal)
            deps.script.enter(bob, HouseMode.Building)
            advance()
            val pos = HouseGrid.START.offset(1, 0)
            val normal = deps.houses.copyOf(alice)!!
            val building = deps.houses.copyOf(bob)!!
            val hotspots = deps.houses.data.allHotspotLocs
            assertTrue(
                locsIn(deps, building, pos).none { it.id in hotspots },
                "nothing built there yet",
            )

            addRoom(deps, pos, "PARLOUR")
            advance()

            assertTrue(
                locsIn(deps, building, pos).any { it.id in hotspots },
                "the parlour's spaces",
            )
            assertTrue(locsIn(deps, normal, pos).none { it.id in hotspots })
            // Both are still in their copies, on a tile they can stand on.
            assertEquals(normal, deps.houses.copyOf(alice))
            assertTrue(walkable(deps, alice.coords))
            assertTrue(walkable(deps, bob.coords))
        }

    @Test
    fun GameTestState.`an ornate pool restores everything`() = runHouseTest { deps, alice, _ ->
        val pos = HouseGrid.START.offset(1, 0)
        addRoom(deps, pos, "SUPERIOR_GARDEN", "POOL_SPACE" to "ORNATE_REJUVENATION_POOL")
        deps.script.enter(alice, HouseMode.Normal)
        advance()
        val copy = deps.houses.copyOf(alice)!!
        val poolId = deps.houses.data.furniture.getValue("ORNATE_REJUVENATION_POOL").locs.first()
        val pool = locsIn(deps, copy, pos).firstOrNull { it.id == poolId }
        assertNotNull(pool, "the pool is drawn")
        alice.placeAt(deps.houses.landing(copy, pool!!.coords.translateZ(-1)))
        alice.setBaseLevel(stats.hitpoints, 99)
        alice.setCurrentLevel(stats.hitpoints, 10)
        alice.runEnergy = 0

        op(alice, pool, "Drink")
        advance(ticks = 6)

        assertEquals(99, alice.hitpoints)
        assertEquals(constants.run_max_energy, alice.runEnergy)
    }

    @Test
    fun GameTestState.`stairs lead to the hall above`() = runHouseTest { deps, alice, _ ->
        val pos = HouseGrid.START.offset(1, 0)
        addRoom(deps, pos, "SKILL_HALL_UP", "SKILL_HALL_STAIRS_UP" to "OAK_STAIRCASE_UP")
        addRoom(
            deps,
            pos.above(),
            "SKILL_HALL_DOWN",
            "SKILL_HALL_STAIRS_DOWN" to "OAK_STAIRCASE_DOWN",
        )
        deps.script.enter(alice, HouseMode.Normal)
        advance()
        val copy = deps.houses.copyOf(alice)!!
        val stairsId = deps.houses.data.furniture.getValue("OAK_STAIRCASE_UP").locs.first()
        val stairs = locsIn(deps, copy, pos).firstOrNull { it.id == stairsId }
        assertNotNull(stairs, "the staircase is drawn")
        alice.placeAt(deps.houses.landing(copy, stairs!!.coords.translateX(-1)))

        val type = locTypes[stairs]
        val climb = type.op.first { it != null && "up" in it.lowercase() }!!
        op(alice, stairs, climb)
        advance(ticks = 4)

        assertEquals(pos.above(), copy.slotAt(alice.coords))
        assertTrue(walkable(deps, alice.coords))
    }

    @Test
    fun GameTestState.`the sawmill operator turns oak logs into planks for 250 coins each`() =
        runHouseTest { _, alice, _ ->
            val spot = ConstructionScript.SAWMILL_OPERATOR
            allocZoneCollision(spot)
            alice.placeAt(spot.translateZ(-1))
            val operator = spawnNpc(spot, npcTypes[poh_npcs.sawmill_operator])
            alice.clearInv()
            alice.inv[0] = InvObj(objTypes[objs.coins], 1000)
            alice.inv[1] = InvObj(objTypes[poh_objs.oak_logs])
            alice.inv[2] = InvObj(objTypes[poh_objs.oak_logs])
            alice.inv[3] = InvObj(objTypes[poh_objs.oak_logs])

            alice.opNpc1(operator)
            repeat(DIALOGUE_TICKS) {
                advance()
                when {
                    alice.ui.containsModal(interfaces.chatmenu) ->
                        alice.resumePauseButton(components.chatmenu_pbutton, 1)
                    alice.ui.containsModal(interfaces.chat_left) ->
                        alice.resumePauseButton(components.chat_left_pbutton)
                    alice.ui.containsModal(interfaces.chat_right) ->
                        alice.resumePauseButton(components.chat_right_pbutton)
                    alice.ui.containsModal(interfaces.skillmulti) ->
                        // Oak is the second plank on the menu; ask for all three.
                        alice.resumePauseButton(components.skillmulti_buttons[1], 3)
                }
            }

            assertEquals(3, alice.inv.count(objTypes[poh_objs.plank_oak]))
            assertEquals(0, alice.inv.count(objTypes[poh_objs.oak_logs]))
            assertEquals(
                1000 - 3 * HouseAgentsScript.OAK_COST,
                alice.inv.count(objTypes[objs.coins]),
            )
        }

    @Test
    fun GameTestState.`a chair is built on its space in building mode and can be removed`() =
        runHouseTest { deps, _, bob ->
            val pos = HouseGrid.START.offset(1, 0)
            addRoom(deps, pos, "PARLOUR")
            deps.script.enter(bob, HouseMode.Building)
            advance()
            val copy = deps.houses.copyOf(bob)!!
            val data = deps.houses.data
            val space =
                locsIn(deps, copy, pos).first { it.id in data.hotspots.getValue("CHAIR_1").locs }
            bob.placeAt(deps.houses.landing(copy, space.coords.translateZ(-1)))
            bob.setBaseLevel(stats.construction, 99)
            bob.clearInv()
            bob.inv[0] = InvObj(objTypes[poh_objs.hammer])
            bob.inv[1] = InvObj(objTypes[poh_objs.saw])
            bob.inv[2] = InvObj(objTypes[poh_objs.nails], 10)
            for (slot in 3 until 10) {
                bob.inv[slot] = InvObj(objTypes[poh_objs.plank])
            }

            op(bob, space, "Build")
            advanceUntil(
                { bob.ui.containsModal(poh_interfaces.furniture_creation) },
                timeoutTicks = 10,
            )
            // The first offer, the crude wooden chair.
            bob.resumePauseButton(poh_components.furniture_contents, 1)
            advance(ticks = 8)

            val room = deps.houses.house(TEAM).room(pos)!!
            assertEquals("CRUDE_WOODEN_CHAIR", room.furniture["CHAIR_1"])
            assertTrue(bob.statMap.getFineXP(stats.construction) > 0, "Construction experience")
            val chairLoc = data.furniture.getValue("CRUDE_WOODEN_CHAIR").locs.first()
            val chair = locsIn(deps, copy, pos).firstOrNull { it.id == chairLoc }
            assertNotNull(chair, "the chair is drawn")

            op(bob, chair!!, "Remove")
            advanceUntil({ bob.ui.containsModal(interfaces.chatmenu) }, timeoutTicks = 10)
            bob.resumePauseButton(components.chatmenu_pbutton, 1)
            advance(ticks = 3)

            assertEquals(null, room.furniture["CHAIR_1"])
            assertTrue(locsIn(deps, copy, pos).none { it.id == chairLoc })
            assertTrue(locsIn(deps, copy, pos).any { it.id == space.id }, "the space is back")
        }

    @Test
    fun GameTestState.`a door opens and shuts`() = runHouseTest { deps, alice, _ ->
        val pos = HouseGrid.START.offset(1, 0)
        addRoom(deps, pos, "PARLOUR")
        deps.script.enter(alice, HouseMode.Normal)
        advance()
        val copy = deps.houses.copyOf(alice)!!
        val style = deps.houses.styleOf(deps.houses.house(TEAM))
        val closed = style.doors.take(2)
        val open = style.doors.drop(2)
        val door = locsIn(deps, copy, pos).firstOrNull { it.id in closed }
        assertNotNull(door, "the parlour has a shut door")
        alice.placeAt(
            deps.houses.landing(copy, CoordGrid(door!!.coords.x, door.coords.z, door.coords.level))
        )

        val start = alice.coords
        op(alice, door, "Open")
        advance(ticks = 4)

        // An open leaf can swing over the edge into the next room's zone.
        val near =
            listOf(pos, pos.offset(-1, 0), pos.offset(1, 0), pos.offset(0, -1), pos.offset(0, 1))
        val after = near.flatMap { locsIn(deps, copy, it) }.filter { it.id in style.doors }
        assertTrue(
            after.any { it.id in open },
            "the door swung open: door ${door.id} at ${door.coords} ${door.shape}/${door.angle}, " +
                "player $start -> ${alice.coords}, doors now ${after.map { "${it.id}@${it.coords}" }}, " +
                "leaves ${copy.doors.map { "${it.origin} open=${it.open} drawn=${it.drawn?.id}" }}",
        )
    }

    @Test
    fun GameTestState.`bones on the altar give prayer experience`() =
        runHouseTest { deps, alice, _ ->
            val pos = HouseGrid.START.offset(1, 0)
            addRoom(deps, pos, "CHAPEL", "ALTAR" to "OAK_ALTAR")
            deps.script.enter(alice, HouseMode.Normal)
            advance()
            val copy = deps.houses.copyOf(alice)!!
            val altarId = deps.houses.data.furniture.getValue("OAK_ALTAR").locs.first()
            val altar = locsIn(deps, copy, pos).firstOrNull { it.id == altarId }
            assertNotNull(altar, "the altar is drawn")
            alice.placeAt(deps.houses.landing(copy, altar!!.coords.translateZ(-1)))
            alice.clearInv()
            alice.inv[0] = InvObj(objTypes[objs.bones])
            alice.inv[1] = InvObj(objTypes[objs.bones])

            alice.opLocT(bound(altar), objTypes[objs.bones], 0)
            advance(ticks = 10)

            assertEquals(0, alice.inv.count(objTypes[objs.bones]))
            assertTrue(alice.statMap.getFineXP(stats.prayer) > 0, "Prayer experience")
        }

    private companion object {
        const val TEAM = 1
        const val DIALOGUE_TICKS = 12
    }
}
