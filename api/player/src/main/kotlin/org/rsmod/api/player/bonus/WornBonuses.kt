package org.rsmod.api.player.bonus

import jakarta.inject.Inject
import kotlin.math.max
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.categories
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.hands
import org.rsmod.api.player.hat
import org.rsmod.api.player.legs
import org.rsmod.api.player.righthand
import org.rsmod.api.player.torso
import org.rsmod.api.player.worn.EquipmentChecks
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.obj.isType

public class WornBonuses @Inject constructor(private val objTypes: ObjTypeList) {
    public fun strengthBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.meleeStr
    }

    public fun rangedStrengthBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.rangedStr
    }

    /**
     * Returns the player's base magic damage bonus.
     *
     * **Note:** This does **not** include [Bonuses.magicDmgMultiplier] or
     * [Bonuses.magicDmgAdditive]. Those values are used for display purposes in the bonus
     * interface, but often have conditional restrictions that must be enforced in the combat
     * formulas themselves.
     *
     * For example, Virtus equipment displays a `+3%` magic damage bonus even when the player is not
     * on the Ancient spellbook - a restriction that should be applied in the actual combat formula.
     */
    public fun magicDamageBonusBase(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.magicDmg
    }

    public fun offensiveStabBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.offStab
    }

    public fun offensiveSlashBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.offSlash
    }

    public fun offensiveCrushBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.offCrush
    }

    public fun offensiveRangedBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.offRange
    }

    public fun offensiveMagicBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.offMagic
    }

    public fun defensiveCrushBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.defCrush
    }

    public fun defensiveStabBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.defStab
    }

    public fun defensiveSlashBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.defSlash
    }

    public fun defensiveMagicBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.defMagic
    }

    public fun defensiveRangedBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.defRange
    }

    public fun prayerBonus(player: Player): Int {
        val bonuses = calculate(player)
        return bonuses.prayer
    }

    private fun hasDizanasSunfire(player: Player): Boolean {
        val back = objTypes.getOrNull(player.worn[Wearpos.Back.slot]) ?: return false
        if (back.internalName !in DIZANA_SUNFIRE_CAPES) {
            return false
        }
        val ammo = objTypes.getOrNull(player.worn[Wearpos.Quiver.slot]) ?: return false
        return ammo.isCategoryType(categories.arrows) ||
            ammo.isCategoryType(categories.dragon_arrow) ||
            ammo.isCategoryType(categories.crossbow_bolt)
    }

    public fun calculate(player: Player): Bonuses {
        var offStab = 0
        var offSlash = 0
        var offCrush = 0
        var offMagic = 0
        var offRange = 0
        var defStab = 0
        var defSlash = 0
        var defCrush = 0
        var defRange = 0
        var defMagic = 0
        var meleeStr = 0
        var rangedStr = 0
        var magicDmg = 0
        var prayer = 0
        var undead = 0
        var slayer = 0
        var magicDmgAdditive = 0
        var magicDmgMultiplier = 1.0
        var undeadMeleeOnly = false
        var slayerMeleeOnly = false

        val weapon = objTypes.getOrNull(player.righthand)

        val usingChargebow = weapon != null && weapon.isCategoryType(categories.chargebow)
        val usingThrown = weapon != null && weapon.isCategoryType(categories.throwing_weapon)
        val usingLoadedBlowpipe = weapon != null && weapon.isLoadedBlowpipe()
        val ignoreQuiverBonuses = usingChargebow || usingThrown || usingLoadedBlowpipe

        for (wearpos in Wearpos.entries) {
            val obj = player.worn[wearpos.slot] ?: continue

            if (wearpos == Wearpos.Quiver && ignoreQuiverBonuses) {
                continue
            }

            val type = objTypes[obj]
            offStab += type.param(params.attack_stab)
            offSlash += type.param(params.attack_slash)
            offCrush += type.param(params.attack_crush)
            offMagic += type.param(params.attack_magic)
            offRange += type.param(params.attack_ranged)
            defStab += type.param(params.defence_stab)
            defSlash += type.param(params.defence_slash)
            defCrush += type.param(params.defence_crush)
            defRange += type.param(params.defence_ranged)
            defMagic += type.param(params.defence_magic)
            meleeStr += type.param(params.melee_strength)
            rangedStr += type.param(params.ranged_strength)
            rangedStr += type.param(params.additive_ranged_strength)
            magicDmg += type.param(params.magic_damage)
            prayer += type.param(params.item_prayer_bonus)
            undead += type.param(params.bonus_undead_buff)
            slayer += type.param(params.bonus_slayer_buff)
            undeadMeleeOnly = type.param(params.bonus_undead_meleeonly)
            slayerMeleeOnly = type.param(params.bonus_slayer_meleeonly)
        }

        // A loaded blowpipe (toxic or Drygore) adds its darts' ranged strength to its own (from
        // the cache). It fires from itself, so the quiver is ignored.
        if (usingLoadedBlowpipe) {
            val dart = BlowpipeDarts.loadedDart(player.worn[Wearpos.RightHand.slot])
            if (dart != null) {
                rangedStr += objTypes[dart].param(params.ranged_strength)
            }
        }

        if (EquipmentChecks.isTumekensShadow(player.righthand)) {
            // 4.0 against Amascut's npcs is applied by the combat formulas themselves
            // (`PvNMagicAccuracy.tumekensShadowBonus`, `MagicMaxHitOperations`); the bonus screen
            // still shows 3.0 inside the raid.
            val multiplier = 3.0
            magicDmgMultiplier = multiplier

            // Note: Multiplying `offMagic` here means it will affect magic accuracy even in pvp.
            // Unsure if this is the case in the official game.
            offMagic = (offMagic * multiplier).toInt()
        }

        val attackStyle = player.vars[varps.com_mode]
        val usingDinhsBulwark = weapon != null && weapon.isCategoryType(categories.dinhs_bulwark)
        if (usingDinhsBulwark && attackStyle == constants.dinhs_attackstyle_pummel) {
            val relativeDefenceBonuses = defStab + defSlash + defCrush + defRange
            val meleeStrIncrease = ((relativeDefenceBonuses - 800) / 12) - 38
            meleeStr += max(0, meleeStrIncrease)
        }

        // Note: The Virtus modifiers use `magicDmgAdditive`, which is applied only for visual
        // purposes. Although the modifier has an "Ancient spellbook" restriction in combat,
        // the bonus is always shown in the bonus interface regardless of that restriction.

        if (EquipmentChecks.isVirtusMask(player.hat)) {
            magicDmgAdditive += 3
        }

        if (EquipmentChecks.isVirtusRobeTop(player.torso)) {
            magicDmgAdditive += 3
        }

        if (EquipmentChecks.isVirtusRobeBottom(player.legs)) {
            magicDmgAdditive += 3
        }

        if (player.isWearingEliteMageVoid()) {
            magicDmg += 50
        }

        // Dizana's Sunfire (wiki): a charged or blessed Dizana's quiver gives +10 ranged accuracy
        // and +1 ranged strength to arrows and bolts. The equipment screen does not show it.
        if (!ignoreQuiverBonuses && hasDizanasSunfire(player)) {
            offRange += DIZANA_ACCURACY
            rangedStr += DIZANA_STRENGTH
        }

        return Bonuses(
            offStab = offStab,
            offSlash = offSlash,
            offCrush = offCrush,
            offMagic = offMagic,
            offRange = offRange,
            defStab = defStab,
            defSlash = defSlash,
            defCrush = defCrush,
            defRange = defRange,
            defMagic = defMagic,
            meleeStr = meleeStr,
            rangedStr = rangedStr,
            magicDmg = magicDmg,
            prayer = prayer,
            undead = undead,
            slayer = slayer,
            magicDmgAdditive = magicDmgAdditive,
            magicDmgMultiplier = (magicDmgMultiplier * 10).toInt(),
            undeadMeleeOnly = undeadMeleeOnly,
            slayerMeleeOnly = slayerMeleeOnly,
        )
    }

    private fun ObjType.isLoadedBlowpipe(): Boolean =
        isType(objs.toxic_blowpipe_loaded) ||
            isType(objs.toxic_blowpipe_loaded_ornament) ||
            isType(objs.drygore_blowpipe_loaded)

    private fun Player.isWearingEliteMageVoid(): Boolean =
        EquipmentChecks.isVoidMageHelm(hat) &&
            EquipmentChecks.isEliteVoidTop(torso) &&
            EquipmentChecks.isEliteVoidRobe(legs) &&
            EquipmentChecks.isVoidGloves(hands)

    public data class Bonuses(
        val offStab: Int,
        val offSlash: Int,
        val offCrush: Int,
        val offMagic: Int,
        val offRange: Int,
        val defStab: Int,
        val defSlash: Int,
        val defCrush: Int,
        val defRange: Int,
        val defMagic: Int,
        val meleeStr: Int,
        val rangedStr: Int,
        val magicDmg: Int,
        val prayer: Int,
        val undead: Int,
        val slayer: Int,
        val magicDmgAdditive: Int,
        val magicDmgMultiplier: Int,
        val undeadMeleeOnly: Boolean,
        val slayerMeleeOnly: Boolean,
    ) {
        val multipliedMagicDmg: Int
            get() = magicDmg * (magicDmgMultiplier / 10)
    }

    private companion object {
        const val DIZANA_ACCURACY = 10
        const val DIZANA_STRENGTH = 1

        /** The capes that carry Dizana's Sunfire: the charged and the blessed quiver. */
        val DIZANA_SUNFIRE_CAPES =
            setOf(
                "dizanas_quiver_charged",
                "dizanas_quiver_charged_trouver",
                "dizanas_quiver_infinite",
                "dizanas_quiver_infinite_trouver",
                "skillcape_max_dizanas",
                "skillcape_max_dizanas_trouver",
            )
    }
}
