package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** GuardiansExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object GuardiansExtraSynths : SynthReferences() {
    val fling_a = find("toa_baba_flyback")
    val fling_b = find("guardians_bell")
    val cone_a = find("guardiansextra_cone_a")
    val cone_b = find("guardiansextra_cone_b")
    val stone_blast = find("guardiansextra_stone_blast")
    val rockfall = find("guardians_rockfall")
}
