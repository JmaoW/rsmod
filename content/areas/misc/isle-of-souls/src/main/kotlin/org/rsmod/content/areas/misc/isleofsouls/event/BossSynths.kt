package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.type.refs.synth.SynthReferences

/**
 * Boss attack sounds from tsps's rsprox captures (`bosses/<boss>` plugins), named in `synth.sym`.
 * Each is the first launch sound of the attack, played to the player it targets; the follow-up
 * launch and impact sounds tsps also sends are left out.
 */
object BossSynths : SynthReferences() {
    val vorkath_melee = find("vorkath_melee")
    val vorkath_ranged = find("vorkath_ranged_launch")
    val vorkath_dragonfire = find("vorkath_dragonfire_launch")
    val vorkath_venom = find("vorkath_venom_launch")
    val vorkath_prayer = find("vorkath_prayer_launch")
    val vorkath_ice = find("vorkath_ice_launch")
    val zulrah_cloud = find("zulrah_cloud_spit")
    val zulrah_orb = find("zulrah_orb_spit")
    val scurrius_magic = find("scurrius_magic")
    val scurrius_ranged = find("scurrius_ranged")
    val scurrius_stomp = find("scurrius_stomp")
    val scurrius_stomp_2 = find("scurrius_stomp_2")
    val scurrius_summon = find("scurrius_summon")

    // Jad (Fight Caves and Inferno), from tsps's Inferno captures: the launch sounds only.
    // Kalphite Queen (Echo), Thermonuclear smoke devil and the Grotesque Guardians.
    val kq_echo_jaws = find("kq_echo_jaws")
    val kq_echo_claws = find("kq_echo_claws")
    val kq_echo_spine = find("kq_echo_spine")
    val kq_echo_cast = find("kq_echo_cast")
    val kq_echo_impact = find("kq_echo_impact")
    val thermy_attack = find("thermy_attack")
    val guardians_bell = find("guardians_bell")
    val guardians_rockfall = find("guardians_rockfall")
    val guardians_stun = find("toa_baba_slip")

    // Corrupted Hunllef (Echo).
    val hunllef_ranged = find("hunllef_echo_ranged")
    val hunllef_magic = find("hunllef_echo_magic")
    val hunllef_ranged_mid = find("watersurge_cast_and_fire")
    val hunllef_magic_mid = find("windwave_cast_and_fire")
    val hunllef_magic_impact = find("windwave_hit")
    val hunllef_prayer_mid = find("earthwave_cast_and_fire")
    val hunllef_prayer_impact = find("earthwave_hit")

    // Chambers of Xeric: launch sounds of the room monsters, from tsps's captures.
    val cox_spit = find("cox_spit")
    val cox_sting = find("cox_sting")
    val cox_vanguard_melee = find("cox_vanguard_melee")
    val cox_vanguard_ranged = find("cox_vanguard_ranged")
    val cox_vanguard_magic = find("cox_vanguard_magic")
    val cox_olm_magic = find("cox_olm_magic")
    val cox_olm_ranged = find("cox_olm_ranged")
    val cox_magic_cast = find("firewave_cast_and_fire")
    val cox_slam = find("firewave_hit")
    val cox_guardian_melee = find("halberd_swipe")
    val cox_mystic_fire = find("fireblast_cast_and_fire")
    val cox_mystic_curse = find("curse_cast_and_fire")

    val jad_melee = find("vorkath_melee")
    val jad_magic = find("firebreath")
    val jad_ranged = find("firewave_hit")
}
