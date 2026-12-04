package org.rsmod.content.interfaces.collectionlog

import jakarta.inject.Inject
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import net.rsprot.protocol.game.outgoing.varp.VarpSmall
import org.junit.jupiter.api.Test
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.notifications.NotificationPopupScript
import org.rsmod.content.interfaces.notifications.NotificationPopups
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player

class CollectionLogNotificationsTest {
    class Deps
    @Inject
    constructor(
        val log: CollectionLog,
        val popups: NotificationPopups,
        val commands: CheatCommandMap,
    )

    private fun GameTestState.runLogTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            null,
            CollectionLogScript::class,
            NotificationPopupScript::class,
        ) { deps ->
            body(deps)
        }

    private fun GameTestScope.setting(target: Player = player): Int =
        target.vars[clog_varbits.option_collection_new_item]

    private fun GameTestScope.chat(): List<String> =
        client.filterIsInstance<MessageGame>().map { it.message }

    private fun GameTestScope.popups(): List<RunClientScript> =
        client.filterIsInstance<RunClientScript>().filter {
            it.id == NotificationPopups.NOTIFICATION_DISPLAY_INIT
        }

    private fun GameTestScope.settingsVarpSent(): Boolean {
        val varp = clog_varbits.option_collection_new_item.baseVar.id
        return client.filterIsInstance<VarpSmall>().any { it.id == varp } ||
            client.filterIsInstance<VarpLarge>().any { it.id == varp }
    }

    @Test
    fun GameTestState.`a new character gets the chat message and the popup`() = runLogTest { deps ->
        val chatAndPopup = CollectionLogNotifications.CHAT or CollectionLogNotifications.POPUP
        check(setting() == chatAndPopup or CollectionLogNotifications.DEFAULTS_GIVEN) {
            "Setting was ${setting()}."
        }
        advance()

        check(deps.log.receive(player, WHIP))
        check(chat().any { "New item added to your collection log" in it && "whip" in it }) {
            "No chat message: ${chat()}"
        }
        val popup = popups().singleOrNull() ?: error("Expected one popup, got ${popups()}.")
        check(
            popup.values ==
                listOf<Any>(-1, "Collection Log", "New item:<br><br><col=ffffff>Abyssal whip</col>")
        ) {
            "Popup was ${popup.values}."
        }
    }

    @Test
    fun GameTestState.`turning both toggles off silences the log`() = runLogTest { deps ->
        advance()
        check(deps.commands.execute(player, "clognotify", listOf("4")))
        check(setting() == CollectionLogNotifications.DEFAULTS_GIVEN) {
            "Setting was ${setting()}."
        }
        // The varp holds other client-only settings, so the server must not send it back.
        check(!settingsVarpSent()) { "The shared settings varp was sent back to the client." }

        check(deps.log.receive(player, WHIP))
        check(chat().none { "collection log" in it }) { "Chat message sent: ${chat()}" }
        check(popups().isEmpty()) { "Popup shown." }
    }

    @Test
    fun GameTestState.`chat toggle alone gives only the message`() = runLogTest { deps ->
        advance()
        // The client reports the whole varbit, including the defaults-given bit it was sent.
        deps.commands.execute(player, "clognotify", listOf("5"))
        check(deps.log.receive(player, WHIP))
        check(chat().any { "New item added to your collection log" in it }) { "No chat message." }
        check(popups().isEmpty()) { "Popup shown." }
    }

    @Test
    fun GameTestState.`popup toggle alone gives only the popup`() = runLogTest { deps ->
        advance()
        deps.commands.execute(player, "clognotify", listOf("2"))
        check(setting() == 6) { "Defaults-given bit lost: ${setting()}." }
        check(deps.log.receive(player, WHIP))
        check(chat().none { "collection log" in it }) { "Chat message sent: ${chat()}" }
        check(popups().size == 1) { "Expected a popup." }
    }

    @Test
    fun GameTestState.`a saved choice of neither survives login`() = runLogTest { _ ->
        val saved = Player()
        saved.setVarBit(
            clog_varbits.option_collection_new_item,
            CollectionLogNotifications.DEFAULTS_GIVEN,
        )
        registerPlayer(player = saved)
        check(setting(saved) == CollectionLogNotifications.DEFAULTS_GIVEN) {
            "Defaults applied over a saved choice: ${setting(saved)}."
        }
    }

    @Test
    fun GameTestState.`popups wait for the one on screen`() = runLogTest { deps ->
        advance()
        deps.popups.show(player, "First", "one")
        deps.popups.show(player, "Second", "two")
        check(popups().map { it.values[1] } == listOf("First")) { "Popups: ${popups()}" }

        advance()
        var ticks = 1
        while (popups().isEmpty() && ticks < 30) {
            advance()
            ticks++
        }
        check(popups().map { it.values[1] } == listOf("Second")) { "Second popup not shown." }
        // Shown for 13 ticks, then a 2 tick gap (one more depending on where in the tick the first
        // was shown).
        val expected = NotificationPopups.SHOWN_CYCLES + NotificationPopups.GAP_CYCLES
        check(ticks in expected..expected + 1) { "Second popup came after $ticks ticks." }
    }

    @Test
    fun `patched toggle scripts report the setting`() {
        for (name in listOf("[proc,script5188]", "[proc,script5189]")) {
            val bytes =
                CollectionLogScripts::class.java.getResourceAsStream("cs2/$name")?.readBytes()
                    ?: error("Missing cs2/$name")
            check(String(bytes, Charsets.ISO_8859_1).contains("clognotify ")) { "$name lacks it" }
        }
    }

    private companion object {
        const val WHIP = 4151
    }
}
