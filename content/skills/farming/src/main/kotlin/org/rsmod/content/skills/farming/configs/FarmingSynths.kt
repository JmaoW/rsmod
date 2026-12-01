package org.rsmod.content.skills.farming.configs

import org.rsmod.api.type.refs.synth.SynthReferences

/** Farming sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object FarmingSynths : SynthReferences() {
    val rake = find("cox_res_2442")
    val plant = find("cox_res_2432")
    val dig = find("cox_res_1470")
    val pick = find("cox_res_2437")
    val compost = find("farming_compost")
    val prune = find("farming_prune")
    val crystal_shatter = find("dragon_mace_special")
    val scarecrow = find("farming_scarecrow")
    val fill_can = find("farming_fill_can")
    val bin_close = find("farming_bin_close")
    val bin_open = find("farming_bin_open")
    val bin_take = find("farming_bin_take")
    val fill_bin = find("farming_fill_bin")
    val hespori_wave = find("farming_hespori_wave")
    val hespori_vines_throw = find("farming_hespori_vines_throw")
    val hespori_vines_land = find("farming_hespori_vines_land")
    val hespori_vines_loosen = find("farming_hespori_vines_loosen")
    val hespori_harvest = find("farming_hespori_harvest")
}
