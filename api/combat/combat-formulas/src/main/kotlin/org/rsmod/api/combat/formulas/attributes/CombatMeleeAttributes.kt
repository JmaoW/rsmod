package org.rsmod.api.combat.formulas.attributes

public enum class CombatMeleeAttributes {
    Crush,
    Stab,
    AmuletOfAvarice,
    SalveAmulet,
    SalveAmuletE,
    BlackMask,
    Arclight,
    BurningClaws,
    Obsidian,
    TzHaarWeapon,
    DragonHunterLance,
    DragonHunterWand,
    KerisWeapon,
    KerisBreachPartisan,
    KerisSunPartisan,
    BarroniteMaceWeapon,
    ForinthrySurge,
    RevenantWeapon,
    Silverlight,
    LeafBladed,
    ColossalBlade,
    RatBoneWeapon,
    InquisitorHelm,
    InquisitorTop,
    InquisitorBottom,
    InquisitorWeapon,
    OsmumtensFang,
    Dharoks,
    /** Dharok's set with the gloves of the damned: the set effect is doubled. */
    DharoksDamned,
    Gadderhammer,
    GadderhammerProc,
    KerisProc,
    BerserkerNeck,
    CorpBaneWeapon,

    /** The crystal blessing is worn: the crystal armour pieces below count for melee. */
    CrystalBlessing,
    CrystalHelm,
    CrystalBody,
    CrystalLegs,
}

/**
 * The crystal armour bonus the crystal blessing gives melee, in twentieths of accuracy (fortieths
 * of damage): helm 1, body 3, legs 2, as the crystal bow gets it. 0 without the blessing.
 */
public fun crystalArmourAdditive(attributes: java.util.EnumSet<CombatMeleeAttributes>): Int {
    if (CombatMeleeAttributes.CrystalBlessing !in attributes) {
        return 0
    }
    val helm = if (CombatMeleeAttributes.CrystalHelm in attributes) 1 else 0
    val body = if (CombatMeleeAttributes.CrystalBody in attributes) 3 else 0
    val legs = if (CombatMeleeAttributes.CrystalLegs in attributes) 2 else 0
    return helm + body + legs
}
