package org.rsmod.content.areas.misc.isleofsouls.event

import jakarta.inject.Inject
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onIfClose
import org.rsmod.api.script.onIfPauseButton
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Wires the level-up pop-up ([LevelUpNotifications]): its Continue button, closing, the setting the
 * all-settings toggle reports, and the per-tick queue. The announcement itself is called from the
 * league's `onAdvanceStat` in [LeagueEventScript], as only one script can be bound to it.
 */
class LevelUpScript @Inject constructor(private val notifications: LevelUpNotifications) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onPlayerLogin { notifications.login(player) }
        onPlayerLogout { notifications.logout(player) }
        onEvent<GameLifecycle.StartCycle> { notifications.tick() }

        onIfPauseButton(levelup_components.continue_button) { notifications.continued(player) }
        onIfClose(levelup_interfaces.display) { notifications.closed(player) }

        // Sent by the patched all-settings toggle (`LevelUpScripts`), not typed by players:
        // `levelupmsg <option_level_up_message>`.
        onCommand("levelupmsg") {
            desc = "Report the level-up interface setting: <varbit value>"
            cheat { notifications.store(player, args[0].toInt()) }
        }
    }
}
