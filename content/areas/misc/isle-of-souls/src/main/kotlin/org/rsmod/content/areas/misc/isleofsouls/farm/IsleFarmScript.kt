package org.rsmod.content.areas.misc.isleofsouls.farm

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.shops.Shops
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.farming_npcs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Puts the isle's farm in the clearing north of the Soul Wars arena when the server starts (see
 * [IsleFarm]): every patch and the compost bin, a fountain for water, the tool leprechaun, a
 * gardener, and Sarah with her farming shop, strolling about. The grass and flowers drawn on the
 * ground under each piece are taken away first. What the patches do is the farming skill's.
 */
class IsleFarmScript
@Inject
constructor(
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val shops: Shops,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { place() }
        onOpNpc1(IsleFarmNpcs.sarah) { talkToSarah(it.npc) }
        onOpNpc3(IsleFarmNpcs.sarah) { player.openShop(it.npc) }
    }

    fun place() {
        for (piece in IsleFarm.pieces) {
            placeLoc(piece.type, piece.coords, piece.angle)
        }
        placeLoc(FarmingLocs.fountain, IsleFarm.FOUNTAIN, LocAngle.West)
        placeNpc(farming_npcs.tool_leprechaun, IsleFarm.LEPRECHAUN)
        placeNpc(farming_npcs.gardener, IsleFarm.GARDENER)
        placeNpc(IsleFarmNpcs.sarah, IsleFarm.SARAH)
    }

    private fun placeLoc(type: LocType, coords: CoordGrid, angle: LocAngle) {
        val unpacked = locTypes[type]
        val (width, length) =
            if (angle == LocAngle.North || angle == LocAngle.South)
                unpacked.length to unpacked.width
            else unpacked.width to unpacked.length
        for (dx in 0 until width) {
            for (dz in 0 until length) {
                clearDecoration(coords.translate(dx, dz))
            }
        }
        locRepo.add(coords, unpacked, Int.MAX_VALUE, angle, LocShape.CentrepieceStraight)
    }

    private fun clearDecoration(coords: CoordGrid) {
        val decor = locRepo.findAll(coords).filter { it.shape == LocShape.GroundDecor }.toList()
        for (loc in decor) {
            locRepo.del(loc, Int.MAX_VALUE)
        }
    }

    private fun placeNpc(type: NpcType, coords: CoordGrid) {
        npcRepo.add(Npc(npcTypes[type], coords), Int.MAX_VALUE)
    }

    private fun Player.openShop(npc: Npc) {
        shops.open(this, npc, "Sarah's Farming Shop", IsleFarmInvs.sarahs_shop)
    }

    private suspend fun ProtectedAccess.talkToSarah(npc: Npc) {
        startDialogue(npc) {
            chatNpc(happy, "Hello there! Need any farming supplies? I've got everything you need.")
            val choice = choice2("Let's see what you've got.", 1, "No, thanks.", 2)
            when (choice) {
                1 -> {
                    chatPlayer(happy, "Let's see what you've got.")
                    player.openShop(npc)
                }
                else -> chatPlayer(neutral, "No, thanks.")
            }
        }
    }
}
