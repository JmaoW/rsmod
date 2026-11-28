package org.rsmod.content.skills.farming

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.config.refs.invs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.events.SkillingPet
import org.rsmod.api.player.events.SkillingPetRoll
import org.rsmod.api.player.output.VarpSync
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.farmingLvl
import org.rsmod.api.player.stat.statAdvance
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.configs.FarmingTimers
import org.rsmod.content.skills.farming.configs.FarmingVarps
import org.rsmod.content.skills.farming.configs.PatchKind
import org.rsmod.content.skills.farming.model.CompostBin
import org.rsmod.content.skills.farming.model.CropStatus
import org.rsmod.content.skills.farming.model.FarmingClock
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.content.skills.farming.model.FarmingModel
import org.rsmod.content.skills.farming.model.PatchState
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * Every player's patches: reading and saving them, growing them, and drawing them for the client.
 * Shared by the farming scripts; everything runs on the game thread.
 */
@Singleton
class Farms
@Inject
constructor(
    private val eventBus: EventBus,
    private val objTypes: ObjTypeList,
    private val invTypes: InvTypeList,
    private val xpMods: XpModifiers,
    private val random: GameRandom,
) {
    private val objsByName: Map<String, UnpackedObjType> by lazy {
        objTypes.values.filter { it.internalName != null }.associateBy { it.internalName!! }
    }

    /** The cache obj called [internal]; the crop table is checked against the cache at startup. */
    fun obj(internal: String): UnpackedObjType =
        objsByName[internal] ?: error("No obj called $internal in the cache.")

    fun objOrNull(internal: String?): UnpackedObjType? = internal?.let { objsByName[it] }

    fun state(player: Player, patch: FarmingPatch): PatchState =
        PatchState.decode(player.vars[patch.state], player.vars[patch.time])

    /** Saves [state], draws it, and keeps the farming timer going while anything is due. */
    fun set(player: Player, patch: FarmingPatch, state: PatchState) {
        VarPlayerIntMapSetter.set(player, patch.state, state.encode())
        VarPlayerIntMapSetter.set(player, patch.time, state.nextAt)
        VarPlayerIntMapSetter.set(player, patch.varbit, FarmingModel.value(state))
        if (state.nextAt > 0) {
            keepTicking(player)
        }
    }

    fun bin(player: Player): CompostBin =
        CompostBin.decode(player.vars[FarmingVarps.bin_state], player.vars[FarmingVarps.bin_time])

    fun setBin(player: Player, bin: CompostBin) {
        VarPlayerIntMapSetter.set(player, FarmingVarps.bin_state, bin.encode())
        VarPlayerIntMapSetter.set(player, FarmingVarps.bin_time, bin.readyAt)
        VarPlayerIntMapSetter.set(player, binVarbit, bin.value())
        if (bin.readyAt > 0) {
            keepTicking(player)
        }
    }

    private val binVarbit by lazy {
        org.rsmod.content.skills.farming.configs.FarmingVarBits.transmit_n
    }

    fun keepTicking(player: Player) {
        if (player.softTimerInterval(FarmingTimers.tick) == null) {
            player.softTimer(FarmingTimers.tick, TICK_INTERVAL)
        }
    }

    /**
     * Grows every patch up to now and redraws what changed. Returns whether anything is still due,
     * so the timer can stop when nothing is.
     */
    fun refresh(player: Player, redraw: Boolean = false): Boolean {
        val now = FarmingClock.now()
        val rules = FarmingEvents.GrowthRules(player)
        eventBus.publish(rules)
        val multiplier = FarmingSettings.growthMultiplier
        var due = false
        for (patch in FarmingPatch.entries) {
            val before = state(player, patch)
            val canDisease = rules.canDisease && !flowerProtects(player, patch, before)
            val advanced =
                FarmingModel.advance(before, now, multiplier, random::randomDouble, canDisease)
            var after = advanced.state
            if (advanced.changed || redraw) {
                set(player, patch, after)
            }
            if (advanced.grew) {
                after = onGrown(player, patch, after)
            }
            if (after.nextAt > 0) {
                due = true
            }
        }
        val bin = bin(player)
        val rotted = bin.rot(now)
        if (rotted != bin || redraw) {
            setBin(player, rotted)
        }
        if (rotted.readyAt > 0) {
            due = true
        }
        return due
    }

    /** Sends every patch's picture again, for a client that has just logged in. */
    fun resend(player: Player) {
        val sent = HashSet<Int>()
        for (patch in FarmingPatch.entries) {
            val base = patch.varbit.baseVar
            if (sent.add(base.id)) {
                VarpSync.writeVarp(player, base, player.vars[base])
            }
        }
        val base = binVarbit.baseVar
        if (sent.add(base.id)) {
            VarpSync.writeVarp(player, base, player.vars[base])
        }
    }

    /**
     * A grown flower in the flower patch keeps disease off the allotment crops it protects (the
     * Wiki's flower protection), and a white lily protects every allotment crop.
     */
    private fun flowerProtects(player: Player, patch: FarmingPatch, state: PatchState): Boolean {
        if (patch.kind != PatchKind.Allotment || state.empty) {
            return false
        }
        val flower = state(player, FarmingPatch.Flower)
        if (flower.status != CropStatus.Grown) {
            return false
        }
        val flowerKey = flower.cropType?.key ?: return false
        val crop = state.cropType?.key ?: return false
        return FLOWER_PROTECTION[flowerKey]?.contains(crop) == true
    }

    fun flowerProtecting(player: Player, patch: FarmingPatch): Boolean =
        flowerProtects(player, patch, state(player, patch))

    private fun onGrown(player: Player, patch: FarmingPatch, state: PatchState): PatchState {
        val crop = state.cropType ?: return state
        val grown = FarmingEvents.Grown(player, patch, crop)
        eventBus.publish(grown)
        if (!grown.autoReplant || crop.kind == PatchKind.Hespori) {
            return state
        }
        return autoReplant(player, patch, state, crop)
    }

    /**
     * Overgrown's replanting: if the bank holds what the crop is planted from, everything the crop
     * gives goes to the bank (with its experience) and the patch is planted again with
     * ultracompost. Otherwise the grown crop is left for the player.
     */
    private fun autoReplant(
        player: Player,
        patch: FarmingPatch,
        state: PatchState,
        crop: Crop,
    ): PatchState {
        val bank = bank(player)
        val plantItem = obj(crop.plantItem)
        if (bank.count(plantItem) < crop.seedsNeeded) {
            return state
        }
        var xp = 0.0
        if (state.plantXpPending) xp += crop.plantXp
        if (crop.needsCheck) xp += crop.checkXp
        val produce = objOrNull(crop.produce)
        var count = 0
        if (produce != null && crop.kind != PatchKind.Tree) {
            count = harvestCount(player, crop, state)
            xp += crop.harvestXp * if (crop.kind == PatchKind.Flower) 1 else count
        }
        if (produce != null && count > 0) {
            if (!player.invAdd(bank, produce, count, strict = false).success) {
                return state
            }
        }
        player.invDel(bank, plantItem, crop.seedsNeeded, strict = false)
        val multiplier = xpMods.get(player, stats.farming)
        player.statAdvance(stats.farming, xp * multiplier)
        if (crop.needsCheck) {
            eventBus.publish(FarmingEvents.Checked(player, patch, crop))
        }
        if (produce != null && count > 0) {
            eventBus.publish(FarmingEvents.Harvested(player, patch, crop, produce, count))
        }
        rollPet(player, crop)
        val replanted = planted(crop, compost = ULTRACOMPOST, now = FarmingClock.now())
        set(player, patch, replanted)
        eventBus.publish(FarmingEvents.Replanted(player, patch, crop))
        player.mes("Your ${crop.name.lowercase()} is harvested into your bank and planted again.")
        return replanted
    }

    /** How much a whole crop gives when it is all harvested at once. */
    private fun harvestCount(player: Player, crop: Crop, state: PatchState): Int {
        if (crop.kind == PatchKind.Flower) {
            return flowerAmount(player, crop)
        }
        if (!crop.kind.variableYield || crop.regrows) {
            return state.lives
        }
        val level = player.farmingLvl
        val save = FarmingModel.saveLifeChance(crop, level, magicSecateurs = false)
        var lives = state.lives
        var count = 0
        while (lives > 0 && count < MAX_AUTO_HARVEST) {
            count++
            if (random.randomDouble() >= save) lives--
        }
        return count
    }

    fun flowerAmount(player: Player, crop: Crop): Int {
        val level = player.farmingLvl
        return when (crop.key) {
            "woad" -> 3
            "limpwurt" -> 3 + random.of(level) / 10
            else -> 1
        }
    }

    /** A crop just planted: [compost] stays with it, and the planting experience waits. */
    fun planted(crop: Crop, compost: Int, now: Int): PatchState {
        if (crop.kind == PatchKind.Hespori) {
            // The isle's Hespori grows the moment it is planted.
            return PatchState(
                crop = FarmingCrops.index(crop),
                stage = crop.stages,
                status = CropStatus.Grown,
                lives = 1,
                compost = compost,
                plantXpPending = true,
                weeds = 0,
            )
        }
        return PatchState(
            crop = FarmingCrops.index(crop),
            compost = compost,
            plantXpPending = true,
            weeds = 0,
            nextAt = FarmingModel.nextGrowth(now, crop.minutes, FarmingSettings.growthMultiplier),
        )
    }

    fun rollPet(player: Player, crop: Crop) {
        if (crop.petChance > 0) {
            eventBus.publish(SkillingPetRoll(player, SkillingPet.Tangleroot, crop.petChance))
        }
    }

    /** Whether [player]'s Hespori is fully grown, ready to be woken. */
    fun hesporiGrown(player: Player): Boolean {
        val s = state(player, FarmingPatch.Hespori)
        return s.cropType?.kind == PatchKind.Hespori && s.status == CropStatus.Grown
    }

    /** Whether [player]'s Hespori lies defeated in its patch, waiting to be cleared. */
    fun hesporiDefeated(player: Player): Boolean {
        val s = state(player, FarmingPatch.Hespori)
        return s.cropType?.kind == PatchKind.Hespori && s.status == CropStatus.Dead
    }

    /**
     * [player]'s Hespori was defeated: it lies dead in the patch (the "Clear" picture) until it is
     * cleared with a spade for its experience and drops. A patch with nothing in it (the Echo is
     * fought on an emptied patch) gets a dead Hespori too.
     */
    fun defeatHespori(player: Player) {
        val patch = FarmingPatch.Hespori
        val s = state(player, patch)
        val crop = FarmingCrops.of(PatchKind.Hespori).first()
        val base = if (s.cropType?.kind == PatchKind.Hespori) s else planted(crop, 0, 0)
        set(player, patch, base.copy(status = CropStatus.Dead, plantXpPending = false, nextAt = 0))
    }

    /** Empties [player]'s Hespori patch (raked clear), losing any seed planted in it. */
    fun resetHespori(player: Player) {
        set(player, FarmingPatch.Hespori, PatchState().cleared())
    }

    fun bank(player: Player): Inventory = player.invMap.getOrPut(invTypes[invs.bank])

    /** Whether [id] is the base loc of one of the isle's farm pieces. */
    fun isFarmLoc(id: Int): Boolean =
        FarmingPatch.ofLoc(id) != null || id == FarmingLocs.compost_bin.id

    companion object {
        /** How often, in ticks, a player's crops are grown while they are online. */
        const val TICK_INTERVAL = 5

        const val ULTRACOMPOST = 3

        /** A safety cap on one automatic harvest. */
        private const val MAX_AUTO_HARVEST = 30

        /** Which allotment crops a grown flower protects (the Wiki's Flower patch page). */
        val FLOWER_PROTECTION: Map<String, Set<String>> =
            mapOf(
                "marigold" to setOf("potato", "onion", "tomato"),
                "rosemary" to setOf("cabbage"),
                "nasturtium" to setOf("watermelon"),
                "white_lily" to
                    setOf(
                        "potato",
                        "onion",
                        "cabbage",
                        "tomato",
                        "sweetcorn",
                        "strawberry",
                        "watermelon",
                        "snape_grass",
                    ),
            )
    }
}
