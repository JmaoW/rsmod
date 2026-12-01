package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** ThermyExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object ThermyExtraSynths : SynthReferences() {
    val spawn = find("thermyextra_spawn")
    val pool_spawn = find("thermyextra_pool_spawn")
    val pool_protect = find("thermyextra_pool_protect")
    val orb_launch = find("thermy_attack")
    val magic_launch = find("thermyextra_magic_launch")
    val orb_impact = find("tobextra_verzik_green_land")
    val special_launch = find("thermyextra_special_launch")
    val special_land = find("thermyextra_special_land")
}
