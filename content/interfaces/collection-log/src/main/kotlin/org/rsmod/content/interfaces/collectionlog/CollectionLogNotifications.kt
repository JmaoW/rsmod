package org.rsmod.content.interfaces.collectionlog

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.content.interfaces.notifications.NotificationPopups
import org.rsmod.game.entity.Player
import org.rsmod.game.type.varbit.VarBitType

/**
 * Announces a new collection log slot the way the player chose in the all-settings screen: a chat
 * message, a popup, both or neither (`option_collection_new_item`).
 *
 * The two toggles flip their bit with a client-side `set_varbit`, which the client never sends to
 * the server. The patched toggle scripts (see [CollectionLogScripts]) report the new value as the
 * `clognotify` command, and [store] keeps it.
 *
 * The varbit shares its varp with many other client-only settings (brightness, interface scaling,
 * tile highlighting...), whose real values the server does not know. Sending that varp back to the
 * client would reset all of them, so [store] only updates the server's copy. The client already has
 * the value it reported; the saved value reaches it at the next login.
 *
 * A character that never had the setting gets both on, as the real game does for a new account. Bit
 * 2, which the client never reads, marks that this was done, so a player who turns both off keeps
 * them off.
 */
@Singleton
class CollectionLogNotifications @Inject constructor(private val popups: NotificationPopups) {
    /** Tells [player] about the new slot for [name], as their setting says. */
    fun announce(player: Player, name: String) {
        val setting = player.vars[varbit]
        if (setting and CHAT != 0) {
            player.mes("New item added to your collection log: <col=ef1020>$name</col>")
        }
        if (setting and POPUP != 0) {
            player.soundSynth(clog_synths.new_item)
            popups.show(player, POPUP_TITLE, "New item:<br><br><col=ffffff>$name</col>")
        }
    }

    /**
     * Gives [player] the default setting if they never had one. Run at login, before vars go out.
     */
    fun applyDefault(player: Player) {
        if (player.vars[varbit] and DEFAULTS_GIVEN == 0) {
            storeSilently(player, CHAT or POPUP or DEFAULTS_GIVEN)
        }
    }

    /** Keeps the setting the client reported, [reported] being the varbit's new value. */
    fun store(player: Player, reported: Int) {
        storeSilently(player, (reported and (CHAT or POPUP)) or DEFAULTS_GIVEN)
    }

    private fun storeSilently(player: Player, value: Int) {
        val varp = varbit.baseVar
        val mask = ((1 shl (varbit.msb - varbit.lsb + 1)) - 1) shl varbit.lsb
        val packed = (player.vars[varp] and mask.inv()) or ((value shl varbit.lsb) and mask)
        player.vars.backing[varp.id] = packed
    }

    companion object {
        const val CHAT = 1
        const val POPUP = 2
        const val DEFAULTS_GIVEN = 4

        const val POPUP_TITLE = "Collection Log"

        private val varbit: VarBitType
            get() = clog_varbits.option_collection_new_item
    }
}
