package org.rsmod.content.other.special.attacks.ranged

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.ranged.RangedAmmunition
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.player.output.mes
import org.rsmod.api.random.GameRandom
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * What a toxic blowpipe shot (normal or Toxic Siphon) uses up, from the OSRS Wiki ("Toxic
 * blowpipe"):
 * - a dart, unless an Ava's device saves it (its recovery rate); a dart that is not saved is gone,
 *   it does not drop;
 * - a Zulrah's scale, except one shot in three;
 * - a 25% chance to envenom what it hits, every time against an npc with a serpentine helm worn.
 *
 * Fully spent while wielded, it turns into the empty blowpipe in the hand (the wiki: it "cannot be
 * wielded if it is uncharged, except when fully depleted while equipped").
 *
 * Guesses: the warning thresholds (100 darts, 1% of scales) are from the wiki; their wording, and
 * the run-out messages, are not.
 */
class ToxicBlowpipeAmmo
@Inject
constructor(
    private val random: GameRandom,
    private val objTypes: ObjTypeList,
    private val masteries: CombatMasteryEffects,
) {
    fun isBlowpipe(obj: InvObj?): Boolean =
        obj != null && FORMS.any { (e, l) -> obj.isType(e) || obj.isType(l) }

    fun scales(obj: InvObj?): Int = obj?.vars?.getBits(SCALE_BITS) ?: 0

    /** The reason [blowpipe] cannot shoot now, or null if it can. */
    fun cannotShoot(blowpipe: InvObj): String? =
        when {
            BlowpipeDarts.loadedDart(blowpipe) == null -> "Your blowpipe has no darts in it."
            scales(blowpipe) <= 0 -> "Your blowpipe needs to be charged with Zulrah's scales."
            else -> null
        }

    /**
     * [blowpipe] after one shot by [player]: a dart and a scale fewer, unless saved. It warns when
     * the darts or scales run low or out.
     */
    fun spend(player: Player, blowpipe: InvObj): InvObj {
        val dart = BlowpipeDarts.loadedDart(blowpipe)
        val darts = BlowpipeDarts.darts(blowpipe)
        val scales = scales(blowpipe)

        val saveDart = savesDart(player)
        val saveScale = random.of(3) == 0 || masteries.savesResource(player)
        val dartsLeft = if (saveDart) darts else darts - 1
        val scalesLeft = if (saveScale) scales else scales - 1

        if (dartsLeft != darts) {
            when (dartsLeft) {
                0 -> player.mes("Your blowpipe has run out of darts.")
                LOW_DARTS -> player.mes("Your blowpipe has $LOW_DARTS darts left.")
            }
        }
        if (scalesLeft != scales) {
            when {
                scalesLeft == 0 -> player.mes("Your blowpipe has run out of scales.")
                scales > LOW_SCALES && scalesLeft <= LOW_SCALES ->
                    player.mes("Your blowpipe has 1% of its scales left.")
            }
        }

        if (dartsLeft <= 0 && scalesLeft <= 0) {
            return InvObj(emptyOf(blowpipe), 1)
        }
        val vars = BlowpipeDarts.vars(blowpipe.vars, dart, dartsLeft)
        return blowpipe.copy(vars = vars.withBits(SCALE_BITS, maxOf(0, scalesLeft)))
    }

    /**
     * Whether a shot by [player] keeps its dart: the combat mastery that saves ammunition, or an
     * Ava's device's recovery rate.
     */
    fun savesDart(player: Player): Boolean =
        masteries.savesResource(player) ||
            random.of(100) < RangedAmmunition.recoveryRate(player, objTypes)

    /** Whether a shot by [player] that hit [target] envenoms it. */
    fun rollVenom(player: Player, target: PathingEntity): Boolean {
        if (target is Npc && wearsSerpentineHelm(player)) {
            return true
        }
        return random.of(4) == 0
    }

    private fun wearsSerpentineHelm(player: Player): Boolean =
        player.worn.objs.any { obj -> obj != null && SERPENTINE_HELMS.any { obj.isType(it) } }

    private fun emptyOf(blowpipe: InvObj): ObjType =
        FORMS.first { (empty, loaded) -> blowpipe.isType(loaded) || blowpipe.isType(empty) }.first

    companion object {
        const val MAX_SCALES = 16383
        const val LOW_DARTS = 100

        /** 1% of a full charge of scales. */
        const val LOW_SCALES = MAX_SCALES / 100

        val SCALE_BITS
            get() = varobjs.snakeboss_blowpipe_flakes.bits

        /** Each empty form and its loaded form. */
        val FORMS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                objs.toxic_blowpipe to objs.toxic_blowpipe_loaded,
                objs.toxic_blowpipe_ornament to objs.toxic_blowpipe_loaded_ornament,
            )
        }

        private val SERPENTINE_HELMS: List<ObjType> by lazy {
            listOf(
                objs.serpentine_helm_charged,
                objs.serpentine_helm_charged_cyan,
                objs.serpentine_helm_charged_red,
            )
        }
    }
}
