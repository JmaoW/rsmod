package org.rsmod.content.areas.misc.isleofsouls.relics

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.stats
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.hit.queueHit
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.stat.HitpointsHealBlock
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statAdd
import org.rsmod.api.player.stat.statHeal
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.game.entity.Npc
import org.rsmod.game.hit.HitType
import org.rsmod.map.CoordGrid

class LeagueLastStandTest {
    class Deps @Inject constructor(val lastStand: LeagueLastStand)

    /** The script the server registers must be the one the test reads. */
    private object LastStandModule : AbstractModule() {
        override fun configure() {
            bind(LeagueLastStand::class.java).`in`(Scopes.SINGLETON)
        }
    }

    @AfterEach
    fun clearHealBlock() {
        HitpointsHealBlock.rule = null
    }

    private fun GameTestScope.prepare(chosen: Boolean): Npc {
        player.stats[stats.hitpoints] = 99
        player.stats[stats.attack] = 70
        val option = if (chosen) LeagueLastStand.OPTION else 0
        VarPlayerIntMapSetter.set(player, RelicVarBits.selection[LeagueLastStand.TIER], option)
        return spawnNpc(CoordGrid(0, 0, 50, 50, 0), npcTypeFactory.create())
    }

    private fun GameTestScope.hit(npc: Npc, damage: Int) {
        player.queueHit(npc, delay = 1, HitType.Typeless, damage = damage)
        advance(ticks = 1)
    }

    @Test
    fun GameTestState.`without the relic a lethal hit kills`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = false)
            hit(npc, 150)
            assertEquals(0, player.hitpoints)
        }

    @Test
    fun GameTestState.`a lethal hit leaves 1 hitpoint and boosts combat stats`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            hit(npc, 150)
            assertEquals(1, player.hitpoints)
            assertEquals(255, player.stat(stats.attack))

            advance(ticks = 1)
            assertEquals(255 - 16, player.stat(stats.attack), "drains 16 a tick")
        }

    @Test
    fun GameTestState.`hits during the effect cannot kill and the damage dealt heals at the end`() =
        runGameTest(PlayerHitScript::class, NpcHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            npc.baseHitpointsLvl = 200
            npc.hitpoints = 200
            hit(npc, 150)
            hit(npc, 40)
            assertEquals(1, player.hitpoints)

            npc.queueHit(player, delay = 1, HitType.Typeless, 30, NpcHitModifier {})
            npc.queueHit(player, delay = 1, HitType.Typeless, 25, NpcHitModifier {})
            advance(ticks = 2)
            assertEquals(1, player.hitpoints, "no healing until the effect ends")

            advance(ticks = LeagueLastStand.DURATION_TICKS)
            assertEquals(1 + 55, player.hitpoints, "healed by the 55 dealt")
            assertEquals(70 + 15, player.stat(stats.attack), "drained to 15 above base")
        }

    @Test
    fun GameTestState.`without damage dealt the player is left on 1 hitpoint`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            hit(npc, 150)
            advance(ticks = LeagueLastStand.DURATION_TICKS)
            assertEquals(1, player.hitpoints)
        }

    @Test
    fun GameTestState.`it cannot trigger again until the cooldown ends`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            hit(npc, 150)
            advance(ticks = LeagueLastStand.DURATION_TICKS)
            assertEquals(1, player.hitpoints)

            hit(npc, 150)
            assertEquals(0, player.hitpoints, "still on cooldown")
        }

    @Test
    fun GameTestState.`after the cooldown it triggers again`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            hit(npc, 150)
            advance(ticks = LeagueLastStand.COOLDOWN_TICKS)
            player.stats[stats.hitpoints] = 99

            hit(npc, 150)
            assertEquals(1, player.hitpoints)
        }

    @Test
    fun GameTestState.`nothing heals the player while the effect is up`() =
        runGameTest(PlayerHitScript::class, LeagueLastStand::class) {
            val npc = prepare(chosen = true)
            hit(npc, 150)
            player.statHeal(stats.hitpoints, constant = 20, percent = 0)
            player.statAdd(stats.hitpoints, constant = 20, percent = 0)
            assertEquals(1, player.hitpoints, "food and brews do nothing")

            HitpointsHealBlock.bypass {
                player.statAdd(stats.hitpoints, constant = 20, percent = 0)
            }
            assertEquals(21, player.hitpoints, "the Crystal of Echoes still heals")

            advance(ticks = LeagueLastStand.DURATION_TICKS)
            player.statHeal(stats.hitpoints, constant = 20, percent = 0)
            assertEquals(41, player.hitpoints, "heals work again once it ends")
        }

    @Test
    fun GameTestState.`the red bar fills with the heal built up`() =
        runInjectedGameTest(
            Deps::class,
            LastStandModule,
            PlayerHitScript::class,
            NpcHitScript::class,
            LeagueLastStand::class,
        ) { deps ->
            val npc = prepare(chosen = true)
            npc.baseHitpointsLvl = 200
            npc.hitpoints = 200
            assertNull(deps.lastStand.barFill(player), "no bar before it triggers")
            hit(npc, 150)
            assertEquals(0, deps.lastStand.barFill(player), "empty when it triggers")

            npc.queueHit(player, delay = 1, HitType.Typeless, 33, NpcHitModifier {})
            advance(ticks = 2)
            assertEquals(33 * LeagueLastStand.BAR_SEGMENTS / 99, deps.lastStand.barFill(player))

            npc.queueHit(player, delay = 1, HitType.Typeless, 150, NpcHitModifier {})
            advance(ticks = 2)
            assertEquals(LeagueLastStand.BAR_SEGMENTS, deps.lastStand.barFill(player), "full")

            advance(ticks = LeagueLastStand.DURATION_TICKS)
            assertNull(deps.lastStand.barFill(player), "gone once it ends")
        }
}
