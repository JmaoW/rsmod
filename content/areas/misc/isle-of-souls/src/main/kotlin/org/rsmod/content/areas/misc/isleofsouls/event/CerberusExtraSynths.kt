package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** CerberusExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object CerberusExtraSynths : SynthReferences() {
    val howl = find("cerberusextra_howl")
    val spray = find("cerberusextra_spray")
    val souls_gone = find("cerberusextra_souls_gone")
    val bryophyta_impact = find("earthblast_hit")
}
