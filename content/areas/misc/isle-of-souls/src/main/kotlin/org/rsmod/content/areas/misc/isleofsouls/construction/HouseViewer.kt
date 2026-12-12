package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.runClientScript
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.ui.ifClose
import org.rsmod.api.player.ui.ifOpenMainModal
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onIfModalButton
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.varbit.VarBitType
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The house viewer (`poh_viewer`, interface 422), opened from House Options in building mode: the
 * layout of all three floors, to add a room on an empty slot, move or turn a built room (it keeps
 * its furniture) and delete one. The client contract is tsps's `House.Construction.js`, from rsprox
 * captures: script 1376 draws each room (and, as slot -1, the room being placed), script 1382 the
 * grid, and the `poh_viewer_*` varbits the selection.
 *
 * Any teammate may use it, as anyone may build. Every change rebuilds the house behind the loading
 * screen and opens the viewer again (captures: 167 of 187 Done clicks).
 *
 * ConstructionScript registers the buttons ([register]).
 */
class HouseViewer
@Inject
constructor(
    private val houses: TeamHouses,
    private val building: HouseBuilding,
    private val eventBus: EventBus,
) {
    private val data: ConstructionData
        get() = houses.data

    private enum class Mode {
        None,
        Move,
        Rotate,
    }

    private class State(val owner: Int) {
        /** The built rooms in the order the room script drew them (its list children). */
        var rooms: List<RoomPos> = emptyList()
        var selected: RoomPos? = null
        var mode: Mode = Mode.None
        var destination: RoomPos? = null
        var rotation: Int = 0

        /** A room picked from the room list, shown at [destination] until Done or Cancel. */
        var newRoom: RoomType? = null
    }

    private val open = hashMapOf<Player, State>()

    fun forget(player: Player) {
        open.remove(player)
    }

    fun ScriptContext.register() {
        onIfModalButton(poh_components.viewer_map) { mapClicked(it.comsub, it.op) }
        for ((index, child) in poh_components.viewer_rooms.withIndex()) {
            onIfModalButton(child) { roomClicked(index) }
        }
        onIfModalButton(poh_components.viewer_move) { moveClicked() }
        onIfModalButton(poh_components.viewer_rotate) { rotateClicked() }
        onIfModalButton(poh_components.viewer_clockwise) { turn(1) }
        onIfModalButton(poh_components.viewer_anticlockwise) { turn(3) }
        onIfModalButton(poh_components.viewer_cancel) { cancelClicked() }
        onIfModalButton(poh_components.viewer_done) { doneClicked() }
        onIfModalButton(poh_components.viewer_delete) { deleteClicked() }
        onIfModalButton(poh_components.viewer_portal) { portalClicked() }
    }

    // ---- Opening ----

    /** House Options' "Viewer": only in building mode, in the player's own team's house. */
    fun openFromOptions(player: Player) {
        val copy = houses.copyOf(player)
        if (
            copy == null || copy.mode != HouseMode.Building || copy.owner != houses.ownerOf(player)
        ) {
            player.mes("The layout viewer is only for building mode.")
            return
        }
        openViewer(player, State(copy.owner))
    }

    /** Opens the viewer again on a fresh selection, if [player] is still building there. */
    private fun reopen(player: Player) {
        val copy = houses.copyOf(player) ?: return
        if (copy.mode != HouseMode.Building || copy.owner != houses.ownerOf(player)) {
            return
        }
        openViewer(player, State(copy.owner))
    }

    private fun openViewer(player: Player, state: State) {
        open[player] = state
        player.ifOpenMainModal(poh_interfaces.viewer, eventBus)
        refresh(player, state)
    }

    /** Draws every built room and the grid, and enables the clicks (tsps, as captured). */
    private fun refresh(player: Player, state: State) {
        val house = houses.house(state.owner)
        val rooms = mutableListOf<RoomPos>()
        for (level in 0 until HouseGrid.LEVELS) {
            for (x in 0 until HouseGrid.SIZE) {
                for (z in 0 until HouseGrid.SIZE) {
                    val pos = RoomPos(level, x, z)
                    val room = house.room(pos) ?: continue
                    val type = data.roomsByKey[room.type] ?: continue
                    rooms += pos
                    val index = rooms.size
                    val packed =
                        (pos.x or (pos.z shl 3) or (pos.level shl 6) or (room.rotation shl 8))
                            .toLong() or (type.id.toLong() shl 10)
                    // Script 1376 carries bit 31 of the first word in bit 30 of the second.
                    val low = (packed and 0x7fffffffL).toInt()
                    val high = ((packed shr 32) or (((packed shr 31) and 1L) shl 30)).toInt()
                    player.runClientScript(ROOM_SCRIPT, index, type.row, 0, low, high, 0)
                    poh_components.viewer_rooms.getOrNull(index - 1)?.let {
                        player.ifSetEvents(it, -1..-1, IfEvent.Op1)
                    }
                }
            }
        }
        state.rooms = rooms
        player.runClientScript(
            GRID_SCRIPT,
            rooms.size,
            0,
            (2 shl 28) or (7 shl 14) or 7,
            player.coords.level,
        )
        player.ifSetEvents(poh_components.viewer_map, 0..MAP_SLOTS, IfEvent.Op1, IfEvent.Op6)
        val buttons =
            listOf(
                poh_components.viewer_move,
                poh_components.viewer_rotate,
                poh_components.viewer_clockwise,
                poh_components.viewer_anticlockwise,
                poh_components.viewer_delete,
                poh_components.viewer_cancel,
                poh_components.viewer_done,
            )
        for (button in buttons) {
            player.ifSetEvents(button, -1..-1, IfEvent.Op1)
        }
        player.ifSetEvents(poh_components.viewer_portal, -1..-1, IfEvent.Op2)
        sync(player, state)
    }

    /** The selection varbits, and the room being placed or moved drawn where it would go. */
    private fun sync(player: Player, state: State) {
        val house = houses.house(state.owner)
        val newRoom = state.newRoom
        val destination = state.destination
        if (newRoom != null && destination != null) {
            set(player, poh_varbits.viewer_selectedroom, state.rooms.size + 1)
            set(player, poh_varbits.viewer_type, newRoom.id)
            set(player, poh_varbits.viewer_rot, state.rotation)
            set(player, poh_varbits.viewer_enable_rot, 1)
            set(player, poh_varbits.viewer_destination, slotValue(destination))
            set(player, poh_varbits.viewer_selecteddoors, building.templateDoorMask(house, newRoom))
            set(
                player,
                poh_varbits.viewer_adjacentdoors,
                building.adjacentDoorMask(house, destination),
            )
            drawPlaced(player, destination, state.rotation, newRoom)
            return
        }
        val selected = state.selected
        val room = selected?.let(house::room)
        val type = room?.let { data.roomsByKey[it.type] }
        set(
            player,
            poh_varbits.viewer_selectedroom,
            selected?.let { state.rooms.indexOf(it) + 1 } ?: 0,
        )
        set(player, poh_varbits.viewer_type, type?.id ?: 0)
        set(player, poh_varbits.viewer_rot, state.rotation)
        set(player, poh_varbits.viewer_enable_rot, if (state.mode == Mode.Rotate) 1 else 0)
        val destinationValue =
            when {
                destination != null -> slotValue(destination)
                state.mode == Mode.Move -> CHOOSING_DESTINATION
                else -> 0
            }
        set(player, poh_varbits.viewer_destination, destinationValue)
        set(
            player,
            poh_varbits.viewer_selecteddoors,
            type?.let { building.templateDoorMask(house, it) } ?: 0,
        )
        val adjacent = destination ?: selected
        set(
            player,
            poh_varbits.viewer_adjacentdoors,
            adjacent?.let { building.adjacentDoorMask(house, it) } ?: 0,
        )
        if (destination != null && type != null) {
            drawPlaced(player, destination, state.rotation, type)
        }
    }

    private fun drawPlaced(player: Player, at: RoomPos, rotation: Int, type: RoomType) {
        val packed =
            at.x or (at.z shl 3) or (at.level shl 6) or (rotation shl 8) or (type.id shl 10)
        player.runClientScript(ROOM_SCRIPT, -1, 0, 0, packed, 0, 0)
    }

    private fun set(player: Player, varbit: VarBitType, value: Int) {
        VarPlayerIntMapSetter.set(player, varbit, value)
    }

    private fun slotValue(pos: RoomPos): Int = pos.level * 81 + pos.z * 9 + pos.x + 1

    // ---- Clicks ----

    /** The viewer state for a click, if the player may still use it. */
    private fun ProtectedAccess.state(): State? {
        val state = open[player] ?: return null
        val copy = houses.copyOf(player)
        if (copy == null || copy.mode != HouseMode.Building || copy.owner != state.owner) {
            ifClose()
            open.remove(player)
            return null
        }
        return state
    }

    private fun ProtectedAccess.copy(): HouseCopy? = houses.copyOf(player)

    private suspend fun ProtectedAccess.mapClicked(slot: Int, op: IfButtonOp) {
        val state = state() ?: return
        if (slot !in 0..MAP_SLOTS) {
            return
        }
        val target = RoomPos(slot / 81, slot % 9, (slot / 9) % 9)
        if (!target.inGrid) {
            return
        }
        val house = houses.house(state.owner)
        when {
            op == IfButtonOp.Op6 && state.mode == Mode.None && state.newRoom == null ->
                addRoom(state, target)
            op == IfButtonOp.Op1 && state.mode == Mode.Move -> {
                val from = state.selected ?: return
                val refusal = building.moveRefusal(player, house, from, target)
                if (refusal != null) {
                    with(building) { refuse(refusal) }
                    reopenKeeping(state)
                    return
                }
                state.destination = target
                state.mode = Mode.Rotate
                sync(player, state)
            }
        }
    }

    /**
     * An empty slot's add (op6): the room list, then the room shown there in the viewer to turn and
     * build with Done (captures). A second one-only room offers to move the first.
     */
    private suspend fun ProtectedAccess.addRoom(state: State, target: RoomPos) {
        val house = houses.house(state.owner)
        if (house.room(target) != null) {
            return
        }
        val type = with(building) { pickRoom(target) }
        if (type == null) {
            reopen(player)
            return
        }
        val existing = building.onlyOneExisting(house, type)
        if (existing != null) {
            val moving = with(building) { offerMove(house, type, existing, target) }
            if (moving == null) {
                reopen(player)
                return
            }
            val next = State(state.owner)
            next.selected = moving
            next.destination = target
            next.mode = Mode.Rotate
            next.rotation = building.startingRotation(house, type, target)
            openViewer(player, next)
            return
        }
        val refusal = building.roomRefusal(player, house, type, target)
        if (refusal != null) {
            with(building) { refuse(refusal) }
            reopen(player)
            return
        }
        val next = State(state.owner)
        next.newRoom = type
        next.destination = target
        next.rotation = building.startingRotation(house, type, target)
        openViewer(player, next)
    }

    /** After a refusal box: the viewer again, as it was. */
    private fun ProtectedAccess.reopenKeeping(state: State) {
        if (!player.ui.containsModal(poh_interfaces.viewer)) {
            openViewer(player, state)
        }
    }

    private fun ProtectedAccess.roomClicked(index: Int) {
        val state = state() ?: return
        if (state.mode != Mode.None || state.newRoom != null) {
            return
        }
        val pos = state.rooms.getOrNull(index) ?: return
        val room = houses.house(state.owner).room(pos) ?: return
        state.selected = pos
        state.rotation = room.rotation
        sync(player, state)
    }

    private fun ProtectedAccess.moveClicked() {
        val state = state() ?: return
        if (state.selected == null || state.mode != Mode.None || state.newRoom != null) {
            return
        }
        state.mode = Mode.Move
        sync(player, state)
    }

    private fun ProtectedAccess.rotateClicked() {
        val state = state() ?: return
        if (state.selected == null || state.mode != Mode.None || state.newRoom != null) {
            return
        }
        state.mode = Mode.Rotate
        sync(player, state)
    }

    private fun ProtectedAccess.turn(quarters: Int) {
        val state = state() ?: return
        if (state.newRoom == null && state.mode != Mode.Rotate) {
            return
        }
        state.rotation = (state.rotation + quarters) and 3
        sync(player, state)
    }

    private fun ProtectedAccess.cancelClicked() {
        val state = state() ?: return
        if (state.newRoom != null) {
            openViewer(player, State(state.owner))
            return
        }
        val selected = state.selected ?: return
        state.mode = Mode.None
        state.destination = null
        state.rotation = houses.house(state.owner).room(selected)?.rotation ?: 0
        sync(player, state)
    }

    private fun ProtectedAccess.doneClicked() {
        val state = state() ?: return
        val newRoom = state.newRoom
        val destination = state.destination
        if (newRoom != null && destination != null) {
            ifClose()
            open.remove(player)
            val built =
                with(building) {
                    commitRoom(state.owner, destination, newRoom, state.rotation, ::reopen)
                }
            if (!built) {
                reopen(player)
            }
            return
        }
        val selected = state.selected ?: return
        if (state.mode != Mode.Rotate) {
            return
        }
        val room = houses.house(state.owner).room(selected) ?: return
        val to = destination ?: selected
        if (to == selected && state.rotation == room.rotation) {
            state.mode = Mode.None
            sync(player, state)
            return
        }
        ifClose()
        open.remove(player)
        val moved =
            with(building) { commitMove(state.owner, selected, to, state.rotation, ::reopen) }
        if (!moved) {
            reopen(player)
        }
    }

    private suspend fun ProtectedAccess.deleteClicked() {
        val state = state() ?: return
        val selected = state.selected ?: return
        if (state.mode != Mode.None || state.newRoom != null) {
            return
        }
        val copy = copy() ?: return
        ifClose()
        open.remove(player)
        with(building) { removeRoom(copy, selected, ::reopen) }
    }

    /** The exit portal on the viewer (op2): out of the viewer, to the house's entrance. */
    private fun ProtectedAccess.portalClicked() {
        state() ?: return
        val copy = copy() ?: return
        ifClose()
        open.remove(player)
        telejump(houses.entry(copy, houses.house(copy.owner)))
    }

    private companion object {
        const val ROOM_SCRIPT = 1376
        const val GRID_SCRIPT = 1382

        /** The map's click grid: 9 by 9 on each of three floors. */
        const val MAP_SLOTS = 242

        /** `poh_viewer_destination` while a moved room's new slot is being picked. */
        const val CHOOSING_DESTINATION = 244
    }
}
