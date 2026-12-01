package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/** ZulrahExtra sounds from tsps's captures (see docs/isle_of_souls_audio_plan.md). */
object ZulrahExtraSynths : SynthReferences() {
    val ranged_impact = find("cox_res_224")
    val magic_impact = find("firewave_hit")
    val cloud_land = find("cox_ice_thaw")
    val cloud_gone_a = find("zulrahextra_cloud_gone_a")
    val cloud_gone_b = find("zulrahextra_cloud_gone_b")
    val snakeling_land = find("zulrahextra_snakeling_land")
    val snakeling_melee = find("zulrahextra_snakeling_melee")
    val rise = find("zulrahextra_rise")
    val tail_strike = find("cox_tekton_step")
}
