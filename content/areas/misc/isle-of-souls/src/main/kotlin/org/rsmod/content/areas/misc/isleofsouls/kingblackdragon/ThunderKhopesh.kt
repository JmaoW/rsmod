package org.rsmod.content.areas.misc.isleofsouls.kingblackdragon

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.random.GameRandom
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.weapons.MeleeWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.content.other.special.attacks.support.KhopeshLightning
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player

object ThunderKhopeshSpots : SpotanimReferences() {
    /** The bolt of the passive (the special's is bigger). */
    val bolt = find("fx_khopesh_lightning_basic")
}

/**
 * The thunder khopesh's passive (OSRS Wiki, "Thunder khopesh", Raging Echoes): a standard attack
 * that hits (its accuracy roll succeeds) has a 1 in [BOLT_ODDS] chance to summon a lightning bolt
 * at the target, which strikes the 3x3 round it a moment later for up to half the player's max hit
 * ([KhopeshLightning]: no accuracy roll, no experience). Its special attack, Lingering Lightning,
 * is the special-attacks module's.
 *
 * The rest of the swing is the standard melee attack: the weapon's animation, the accuracy and
 * damage rolls, experience, the hit and the combat mastery's echoes.
 */
class ThunderKhopeshWeapons
@Inject
constructor(private val lightning: KhopeshLightning, private val random: GameRandom) : WeaponMap {
    override fun WeaponRepository.register(manager: WeaponAttackManager) {
        register(echo_kbd_objs.khopesh, ThunderKhopesh(manager, lightning, random))
    }

    private class ThunderKhopesh(
        private val manager: WeaponAttackManager,
        private val lightning: KhopeshLightning,
        private val random: GameRandom,
    ) : MeleeWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Melee,
        ): Boolean {
            swing(target, attack)
            manager.queueMeleeEchoes(this, target, attack)
            manager.continueCombat(this, target)
            return true
        }

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Melee,
        ): Boolean {
            swing(target, attack)
            manager.continueCombat(this, target)
            return true
        }

        private fun ProtectedAccess.swing(target: PathingEntity, attack: CombatAttack.Melee) {
            manager.playWeaponFx(this, attack)
            val accurate =
                manager.rollMeleeAccuracy(
                    source = this,
                    target = target,
                    attackType = attack.type,
                    attackStyle = attack.style,
                    blockType = attack.type,
                    multiplier = 1.0,
                )
            val damage =
                if (accurate) {
                    manager.rollMeleeMaxHit(this, target, attack.type, attack.style, 1.0)
                } else {
                    0
                }
            manager.giveCombatXp(this, target, attack, damage)
            manager.queueMeleeHit(this, target, damage)
            if (accurate && random.of(BOLT_ODDS) == 0) {
                val maxHit =
                    manager.calculateMeleeMaxHit(this, target, attack.type, attack.style, 1.0)
                lightning.summon(player, target, maxHit / 2, ThunderKhopeshSpots.bolt)
            }
        }
    }

    companion object {
        /** Wiki: a 20% chance. */
        const val BOLT_ODDS = 5
    }
}
