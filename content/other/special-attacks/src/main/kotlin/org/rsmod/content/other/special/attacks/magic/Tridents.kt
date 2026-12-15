package org.rsmod.content.other.special.attacks.magic

import org.rsmod.api.config.refs.varobjs
import org.rsmod.content.other.special.attacks.configs.TridentSpotanims
import org.rsmod.content.other.special.attacks.configs.TridentVarps
import org.rsmod.content.other.special.attacks.configs.trident_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.game.type.varp.VarpType
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * One kind of trident (OSRS Wiki, "Trident of the Seas", "Trident of the Swamp" and their enhanced
 * versions): its charged and uncharged forms, how many charges it holds, what a charge costs
 * besides the runes ([extra] per charge: 10 coins for the seas, a Zulrah's scale for the swamp) and
 * how its built-in spell hits. [bankCharges] holds the charges it is given as it leaves the bank
 * (set with "Configure-Charges"; 0 turns that off).
 */
class TridentForm(
    val name: String,
    val charged: ObjType,
    val uncharged: ObjType,
    val maxCharges: Int,
    val swamp: Boolean,
    val magicLevel: Int,
    val casting: SpotanimType,
    val travel: SpotanimType,
    val impact: SpotanimType,
    val bankCharges: VarpType,
) {
    val extra: ObjType
        get() = if (swamp) trident_objs.zulrahs_scales else trident_objs.coins

    val extraPerCharge: Int
        get() = if (swamp) 1 else COINS_PER_CHARGE

    /**
     * The wiki: the seas' spell hits floor(Magic / 3) - 5 (at least 1), the swamp's - 2 (at least
     * 4).
     */
    fun baseMaxHit(magic: Int): Int =
        if (swamp) maxOf(4, magic / 3 - 2) else maxOf(1, magic / 3 - 5)

    /** What a player is told when they have not got what one charge takes. */
    val chargeCost: String
        get() =
            if (swamp) {
                "You need one death rune, one chaos rune, five fire runes and one Zulrah's scale " +
                    "for each charge."
            } else {
                "You need one death rune, one chaos rune, five fire runes and ten coins for each " +
                    "charge."
            }

    fun owns(obj: InvObj?): Boolean =
        obj != null &&
            (obj.isType(charged) || obj.isType(uncharged) || (isSeas && obj.isType(FULL)))

    private val isSeas: Boolean
        get() = charged === trident_objs.seas

    companion object {
        const val COINS_PER_CHARGE = 10
        const val FIRE_PER_CHARGE = 5
        const val NORMAL_CHARGES = 2_500
        const val ENHANCED_CHARGES = 20_000

        /** A low-charge reminder is given every this many charges. */
        const val WARN_EVERY = 100

        val FULL: ObjType
            get() = trident_objs.seas_full

        val all: List<TridentForm> by lazy {
            val spots = TridentSpotanims
            listOf(
                TridentForm(
                    "Trident of the seas",
                    trident_objs.seas,
                    trident_objs.seas_uncharged,
                    NORMAL_CHARGES,
                    swamp = false,
                    magicLevel = 75,
                    spots.seas_casting,
                    spots.seas_travel,
                    spots.seas_impact,
                    TridentVarps.bank_seas,
                ),
                TridentForm(
                    "Trident of the seas (e)",
                    trident_objs.seas_e,
                    trident_objs.seas_e_uncharged,
                    ENHANCED_CHARGES,
                    swamp = false,
                    magicLevel = 75,
                    spots.seas_casting,
                    spots.seas_travel,
                    spots.seas_impact,
                    TridentVarps.bank_seas_e,
                ),
                TridentForm(
                    "Trident of the swamp",
                    trident_objs.swamp,
                    trident_objs.swamp_uncharged,
                    NORMAL_CHARGES,
                    swamp = true,
                    magicLevel = 78,
                    spots.swamp_casting,
                    spots.swamp_travel,
                    spots.swamp_impact,
                    TridentVarps.bank_swamp,
                ),
                TridentForm(
                    "Trident of the swamp (e)",
                    trident_objs.swamp_e,
                    trident_objs.swamp_e_uncharged,
                    ENHANCED_CHARGES,
                    swamp = true,
                    magicLevel = 78,
                    spots.swamp_casting,
                    spots.swamp_travel,
                    spots.swamp_impact,
                    TridentVarps.bank_swamp_e,
                ),
            )
        }

        fun of(obj: InvObj?): TridentForm? = all.firstOrNull { it.owns(obj) }

        /** The charges in [obj]: the Kraken's full trident counts as a full 2,500. */
        fun charges(obj: InvObj?): Int {
            if (obj == null) {
                return 0
            }
            if (obj.isType(FULL)) {
                return NORMAL_CHARGES
            }
            return obj.vars.getBits(varobjs.trident_charges.bits)
        }

        /**
         * The ordinary charged trident that the Kraken's full trident [obj] turns into once it is
         * used, holding its 2,500 charges; [obj] itself if it is any other trident.
         */
        fun opened(obj: InvObj): InvObj =
            if (obj.isType(FULL)) {
                InvObj(
                    trident_objs.seas,
                    vars = obj.vars.withBits(varobjs.trident_charges.bits, NORMAL_CHARGES),
                )
            } else {
                obj
            }
    }
}
