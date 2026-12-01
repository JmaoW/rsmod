package org.rsmod.api.music.plugin.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.music.MusicPlayMode
import org.rsmod.api.player.vars.enumVarp
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Sets area music as the default mode at login. Which music plays where comes from the `MusicMap`,
 * checked every cycle by [MusicTimerScript].
 */
public class MusicAreaScript @Inject constructor() : PluginScript() {
    private var Player.playMode by enumVarp<MusicPlayMode>(varps.musicplay)

    override fun ScriptContext.startup() {
        onPlayerLogin { player.playMode = MusicPlayMode.Area }
    }
}
