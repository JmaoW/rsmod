package org.rsmod.content.skills.farming.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.config.refs.stats
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onApNpc2
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc2
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.script.onOpNpcU
import org.rsmod.content.skills.farming.FarmingEvents
import org.rsmod.content.skills.farming.Farms
import org.rsmod.content.skills.farming.configs.Crop
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.configs.farming_locs
import org.rsmod.content.skills.farming.configs.farming_npcs
import org.rsmod.content.skills.farming.configs.farming_objs
import org.rsmod.content.skills.farming.configs.farming_seqs
import org.rsmod.content.skills.farming.model.CropStatus
import org.rsmod.content.skills.farming.model.FarmingClock
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.game.entity.Npc
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Plant pots and saplings, the tool leprechaun, the gardener who looks after crops, and the
 * `::farmkit` and `::farmgrow` dev commands.
 *
 * A tree seed goes into a filled plant pot (with a gardening trowel carried) and becomes a
 * seedling; watering the seedling turns it into a sapling at once, where the Wiki has it wait.
 */
class FarmingHelpers @Inject constructor(private val farms: Farms) : PluginScript() {
    private val o = farming_objs

    override fun ScriptContext.startup() {
        for (crop in FarmingCrops.all.filter { it.kind.fromSapling }) {
            val seed = farms.obj(crop.seed)
            val seedling = farms.obj(crop.seedling ?: continue)
            onOpHeldU(seed, o.plant_pot_filled) { sow(crop, seed, seedling) }
            for (can in o.watering_cans.drop(1)) {
                onOpHeldU(can, seedling) { waterSeedling(crop, it.first, seedling) }
            }
        }

        for (can in o.watering_cans.dropLast(1)) {
            onOpLocU(farming_locs.fountain, can) { fillCan(it.objType) }
        }
        onOpLocU(farming_locs.fountain, o.bucket) { fillBuckets() }

        onOpNpc1(farming_npcs.tool_leprechaun) { talkToLeprechaun(it.npc) }
        onOpNpc3(farming_npcs.tool_leprechaun) {
            mes("The leprechaun can't store tools here, but he will note your produce.")
        }
        onOpNpcU(farming_npcs.tool_leprechaun) { note(it.objType) }

        onOpNpc1(GARDENER) { talkToGardener(it.npc) }
        onOpNpc2(GARDENER) { pay(it.npc) }
        onApNpc2(GARDENER) { apRange(-1) }

        onCommand("farmkit") {
            modLevel = modlevels.admin
            desc = "Give farming tools, seeds and saplings"
            cheat {
                val kit =
                    listOf(
                        o.rake to 1,
                        o.seed_dibber to 1,
                        o.spade to 1,
                        o.gardening_trowel to 1,
                        o.secateurs to 1,
                        o.watering_can_8 to 1,
                        o.compost to 5,
                        o.supercompost to 5,
                        o.ultracompost to 5,
                        o.plant_cure to 3,
                        o.plant_pot_empty to 5,
                        o.bucket to 5,
                    )
                for ((obj, count) in kit) {
                    player.invAdd(player.inv, obj, count, strict = false)
                }
                for (name in KIT_SEEDS) {
                    farms.objOrNull(name)?.let { player.invAdd(player.inv, it, 10, strict = false) }
                }
                player.mes("Gave the farming kit.")
            }
        }

        onCommand("farmgrow") {
            modLevel = modlevels.admin
            desc = "Finish growing every one of your crops"
            cheat {
                for (patch in FarmingPatch.entries) {
                    val s = farms.state(player, patch)
                    val crop = s.cropType ?: continue
                    if (s.status == CropStatus.Grown || s.status == CropStatus.Dead) continue
                    // Move the patch one stage short of grown and make it due now.
                    val stage = (crop.stages - 1).coerceAtLeast(0)
                    farms.set(
                        player,
                        patch,
                        s.copy(
                            stage = stage,
                            status = CropStatus.Growing,
                            nextAt = FarmingClock.now(),
                        ),
                    )
                }
                farms.refresh(player)
                player.mes("Your crops have grown.")
            }
        }
    }

    // region plant pots

    private suspend fun ProtectedAccess.sow(
        crop: Crop,
        seed: UnpackedObjType,
        seedling: UnpackedObjType,
    ) {
        if (!has(o.gardening_trowel)) {
            mes("You need a gardening trowel to sow a seed in a plant pot.")
            return
        }
        if (stat(stats.farming) < crop.level) {
            mes("You need a Farming level of ${crop.level} to plant that.")
            return
        }
        anim(farming_seqs.fill_pot)
        delay(1)
        if (invTotal(inv, seed) < 1 || invTotal(inv, o.plant_pot_filled) < 1) return
        invDel(inv, seed, 1)
        invReplace(inv, o.plant_pot_filled, 1, seedling)
        spam("You sow ${article(seed.name.lowercase())} in the plant pot.")
        spam("It needs watering before it will grow.")
        publish(FarmingEvents.Sapling(player, crop, grown = false))
    }

    private suspend fun ProtectedAccess.waterSeedling(
        crop: Crop,
        can: UnpackedObjType,
        seedling: UnpackedObjType,
    ) {
        val level = o.watering_cans.indexOfFirst { it.id == can.id }
        if (level <= 0) {
            mes("Your watering can is empty.")
            return
        }
        anim(farming_seqs.water)
        delay(2)
        val sapling = farms.obj(crop.plantItem)
        if (!invReplace(inv, can, 1, o.watering_cans[level - 1]).success) return
        if (!invReplace(inv, seedling, 1, sapling).success) return
        mes(
            "You water the ${seedling.name.lowercase()}. It grows into ${article(sapling.name.lowercase())}."
        )
        publish(FarmingEvents.Sapling(player, crop, grown = true))
    }

    // endregion

    // region water

    private suspend fun ProtectedAccess.fillCan(can: UnpackedObjType) {
        anim(farming_seqs.take)
        delay(2)
        if (!invReplace(inv, can, 1, o.watering_can_8).success) return
        mes("You fill the watering can.")
    }

    private suspend fun ProtectedAccess.fillBuckets() {
        while (invTotal(inv, o.bucket) > 0) {
            anim(farming_seqs.take)
            delay(1)
            if (!invReplace(inv, o.bucket, 1, o.bucket_of_water).success) return
            spam("You fill the bucket with water.")
        }
    }

    // endregion

    // region leprechaun

    private suspend fun ProtectedAccess.talkToLeprechaun(npc: Npc) {
        startDialogue(npc) {
            chatNpc(
                happy,
                "Ah, 'tis a grand day for farmin'! Hand me any crops you've grown and I'll " +
                    "turn them into banknotes for ye.",
            )
        }
    }

    private fun ProtectedAccess.note(item: UnpackedObjType) {
        val crop = FarmingCrops.all.firstOrNull { it.produce == item.internalName }
        if (crop == null && item.id != o.weeds.id) {
            mes("The leprechaun only notes farming produce.")
            return
        }
        if (item.isCert || !item.canCert) {
            mes("The leprechaun can't note that.")
            return
        }
        val count = invTotal(inv, item)
        if (count <= 0) return
        val cert = ocCert(item)
        invDel(inv, item, count)
        invAdd(inv, cert, count)
        mes("The leprechaun exchanges your items for banknotes.")
    }

    // endregion

    // region gardener

    private suspend fun ProtectedAccess.talkToGardener(npc: Npc) {
        startDialogue(npc) {
            chatNpc(
                neutral,
                "I can look after your crops for you, so they won't get diseased. I'll want " +
                    "paying, of course. Herbs and flowers I can't help with.",
            )
        }
        pay(npc)
    }

    /** Pays the gardener to protect each growing crop he can look after, asking for each. */
    private suspend fun ProtectedAccess.pay(npc: Npc) {
        val candidates =
            FarmingPatch.entries.filter { patch ->
                val s = farms.state(player, patch)
                val crop = s.cropType
                crop != null &&
                    crop.payment.isNotEmpty() &&
                    !s.protected &&
                    s.status == CropStatus.Growing
            }
        if (candidates.isEmpty()) {
            startDialogue(npc) { chatNpc(neutral, "You don't have any crops I can look after.") }
            return
        }
        for (patch in candidates) {
            val s = farms.state(player, patch)
            val crop = s.cropType ?: continue
            val price =
                crop.payment.joinToString(" and ") { (name, count) ->
                    "$count ${farms.obj(name).name.lowercase()}"
                }
            var yes = false
            startDialogue(npc) {
                chatNpc(neutral, "I'll look after your ${crop.name.lowercase()} for $price.")
                yes = choice2("Yes, please.", true, "No, thanks.", false)
            }
            if (!yes) continue
            val missing =
                crop.payment.firstOrNull { (name, count) -> invTotal(inv, farms.obj(name)) < count }
            if (missing != null) {
                startDialogue(npc) { chatNpc(neutral, "You don't have what I asked for.") }
                continue
            }
            val now = farms.state(player, patch)
            if (now.cropType != crop || now.protected) continue
            for ((name, count) in crop.payment) {
                invDel(inv, farms.obj(name), count)
            }
            farms.set(player, patch, now.copy(protected = true))
            mes("The gardener will look after your ${crop.name.lowercase()}.")
            publish(FarmingEvents.Protected(player, patch, crop))
        }
    }

    // endregion

    private fun ProtectedAccess.has(obj: org.rsmod.game.type.obj.ObjType): Boolean =
        obj in inv || obj in player.worn

    private fun article(noun: String): String =
        if (noun.firstOrNull()?.lowercaseChar() in setOf('a', 'e', 'i', 'o', 'u')) "an $noun"
        else "a $noun"

    companion object {
        /** The gardener the isle uses (Alain, a tree gardener in the cache). */
        val GARDENER: NpcType = farming_npcs.gardener

        private val KIT_SEEDS =
            listOf(
                "potato_seed",
                "watermelon_seed",
                "marigold_seed",
                "limpwurt_seed",
                "guam_seed",
                "ranarr_seed",
                "torstol_seed",
                "redberry_bush_seed",
                "poisonivy_bush_seed",
                "cactus_seed",
                "acorn",
                "magic_tree_seed",
                "apple_tree_seed",
                "dragonfruit_tree_seed",
                "celastrus_tree_seed",
                "hespori_seed",
            )
    }
}
