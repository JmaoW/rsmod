package org.rsmod.content.areas.misc.isleofsouls.starter

import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.script.onPlayerInit
import org.rsmod.game.entity.Player
import org.rsmod.game.stat.PlayerSkillXPTable
import org.rsmod.game.type.stat.StatType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Every account starts the event with the levels in [STARTING_LEVELS]: Herblore 3, so that guam
 * leaves can be cleaned from the start. It is checked at every login, so accounts made before this
 * was added are raised too; a level already at or above it is left alone.
 */
class StarterStatsScript : PluginScript() {
    override fun ScriptContext.startup() {
        onPlayerInit { raiseStartingLevels(player) }
    }

    companion object {
        val STARTING_LEVELS: List<Pair<StatType, Int>>
            get() = listOf(stats.herblore to 3)

        fun raiseStartingLevels(player: Player) {
            for ((stat, level) in STARTING_LEVELS) {
                val base = player.statBase(stat)
                if (base >= level) {
                    continue
                }
                val current = player.stat(stat)
                player.statMap.setFineXP(stat, PlayerSkillXPTable.getFineXPFromLevel(level))
                player.statMap.setBaseLevel(stat, level.toByte())
                // Keeps any boost or drain the player had on top of the old level.
                player.statMap.setCurrentLevel(stat, (current + level - base).toByte())
            }
        }
    }
}
