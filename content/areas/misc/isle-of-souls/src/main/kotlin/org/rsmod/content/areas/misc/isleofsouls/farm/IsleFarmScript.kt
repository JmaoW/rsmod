package org.rsmod.content.areas.misc.isleofsouls.farm

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.shops.Shops
import org.rsmod.content.skills.farming.configs.farming_npcs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.LocShape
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
    private val layout: IsleFarmLayout,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { place() }
        onOpNpc1(IsleFarmNpcs.sarah) { talkToSarah(it.npc) }
        onOpNpc3(IsleFarmNpcs.sarah) { player.openShop(it.npc) }
    }

    /**
     * Clears the ground and lays the dirt and border stones (see [IsleFarmLayout]), then puts every
     * piece down where it stands in the layout written in [IsleFarm]. Map editor moves are put back
     * afterwards, on the first game cycle, and the layout redraws round them.
     */
    fun place() {
        layout.reset()
        layout.dress()
        for (piece in layout.pieces) {
            locRepo.add(
                piece.coords,
                locTypes[piece.type],
                Int.MAX_VALUE,
                piece.angle,
                LocShape.CentrepieceStraight,
            )
        }

        placeNpc(farming_npcs.tool_leprechaun, IsleFarm.LEPRECHAUN)
        placeNpc(farming_npcs.gardener, IsleFarm.GARDENER)
        placeNpc(IsleFarmNpcs.sarah, IsleFarm.SARAH)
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
