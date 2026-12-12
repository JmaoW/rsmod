package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.WorkStations
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Pocket Workshop relic (tier 6 in the code, "tier 7" in the plan), which replaces Pocket
 * Kingdom. Its item sets a furnace, anvil, range, spinning wheel, sawmill or altar down beside the
 * player, anywhere there is room. The station blocks nobody (a loc with no collision; the sawmill
 * is an npc), only the owner and their teammate may use it, and for them it takes materials from
 * the bank, banks what they make and works at double speed (see [PocketWorkshop] and
 * [WorkStations]). One station at a time; [PocketWorkshop] packs it away when it is idle or its
 * owner walks off.
 *
 * The last station picked is kept for "Last-station" until the server restarts.
 */
class LeaguePocketWorkshop
@Inject
constructor(private val tools: LeagueRelicTools, private val workshop: PocketWorkshop) :
    PluginScript() {
    private val lastPicked = HashMap<Int, WorkshopStation>()

    override fun ScriptContext.startup() {
        WorkStations.rule = workshop
        onOpHeld1(isle_objs.pocket_workshop) { setUpMenu() }
        onOpHeld2(isle_objs.pocket_workshop) { setUpLast() }
        onPlayerLogout { workshop.remove(player, effect = false) }
    }

    private suspend fun ProtectedAccess.setUpMenu() {
        if (!usable()) {
            return
        }
        val stations = WorkshopStation.entries
        val picked = menu("Pocket workshop", hotkeys = true, stations.map { it.label })
        val station = stations.getOrNull(picked) ?: return
        ifClose()
        setUp(station)
    }

    private fun ProtectedAccess.setUpLast() {
        if (!usable()) {
            return
        }
        val station = lastPicked[player.accountId]
        if (station == null) {
            mes("You haven't set anything up yet. Use Set up first.")
            return
        }
        setUp(station)
    }

    private fun ProtectedAccess.setUp(kind: WorkshopStation) {
        lastPicked[player.accountId] = kind
        val station = workshop.place(player, kind)
        if (station == null) {
            mes("There isn't enough room here.")
            return
        }
        mes("You set up your ${LeagueChat.blue(kind.label.lowercase())}.")
    }

    private fun ProtectedAccess.usable(): Boolean {
        if (tools.isChosen(player, RelicItem.PocketWorkshop)) {
            return true
        }
        mes("Only someone with the Pocket Workshop relic can use this.")
        return false
    }
}
