package org.rsmod.content.areas.misc.isleofsouls.corp

import jakarta.inject.Inject
import java.util.Collections
import java.util.WeakHashMap
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.queues
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.isInCombat
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.ui.ifCloseOverlay
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The way into the Corporeal Beast's lair and round it, the timer that runs a lair, the room's
 * damage overlay, and the Beast's and its core's attacks and deaths. The fight itself is
 * [CorporealBeast].
 *
 * The real lair is reached by a cave in the Wilderness. The isle has a copy of that cave in the
 * Revenant Caves ([CorpCave]); every team has a lair of its own. As in the real game the cave
 * cannot be entered while in combat, and inside, the passage leads from the lobby to the Beast's
 * room ("Go-through" crosses it a tick later; "Peek" counts the players in the room, here the
 * team's). In the room the Corp overlay (interface 13) shows the damage the player has dealt.
 *
 * Not built: the ironman room and its rules, the private clan arena, and pets being turned away at
 * the passage.
 */
class CorpScript
@Inject
constructor(
    private val corp: CorporealBeast,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val players: PlayerList,
    private val eventBus: EventBus,
) : PluginScript() {
    /** Who has the room's overlay open. */
    private val overlays: MutableSet<Player> = Collections.newSetFromMap(WeakHashMap())

    override fun ScriptContext.startup() {
        instances.register(CorpInstance.type)

        onGameStartup { placeCave() }

        onOpLoc1(corp_locs.cave) { enterCave() }
        onOpLoc1(corp_locs.cave_exit) { exitCave() }
        onOpLoc1(corp_locs.passage) { goThrough(it.loc) }
        onOpLoc2(corp_locs.passage) { peek() }

        onPlayerSoftTimer(corp_timers.tick) {
            if (!corp.tick(player)) {
                player.clearSoftTimer(corp_timers.tick)
            }
            syncOverlay(player)
        }
        onPlayerLogout {
            overlays -= player
            corp.sweep(except = player)
        }

        // It casts from where it stands, at whoever the run has set it on.
        onAiApPlayer2(corp_npcs.beast) { corp.attack(npc, it.target) }
        onAiOpPlayer2(corp_npcs.beast) { corp.attack(npc, it.target) }
        // The run keeps it on a target; the core never fights back.
        onNpcQueue(corp_npcs.beast, queues.com_retaliate_player) {}
        onNpcQueue(corp_npcs.dark_core, queues.com_retaliate_player) {}
        onNpcQueue(corp_npcs.beast, queues.death) { beastDeath() }
        onNpcQueue(corp_npcs.dark_core, queues.death) { coreDeath() }

        onEvent<NpcHitEvents.Landing> {
            if (npc.type.id == corp_npcs.beast.id) {
                val source = if (hit.isFromPlayer) hit.resolvePlayerSource(players) else null
                corp.beastHit(npc, source, damage)
            }
        }
    }

    /** Puts the cave on its spot in the Revenant Caves. */
    fun placeCave() {
        locRepo.add(
            CorpCave.sw,
            locTypes[corp_locs.cave],
            duration = Int.MAX_VALUE,
            angle = CorpCave.angle,
            shape = LocShape.CentrepieceStraight,
        )
    }

    private suspend fun ProtectedAccess.enterCave() {
        if (player.isInCombat()) {
            mes("You cannot enter the cave while in combat.")
            return
        }
        anim(corp_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        when (corp.enter(player)) {
            EnterResult.Entered -> {}
            EnterResult.AlreadyInside -> mes("You are already in the Corporeal Beast's lair.")
            EnterResult.NoSpace -> mes("There is no room for another lair right now. Try again.")
            EnterResult.InvalidEntry -> mes("The cave is blocked.")
        }
    }

    private suspend fun ProtectedAccess.exitCave() {
        anim(corp_seqs.crawl)
        delay(CRAWL_TICKS)
        resetAnim()
        corp.leave(player)
    }

    /** West of the passage you come out on its east side, and the other way round (capture). */
    private suspend fun ProtectedAccess.goThrough(passage: BoundLocInfo) {
        val here = player.coords
        val passageX = passage.coords.x
        val x = if (here.x < passageX) passageX + CorpArena.PASSAGE_WIDTH else passageX - 1
        delay(1)
        telejump(CoordGrid(x, here.z, here.level))
    }

    private fun ProtectedAccess.peek() {
        mes(peekMessage(corp.teammatesInRoom(player)))
    }

    /** Opens the overlay in the Beast's room and closes it everywhere else. */
    private fun syncOverlay(player: Player) {
        val wanted = corp.inRoom(player)
        val open = player in overlays
        if (wanted == open) {
            return
        }
        if (wanted) {
            overlays += player
            CorporealBeast.showDamage(player, corp.damageOf(player))
            player.ifOpenOverlay(
                corp_interfaces.overlay,
                components.toplevel_target_overlay_hud,
                eventBus,
            )
        } else {
            overlays -= player
            CorporealBeast.showDamage(player, 0)
            player.ifCloseOverlay(corp_interfaces.overlay, eventBus)
        }
    }

    /** It dies where it stands; the drops fall at the middle of its 5x5. */
    private suspend fun StandardNpcAccess.beastDeath() {
        val dropAt = corp.bossDied(npc) ?: coords
        npcDeath.deathWithDrops(this, dropAt)
    }

    private suspend fun StandardNpcAccess.coreDeath() {
        corp.coreDied(npc)
        npcDeath.deathNoDrops(this)
    }

    companion object {
        const val CRAWL_TICKS = 2

        /**
         * "Peek" (rsprox capture: "...see no adventurers inside the cave."; one and more follow the
         * Kalphite Queen's and Sarachnis's captured lines). Here it counts the team.
         */
        fun peekMessage(inside: Int): String =
            when (inside) {
                0 -> "You look inside the passage and see no adventurers inside the cave."
                1 -> "You look inside the passage and see one adventurer inside the cave."
                else -> "You look inside the passage and see $inside adventurers inside the cave."
            }
    }
}
