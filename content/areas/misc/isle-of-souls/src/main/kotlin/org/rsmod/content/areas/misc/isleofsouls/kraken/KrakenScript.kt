package org.rsmod.content.areas.misc.isleofsouls.kraken

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcMeleeBlocks
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onApNpc2
import org.rsmod.api.script.onApNpcU
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLoc3
import org.rsmod.api.script.onOpNpc2
import org.rsmod.api.script.onOpNpcU
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The crevices in and out of the Kraken's pool, the whirlpools' "Disturb" and the fishing
 * explosive, the timer that runs a pool, the Kraken's and its tentacles' attacks and deaths, and
 * the rules for hurting a kraken. The fight itself is [Kraken].
 *
 * As in the real game the crevice is in the north of Kraken Cove: "Enter", "Private" (the real
 * game's 25,000 coin room) and "Peek". On the isle every team has a pool of its own, so Enter and
 * Private both lead into it and Peek counts the team. The real Kraken can only be fought on a
 * Kraken task; on the isle it needs [SLAYER_LEVEL] Slayer (the real level: the wiki says it cannot
 * be boosted) and no task, as for the Thermonuclear smoke devil.
 *
 * Krakens can only really be hurt with magic (the wiki, for the Kraken, its tentacles and the cave
 * krakens): a ranged hit deals a seventh of its damage (never less than 1 unless it rolled 0; Mod
 * Ash), and melee cannot reach them. A halberd that does reach hits nothing, with the wiki's
 * message.
 */
class KrakenScript
@Inject
constructor(
    private val kraken: Kraken,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
    private val npcTypes: NpcTypeList,
    private val meleeBlocks: NpcMeleeBlocks,
    private val worldRepo: WorldRepository,
) : PluginScript() {
    override fun ScriptContext.startup() {
        instances.register(KrakenInstance.type)

        onOpLoc1(kraken_locs.entrance) { squeezeIn() }
        onOpLoc2(kraken_locs.entrance) { squeezeIn(private = true) }
        onOpLoc3(kraken_locs.entrance) { peek() }
        onOpLoc1(kraken_locs.exit) { squeezeOut() }

        onPlayerSoftTimer(kraken_timers.tick) {
            if (!kraken.tick(player)) {
                player.clearSoftTimer(kraken_timers.tick)
            }
        }
        onPlayerLogout { kraken.sweep(except = player) }

        // "Disturb" works from the shore (the whirlpools sit in deep water).
        onApNpc2(kraken_npcs.tentacle_whirlpool) { disturbTentacle(it.npc) }
        onOpNpc2(kraken_npcs.tentacle_whirlpool) { disturbTentacle(it.npc) }
        onApNpc2(kraken_npcs.boss_whirlpool) { disturbBoss(it.npc) }
        onOpNpc2(kraken_npcs.boss_whirlpool) { disturbBoss(it.npc) }
        onApNpcU(kraken_npcs.boss_whirlpool) { useOnBoss(it.npc, it.invSlot, it.objType) }
        onOpNpcU(kraken_npcs.boss_whirlpool) { useOnBoss(it.npc, it.invSlot, it.objType) }

        // They cast from where they are, at whoever they are set on.
        onAiApPlayer2(kraken_npcs.boss) { kraken.attack(npc, it.target) }
        onAiOpPlayer2(kraken_npcs.boss) { kraken.attack(npc, it.target) }
        onAiApPlayer2(kraken_npcs.tentacle) { kraken.attack(npc, it.target) }
        onAiOpPlayer2(kraken_npcs.tentacle) { kraken.attack(npc, it.target) }
        // The run keeps them on a target: being hit changes nothing.
        onNpcQueue(kraken_npcs.boss, queues.com_retaliate_player) {}
        onNpcQueue(kraken_npcs.tentacle, queues.com_retaliate_player) {}
        onNpcQueue(kraken_npcs.boss, queues.death) { bossDeath() }
        onNpcQueue(kraken_npcs.tentacle, queues.death) { tentacleDeath() }

        for (type in listOf(kraken_npcs.boss, kraken_npcs.tentacle, kraken_npcs.cave_kraken)) {
            meleeBlocks.block(npcTypes[type], reachable = true)
        }
        onEvent<NpcHitEvents.ModifyAny> { styleRules(npc, hit, source) }
    }

    private suspend fun ProtectedAccess.squeezeIn(private: Boolean = false) {
        if (!canFace(player)) {
            mes(LEVEL_MESSAGE)
            return
        }
        if (private) {
            mes("Every team has a pool of its own here: no fee is needed.")
        }
        anim(kraken_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        when (kraken.enter(player)) {
            EnterResult.Entered -> {}
            EnterResult.AlreadyInside -> mes("You are already in the Kraken's pool.")
            EnterResult.NoSpace -> mes("There is no room for another pool right now. Try again.")
            EnterResult.InvalidEntry -> mes("The crevice is too narrow to squeeze through.")
        }
    }

    private suspend fun ProtectedAccess.squeezeOut() {
        anim(kraken_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        kraken.leave(player)
    }

    private fun ProtectedAccess.peek() {
        mes(peekMessage(kraken.teammatesInside(player)))
    }

    private fun ProtectedAccess.disturbTentacle(whirlpool: Npc) {
        if (!isWithinApRange(whirlpool, Kraken.DISTURB_RANGE)) {
            return
        }
        kraken.disturbTentacle(player, whirlpool)
    }

    private fun ProtectedAccess.disturbBoss(whirlpool: Npc) {
        if (!isWithinApRange(whirlpool, Kraken.DISTURB_RANGE)) {
            return
        }
        if (!kraken.disturbBoss(player, whirlpool)) {
            mes(NOTHING_HAPPENS)
        }
    }

    private fun ProtectedAccess.useOnBoss(whirlpool: Npc, slot: Int, obj: ObjType) {
        if (!isWithinApRange(whirlpool, Kraken.DISTURB_RANGE)) {
            return
        }
        if (obj.id != kraken_objs.fishing_explosive.id) {
            mes("Nothing interesting happens.")
            return
        }
        val distance = player.distanceTo(whirlpool)
        when (kraken.throwExplosive(player, whirlpool, distance)) {
            Kraken.Throw.Thrown -> {
                invDel(inv, kraken_objs.fishing_explosive, 1, slot = slot)
                anim(kraken_seqs.throw_explosive)
                spotanim(kraken_spotanims.explosive_launch, height = LAUNCH_HEIGHT)
                worldRepo.projAnimTimed(
                    source = player,
                    target = whirlpool,
                    spotanim = kraken_spotanims.explosive_travel,
                    type = projanims.thrown,
                    startTime = Kraken.EXPLOSIVE_START,
                    endTime = Kraken.explosiveEndCycle(distance),
                )
            }
            Kraken.Throw.AlreadyWaking -> {}
            Kraken.Throw.NotHere -> mes(NOTHING_HAPPENS)
        }
    }

    /** The Kraken dies; its drops fall under the player who gets them. */
    private suspend fun StandardNpcAccess.bossDeath() {
        val dropAt = kraken.bossDied(npc) ?: coords
        npcDeath.deathWithDrops(this, dropAt)
    }

    private suspend fun StandardNpcAccess.tentacleDeath() {
        kraken.tentacleDied(npc)
        npcDeath.deathNoDrops(this)
    }

    /** Magic only (see the class comment): applies to player hits on any kraken. */
    private fun styleRules(npc: Npc, hit: HitBuilder, source: Player?) {
        if (!hit.isFromPlayer || npc.visType.id !in KRAKEN_IDS) {
            return
        }
        when (hit.type) {
            HitType.Ranged -> hit.damage = rangedDamage(hit.damage)
            HitType.Melee -> {
                hit.damage = 0
                source?.mes(MELEE_MESSAGE)
            }
            else -> {}
        }
    }

    companion object {
        const val SLAYER_LEVEL = 87
        const val CRAWL_TICKS = 2

        /** The explosive's launch spotanim height (tsps captures). */
        const val LAUNCH_HEIGHT = 96

        const val NOTHING_HAPPENS = "Nothing happens."
        const val MELEE_MESSAGE = "You can't attack it properly like that."
        const val LEVEL_MESSAGE = "You need a Slayer level of $SLAYER_LEVEL to face the Kraken."

        private val KRAKEN_IDS: Set<Int> by lazy {
            setOf(kraken_npcs.boss.id, kraken_npcs.tentacle.id, kraken_npcs.cave_kraken.id)
        }

        /** Whether [player] may go in: the real Slayer level, boosts do not count. */
        fun canFace(player: Player): Boolean = player.statBase(stats.slayer) >= SLAYER_LEVEL

        /** Mod Ash: a ranged roll of 0 stays 0, anything else is divided by 7, at least 1. */
        fun rangedDamage(rolled: Int): Int = if (rolled <= 0) 0 else maxOf(1, rolled / 7)

        fun peekMessage(inside: Int): String =
            when (inside) {
                0 -> "You peek through the crevice. Nobody from your team is in the pool."
                1 -> "You peek through the crevice. One of your team is in the pool."
                else -> "You peek through the crevice. $inside of your team are in the pool."
            }
    }
}
