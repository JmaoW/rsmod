package org.rsmod.content.areas.misc.isleofsouls.makeover

import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.ui.ifOpenMainModal
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.ui.ifSetPlayerModelSelf
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onIfClose
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc4
import org.rsmod.api.script.onPlayerInit
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.events.EventBus
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.player.Appearance
import org.rsmod.game.map.Direction
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Asks for the character creator, unlocked and starting from the player's look (a house wardrobe,
 * dresser or shaving stand; the Makeover Mage opens it the same way).
 */
class OpenPlayerDesign(val player: Player) : UnboundEvent

/**
 * The character creator (interface 679, `player_design`).
 *
 * A player who has never confirmed a character gets it at login, locked: no close button (the frame
 * is `steelborder_noclose`), escape, clicking the world and interacting do nothing
 * ([Player.modalLock]), and only Confirm closes it. The Makeover Mage in the Soul Wars lobby opens
 * the same screen starting from the player's current look; that one can be walked away from, which
 * puts the old look back. Only Confirm saves.
 *
 * The arrows change the player's real appearance so the preview shows it. The preview component
 * copies the look the client has when `IF_SETPLAYERMODEL_SELF` arrives, and the appearance update
 * goes out after the tick's other packets, so the model is re-sent a tick later
 * ([MakeoverTimers.refresh]).
 *
 * The kit lists are the cache's selectable identkits for each body part (body type A parts 0-6, B
 * parts 7-13), in id order. Colour ranges are the client's recolour palette sizes (hair 25, torso
 * 29, legs 29, feet 6, skin 13); every skin tone is offered, the unlockable ones included.
 */
class PlayerDesignScript
@Inject
constructor(
    private val eventBus: EventBus,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
) : PluginScript() {
    /** The look each player had when they opened the creator from the mage, put back on close. */
    private val openedWith = WeakHashMap<Player, Look>()

    override fun ScriptContext.startup() {
        onGameStartup {
            val npc =
                Npc(npcTypes[MakeoverNpcs.makeover_mage], MAGE_SPAWN).standFacing(Direction.North)
            npcRepo.add(npc, Int.MAX_VALUE)
        }
        onPlayerInit { restore(player) }
        onPlayerLogin {
            if (player.vars[MakeoverVarps.designed] == 0) {
                openCreator(player, locked = true)
            }
        }
        onPlayerSoftTimer(MakeoverTimers.refresh) {
            player.clearSoftTimer(MakeoverTimers.refresh)
            if (player.ui.containsModal(MakeoverInterfaces.player_design)) {
                player.ifSetPlayerModelSelf(MakeoverComponents.player, copyObjs = false)
            }
        }
        onIfClose(MakeoverInterfaces.player_design) { closed(player) }
        onEvent<OpenPlayerDesign> { openCreator(player, locked = false) }

        onOpNpc1(MakeoverNpcs.makeover_mage) { talk(it.npc) }
        onOpNpc4(MakeoverNpcs.makeover_mage) { openFromMage() }

        for ((slot, buttons) in KIT_BUTTONS.withIndex()) {
            onIfModalButton(buttons.first) { stepKit(player, slot, -1) }
            onIfModalButton(buttons.second) { stepKit(player, slot, +1) }
        }
        for ((index, buttons) in COLOUR_BUTTONS.withIndex()) {
            onIfModalButton(buttons.first) { stepColour(player, index, -1) }
            onIfModalButton(buttons.second) { stepColour(player, index, +1) }
        }
        onIfModalButton(MakeoverComponents.body_a) { setBodyType(player, BODY_A) }
        onIfModalButton(MakeoverComponents.body_b) { setBodyType(player, BODY_B) }
        onIfModalButton(MakeoverComponents.pronouns_buttons) { setPronoun(player, it.comsub - 1) }
        onIfModalButton(MakeoverComponents.confirm) { confirm() }
    }

    // Opening and closing
    // ---------------------------------------------------------------------------------------------

    private suspend fun ProtectedAccess.talk(npc: Npc) {
        startDialogue(npc) {
            chatNpc(happy, "Fancy a new look? Pick whatever you like, it's on the house.")
        }
        openFromMage()
    }

    private fun ProtectedAccess.openFromMage() {
        openCreator(player, locked = false)
    }

    private fun openCreator(player: Player, locked: Boolean) {
        openedWith[player] = Look.of(player.appearance)
        player.ifOpenMainModal(MakeoverInterfaces.player_design, eventBus)
        player.modalLock = locked
        player.ifSetEvents(MakeoverComponents.pronouns_buttons, 1..PRONOUN_COUNT, IfEvent.Op1)
        syncScreen(player)
        player.ifSetPlayerModelSelf(MakeoverComponents.player, copyObjs = false)
        queueRefresh(player)
    }

    private fun ProtectedAccess.confirm() {
        save(player)
        openedWith.remove(player)
        player.modalLock = false
        ifClose()
    }

    /** Closed without Confirm (walked off, escape, logout): the look goes back to what it was. */
    private fun closed(player: Player) {
        player.clearSoftTimer(MakeoverTimers.refresh)
        val previous = openedWith.remove(player) ?: return
        previous.applyTo(player.appearance)
        VarPlayerIntMapSetter.set(player, MakeoverVarBits.pronouns, previous.pronoun)
    }

    // Changes
    // ---------------------------------------------------------------------------------------------

    private fun stepKit(player: Player, slot: Int, step: Int) {
        val appearance = player.appearance
        val choices = kitChoices(appearance.bodyType, slot)
        val current = appearance.identKitSnapshot()[slot].toInt()
        val index = choices.indexOf(current)
        val next =
            if (index == -1) {
                choices.first()
            } else {
                choices[Math.floorMod(index + step, choices.size)]
            }
        appearance.setIdentKit(slot, next)
        queueRefresh(player)
    }

    private fun stepColour(player: Player, index: Int, step: Int) {
        val appearance = player.appearance
        val current = appearance.coloursSnapshot()[index].toInt() and 0xFF
        appearance.setColour(index, Math.floorMod(current + step, COLOUR_COUNTS[index]))
        queueRefresh(player)
    }

    /** A new body type takes that type's default kits; colours stay. */
    private fun setBodyType(player: Player, bodyType: Int) {
        val appearance = player.appearance
        if (appearance.bodyType == bodyType) {
            return
        }
        appearance.bodyType = bodyType
        val defaults = if (bodyType == BODY_B) DEFAULT_KITS_B else DEFAULT_KITS_A
        for ((slot, kit) in defaults.withIndex()) {
            appearance.setIdentKit(slot, kit)
        }
        syncScreen(player)
        queueRefresh(player)
    }

    private fun setPronoun(player: Player, pronoun: Int) {
        if (pronoun !in 0 until PRONOUN_COUNT) {
            return
        }
        player.appearance.pronoun = pronoun
        VarPlayerIntMapSetter.set(player, MakeoverVarBits.pronouns, pronoun)
    }

    /** The body-type highlight and pronoun label read these vars. */
    private fun syncScreen(player: Player) {
        VarPlayerIntMapSetter.set(
            player,
            MakeoverVarBits.design_bodytype,
            player.appearance.bodyType,
        )
        VarPlayerIntMapSetter.set(player, MakeoverVarBits.pronouns, player.appearance.pronoun)
    }

    private fun queueRefresh(player: Player) {
        player.softTimer(MakeoverTimers.refresh, 1)
    }

    // Saving
    // ---------------------------------------------------------------------------------------------

    private fun save(player: Player) {
        val look = Look.of(player.appearance)
        val kits = look.kits.map { (it + 1) and 0xFFFF }
        VarPlayerIntMapSetter.set(player, MakeoverVarps.kits_a, kits[0] or (kits[1] shl 16))
        VarPlayerIntMapSetter.set(player, MakeoverVarps.kits_b, kits[2] or (kits[3] shl 16))
        VarPlayerIntMapSetter.set(player, MakeoverVarps.kits_c, kits[4] or (kits[5] shl 16))
        val extra = kits[6] or (look.bodyType shl 16) or (look.pronoun shl 18)
        VarPlayerIntMapSetter.set(player, MakeoverVarps.kits_d, extra)
        var colours = 0
        for ((i, colour) in look.colours.withIndex()) {
            colours = colours or ((colour and COLOUR_MASK) shl (i * COLOUR_BITS))
        }
        VarPlayerIntMapSetter.set(player, MakeoverVarps.colours, colours)
        VarPlayerIntMapSetter.set(player, MakeoverVarps.designed, 1)
    }

    /** Puts the saved look on the player at login. Nothing is saved until the first Confirm. */
    private fun restore(player: Player) {
        val a = player.vars[MakeoverVarps.kits_a]
        if (a == 0) {
            return
        }
        val b = player.vars[MakeoverVarps.kits_b]
        val c = player.vars[MakeoverVarps.kits_c]
        val d = player.vars[MakeoverVarps.kits_d]
        val packed = player.vars[MakeoverVarps.colours]
        val halves = intArrayOf(a, a ushr 16, b, b ushr 16, c, c ushr 16, d)
        val look =
            Look(
                kits = halves.map { (it and 0xFFFF) - 1 },
                colours = (0 until 5).map { (packed ushr (it * COLOUR_BITS)) and COLOUR_MASK },
                bodyType = (d ushr 16) and 0x3,
                pronoun = (d ushr 18) and 0x3,
            )
        look.applyTo(player.appearance)
        VarPlayerIntMapSetter.set(player, MakeoverVarBits.pronouns, look.pronoun)
    }

    private data class Look(
        val kits: List<Int>,
        val colours: List<Int>,
        val bodyType: Int,
        val pronoun: Int,
    ) {
        fun applyTo(appearance: Appearance) {
            appearance.bodyType = bodyType
            appearance.pronoun = pronoun
            for ((slot, kit) in kits.withIndex()) {
                appearance.setIdentKit(slot, kit)
            }
            for ((index, colour) in colours.withIndex()) {
                appearance.setColour(index, colour)
            }
        }

        companion object {
            fun of(appearance: Appearance): Look =
                Look(
                    kits = appearance.identKitSnapshot().map { it.toInt() },
                    colours = appearance.coloursSnapshot().map { it.toInt() and 0xFF },
                    bodyType = appearance.bodyType,
                    pronoun = appearance.pronoun,
                )
        }
    }

    internal companion object {
        /** In the Soul Wars lobby, facing north. */
        val MAGE_SPAWN = CoordGrid(2208, 2855, 0)

        const val BODY_A = 0
        const val BODY_B = 1
        const val PRONOUN_COUNT = 3
        const val COLOUR_BITS = 6
        const val COLOUR_MASK = (1 shl COLOUR_BITS) - 1

        /** Hair, torso, legs, feet, skin (the 8 standard tones and the 5 unlockable ones). */
        val COLOUR_COUNTS = intArrayOf(25, 29, 29, 6, 13)

        /**
         * Head, jaw, torso, arms, hands, legs, feet: the game's default character for each body
         * type, identified from the cache's identkit models. A: bald (no hair faces), goatee, plain
         * top, short sleeves, wristbands (grey faces), plain trousers, boots. B: the same with a
         * short top showing the midriff and no jaw. Type A matches the engine's default appearance.
         */
        val DEFAULT_KITS_A = intArrayOf(0, 10, 18, 26, 33, 36, 42)
        val DEFAULT_KITS_B = intArrayOf(45, -1, 56, 61, 67, 70, 79)

        /** Selectable identkits by body part (A: parts 0-6, B: parts 7-13), from the cache. */
        private val KITS_A: List<List<Int>> =
            listOf(
                (0..9) + (129..134) + (144..151) + (201..247),
                (10..17) + (111..117) + listOf(153),
                (18..25) + (105..110) + (254..259),
                (26..32) + (84..88) + (260..264),
                listOf(33, 34),
                (36..41) + (100..104) + (281..291),
                listOf(42, 43),
            )

        private val KITS_B: List<List<Int>> =
            listOf(
                (45..55) + (118..128) + listOf(141, 142, 143, 152) + (154..200),
                // Type B can also go without a jaw kit, its traditional default.
                listOf(-1) + (292..306),
                (56..60) + (89..94) + (265..273),
                (61..66) + (95..99) + (248..253),
                listOf(67, 68),
                (70..78) + (135..140) + (274..280),
                listOf(79, 80),
            )

        fun kitChoices(bodyType: Int, slot: Int): List<Int> =
            if (bodyType == BODY_B) KITS_B[slot] else KITS_A[slot]

        private val KIT_BUTTONS: List<Pair<ComponentType, ComponentType>> =
            with(MakeoverComponents) {
                listOf(
                    head_left to head_right,
                    jaw_left to jaw_right,
                    torso_left to torso_right,
                    arms_left to arms_right,
                    hands_left to hands_right,
                    legs_left to legs_right,
                    feet_left to feet_right,
                )
            }

        private val COLOUR_BUTTONS: List<Pair<ComponentType, ComponentType>> =
            with(MakeoverComponents) {
                listOf(
                    hair_col_left to hair_col_right,
                    torso_col_left to torso_col_right,
                    legs_col_left to legs_col_right,
                    feet_col_left to feet_col_right,
                    skin_left to skin_right,
                )
            }
    }
}
