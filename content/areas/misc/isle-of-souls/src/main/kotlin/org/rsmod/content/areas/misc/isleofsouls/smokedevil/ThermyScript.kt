package org.rsmod.content.areas.misc.isleofsouls.smokedevil

import jakarta.inject.Inject
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The crevices in and out of the Thermonuclear smoke devil's lair, the timer that runs it, and the
 * boss's attack and death. The fight itself is [Thermy].
 *
 * As in the real game the crevice is in the Smoke Devil Dungeon, north-west of its entrance, and
 * "Peek" tells who is inside. On the isle every team has a lair of its own, so Peek counts the
 * team. The real boss can only be hurt on a smoke devil task; on the isle it needs [SLAYER_LEVEL]
 * Slayer (the real level: the wiki says boosts do not count) and no task, as for the echo bosses.
 *
 * A player carrying the Kandarin echo orb is asked at the crevice which to face: the Thermonuclear
 * smoke devil, or its Echo ([EchoThermy]) in a lair of its own. The orb is not used up.
 */
class ThermyScript
@Inject
constructor(
    private val thermy: Thermy,
    private val echo: EchoThermy,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
) : PluginScript() {
    override fun ScriptContext.startup() {
        instances.register(ThermyInstance.type)
        instances.register(EchoThermyInstance.type)

        onOpLoc1(thermy_locs.entrance) { squeezeIn() }
        onOpLoc2(thermy_locs.entrance) { peek() }
        onOpLoc1(thermy_locs.exit) { squeezeOut() }

        // One timer runs both lairs: each director only knows its own.
        onPlayerSoftTimer(thermy_timers.tick) {
            when {
                thermy.tick(player) -> thermy.upkeep(player)
                echo.tick(player) -> echo.upkeep(player)
                else -> player.clearSoftTimer(thermy_timers.tick)
            }
        }
        onPlayerLogout {
            thermy.sweep(except = player)
            echo.sweep(except = player)
        }

        // It attacks when the engine brings it in range of its target; it turns on whoever hits it
        // (it is not aggressive), and then keeps going for the nearest player.
        onAiApPlayer2(thermy_npcs.boss) { thermy.attack(npc, it.target) }
        onAiOpPlayer2(thermy_npcs.boss) { thermy.attack(npc, it.target) }
        onNpcQueue(thermy_npcs.boss, queues.com_retaliate_player) { retaliate() }
        onNpcQueue(thermy_npcs.boss, queues.death) { die(thermy) }

        // The Echo fights by itself (see EchoThermy): it only needs its death, and to stop the
        // style it prays against.
        onNpcQueue(thermy_npcs.echo_boss, queues.com_retaliate_player) {}
        onNpcQueue(thermy_npcs.echo_boss, queues.death) { die(echo) }
        onEvent<NpcHitEvents.ModifyAny> { echo.hitting(npc, hit, source) }
    }

    private suspend fun ProtectedAccess.squeezeIn() {
        if (!canFace(player)) {
            mes(LEVEL_MESSAGE)
            return
        }
        var director: Thermy = thermy
        val hasOrb = EchoThermyObjs.orb in player.inv
        // A teammate already in the Echo's lair opened it for the whole team: no orb needed.
        val teamInEcho = echo.teamInside(player)
        if (hasOrb || teamInEcho) {
            var chooseEcho = false
            val title =
                if (hasOrb) {
                    "The echo orb hums. What will you face?"
                } else {
                    "Your team is facing the Echo. What will you face?"
                }
            startDialogue {
                chooseEcho =
                    choice2(
                        "The Thermonuclear smoke devil.",
                        false,
                        "${EchoThermyLook.NAME}.",
                        true,
                        title = title,
                    )
            }
            if (chooseEcho) {
                director = echo
            }
        }
        anim(thermy_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        when (director.enter(player)) {
            EnterResult.Entered -> {}
            EnterResult.AlreadyInside -> mes("You are already in the lair.")
            EnterResult.NoSpace -> mes("There is no room for another lair right now. Try again.")
            EnterResult.InvalidEntry -> mes("The crevice is too narrow to squeeze through.")
        }
    }

    private suspend fun ProtectedAccess.squeezeOut() {
        anim(thermy_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        if (echo.runOf(player) != null) {
            echo.leave(player)
        } else {
            thermy.leave(player)
        }
    }

    private fun ProtectedAccess.peek() {
        mes(peekMessage(thermy.teammatesInside(player) + echo.teammatesInside(player)))
    }

    /** It turns on the player who attacked it, and fights from then on. */
    private fun StandardNpcAccess.retaliate() {
        thermy.provoked(npc)
    }

    /** It dies where it stands; the drops fall in the middle of its 4x4. */
    private suspend fun StandardNpcAccess.die(director: Thermy) {
        val dropAt = director.bossDied(npc) ?: coords
        npcDeath.deathWithDrops(this, dropAt)
    }

    companion object {
        const val SLAYER_LEVEL = 93
        const val CRAWL_TICKS = 2

        const val LEVEL_MESSAGE =
            "You need a Slayer level of $SLAYER_LEVEL to face the Thermonuclear smoke devil."

        /** Whether [player] may go in: the real Slayer level, boosts do not count. */
        fun canFace(player: Player): Boolean = player.statBase(stats.slayer) >= SLAYER_LEVEL

        fun peekMessage(inside: Int): String =
            when (inside) {
                0 -> "You peek into the smoke. Nobody from your team is in the lair."
                1 -> "You peek into the smoke. One of your team is fighting in the lair."
                else -> "You peek into the smoke. $inside of your team are fighting in the lair."
            }
    }
}
