package org.rsmod.content.other.runepouch.configs

import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.enums.EnumReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.game.type.enums.EnumType
import org.rsmod.game.type.obj.UnpackedObjType

typealias rune_pouch_interfaces = RunePouchInterfaces

typealias rune_pouch_components = RunePouchComponents

typealias rune_pouch_varbits = RunePouchVarBits

typealias rune_pouch_enums = RunePouchEnums

typealias rune_pouch_bank_components = RunePouchBankComponents

typealias rune_pouch_loadout_varbits = RunePouchLoadoutVarBits

typealias rune_pouch_objs = RunePouchObjs

object RunePouchInterfaces : InterfaceReferences() {
    val rune_pouch = find("rune_pouch")
    /** Mounted on the inventory tab while the pouch screen is open, as the official game does. */
    val invoverlay_noops = find("invoverlay_noops")
}

object RunePouchComponents : ComponentReferences() {
    /** The pouch's slots: comsub 0 to 5 are pouch slots 1 to 6 (cs2 `rune_pouch_drawpouch`). */
    val pouch = find("rune_pouch:pouch")
    /** The inventory drawn inside the screen: comsub is the inventory slot (inv 93). */
    val inventory = find("rune_pouch:inventory")
    val quantity_1 = find("rune_pouch:1")
    val quantity_5 = find("rune_pouch:5")
    val quantity_x = find("rune_pouch:x")
    val quantity_all = find("rune_pouch:all")
}

object RunePouchVarBits : VarBitReferences() {
    /** The quantity buttons' pick: 0 = 1, 1 = 5, 2 = All, 3 = X (cs2 `rune_pouch_drawbutton`). */
    val selected_quantity = find("rune_pouch_selectedquantity")
    /** The remembered X amount, drawn as "Withdraw-N" / "Store-N" when above 0. */
    val custom_quantity = find("rune_pouch_customquantity")
}

object RunePouchEnums : EnumReferences() {
    /** Pouch rune type (the value of `rune_pouch_type_N`) -> rune obj; cs2 `rune_pouch_getslot`. */
    val index_to_rune: EnumType<Int, UnpackedObjType> = find("rune_pouch_index_to_rune")
}

/**
 * The rune pouch panel in the bank's side panel (interface `bankside`, 15), shown while varbit
 * `bank_viewcontainer` is 3 (rune pouch) or 4 (divine rune pouch).
 */
object RunePouchBankComponents : ComponentReferences() {
    /** The pouch's runes: comsub N is pouch slot N (1-based, cs2 4881). */
    val top = find("bankside:runepouch_top")
    /** "Deposit runes": every rune in the pouch into the bank. */
    val bank_all = find("bankside:runepouch_bankall")
    val dismiss = find("bankside:runepouch_dismiss")
    val loadout_a = find("bankside:runepouch_loadout_a")
    val loadout_b = find("bankside:runepouch_loadout_b")
    val loadout_c = find("bankside:runepouch_loadout_c")
    val loadout_d = find("bankside:runepouch_loadout_d")
    val load_a = find("bankside:runepouch_load_a")
    val load_b = find("bankside:runepouch_load_b")
    val load_c = find("bankside:runepouch_load_c")
    val load_d = find("bankside:runepouch_load_d")

    /** The four loadouts' slots: comsub N is loadout slot N (1-based, cs2 4885). */
    val loadouts = listOf(loadout_a, loadout_b, loadout_c, loadout_d)
    /** The four loadouts' "Load" buttons. */
    val loads = listOf(load_a, load_b, load_c, load_d)
}

/**
 * The bank's four rune pouch loadouts (a to d): per slot, a rune (an enum 982 key, 6 bits) and a
 * limit (14 bits, 0 for none). A few are split by the cache into `_bitsa`/`_bitsb`/`_bitsc` parts,
 * low bits first (cs2 4896 writes them, 4895 reads them).
 */
object RunePouchLoadoutVarBits : VarBitReferences() {
    val a_rune1_bitsa = find("rune_pouch_loadout_a_rune1_bitsa")
    val a_rune1_bitsb = find("rune_pouch_loadout_a_rune1_bitsb")
    val a_rune2_bitsa = find("rune_pouch_loadout_a_rune2_bitsa")
    val a_rune2_bitsb = find("rune_pouch_loadout_a_rune2_bitsb")
    val a_rune3 = find("rune_pouch_loadout_a_rune3")
    val a_rune4 = find("rune_pouch_loadout_a_rune4")
    val a_cap1 = find("rune_pouch_loadout_a_cap1")
    val a_cap2 = find("rune_pouch_loadout_a_cap2")
    val a_cap3 = find("rune_pouch_loadout_a_cap3")
    val a_cap4 = find("rune_pouch_loadout_a_cap4")
    val b_rune1 = find("rune_pouch_loadout_b_rune1")
    val b_rune2 = find("rune_pouch_loadout_b_rune2")
    val b_rune3 = find("rune_pouch_loadout_b_rune3")
    val b_rune4 = find("rune_pouch_loadout_b_rune4")
    val b_cap1 = find("rune_pouch_loadout_b_cap1")
    val b_cap2 = find("rune_pouch_loadout_b_cap2")
    val b_cap3 = find("rune_pouch_loadout_b_cap3")
    val b_cap4 = find("rune_pouch_loadout_b_cap4")
    val c_rune1 = find("rune_pouch_loadout_c_rune1")
    val c_rune2 = find("rune_pouch_loadout_c_rune2")
    val c_rune3 = find("rune_pouch_loadout_c_rune3")
    val c_rune4 = find("rune_pouch_loadout_c_rune4")
    val c_cap1 = find("rune_pouch_loadout_c_cap1")
    val c_cap2 = find("rune_pouch_loadout_c_cap2")
    val c_cap3 = find("rune_pouch_loadout_c_cap3")
    val c_cap4 = find("rune_pouch_loadout_c_cap4")
    val d_rune1 = find("rune_pouch_loadout_d_rune1")
    val d_rune2 = find("rune_pouch_loadout_d_rune2")
    val d_rune3 = find("rune_pouch_loadout_d_rune3")
    val d_rune4 = find("rune_pouch_loadout_d_rune4")
    val d_cap1 = find("rune_pouch_loadout_d_cap1")
    val d_cap2 = find("rune_pouch_loadout_d_cap2")
    val d_cap3_bitsa = find("rune_pouch_loadout_d_cap3_bitsa")
    val d_cap3_bitsb = find("rune_pouch_loadout_d_cap3_bitsb")
    val d_cap3_bitsc = find("rune_pouch_loadout_d_cap3_bitsc")
    val d_cap4 = find("rune_pouch_loadout_d_cap4")
}

object RunePouchObjs : ObjReferences() {
    /** The loadout rune picker's "Empty slot" entry answers with this obj (cs2 4885). */
    val empty_slot = find("pattern_lime_dummy")
}
