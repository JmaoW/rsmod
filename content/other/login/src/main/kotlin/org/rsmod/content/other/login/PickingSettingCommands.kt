package org.rsmod.content.other.login

import org.rsmod.api.script.onCommand
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Receives the Ammo-picking and Rune-picking toggles. The patched settings script sends these as
 * `::` commands (see [PickingSettings]); they are not meant to be typed, and only ever change the
 * sender's own setting.
 */
class PickingSettingCommands : PluginScript() {
    override fun ScriptContext.startup() {
        onCommand("pickammo") {
            desc = "Report the Ammo-picking behaviour setting: <varbit value>"
            cheat { PickingSettings.store(player, PickingSettings.ammo, args[0].toInt()) }
        }
        onCommand("pickrunes") {
            desc = "Report the Rune-picking behaviour setting: <varbit value>"
            cheat { PickingSettings.store(player, PickingSettings.runes, args[0].toInt()) }
        }
    }
}
