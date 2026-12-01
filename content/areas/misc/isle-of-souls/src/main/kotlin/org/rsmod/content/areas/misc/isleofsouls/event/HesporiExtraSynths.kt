package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** HesporiExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object HesporiExtraSynths : SynthReferences() {
    val wave = find("farming_hespori_wave")
    val vines_throw = find("farming_hespori_vines_throw")
    val vines_land = find("farming_hespori_vines_land")
    val vines_loosen = find("farming_hespori_vines_loosen")
    val harvest = find("farming_hespori_harvest")
}
