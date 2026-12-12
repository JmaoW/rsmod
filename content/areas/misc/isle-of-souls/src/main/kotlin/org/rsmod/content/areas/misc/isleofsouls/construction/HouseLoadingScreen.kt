package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenFullOverlay
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Player

/**
 * The house's "Loading..." screen (`poh_loading`): up while a house is drawn, on entry and after a
 * room is built, moved, turned or taken out (tsps captures: the house is rebuilt a tick after the
 * screen goes up and it comes down the tick after that). [then] runs as it comes down (the house
 * viewer opens again).
 */
class HouseLoadingScreen
@Inject
constructor(private val eventBus: EventBus, private val mapClock: MapClock) {
    private class Showing(val until: Int, val then: ((Player) -> Unit)?)

    private val showing = hashMapOf<Player, Showing>()

    fun show(player: Player, ticks: Int = LOADING_TICKS, then: ((Player) -> Unit)? = null) {
        player.ifOpenFullOverlay(poh_interfaces.loading, eventBus)
        showing[player] = Showing(mapClock.cycle + ticks, then)
    }

    fun showAll(players: Collection<Player>, ticks: Int = REBUILD_TICKS) {
        for (player in players) {
            show(player, ticks)
        }
    }

    /** Takes the screen down at once (the player left the house). */
    fun remove(player: Player) {
        if (showing.remove(player) != null) {
            player.ifCloseOverlay(poh_interfaces.loading, eventBus)
        }
    }

    fun forget(player: Player) {
        showing.remove(player)
    }

    fun tick() {
        if (showing.isEmpty()) {
            return
        }
        val now = mapClock.cycle
        val done = showing.filterValues { it.until <= now }
        for ((player, entry) in done) {
            showing.remove(player)
            player.ifCloseOverlay(poh_interfaces.loading, eventBus)
            entry.then?.invoke(player)
        }
    }

    companion object {
        const val LOADING_TICKS = 3
        const val REBUILD_TICKS = 2
    }
}
