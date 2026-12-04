package org.rsmod.content.areas.misc.isleofsouls.event

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.ui.ifCloseModal
import org.rsmod.api.player.ui.ifOpenChatbox
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.ui.ifSetHide
import org.rsmod.api.player.ui.ifSetText
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.stat.StatType

/**
 * What a player is told when a skill levels up, as live OSRS does it (tsps
 * `SkillLevelUp.plugin.js`, from rsprox captures): the chat message and the level-up graphic, a
 * total level message every 25 levels, and the pop-up in the chatbox (`levelup_display`) that waits
 * for "Click here to continue". A combat level gained comes a tick later with its own message, and
 * its pop-up follows the skill's.
 *
 * The pop-up follows "Disable level-up interface" in the all-settings screen
 * ([levelup_varbits.option_level_up_message]), which the client changes without telling the server
 * (see [LevelUpScripts] and [store]). The message and graphic always show, as they do live. Pop-ups
 * queue up and wait for a free chatbox, so one never replaces a conversation, and levelling several
 * skills at once shows one pop-up each.
 */
@Singleton
class LevelUpNotifications @Inject constructor(private val eventBus: EventBus) {
    private val tracked = HashMap<Player, Tracked>()
    private val popups = HashMap<Player, Popups>()

    /** Remembers the combat and total level [player] logs in with, to tell when they gain more. */
    fun login(player: Player) {
        tracked[player] = Tracked(player.combatLevel, totalLevel(player))
    }

    /** Forgets [player], for when they log out. */
    fun logout(player: Player) {
        tracked.remove(player)
        popups.remove(player)
    }

    /** Announces that [player] reached [level] in [stat]. */
    fun announce(player: Player, stat: StatType, level: Int) {
        val name = skillName(stat)
        val max = level >= stat.maxLevel
        player.mes(
            if (max) {
                "Congratulations, you've reached the highest possible $name level of $level."
            } else {
                "Congratulations, you've just advanced your $name level. You are now level $level."
            }
        )
        player.spotanim(
            if (max) levelup_spotanims.level_99 else levelup_spotanims.level_up,
            height = GRAPHIC_HEIGHT,
        )

        val track = tracked.getOrPut(player) { Tracked(player.combatLevel, totalLevel(player)) }
        val total = totalLevel(player)
        if (total / TOTAL_LEVEL_STEP > track.total / TOTAL_LEVEL_STEP) {
            val reached = total / TOTAL_LEVEL_STEP * TOTAL_LEVEL_STEP
            player.mes("Congratulations, you've reached a total level of $reached.")
        }
        track.total = total

        if (popupsEnabled(player)) {
            val article = if (name.first() in VOWELS) "an" else "a"
            val now =
                if (stat.id == stats.hitpoints.id) {
                    "Your Hitpoints are now $level."
                } else {
                    "Your $name level is now $level."
                }
            popupsFor(player)
                .waiting
                .addLast(
                    Popup(
                        picture = levelup_components.skill(stat),
                        line1 =
                            "<col=000080>Congratulations, you just advanced $article $name level.",
                        line2 = now,
                    )
                )
        }

        val combat = player.combatLevel
        if (combat > track.combat) {
            track.combatFrom = if (track.combatDue) track.combatFrom else track.combat
            track.combatDue = true
        }
        track.combat = combat
    }

    /** Whether [player] wants the pop-up: the toggle is "Disable level-up interface", off at 0. */
    fun popupsEnabled(player: Player): Boolean =
        player.vars[levelup_varbits.option_level_up_message] == 0

    /**
     * Keeps the setting the client reported, [reported] being the varbit's new value. The varp is
     * shared with settings the server does not know the values of, so it is not sent back; the
     * client already has the value.
     */
    fun store(player: Player, reported: Int) {
        val varbit = levelup_varbits.option_level_up_message
        val varp = varbit.baseVar
        val mask = ((1 shl (varbit.msb - varbit.lsb + 1)) - 1) shl varbit.lsb
        val packed = (player.vars[varp] and mask.inv()) or ((reported shl varbit.lsb) and mask)
        player.vars.backing[varp.id] = packed
    }

    /** Closes the pop-up at its "Click here to continue". */
    fun continued(player: Player) {
        val state = popups[player] ?: return
        state.current = null
        player.ifCloseModal(levelup_interfaces.display, eventBus)
    }

    /** The pop-up was closed, by Continue or by anything else that replaced it. */
    fun closed(player: Player) {
        popups[player]?.current = null
    }

    /** Runs every tick: announces combat levels gained, and opens the next pop-up waiting. */
    fun tick() {
        if (tracked.isEmpty() && popups.isEmpty()) {
            return
        }
        for ((player, track) in tracked) {
            if (track.combatDue) {
                track.combatDue = false
                combatGained(player, track)
            }
        }
        val iterator = popups.entries.iterator()
        while (iterator.hasNext()) {
            val (player, state) = iterator.next()
            if (state.current == null && state.waiting.isNotEmpty() && chatboxFree(player)) {
                show(player, state, state.waiting.removeFirst())
            }
            if (state.current == null && state.waiting.isEmpty()) {
                iterator.remove()
            }
        }
    }

    private fun combatGained(player: Player, track: Tracked) {
        val level = player.combatLevel
        val gained = level - track.combatFrom
        if (gained <= 0) {
            return
        }
        player.mes(
            "Congratulations, you've just advanced your Combat level. You are now level $level."
        )
        player.spotanim(levelup_spotanims.level_up, height = GRAPHIC_HEIGHT)
        if (popupsEnabled(player)) {
            val levels = if (gained == 1) "a combat level" else "$gained combat levels"
            popupsFor(player)
                .waiting
                .addLast(
                    Popup(
                        picture = levelup_components.combat,
                        line1 = "<col=000080>Congratulations, you just advanced $levels.",
                        line2 = "Your combat level is now $level.",
                    )
                )
        }
    }

    private fun show(player: Player, state: Popups, popup: Popup) {
        state.current = popup
        player.ifOpenChatbox(levelup_interfaces.display, eventBus)
        player.ifSetText(levelup_components.text1, popup.line1)
        player.ifSetText(levelup_components.text2, popup.line2)
        player.ifSetText(levelup_components.continue_button, "Click here to continue")
        player.ifSetEvents(levelup_components.continue_button, -1..-1, IfEvent.PauseButton)
        if (popup.picture != null) {
            player.ifSetHide(popup.picture, false)
        }
    }

    /**
     * Pop-ups only open when nothing is in the chatbox: no conversation, menu or earlier pop-up.
     */
    private fun chatboxFree(player: Player): Boolean =
        player.ui.getModalOrNull(components.chatbox_chatmodal) == null

    private fun popupsFor(player: Player): Popups = popups.getOrPut(player) { Popups() }

    private fun totalLevel(player: Player): Int = TOTAL_STATS.sumOf { player.statBase(it) }

    private fun skillName(stat: StatType): String = LeagueChat.titleCase(stat.internalNameValue)

    private class Tracked(var combat: Int, var total: Int) {
        var combatFrom: Int = combat
        var combatDue: Boolean = false
    }

    private class Popups {
        val waiting = ArrayDeque<Popup>()
        var current: Popup? = null
    }

    private class Popup(val picture: ComponentType?, val line1: String, val line2: String)

    private companion object {
        const val GRAPHIC_HEIGHT = 124
        const val TOTAL_LEVEL_STEP = 25
        const val VOWELS = "AEIOUaeiou"

        val TOTAL_STATS: List<StatType> by lazy {
            listOf(
                stats.attack,
                stats.defence,
                stats.strength,
                stats.hitpoints,
                stats.ranged,
                stats.prayer,
                stats.magic,
                stats.cooking,
                stats.woodcutting,
                stats.fletching,
                stats.fishing,
                stats.firemaking,
                stats.crafting,
                stats.smithing,
                stats.mining,
                stats.herblore,
                stats.agility,
                stats.thieving,
                stats.slayer,
                stats.farming,
                stats.runecrafting,
                stats.hunter,
                stats.construction,
            )
        }
    }
}
