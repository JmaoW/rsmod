package org.rsmod.content.other.special.attacks.magic

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.manager.CombatChargeManager
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.obj.charges.ObjChargeManager.Companion.isFailure
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.magicLvl
import org.rsmod.api.weapons.MagicWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.content.other.special.attacks.configs.TridentSeqs
import org.rsmod.content.other.special.attacks.configs.TridentSynths
import org.rsmod.content.other.special.attacks.ranged.ToxicBlowpipeAmmo
import org.rsmod.content.other.special.attacks.support.SpecialDots
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.obj.Wearpos

/**
 * The tridents' built-in spell (OSRS Wiki, "Trident of the Seas" / "Trident of the Swamp"; cast
 * look from rsprox captures via tsps): one charge a cast, every 4 ticks from 7 tiles (the weapon's
 * own speed and range). The seas' spell hits up to floor(Magic / 3) - 5, the swamp's up to
 * floor(Magic / 3) - 2, both raised by magic damage bonuses. A successful hit of the swamp trident
 * envenoms the target one time in four, always against a monster when a serpentine helm is worn
 * (the blowpipe's rule, [ToxicBlowpipeAmmo.rollVenom]).
 *
 * Every hundredth charge left gives a reminder; the last one empties the trident into its uncharged
 * form (the charge manager swaps it) and stops the fight. The Kraken's fully charged trident is
 * turned into an ordinary one holding 2,500 charges as it casts its first spell.
 *
 * The swamp's venom on spells cast by hand while wielding it is in [TridentVenom].
 *
 * Not built: the wiki's rule that its charges cannot be used against players in dangerous PvP.
 */
class TridentWeapons
@Inject
constructor(
    private val charges: CombatChargeManager,
    private val dots: SpecialDots,
    private val blowpipeAmmo: ToxicBlowpipeAmmo,
    private val worldQueues: WorldQueueList,
) : WeaponMap {
    override fun WeaponRepository.register(manager: WeaponAttackManager) {
        for (form in TridentForm.all) {
            register(form.charged, Charged(manager, form))
            register(form.uncharged, Uncharged(manager, form))
        }
        val seas = TridentForm.all.first()
        register(TridentForm.FULL, Charged(manager, seas))
    }

    private inner class Charged(
        private val manager: WeaponAttackManager,
        private val form: TridentForm,
    ) : MagicWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Staff,
        ): Boolean {
            cast(target, attack)
            return true
        }

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Staff,
        ): Boolean {
            cast(target, attack)
            return true
        }

        private fun ProtectedAccess.cast(target: PathingEntity, attack: CombatAttack.Staff) {
            val worn = player.worn[RIGHT_HAND] ?: return
            player.worn[RIGHT_HAND] = TridentForm.opened(worn)

            val result = charges.attemptDetractWeapon(player, varobjs.trident_charges)
            if (result.isFailure()) {
                manager.stopCombat(this)
                mes(noChargesMessage(form))
                return
            }

            anim(TridentSeqs.cast)
            spotanim(form.casting, height = CAST_HEIGHT)
            val proj = manager.spawnProjectile(this, target, form.travel, projanims.magic_spell)
            val (serverDelay, clientDelay) = proj.durations

            val splash = manager.rollStaffSplash(this, target, attack)
            if (splash) {
                manager.playSplashFx(this, target, clientDelay, TridentSynths.cast, SOUND_RADIUS)
                manager.queueSplashHit(this, target, clientDelay, serverDelay)
            } else {
                val damage = manager.rollStaffMaxHit(this, target, form.baseMaxHit(player.magicLvl))
                manager.playMagicHitFx(
                    source = this,
                    target = target,
                    clientDelay = clientDelay,
                    castSound = TridentSynths.cast,
                    soundRadius = SOUND_RADIUS,
                    hitSpot = form.impact,
                    hitSpotHeight = CAST_HEIGHT,
                    hitSound = TridentSynths.impact,
                )
                manager.giveCombatXp(this, target, attack, damage)
                manager.queueMagicHit(this, target, damage, clientDelay, serverDelay)
                if (form.swamp && blowpipeAmmo.rollVenom(player, target)) {
                    val source = player
                    worldQueues.add(serverDelay) { dots.venom(target, source) }
                }
            }

            val left = result.chargesLeft
            if (left == 0) {
                manager.stopCombat(this)
                mes("Your ${form.name} has run out of charges.")
                return
            }
            if (left % TridentForm.WARN_EVERY == 0) {
                mes("Your ${form.name} has $left charges left.")
            }
            manager.continueCombat(this, target)
        }
    }

    private class Uncharged(
        private val manager: WeaponAttackManager,
        private val form: TridentForm,
    ) : MagicWeapon {
        override suspend fun ProtectedAccess.attack(
            target: Npc,
            attack: CombatAttack.Staff,
        ): Boolean {
            refuse()
            return true
        }

        override suspend fun ProtectedAccess.attack(
            target: Player,
            attack: CombatAttack.Staff,
        ): Boolean {
            refuse()
            return true
        }

        private fun ProtectedAccess.refuse() {
            manager.stopCombat(this)
            mes(noChargesMessage(form))
        }
    }

    private companion object {
        val RIGHT_HAND = Wearpos.RightHand.slot

        /** The captures' spotanim height for the cast and the impact. */
        const val CAST_HEIGHT = 92

        const val SOUND_RADIUS = 10

        fun noChargesMessage(form: TridentForm): String =
            if (form.swamp) {
                "Your trident has no charges. It needs to be charged with death runes, chaos " +
                    "runes, fire runes and Zulrah's scales."
            } else {
                "Your trident has no charges. It needs to be charged with death runes, chaos " +
                    "runes, fire runes and coins."
            }
    }
}
