package org.rsmod.content.areas.misc.isleofsouls.supplies

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.varp.VarpReferences

typealias supply_objs = SupplyObjs

typealias supply_npcs = SupplyNpcs

typealias supply_varps = SupplyVarps

/** Every item the global supplies table, the boss bonuses, the crate and the rations hand out. */
object SupplyObjs : ObjReferences() {
    // Cooked food (the sustain layer, the crate and the rations).
    val lobster = find("lobster")
    val swordfish = find("swordfish")
    val monkfish = find("monkfish")
    val shark = find("shark")
    val karambwan = find("tbwt_cooked_karambwan")

    // Raw fish (the stockpile layer), from the best down to the step-down floor.
    val raw_manta_ray = find("raw_mantaray")
    val raw_anglerfish = find("raw_anglerfish")
    val raw_shark = find("raw_shark")
    val raw_monkfish = find("raw_monkfish")
    val raw_swordfish = find("raw_swordfish")
    val raw_lobster = find("raw_lobster")
    val raw_tuna = find("raw_tuna")
    val raw_salmon = find("raw_salmon")
    val raw_trout = find("raw_trout")
    val raw_shrimps = find("raw_shrimp")

    // Grimy herbs and unfinished potions of the potion kits.
    val grimy_toadflax = find("unidentified_toadflax")
    val grimy_snapdragon = find("unidentified_snapdragon")
    val grimy_ranarr = find("unidentified_ranarr")
    val grimy_harralander = find("unidentified_harralander")
    val grimy_tarromin = find("unidentified_tarromin")
    val grimy_guam = find("unidentified_guam")
    val toadflax_unf = find("toadflaxvial")
    val snapdragon_unf = find("snapdragonvial")
    val ranarr_unf = find("ranarrvial")
    val harralander_unf = find("harralandervial")
    val tarromin_unf = find("tarrominvial")
    val guam_unf = find("guamvial")

    // The kits' secondaries.
    val crushed_nest = find("crushed_bird_nest")
    val red_spiders_eggs = find("red_spiders_eggs")
    val snape_grass = find("snape_grass")
    val limpwurt_root = find("limpwurt_root")
    val eye_of_newt = find("eye_of_newt")

    // Finished potions (four doses).
    val prayer_potion = find("4doseprayerrestore")
    val super_restore = find("4dose2restore")
    val anti_venom_plus = find("antivenom+4")
    val anti_venom = find("antivenom4")
    val extended_super_antifire = find("4dose4antidragon")
    val extended_antifire = find("4dose2antidragon")
    val superantipoison = find("4dose2antipoison")
    val magic_potion = find("4dose1magic")
    val super_combat = find("4dose2combat")
    val super_strength = find("4dose2strength")
    val ranging_potion = find("4doserangerspotion")

    // The lower doses, counted with the four-dose ones when the sustain layer checks a pack.
    val prayer_potion3 = find("3doseprayerrestore")
    val prayer_potion2 = find("2doseprayerrestore")
    val prayer_potion1 = find("1doseprayerrestore")
    val super_restore3 = find("3dose2restore")
    val super_restore2 = find("2dose2restore")
    val super_restore1 = find("1dose2restore")
}

object SupplyNpcs : NpcReferences() {
    /** A'abla, the nurse of Emir's Arena, who becomes Nurse Milo ([NurseMiloNpcEdits]). */
    val nurse_milo = find("duel_nurse1")
}

/** What a player has had from the supplies. Saved. */
object SupplyVarps : VarpReferences() {
    /** Boss kills that counted towards the supply crate, all bosses together. */
    val boss_kills = find("isle_supplies_boss_kills")

    /** The playtime (in ticks, varp `playtime`) when the player last collected a ration. */
    val ration_at = find("isle_supplies_ration_at")
}

internal object SupplyVarpBuilder : VarpBuilder() {
    init {
        build("isle_supplies_boss_kills") { permanent = true }
        build("isle_supplies_ration_at") { permanent = true }
    }
}

/**
 * Nurse Milo's look, made from A'abla (`duel_nurse1`). She keeps A'abla's four recolours, apart
 * from her skin: the models' skin colour (4550) goes to a pale peach instead of A'abla's dark brown
 * (6705). Colours are the client's 16-bit HSL, read with `tools/echo/modelcolours.py duel_nurse1`.
 */
object NurseMiloLook {
    const val NAME = "Nurse Milo"

    /** The skin colour in A'abla's models. */
    const val SKIN = 4550

    /** h 4, s 3, l 95 (about #dab8a0). A'abla's own is 6705 (h 6, s 4, l 49, about #986d2a). */
    const val PALE_SKIN = 4575

    /** A'abla's recolours in the cache, with the skin pair changed. */
    val RECOLOURS = listOf(8741 to 43228, 25238 to 43228, 7952 to 54397, SKIN to PALE_SKIN)
}

/**
 * Renames A'abla to Nurse Milo, gives her a pale skin and sets her options: "Talk-to" (op1),
 * "Heal" (op2, see [NurseMilo]) and "Collect" (op3, her rations). The type is A'abla's own, so the
 * A'abla that the world spawns place at Emir's Arena becomes Nurse Milo too. Needs `packCache`.
 */
internal object NurseMiloNpcEdits : NpcEditor() {
    init {
        edit(supply_npcs.nurse_milo) {
            name = NurseMiloLook.NAME
            recolours(NurseMiloLook.RECOLOURS)
            op1 = "Talk-to"
            op2 = "Heal"
            op3 = "Collect"
        }
    }
}
