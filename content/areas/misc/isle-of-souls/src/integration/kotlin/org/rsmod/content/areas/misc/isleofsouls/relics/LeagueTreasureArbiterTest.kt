package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.other.cluescrolls.ClueScrollScript
import org.rsmod.content.other.cluescrolls.ClueScrolls

class LeagueTreasureArbiterTest {
    class Deps @Inject constructor(val clues: ClueScrolls)

    private fun GameTestScope.choose(chosen: Boolean) {
        val option = if (chosen) LeagueTreasureArbiter.OPTION else 0
        VarPlayerIntMapSetter.set(
            player,
            RelicVarBits.selection[LeagueTreasureArbiter.TIER],
            option,
        )
    }

    @Test
    fun GameTestState.`with the relic clues come more often and caskets roll the most`() =
        runInjectedGameTest(
            Deps::class,
            null,
            LeagueTreasureArbiter::class,
            ClueScrollScript::class,
        ) { deps ->
            choose(chosen = true)
            val mods = deps.clues.modifiers(player)
            assertEquals(1.0 / 15, mods.creatureFloor)
            assertEquals(10.0, mods.vesselMultiplier)
            assertEquals(true, mods.maxRolls)

            repeat(8) { random.next = 0 } // No roll count drawn: seven rolls, then no master box.
            assertEquals(7, deps.clues.rollCasket(player, ClueTier.Master).size)
        }

    @Test
    fun GameTestState.`without the relic nothing changes`() =
        runInjectedGameTest(
            Deps::class,
            null,
            LeagueTreasureArbiter::class,
            ClueScrollScript::class,
        ) { deps ->
            choose(chosen = false)
            val mods = deps.clues.modifiers(player)
            assertEquals(0.0, mods.creatureFloor)
            assertEquals(1.0, mods.vesselMultiplier)
            assertEquals(false, mods.maxRolls)
        }
}
