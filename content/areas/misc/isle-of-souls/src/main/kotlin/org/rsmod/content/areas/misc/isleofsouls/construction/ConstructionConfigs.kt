package org.rsmod.content.areas.misc.isleofsouls.construction

import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.synth.SynthReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.api.type.refs.varp.VarpReferences

typealias poh_interfaces = PohInterfaces

typealias poh_components = PohComponents

typealias poh_varbits = PohVarBits

typealias poh_varps = PohVarps

typealias poh_seqs = PohSeqs

typealias poh_synths = PohSynths

typealias poh_spotanims = PohSpotanims

typealias poh_npcs = PohNpcs

typealias poh_locs = PohLocs

typealias poh_objs = PohObjs

object PohInterfaces : InterfaceReferences() {
    /** The build menu of a furniture hotspot. */
    val furniture_creation = find("poh_furniture_creation")

    /** The room list of a door hotspot. */
    val add_room = find("poh_add_room")

    /** House Options, opened from the settings tab. */
    val options = find("poh_options")

    /** "Loading..." over the scene while a house is drawn. */
    val loading = find("poh_loading")

    val jewellery_box = find("poh_jewellery_box")

    /** The lectern's tablet list. */
    val teletabs = find("teletabs_craft_if")

    /** The workbench's category list. */
    val furniture_menu = find("poh_furniture_creation_menu")
}

object PohComponents : ComponentReferences() {
    /** The build menu's rows: a pick is a pause button with the row (1-based) as sub. */
    val furniture_contents = find("poh_furniture_creation:contents")

    /** The room list: a pick is a pause button with the room's id as sub. */
    val add_room_list = find("poh_add_room:list")

    val options_viewer = find("poh_options:viewer")
    val options_build_on = find("poh_options:build_mode_on")
    val options_build_off = find("poh_options:build_mode_off")
    val options_tele_on = find("poh_options:tele_on")
    val options_tele_off = find("poh_options:tele_off")
    val options_default_build_on = find("poh_options:default_build_mode_on")
    val options_default_build_off = find("poh_options:default_build_mode_off")
    val options_doors_closed = find("poh_options:doors_closed")
    val options_doors_open = find("poh_options:doors_open")
    val options_doors_none = find("poh_options:doors_none")
    val options_expel = find("poh_options:expel_guests")
    val options_leave = find("poh_options:leave_house")
    val options_call_servant = find("poh_options:call_servant")
    val options_roomcount = find("poh_options:roomcount")

    val teletabs_make_1 = find("teletabs_craft_if:make_1")
    val teletabs_make_5 = find("teletabs_craft_if:make_5")
    val teletabs_make_10 = find("teletabs_craft_if:make_10")
    val teletabs_make_x = find("teletabs_craft_if:make_x")
    val teletabs_make_all = find("teletabs_craft_if:make_all")
    val teletabs_confirm = find("teletabs_craft_if:confirm")
    val teletabs_tabs = (1..21).map { find("teletabs_craft_if:tab_$it") }

    val furniture_menu_list = find("poh_furniture_creation_menu:poh_furnituremenu")
    val furniture_menu_scrollbar = find("poh_furniture_creation_menu:scrollbar")

    /** The settings tab's House Options button. */
    val settings_house_options = find("settings_side:houseoptions")
}

object PohVarBits : VarBitReferences() {
    val building_mode = find("poh_building_mode")
    val house_style = find("poh_house_style")
    val house_location = find("poh_house_location")
    val doors_option = find("poh_doors_option")
    val teleport_inside = find("poh_tele_toggle")
    val default_building_mode = find("poh_teleport_building_mode")
    val jewellery_box_last = find("poh_jewellerybox_multi")
    val tablet_to_make = find("tablet_to_make")
    val tablet_spellbook = find("tablet_spellbook")
}

object PohVarps : VarpReferences() {
    val teletab_enum = find("teletab_enum")
    val makexcrafting = find("makexcrafting")
}

object PohSeqs : SeqReferences() {
    val build = find("human_poh_build")
    val remove = find("human_throw_away")
    val climb_ladder = find("human_reachforladder")
    val cast_teleport = find("human_castteleport")
    val cast_teleport_reverse = find("human_castteleport_reverse")
    val smash_tablet = find("poh_smash_magic_tablet")
    val absorb_tablet = find("poh_absorb_tablet_teleport")
    val pool_drink = find("poh_pool_drink")
    val light_torch = find("human_light_torch")
    val pray = find("human_pray")
    val offer_bones = find("human_cooking")
    val create_tablet = find("poh_create_magic_tablet")
}

object PohSpotanims : SpotanimReferences() {
    val teleport = find("teleport_casting")
    val tablet = find("poh_absorb_tablet_magic")
    val offer_bones = find("poh_bone_sacrifice")
}

object PohSynths : SynthReferences() {
    /** The hammer of a build (synth 938; our symbols name it after Apmeken's repair). */
    val build = find("toa_apmeken_repair")
}

object PohNpcs : NpcReferences() {
    val estate_agent = find("poh_estate_agent")
    val sawmill_operator = find("poh_sawmill_opp")
}

object PohLocs : LocReferences() {
    /** The house portal in the Soul Wars lobby: Enter, Home, Build mode, Friend's house. */
    val house_portal = find("poh_rimmington_portal")

    /** A house's exit portal: Enter, Lock, -, -, Remove. */
    val exit_portal = find("poh_exit_portal")
}

object PohObjs : ObjReferences() {
    val saw = find("poh_saw")
    val hammer = find("hammer")
    val logs = find("logs")
    val oak_logs = find("oak_logs")
    val teak_logs = find("teak_logs")
    val mahogany_logs = find("mahogany_logs")
    val plank = find("woodplank")
    val plank_oak = find("plank_oak")
    val plank_teak = find("plank_teak")
    val plank_mahogany = find("plank_mahogany")
    val nails = find("nails")
    val nails_bronze = find("nails_bronze")
    val nails_iron = find("nails_iron")
    val nails_black = find("nails_black")
    val nails_mithril = find("nails_mithril")
    val nails_adamant = find("nails_adamant")
    val nails_rune = find("nails_rune")
    val house_tablet = find("poh_tablet_teleporttohouse")
    val tinderbox = find("tinderbox")
    val marrentill = find("marentill")
    val soft_clay = find("softclay")
    val bucket_empty = find("bucket_empty")
    val bucket_water = find("bucket_water")
    val jug_empty = find("jug_empty")
    val jug_water = find("jug_water")
    val bowl_empty = find("bowl_empty")
    val bowl_water = find("bowl_water")
    val vial_empty = find("vial_empty")
    val vial_water = find("vial_water")
}
