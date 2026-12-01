package org.rsmod.content.skills.hunter.configs

import org.rsmod.api.type.refs.synth.SynthReferences

/** Hunter2 sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object HunterExtraSynths : SynthReferences() {
    val pit_lay = find("hunter2_pit_lay")
    val pit_dismantle = find("hunter2_pit_dismantle")
    val pit_tease = find("cox_guardian_sweep")
    val pit_jump = find("hunter2_pit_jump")
    val net_throw = find("cox_res_2623")
    val birdhouse_make = find("skill_cutting")
    val birdhouse_pickup = find("hunter2_birdhouse_pickup")
    val broav_bait = find("put_down")
    val herbiboar_kick = find("human_unarmedblock")
    val herbiboar_stun = find("hunter2_herbiboar_stun")
    val herbiboar_harvest = find("hunter2_herbiboar_harvest")
    val impling_miss = find("hunter2_impling_miss")
    val impling_release = find("hunter2_impling_release")
}
