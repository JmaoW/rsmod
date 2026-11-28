package org.rsmod.api.combat

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.combat.mastery.MasteryStyle
import org.rsmod.api.combat.scripts.MasteryHooksScript
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.stat.PlayerHealModifiers
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.testing.scope.TestCombatMasteries
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.hit.HitType
import org.rsmod.map.CoordGrid

/** The combat mastery passives that [MasteryHooksScript] hooks into the engine. */
class MasteryHooksTest {
    class Deps @Inject constructor(val masteries: CombatMasteryEffects)

    private fun GameTestState.runHooksTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(Deps::class, null, MasteryHooksScript::class) { deps ->
            player.stats[stats.hitpoints] = 99
            body(deps)
        }

    private val here = CoordGrid(0, 50, 50, 0, 0)

    @Test
    fun GameTestState.`a hit from a player is reduced by the fourth passive`() = runHooksTest { _ ->
        val attacker = registerPlayer(coords = here.translateX(1))
        player.placeAt(here)

        assertEquals(20, player.queueHit(attacker, 1, HitType.Melee, 20).damage, "no mastery")
        TestCombatMasteries.set(player, MasteryStyle.Ranged, 4)
        assertEquals(17, player.queueHit(attacker, 1, HitType.Melee, 20).damage, "15% off")
        assertEquals(17, player.queueHit(attacker, 1, HitType.Typeless, 20).damage, "typeless too")
    }

    @Test
    fun GameTestState.`a hit from an npc is not reduced a second time`() = runHooksTest { _ ->
        allocZoneCollision(here)
        val npc = spawnNpc(here, dummy)
        player.placeAt(here.translateX(1))
        TestCombatMasteries.set(player, MasteryStyle.Ranged, 4)

        // Npc damage gets the passive where it is rolled (NpcAttacks), not in the hit modifier.
        assertEquals(20, player.queueHit(npc, 1, HitType.Melee, 20).damage)
    }

    @Test
    fun GameTestState.`redemption's heal goes through the healing passive`() = runHooksTest { _ ->
        assertEquals(10, PlayerHealModifiers.apply(player, 10), "no mastery")
        TestCombatMasteries.set(player, MasteryStyle.Magic, 2)
        assertEquals(12, PlayerHealModifiers.apply(player, 10), "20% more")
    }

    private companion object {
        val dummy =
            npcTypeFactory.create {
                name = "Hooks dummy"
                hitpoints = 500
                defaultMode = NpcMode.None
            }
    }
}
