package org.rsmod.content.other.special.attacks.ranged

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.weapons.RangedWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.content.other.special.attacks.support.SpecialDots
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos

/**
 * The toxic blowpipe's normal shot (OSRS Wiki, "Toxic blowpipe"), for both forms. It fires the
 * loaded dart's projectile, rolls with the normal ranged formulas (the dart's ranged strength is
 * added in `WornBonuses`) and spends what [ToxicBlowpipeAmmo] says. A hit that deals damage may
 * envenom the target as it lands.
 *
 * Speed: the cache's 3 ticks, 2 on rapid (the engine's rapid rule); one tick slower against players
 * (the wiki: 4 in PvP, as a shortbow). Range 5, 7 on longrange (the cache and the engine).
 *
 * The empty forms are registered too, for when one is left in the hand fully spent.
 */
class ToxicBlowpipeWeapons
@Inject
constructor(
    private val objTypes: ObjTypeList,
    private val ammo: ToxicBlowpipeAmmo,
    private val dots: SpecialDots,
    private val worldQueues: WorldQueueList,
) : WeaponMap {
    override fun WeaponRepository.register(manager: WeaponAttackManager) {
        val shot = Shot(manager)
        for ((empty, loaded) in ToxicBlowpipeAmmo.FORMS) {
            register(empty, shot)
            register(loaded, shot)
        }
    }

    private inner class Shot(private val manager: WeaponAttackManager) : RangedWeapon {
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
            val refusal = ammo.cannotShoot(blowpipe)
            if (refusal != null) {
                manager.stopCombat(this)
                mes(refusal)
                return true
            }
            val dart = checkNotNull(BlowpipeDarts.loadedDart(blowpipe))
            manager.playWeaponFx(this, attack)
            val travel = objTypes[dart].paramOrNull(params.proj_travel)
            val damage = manager.rollRangedDamage(this, target, attack)
            player.worn[RIGHT_HAND] = ammo.spend(player, blowpipe)
            manager.giveCombatXp(this, target, attack, damage)

            var landsIn = 1
            if (travel != null) {
                val projanim = manager.spawnProjectile(this, target, travel, projanims.thrown)
                val (serverDelay, clientDelay) = projanim.durations
                manager.queueRangedHit(this, target, null, damage, clientDelay, serverDelay)
                landsIn = serverDelay
            } else {
                manager.queueRangedHit(this, target, null, damage, 0, 1)
            }
            if (damage > 0 && ammo.rollVenom(player, target)) {
                val source = player
                worldQueues.add(landsIn) { dots.venom(target, source) }
            }

            if (target is Player) {
                player.actionDelay += PVP_EXTRA_DELAY
            }
            manager.continueCombat(this, target)
            return true
        }
    }

    private companion object {
        val RIGHT_HAND = Wearpos.RightHand.slot

        /** The blowpipe is one tick slower against players (wiki). */
        const val PVP_EXTRA_DELAY = 1
    }
}
