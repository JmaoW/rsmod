package org.rsmod.content.other.special.attacks.configs

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.synth.SynthReferences
import org.rsmod.api.type.refs.varp.VarpReferences

typealias trident_objs = TridentObjs

object TridentObjs : ObjReferences() {
    /** The fully charged trident of the seas the Kraken drops: 2,500 charges, none stored. */
    val seas_full = find("tots")
    val seas = find("tots_charged")
    val seas_uncharged = find("tots_uncharged")
    val seas_e = find("tots_i_charged")
    val seas_e_uncharged = find("tots_i_uncharged")
    val swamp = find("toxic_tots_charged")
    val swamp_uncharged = find("toxic_tots_uncharged")
    val swamp_e = find("toxic_tots_i_charged")
    val swamp_e_uncharged = find("toxic_tots_i_uncharged")

    // `objs.death_rune` in api/config points at the chaos rune, so the runes are found here.
    val death_rune = find("deathrune")
    val chaos_rune = find("chaosrune")
    val fire_rune = find("firerune")
    val lava_rune = find("lavarune")
    val smoke_rune = find("smokerune")
    val steam_rune = find("steamrune")
    val coins = find("coins")
    val zulrahs_scales = find("snakeboss_scale")

    /** The combination runes that count as fire runes when charging a trident. */
    val fire_combination_runes
        get() = listOf(lava_rune, smoke_rune, steam_rune)
}

/**
 * The charges each kind of trident is given as it leaves the bank ("Configure-Charges"; 0 = off).
 * Server-side varps kept with the player. Their names need sym lines in `varp.sym`.
 */
object TridentVarps : VarpReferences() {
    val bank_seas = find("trident_bank_charges_seas")
    val bank_seas_e = find("trident_bank_charges_seas_e")
    val bank_swamp = find("trident_bank_charges_swamp")
    val bank_swamp_e = find("trident_bank_charges_swamp_e")
}

internal object TridentVarpBuilder : VarpBuilder() {
    init {
        build("trident_bank_charges_seas") {}
        build("trident_bank_charges_seas_e") {}
        build("trident_bank_charges_swamp") {}
        build("trident_bank_charges_swamp_e") {}
    }
}

object TridentSeqs : SeqReferences() {
    /** The cast (rsprox captures via tsps: the staff wave cast that merges with walking). */
    val cast = find("human_castwave_staff_walkmerge")
}

object TridentSpotanims : SpotanimReferences() {
    val seas_casting = find("slayer_tots_casting")
    val seas_travel = find("slayer_tots_projectile")
    val seas_impact = find("slayer_tots_impact")
    val swamp_casting = find("toxic_tots_casting")
    val swamp_travel = find("toxic_tots_projectile")
    val swamp_impact = find("toxic_tots_impact")
}

object TridentSynths : SynthReferences() {
    /** Synth 178, the trident's cast in the captures (the cache names it after another spell). */
    val cast = find("shadow_cast")
    val impact = find("contact_darkness_impact")
}

/**
 * Links each trident's charged and uncharged forms, which the charge manager swaps between. The
 * Kraken's full trident uncharges to the plain uncharged trident. Needs `packCache`.
 */
internal object TridentObjEditor : ObjEditor() {
    init {
        link(trident_objs.seas, trident_objs.seas_uncharged)
        link(trident_objs.seas_e, trident_objs.seas_e_uncharged)
        link(trident_objs.swamp, trident_objs.swamp_uncharged)
        link(trident_objs.swamp_e, trident_objs.swamp_e_uncharged)
        edit(trident_objs.seas_full) {
            param[params.uncharged_variant] = trident_objs.seas_uncharged
        }
    }

    private fun link(
        charged: org.rsmod.game.type.obj.ObjType,
        uncharged: org.rsmod.game.type.obj.ObjType,
    ) {
        edit(charged) { param[params.uncharged_variant] = uncharged }
        edit(uncharged) { param[params.charged_variant] = charged }
    }
}
