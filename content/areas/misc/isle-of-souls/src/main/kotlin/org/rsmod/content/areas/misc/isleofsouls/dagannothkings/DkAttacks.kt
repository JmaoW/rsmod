package org.rsmod.content.areas.misc.isleofsouls.dagannothkings

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.NpcTargeting
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.combat.formulas.AccuracyFormulae
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.content.areas.misc.isleofsouls.dungeons.PlayerPoison
import org.rsmod.content.areas.misc.isleofsouls.event.DkExtraSynths
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.proj.ProjAnim
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.map.CoordGrid

/**
 * The attacks of the Dagannoth Kings and the spinolyps (OSRS Wiki). Each king attacks every 4 ticks
 * with its one style; the protection prayer for that style blocks it.
 * - **Rex**: a slash, up to 26.
 * - **Prime**: a water-wave-like magic attack, up to 50, that also hits every other player within a
 *   tile of its target (the wiki's "3x3 radius around his target"), each with their own roll.
 * - **Supreme**: a spine, ranged, up to 30, also fired at every player within 3 tiles of its target
 *   (the wiki's "6x6 area around his target").
 *
 * A **spinolyp** has two attacks, each up to 10, and picks one at random (a guess: the wiki gives
 * no odds). Both roll its Ranged accuracy against the player's Ranged defence: a water-strike-like
 * one that does magic damage and drains a prayer point when it hits, and a ranged spine that can
 * poison (starting at 6). How often the spine poisons is not on the wiki; 1 in 4 hits is a guess.
 *
 * Not built: the spectral spirit shield halving the prayer drain, and the suspicious water's quick
 * melee attack on a player standing next to it.
 */
class DkAttacks
@Inject
constructor(
    private val attacks: NpcAttacks,
    private val targeting: NpcTargeting,
    private val accuracy: AccuracyFormulae,
    private val random: GameRandom,
    private val poison: PlayerPoison,
    private val worldRepo: WorldRepository,
    private val projAnimTypes: ProjAnimTypeList,
) {
    /** [npc], which is [king], attacks [primary], and for Prime and Supreme those round them. */
    fun king(npc: Npc, king: DkKing, primary: Player): List<Player> {
        val (attack, radius) =
            when (king) {
                DkKing.Rex -> REX_MELEE to 0
                DkKing.Prime -> PRIME_MAGIC to PRIME_SPLASH
                DkKing.Supreme -> SUPREME_RANGED to SUPREME_SPLASH
            }
        val targets = listOf(primary) + splashTargets(npc, primary, radius)
        for ((index, target) in targets.withIndex()) {
            attacks.attack(npc, target, attack, playAnim = index == 0)
        }
        return targets
    }

    /**
     * [npc], the Echo of [king], attacks [primary]: the same attacks as the king's, at tsps's max
     * hits (the user's call, 2026-11-30; the wiki's are Rex 48+, Prime "at least 49", Supreme 26),
     * with the Echo's graphics. Prime and Supreme keep their splash round the target (a guess: the
     * wiki says the kings "retain the same stats").
     */
    fun echoKing(npc: Npc, king: DkKing, primary: Player): List<Player> {
        val radius =
            when (king) {
                DkKing.Rex -> 0
                DkKing.Prime -> PRIME_SPLASH
                DkKing.Supreme -> SUPREME_SPLASH
            }
        val targets = listOf(primary) + splashTargets(npc, primary, radius)
        for ((index, target) in targets.withIndex()) {
            echoShot(npc, king, target, playAnim = index == 0)
        }
        return targets
    }

    /**
     * One Echo king's attack on [target], as the Raging Echoes recordings show it (tsps
     * `docs/dagannoth-kings.md`, "Echo Dagannoth Kings"):
     * - the protection prayer that counts is the one up on the king's attack tick, not when the hit
     *   lands, so a prayer flicked on for the attack tick blocks it and one raised as the hit lands
     *   is too late (the hit is sent typeless, so the landing's prayer is not read, and zeroed
     *   here);
     * - Prime's and Supreme's shots fly 10 to 46 + 5 a tile (from the king's south-west tile)
     *   client cycles, and the hit lands on the flight's whole ticks;
     * - where Prime's hits, a whirlpool; where either misses, a fizzle.
     */
    private fun echoShot(npc: Npc, king: DkKing, target: Player, playAnim: Boolean) {
        val prayed =
            when (king) {
                DkKing.Rex -> target.vars[varbits.protect_from_melee]
                DkKing.Prime -> target.vars[varbits.protect_from_magic]
                DkKing.Supreme -> target.vars[varbits.protect_from_missiles]
            } == 1
        val attack =
            when (king) {
                DkKing.Rex -> ECHO_REX_MELEE
                DkKing.Prime -> ECHO_PRIME_MAGIC
                DkKing.Supreme -> ECHO_SUPREME_RANGED
            }.let { base ->
                if (king == DkKing.Rex) {
                    base
                } else {
                    val cycles = echoFlightCycles(npc.coords, target.coords)
                    val travel =
                        if (king == DkKing.Prime) echo_dk_spotanims.prime_travel
                        else echo_dk_spotanims.supreme_travel
                    val type = if (king == DkKing.Prime) projanims.magic_spell else projanims.arrow
                    val proj =
                        ProjAnim.fromBoundsToPlayer(
                                npc.bounds(),
                                target,
                                travel.id,
                                projAnimTypes[type],
                            )
                            .copy(startTime = ECHO_SHOT_START_CYCLES, endTime = cycles)
                    worldRepo.projAnim(proj)
                    base.copy(hitDelay = echoLandingTicks(cycles))
                }
            }
        val onImpact = NpcImpactListener { hurt, hit ->
            if (king != DkKing.Rex) {
                val accurate = hit.damage > 0
                hurt.soundSynth(
                    when {
                        !accurate -> DkExtraSynths.supreme_impact
                        king == DkKing.Prime -> DkExtraSynths.prime_hit
                        else -> DkExtraSynths.supreme_hit
                    }
                )
                val impact =
                    when {
                        king == DkKing.Prime && accurate -> echo_dk_spotanims.prime_hit
                        king == DkKing.Prime -> echo_dk_spotanims.prime_miss
                        accurate -> null
                        else -> echo_dk_spotanims.supreme_miss
                    }
                impact?.let { hurt.spotanim(it, height = if (accurate) 0 else MISS_HEIGHT) }
            }
            if (prayed) {
                hit.damage = 0
            }
        }
        attacks.attack(npc, target, attack, playAnim = playAnim, onImpact = onImpact)
    }

    /** The other players within [radius] tiles of [primary] that [npc] can reach. */
    fun splashTargets(npc: Npc, primary: Player, radius: Int): List<Player> {
        if (radius <= 0) {
            return emptyList()
        }
        return targeting.inRange(npc).filter {
            it !== primary && it.coords.chebyshevDistance(primary.coords) <= radius
        }
    }

    /** A spinolyp shoots at [target]: its magic or its ranged attack, at random. */
    fun spinolyp(npc: Npc, target: Player) {
        val lands = accuracy.rollRangedAccuracy(npc, target, random)
        val maxHit = if (lands) SPINOLYP_MAX else 0
        if (random.of(2) == 0) {
            val attack = SPINOLYP_MAGIC.copy(maxHit = maxHit)
            attacks.attack(npc, target, attack, onImpact = drainPrayer)
        } else {
            val attack = SPINOLYP_RANGED.copy(maxHit = maxHit)
            attacks.attack(npc, target, attack, onImpact = maybePoison)
        }
    }

    private val drainPrayer = NpcImpactListener { target, hit ->
        if (hit.damage > 0) {
            target.statSub(stats.prayer, PRAYER_DRAIN, 0)
        }
    }

    private val maybePoison = NpcImpactListener { target, hit ->
        if (hit.damage > 0 && random.of(POISON_ODDS) == 0) {
            poison.poison(target, POISON_DAMAGE)
        }
    }

    companion object {
        const val REX_MAX = 26
        const val PRIME_MAX = 50
        const val SUPREME_MAX = 30
        const val SPINOLYP_MAX = 10

        /** Prime also hits players within this many tiles of its target. */
        const val PRIME_SPLASH = 1

        /** Supreme also shoots at players within this many tiles of its target. */
        const val SUPREME_SPLASH = 3

        const val PRAYER_DRAIN = 1
        const val POISON_DAMAGE = 6

        /** One in this many of a spinolyp's ranged hits that do damage poisons. A guess. */
        const val POISON_ODDS = 4

        val REX_MELEE =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = dk_seqs.rex_attack,
                meleeType = MeleeAttackType.Slash,
                maxHit = REX_MAX,
            )

        val PRIME_MAGIC =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = dk_seqs.prime_attack,
                sound = synths.waterwave_cast_and_fire,
                projectile = dk_spotanims.prime_travel,
                projanim = projanims.magic_spell,
                impactSpot = dk_spotanims.prime_impact,
                maxHit = PRIME_MAX,
            )

        val SUPREME_RANGED =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = dk_seqs.supreme_attack,
                sound = DkExtraSynths.supreme_impact,
                projectile = dk_spotanims.supreme_travel,
                projanim = projanims.arrow,
                maxHit = SUPREME_MAX,
            )

        /**
         * The Echo kings' max hits as tsps has them (the user's call, 2026-11-30): Supreme's is the
         * wiki Echo profile's 26; the wiki gives Rex only "48+" and Prime "49+", so tsps keeps the
         * normal kings' (Rex 26, Prime 50).
         */
        const val ECHO_REX_MAX = REX_MAX
        const val ECHO_PRIME_MAX = PRIME_MAX
        const val ECHO_SUPREME_MAX = 26

        /**
         * The Echo kings' attacks: typeless, so the prayer is judged on the attack tick by
         * [echoShot] and not when the hit lands; their accuracy is still rolled in their style.
         * Prime's and Supreme's projectiles are sent by [echoShot] with the recorded timings.
         */
        val ECHO_REX_MELEE = REX_MELEE.copy(maxHit = ECHO_REX_MAX, typeless = true)

        val ECHO_PRIME_MAGIC =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = dk_seqs.prime_attack,
                sound = DkExtraSynths.prime_launch,
                maxHit = ECHO_PRIME_MAX,
                typeless = true,
            )

        val ECHO_SUPREME_RANGED =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = dk_seqs.supreme_attack,
                sound = DkExtraSynths.supreme_launch,
                maxHit = ECHO_SUPREME_MAX,
                typeless = true,
            )

        /** Recorded: Prime's and Supreme's shots leave 10 client cycles in... */
        const val ECHO_SHOT_START_CYCLES = 10

        /** ...and land 46 + 5 a tile (Chebyshev, from the king's south-west tile) cycles in. */
        const val ECHO_SHOT_BASE_CYCLES = 46
        const val ECHO_SHOT_CYCLES_PER_TILE = 5

        /** Recorded: a miss's fizzle is shown this high. */
        const val MISS_HEIGHT = 124

        /** An Echo shot's flight in client cycles from a king on [from] to [to]. */
        fun echoFlightCycles(from: CoordGrid, to: CoordGrid): Int =
            ECHO_SHOT_BASE_CYCLES + ECHO_SHOT_CYCLES_PER_TILE * from.chebyshevDistance(to)

        /** The tick an Echo shot of [cycles] hits on: its flight's whole ticks. */
        fun echoLandingTicks(cycles: Int): Int = maxOf(1, cycles / 30)

        /** Its accuracy is rolled by [spinolyp], so it always "hits" for 0 up to the max set. */
        val SPINOLYP_MAGIC =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = dk_seqs.spinolyp_attack,
                projectile = dk_spotanims.spinolyp_magic_travel,
                projanim = projanims.magic_spell,
                impactSpot = dk_spotanims.spinolyp_magic_impact,
                maxHit = SPINOLYP_MAX,
                alwaysHits = true,
            )

        val SPINOLYP_RANGED =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = dk_seqs.spinolyp_attack,
                projectile = dk_spotanims.spinolyp_ranged_travel,
                projanim = projanims.arrow,
                maxHit = SPINOLYP_MAX,
                alwaysHits = true,
            )
    }
}
