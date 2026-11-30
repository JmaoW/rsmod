package org.rsmod.content.areas.misc.isleofsouls.farm

import jakarta.inject.Inject
import java.nio.file.Files
import java.nio.file.Path
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.editor.MapEditor
import org.rsmod.content.areas.misc.isleofsouls.editor.MapEdits
import org.rsmod.content.areas.misc.isleofsouls.editor.MapEditsFile
import org.rsmod.content.areas.misc.isleofsouls.starter.StarterLocs
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.map.CoordGrid

/** The farm's dirt and border stones follow patches the map editor moves. */
class IsleFarmEditorTest {
    class Deps
    @Inject
    constructor(
        val farm: IsleFarmScript,
        val layout: IsleFarmLayout,
        val editor: MapEditor,
        val locRepo: LocRepository,
    )

    private fun GameTestState.runFarm(body: GameTestScope.(Deps) -> Unit) {
        val file = Files.createTempFile("map-edits", ".json")
        Files.delete(file)
        val previous: Path = MapEditsFile.path
        MapEditsFile.path = file
        try {
            runInjectedGameTest(Deps::class, null, IsleFarmScript::class) { deps -> body(deps) }
        } finally {
            MapEditsFile.path = previous
            Files.deleteIfExists(file)
        }
    }

    private fun GameTestScope.herb(deps: Deps): LocInfo =
        checkNotNull(deps.locRepo.findExact(IsleFarm.HERB, FarmingLocs.herb)) { "herb patch" }

    private fun GameTestScope.dirtOn(deps: Deps, tile: CoordGrid): Boolean =
        deps.locRepo.findExact(tile, IsleFarmLocs.dirt) != null

    @Test
    fun GameTestState.`moving a patch takes its dirt and border stones with it`() =
        runFarm { deps ->
            // Grass drawn on the map beside the herb patch, which the farm clears for a border
            // stone.
            val grassTile = IsleFarm.HERB.translate(-1, 0)
            val grass = placeMapLoc(grassTile, StarterLocs.rocks, LocShape.GroundDecor)
            deps.farm.place()
            assertNull(deps.locRepo.findExact(grassTile, StarterLocs.rocks), "cleared for a border")

            deps.editor.select(player, herb(deps))
            deps.editor.moveTo(player, NEW_SPOT)

            assertNotNull(deps.locRepo.findExact(NEW_SPOT, FarmingLocs.herb))
            for (dx in 0..1) for (dz in 0..1) {
                assertTrue(dirtOn(deps, NEW_SPOT.translate(dx, dz)), "dirt under the moved patch")
                assertTrue(!dirtOn(deps, IsleFarm.HERB.translate(dx, dz)), "no dirt left behind")
            }
            val west = deps.locRepo.findExact(NEW_SPOT.translate(-1, 0), IsleFarmLocs.border)
            assertEquals(LocAngle[3], west?.angle)
            assertNull(deps.locRepo.findExact(grassTile, IsleFarmLocs.border), "old border gone")
            assertNotNull(
                deps.locRepo.findExact(grassTile, StarterLocs.rocks),
                "the grass the border stood on comes back",
            )
            assertEquals(grass.id, deps.locRepo.findExact(grassTile, StarterLocs.rocks)?.id)
            assertMessageSent("Farm: dirt and border stones redrawn.")

            deps.editor.undo(player)
            assertTrue(dirtOn(deps, IsleFarm.HERB), "undo puts the dirt back too")
            assertTrue(!dirtOn(deps, NEW_SPOT))
        }

    @Test
    fun GameTestState.`saved moves get their dressing after a restart`() = runFarm { deps ->
        deps.farm.place()
        val original = herb(deps)
        val moved = LocInfo(original.layer, NEW_SPOT, original.entity)
        deps.editor.applySaved(MapEdits(added = listOf(moved), removed = listOf(original)))

        assertTrue(dirtOn(deps, NEW_SPOT))
        assertTrue(!dirtOn(deps, IsleFarm.HERB))
        assertNotNull(deps.locRepo.findExact(NEW_SPOT.translate(2, 0), IsleFarmLocs.border))
        assertEquals(NEW_SPOT, deps.layout.pieces.single { it.type == FarmingLocs.herb }.coords)
    }

    @Test
    fun GameTestState.`patches put too close together are pointed out`() = runFarm { deps ->
        deps.farm.place()
        deps.editor.select(player, herb(deps))
        // One tile east of the cactus patch: the tile between them would need two stones.
        deps.editor.moveTo(player, IsleFarm.CACTUS.translate(3, 0))

        assertEquals(
            listOf(IsleFarm.CACTUS.translate(2, 0), IsleFarm.CACTUS.translate(2, 1)),
            deps.layout.crowdedTiles().sortedBy { it.z },
        )
        val messages = client.mapOf(MessageGame::message)
        assertTrue(messages.any { it.startsWith("Farm: dirt and border stones redrawn, but") }) {
            "messages=$messages"
        }
    }

    @Test
    fun GameTestState.`other locs moved by the editor leave the farm alone`() = runFarm { deps ->
        deps.farm.place()
        val before = deps.layout.pieces
        val notes =
            deps.layout.mapEdited(
                dels = emptyList(),
                adds =
                    listOf(
                        MapEditor.loc(StarterLocs.rocks.let { locTypes[it].id }, NEW_SPOT, 10, 0)
                    ),
            )
        assertTrue(notes.isEmpty())
        assertEquals(before, deps.layout.pieces)
    }

    private companion object {
        /** Open ground well clear of the farm's other pieces. */
        val NEW_SPOT = CoordGrid(2180, 2980, 0)
    }
}
