package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** DkExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object DkExtraSynths : SynthReferences() {
    val supreme_impact = find("spellfail")
    val prime_launch = find("waterwave_cast_and_fire")
    val prime_hit = find("dkextra_prime_hit")
    val supreme_launch = find("dkextra_supreme_launch")
    val supreme_hit = find("waterwave_hit")
    val prayers_a = find("dkextra_prayers_a")
    val prayers_b = find("dkextra_prayers_b")
    val surface = find("cox_shaman_acid")
    val volley = find("dkextra_volley")
}
