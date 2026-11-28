package org.rsmod.content.other.special.attacks.support

import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.combat.manager.PlayerAttackManager
import org.rsmod.api.npc.isValidTarget
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.interact.InteractionOp
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey

/**
 * The thunder khopesh's lightning bolt (OSRS Wiki, "Thunder khopesh", Raging Echoes): summoned at
 * the middle of the target's tiles when the effect triggers, it strikes [STRIKE_DELAY] ticks later
 * and hurts every enemy then in the 3x3 round that tile, so a target that has moved away escapes
 * it. It never misses, gives no experience, and each enemy takes a roll of 0 to the bolt's max.
 *
 * Used by its passive (an isle `MeleeWeapon`) and by its special attack, Lingering Lightning.
 */
@Singleton
class KhopeshLightning
@Inject
constructor(
    private val manager: PlayerAttackManager,
    private val npcRepo: NpcRepository,
    private val worldRepo: WorldRepository,
    private val worldQueues: WorldQueueList,
    private val random: GameRandom,
) {
    /**
     * Summons a bolt for [source] at the middle of [target] now, shown as [spot]; it strikes for up
     * to [maxHit] each. Players are only struck as the [target] itself; with an npc as the target,
     * every attackable npc in the 3x3 is.
     */
    fun summon(source: Player, target: PathingEntity, maxHit: Int, spot: SpotanimType) {
        val centre = middleOf(target)
        worldRepo.spotanimMap(spot, centre)
        val max = max(0, maxHit)
        worldQueues.add(STRIKE_DELAY - 1) {
            for (victim in victimsAt(target, centre)) {
                manager.queueTypelessHit(source, victim, random.of(0..max), delay = 1)
            }
        }
    }

    private fun victimsAt(target: PathingEntity, centre: CoordGrid): List<PathingEntity> {
        if (target is Player) {
            return if (target.isValidTarget() && covers(target, centre)) listOf(target)
            else emptyList()
        }
        val found = ArrayList<PathingEntity>()
        for (npc in npcRepo.findAll(ZoneKey.from(centre), ZONE_RADIUS)) {
            if (found.size >= MAX_VICTIMS) {
                break
            }
            if (!npc.isAttackable() || !covers(npc, centre)) {
                continue
            }
            found += npc
        }
        return found
    }

    companion object {
        /** Ticks from the bolt being summoned to its strike (a guess from the wiki's animation). */
        const val STRIKE_DELAY = 2

        /** How many enemies one bolt can strike at most (as the other area specials). */
        const val MAX_VICTIMS = 9

        private const val ZONE_RADIUS = 1

        private fun Npc.isAttackable(): Boolean =
            isValidTarget() && visType.hasOp(InteractionOp.Op2)

        /** The tile in the middle of [entity]'s tiles. */
        fun middleOf(entity: PathingEntity): CoordGrid =
            entity.coords.translate(entity.size / 2, entity.size / 2)

        /** Whether any tile of [entity] is in the 3x3 round [centre]. */
        fun covers(entity: PathingEntity, centre: CoordGrid): Boolean {
            if (entity.coords.level != centre.level) {
                return false
            }
            val x = entity.coords.x
            val z = entity.coords.z
            val size = entity.size
            val nearX = abs(centre.x - centre.x.coerceIn(x, x + size - 1)) <= 1
            val nearZ = abs(centre.z - centre.z.coerceIn(z, z + size - 1)) <= 1
            return nearX && nearZ
        }
    }
}
