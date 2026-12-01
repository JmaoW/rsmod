package org.rsmod.content.areas.misc.isleofsouls.makeover

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences

object MakeoverInterfaces : InterfaceReferences() {
    /**
     * The character creator (interface 679), framed with `steelborder_noclose`: no close button.
     */
    val player_design = find("player_design")
}

/**
 * The creator's buttons. The arrows, body-type buttons and Confirm already send op1 from the cache
 * (component flag 2). The pronoun list is built by the client under [pronouns_buttons]; each pick
 * is a child op, sub 1..3 for enum 5500 keys 0..2, and needs `ifSetEvents` to show and send.
 */
object MakeoverComponents : ComponentReferences() {
    val head_left = find("player_design:head_left")
    val head_right = find("player_design:head_right")
    val jaw_left = find("player_design:jaw_left")
    val jaw_right = find("player_design:jaw_right")
    val torso_left = find("player_design:torso_left")
    val torso_right = find("player_design:torso_right")
    val arms_left = find("player_design:arms_left")
    val arms_right = find("player_design:arms_right")
    val hands_left = find("player_design:hands_left")
    val hands_right = find("player_design:hands_right")
    val legs_left = find("player_design:legs_left")
    val legs_right = find("player_design:legs_right")
    val feet_left = find("player_design:feet_left")
    val feet_right = find("player_design:feet_right")

    val hair_col_left = find("player_design:hair_left")
    val hair_col_right = find("player_design:hair_right")
    val torso_col_left = find("player_design:torso_col_left")
    val torso_col_right = find("player_design:torso_col_right")
    val legs_col_left = find("player_design:legs_col_left")
    val legs_col_right = find("player_design:legs_col_right")
    val feet_col_left = find("player_design:feet_col_left")
    val feet_col_right = find("player_design:feet_col_right")
    val skin_left = find("player_design:skin_left")
    val skin_right = find("player_design:skin_right")

    val body_a = find("player_design:gender_male")
    val body_b = find("player_design:gender_female")
    val pronouns_buttons = find("player_design:pronouns_buttons")
    val player = find("player_design:player")
    val confirm = find("player_design:confirm")
}

object MakeoverNpcs : NpcReferences() {
    val makeover_mage = find("makeover_mage")
}

object MakeoverVarBits : VarBitReferences() {
    /** Highlights the body-type button: 0 = A, 1 = B (in varp `tutorial_temp`). */
    val design_bodytype = find("player_design_bodytype")

    /** The pronoun the dropdown shows (enum 5500 key); the creator and settings both read it. */
    val pronouns = find("settings_transmit_pronouns")
}

object MakeoverTimers : TimerReferences() {
    /** Re-sends the creator's player model a tick after a change, once the client has the look. */
    val refresh = find("player_design_refresh")
}

/** The saved look. Needs `packCache`. */
internal object MakeoverVarpBuilder : VarpBuilder() {
    init {
        build("isle_look_designed") { permanent = true }
        build("isle_look_kits_a") { permanent = true }
        build("isle_look_kits_b") { permanent = true }
        build("isle_look_kits_c") { permanent = true }
        build("isle_look_kits_d") { permanent = true }
        build("isle_look_colours") { permanent = true }
    }
}

/**
 * Kits are stored as kit + 1 (0 = never saved, so -1 "none" fits), two to a varp in 16-bit halves.
 * [kits_d] also holds the body type (bits 16-17) and pronoun (bits 18-19). [colours] holds the five
 * colours in 6-bit fields.
 */
object MakeoverVarps : VarpReferences() {
    /** 1 once the player has confirmed a character; until then the creator opens at login. */
    val designed = find("isle_look_designed")
    val kits_a = find("isle_look_kits_a")
    val kits_b = find("isle_look_kits_b")
    val kits_c = find("isle_look_kits_c")
    val kits_d = find("isle_look_kits_d")
    val colours = find("isle_look_colours")
}
