package org.rsmod.content.areas.misc.isleofsouls.hydra

import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Karuulm Slayer Dungeon's extreme heat (OSRS Wiki, "Extreme heat"; the areas are tsps's, from
 * the collision map): beyond the entrance chamber where the elevator lands, the floor burns a
 * player for [DAMAGE] every tick unless they wear boots of stone, boots of brimstone or granite
 * boots. The elite Kourend & Kebos Diary's reward, which also stops it, is not on the isle. The
 * warning the Wiki says comes on leaving the chamber without boots is not written down anywhere, so
 * none is sent.
 *
 * Every player has [hydra_timers.heat] ticking once a tick from login; it does nothing outside the
 * dungeon. The Hydra's chamber is a team instance elsewhere, so it is never hot.
 */
class KaruulmHeatScript : PluginScript() {
    override fun ScriptContext.startup() {
        onPlayerLogin { player.softTimer(hydra_timers.heat, 1) }
        onPlayerSoftTimer(hydra_timers.heat) { burn(player) }
    }

    private fun burn(player: Player) {
        if (player.hitpoints <= 0 || !inHeat(player.coords) || protected(player)) {
            return
        }
        player.queueHit(1, HitType.Typeless, DAMAGE)
    }

    companion object {
        const val DAMAGE = 4

        /**
         * The dungeon's three levels, west of the Hydra's chamber (tsps, from the collision map).
         */
        private val DUNGEON =
            listOf(
                Box(1230, 1355, 10130, 10290, 0),
                Box(1230, 1361, 10130, 10290, 1),
                Box(1230, 1356, 10130, 10290, 2),
            )

        /** The Tasakaal's chamber the elevator lands in: the one cool room. */
        private val ENTRANCE_CHAMBER = Box(1303, 1320, 10185, 10214, 0)

        fun inHeat(coords: CoordGrid): Boolean =
            DUNGEON.any { it.contains(coords) } && !ENTRANCE_CHAMBER.contains(coords)

        fun protected(player: Player): Boolean {
            val feet = player.worn[Wearpos.Feet.slot] ?: return false
            return feet.isType(hydra_objs.boots_of_stone) ||
                feet.isType(hydra_objs.boots_of_brimstone) ||
                feet.isType(hydra_objs.granite_boots)
        }
    }

    private class Box(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int, val level: Int) {
        fun contains(c: CoordGrid): Boolean =
            c.level == level && c.x in minX..maxX && c.z in minZ..maxZ
    }
}
