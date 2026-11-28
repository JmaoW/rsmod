package org.rsmod.api.player.hit.processor

import kotlin.math.min
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.headbars
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.spotanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.headbar.InternalPlayerHeadbars
import org.rsmod.api.player.hit.events.PlayerHitEvents
import org.rsmod.api.player.lefthand
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.PlayerHealModifiers
import org.rsmod.api.player.stat.baseHitpointsLvl
import org.rsmod.api.player.stat.basePrayerLvl
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.prayerLvl
import org.rsmod.api.player.torso
import org.rsmod.api.random.GameRandom
import org.rsmod.game.headbar.Headbar
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.synth.SynthType

public object StandardPlayerHitProcessor : QueuedPlayerHitProcessor {
    private val hitSoundsBodyA =
        listOf(synths.human_hit_1, synths.human_hit_2, synths.human_hit_3, synths.human_hit_4)

    private val hitSoundsBodyB = listOf(synths.female_hit_1, synths.female_hit_2)

    override fun ProtectedAccess.process(hit: Hit) {
        if (!hit.isValid(this)) {
            return
        }
        preventLogout("You can't log out until 10 seconds after the end of combat.", 16)

        // TODO(combat): Process degradation, ring of recoil, retribution, etc.

        // A player who is teleporting is out of reach of the hit, so it does no damage.
        val teleporting = mapClock <= player.teleportingUntil
        val landing = PlayerHitEvents.Landing(player, hit, if (teleporting) 0 else hit.damage)
        if (landing.damage > 0) {
            publish(landing)
        }
        val damage = min(player.hitpoints, landing.damage.coerceAtLeast(0))
        if (damage > 0) {
            statSub(stats.hitpoints, constant = damage, percent = 0)
            val npcSource = if (hit.isFromNpc) findHitNpcSource(hit) else null
            publish(PlayerHitEvents.Impact(player, hit, damage, npcSource))
        }

        playDefendSound(hit, random)

        val queueDeath = player.hitpoints == 0 && queues.death !in player.queueList
        if (queueDeath) {
            queueDeath()
        } else {
            triggerRedemption()
        }

        player.showHitmark(hit.hitmark)

        val headbar = hit.createHeadbar(player.hitpoints, player.baseHitpointsLvl)
        player.showHeadbar(headbar)
    }

    /**
     * Redemption heals the player by a quarter of their Prayer level and drains all of their Prayer
     * points when a hit leaves them below 10% of their hitpoints. The heal goes through
     * [PlayerHealModifiers] (combat mastery passive 2 raises it by 20%).
     */
    private fun ProtectedAccess.triggerRedemption() {
        if (player.vars[varbits.redemption] == 0) {
            return
        }
        val hitpoints = player.hitpoints
        if (hitpoints <= 0 || hitpoints * 10 >= player.baseHitpointsLvl) {
            return
        }

        val heal = PlayerHealModifiers.apply(player, player.basePrayerLvl / 4)
        statHeal(stats.hitpoints, constant = heal, percent = 0)
        statSub(stats.prayer, constant = player.prayerLvl, percent = 0)
        spotanim(spotanims.redemption)
    }

    private fun Hit.isValid(access: ProtectedAccess): Boolean {
        // Currently, we only have evidence of this validation being applied to hits dealt by npcs.
        if (!isFromNpc) {
            return true
        }
        // Only melee-based hits can be invalidated here.
        if (type != HitType.Melee) {
            return true
        }
        // If the npc that dealt the hit can no longer be found, the hit is invalidated. This can
        // occur when the npc's internal `uid` is reassigned (e.g., due to transmogrification).
        val npc = access.findHitNpcSource(this) ?: return false
        return npc.hitpoints > 0
    }

    private fun ProtectedAccess.playDefendSound(hit: Hit, random: GameRandom) {
        val lefthandType = player.lefthand?.let(::ocType)
        val torsoType = player.torso?.let(::ocType)
        val bodyType = player.appearance.bodyType

        val defendSound = resolveDefendSound(lefthandType, torsoType, hit.damage, bodyType, random)
        soundSynth(defendSound, delay = 20)

        val playerSource = if (hit.isFromPlayer) findHitPlayerSource(hit) else null
        playerSource?.soundSynth(defendSound)
    }

    private fun resolveDefendSound(
        lefthand: UnpackedObjType?,
        torso: UnpackedObjType?,
        damage: Int,
        bodyType: Int,
        random: GameRandom,
    ): SynthType =
        when {
            damage == 0 -> resolveBlockSound(lefthand, torso, random)
            bodyType == constants.bodytype_a -> random.pick(hitSoundsBodyA)
            bodyType == constants.bodytype_b -> random.pick(hitSoundsBodyB)
            else -> throw NotImplementedError("Sound for body type is not implemented: $bodyType")
        }

    private fun resolveBlockSound(
        lefthand: UnpackedObjType?,
        torso: UnpackedObjType?,
        random: GameRandom,
    ): SynthType {
        val lefthandSound = lefthand?.randomBlockSound(random)
        if (lefthandSound != null) {
            return lefthandSound
        }

        val torsoSound = torso?.randomBlockSound(random)
        if (torsoSound != null) {
            return torsoSound
        }

        return synths.human_block_1
    }

    private fun UnpackedObjType.randomBlockSound(random: GameRandom): SynthType? {
        val sounds =
            listOfNotNull(
                paramOrNull(params.item_block_sound1),
                paramOrNull(params.item_block_sound2),
                paramOrNull(params.item_block_sound3),
                paramOrNull(params.item_block_sound4),
                paramOrNull(params.item_block_sound5),
            )
        return random.pickOrNull(sounds)
    }

    private fun Hit.createHeadbar(currHp: Int, maxHp: Int): Headbar =
        InternalPlayerHeadbars.createFromHitmark(hitmark, currHp, maxHp, headbars.health_30)
}
