package org.rsmod.content.other.login

import com.google.inject.AbstractModule
import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player

class PickingSettingsTest {
    @Test
    fun GameTestState.`a new character gets ammo and rune picking on`() =
        runGameTest(LoginScript::class) {
            check(player.vars[varbits.take_ammo_toggle] == 1) { "Ammo-picking is not on." }
            check(player.vars[varbits.take_runes_toggle] == 1) { "Rune-picking is not on." }
        }

    @Test
    fun GameTestState.`a player who turned them off keeps them off`() =
        runGameTest(LoginScript::class) {
            val saved = Player()
            PickingSettings.applyDefaults(saved)
            saved.setVarBit(varbits.take_ammo_toggle, 0)
            saved.setVarBit(varbits.take_runes_toggle, 0)
            registerPlayer(player = saved)

            check(saved.vars[varbits.take_ammo_toggle] == 0) { "Ammo-picking was turned on." }
            check(saved.vars[varbits.take_runes_toggle] == 0) { "Rune-picking was turned on." }
        }

    @Test
    fun GameTestState.`the defaults leave the bolt pouch counts alone`() =
        runGameTest(LoginScript::class) {
            // Bits 0-13 of the toggles' varp are the bolt pouch's first count (`xbows_pouch_num1`).
            val varp = varbits.take_runes_toggle.baseVar
            val saved = Player()
            VarPlayerIntMapSetter.set(saved, varp, 1234)
            registerPlayer(player = saved)

            check(saved.vars[varp] and 0x3FFF == 1234) { "Bolt pouch count changed." }
            check(saved.vars[varbits.take_runes_toggle] == 1) { "Rune-picking is not on." }
        }

    private object NoBindings : AbstractModule()

    class Deps @Inject constructor(val commands: CheatCommandMap)

    private fun GameTestState.runCommandTest(body: GameTestScope.(CheatCommandMap) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            NoBindings,
            LoginScript::class,
            PickingSettingCommands::class,
        ) { deps ->
            body(deps.commands)
        }

    @Test
    fun GameTestState.`the settings toggles are kept`() = runCommandTest { commands ->
        check(commands.execute(player, "pickrunes", listOf("0")))
        check(player.vars[varbits.take_runes_toggle] == 0) { "Rune-picking not turned off." }
        check(commands.execute(player, "pickammo", listOf("0")))
        check(player.vars[varbits.take_ammo_toggle] == 0) { "Ammo-picking not turned off." }
        check(commands.execute(player, "pickrunes", listOf("1")))
        check(player.vars[varbits.take_runes_toggle] == 1) { "Rune-picking not turned on." }
    }
}
