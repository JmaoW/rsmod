package org.rsmod.content.areas.misc.isleofsouls.event

import jakarta.inject.Inject
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.player.output.mes
import org.rsmod.api.script.onCommand
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * `::eventreload`: applies `event-settings.json` without a restart (see [EventSettingsReloader]).
 * The admin panel does the same through its control API.
 */
class EventReloadScript @Inject constructor(private val reloader: EventSettingsReloader) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onCommand("eventreload") {
            modLevel = modlevels.admin
            desc = "Re-read event-settings.json and apply it now"
            cheat {
                val result = reloader.reload()
                val error = result.error
                if (error != null) {
                    player.mes("Not reloaded: $error. The running settings are unchanged.")
                    return@cheat
                }
                if (result.changes.isEmpty()) {
                    player.mes("Event settings reloaded: nothing changed.")
                } else {
                    player.mes("Event settings reloaded: ${result.changes.size} change(s).")
                    for (change in result.changes.take(MAX_LISTED)) {
                        val old = change.old ?: "default"
                        val new = change.new ?: "default"
                        player.mes("${change.path}: $old -> $new (${change.timing.label}).")
                    }
                    if (result.changes.size > MAX_LISTED) {
                        player.mes("...and ${result.changes.size - MAX_LISTED} more.")
                    }
                }
                result.notes.forEach(player::mes)
                for (key in result.unknownKeys) {
                    player.mes("Unknown setting \"$key\" (a typo?) was ignored.")
                }
            }
        }
    }

    private companion object {
        const val MAX_LISTED = 8
    }
}
