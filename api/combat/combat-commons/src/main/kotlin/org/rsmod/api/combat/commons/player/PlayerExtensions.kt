package org.rsmod.api.combat.commons.player

import kotlin.math.min
import org.rsmod.api.config.refs.categories
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.seqs
import org.rsmod.api.config.refs.spotanims
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.lefthand
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.righthand
import org.rsmod.api.player.vars.boolVarp
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcUid
import org.rsmod.game.entity.player.PlayerUid
import org.rsmod.game.seq.EntitySeq
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.seq.SeqType
import org.rsmod.game.type.seq.SeqTypeList
import org.rsmod.game.type.seq.UnpackedSeqType

private val ProtectedAccess.autoRetaliateDisabled by boolVarp(varps.option_nodef)

public fun Player.queueCombatRetaliate(source: Npc, delay: Int = 1) {
    strongQueue(queues.com_retaliate_npc, delay, source.uid)
}

public fun ProtectedAccess.combatRetaliate(uid: NpcUid, flinchDelay: Int) {
    if (autoRetaliateDisabled || isBusy2) {
        return
    }
    val source = findUid(uid) ?: return

    if (actionDelay < mapClock) {
        actionDelay = mapClock + flinchDelay
    }

    opNpc2(source)
}

public fun Player.queueCombatRetaliate(source: Player, delay: Int = 1) {
    strongQueue(queues.com_retaliate_player, delay, source.uid)
}

public fun ProtectedAccess.combatRetaliate(uid: PlayerUid, flinchDelay: Int) {
    preventLogout("You can't log out until 10 seconds after the end of combat.", 16)
    if (autoRetaliateDisabled || isBusy2) {
        return
    }
    val source = findUid(uid) ?: return

    if (actionDelay < mapClock) {
        actionDelay = mapClock + flinchDelay
    }

    opPlayer2(source)
}

/**
 * Plays the player's block animation for a hit. The block never cuts off the player's own swing:
 * - The client lets a new animation replace the playing one when its priority is the same or
 *   higher. Most block anims are priority 5 and attacks 6, but some weapons give their block the
 *   same priority as their attack (Viggora's chainmace: both 6), so a hit landing mid-swing would
 *   replace the attack with the block. The block is skipped while an animation of the same or
 *   higher priority is still playing when it would start. (A higher one would win in the client
 *   anyway; a lower one, such as an emote, is still cut off by the block as usual.)
 * - On the server, an animation only replaces one set earlier in the same tick if its priority is
 *   strictly higher. The block is set at the lowest priority, so an attack swung back on the same
 *   tick (auto retaliate, an npc and player attacking together) replaces it rather than losing to
 *   it, and a block set after an attack that tick does not replace it.
 */
public fun Player.combatPlayDefendAnim(
    objTypes: ObjTypeList,
    seqTypes: SeqTypeList,
    clientDelay: Int = 0,
) {
    val righthandType = objTypes.getOrNull(righthand)
    val lefthandType = objTypes.getOrNull(lefthand)
    val defendAnim = resolveDefendAnim(righthandType, lefthandType)
    val defendType = seqTypes[defendAnim.id] ?: return
    if (isPlayingOverBlock(seqTypes, defendType, clientDelay)) {
        return
    }
    anim(defendAnim, delay = clientDelay, priority = 0)
}

private fun Player.isPlayingOverBlock(
    seqTypes: SeqTypeList,
    defend: UnpackedSeqType,
    clientDelay: Int,
): Boolean {
    val last = lastSentSequence
    if (last == EntitySeq.NULL || last == EntitySeq.ZERO || last.id == defend.id) {
        return false
    }
    val playing = seqTypes[last.id] ?: return false
    if (playing.priority < defend.priority) {
        return false
    }
    val endClock =
        lastSentSequenceClock + last.delay / CLIENT_CYCLES_PER_TICK + playing.tickDuration
    val blockClock = currentMapClock + clientDelay / CLIENT_CYCLES_PER_TICK
    return blockClock < endClock
}

private const val CLIENT_CYCLES_PER_TICK = 30

private fun resolveDefendAnim(righthand: UnpackedObjType?, lefthand: UnpackedObjType?): SeqType {
    val righthandAnim = righthand?.param(params.defend_anim)
    val lefthandAnim = lefthand?.param(params.defend_anim)
    return when {
        lefthandAnim != null && !lefthandAnim.isType(seqs.human_unarmedblock) -> lefthandAnim
        righthandAnim != null -> righthandAnim
        else -> seqs.human_unarmedblock
    }
}

public fun Player.combatPlayDefendSpot(objTypes: ObjTypeList, ammo: ObjType?, clientDelay: Int) {
    val type = ammo?.let(objTypes::get) ?: return
    if (!type.isCategoryType(categories.javelin)) {
        return
    }
    spotanim(spotanims.ballista_special, delay = clientDelay, height = 146)
}

public fun Player.resolveCombatXpMultiplier(): Double = min(1.125, 1 + (0.025 * (combatLevel / 20)))
