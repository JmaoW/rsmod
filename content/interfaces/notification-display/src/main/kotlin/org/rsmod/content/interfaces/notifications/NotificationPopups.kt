package org.rsmod.content.interfaces.notifications

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.output.runClientScript
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Player

/**
 * The banner at the top of the game screen (`notification_display`) that the collection log, league
 * tasks and Combat Achievements use. It shows one popup at a time, so popups that arrive together
 * (a new collection log item that also completes a league task) wait their turn instead of the last
 * one drawing over the others.
 *
 * As captured from the real game (tsps): the server opens the interface in the toplevel's
 * notifications layer, runs `notification_display_init` with the colour, title and text, and closes
 * it [SHOWN_CYCLES] ticks later; the next popup opens [GAP_CYCLES] ticks after that.
 */
@Singleton
class NotificationPopups
@Inject
constructor(private val mapClock: MapClock, private val eventBus: EventBus) {
    private val states = HashMap<Player, State>()

    /**
     * Shows a popup to [player], or queues it behind the one on screen. [colour] is the title's
     * RGB, or `-1` for the banner's default.
     */
    fun show(player: Player, title: String, text: String, colour: Int = DEFAULT_COLOUR) {
        val state = states.getOrPut(player) { State() }
        state.waiting.addLast(Popup(title, text, colour))
        showNext(player, state)
    }

    /** Closes popups whose time is up and opens the next waiting ones. Run once a tick. */
    fun tick() {
        if (states.isEmpty()) {
            return
        }
        val iterator = states.entries.iterator()
        while (iterator.hasNext()) {
            val (player, state) = iterator.next()
            if (state.closeAt != NOT_SHOWING && mapClock.cycle >= state.closeAt) {
                player.ifCloseOverlay(notification_interfaces.notification_display, eventBus)
                state.closeAt = NOT_SHOWING
                state.nextAt = mapClock.cycle + GAP_CYCLES
            }
            showNext(player, state)
            if (state.closeAt == NOT_SHOWING && state.waiting.isEmpty()) {
                iterator.remove()
            }
        }
    }

    /** Forgets [player]'s popups, for when they log out. */
    fun clear(player: Player) {
        states.remove(player)
    }

    private fun showNext(player: Player, state: State) {
        if (state.closeAt != NOT_SHOWING || mapClock.cycle < state.nextAt) {
            return
        }
        val popup = state.waiting.removeFirstOrNull() ?: return
        val display = notification_interfaces.notification_display
        if (!player.ui.containsOverlay(display)) {
            player.ifOpenOverlay(display, notification_components.toplevel_notifications, eventBus)
        }
        player.runClientScript(NOTIFICATION_DISPLAY_INIT, popup.colour, popup.title, popup.text)
        state.closeAt = mapClock.cycle + SHOWN_CYCLES
    }

    private data class Popup(val title: String, val text: String, val colour: Int)

    private class State {
        val waiting = ArrayDeque<Popup>()
        /** The cycle the popup on screen closes at, or [NOT_SHOWING]. */
        var closeAt = NOT_SHOWING
        /** The earliest cycle the next popup may open at. */
        var nextAt = 0
    }

    companion object {
        /** `notification_display_init(colour, title, text)`. */
        const val NOTIFICATION_DISPLAY_INIT = 3343

        const val DEFAULT_COLOUR = -1

        const val SHOWN_CYCLES = 13

        const val GAP_CYCLES = 2

        private const val NOT_SHOWING = -1
    }
}

internal typealias notification_interfaces = NotificationInterfaces

internal typealias notification_components = NotificationComponents

internal object NotificationInterfaces : InterfaceReferences() {
    val notification_display = find("notification_display")
}

internal object NotificationComponents : ComponentReferences() {
    /** The top-level overlay slot that hosts the banner. */
    val toplevel_notifications = find("toplevel_osrs_stretch:notifications")
}
