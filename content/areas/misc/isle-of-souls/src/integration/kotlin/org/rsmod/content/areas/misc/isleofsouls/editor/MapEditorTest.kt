package org.rsmod.content.areas.misc.isleofsouls.editor

import jakarta.inject.Inject
import java.nio.file.Files
import java.nio.file.Path
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.inv.LocUOpScript
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.registry.loc.LocRegistry
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.starter.StarterLocs
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.mod.ModLevelTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey

class MapEditorTest {
    class Deps
    @Inject
    constructor(
        val editor: MapEditor,
        val commands: CheatCommandMap,
        val modLevels: ModLevelTypeList,
        val locReg: LocRegistry,
    )

    private fun GameTestState.runEditorTest(body: GameTestScope.(Deps, Path) -> Unit) {
        val file = Files.createTempFile("map-edits", ".json")
        Files.delete(file)
        val previous = MapEditsFile.path
        MapEditsFile.path = file
        try {
            runInjectedGameTest(
                Deps::class,
                null,
                MapEditorScript::class,
                LocUOpScript::class,
                HeldOpScript::class,
            ) { deps ->
                player.modLevel = deps.modLevels.values.first { it.internalName == "admin" }
                for (dx in -8..8 step 8) for (dz in -8..8 step 8) {
                    allocZoneCollision(START.translate(dx, dz))
                }
                player.teleport(START)
                body(deps, file)
            }
        } finally {
            MapEditsFile.path = previous
            Files.deleteIfExists(file)
        }
    }

    private fun GameTestScope.locsOn(coords: CoordGrid): List<LocInfo> =
        findLocs(coords).filter { it.coords == coords }.toList()

    private fun GameTestScope.command(deps: Deps, name: String, vararg args: String) {
        assertTrue(deps.commands.execute(player, name, args.toList())) { "::$name ran" }
    }

    @Test
    fun GameTestState.`place turn move and undo show at once and are saved`() =
        runEditorTest { deps, file ->
            val wheel = locTypes[StarterLocs.spinning_wheel]
            command(deps, "place", wheel.internalName!!, "north")

            val placed = locsOn(START).single()
            assertEquals(wheel.id, placed.id)
            assertEquals(LocAngle.North, placed.angle)
            assertEquals(LocShape.CentrepieceStraight, placed.shape)

            command(deps, "rot")
            assertEquals(LocAngle.East, locsOn(START).single().angle)

            command(deps, "nudge", "2", "1")
            assertTrue(locsOn(START).isEmpty(), "moved off the start tile")
            val moved = locsOn(START.translate(2, 1)).single()
            assertEquals(LocAngle.East, moved.angle)

            val saved = MapEditsFile.load(file)
            assertEquals(listOf(moved), saved.added, "only where it ended up is saved")
            assertTrue(saved.removed.isEmpty())
            assertTrue(Files.readString(file).contains("\"loc\" : \"${wheel.internalName}\""))

            command(deps, "undo")
            assertTrue(locsOn(START.translate(2, 1)).isEmpty())
            assertEquals(LocAngle.East, locsOn(START).single().angle)
            command(deps, "undo")
            command(deps, "undo")
            assertTrue(locsOn(START).isEmpty(), "undoing the place takes it away")
            assertEquals(MapEdits(), MapEditsFile.load(file), "nothing left in the file")
        }

    @Test
    fun GameTestState.`using the wand on a map loc selects it and its options edit it`() =
        runEditorTest { deps, file ->
            val target = START.translate(1, 0)
            val mapLoc = placeMapLoc(target, StarterLocs.furnace, angle = LocAngle.West)
            player.inv[0] = InvObj(objTypes[editor_objs.wand])

            player.opLocT(mapLoc, editor_objs.wand, 0)
            advance(2)
            assertEquals(
                LocInfo(mapLoc.layer, mapLoc.coords, mapLoc.entity),
                deps.editor.selection(player),
            )

            // Inventory option 1 (Rotate) is the second button op.
            wandOption(IfButtonOp.Op2)
            advance()
            val turned = locsOn(target).single()
            assertEquals(LocAngle.North, turned.angle)

            val saved = MapEditsFile.load(file)
            assertEquals(listOf(LocInfo(mapLoc.layer, mapLoc.coords, mapLoc.entity)), saved.removed)
            assertEquals(listOf(turned), saved.added)

            // Option 4 (Undo) puts the map's own loc back and leaves nothing to save.
            wandOption(IfButtonOp.Op6)
            advance()
            assertEquals(LocAngle.West, locsOn(target).single().angle)
            assertEquals(MapEdits(), MapEditsFile.load(file))
        }

    @Test
    fun GameTestState.`players without admin cannot use the wand`() = runEditorTest { deps, _ ->
        player.modLevel = deps.modLevels.default()
        val mapLoc = placeMapLoc(START.translate(1, 0), StarterLocs.furnace)
        player.inv[0] = InvObj(objTypes[editor_objs.wand])

        player.opLocT(mapLoc, editor_objs.wand, 0)
        // Chat is captured per tick, so look for the refusal on each tick.
        advanceUntil({ REFUSAL in chatThisTick() }, 5)
        assertEquals(null, deps.editor.selection(player))
    }

    @Test
    fun GameTestState.`placing on an occupied tile takes the old loc away until undone`() =
        runEditorTest { deps, file ->
            val mapLoc = placeMapLoc(START, StarterLocs.furnace)
            val wheel = locTypes[StarterLocs.spinning_wheel]
            command(deps, "place", wheel.id.toString())

            assertEquals(listOf(wheel.id), locsOn(START).map { it.id })
            assertEquals(listOf(mapLoc.id), MapEditsFile.load(file).removed.map { it.id })

            command(deps, "undo")
            assertEquals(listOf(mapLoc.id), locsOn(START).map { it.id })
            assertEquals(MapEdits(), MapEditsFile.load(file))
        }

    @Test
    fun GameTestState.`saved edits are put back on the map at startup`() =
        runEditorTest { deps, file ->
            val mapLoc = placeMapLoc(START, StarterLocs.furnace)
            val wheel =
                MapEditor.loc(locTypes[StarterLocs.spinning_wheel].id, START.translate(3, 3), 10, 2)
            val removed = LocInfo(mapLoc.layer, mapLoc.coords, mapLoc.entity)
            MapEditsFile.save(
                MapEdits(added = listOf(wheel), removed = listOf(removed)),
                { null },
                file,
            )

            deps.editor.applySaved(MapEditsFile.load(file))

            assertTrue(locsOn(START).isEmpty(), "the removed map loc is gone")
            assertEquals(listOf(wheel), locsOn(START.translate(3, 3)))
            assertTrue(deps.editor.applied)
            assertEquals(MapEdits(listOf(wheel), listOf(removed)), deps.editor.edits())
        }

    @Test
    fun GameTestState.`edits already baked into the map files are left as they are`() =
        runEditorTest { deps, file ->
            // After packCache the map files hold the placed loc and no longer hold the removed one.
            val baked = placeMapLoc(START.translate(3, 3), StarterLocs.spinning_wheel)
            val added = LocInfo(baked.layer, baked.coords, baked.entity)
            val removed = MapEditor.loc(locTypes[StarterLocs.furnace].id, START, 10, 0)
            MapEditsFile.save(MapEdits(listOf(added), listOf(removed)), { null }, file)

            deps.editor.applySaved(MapEditsFile.load(file))

            assertEquals(listOf(added), locsOn(added.coords))
            assertTrue(
                deps.locReg.findAllSpawned(ZoneKey.from(added.coords)).none(),
                "the baked loc is not spawned over itself",
            )
            assertTrue(deps.editor.isPlacedByEditor(added))
            assertEquals(MapEdits(listOf(added), listOf(removed)), deps.editor.edits())
        }

    @Test
    fun GameTestState.`a selection that is gone is not edited`() = runEditorTest { deps, file ->
        command(deps, "place", locTypes[StarterLocs.spinning_wheel].id.toString())
        locDel(locsOn(START).single())

        command(deps, "rot")
        assertMessageSent("The selected loc is not there any more; select it again.")
        assertFalse(Files.readString(file).contains("\"angle\" : 1"))
    }

    private fun GameTestScope.chatThisTick(): List<String> = client.mapOf(MessageGame::message)

    private fun GameTestScope.wandOption(op: IfButtonOp) {
        val obj = objTypes[player.inv[0]!!]
        eventBus.publish(IfOverlayButton(player, components.inv_items, 0, obj, op))
    }

    private companion object {
        val START = CoordGrid(0, 50, 50, 20, 20)
        const val REFUSAL = "Only admins can use the map editor wand."
    }
}
