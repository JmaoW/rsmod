package org.rsmod.content.areas.misc.isleofsouls.thieving

import jakarta.inject.Inject
import kotlin.math.abs
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onGameStartup
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.map.Direction
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The H.A.M. members round the table in the hideout's council room sit in their chairs: they stay
 * where they are and keep facing the table instead of wandering and turning at random.
 */
class HamHideoutSeatedScript @Inject constructor(private val npcRepo: NpcRepository) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { seat() }
    }

    fun seat() {
        for (x in ROOM_MIN_X..ROOM_MAX_X) {
            for (z in ROOM_MIN_Z..ROOM_MAX_Z) {
                for (npc in npcRepo.findAll(CoordGrid(x, z, 0)).toList()) {
                    if (npc.type.internalName?.endsWith("ham_civilian") == true) {
                        seat(npc)
                    }
                }
            }
        }
    }

    private fun seat(npc: Npc) {
        val dx = TABLE_X - npc.coords.x
        val dz = TABLE_Z - npc.coords.z
        val facing =
            if (abs(dx) >= abs(dz)) {
                if (dx > 0) Direction.East else Direction.West
            } else {
                if (dz > 0) Direction.North else Direction.South
            }
        npc.mode = NpcMode.None
        npc.respawnDir = facing
        npc.faceDirection(facing)
    }

    private companion object {
        const val ROOM_MIN_X = 3160
        const val ROOM_MAX_X = 3170
        const val ROOM_MIN_Z = 9629
        const val ROOM_MAX_Z = 9637
        const val TABLE_X = 3165
        const val TABLE_Z = 9633
    }
}
