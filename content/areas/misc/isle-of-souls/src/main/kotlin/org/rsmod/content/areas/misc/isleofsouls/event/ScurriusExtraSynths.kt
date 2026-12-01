package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** ScurriusExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object ScurriusExtraSynths : SynthReferences() {
    val magic_impact = find("scurriusextra_magic_impact")
    val ranged_impact = find("scurriusextra_ranged_impact")
    val debris = find("scurriusextra_debris")
    val climb = find("scurriusextra_climb")
    val eat = find("cox_eat")
    val splash = find("spellfail")
}
