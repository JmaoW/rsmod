package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.lefthand
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.event.CerberusExtraSynths
import org.rsmod.content.other.dragonfire.Breath
import org.rsmod.content.other.dragonfire.Dragonfire
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid

/**
 * How Cerberus' attacks look and what they do (OSRS Wiki, "Cerberus/Strategies"). [Cerberus]
 * decides when she attacks and with what, and times the souls and the lava; this class sends the
 * animations and projectiles and deals the damage.
 * - Her **bite** (stab), **ranged** ball of spikes and **magic** ball each hit up to [MAX_HIT],
 *   roll against the player's defence, and the protection prayer for the style stops them.
 * - A **Summoned Soul** hits for [SOUL_DAMAGE] whatever the player's defence and hitpoints, unless
 *   they pray against its style as it attacks: then it drains [SOUL_DRAIN] prayer points instead. A
 *   spectral spirit shield halves the drain; an elysian spirit shield lowers the damage to
 *   [SOUL_DAMAGE_ELYSIAN]. (Ward of Arceuus is not in the league.)
 * - A **lava pool** hurts whoever it lands on for [LAVA_SPLASH], and whoever stands in it after
 *   that by `Breath.CerberusLava` (15, less with dragonfire protection).
 */
class CerberusAttacks
@Inject
constructor(
    private val attacks: NpcAttacks,
    private val dragonfire: Dragonfire,
    private val masteries: CombatMasteryEffects,
    private val worldRepo: WorldRepository,
) {
    /** [npc] attacks [target] with [style]. A bite lands wherever the target is (the triple's). */
    fun standard(npc: Npc, target: Player, style: CerberusStyle) {
        val attack =
            when (style) {
                CerberusStyle.Melee -> MELEE
                CerberusStyle.Ranged -> RANGED
                CerberusStyle.Magic -> MAGIC
            }
        attacks.attack(npc, target, attack)
    }

    /** Her howl as the souls rise. */
    fun howl(npc: Npc) {
        npc.anim(cerberus_seqs.howl)
        worldRepo.soundArea(npc.coords, CerberusExtraSynths.howl, 0, 1, 12)
        npc.say(HOWL)
    }

    /** Her growl as she spits the lava. */
    fun growl(npc: Npc) {
        npc.anim(cerberus_seqs.lava)
        worldRepo.soundArea(npc.coords, CerberusExtraSynths.spray, 0, 1, 8)
        npc.say(GROWL)
    }

    /** Whether [player] prays against [style] right now. */
    fun isProtected(player: Player, style: CerberusStyle): Boolean {
        val prayer =
            when (style) {
                CerberusStyle.Melee -> varbits.protect_from_melee
                CerberusStyle.Ranged -> varbits.protect_from_missiles
                CerberusStyle.Magic -> varbits.protect_from_magic
            }
        return player.vars[prayer] == 1
    }

    /**
     * [soul] attacks [target] with its [style], with the league's recoloured projectiles for an
     * [echo] soul. Returns the ticks until the attack lands.
     */
    fun soulAttack(soul: Npc, target: Player, style: CerberusStyle, echo: Boolean = false): Int {
        val spots = cerberus_spotanims
        val (anim, travel) =
            when (style) {
                CerberusStyle.Melee ->
                    cerberus_seqs.soul_melee to
                        if (echo) spots.echo_soul_melee_travel else spots.soul_melee_travel
                CerberusStyle.Ranged ->
                    cerberus_seqs.soul_ranged to
                        if (echo) spots.echo_ranged_travel else spots.ranged_travel
                CerberusStyle.Magic ->
                    cerberus_seqs.soul_magic to
                        if (echo) spots.echo_magic_travel else spots.magic_travel
            }
        soul.facePlayer(target)
        soul.anim(anim)
        val flight = worldRepo.projAnim(soul, target, travel, projanims.magic_spell)
        return maxOf(1, flight.durations.serverDelay)
    }

    /**
     * A soul's attack reaches [target]: [protected] (the right prayer was on as it attacked) drains
     * their prayer, else it hurts them. A soul that does not [drain][drains] (the Echo's) does
     * nothing at all to a protected player, and is not softened by the spirit shields.
     */
    fun soulLands(soul: Npc, target: Player, protected: Boolean, drains: Boolean = true) {
        if (!drains) {
            if (!protected) {
                hurt(soul, target, ECHO_SOUL_DAMAGE, capped = false)
            }
            return
        }
        if (protected) {
            val drain =
                if (wears(target, cerberus_objs.spectral_spirit_shield)) SOUL_DRAIN / 2
                else SOUL_DRAIN
            target.statSub(stats.prayer, drain, 0)
            return
        }
        val damage =
            if (wears(target, cerberus_objs.elysian_spirit_shield)) SOUL_DAMAGE_ELYSIAN
            else SOUL_DAMAGE
        hurt(soul, target, damage, capped = false)
    }

    private fun wears(player: Player, shield: ObjType): Boolean =
        player.lefthand?.isType(shield) == true

    /** Spits a ball of lava at [tile]. Returns the ticks until it lands. */
    fun lavaFlight(npc: Npc, tile: CoordGrid): Int {
        val flight =
            worldRepo.projAnim(npc, tile, cerberus_spotanims.lava_travel, projanims.magic_spell)
        return maxOf(1, flight.durations.serverDelay)
    }

    /** A pool lands on [tile]. */
    fun poolLands(tile: CoordGrid) {
        worldRepo.spotanimMap(cerberus_spotanims.lava_pool, tile)
    }

    /** [player] stood on a pool's tile as it landed. */
    fun lavaSplash(npc: Npc, player: Player) {
        hurt(npc, player, LAVA_SPLASH)
    }

    /** [player] is standing in a pool. */
    fun lavaBurn(npc: Npc, player: Player) {
        val damage = Breath.CerberusLava.maxHit(dragonfire.protectionOf(player), burntRoll = true)
        hurt(npc, player, damage)
    }

    // The Echo -----------------------------------------------------------------------------------

    /**
     * The Echo attacks [target] with [style]: the same moves as Cerberus, with the league's
     * recoloured balls and her own [ECHO_MAX_HIT].
     */
    fun echoStandard(npc: Npc, target: Player, style: CerberusStyle) {
        val attack =
            when (style) {
                CerberusStyle.Melee -> ECHO_MELEE
                CerberusStyle.Ranged -> ECHO_RANGED
                CerberusStyle.Magic -> ECHO_MAGIC
            }
        attacks.attack(npc, target, attack)
    }

    /** The Echo spits a ball of lava at [tile], where a pool starts. Returns the ticks to land. */
    fun echoLavaFlight(npc: Npc, tile: CoordGrid): Int {
        val flight =
            worldRepo.projAnim(
                npc,
                tile,
                cerberus_spotanims.echo_lava_travel,
                projanims.magic_spell,
            )
        return maxOf(1, flight.durations.serverDelay)
    }

    /** Shows the Echo's lava burning on [tile]. */
    fun echoLavaFlame(tile: CoordGrid) {
        worldRepo.spotanimMap(cerberus_spotanims.echo_lava_pool, tile)
    }

    /** [player] stands in the Echo's lava. */
    fun echoLavaBurn(npc: Npc, player: Player) {
        hurt(npc, player, ECHO_LAVA_DAMAGE)
    }

    /**
     * Hits [player] for [damage] that no prayer protects against, a tick from now, from [npc],
     * after the combat mastery that lowers damage taken. [capped] keeps it to their hitpoints, so
     * eating before it lands saves them; the souls' hits are not capped (the wiki: tick eating does
     * not work against them).
     */
    fun hurt(npc: Npc, player: Player, damage: Int, capped: Boolean = true): Int {
        if (damage <= 0 || !player.isValidTarget()) {
            return 0
        }
        val reduced = masteries.reduceDamageTaken(player, damage)
        val dealt = if (capped) minOf(reduced, player.hitpoints) else reduced
        player.queueImpactHit(npc, 1, HitType.Typeless, dealt)
        return dealt
    }

    companion object {
        const val MAX_HIT = 23
        const val SOUL_DAMAGE = 30
        const val SOUL_DAMAGE_ELYSIAN = 22
        const val SOUL_DRAIN = 30
        const val LAVA_SPLASH = 10

        /**
         * The Echo's standard attacks. The wiki gives her a max hit of 79 without saying for what;
         * the npc max hit formula on her Strength of 275 gives 28 (it gives Cerberus' 23 on her
         * 220), so 28 it is (a guess). The 79 may be her lava.
         */
        const val ECHO_MAX_HIT = 28

        /** An Echo soul hits for 30, or nothing to a player praying against it (wiki). */
        const val ECHO_SOUL_DAMAGE = 30

        /**
         * The Echo's lava, every tick to whoever stands in it. The wiki only says "considerable and
         * rapid damage"; 12 is a guess.
         */
        const val ECHO_LAVA_DAMAGE = 12

        const val HOWL = "Aaarrrooooooo"
        const val GROWL = "Grrrrrrrrrrrrrr"

        val MELEE =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = cerberus_seqs.bite,
                meleeType = MeleeAttackType.Stab,
                maxHit = MAX_HIT,
            )

        val RANGED =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = cerberus_seqs.ranged,
                projectile = cerberus_spotanims.ranged_travel,
                projanim = projanims.magic_spell,
                impactSpot = cerberus_spotanims.ranged_impact,
                maxHit = MAX_HIT,
            )

        val MAGIC =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = cerberus_seqs.magic,
                projectile = cerberus_spotanims.magic_travel,
                projanim = projanims.magic_spell,
                impactSpot = cerberus_spotanims.magic_impact,
                maxHit = MAX_HIT,
            )

        val ECHO_MELEE = MELEE.copy(maxHit = ECHO_MAX_HIT)

        val ECHO_RANGED =
            RANGED.copy(
                projectile = cerberus_spotanims.echo_ranged_travel,
                impactSpot = cerberus_spotanims.echo_ranged_impact,
                maxHit = ECHO_MAX_HIT,
            )

        val ECHO_MAGIC =
            MAGIC.copy(
                projectile = cerberus_spotanims.echo_magic_travel,
                impactSpot = cerberus_spotanims.echo_magic_impact,
                maxHit = ECHO_MAX_HIT,
            )
    }
}
