package org.rsmod.content.interfaces.settings.scripts

import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.player.ui.ifCloseSub
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.api.testing.scope.GameTestScope

class SettingsSideScriptTest {
    private fun GameTestScope.restoreInputsSent() =
        (player.client as CaptureClient).filterIsInstance<RunClientScript>().count {
            it.id == CHATDEFAULT_RESTOREINPUT
        }

    @Test
    fun GameTestState.`closing all settings gives the chatbox its input back`() =
        runGameTest(SettingsSideScript::class) {
            player.ifOpenOverlay(interfaces.settings, eventBus)
            assertEquals(0, restoreInputsSent())

            player.ifCloseSub(interfaces.settings, eventBus)

            assertEquals(1, restoreInputsSent())
        }

    private companion object {
        /** `[clientscript,chatdefault_restoreinput]`. */
        const val CHATDEFAULT_RESTOREINPUT = 2158
    }
}
