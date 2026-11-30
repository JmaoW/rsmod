package org.rsmod.content.areas.misc.isleofsouls.farm

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueFarmingRelics
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicVarBits
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueFarmingTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.skills.farming.Farms
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.model.CropStatus
import org.rsmod.content.skills.farming.model.FarmingClock
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.content.skills.farming.model.PatchState
import org.rsmod.content.skills.farming.scripts.FarmingHelpers
import org.rsmod.content.skills.farming.scripts.FarmingScript
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.routefinder.collision.CollisionFlagMap

class IsleFarmTest {
    class Deps
    @Inject
    constructor(
        val farm: IsleFarmScript,
        val farms: Farms,
        val locRepo: LocRepository,
        val tracker: LeagueTaskTracker,
        val farmingTasks: LeagueFarmingTasks,
        val locTypes: LocTypeList,
        val collision: CollisionFlagMap,
    )

    private fun GameTestState.runFarm(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            null,
            IsleFarmScript::class,
            FarmingScript::class,
            FarmingHelpers::class,
            LeagueFarmingRelics::class,
        ) { deps ->
            body(deps)
        }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    @Test
    fun GameTestState.`the farm is placed in the clearing north of the arena`() = runFarm { deps ->
        deps.farm.place()
        assertNotNull(deps.locRepo.findExact(IsleFarm.HERB, FarmingLocs.herb))
        assertNotNull(deps.locRepo.findExact(IsleFarm.FLOWER, FarmingLocs.flower))
        assertNotNull(deps.locRepo.findExact(IsleFarm.COMPOST_BIN, FarmingLocs.compost_bin))
        assertNotNull(deps.locRepo.findExact(IsleFarm.WEST_ALLOTMENT, FarmingLocs.allotment_west))
        assertNotNull(deps.locRepo.findExact(IsleFarm.FOUNTAIN, FarmingLocs.fountain))
        assertEquals(18, IsleFarm.pieces.count { it.type == FarmingLocs.allotment_west })
        assertEquals(18, IsleFarm.pieces.count { it.type == FarmingLocs.allotment_east })
        assertNotNull(deps.locRepo.findExact(IsleFarm.TREE, FarmingLocs.tree))
        assertNotNull(deps.locRepo.findExact(IsleFarm.CACTUS, FarmingLocs.cactus))
        assertTrue(IsleFarm.crowdedTiles.isEmpty())
    }

    @Test
    fun GameTestState.`every patch sits on dirt inside border stones`() = runFarm { deps ->
        deps.farm.place()
        val repo = deps.locRepo
        assertNotNull(repo.findExact(IsleFarm.HERB, IsleFarmLocs.dirt))
        assertNotNull(repo.findExact(IsleFarm.HERB.translate(1, 1), IsleFarmLocs.dirt))
        val west = repo.findExact(IsleFarm.HERB.translate(-1, 0), IsleFarmLocs.border)
        assertNotNull(west)
        assertEquals(LocAngle[3], west!!.angle)
        assertNotNull(repo.findExact(IsleFarm.HERB.translate(-1, 0), IsleFarmLocs.shadow))
        // The inside corner of the south-east allotment's L (Falador's corner stone at 3057,3305).
        val corner = IsleFarm.EAST_ALLOTMENT.translate(2, 2)
        assertNotNull(repo.findExact(corner, IsleFarmLocs.border_corner))
        // The bare outside corner gets nothing.
        val outside = IsleFarm.HERB.translate(-1, -1)
        assertTrue(repo.findAll(outside).none { it.shape == LocShape.GroundDecor })
        // The compost bin is not a patch.
        assertNull(repo.findExact(IsleFarm.COMPOST_BIN, IsleFarmLocs.dirt))
        assertEquals(
            IsleFarm.decorations.size,
            IsleFarm.patchTiles.size + 2 * IsleFarm.borders.size,
        )
    }

    @Test
    fun GameTestState.`overgrown harvests a grown herb into the bank and plants it again`() =
        runFarm { deps ->
            VarPlayerIntMapSetter.set(
                player,
                RelicVarBits.selection[LeagueFarmingRelics.OVERGROWN_TIER],
                LeagueFarmingRelics.OVERGROWN_OPTION,
            )
            val bank = deps.farms.bank(player)
            bank.objs.fill(null)
            player.invAdd(bank, obj("ranarr_seed"), 2)
            val ranarr = FarmingCrops.byKey("ranarr")!!
            val almost =
                PatchState(
                    crop = FarmingCrops.index(ranarr),
                    stage = ranarr.stages - 1,
                    weeds = 0,
                    plantXpPending = true,
                    nextAt = FarmingClock.now(),
                )
            deps.farms.set(player, FarmingPatch.Herb, almost)
            deps.farms.refresh(player)

            val after = deps.farms.state(player, FarmingPatch.Herb)
            assertEquals("ranarr", after.cropType?.key)
            assertEquals(CropStatus.Growing, after.status)
            assertEquals(0, after.stage)
            assertEquals(Farms.ULTRACOMPOST, after.compost)
            assertEquals(1, bank.count(obj("ranarr_seed")))
            assertTrue(bank.count(obj("unidentified_ranarr")) >= 3, "expected the herbs banked")
        }

    @Test
    fun GameTestState.`without overgrown a grown herb waits for its farmer`() = runFarm { deps ->
        val guam = FarmingCrops.byKey("guam")!!
        deps.farms.set(
            player,
            FarmingPatch.Herb,
            PatchState(
                crop = FarmingCrops.index(guam),
                stage = guam.stages - 1,
                weeds = 0,
                nextAt = FarmingClock.now(),
            ),
        )
        deps.farms.refresh(player)
        assertEquals(CropStatus.Grown, deps.farms.state(player, FarmingPatch.Herb).status)
    }

    @Test
    fun GameTestState.`raking a patch completes the league task`() = runFarm { deps ->
        assertFalse(deps.tracker.isComplete(player, LeagueFarmingTasks.TASK_RAKE))
        deps.farmingTasks.onRaked(player)
        assertTrue(deps.tracker.isComplete(player, LeagueFarmingTasks.TASK_RAKE))
    }
}
