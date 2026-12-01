package org.rsmod.content.areas.misc.isleofsouls.kalphite

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.commons.ranged.RangedAmmunition
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.random.GameRandom
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.api.weapons.RangedWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** The blowpipe's two forms and the darts it takes. */
object DrygoreObjs : ObjReferences() {
    /** As it drops: "Drop" is its only option. Darts used on it load it. */
    val empty = find("drygore_blowpipe")

    /** Loaded: "Wield", "Check", "Unload". */
    val loaded = find("drygore_blowpipe_loaded")

    val bronze_dart = find("bronze_dart")
    val iron_dart = find("iron_dart")
    val steel_dart = find("steel_dart")
    val black_dart = find("black_dart")
    val mithril_dart = find("mithril_dart")
    val adamant_dart = find("adamant_dart")
    val rune_dart = find("rune_dart")
    val amethyst_dart = find("amethyst_dart")
    val dragon_dart = find("dragon_dart")
}

/**
 * The Drygore blowpipe, the Kalphite Queen (Echo)'s unique (OSRS Wiki, "Drygore blowpipe", as
 * Raging Echoes ended): a light ranged weapon with no level to wield, that fires unpoisoned darts.
 * - Darts used on it load it (the empty one becomes the loaded one); it holds one kind at a time,
 *   up to [MAX_DARTS]. **Check** tells what it holds, **Unload** gives the darts back and leaves it
 *   empty.
 * - Each shot spends a dart. Its stats are the cache's (+50 ranged attack, +10 ranged strength when
 *   loaded, speed 3, range 6), and the loaded dart's own ranged strength is added on top, as the
 *   toxic blowpipe does (`WornBonuses`, which also ignores the quiver while it is wielded).
 * - Its passive, two accuracy rolls as Osmumten's fang, is in the combat formulas
 *   (`CombatRangedAttributes.DrygoreBlowpipe`).
 *
 * The darts are kept in the blowpipe's obj vars, in the toxic blowpipe's bits: the kind as an index
 * into [DARTS] (1 up, 0 none), and the count. The list and the readers are [BlowpipeDarts], in the
 * api, so the bonus sum can read them too.
 */
object DrygoreBlowpipe {
    const val MAX_DARTS = 16383
    const val NAME = "blowpipe"

    /** The unpoisoned darts it takes, in the order of their index (from 1). */
    val DARTS: List<ObjType>
        get() = BlowpipeDarts.DARTS

    fun darts(obj: InvObj?): Int = BlowpipeDarts.darts(obj)

    /** The kind of dart [obj] holds, or null if none. */
    fun dartType(obj: InvObj?): ObjType? = BlowpipeDarts.dartType(obj)

    /** The loaded blowpipe holding [count] of [dart] (none when [count] is 0). */
    fun loaded(from: InvObj?, dart: ObjType?, count: Int): InvObj =
        InvObj(DrygoreObjs.loaded, 1, BlowpipeDarts.vars(from?.vars ?: 0, dart, count))

    /** One dart fewer in [obj]. */
    fun spend(obj: InvObj): InvObj = loaded(obj, dartType(obj), darts(obj) - 1)
}

/** Loading, checking and unloading the blowpipe. */
class DrygoreBlowpipeScript @Inject constructor(private val objTypes: ObjTypeList) :
    PluginScript() {
    override fun ScriptContext.startup() {
        for (dart in DrygoreBlowpipe.DARTS) {
            onOpHeldU(dart, DrygoreObjs.empty) { load(dart, it.secondSlot) }
            onOpHeldU(dart, DrygoreObjs.loaded) { load(dart, it.secondSlot) }
        }
        onOpHeld3(DrygoreObjs.loaded) { check(it.obj) }
        onOpHeld4(DrygoreObjs.loaded) { unload(it.slot) }
        onOpWorn2(DrygoreObjs.loaded) { check(it.obj) }
    }

    private fun ProtectedAccess.load(dart: ObjType, slot: Int) {
        val blowpipe = inv[slot] ?: return
        val held = DrygoreBlowpipe.darts(blowpipe)
        val heldType = DrygoreBlowpipe.dartType(blowpipe)
        if (held > 0 && heldType != null && heldType.id != dart.id) {
            mes("Your $NAME already holds ${objTypes[heldType].name}s. Unload it first.")
            return
        }
        val room = DrygoreBlowpipe.MAX_DARTS - held
        if (room <= 0) {
            mes("Your $NAME cannot hold any more darts.")
            return
        }
        val adding = minOf(room, inv.count(objTypes[dart]))
        if (adding <= 0 || invDel(inv, dart, adding).failure) {
            return
        }
        inv[slot] = DrygoreBlowpipe.loaded(blowpipe, dart, held + adding)
        mes("You load your $NAME with ${adding.formatAmount} ${objTypes[dart].name}s.")
    }

    private fun ProtectedAccess.check(blowpipe: InvObj) {
        val darts = DrygoreBlowpipe.darts(blowpipe)
        val type = DrygoreBlowpipe.dartType(blowpipe)
        if (darts <= 0 || type == null) {
            mes("Darts: None.")
            return
        }
        mes("Darts: ${objTypes[type].name} x ${darts.formatAmount}.")
    }

    private fun ProtectedAccess.unload(slot: Int) {
        val blowpipe = inv[slot] ?: return
        val darts = DrygoreBlowpipe.darts(blowpipe)
        val type = DrygoreBlowpipe.dartType(blowpipe)
        if (darts > 0 && type != null) {
            if (invAdd(inv, type, darts).failure) {
                mes("You need more inventory space to unload your $NAME.")
                return
            }
            mes("You unload your $NAME.")
        }
        inv[slot] = InvObj(DrygoreObjs.empty, 1)
    }

    private companion object {
        const val NAME = DrygoreBlowpipe.NAME
    }
}

/** The blowpipe's shot: a dart from what it holds. */
class DrygoreBlowpipeWeapons
@Inject
constructor(
    private val objTypes: ObjTypeList,
    private val random: GameRandom,
    private val masteries: CombatMasteryEffects,
) : WeaponMap {
    override fun WeaponRepository.register(manager: WeaponAttackManager) {
        register(DrygoreObjs.loaded, Shot(manager, objTypes, random, masteries))
    }

    private class Shot(
        private val manager: WeaponAttackManager,
        private val objTypes: ObjTypeList,
        private val random: GameRandom,
        private val masteries: CombatMasteryEffects,
    ) : RangedWeapon {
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
            val blowpipe = player.worn[RIGHT_HAND] ?: return false
            val dart = DrygoreBlowpipe.dartType(blowpipe)
            if (DrygoreBlowpipe.darts(blowpipe) <= 0 || dart == null) {
                manager.stopCombat(this)
                mes("Your blowpipe has no darts in it.")
                return true
            }
            manager.playWeaponFx(this, attack)
            val travel = objTypes[dart].paramOrNull(params.proj_travel)
            val damage = manager.rollRangedDamage(this, target, attack)
            // The ammunition-saving mastery or an Ava's device keeps the dart, as for the toxic
            // blowpipe.
            val saved =
                masteries.savesResource(player) ||
                    random.of(100) < RangedAmmunition.recoveryRate(player, objTypes)
            if (!saved) {
                player.worn[RIGHT_HAND] = DrygoreBlowpipe.spend(blowpipe)
            }
            manager.giveCombatXp(this, target, attack, damage)
            if (travel != null) {
                val projanim = manager.spawnProjectile(this, target, travel, projanims.thrown)
                val (serverDelay, clientDelay) = projanim.durations
                manager.queueRangedHit(this, target, null, damage, clientDelay, serverDelay)
            } else {
                manager.queueRangedHit(this, target, null, damage, 0, 1)
            }
            manager.continueCombat(this, target)
            return true
        }
    }

    private companion object {
        val RIGHT_HAND = Wearpos.RightHand.slot
    }
}
