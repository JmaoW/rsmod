package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** GauntletExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object GauntletExtraSynths : SynthReferences() {
    val mine_yield = find("toa_het_seal_hit")
    val roots_area = find("gauntletextra_roots_area")
    val roots_spent = find("tree_fall_sound")
    val linum_yield = find("pick")
    val full = find("pillory_wrong")
}
