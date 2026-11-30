package org.rsmod.content.areas.misc.isleofsouls.editor

import jakarta.inject.Inject
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpAnyLocU
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.game.cheat.Cheat
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The in-game map editor: the wand and the `::editor` commands, all for admins. The saved edits are
 * put on the map on the first game cycle, after every script's startup placements.
 */
class MapEditorScript
@Inject
constructor(private val editor: MapEditor, private val objTypes: ObjTypeList) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<GameLifecycle.StartCycle> {
            if (!editor.applied) {
                editor.applySaved()
            }
        }

        onOpAnyLocU(editor_objs.wand) {
            if (player.canEdit()) {
                editor.select(player, LocInfo(it.loc.layer, it.loc.coords, it.loc.entity))
            }
        }
        onOpHeld1(editor_objs.wand) { wand { editor.rotate(player) } }
        onOpHeld2(editor_objs.wand) { wand { editor.moveTo(player, player.coords) } }
        onOpHeld3(editor_objs.wand) { wand { editor.delete(player) } }
        onOpHeld4(editor_objs.wand) { wand { editor.undo(player) } }

        command("editor", "Get the map editor wand and its commands") {
            if (editor_objs.wand in player.inv) {
                player.mes("You already have the wand.")
            } else {
                player.invAdd(player.inv, objTypes[editor_objs.wand].id, 1, strict = false)
            }
            HELP.forEach(player::mes)
        }
        command("place", "Place a loc on your tile: name|id [angle] [shape]") {
            if (args.isEmpty()) {
                player.mes("Use as ::place name|id [angle] [shape], e.g. ::place bookcase north")
                return@command
            }
            val id = locId(args[0])
            if (id == null) {
                player.mes("There is no loc called '${args[0]}'.")
                return@command
            }
            val angle = args.getOrNull(1)?.let(MapEditor::angleOf) ?: 0
            val shape = args.getOrNull(2)?.toIntOrNull()
            editor.place(player, id, player.coords, shape, angle)
        }
        command("sel", "List the locs round you, or select one: [number]") {
            val number = args.getOrNull(0)?.toIntOrNull()
            if (number == null) {
                editor.listNearby(player)
            } else {
                editor.selectNearby(player, number)
            }
        }
        command("rot", "Turn the selected loc clockwise: [quarter turns, -1 = anticlockwise]") {
            editor.rotate(player, args.getOrNull(0)?.toIntOrNull() ?: 1)
        }
        command("move", "Move the selected loc to your tile") {
            editor.moveTo(player, player.coords)
        }
        command("nudge", "Move the selected loc by: dx dz [dlevel]") {
            val dx = args.getOrNull(0)?.toIntOrNull()
            val dz = args.getOrNull(1)?.toIntOrNull()
            if (dx == null || dz == null) {
                player.mes("Use as ::nudge dx dz [dlevel], e.g. ::nudge 1 0 (one tile east)")
                return@command
            }
            editor.nudge(player, dx, dz, args.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        command("shape", "Change the selected loc's shape: 0-22 (10 = centrepiece)") {
            val shape = args.getOrNull(0)?.toIntOrNull()
            if (shape == null) {
                player.mes(
                    "Use as ::shape n (0 = wall, 4 = wall decor, 10 = centrepiece, 22 = ground decor)"
                )
                return@command
            }
            editor.setShape(player, shape)
        }
        command("clone", "Put a copy of the selected loc on your tile") {
            editor.clone(player, player.coords)
        }
        command("remove", "Remove the selected loc") { editor.delete(player) }
        command("undo", "Undo your last map edit") { editor.undo(player) }
        command("edits", "Show the map editor's saved changes") { editor.summary(player) }
    }

    private fun ScriptContext.command(name: String, description: String, action: Cheat.() -> Unit) {
        onCommand(name) {
            modLevel = modlevels.admin
            desc = description
            cheat(action)
        }
    }

    private fun ProtectedAccess.wand(action: () -> Unit) {
        if (player.canEdit()) {
            action()
        }
    }

    private fun Player.canEdit(): Boolean {
        if (modLevel.hasAccessTo(modlevels.admin)) {
            return true
        }
        mes("Only admins can use the map editor wand.")
        return false
    }

    private fun locId(arg: String): Int? = arg.toIntOrNull() ?: editor.locIdOf(arg)

    private companion object {
        val HELP =
            listOf(
                "Map editor: use the wand on a loc to select it (or ::sel for walls and decor).",
                "Wand: Rotate (clockwise), Move here (to your tile), Delete, Undo.",
                "::place name|id [angle] [shape], ::rot [n], ::nudge dx dz [dlevel], ::shape n,",
                "::move, ::clone, ::remove, ::undo, ::edits. Every change is saved at once.",
            )
    }
}
