package org.rsmod.content.areas.misc.isleofsouls

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.colosseum.Colosseum
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumArena
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumLobbyScript
import org.rsmod.content.areas.misc.isleofsouls.colosseum.colosseum_npcs
import org.rsmod.content.areas.misc.isleofsouls.cox.CoxMountain
import org.rsmod.content.areas.misc.isleofsouls.cox.CoxScript
import org.rsmod.content.areas.misc.isleofsouls.cox.cox_npcs
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.thieving.IsleThievingNpcs
import org.rsmod.content.areas.misc.isleofsouls.tob.TobIsle
import org.rsmod.content.areas.misc.isleofsouls.tob.TobLobbyScript
import org.rsmod.content.areas.misc.isleofsouls.tob.VerSinhaza
import org.rsmod.content.areas.misc.isleofsouls.tob.tob_npcs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.map.Direction
import org.rsmod.game.type.npc.NpcType
import org.rsmod.map.CoordGrid

/**
 * The raids' ways in and out: the Mysterious Stranger (Ver Sinhaza), the Mountain Guide (Mount
 * Quidamortem) and Minimus on the isle (the Colosseum's lobby).
 */
class RaidTravelNpcsTest {
    private object TravelModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Colosseum::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps @Inject constructor(val colosseum: Colosseum)

    private fun GameTestState.runTravelTest(body: GameTestScope.() -> Unit) =
        runInjectedGameTest(
            Deps::class,
            TravelModule,
            TobLobbyScript::class,
            CoxScript::class,
            ColosseumLobbyScript::class,
        ) {
            for (tile in TILES) {
                allocZoneCollision(tile)
            }
            body()
        }

    /** [type] at [at], with the player standing just south of it. */
    private fun GameTestScope.spawnBeside(type: NpcType, at: CoordGrid): Npc {
        player.placeAt(at.translateZ(-1))
        return spawnNpc(at, npcTypes[type])
    }

    /** Clicks through the dialogue: "continue" on chat boxes, the next of [choices] on menus. */
    private fun GameTestScope.talkThrough(player: Player, vararg choices: Int) {
        var next = 0
        repeat(DIALOGUE_TICKS) {
            advance(ticks = 1)
            when {
                player.ui.containsModal(interfaces.chatmenu) -> {
                    check(next < choices.size) { "an option menu with no choice left to pick" }
                    player.resumePauseButton(components.chatmenu_pbutton, choices[next++])
                }
                player.ui.containsModal(interfaces.chat_left) ->
                    player.resumePauseButton(components.chat_left_pbutton)
                player.ui.containsModal(interfaces.chat_right) ->
                    player.resumePauseButton(components.chat_right_pbutton)
            }
        }
        assertEquals(choices.size, next, "not every choice was offered")
    }

    @Test
    fun GameTestState.`the Mysterious Stranger takes players to Ver Sinhaza and back`() =
        runTravelTest {
            val isle = spawnBeside(tob_npcs.stranger_talk, TobIsle.STRANGER)
            player.opNpc1(isle)
            talkThrough(player, 1)
            assertEquals(VerSinhaza.ARRIVAL, player.coords)
            assertEquals(VerSinhaza.STRANGER.translateZ(-1), VerSinhaza.ARRIVAL)

            val town = spawnBeside(tob_npcs.stranger, THEATRE_STRANGER)
            player.opNpc1(town)
            talkThrough(player, 1)
            assertEquals(TobIsle.RETURN, player.coords)
        }

    @Test
    fun GameTestState.`saying not now to the stranger stays put`() = runTravelTest {
        val isle = spawnBeside(tob_npcs.stranger_talk, TobIsle.STRANGER)
        val start = player.coords
        player.opNpc1(isle)
        talkThrough(player, 2)
        assertEquals(start, player.coords)
    }

    @Test
    fun GameTestState.`the Mountain Guide takes players to the mountain's camp`() = runTravelTest {
        val isle = spawnBeside(cox_npcs.mountain_guide, CoxMountain.ISLE_GUIDE)
        player.opNpc1(isle)
        talkThrough(player, 1)
        assertEquals(CoxMountain.ARRIVAL, player.coords)
    }

    @Test
    fun GameTestState.`the Mountain Guide's Travel goes straight there`() = runTravelTest {
        val isle = spawnBeside(cox_npcs.mountain_guide, CoxMountain.ISLE_GUIDE)
        player.opNpc3(isle)
        advance(ticks = 3)
        assertEquals(CoxMountain.ARRIVAL, player.coords)
    }

    @Test
    fun GameTestState.`the camp's own guide takes players home`() = runTravelTest {
        val camp = spawnBeside(cox_npcs.mountain_guide_temple, CoxMountain.TEMPLE_GUIDE)
        player.opNpc1(camp)
        talkThrough(player, 1)
        assertEquals(CoxMountain.ISLE_RETURN, player.coords)
    }

    @Test
    fun GameTestState.`Minimus on the isle takes players down to the lobby`() = runTravelTest {
        val isle = spawnBeside(colosseum_npcs.minimus_lobby, ColosseumArena.isleMinimus)
        player.opNpc1(isle)
        talkThrough(player, 1)
        assertEquals(ColosseumArena.lobbyArrival, player.coords)
    }

    @Test
    fun GameTestState.`a standing npc keeps its tile and facing though its type wanders`() =
        runTravelTest {
            val type = npcTypes[IsleThievingNpcs.man]
            check(type.wanderRange > 0) { "the man type should wander" }
            val npc = spawnNpc(TobIsle.STRANGER, type).standFacing(Direction.West)
            repeat(200) { advance(ticks = 1) }
            assertEquals(TobIsle.STRANGER, npc.coords)
            assertEquals(Direction.West, npc.respawnDir)
            assertEquals(0, npc.wanderRange)
        }

    private companion object {
        const val DIALOGUE_TICKS = 25

        /** Ver Sinhaza's own stranger outside the theatre (the cache's multi-npc). */
        val THEATRE_STRANGER = VerSinhaza.STRANGER

        val TILES =
            listOf(
                TobIsle.STRANGER,
                TobIsle.RETURN,
                VerSinhaza.ARRIVAL,
                THEATRE_STRANGER,
                CoxMountain.TEMPLE_GUIDE,
                CoxMountain.ISLE_GUIDE,
                CoxMountain.ISLE_RETURN,
                CoxMountain.ARRIVAL,
                ColosseumArena.isleMinimus,
                ColosseumArena.lobbyArrival,
            )
    }
}
