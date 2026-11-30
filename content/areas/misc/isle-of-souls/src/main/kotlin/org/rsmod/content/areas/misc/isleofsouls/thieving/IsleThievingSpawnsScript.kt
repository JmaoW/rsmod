package org.rsmod.content.areas.misc.isleofsouls.thieving

import jakarta.inject.Inject
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onGameStartup
import org.rsmod.game.entity.Npc
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Places the isle's pickpocket targets and stalls ([IsleThievingSpawns]) when the server starts.
 * The soil and rubble drawn on the ground under a stall are taken away first.
 */
class IsleThievingSpawnsScript
@Inject
constructor(
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { place() }
    }

    fun place() {
        for (spawn in IsleThievingSpawns.all) {
            npcRepo.add(Npc(npcTypes[spawn.type], spawn.coords), Int.MAX_VALUE)
        }
        for (spot in IsleThievingSpawns.STALLS) {
            placeStall(spot)
        }
    }

    private fun placeStall(spot: IsleThievingSpawns.StallSpot) {
        val type = locTypes[spot.loc]
        val turned = spot.angle == LocAngle.North || spot.angle == LocAngle.South
        val (width, length) = if (turned) type.length to type.width else type.width to type.length
        for (dx in 0 until width) {
            for (dz in 0 until length) {
                val tile = spot.coords.translate(dx, dz)
                val decor = locRepo.findAll(tile).filter { it.shape == LocShape.GroundDecor }
                for (loc in decor.toList()) {
                    locRepo.del(loc, Int.MAX_VALUE)
                }
            }
        }
        locRepo.add(spot.coords, type, Int.MAX_VALUE, spot.angle, LocShape.CentrepieceStraight)
    }
}
