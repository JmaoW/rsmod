package org.rsmod.content.interfaces.bank

import jakarta.inject.Inject
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.invs
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.content.interfaces.bank.configs.BankVarBits
import org.rsmod.content.interfaces.bank.configs.deposit_interfaces
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.inv.InvTypeList

/**
 * The other players in the same bank as a player, for a bank inventory several players share (a
 * team bank). An ordinary bank belongs to one player, so it never has any.
 *
 * The items are shared, but how many of them each tab holds is kept in every player's own varbits.
 * Those must describe the shared slots the same way for everyone in the bank, or a click lands in
 * the wrong tab (or on a slot no tab owns, which throws). So whoever changes the bank hands their
 * tab sizes to the others ([shareLayout]), and whoever comes in takes them ([adoptLayout]).
 */
class BankPeers
@Inject
constructor(private val players: PlayerList, private val invTypes: InvTypeList) {
    /** Players other than [player] with a bank or deposit box screen open on [player]'s bank. */
    fun of(player: Player): List<Player> {
        val type = invTypes[invs.bank]
        val bank = player.invMap[type] ?: return emptyList()
        return players.filter {
            it !== player && it.invMap[type] === bank && it.hasBankScreenOpen()
        }
    }

    /** Gives every peer of [from] the tab sizes [from] has now. Call after changing the bank. */
    fun shareLayout(from: Player) {
        val peers = of(from)
        if (peers.isEmpty()) {
            return
        }
        val layout = layoutOf(from)
        for (peer in peers) {
            applyLayout(peer, layout)
        }
    }

    /**
     * Gives [player] the tab sizes of someone already in their bank. Returns `false`, changing
     * nothing, when nobody else is.
     */
    fun adoptLayout(player: Player): Boolean {
        val source = of(player).firstOrNull() ?: return false
        applyLayout(player, layoutOf(source))
        return true
    }

    private fun Player.hasBankScreenOpen(): Boolean =
        ui.containsModal(interfaces.bank_main) || ui.containsModal(deposit_interfaces.deposit_box)

    companion object {
        /** [player]'s tab sizes, in [BankTab.index] order. */
        fun layoutOf(player: Player): List<Int> = BankTab.entries.map { player.vars[it.sizeVarBit] }

        /**
         * Sets [player]'s tab sizes to [layout] (in [BankTab.index] order). A tab that is now empty
         * cannot stay selected, or the bank would show an empty tab, so they go back to the main
         * one.
         */
        fun applyLayout(player: Player, layout: List<Int>) {
            for (tab in BankTab.entries) {
                val size = layout.getOrElse(tab.index) { 0 }
                if (player.vars[tab.sizeVarBit] != size) {
                    VarPlayerIntMapSetter.set(player, tab.sizeVarBit, size)
                }
            }
            val selected = player.vars[BankVarBits.selected_tab]
            val tab = BankTab.entries.firstOrNull { it.varValue == selected }
            if (tab != null && !tab.isMainTab && layout.getOrElse(tab.index) { 0 } == 0) {
                VarPlayerIntMapSetter.set(player, BankVarBits.selected_tab, BankTab.Main.varValue)
            }
        }
    }
}
