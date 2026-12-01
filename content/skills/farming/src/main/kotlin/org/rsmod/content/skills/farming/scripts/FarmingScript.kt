package org.rsmod.content.skills.farming.scripts

import org.rsmod.api.player.output.soundSynth
import org.rsmod.content.skills.farming.configs.FarmingSynths
import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLoc3
import org.rsmod.api.script.onOpLoc4
import org.rsmod.api.script.onOpLoc5
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.api.stats.levelmod.InvisibleLevels
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.farming.FarmingEvents
import org.rsmod.content.skills.farming.FarmingSettings
import org.rsmod.content.skills.farming.Farms
import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.configs.FarmingTimers
import org.rsmod.content.skills.farming.configs.PatchKind
import org.rsmod.content.skills.farming.configs.farming_objs
import org.rsmod.content.skills.farming.configs.farming_seqs
import org.rsmod.content.skills.farming.model.CropStatus
import org.rsmod.content.skills.farming.model.FarmingClock
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.content.skills.farming.model.FarmingModel
import org.rsmod.content.skills.farming.model.PatchState
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting.Companion.axeWoodcuttingAnim
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting.Companion.treeLevelReq
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting.Companion.treeLogs
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting.Companion.treeXp
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.enums.EnumTypeList
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.loc.UnpackedLocType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The isle's patches: raking, planting, compost, watering, curing and pruning, health checks,
 * harvesting, chopping and clearing. See `docs/isle_of_souls_farming_plan.md`.
 *
 * Each patch is a Farming Guild multiloc, so what a player clicks is one of the many locs the patch
 * can turn into (weeds, a seedling, a grown herb...). Every one of those is registered here and the
 * option's own name decides what happens; the patch itself is told apart by its base loc.
 */
class FarmingScript
@Inject
constructor(
    private val farms: Farms,
    private val locTypes: LocTypeList,
    private val objTypes: ObjTypeList,
    private val enumTypes: EnumTypeList,
    private val objRepo: ObjRepository,
    private val xpMods: XpModifiers,
    private val invisibleLvls: InvisibleLevels,
) : PluginScript() {
    private val o = farming_objs
    private val seqs = farming_seqs

    /** Players who logged in and still need their patch pictures sent again. */
    private val resend = WeakHashMap<Player, Boolean>()

    override fun ScriptContext.startup() {
        checkCropTable()
        val seen = HashSet<Int>()
        val bases = FarmingPatch.entries.map { it.loc } + FarmingLocs.compost_bin
        for (base in bases) {
            for (raw in locTypes[base].multiLoc) {
                val id = raw.toInt() and 0xFFFF
                if (id == 0xFFFF || !seen.add(id)) continue
                val child = locTypes[id] ?: continue
                register(child)
            }
        }
        onPlayerLogin {
            farms.refresh(player, redraw = true)
            resend[player] = true
            farms.keepTicking(player)
        }
        onPlayerSoftTimer(FarmingTimers.tick) {
            if (resend.remove(player) == true) {
                farms.resend(player)
            }
            if (!farms.refresh(player)) {
                player.clearSoftTimer(FarmingTimers.tick)
            }
        }
    }

    private fun checkCropTable() {
        val missing =
            FarmingCrops.all
                .flatMap {
                    listOfNotNull(
                        it.seed,
                        it.plantItem,
                        it.seedling,
                        it.wateredSeedling,
                        it.produce,
                    ) + it.payment.map { p -> p.first }
                }
                .filter { farms.objOrNull(it) == null }
        check(missing.isEmpty()) { "Farming crops name objs the cache does not have: $missing" }
    }

    private fun ScriptContext.register(child: UnpackedLocType) {
        for ((index, name) in child.op.withIndex()) {
            if (name == null) continue
            when (index) {
                0 -> onOpLoc1(child) { op(it.loc, it.type, 0) }
                1 -> onOpLoc2(child) { op(it.loc, it.type, 1) }
                2 -> onOpLoc3(child) { op(it.loc, it.type, 2) }
                3 -> onOpLoc4(child) { op(it.loc, it.type, 3) }
                4 -> onOpLoc5(child) { op(it.loc, it.type, 4) }
            }
        }
        onOpLocU(child) { useOn(it.loc, it.objType) }
    }

    // region dispatch

    private suspend fun ProtectedAccess.op(loc: BoundLocInfo, vis: UnpackedLocType, index: Int) {
        val name = vis.op.getOrNull(index)?.lowercase() ?: return
        if (loc.id == FarmingLocs.compost_bin.id) {
            binOp(name)
            return
        }
        val patch = FarmingPatch.ofLoc(loc.id)
        if (patch == null) {
            mes("Nothing interesting happens.")
            return
        }
        farms.refresh(player)
        when {
            name == "rake" -> rake(patch)
            name == "inspect" -> inspect(patch)
            name == "guide" -> mes("Use seeds, compost and tools on the patch to farm it.")
            name == "clear" && patch.kind == PatchKind.Hespori -> clearHespori(patch)
            name == "clear" -> clear(patch, confirm = false)
            name == "cure" -> cure(patch)
            name == "prune" -> prune(patch)
            name == "check-health" -> checkHealth(patch)
            name == "chop down" || name == "chop-down" || name == "chop" -> chop(loc, patch)
            name == "harvest" && patch.kind == PatchKind.Hespori -> hespori()
            name.startsWith("pick") || name == "harvest" -> harvest(patch)
        }
    }

    private suspend fun ProtectedAccess.useOn(loc: BoundLocInfo, item: UnpackedObjType) {
        if (loc.id == FarmingLocs.compost_bin.id) {
            binUse(item)
            return
        }
        val patch = FarmingPatch.ofLoc(loc.id)
        if (patch == null) {
            mes("Nothing interesting happens.")
            return
        }
        farms.refresh(player)
        val name = item.internalName
        when {
            item.id == o.rake.id -> rake(patch)
            item.id == o.spade.id &&
                farms.hesporiGrown(player) &&
                patch.kind == PatchKind.Hespori -> hespori()
            item.id == o.spade.id && patch.kind == PatchKind.Hespori -> clearHespori(patch)
            item.id == o.spade.id -> clear(patch, confirm = true)
            item.id == o.secateurs.id || item.id == o.magic_secateurs.id -> prune(patch)
            item.id == o.plant_cure.id -> cure(patch)
            item.id == o.compost.id -> compost(patch, item, 1)
            item.id == o.supercompost.id -> compost(patch, item, 2)
            item.id == o.ultracompost.id -> compost(patch, item, 3)
            o.watering_cans.any { it.id == item.id } -> water(patch, item)
            item.id == o.plant_pot_empty.id -> fillPots(patch)
            else -> {
                val crops = FarmingCrops.all
                val planted = crops.firstOrNull { it.plantItem == name && it.kind == patch.kind }
                when {
                    planted != null -> plant(patch, planted, item)
                    crops.any { it.seed == name && it.kind.fromSapling } ->
                        mes("This seed needs to grow into a sapling in a plant pot first.")
                    crops.any { it.plantItem == name } ->
                        mes("You can't plant that in this ${patch.kind.noun}.")
                    else -> mes("Nothing interesting happens.")
                }
            }
        }
    }

    // endregion

    // region weeding, planting and looking after

    private suspend fun ProtectedAccess.rake(patch: FarmingPatch) {
        var s = farms.state(player, patch)
        if (!s.empty || s.weeds == 0) {
            mes("This ${patch.kind.noun} doesn't need weeding right now.")
            return
        }
        if (!has(o.rake)) {
            mes("You need a rake to weed a farming patch.")
            return
        }
        while (true) {
            anim(seqs.rake)
            soundSynth(FarmingSynths.rake)
            delay(RAKE_TICKS)
            s = farms.state(player, patch)
            if (!s.empty || s.weeds == 0) {
                return
            }
            val weeds = s.weeds - 1
            val next = if (weeds < PatchState.MAX_WEEDS) FarmingClock.now() + WEED_REGROW else 0
            farms.set(player, patch, s.copy(weeds = weeds, nextAt = next))
            invAddOrDrop(objRepo, o.weeds)
            xp(RAKE_XP)
            publish(FarmingEvents.Raked(player, patch))
            if (weeds == 0) {
                resetAnim()
                mes("The ${patch.kind.noun} is now fully raked.")
                return
            }
        }
    }

    private suspend fun ProtectedAccess.plant(patch: FarmingPatch, crop: Crop, item: ObjType) {
        val s = farms.state(player, patch)
        if (!s.empty) {
            mes("You can only plant in an empty ${patch.kind.noun}.")
            return
        }
        if (s.weeds > 0) {
            mes("This ${patch.kind.noun} needs weeding first.")
            return
        }
        if (stat(stats.farming) < crop.level) {
            mes("You need a Farming level of ${crop.level} to plant that.")
            return
        }
        val tool = if (patch.kind.fromSapling) o.spade else o.seed_dibber
        if (!has(tool)) {
            mes(
                if (patch.kind.fromSapling) "You need a spade to plant a sapling."
                else "You need a seed dibber to plant seeds."
            )
            return
        }
        if (invTotal(inv, item) < crop.seedsNeeded) {
            mes("You need ${crop.seedsNeeded} seeds to plant this ${patch.kind.noun}.")
            return
        }
        anim(if (patch.kind.fromSapling) seqs.dig else seqs.dibber)
        soundSynth(if (patch.kind.fromSapling) FarmingSynths.dig else FarmingSynths.plant)
        delay(PLANT_TICKS)
        val now = farms.state(player, patch)
        if (!now.empty || now.weeds > 0 || invTotal(inv, item) < crop.seedsNeeded) {
            return
        }
        val use = FarmingEvents.SeedUse(player, crop)
        publish(use)
        if (use.consume) {
            invDel(inv, item, crop.seedsNeeded)
        }
        var planted = farms.planted(crop, now.compost, FarmingClock.now())
        if (crop.kind == PatchKind.Hespori) {
            // The Hespori is fully grown at once, so its planting experience comes now.
            xp(crop.plantXp)
            planted = planted.copy(plantXpPending = false)
        }
        farms.set(player, patch, planted)
        val seed = objTypes[item].name.lowercase()
        mes(
            if (crop.kind == PatchKind.Hespori)
                "You plant the $seed. It grows into a Hespori at once!"
            else "You plant ${article(seed)} in the ${patch.kind.noun}."
        )
        if (!use.consume) {
            mes("You manage to keep hold of your ${if (crop.seedsNeeded > 1) "seeds" else seed}.")
        }
        publish(FarmingEvents.Planted(player, patch, crop))
    }

    private suspend fun ProtectedAccess.compost(patch: FarmingPatch, bucket: ObjType, tier: Int) {
        val s = farms.state(player, patch)
        if (!s.empty) {
            mes("The ${patch.kind.noun} must be empty for you to treat it with compost.")
            return
        }
        if (s.weeds > 0) {
            mes("This ${patch.kind.noun} needs weeding first.")
            return
        }
        if (s.compost > 0) {
            mes(
                "This ${patch.kind.noun} has already been treated with ${COMPOST_NAMES[s.compost]}."
            )
            return
        }
        anim(seqs.pour)
        soundSynth(FarmingSynths.compost)
        delay(2)
        if (
            farms.state(player, patch).compost > 0 || !invReplace(inv, bucket, 1, o.bucket).success
        ) {
            return
        }
        farms.set(player, patch, s.copy(compost = tier))
        xp(COMPOST_XP[tier])
        mes("You treat the ${patch.kind.noun} with ${COMPOST_NAMES[tier]}.")
        publish(FarmingEvents.Composted(player, patch, tier))
    }

    private suspend fun ProtectedAccess.water(patch: FarmingPatch, can: UnpackedObjType) {
        val s = farms.state(player, patch)
        val crop = s.cropType
        if (crop == null || !patch.kind.waterable) {
            mes("This patch doesn't need watering.")
            return
        }
        if (s.status != CropStatus.Growing || s.stage >= crop.stages || s.watered) {
            mes("This patch doesn't need watering.")
            return
        }
        val level = o.watering_cans.indexOfFirst { it.id == can.id }
        if (level <= 0) {
            mes("Your watering can is empty.")
            return
        }
        anim(seqs.water)
        delay(2)
        if (!invReplace(inv, can, 1, o.watering_cans[level - 1]).success) {
            return
        }
        farms.set(player, patch, farms.state(player, patch).copy(watered = true))
        mes("You water the ${crop.name.lowercase()}.")
        publish(FarmingEvents.Watered(player, patch, crop))
    }

    private suspend fun ProtectedAccess.cure(patch: FarmingPatch) {
        val s = farms.state(player, patch)
        val crop = s.cropType
        if (crop == null || s.status != CropStatus.Diseased) {
            mes("This patch doesn't need curing.")
            return
        }
        if (patch.kind.pruned) {
            mes("You need to prune the diseased leaves with a pair of secateurs.")
            return
        }
        if (!has(o.plant_cure)) {
            mes("You need a plant cure to cure diseased crops.")
            return
        }
        anim(seqs.cure)
        delay(3)
        if (!invReplace(inv, o.plant_cure, 1, o.vial).success) {
            return
        }
        restore(patch, crop)
        mes("You treat the ${crop.name.lowercase()} with the plant cure. It is restored to health.")
    }

    private suspend fun ProtectedAccess.prune(patch: FarmingPatch) {
        val s = farms.state(player, patch)
        val crop = s.cropType
        if (crop == null || s.status != CropStatus.Diseased || !patch.kind.pruned) {
            mes("This patch doesn't need pruning.")
            return
        }
        if (!has(o.secateurs) && !has(o.magic_secateurs)) {
            mes("You need a pair of secateurs to prune the tree.")
            return
        }
        anim(seqs.prune)
        soundSynth(FarmingSynths.prune)
        delay(3)
        restore(patch, crop)
        mes("You prune the ${crop.name.lowercase()} tree. It is restored to health.")
    }

    private fun ProtectedAccess.restore(patch: FarmingPatch, crop: Crop) {
        val s = farms.state(player, patch)
        if (s.status != CropStatus.Diseased) return
        val next =
            FarmingModel.nextGrowth(
                FarmingClock.now(),
                crop.minutes,
                FarmingSettings.growthMultiplier,
            )
        farms.set(player, patch, s.copy(status = CropStatus.Growing, nextAt = next))
        publish(FarmingEvents.Cured(player, patch, crop))
    }

    private suspend fun ProtectedAccess.clear(patch: FarmingPatch, confirm: Boolean) {
        val s = farms.state(player, patch)
        val crop = s.cropType
        if (crop == null) {
            if (s.weeds > 0) mes("This ${patch.kind.noun} needs weeding first.")
            else mes("There is nothing to clear in this ${patch.kind.noun}.")
            return
        }
        if (!has(o.spade)) {
            mes("You need a spade to do that.")
            return
        }
        val finished = s.status == CropStatus.Dead || s.stump || s.status == CropStatus.Grown
        if (confirm && !finished) {
            val yes =
                startDialogueChoice(
                    "Are you sure you want to dig up this ${patch.kind.noun}?",
                    "Yes, I want to clear it for new crops.",
                    "No, I want to leave it as it is.",
                )
            if (!yes) return
        }
        anim(seqs.dig)
        soundSynth(FarmingSynths.dig)
        delay(CLEAR_TICKS)
        val now = farms.state(player, patch)
        if (now.empty) return
        if (now.plantXpPending && now.status == CropStatus.Dead) {
            xp(crop.plantXp)
        }
        farms.set(player, patch, now.cleared())
        resetAnim()
        mes("You have successfully cleared this patch for new crops.")
    }

    private suspend fun ProtectedAccess.startDialogueChoice(
        title: String,
        yes: String,
        no: String,
    ): Boolean {
        var answer = false
        startDialogue { answer = choice2(yes, true, no, false, title = title) }
        return answer
    }

    private fun ProtectedAccess.inspect(patch: FarmingPatch) {
        val s = farms.state(player, patch)
        val crop = s.cropType
        val noun = patch.kind.noun
        val soil =
            if (s.compost > 0) " The soil has been treated with ${COMPOST_NAMES[s.compost]}."
            else ""
        val text =
            when {
                crop == null && s.weeds > 0 -> "This is ${article(noun)}. It needs weeding."
                crop == null -> "This is ${article(noun)}. It is empty and ready for planting."
                s.status == CropStatus.Dead -> "The ${crop.name.lowercase()} has died."
                s.status == CropStatus.Diseased ->
                    "The ${crop.name.lowercase()} is diseased and needs " +
                        (if (patch.kind.pruned) "pruning." else "a plant cure.")
                s.stump -> "The ${crop.name.lowercase()} tree has been chopped down to a stump."
                s.status == CropStatus.Grown && crop.needsCheck && !s.checked ->
                    "The ${crop.name.lowercase()} is fully grown. Check its health."
                s.status == CropStatus.Grown -> "The ${crop.name.lowercase()} is fully grown."
                else ->
                    "The ${crop.name.lowercase()} is growing (stage ${s.stage + 1} of ${crop.stages})."
            }
        val guarded =
            when {
                crop == null -> ""
                s.protected -> " A gardener is looking after it."
                farms.flowerProtecting(player, patch) -> " The flowers nearby keep it from disease."
                else -> ""
            }
        mes(text + soil + guarded)
    }

    // endregion

    // region harvesting

    private suspend fun ProtectedAccess.checkHealth(patch: FarmingPatch) {
        val s = farms.state(player, patch)
        val crop = s.cropType ?: return
        if (s.status != CropStatus.Grown || !crop.needsCheck || s.checked) {
            return
        }
        anim(seqs.take)
        delay(2)
        val now = farms.state(player, patch)
        if (now.checked) return
        var xp = crop.checkXp
        if (now.plantXpPending) xp += crop.plantXp
        val lives = FarmingModel.startingLives(crop, now.compost)
        farms.set(player, patch, now.copy(checked = true, plantXpPending = false, lives = lives))
        xp(xp)
        mes(
            "You examine the ${crop.name.lowercase()} for signs of disease and find that it is in " +
                "perfect health."
        )
        publish(FarmingEvents.Checked(player, patch, crop))
        farms.rollPet(player, crop)
    }

    private suspend fun ProtectedAccess.harvest(patch: FarmingPatch) {
        var s = farms.state(player, patch)
        val crop = s.cropType ?: return
        if (s.status != CropStatus.Grown || s.stump) return
        if (crop.needsCheck && !s.checked) {
            mes("You should check the health of the ${crop.name.lowercase()} first.")
            return
        }
        if (crop.kind == PatchKind.Allotment && !has(o.spade)) {
            mes("You need a spade to harvest your crops.")
            return
        }
        val produce = farms.objOrNull(crop.produce) ?: return
        val level = stat(stats.farming)
        val secateurs = has(o.magic_secateurs)
        var picked = 0
        while (true) {
            if (
                inv.isFull() && invTotal(inv, produce) == 0 || inv.isFull() && !produce.isStackable
            ) {
                mes("You don't have enough inventory space.")
                break
            }
            anim(pickAnim(crop))
            soundSynth(if (crop.kind == PatchKind.Allotment) FarmingSynths.dig else FarmingSynths.pick)
            delay(PICK_TICKS)
            s = farms.state(player, patch)
            if (s.cropType != crop || s.status != CropStatus.Grown || s.lives <= 0) break
            val amount = if (crop.kind == PatchKind.Flower) farms.flowerAmount(player, crop) else 1
            if (!invAdd(inv, produce, amount).success) break
            picked += amount
            xp(crop.harvestXp * if (crop.kind == PatchKind.Flower) 1 else amount)
            publish(FarmingEvents.Harvested(player, patch, crop, produce, amount))
            val save = FarmingModel.saveLifeChance(crop, level, secateurs)
            val kept = crop.kind.variableYield && random.randomDouble() < save
            var lives = if (kept) s.lives else s.lives - 1
            if (crop.kind == PatchKind.Flower) lives = 0
            if (lives > 0) {
                var next = s.copy(lives = lives)
                if (crop.regrows && next.nextAt == 0) {
                    next = next.copy(nextAt = regrowAt(crop))
                }
                farms.set(player, patch, next)
                continue
            }
            finishHarvest(patch, crop, s)
            break
        }
        resetAnim()
        if (picked > 0) {
            publish(FarmingEvents.HarvestDone(player, patch, crop, picked))
            farms.rollPet(player, crop)
        }
    }

    private fun ProtectedAccess.finishHarvest(patch: FarmingPatch, crop: Crop, s: PatchState) {
        when {
            crop.regrows -> {
                val next = if (s.nextAt == 0) regrowAt(crop) else s.nextAt
                farms.set(player, patch, s.copy(lives = 0, nextAt = next))
            }
            crop.kind == PatchKind.Celastrus -> {
                if (s.plantXpPending) xp(crop.plantXp)
                farms.set(player, patch, s.copy(lives = 0, plantXpPending = false))
            }
            else -> {
                if (s.plantXpPending) xp(crop.plantXp)
                farms.set(player, patch, s.cleared())
                mes("The ${patch.kind.noun} is now empty.")
            }
        }
    }

    private fun regrowAt(crop: Crop): Int =
        FarmingModel.nextGrowth(
            FarmingClock.now(),
            crop.regrowMinutes,
            FarmingSettings.growthMultiplier,
        )

    private fun pickAnim(crop: Crop) =
        when (crop.kind) {
            PatchKind.Allotment -> seqs.dig
            PatchKind.Flower -> seqs.pick_flower
            PatchKind.FruitTree,
            PatchKind.Celastrus -> seqs.pick_high
            else -> seqs.pick_low
        }

    /** The trees a patch's crop is chopped like: the normal tree with the same logs. */
    private val templateTrees: Map<String, UnpackedLocType> by lazy {
        val names =
            mapOf(
                "oak" to "oaktree",
                "willow" to "willowtree",
                "maple" to "mapletree",
                "yew" to "yewtree",
                "magic" to "magictree",
            )
        names
            .mapNotNull { (crop, loc) ->
                locTypes.values.firstOrNull { it.internalName == loc }?.let { crop to it }
            }
            .toMap()
    }

    private suspend fun ProtectedAccess.chop(loc: BoundLocInfo, patch: FarmingPatch) {
        val s = farms.state(player, patch)
        val crop = s.cropType ?: return
        if (s.status != CropStatus.Grown || s.stump) return
        if (crop.kind != PatchKind.Tree) {
            // A fruit tree with no fruit, or a celastrus with no bark, comes down in one go.
            anim(seqs.dig)
            delay(3)
            val now = farms.state(player, patch)
            if (now.cropType != crop || now.stump) return
            val next =
                if (crop.kind == PatchKind.FruitTree)
                    FarmingModel.nextGrowth(
                        FarmingClock.now(),
                        crop.minutes,
                        FarmingSettings.growthMultiplier,
                    )
                else 0
            farms.set(player, patch, now.copy(stump = true, nextAt = next))
            mes("You chop down the ${crop.name.lowercase()} tree.")
            return
        }
        val template = templateTrees[crop.key] ?: return
        if (stat(stats.woodcutting) < template.treeLevelReq) {
            mes("You need a Woodcutting level of ${template.treeLevelReq} to chop down this tree.")
            return
        }
        val logs = objTypes[template.treeLogs]
        while (true) {
            val axe = Woodcutting.findAxe(player, objTypes)
            if (axe == null) {
                mes("You need an axe to chop down this tree.")
                return
            }
            if (inv.isFull()) {
                mes("Your inventory is too full to hold any more ${logs.name.lowercase()}.")
                return
            }
            anim(objTypes[axe].axeWoodcuttingAnim)
            delay(CHOP_TICKS)
            val now = farms.state(player, patch)
            if (now.cropType != crop || now.stump || now.status != CropStatus.Grown) return
            val (low, high) = Woodcutting.cutSuccessRates(template, axe, enumTypes)
            val roll =
                Woodcutting.CutRoll(
                    player,
                    loc,
                    statRandom(stats.woodcutting, low, high, invisibleLvls),
                )
            roll.logs = logs
            publish(roll)
            if (!roll.success) continue
            val given = roll.product ?: logs
            if (!roll.consume) {
                if (!roll.bank || !invAdd(bank, given, roll.productCount).success) {
                    invAdd(inv, given, roll.productCount)
                }
            }
            statAdvance(stats.woodcutting, template.treeXp * xpMods.get(player, stats.woodcutting))
            publish(Woodcutting.CutLogs(player, loc, logs))
            publish(FarmingEvents.Harvested(player, patch, crop, logs, 1))
            if (random.of(STUMP_ODDS) == 0) {
                val next =
                    FarmingModel.nextGrowth(
                        FarmingClock.now(),
                        crop.minutes,
                        FarmingSettings.growthMultiplier,
                    )
                farms.set(player, patch, now.copy(stump = true, nextAt = next))
                resetAnim()
                mes("You chop down the ${crop.name.lowercase()} tree.")
                return
            }
        }
    }

    /** Digging at the grown Hespori wakes it: whoever runs the fight takes it from there. */
    private suspend fun ProtectedAccess.hespori() {
        if (!farms.hesporiGrown(player)) {
            return
        }
        if (!has(o.spade)) {
            mes("You need a spade to harvest the Hespori.")
            return
        }
        anim(seqs.dig)
        soundSynth(FarmingSynths.hespori_harvest)
        delay(1)
        resetAnim()
        if (!farms.hesporiGrown(player)) {
            return
        }
        val wake = FarmingEvents.HesporiWake(player)
        publish(wake)
        if (!wake.woken) {
            mes("The Hespori is fully grown, but it is not ready to be fought yet.")
        }
    }

    /**
     * Clearing the defeated Hespori with a spade: the patch is emptied, the Wiki's 12,600 Farming
     * experience is given, and its drops come from whoever ran the fight
     * ([FarmingEvents.HesporiCleared]). A Hespori that is not dead is dug up as any crop would be.
     */
    private suspend fun ProtectedAccess.clearHespori(patch: FarmingPatch) {
        if (!farms.hesporiDefeated(player)) {
            clear(patch, confirm = true)
            return
        }
        val crop = farms.state(player, patch).cropType ?: return
        if (!has(o.spade)) {
            mes("You need a spade to do that.")
            return
        }
        anim(seqs.dig)
        soundSynth(FarmingSynths.dig)
        delay(CLEAR_TICKS)
        resetAnim()
        if (!farms.hesporiDefeated(player)) {
            return
        }
        farms.set(player, patch, farms.state(player, patch).cleared())
        xp(crop.harvestXp)
        mes("You dig up the remains of the Hespori and find its seeds.")
        publish(FarmingEvents.HesporiCleared(player))
        farms.rollPet(player, crop)
    }

    // endregion

    // region compost bin

    private suspend fun ProtectedAccess.binOp(name: String) {
        farms.refresh(player)
        when (name) {
            "open" -> openBin()
            "take" -> takeCompost()
            "dump" -> dumpBin()
        }
    }

    private suspend fun ProtectedAccess.binUse(item: UnpackedObjType) {
        farms.refresh(player)
        val bin = farms.bin(player)
        when {
            item.id == o.bucket.id -> takeCompost()
            o.compost_potions.any { it.id == item.id } -> compostPotion(item)
            item.id == o.volcanic_ash.id -> volcanicAsh()
            else -> {
                val tier =
                    compostTier(item.internalName)
                        ?: run {
                            mes("You can't compost that.")
                            return
                        }
                fillBin(item, tier, bin)
            }
        }
    }

    private suspend fun ProtectedAccess.fillBin(
        item: UnpackedObjType,
        tier: Int,
        bin: org.rsmod.content.skills.farming.model.CompostBin,
    ) {
        if (bin.phase != BinPhase.Empty && bin.phase != BinPhase.Filling) {
            mes("The compost bin is not ready for more.")
            return
        }
        val held = invTotal(inv, item)
        val room = BIN_CAPACITY - bin.count
        val amount = minOf(held, room)
        if (amount <= 0) return
        anim(seqs.take)
        soundSynth(FarmingSynths.fill_bin)
        delay(2)
        if (!invDel(inv, item, amount).success) return
        val mixed = if (bin.phase == BinPhase.Empty) tier else minOf(bin.tier, tier)
        var next = bin.copy(tier = mixed, phase = BinPhase.Filling, count = bin.count + amount)
        if (next.count >= BIN_CAPACITY) {
            next = next.close(FarmingClock.now())
            mes("The compost bin is full. You close the lid and the contents start to rot.")
        } else {
            mes("You put ${if (amount == 1) "an item" else "$amount items"} into the compost bin.")
        }
        farms.setBin(player, next)
    }

    private fun ProtectedAccess.openBin() {
        val bin = farms.bin(player)
        if (bin.phase == BinPhase.Rotting) {
            mes("The compost is still rotting.")
            return
        }
        if (bin.phase != BinPhase.Rotted) return
        farms.setBin(player, bin.copy(phase = BinPhase.Open))
        mes("You open the compost bin.")
    }

    private suspend fun ProtectedAccess.takeCompost() {
        while (true) {
            val bin = farms.bin(player)
            if (bin.phase != BinPhase.Open || bin.count <= 0) return
            if (!has(o.bucket)) {
                mes("You need an empty bucket to take compost out of the bin.")
                return
            }
            anim(seqs.take)
            soundSynth(FarmingSynths.bin_take)
            delay(2)
            val now = farms.bin(player)
            if (now.phase != BinPhase.Open || now.count <= 0) return
            val bucket =
                when (now.tier) {
                    BIN_SUPER -> o.supercompost
                    BIN_ULTRA -> o.ultracompost
                    else -> o.compost
                }
            if (!invReplace(inv, o.bucket, 1, bucket).success) return
            val left = now.count - 1
            farms.setBin(
                player,
                if (left == 0) org.rsmod.content.skills.farming.model.CompostBin()
                else now.copy(count = left),
            )
            xp(BIN_TAKE_XP[now.tier.coerceIn(1, 3)])
            publish(FarmingEvents.CompostTaken(player, now.tier))
            if (left == 0) {
                mes("The compost bin is now empty.")
                return
            }
        }
    }

    private suspend fun ProtectedAccess.dumpBin() {
        val bin = farms.bin(player)
        if (bin.phase == BinPhase.Empty) return
        val yes =
            startDialogueChoice(
                "Dump the contents of the compost bin?",
                "Yes, throw it all away.",
                "No, keep it.",
            )
        if (!yes) return
        farms.setBin(player, org.rsmod.content.skills.farming.model.CompostBin())
        mes("You empty the compost bin.")
    }

    private fun ProtectedAccess.compostPotion(potion: UnpackedObjType) {
        val bin = farms.bin(player)
        if (
            bin.tier != BIN_COMPOST || (bin.phase != BinPhase.Rotted && bin.phase != BinPhase.Open)
        ) {
            mes("You can only use a compost potion on a bin of compost.")
            return
        }
        val dose = o.compost_potions.indexOfFirst { it.id == potion.id }
        val replacement = if (dose == 0) o.vial else o.compost_potions[dose - 1]
        if (!invReplace(inv, potion, 1, replacement).success) return
        farms.setBin(player, bin.copy(tier = BIN_SUPER))
        mes("You pour some compost potion into the bin. The compost turns into supercompost.")
    }

    private fun ProtectedAccess.volcanicAsh() {
        val bin = farms.bin(player)
        if (bin.tier != BIN_SUPER || bin.phase != BinPhase.Open) {
            mes("You can only add volcanic ash to an open bin of supercompost.")
            return
        }
        val needed = (bin.count * ASH_PER_15 + 14) / 15
        if (invTotal(inv, o.volcanic_ash) < needed) {
            mes("You need $needed volcanic ash to turn this supercompost into ultracompost.")
            return
        }
        if (!invDel(inv, o.volcanic_ash, needed).success) return
        farms.setBin(player, bin.copy(tier = BIN_ULTRA))
        mes("You mix the volcanic ash into the supercompost. It becomes ultracompost.")
    }

    /** What an item rots into in the bin: 1 compost, 2 supercompost, or null for nothing. */
    private fun compostTier(internal: String?): Int? {
        internal ?: return null
        if (internal == "weeds") return BIN_COMPOST
        val crop = FarmingCrops.all.firstOrNull { it.produce == internal } ?: return null
        return when {
            crop.kind == PatchKind.Flower || crop.kind == PatchKind.Tree -> null
            crop.kind == PatchKind.Celastrus || crop.kind == PatchKind.Cactus -> BIN_SUPER
            crop.level >= SUPER_LEVEL -> BIN_SUPER
            else -> BIN_COMPOST
        }
    }

    // endregion

    // region plant pots

    private suspend fun ProtectedAccess.fillPots(patch: FarmingPatch) {
        val s = farms.state(player, patch)
        if (!s.empty || s.weeds > 0) {
            mes("You need a weeded, empty patch to fill a plant pot with soil.")
            return
        }
        if (!has(o.gardening_trowel)) {
            mes("You need a gardening trowel to fill a plant pot with soil.")
            return
        }
        while (invTotal(inv, o.plant_pot_empty) > 0) {
            anim(seqs.fill_pot)
            delay(2)
            if (!invReplace(inv, o.plant_pot_empty, 1, o.plant_pot_filled).success) return
            spam("You fill the plant pot with soil.")
        }
    }

    // endregion

    private fun ProtectedAccess.has(obj: ObjType): Boolean = obj in inv || obj in player.worn

    private fun ProtectedAccess.xp(amount: Double) {
        if (amount > 0.0) {
            statAdvance(stats.farming, amount * xpMods.get(player, stats.farming))
        }
    }

    private fun article(noun: String): String =
        if (noun.firstOrNull()?.lowercaseChar() in VOWELS) "an $noun" else "a $noun"

    private companion object {
        const val RAKE_TICKS = 4
        const val PLANT_TICKS = 3
        const val PICK_TICKS = 3
        const val CLEAR_TICKS = 5
        const val CHOP_TICKS = 4
        const val RAKE_XP = 4.0

        /** Weeds start coming back five minutes after the last raking. */
        const val WEED_REGROW = FarmingModel.WEED_SECONDS

        /** A farmed tree comes down to a stump on about one log in eight. */
        const val STUMP_ODDS = 8

        val COMPOST_NAMES = arrayOf("", "compost", "supercompost", "ultracompost")
        val COMPOST_XP = doubleArrayOf(0.0, 18.0, 26.0, 36.0)
        val BIN_TAKE_XP = doubleArrayOf(0.0, 4.5, 8.5, 10.0)

        const val BIN_CAPACITY = org.rsmod.content.skills.farming.model.CompostBin.CAPACITY
        const val BIN_COMPOST = org.rsmod.content.skills.farming.model.CompostBin.COMPOST
        const val BIN_SUPER = org.rsmod.content.skills.farming.model.CompostBin.SUPER
        const val BIN_ULTRA = org.rsmod.content.skills.farming.model.CompostBin.ULTRA

        /** The Wiki: 25 volcanic ash turn 15 buckets of supercompost into ultracompost. */
        const val ASH_PER_15 = 25

        /** Produce of crops from this level up rots into supercompost. */
        const val SUPER_LEVEL = 32

        val VOWELS = setOf('a', 'e', 'i', 'o', 'u')
    }
}

private typealias BinPhase = org.rsmod.content.skills.farming.model.CompostBin.Phase
