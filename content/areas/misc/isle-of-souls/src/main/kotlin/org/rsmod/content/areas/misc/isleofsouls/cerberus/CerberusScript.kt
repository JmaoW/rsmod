package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.npc.combatDefaultRetaliateAp
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.configs.lobby_seqs
import org.rsmod.content.areas.misc.isleofsouls.configs.lobby_spotanims
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.game.entity.Npc
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The way to Cerberus and back, the timer that runs her lair, her attacks, death and the flames,
 * and the Key Master. The fight itself is [Cerberus]; how she attacks is [CerberusAttacks].
 *
 * As in the real game: the cave in the Taverley Dungeon's hellhound area leads to the Key Master's
 * room, and each of its three iron winches opens a gate into a lair. On the isle every team has a
 * lair of its own, and all three winches lead to it. Turning a winch needs 91 Slayer (boosts count)
 * but no Slayer task, as in Raging Echoes; the Key Master's room asks nothing. The portcullis at
 * the end of the lair's passage leads back to the Key Master, and the wall of flames across the
 * passage, up while Cerberus is awake, burns for [FLAMES_DAMAGE] each way through.
 *
 * A player carrying the Asgarnia echo orb is asked at the winch which Cerberus to face: Cerberus,
 * or Cerberus (Echo) ([EchoCerberus]) in a lair of her own. The orb is not used up.
 */
class CerberusScript
@Inject
constructor(
    private val cerberus: Cerberus,
    private val echo: EchoCerberus,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val interactions: AiPlayerInteractions,
) : PluginScript() {
    override fun ScriptContext.startup() {
        instances.register(CerberusInstance.type)
        instances.register(EchoCerberusInstance.type)

        onGameStartup { spawnKeyMaster() }

        for (cave in
            listOf(
                cerberus_locs.taverley_cave_a,
                cerberus_locs.taverley_cave_b,
                cerberus_locs.taverley_cave_c,
            )) {
            onOpLoc1(cave) { crawl(CerberusRoom.arrival, CRAWL_IN) }
        }
        for (cave in
            listOf(
                cerberus_locs.lair_cave_1,
                cerberus_locs.lair_cave_2,
                cerberus_locs.lair_cave_3,
            )) {
            onOpLoc1(cave) { crawl(CerberusRoom.taverleyFront, CRAWL_OUT) }
        }
        onOpLoc1(cerberus_locs.winch) { turnWinch() }
        onOpLoc2(cerberus_locs.winch) { peek() }
        onOpLoc1(cerberus_locs.portcullis) { leave() }
        onOpLoc1(cerberus_locs.flames) { passFlames(it.loc) }
        onOpLoc2(cerberus_locs.flames) { passFlames(it.loc) }

        onOpNpc1(cerberus_npcs.key_master) { talkToKeyMaster(it.npc) }
        onOpNpc3(cerberus_npcs.key_master) { listen() }
        onOpHeld1(cerberus_objs.key_master_teleport) { readTeleport() }

        // One timer runs both lairs: each director only knows its own.
        onPlayerSoftTimer(cerberus_timers.tick) {
            if (!cerberus.tick(player) && !echo.tick(player)) {
                player.clearSoftTimer(cerberus_timers.tick)
            }
        }
        onPlayerLogout {
            cerberus.sweep(except = player)
            echo.sweep(except = player)
        }

        // She attacks when the engine brings her in range of her target; the run decides with
        // what. She fights back from where she stands rather than walking up to bite.
        onAiApPlayer2(cerberus_npcs.boss) { cerberus.attack(npc, it.target) }
        onAiOpPlayer2(cerberus_npcs.boss) { cerberus.attack(npc, it.target) }
        onNpcQueue(cerberus_npcs.boss, queues.com_retaliate_player) {
            npc.combatDefaultRetaliateAp(interactions)
        }
        onNpcQueue(cerberus_npcs.boss, queues.death) { die(cerberus) }

        onAiApPlayer2(cerberus_npcs.echo_boss) { echo.attack(npc, it.target) }
        onAiOpPlayer2(cerberus_npcs.echo_boss) { echo.attack(npc, it.target) }
        onNpcQueue(cerberus_npcs.echo_boss, queues.com_retaliate_player) {
            npc.combatDefaultRetaliateAp(interactions)
        }
        onNpcQueue(cerberus_npcs.echo_boss, queues.death) { die(echo) }
        for (soul in
            listOf(cerberus_npcs.soul_melee, cerberus_npcs.soul_ranged, cerberus_npcs.soul_magic)) {
            onNpcQueue(soul, queues.com_retaliate_player) {}
        }
    }

    /** The Key Master stands at the crossing of his room (he is not in the map's spawn list). */
    fun spawnKeyMaster() {
        npcRepo.add(Npc(npcTypes[cerberus_npcs.key_master], CerberusRoom.keyMaster), Int.MAX_VALUE)
    }

    private suspend fun ProtectedAccess.crawl(dest: CoordGrid, message: String) {
        anim(cerberus_seqs.crawl)
        delay(CRAWL_TICKS)
        telejump(dest)
        resetAnim()
        mes(message)
    }

    private suspend fun ProtectedAccess.turnWinch() {
        if (player.stat(stats.slayer) < SLAYER_LEVEL) {
            mes("You need a Slayer level of $SLAYER_LEVEL to face Cerberus.")
            return
        }
        var director: Cerberus = cerberus
        val hasOrb = cerberus_objs.echo_orb in player.inv
        // A teammate already in the Echo's lair opened it for the whole team: no orb needed.
        val teamInEcho = echo.teamInside(player)
        if (hasOrb || teamInEcho) {
            var chooseEcho = false
            val title =
                if (hasOrb) {
                    "The echo orb hums. Which Cerberus will you face?"
                } else {
                    "Your team is facing the Echo. Which Cerberus will you face?"
                }
            startDialogue {
                chooseEcho = choice2("Cerberus.", false, "Cerberus (Echo).", true, title = title)
            }
            if (chooseEcho) {
                director = echo
            }
        }
        anim(cerberus_seqs.winch)
        delay(WINCH_TICKS)
        when (director.enter(player)) {
            EnterResult.Entered -> {}
            EnterResult.AlreadyInside -> mes("You are already in the lair.")
            EnterResult.NoSpace -> mes("There is no room for another lair right now. Try again.")
            EnterResult.InvalidEntry -> mes("The winch will not turn.")
        }
    }

    private fun ProtectedAccess.peek() {
        mes(peekMessage(teammatesInside()))
    }

    private fun ProtectedAccess.listen() {
        mes(listenMessage(teammatesInside()))
    }

    /** How many of the player's team are in either of their lairs. */
    private fun ProtectedAccess.teammatesInside(): Int =
        cerberus.teammatesInside(player) + echo.teammatesInside(player)

    private suspend fun ProtectedAccess.leave() {
        delay(1)
        if (echo.runOf(player) != null) {
            echo.leave(player)
        } else {
            cerberus.leave(player)
        }
    }

    /** Through the flames, into the chamber or back out of it, for a few hitpoints. */
    private suspend fun ProtectedAccess.passFlames(flame: BoundLocInfo) {
        val dest = cerberus.acrossFlames(player, flame.coords)
        delay(1)
        telejump(dest)
        player.queueHit(delay = 1, type = HitType.Typeless, damage = FLAMES_DAMAGE)
    }

    /** She dies where she stands; the drops fall at the middle of her 5x5. */
    private suspend fun StandardNpcAccess.die(director: Cerberus) {
        val dropAt = director.bossDied(npc) ?: coords
        npcDeath.deathWithDrops(this, dropAt)
    }

    /**
     * "Teleport" (the scroll's first option): straight to the Key Master, as the standard teleport.
     */
    private suspend fun ProtectedAccess.readTeleport() {
        if (instances.instanceOf(player) != null) {
            mes("You can't use that in here.")
            return
        }
        invDel(inv, cerberus_objs.key_master_teleport, 1)
        mes("You teleport to the Key Master.")
        anim(lobby_seqs.cast_teleport)
        spotanim(lobby_spotanims.teleport_casting, height = TELEPORT_SPOT_HEIGHT)
        beginTeleport(TELEPORT_TICKS)
        delay(TELEPORT_TICKS)
        telejump(CerberusRoom.keyMasterFront)
        anim(lobby_seqs.cast_teleport_reverse)
        resetSpotanim()
    }

    /**
     * The Key Master's talk, after the wiki's transcript, shortened and in our own words: he warns
     * the player off, tells his story, and lets them pass. The isle needs no Slayer task.
     */
    private suspend fun ProtectedAccess.talkToKeyMaster(npc: Npc) {
        startDialogue(npc) {
            chatNpc(angry, "Who goes there? A human has no business in this place. Leave!")
            chatPlayer(quiz, "Who, or what, are you?")
            chatNpc(sad, "Once a man. Now cursed to guard these gates, and the beast behind them.")
            while (true) {
                val choice =
                    choice3(
                        "What happened to you?",
                        1,
                        "What is behind the gates?",
                        2,
                        "Goodbye.",
                        3,
                    )
                when (choice) {
                    1 -> {
                        chatNpc(
                            sad,
                            "I made potions in Kourend, the finest in the land. One brew went " +
                                "wrong, and I woke half dead with the Arceuus Elders over me.",
                        )
                        chatNpc(
                            sad,
                            "They saved my life, at a price: these horns, my blindness, and this " +
                                "post. I am to keep the monster from escaping.",
                        )
                    }
                    2 -> {
                        chatNpc(
                            neutral,
                            "Cerberus, guardian of the river of souls. The winches raise the " +
                                "gates, and only a skilled slayer should turn one.",
                        )
                        if (player.stat(stats.slayer) >= SLAYER_LEVEL) {
                            chatPlayer(neutral, "I have slain plenty of beasts like her.")
                            chatNpc(
                                angry,
                                "Then you may pass, and may your soul not be lost to the- " +
                                    "THE VOICES! AAAHHHHH!",
                            )
                        } else {
                            chatNpc(
                                angry,
                                "You need a Slayer level of $SLAYER_LEVEL. THE VOICES! " +
                                    "AAAHHHHH! Leave this place, human!",
                            )
                        }
                    }
                    else -> {
                        chatPlayer(neutral, "Goodbye.")
                        return@startDialogue
                    }
                }
            }
        }
    }

    companion object {
        const val SLAYER_LEVEL = 91
        const val FLAMES_DAMAGE = 5
        const val CRAWL_TICKS = 2
        const val WINCH_TICKS = 2
        const val TELEPORT_TICKS = 3
        const val TELEPORT_SPOT_HEIGHT = 92

        const val CRAWL_IN = "You crawl through the tunnel into a dark chamber."
        const val CRAWL_OUT = "You crawl back into the Taverley Dungeon."

        fun peekMessage(inside: Int): String =
            when (inside) {
                0 -> "You peek through the gate. Nobody from your team is in the lair."
                1 -> "You peek through the gate. One of your team is fighting in the lair."
                else -> "You peek through the gate. $inside of your team are fighting in the lair."
            }

        fun listenMessage(inside: Int): String =
            when (inside) {
                0 -> "The Key Master listens. 'The voices say none of yours are with the beast.'"
                1 -> "The Key Master listens. 'The voices say one of yours is with the beast.'"
                else ->
                    "The Key Master listens. 'The voices say $inside of yours are with the beast.'"
            }
    }
}
