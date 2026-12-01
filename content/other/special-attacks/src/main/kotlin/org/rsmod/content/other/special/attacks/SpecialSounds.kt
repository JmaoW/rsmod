package org.rsmod.content.other.special.attacks

import org.rsmod.api.specials.SpecialAttackManager
import org.rsmod.api.specials.SpecialAttackMap
import org.rsmod.api.specials.SpecialAttackRepository
import org.rsmod.api.specials.SpecialSound
import org.rsmod.api.type.refs.synth.SynthReferences
import org.rsmod.content.other.special.attacks.configs.sobjs
import org.rsmod.game.type.obj.ObjType

private typealias special_synths = SpecialSynths

/**
 * The sounds of the special attacks, from tsps's captures of live (`docs/special-attack-sounds.md`
 * and the Wiki's sound tables). They play to the attacker after the special succeeds, at the delays
 * live uses (client cycles). Live sends some as area sounds, which other players nearby also hear;
 * here every sound is private to the attacker, and the weapon's normal attack sound still plays.
 *
 * Left out: the Dark bow, battleaxe and axe specials, which play their own sounds in their own
 * code, and the specials tsps has no verified capture for.
 */
class SpecialSounds : SpecialAttackMap {
    override fun SpecialAttackRepository.register(manager: SpecialAttackManager) {
        for (group in groups()) {
            for (weapon in group.weapons) {
                registerSounds(weapon, *group.sounds)
            }
        }
    }

    private class Group(val weapons: List<ObjType>, val sounds: Array<SpecialSound>)

    private fun groups(): List<Group> =
        listOf(
            Group(
                listOf(sobjs.ags, sobjs.agsg, sobjs.br_ags, sobjs.deadman_blighted_ags, sobjs.deadman_ags, sobjs.bgs, sobjs.bgsg, sobjs.sgs, sobjs.sgsg, sobjs.zgs, sobjs.zgsg, sobjs.ancient_godsword, sobjs.br_ancient_godsword),
                arrayOf(SpecialSound(special_synths.godsword_special_attack)),
            ),
            Group(
                listOf(sobjs.dragon_claws, sobjs.br_dragon_claws, sobjs.dragon_claws_ornament, sobjs.bh_dragon_claws_corrupted, sobjs.deadman_blighted_dragon_claws),
                arrayOf(SpecialSound(special_synths.dragon_claws_special_1, 10), SpecialSound(special_synths.dragon_claws_special_2, 30), SpecialSound(special_synths.dragon_claws_special_3, 42), SpecialSound(special_synths.dragon_claws_special_3, 60)),
            ),
            Group(
                listOf(sobjs.bone_claws),
                arrayOf(SpecialSound(special_synths.burning_claws_special, 29), SpecialSound(special_synths.burning_claws_special, 60)),
            ),
            Group(
                listOf(sobjs.rune_claws),
                arrayOf(SpecialSound(special_synths.impale)),
            ),
            Group(
                listOf(sobjs.dragon_scimitar, sobjs.dragon_scimitar_ornament, sobjs.br_dragon_scimitar, sobjs.bh_dragon_scimitar_corrupted),
                arrayOf(SpecialSound(special_synths.sever)),
            ),
            Group(
                listOf(sobjs.dragon_halberd, sobjs.bh_dragon_halberd_corrupted),
                arrayOf(SpecialSound(special_synths.halberd_swipe)),
            ),
            Group(
                listOf(sobjs.dragon_warhammer, sobjs.br_dragon_warhammer, sobjs.statius_warhammer, sobjs.br_statius_warhammer, sobjs.dragon_warhammer_ornament, sobjs.statius_warhammer_bh, sobjs.bh_dragon_warhammer_corrupted),
                arrayOf(SpecialSound(special_synths.warhammer_smash)),
            ),
            Group(
                listOf(sobjs.granite_maul, sobjs.granite_maul_pretty, sobjs.br_granite_maul, sobjs.granite_maul_plus, sobjs.granite_maul_pretty_plus, sobjs.abyssal_bludgeon),
                arrayOf(SpecialSound(special_synths.quicksmash)),
            ),
            Group(
                listOf(sobjs.abyssal_whip, sobjs.abyssal_whip_lava, sobjs.abyssal_whip_ice, sobjs.br_abyssal_whip, sobjs.league_3_whip, sobjs.abyssal_tentacle, sobjs.league_3_whip_tentacle),
                arrayOf(SpecialSound(special_synths.energydrain)),
            ),
            Group(
                listOf(sobjs.brain_anchor, sobjs.bh_brain_anchor_imbue),
                arrayOf(SpecialSound(special_synths.anchor_sunder)),
            ),
            Group(
                listOf(sobjs.olaf2_brine_sabre),
                arrayOf(SpecialSound(special_synths.brine_saber_special)),
            ),
            Group(
                listOf(sobjs.magic_longbow),
                arrayOf(SpecialSound(special_synths.powershot)),
            ),
            Group(
                listOf(sobjs.excalibur),
                arrayOf(SpecialSound(special_synths.sanctuary)),
            ),
            Group(
                listOf(sobjs.acb, sobjs.br_acb),
                arrayOf(SpecialSound(special_synths.acb_special, 15)),
            ),
            Group(
                listOf(sobjs.emberlight),
                arrayOf(SpecialSound(special_synths.emberlight_special_1, 11), SpecialSound(special_synths.emberlight_special_2, 28), SpecialSound(special_synths.emberlight_special_3, 53)),
            ),
            Group(
                listOf(sobjs.voidwaker, sobjs.br_voidwaker, sobjs.deadman_blighted_voidwaker, sobjs.deadman_voidwaker),
                arrayOf(SpecialSound(special_synths.voidwaker_special), SpecialSound(special_synths.voidwaker_thunder, 30)),
            ),
            Group(
                listOf(sobjs.dragon_dagger, sobjs.dragon_dagger_p, sobjs.dragon_dagger_p_plus, sobjs.dragon_dagger_p_plus_plus, sobjs.br_dragon_dagger, sobjs.bh_dragon_dagger_corrupted, sobjs.bh_dragon_dagger_p_corrupted, sobjs.bh_dragon_dagger_p_plus_corrupted, sobjs.bh_dragon_dagger_p_plus_plus_corrupted),
                arrayOf(SpecialSound(special_synths.dragon_dagger_special)),
            ),
            Group(
                listOf(sobjs.dragon_longsword, sobjs.bh_dragon_longsword_imbue, sobjs.bh_dragon_longsword_corrupted),
                arrayOf(SpecialSound(special_synths.cleave)),
            ),
            Group(
                listOf(sobjs.dragon_mace, sobjs.bh_dragon_mace_imbue, sobjs.bh_dragon_mace_corrupted),
                arrayOf(SpecialSound(special_synths.dragon_mace_special)),
            ),
            Group(
                listOf(sobjs.dragon_spear, sobjs.dragon_spear_p, sobjs.dragon_spear_p_plus, sobjs.dragon_spear_p_plus_plus, sobjs.zamorak_spear, sobjs.bh_dragon_spear_corrupted),
                arrayOf(SpecialSound(special_synths.dragon_spear_shove)),
            ),
            Group(
                listOf(sobjs.magic_shortbow, sobjs.magic_shortbow_i),
                arrayOf(SpecialSound(special_synths.magic_shortbow_special)),
            ),
            Group(
                listOf(sobjs.rune_thrownaxe),
                arrayOf(SpecialSound(special_synths.chainshot)),
            ),
            Group(
                listOf(sobjs.toxic_blowpipe_loaded, sobjs.toxic_blowpipe_loaded_ornament),
                arrayOf(SpecialSound(special_synths.snake_hit, 32)),
            ),
        )
}

object SpecialSynths : SynthReferences() {
    val acb_special = find("acb_special")
    val anchor_sunder = find("anchor_sunder")
    val brine_saber_special = find("brine_saber_special")
    val burning_claws_special = find("burning_claws_special")
    val chainshot = find("chainshot")
    val cleave = find("cleave")
    val dragon_claws_special_1 = find("dragon_claws_special_1")
    val dragon_claws_special_2 = find("dragon_claws_special_2")
    val dragon_claws_special_3 = find("dragon_claws_special_3")
    val dragon_dagger_special = find("dragon_dagger_special")
    val dragon_mace_special = find("dragon_mace_special")
    val dragon_spear_shove = find("dragon_spear_shove")
    val emberlight_special_1 = find("emberlight_special_1")
    val emberlight_special_2 = find("emberlight_special_2")
    val emberlight_special_3 = find("emberlight_special_3")
    val energydrain = find("energydrain")
    val godsword_special_attack = find("godsword_special_attack")
    val halberd_swipe = find("halberd_swipe")
    val impale = find("impale")
    val magic_shortbow_special = find("magic_shortbow_special")
    val powershot = find("powershot")
    val quicksmash = find("quicksmash")
    val sanctuary = find("sanctuary")
    val sever = find("sever")
    val snake_hit = find("snake_hit")
    val voidwaker_special = find("voidwaker_special")
    val voidwaker_thunder = find("voidwaker_thunder")
    val warhammer_smash = find("warhammer_smash")
}
