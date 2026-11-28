package org.rsmod.content.areas.misc.isleofsouls.hespori

import jakarta.inject.Inject
import kotlin.math.min
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.api.weapons.MagicWeapon
import org.rsmod.api.weapons.MeleeWeapon
import org.rsmod.api.weapons.RangedWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.WeaponCategory
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * Nature's reprisal, the Hespori (Echo)'s unique (wiki, revision 14841229): a two-handed weapon
 * that fights with all three styles like a salamander (its styles are a salamander's: the first
 * melee, the second ranged, the third magic), with an attack range of 7 even in melee, speed 5. It
 * is charged with 1 nature rune and 5 earth runes a charge, up to [MAX_CHARGES]; each attack,
 * whatever the style, uses one, and a reprisal that uses its last is uncharged again. Its magic is
 * a built-in spell whose max hit is `(Magic - 15) / 3 + 3` (the Trident of the swamp's; its own 12%
 * magic damage bonus raises it). The look of its attacks is a guess: the cache has no graphics of
 * its own, so it throws the Hespori's spores and wave.
 */
object NaturesReprisal {
    const val NAME = "Nature's reprisal"
    const val MAX_CHARGES = 5000
    const val EARTH_PER_CHARGE = 5

    fun charges(obj: InvObj?): Int =
        if (obj.isType(hespori_objs.reprisal)) obj!!.vars.getBits(varobjs.charges_16383.bits) else 0

    /** A charged reprisal with [charges], or the uncharged one when there are none. */
    fun withCharges(obj: InvObj, charges: Int): InvObj =
        if (charges <= 0) {
            InvObj(hespori_objs.reprisal_uncharged, 1)
        } else {
            InvObj(
                hespori_objs.reprisal,
                1,
                obj.vars.withBits(varobjs.charges_16383.bits, min(charges, MAX_CHARGES)),
            )
        }

    /** Its built-in spell's max hit at [magicLevel] (wiki). */
    fun magicMaxHit(magicLevel: Int): Int = maxOf(1, (magicLevel - 15) / 3 + 3)

    /**
     * Uses one charge of the reprisal [player] wields. Returns `false` (and says so) if it has none
     * to use.
     */
    fun spend(player: Player): Boolean {
        val weapon = player.worn[Wearpos.RightHand.slot]
        val charges = charges(weapon)
        if (weapon == null || charges <= 0) {
            player.mes(NO_CHARGES)
            return false
        }
        player.worn[Wearpos.RightHand.slot] = withCharges(weapon, charges - 1)
        if (charges - 1 <= 0) {
            player.mes("Your $NAME has run out of charges.")
        }
        return true
    }

    const val NO_CHARGES = "Your $NAME has no charges left. Charge it with nature and earth runes."
}

/** The reprisal's three ways of attacking, and the uncharged reprisal's refusal. */
class NaturesReprisalWeapons : WeaponMap {
    override fun WeaponRepository.register(manager: WeaponAttackManager) {
        register(hespori_objs.reprisal, ReprisalMelee(manager))
        register(hespori_objs.reprisal, ReprisalRanged(manager))
        register(hespori_objs.reprisal, ReprisalMagic(manager))
        register(hespori_objs.reprisal_uncharged, Uncharged.Melee(manager))
        register(hespori_objs.reprisal_uncharged, Uncharged.Ranged(manager))
        register(hespori_objs.reprisal_uncharged, Uncharged.Magic(manager))
    }

    private class ReprisalMelee(private val manager: WeaponAttackManager) : MeleeWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Melee,
        ): Boolean = hit(target, attack)

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Melee,
        ): Boolean = hit(target, attack)

        private fun ProtectedAccess.hit(
            target: PathingEntity,
            attack: CombatAttack.Melee,
        ): Boolean {
            if (!NaturesReprisal.spend(player)) {
                manager.stopCombat(this)
                return true
            }
            manager.playWeaponFx(this, attack)
            val damage = manager.rollMeleeDamage(this, target, attack, 1.0, 1.0)
            manager.giveCombatXp(this, target, attack, damage)
            manager.queueMeleeHit(this, target, damage)
            if (target is Npc) {
                manager.queueMeleeEchoes(this, target, attack)
            }
            manager.continueCombat(this, target)
            return true
        }
    }

    private class ReprisalRanged(private val manager: WeaponAttackManager) : RangedWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Ranged,
        ): Boolean = shoot(target, attack)

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Ranged,
        ): Boolean = shoot(target, attack)

        private fun ProtectedAccess.shoot(
            target: PathingEntity,
            attack: CombatAttack.Ranged,
        ): Boolean {
            if (!NaturesReprisal.spend(player)) {
                manager.stopCombat(this)
                return true
            }
            manager.playWeaponFx(this, attack)
            val projanim =
                manager.spawnProjectile(
                    this,
                    target,
                    hespori_spotanims.range_travel,
                    projanims.arrow,
                )
            val (serverDelay, clientDelay) = projanim.durations
            val damage = manager.rollRangedDamage(this, target, attack)
            manager.giveCombatXp(this, target, attack, damage)
            manager.queueRangedHit(this, target, null, damage, clientDelay, serverDelay)
            manager.continueCombat(this, target)
            return true
        }
    }

    private class ReprisalMagic(private val manager: WeaponAttackManager) : MagicWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Staff,
        ): Boolean = cast(target, attack)

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Staff,
        ): Boolean = cast(target, attack)

        private fun ProtectedAccess.cast(
            target: PathingEntity,
            attack: CombatAttack.Staff,
        ): Boolean {
            if (!NaturesReprisal.spend(player)) {
                manager.stopCombat(this)
                return true
            }
            anim(REPRISAL_CAST)
            val proj =
                manager.spawnProjectile(
                    this,
                    target,
                    hespori_spotanims.magic_travel,
                    projanims.magic_spell,
                )
            val (serverDelay, clientDelay) = proj.durations
            if (manager.rollStaffSplash(this, target, attack)) {
                manager.playSplashFx(this, target, clientDelay, castSound = null, soundRadius = 10)
                manager.queueSplashHit(this, target, clientDelay, serverDelay)
            } else {
                val maxHit = NaturesReprisal.magicMaxHit(player.stat(stats.magic))
                val damage = manager.rollStaffMaxHit(this, target, maxHit)
                manager.playMagicHitFx(
                    source = this,
                    target = target,
                    clientDelay = clientDelay,
                    castSound = null,
                    soundRadius = 10,
                    hitSpot = hespori_spotanims.magic_impact,
                    hitSpotHeight = 100,
                    hitSound = null,
                )
                manager.giveCombatXp(this, target, attack, damage)
                manager.queueMagicHit(this, target, damage, clientDelay, serverDelay)
            }
            manager.continueCombat(this, target)
            return true
        }
    }

    /** The uncharged reprisal cannot attack (a guess: the wiki does not say). */
    private object Uncharged {
        class Melee(private val manager: WeaponAttackManager) : MeleeWeapon {
            override suspend fun ProtectedAccess.attack(target: Npc, attack: CombatAttack.Melee) =
                refuse(manager)

            override suspend fun ProtectedAccess.attack(
                target: Player,
                attack: CombatAttack.Melee,
            ) = refuse(manager)
        }

        class Ranged(private val manager: WeaponAttackManager) : RangedWeapon {
            override suspend fun ProtectedAccess.attack(target: Npc, attack: CombatAttack.Ranged) =
                refuse(manager)

            override suspend fun ProtectedAccess.attack(
                target: Player,
                attack: CombatAttack.Ranged,
            ) = refuse(manager)
        }

        class Magic(private val manager: WeaponAttackManager) : MagicWeapon {
            override suspend fun ProtectedAccess.attack(target: Npc, attack: CombatAttack.Staff) =
                refuse(manager)

            override suspend fun ProtectedAccess.attack(
                target: Player,
                attack: CombatAttack.Staff,
            ) = refuse(manager)
        }

        private fun ProtectedAccess.refuse(manager: WeaponAttackManager): Boolean {
            mes(NaturesReprisal.NO_CHARGES)
            manager.stopCombat(this)
            return true
        }
    }

    private companion object {
        /** A staff's cast (the reprisal's own animation is not known). */
        val REPRISAL_CAST = org.rsmod.api.config.refs.seqs.human_castwave_staff
    }
}

/**
 * Charging, checking and uncharging Nature's reprisal: runes used on it put in as many charges as
 * the runes in the pack allow (1 nature and 5 earth runes each); "Check" tells the charges;
 * "Uncharge" gives the runes back. The Check and Uncharge options are found by their names in the
 * cache, wherever they sit.
 */
class NaturesReprisalScript @Inject constructor(private val objTypes: ObjTypeList) :
    PluginScript() {
    override fun ScriptContext.startup() {
        for (type in listOf(hespori_objs.reprisal, hespori_objs.reprisal_uncharged)) {
            onOpHeldU(type, hespori_objs.nature_rune) { charge(it.firstSlot) }
            onOpHeldU(type, hespori_objs.earth_rune) { charge(it.firstSlot) }
        }
        val charged = objTypes[hespori_objs.reprisal]
        for ((index, name) in charged.iop.withIndex()) {
            when (name?.lowercase()) {
                "check" -> heldOp(index) { check(it) }
                "uncharge" -> heldOp(index) { uncharge(it) }
            }
        }
        val uncharged = objTypes[hespori_objs.reprisal_uncharged]
        for ((index, name) in uncharged.iop.withIndex()) {
            if (name?.lowercase() == "check") {
                heldOpUncharged(index) { mes("Your ${NaturesReprisal.NAME} has no charges.") }
            }
        }
        onOpWorn2(hespori_objs.reprisal) { tellCharges(NaturesReprisal.charges(it.obj)) }
    }

    /** Registers [action] on the charged reprisal's held option [index] (0 is the first). */
    private fun ScriptContext.heldOp(index: Int, action: suspend ProtectedAccess.(Int) -> Unit) {
        when (index) {
            2 -> onOpHeld3(hespori_objs.reprisal) { action(it.slot) }
            3 -> onOpHeld4(hespori_objs.reprisal) { action(it.slot) }
        }
    }

    private fun ScriptContext.heldOpUncharged(
        index: Int,
        action: suspend ProtectedAccess.() -> Unit,
    ) {
        when (index) {
            2 -> onOpHeld3(hespori_objs.reprisal_uncharged) { action() }
            3 -> onOpHeld4(hespori_objs.reprisal_uncharged) { action() }
        }
    }

    private fun ProtectedAccess.charge(slot: Int) {
        val obj = inv[slot] ?: return
        val current = NaturesReprisal.charges(obj)
        val room = NaturesReprisal.MAX_CHARGES - current
        if (room <= 0) {
            mes("Your ${NaturesReprisal.NAME} cannot hold any more charges.")
            return
        }
        val natures = invTotal(inv, hespori_objs.nature_rune)
        val earths = invTotal(inv, hespori_objs.earth_rune) / NaturesReprisal.EARTH_PER_CHARGE
        val added = minOf(room, natures, earths)
        if (added <= 0) {
            mes(
                "You need a nature rune and ${NaturesReprisal.EARTH_PER_CHARGE} earth runes for " +
                    "each charge."
            )
            return
        }
        player.invDel(inv, hespori_objs.nature_rune, added)
        player.invDel(inv, hespori_objs.earth_rune, added * NaturesReprisal.EARTH_PER_CHARGE)
        inv[slot] = NaturesReprisal.withCharges(obj, current + added)
        mes(
            "You add ${added.formatAmount} charges to your ${NaturesReprisal.NAME}. It now has " +
                "${(current + added).formatAmount}."
        )
    }

    private fun ProtectedAccess.check(slot: Int) {
        tellCharges(NaturesReprisal.charges(inv[slot]))
    }

    private fun ProtectedAccess.tellCharges(charges: Int) {
        mes("Your ${NaturesReprisal.NAME} has ${charges.formatAmount} charges left.")
    }

    private suspend fun ProtectedAccess.uncharge(slot: Int) {
        val obj = inv[slot] ?: return
        val charges = NaturesReprisal.charges(obj)
        if (charges <= 0) {
            return
        }
        val proceed =
            choice2(
                "Proceed.",
                true,
                "Cancel.",
                false,
                title = "Uncharge your ${NaturesReprisal.NAME}? You get its runes back.",
            )
        if (!proceed || !inv[slot].isType(hespori_objs.reprisal)) {
            return
        }
        val natures = player.invAdd(inv, hespori_objs.nature_rune, charges)
        if (!natures.success) {
            mes("You don't have enough room for the runes.")
            return
        }
        val earths =
            player.invAdd(inv, hespori_objs.earth_rune, charges * NaturesReprisal.EARTH_PER_CHARGE)
        if (!earths.success) {
            player.invDel(inv, hespori_objs.nature_rune, charges)
            mes("You don't have enough room for the runes.")
            return
        }
        inv[slot] = InvObj(hespori_objs.reprisal_uncharged, 1)
        mes("You uncharge your ${NaturesReprisal.NAME} and get its runes back.")
    }
}

/**
 * Nature's reprisal fights with a salamander's styles (melee, ranged, magic), which is how the
 * isle's combat tells it can use all three. Needs `packCache`.
 */
internal object NaturesReprisalObjEdits : ObjEditor() {
    init {
        edit(hespori_objs.reprisal) { weaponCategory = WeaponCategory.Salamander.id }
        edit(hespori_objs.reprisal_uncharged) { weaponCategory = WeaponCategory.Salamander.id }
    }
}
