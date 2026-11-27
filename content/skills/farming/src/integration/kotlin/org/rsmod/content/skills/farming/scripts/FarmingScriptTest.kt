package org.rsmod.content.skills.farming.scripts

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.LocUOpScript
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.configs.FarmingVarBits
import org.rsmod.content.skills.farming.configs.FarmingVarps
import org.rsmod.content.skills.farming.model.CompostBin
import org.rsmod.content.skills.farming.model.CropStatus
import org.rsmod.content.skills.farming.model.FarmingClock
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.content.skills.farming.model.PatchState
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.map.CoordGrid

class FarmingScriptTest {
    private val coords = CoordGrid(0, 10, 10, 20, 20)
    private val realClock = FarmingClock.source

    @AfterEach
    fun restoreClock() {
        FarmingClock.source = realClock
    }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.prepare(level: Int, vararg items: Pair<String, Int>) {
        for (dx in -3..3) {
            for (dz in -3..3) {
                allocZoneCollision(coords.translate(dx * 8, dz * 8))
            }
        }
        player.observerUUID = player.uuid
        player.teleport(coords)
        player.clearInv()
        var slot = 0
        for ((name, count) in items) {
            player.inv[slot++] = InvObj(obj(name), count)
        }
        player.stats[stats.farming] = level
        player.statMap.setXP(stats.farming, 0)
        // No disease, and every harvest uses up a life.
        repeat(30) { random.next = 99 }
        advance(ticks = 6)
    }

    private fun GameTestScope.placePatch(type: LocType, dx: Int): BoundLocInfo {
        val at = coords.translate(dx, 0)
        val loc = placeMapLoc(at, type)
        player.teleport(at.translate(-1, 0))
        advance(ticks = 2)
        return loc
    }

    private fun GameTestScope.advanceUntilMessage(text: String, timeoutTicks: Int = 30) {
        repeat(timeoutTicks) {
            advance()
            if (runCatching { assertMessageSent(text) }.isSuccess) {
                return
            }
        }
        assertMessageSent(text)
    }

    private fun GameTestScope.state(patch: FarmingPatch): PatchState =
        PatchState.decode(player.vars[patch.state], player.vars[patch.time])

    private fun GameTestScope.setState(patch: FarmingPatch, state: PatchState) {
        VarPlayerIntMapSetter.set(player, patch.state, state.encode())
        VarPlayerIntMapSetter.set(player, patch.time, state.nextAt)
    }

    private fun GameTestScope.xp(): Double = player.statMap.getFineXP(stats.farming) / 10.0

    /** Moves the farming clock on by [seconds]. */
    private fun later(seconds: Long) {
        val base = realClock()
        FarmingClock.source = { base + seconds }
    }

    @Test
    fun GameTestState.`raking clears the weeds from a patch`() =
        runGameTest(FarmingScript::class, FarmingHelpers::class, LocUOpScript::class) {
            prepare(1, "rake" to 1)
            val patch = placePatch(FarmingLocs.herb, 3)
            player.opLoc1(patch)
            advanceUntilMessage("The herb patch is now fully raked.", timeoutTicks = 40)
            check(state(FarmingPatch.Herb).weeds == 0) { "Expected no weeds left." }
            check(player.vars[FarmingVarBits.transmit_e] == 3) { "Expected the weeded picture." }
            check(player.count(obj("weeds")) == 3) { "Expected three weeds." }
            check(xp() == 12.0) { "Expected 12 experience, got ${xp()}." }
        }

    @Test
    fun GameTestState.`a herb is planted, grows and is picked`() =
        runGameTest(FarmingScript::class, FarmingHelpers::class, LocUOpScript::class) {
            prepare(40, "dibber" to 1, "ranarr_seed" to 1)
            setState(FarmingPatch.Herb, PatchState(weeds = 0))
            val patch = placePatch(FarmingLocs.herb, 6)
            player.opLocT(patch, obj("ranarr_seed"), 1)
            advanceUntilMessage("You plant a ranarr seed in the herb patch.")
            val planted = state(FarmingPatch.Herb)
            check(planted.cropType?.key == "ranarr") { "Expected ranarr, got $planted." }
            check(planted.plantXpPending && xp() == 0.0) { "The planting experience should wait." }
            check(player.count(obj("ranarr_seed")) == 0) { "Expected the seed used." }

            later(3_600)
            advance(ticks = 12)
            val grown = state(FarmingPatch.Herb)
            check(grown.status == CropStatus.Grown && grown.lives == 3) {
                "Expected a grown herb: $grown"
            }

            player.opLoc1(patch)
            advanceUntilMessage("The herb patch is now empty.", timeoutTicks = 40)
            check(player.count(obj("unidentified_ranarr")) == 3) { "Expected three grimy ranarr." }
            check(state(FarmingPatch.Herb) == PatchState(weeds = 0)) { "Expected an empty patch." }
            check(xp() == 27.0 + 3 * 30.5) { "Expected 118.5 experience, got ${xp()}." }
        }

    @Test
    fun GameTestState.`a hespori is fully grown the moment it is planted`() =
        runGameTest(FarmingScript::class, FarmingHelpers::class, LocUOpScript::class) {
            prepare(65, "dibber" to 1, "hespori_seed" to 1)
            setState(FarmingPatch.Hespori, PatchState(weeds = 0))
            val patch = placePatch(FarmingLocs.hespori, 10)
            player.opLocT(patch, obj("hespori_seed"), 1)
            advanceUntilMessage("You plant the hespori seed. It grows into a Hespori at once!")
            check(state(FarmingPatch.Hespori).status == CropStatus.Grown) {
                "Expected a grown Hespori."
            }
            check(player.vars[FarmingVarBits.transmit_j] == 7) {
                "Expected the grown Hespori picture."
            }
            check(xp() == 62.0) { "Expected 62 experience, got ${xp()}." }
        }

    @Test
    fun GameTestState.`a tree sapling is planted and its health checked`() =
        runGameTest(FarmingScript::class, FarmingHelpers::class, LocUOpScript::class) {
            prepare(15, "spade" to 1, "plantpot_oak_sapling" to 1)
            setState(FarmingPatch.Tree, PatchState(weeds = 0))
            val patch = placePatch(FarmingLocs.tree, 14)
            player.opLocT(patch, obj("plantpot_oak_sapling"), 1)
            advanceUntilMessage("You plant an oak sapling in the tree patch.")

            later(3_600)
            advance(ticks = 12)
            check(player.vars[FarmingVarBits.transmit_g] == 12) {
                "Expected the oak waiting for its check."
            }
            player.opLoc1(patch)
            advanceUntilMessage(
                "You examine the oak for signs of disease and find that it is in perfect health."
            )
            check(player.vars[FarmingVarBits.transmit_g] == 13) { "Expected a choppable oak." }
            check(xp() == 14.0 + 467.3) { "Expected 481.3 experience, got ${xp()}." }
        }

    @Test
    fun GameTestState.`compost is taken out of a rotted bin with buckets`() =
        runGameTest(FarmingScript::class, FarmingHelpers::class, LocUOpScript::class) {
            prepare(1, "bucket_empty" to 3)
            val bin = CompostBin(CompostBin.COMPOST, CompostBin.Phase.Rotted, 30)
            VarPlayerIntMapSetter.set(player, FarmingVarps.bin_state, bin.encode())
            VarPlayerIntMapSetter.set(player, FarmingVarBits.transmit_n, bin.value())
            val loc = placePatch(FarmingLocs.compost_bin, 18)
            player.opLoc1(loc)
            advanceUntilMessage("You open the compost bin.")
            player.opLocT(loc, obj("bucket_empty"), 0)
            advance(ticks = 12)
            check(player.count(obj("bucket_compost")) == 3) { "Expected three buckets of compost." }
            check(xp() == 13.5) { "Expected 13.5 experience, got ${xp()}." }
        }

    @Test
    fun GameTestState.`every crop in the table names objs the cache has`() =
        runGameTest(FarmingScript::class) {
            for (crop in FarmingCrops.all) {
                for (name in listOfNotNull(crop.seed, crop.plantItem, crop.produce)) {
                    check(objTypes.values.any { it.internalName == name }) { "$crop: no $name" }
                }
            }
        }
}
