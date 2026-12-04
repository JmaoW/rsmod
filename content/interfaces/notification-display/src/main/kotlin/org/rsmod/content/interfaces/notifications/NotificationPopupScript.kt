package org.rsmod.content.interfaces.notifications

import jakarta.inject.Inject
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** Runs the [NotificationPopups] queue every tick. */
class NotificationPopupScript @Inject constructor(private val popups: NotificationPopups) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<GameLifecycle.StartCycle> { popups.tick() }
        onPlayerLogout { popups.clear(player) }
    }
}
