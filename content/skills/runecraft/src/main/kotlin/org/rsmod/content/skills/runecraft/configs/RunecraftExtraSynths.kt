package org.rsmod.content.skills.runecraft.configs

import org.rsmod.api.type.refs.synth.SynthReferences

/** Runecraft sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object RunecraftExtraSynths : SynthReferences() {
    val abyss_cast = find("tele_other_cast")
    val portal = find("teleport_all")
    val curse_cast = find("curse_cast_and_fire")
    val curse_impact = find("curse_hit")
    val ash_scatter = find("runecraft_ash_scatter")
}
