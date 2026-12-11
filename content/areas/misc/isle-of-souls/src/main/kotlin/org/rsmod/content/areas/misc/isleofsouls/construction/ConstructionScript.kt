package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.synths
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.events.interact.LocEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenFullOverlay
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.ui.ifSetText
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.player.vars.intVarBit
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onIfOpen
import org.rsmod.api.script.onIfOverlayButton
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeld5
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLoc3
import org.rsmod.api.script.onOpLoc4
import org.rsmod.api.script.onOpLoc5
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.script.onOpWorn3
import org.rsmod.api.script.onOpWorn4
import org.rsmod.api.script.onOpWorn5
import org.rsmod.api.script.onOpWorn6
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.skills.magic.utility.scripts.SpellCaster
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Player-owned houses on the isle (`docs/isle_of_souls_construction_plan.md`): the lobby portal
 * between the sawmill operator and the estate agent, going in and out, building mode, House
 * Options, doors, stairs, the hotspots' Build and furniture's Remove, and the dev commands.
 */
class ConstructionScript
@Inject
constructor(
    private val houses: TeamHouses,
    private val building: HouseBuilding,
    private val locRepo: LocRepository,
    private val npcRepo: NpcRepository,
    private val locTypes: LocTypeList,
    private val npcTypes: NpcTypeList,
    private val objTypes: ObjTypeList,
    private val mapClock: MapClock,
    private val eventBus: EventBus,
    private val protectedAccess: ProtectedAccessLauncher,
    private val caster: SpellCaster,
    private val tracker: LeagueTaskTracker,
) : PluginScript() {
    /** Players looking at the loading screen, and the tick it comes down. */
    private val loading = hashMapOf<Player, Int>()

    /** Loc ops this script took, so no loc gets the same op twice. */
    private val taken = hashSetOf<Pair<Int, Int>>()

    private val data: ConstructionData
        get() = houses.data

    private var Player.buildingModeVar by intVarBit(poh_varbits.building_mode)
    private var Player.teleportOutsideVar by intVarBit(poh_varbits.teleport_inside)
    private var Player.defaultBuildingVar by intVarBit(poh_varbits.default_building_mode)

    override fun ScriptContext.startup() {
        houses.load(LeagueFiles.DATA_DIR)
        building.addListener(ConstructionTasks(tracker))
        onGameStartup { placeLobby() }
        onEvent<GameLifecycle.StartCycle> { tick() }

        // The lobby portal: Enter (by the default-building-mode option), Home, Build mode.
        onOpLoc1(poh_locs.house_portal) { enterFromPortal(defaultMode(player)) }
        onOpLoc2(poh_locs.house_portal) { enterFromPortal(HouseMode.Normal) }
        onOpLoc3(poh_locs.house_portal) { enterFromPortal(HouseMode.Building) }
        onOpLoc4(poh_locs.house_portal) {
            mes("On the isle, only your own team can enter your house.")
        }

        registerHouseLocs()

        // The logout event comes before the save: whoever logs out in a house wakes up outside.
        onPlayerLogout {
            if (houses.copyOf(player) != null) {
                player.coords = HOUSE_RETURN
                player.buildingModeVar = 0
            }
            loading.remove(player)
        }

        onIfOpen(poh_interfaces.options) { syncOptions(player) }
        onIfOverlayButton(poh_components.options_build_on) {
            switchMode(player, HouseMode.Building)
        }
        onIfOverlayButton(poh_components.options_build_off) { switchMode(player, HouseMode.Normal) }
        onIfOverlayButton(poh_components.options_tele_on) { player.teleportOutsideVar = 0 }
        onIfOverlayButton(poh_components.options_tele_off) { player.teleportOutsideVar = 1 }
        onIfOverlayButton(poh_components.options_default_build_on) { player.defaultBuildingVar = 1 }
        onIfOverlayButton(poh_components.options_default_build_off) {
            player.defaultBuildingVar = 0
        }
        onIfOverlayButton(poh_components.options_doors_closed) {
            setDoors(player, TeamHouses.DOORS_CLOSED)
        }
        onIfOverlayButton(poh_components.options_doors_open) {
            setDoors(player, TeamHouses.DOORS_OPEN)
        }
        onIfOverlayButton(poh_components.options_doors_none) {
            setDoors(player, TeamHouses.DOORS_NONE)
        }
        onIfOverlayButton(poh_components.options_expel) {
            player.mes("Only your own team can enter your house on the isle.")
        }
        onIfOverlayButton(poh_components.options_leave) {
            if (!leave(player)) {
                player.mes("You are not in a house.")
            }
        }
        onIfOverlayButton(poh_components.options_call_servant) {
            player.mes("There are no servants on the isle.")
        }
        onIfOverlayButton(poh_components.options_viewer) {
            player.mes("Build and remove rooms through their doorways and stairs.")
        }

        registerTeleports()
        registerCommands()
    }

    // ---- Teleports: the spell, house tablets and the Construction cape ----

    private fun ScriptContext.registerTeleports() {
        with(caster) {
            onSpell(objs.spell_poh_teleport) {
                with(caster) { cast(objs.spell_poh_teleport, TELEPORT_COOLDOWN) } ?: return@onSpell
                anim(poh_seqs.cast_teleport)
                spotanim(poh_spotanims.teleport, height = SPOTANIM_HEIGHT)
                soundSynth(synths.teleport_all)
                beginTeleport(SPELL_TICKS)
                delay(SPELL_TICKS)
                teleportHome()
                soundSynth(synths.teleport_reverse)
                anim(poh_seqs.cast_teleport_reverse)
                resetSpotanim()
            }
        }
        onOpHeld1(poh_objs.house_tablet) { breakTablet() }
        for (cape in listOf(objs.construction_skillcape, objs.construction_skillcape_t)) {
            val type = objTypes[cape]
            val held = type.iop.indexOfFirst { it?.contains("Tele", ignoreCase = true) == true }
            when (held + 1) {
                2 -> onOpHeld2(cape) { capeTeleport() }
                3 -> onOpHeld3(cape) { capeTeleport() }
                4 -> onOpHeld4(cape) { capeTeleport() }
                5 -> onOpHeld5(cape) { capeTeleport() }
            }
            val worn =
                WEAR_OPS.indexOfFirst {
                    type.paramOrNull(it)?.contains("Tele", ignoreCase = true) == true
                }
            when (worn + 2) {
                2 -> onOpWorn2(cape) { capeTeleport() }
                3 -> onOpWorn3(cape) { capeTeleport() }
                4 -> onOpWorn4(cape) { capeTeleport() }
                5 -> onOpWorn5(cape) { capeTeleport() }
                6 -> onOpWorn6(cape) { capeTeleport() }
            }
        }
    }

    private suspend fun ProtectedAccess.breakTablet() {
        if (invDel(inv, objTypes[poh_objs.house_tablet], 1).failure) {
            return
        }
        anim(poh_seqs.smash_tablet)
        beginTeleport(TABLET_TICKS + 1)
        delay(1)
        anim(poh_seqs.absorb_tablet)
        spotanim(poh_spotanims.tablet)
        soundSynth(synths.teleport_all)
        delay(TABLET_TICKS)
        teleportHome()
        resetAnim()
        resetSpotanim()
    }

    /** The cape's teleport: as the spell, without runes (Wiki: Construction cape). */
    private suspend fun ProtectedAccess.capeTeleport() {
        anim(poh_seqs.cast_teleport)
        spotanim(poh_spotanims.teleport, height = SPOTANIM_HEIGHT)
        soundSynth(synths.teleport_all)
        beginTeleport(SPELL_TICKS)
        delay(SPELL_TICKS)
        teleportHome()
        anim(poh_seqs.cast_teleport_reverse)
        resetSpotanim()
    }

    /**
     * Where a house teleport lands: inside the team's house (in building mode if that is the
     * player's default), or by the lobby portal when "Teleport inside" is off.
     */
    private fun ProtectedAccess.teleportHome() {
        if (player.teleportOutsideVar == 1) {
            telejump(HOUSE_RETURN)
            return
        }
        enter(player, defaultMode(player))
    }

    // ---- The lobby ----

    private fun placeLobby() {
        locRepo.add(
            HOUSE_PORTAL,
            locTypes[poh_locs.house_portal],
            Int.MAX_VALUE,
            LocAngle.West,
            LocShape.CentrepieceStraight,
        )
        npcRepo.add(
            Npc(npcTypes[poh_npcs.sawmill_operator], SAWMILL_OPERATOR).standFacing(Direction.South),
            Int.MAX_VALUE,
        )
        npcRepo.add(
            Npc(npcTypes[poh_npcs.estate_agent], ESTATE_AGENT).standFacing(Direction.South),
            Int.MAX_VALUE,
        )
    }

    private fun defaultMode(player: Player): HouseMode =
        if (player.defaultBuildingVar == 1) HouseMode.Building else HouseMode.Normal

    private fun ProtectedAccess.enterFromPortal(mode: HouseMode) {
        enter(player, mode)
    }

    /** Takes [player] into their team's house. Teleports, tablets and the cape use this too. */
    fun enter(player: Player, mode: HouseMode, dest: CoordGrid? = null): Boolean {
        val owner = houses.ownerOf(player)
        val copy = houses.liveCopy(owner, mode)
        if (copy == null || !houses.enter(player, owner, mode, dest)) {
            player.mes("There is no room for another house right now. Try again in a moment.")
            return false
        }
        val house = houses.house(owner)
        player.buildingModeVar = if (mode == HouseMode.Building) 1 else 0
        VarPlayerIntMapSetter.set(player, poh_varbits.house_style, houses.styleOf(house).index)
        showLoading(player)
        building.notify(player, ConstructionEvent.EnteredHouse)
        return true
    }

    /** Sends [player] from a house to the lobby portal. `false` if they are in none. */
    fun leave(player: Player): Boolean {
        houses.copyOf(player) ?: return false
        houses.leave(player, HOUSE_RETURN)
        player.buildingModeVar = 0
        loading.remove(player)?.let { player.ifCloseOverlay(poh_interfaces.loading, eventBus) }
        return true
    }

    private fun showLoading(player: Player) {
        player.ifOpenFullOverlay(poh_interfaces.loading, eventBus)
        loading[player] = mapClock.cycle + LOADING_TICKS
    }

    private fun tick() {
        houses.expireBurners()
        if (loading.isEmpty()) {
            return
        }
        val now = mapClock.cycle
        val done = loading.filterValues { it <= now }.keys
        for (player in done) {
            loading.remove(player)
            player.ifCloseOverlay(poh_interfaces.loading, eventBus)
        }
    }

    // ---- House Options ----

    private fun syncOptions(player: Player) {
        val house = houses.houseOf(player)
        VarPlayerIntMapSetter.set(player, poh_varbits.doors_option, house.doors)
        VarPlayerIntMapSetter.set(player, poh_varbits.house_style, houses.styleOf(house).index)
        val buttons =
            listOf(
                poh_components.options_viewer,
                poh_components.options_build_on,
                poh_components.options_build_off,
                poh_components.options_tele_on,
                poh_components.options_tele_off,
                poh_components.options_default_build_on,
                poh_components.options_default_build_off,
                poh_components.options_doors_closed,
                poh_components.options_doors_open,
                poh_components.options_doors_none,
                poh_components.options_expel,
                poh_components.options_leave,
                poh_components.options_call_servant,
            )
        for (button in buttons) {
            player.ifSetEvents(button, -1..-1, IfEvent.Op1)
        }
        player.ifSetText(poh_components.options_roomcount, "Number of rooms: ${house.roomCount()}")
    }

    private fun switchMode(player: Player, mode: HouseMode) {
        val copy = houses.copyOf(player)
        if (copy == null) {
            player.mes("Building mode really only helps if you're in a house.")
            return
        }
        if (copy.owner != houses.ownerOf(player)) {
            player.mes("You must be inside your own house to do that.")
            return
        }
        if (copy.mode == mode) {
            return
        }
        enter(player, mode, dest = player.coords)
    }

    private fun setDoors(player: Player, doors: Int) {
        val owner = houses.ownerOf(player)
        val house = houses.house(owner)
        VarPlayerIntMapSetter.set(player, poh_varbits.doors_option, doors)
        if (house.doors == doors) {
            return
        }
        house.doors = doors
        houses.changed(owner)
        houses.rebuildRooms(owner)
    }

    // ---- In the house ----

    private fun ScriptContext.registerHouseLocs() {
        val styles = data.styles
        // Build: every hotspot, the rooms' door hotspots and each style's own.
        val buildLocs =
            data.allHotspotLocs + data.roomDoorHotspots + styles.flatMap { it.doorHotspots }
        for (id in buildLocs.toSortedSet()) {
            val op = opIndex(id, "Build") ?: continue
            registerOp(op, id) { loc -> with(building) { build(loc) } }
        }

        // Doors: Open and Close, both leaves.
        for (id in styles.flatMap { it.doors }.toSortedSet()) {
            val op = opIndex(id, "Open") ?: opIndex(id, "Close") ?: continue
            registerOp(op, id) { loc -> toggleDoor(loc) }
        }

        // Exit portal.
        onOpLoc1(poh_locs.exit_portal) { leave(player) }
        taken += poh_locs.exit_portal.id to 1

        // Stairs, ladders, trapdoors and the dungeon entrance.
        for ((key, stairs) in Stairs.ALL) {
            val piece = data.furniture[key] ?: continue
            for (id in piece.locs.filter { it >= 0 }.toSortedSet()) {
                val type = locTypes[id] ?: continue
                for (op in 1..3) {
                    val text = type.op.getOrNull(op - 1)?.lowercase() ?: continue
                    if (text.isBlank() || text == "null") {
                        continue
                    }
                    val direction =
                        when {
                            "up" in text -> Stairs.Direction.Up
                            "down" in text -> Stairs.Direction.Down
                            else -> Stairs.Direction.Either
                        }
                    registerOp(op, id) { loc -> climb(loc, stairs, direction) }
                }
                opIndex(id, "Remove-room")?.let { op ->
                    registerOp(op, id) { loc -> removeRoomThrough(loc, stairs) }
                }
            }
        }

        // Remove: every piece of furniture.
        for (id in data.allFurnitureLocs.toSortedSet()) {
            val op = opIndex(id, "Remove") ?: continue
            registerOp(op, id) { loc -> with(building) { remove(loc) } }
        }
    }

    /** The op (1 to 5) of loc [id] named [name], if it has one. */
    private fun opIndex(id: Int, name: String): Int? {
        val type = locTypes[id] ?: return null
        val index = type.op.indexOfFirst { it.equals(name, ignoreCase = true) }
        return if (index in 0..4) index + 1 else null
    }

    /** Registers [action] on op [op] of loc [id], unless this or another script already has it. */
    private fun ScriptContext.registerOp(
        op: Int,
        id: Int,
        action: suspend ProtectedAccess.(BoundLocInfo) -> Unit,
    ) {
        val type = locTypes[id] ?: return
        if (!taken.add(id to op)) {
            return
        }
        val event =
            when (op) {
                1 -> LocEvents.Op1::class.java
                2 -> LocEvents.Op2::class.java
                3 -> LocEvents.Op3::class.java
                4 -> LocEvents.Op4::class.java
                else -> LocEvents.Op5::class.java
            }
        if (eventBus.contains(event, id)) {
            return
        }
        when (op) {
            1 -> onOpLoc1(type) { action(it.loc) }
            2 -> onOpLoc2(type) { action(it.loc) }
            3 -> onOpLoc3(type) { action(it.loc) }
            4 -> onOpLoc4(type) { action(it.loc) }
            else -> onOpLoc5(type) { action(it.loc) }
        }
    }

    private fun ProtectedAccess.toggleDoor(loc: BoundLocInfo) {
        val copy = houses.copyAt(loc.coords) ?: return
        houses.toggleDoor(copy, loc.coords, loc.id)
    }

    /** Up or down stairs, a ladder or a trapdoor: to the same spot on the floor above or below. */
    private suspend fun ProtectedAccess.climb(
        loc: BoundLocInfo,
        stairs: Stairs,
        direction: Stairs.Direction,
    ) {
        val copy = houses.copyAt(loc.coords) ?: return
        val house = houses.house(copy.owner)
        val pos = copy.slotAt(loc.coords)
        val room = house.room(pos) ?: return
        val up =
            when (direction) {
                Stairs.Direction.Up -> true
                Stairs.Direction.Down -> false
                Stairs.Direction.Either ->
                    when {
                        stairs.up && stairs.down ->
                            choice2(
                                "Climb up.",
                                true,
                                "Climb down.",
                                false,
                                title = "Climb up or down?",
                            )
                        else -> stairs.up
                    }
            }
        if (up && !stairs.up || !up && !stairs.down) {
            return
        }
        if (up && pos.level >= HouseGrid.UPSTAIRS) {
            mesbox("You are on the highest possible level so you cannot add a room above here.")
            return
        }
        if (!up && pos.level <= HouseGrid.BASEMENT) {
            return
        }
        val next = if (up) pos.above() else pos.below()
        val nextRoom = house.room(next)
        val where = if (up) "top" else "bottom"
        if (nextRoom == null) {
            if (copy.mode != HouseMode.Building) {
                mesbox(
                    "These stairs do not lead anywhere. Enter building mode to build a room at the $where."
                )
                return
            }
            buildRoomThrough(copy, pos, room, stairs, next, up)
            return
        }
        val nextStairs = Stairs.inRoom(nextRoom)
        val connects =
            nextStairs != null &&
                (if (up) nextStairs.second.down else nextStairs.second.up) &&
                (stairs.ladder ||
                    stairs.entrance ||
                    nextStairs.second.entrance ||
                    nextRoom.rotation == room.rotation)
        if (!connects) {
            mesbox("These stairs cannot connect to the room ${if (up) "above" else "below"}.")
            return
        }
        if (stairs.ladder) {
            anim(poh_seqs.climb_ladder)
            delay(1)
        }
        telejump(houses.landing(copy, CoordGrid(player.coords.x, player.coords.z, next.level)))
    }

    /** Building mode: build the matching room (and its stairs) at the other end of [stairs]. */
    private suspend fun ProtectedAccess.buildRoomThrough(
        copy: HouseCopy,
        pos: RoomPos,
        room: PlacedRoom,
        stairs: Stairs,
        next: RoomPos,
        up: Boolean,
    ) {
        // Any stairs down into the basement end in the dungeon stairs room (the throne room's
        // trapdoor in the oubliette).
        val key =
            when {
                up -> Stairs.ROOM_ABOVE[room.type]
                next.level == HouseGrid.BASEMENT && room.type != "THRONE_ROOM" -> "DUNGEON_STAIRS"
                else -> Stairs.ROOM_BELOW[room.type]
            }
        val type = key?.let { data.roomsByKey[it] }
        if (type == null) {
            mesbox("These stairs cannot connect to the room ${if (up) "above" else "below"}.")
            return
        }
        val question =
            "These stairs do not lead anywhere. Do you want to build a room at the ${if (up) "top" else "bottom"}?"
        if (!choice2("Yes", true, "No", false, title = question)) {
            return
        }
        val house = houses.house(copy.owner)
        val refusal = building.roomRefusal(player, house, type, next)
        if (refusal != null) {
            with(building) { refuse(refusal) }
            return
        }
        // The other end: the pair of these stairs, else any staircase the room takes.
        val candidates = stairs.pair?.let(::listOf) ?: Stairs.DUNGEON_STAIRCASES
        val hotspot =
            type.hotspots
                .mapNotNull { data.hotspots[it] }
                .firstOrNull { spot -> spot.offers.any { it in candidates } }
        val piece =
            hotspot?.let { spot ->
                candidates
                    .mapNotNull { data.furniture[it] }
                    .firstOrNull {
                        it.key in spot.offers && building.buildRefusal(player, null, it) == null
                    }
            }
        if (hotspot == null || piece == null) {
            mesbox(
                "You don't have the right materials to build any staircase in the room ${if (up) "above" else "below"}."
            )
            return
        }
        if (!invTakeFee(type.cost)) {
            mes(HouseBuilding.CANT_AFFORD_ROOM)
            return
        }
        with(building) {
            takeMaterials(piece)
            rewardBuild(piece)
        }
        house.rooms[next] =
            PlacedRoom(type.key, room.rotation, linkedMapOf(hotspot.key to piece.key))
        houses.changed(copy.owner)
        houses.rebuildRooms(copy.owner)
        building.notify(player, ConstructionEvent.RoomBuilt(type))
    }

    /** "Remove-room" on stairs: the room at their other end. */
    private suspend fun ProtectedAccess.removeRoomThrough(loc: BoundLocInfo, stairs: Stairs) {
        val copy = houses.copyAt(loc.coords) ?: return
        if (copy.mode != HouseMode.Building) {
            mesbox("You can only do that in building mode.")
            return
        }
        val pos = copy.slotAt(loc.coords)
        val up =
            when {
                stairs.up && stairs.down ->
                    choice2("Room above", true, "Room below", false, title = "Remove which room?")
                else -> stairs.up
            }
        val target = if (up) pos.above() else pos.below()
        if (!target.inGrid || houses.house(copy.owner).room(target) == null) {
            mesbox("There is no room ${if (up) "above" else "below"} to remove.")
            return
        }
        with(building) { removeRoom(copy, target) }
    }

    // ---- Dev commands ----

    private fun ScriptContext.registerCommands() {
        onCommand("pohroom") {
            modLevel = modlevels.admin
            desc = "Add a room to your team's house: ::pohroom KEY [x z level rotation]"
            invalidArgs = "Use as ::pohroom PARLOUR 4 3 1 0"
            cheat {
                val key = args.getOrNull(0)?.uppercase()
                val type = key?.let { data.roomsByKey[it] }
                if (type == null) {
                    player.mes("Rooms: ${data.rooms.joinToString { it.key }}")
                    return@cheat
                }
                val owner = houses.ownerOf(player)
                val house = houses.house(owner)
                val pos =
                    if (args.size >= 4) {
                        RoomPos(args[3].toInt(), args[1].toInt(), args[2].toInt())
                    } else {
                        freeSlotNextTo(house, if (type.basement) 0 else 1)
                    }
                if (pos == null || !pos.inGrid || house.room(pos) != null) {
                    player.mes("No free slot for that room.")
                    return@cheat
                }
                val rotation = args.getOrNull(4)?.toIntOrNull() ?: 0
                house.rooms[pos] = PlacedRoom(type.key, rotation and 3, linkedMapOf())
                houses.changed(owner)
                houses.rebuildRooms(owner)
                player.mes("Added a ${type.name} at $pos (turned $rotation).")
            }
        }
        onCommand("pohclear") {
            modLevel = modlevels.admin
            desc = "Reset your team's house to the starting garden"
            cheat {
                val owner = houses.ownerOf(player)
                houses.reset(owner)
                houses.rebuildRooms(owner)
                player.mes("Your team's house is back to the garden.")
            }
        }
        onCommand("pohmats") {
            modLevel = modlevels.admin
            desc = "Get a hammer, saw, nails, planks and coins for building"
            cheat {
                val inv = player.inv
                player.invAdd(inv, objTypes[poh_objs.hammer], 1, strict = false)
                player.invAdd(inv, objTypes[poh_objs.saw], 1, strict = false)
                player.invAdd(inv, objTypes[poh_objs.nails_rune], 500, strict = false)
                val planks =
                    listOf(
                        poh_objs.plank,
                        poh_objs.plank_oak,
                        poh_objs.plank_teak,
                        poh_objs.plank_mahogany,
                    )
                for (plank in planks) {
                    player.invAdd(inv, objTypes[plank], 5, strict = false)
                }
                player.invAdd(inv, objTypes[objs.coins], 10_000_000, strict = false)
            }
        }
        onCommand("pohstyle") {
            modLevel = modlevels.admin
            desc = "Set your team's house style: ::pohstyle INDEX"
            cheat {
                val index = args.getOrNull(0)?.toIntOrNull()
                val style = index?.let { data.styles.firstOrNull { s -> s.index == it } }
                if (style == null || !style.available) {
                    player.mes(
                        "Styles: ${data.styles.filter { it.available }.joinToString { "${it.index} ${it.name}" }}"
                    )
                    return@cheat
                }
                val owner = houses.ownerOf(player)
                houses.house(owner).style = style.index
                houses.changed(owner)
                houses.rebuildRooms(owner)
                player.mes("Your team's house is now ${style.name}.")
            }
        }
    }

    private fun freeSlotNextTo(house: TeamHouse, level: Int): RoomPos? {
        val taken = house.rooms.keys
        val sameLevel =
            taken.filter { it.level == level }.ifEmpty { taken.map { RoomPos(level, it.x, it.z) } }
        for (pos in sameLevel) {
            for ((dx, dz) in listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1)) {
                val next = pos.offset(dx, dz)
                if (next.inGrid && next !in taken) {
                    return next
                }
            }
            if (pos !in taken) {
                return pos
            }
        }
        return null
    }

    companion object {
        /**
         * The lobby portal (5 by 2), with the sawmill operator west of it and the estate agent
         * east. Temporary spots by the bank chest (2212,2860): the user moves them.
         */
        val HOUSE_PORTAL = CoordGrid(2216, 2864, 0)
        val SAWMILL_OPERATOR = CoordGrid(2214, 2863, 0)
        val ESTATE_AGENT = CoordGrid(2222, 2863, 0)

        /** Where players come out of a house: in front of the lobby portal. */
        val HOUSE_RETURN = CoordGrid(2218, 2862, 0)

        const val LOADING_TICKS = 3

        private const val TELEPORT_COOLDOWN = 5
        private const val SPELL_TICKS = 3
        private const val TABLET_TICKS = 2
        private const val SPOTANIM_HEIGHT = 92

        private val WEAR_OPS =
            listOf(
                params.wear_op1,
                params.wear_op2,
                params.wear_op3,
                params.wear_op4,
                params.wear_op5,
            )
    }
}
