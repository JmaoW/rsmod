package org.rsmod.content.areas.misc.isleofsouls.thieving

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.commons.npc.queueCombatRetaliate
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.registry.npc.NpcRegistry
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.skills.thieving.configs.PickpocketTargets
import org.rsmod.game.entity.npc.NoopNpcInfo
import org.rsmod.game.entity.npc.NpcInfoProtocol
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.varbit.VarBitType

class RangedGuardsTest {
    class Deps @Inject constructor(val registry: NpcRegistry)

    private object CombatModule : AbstractModule() {
        override fun configure() {
            // The accuracy formulas read weapon styles that WeaponAttackStylesScript loads.
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    private fun GameTestState.runGuards(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            CombatModule,
            RangedGuardsScript::class,
            PlayerHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
        ) { deps ->
            body(deps)
        }

    private fun GameTestScope.pray(on: VarBitType?) {
        for (each in
            listOf(
                varbits.protect_from_melee,
                varbits.protect_from_missiles,
                varbits.protect_from_magic,
            )) {
            player.setVarBit(each, if (each == on) 1 else 0)
        }
    }

    /** Lets [type] attack the player for [ticks] ticks, healing them each tick: did it hurt? */
    private fun GameTestScope.hurts(deps: Deps, type: NpcType, ticks: Int = 120): Boolean {
        val at = player.coords.translateX(2)
        allocZoneCollision(at)
        val guard =
            spawnNpc(at, npcTypes[type]).also {
                it.infoProtocol =
                    object : NpcInfoProtocol by NoopNpcInfo {
                        override fun isActive(): Boolean = true
                    }
            }
        player.stats[stats.defence] = 1
        player.stats[stats.hitpoints] = 99
        guard.opPlayer2(player)
        var hurt = false
        repeat(ticks) {
            advance()
            if (player.stats[stats.hitpoints] < 99) hurt = true
            player.stats[stats.hitpoints] = 99
        }
        deps.registry.del(guard)
        return hurt
    }

    @Test
    fun GameTestState.`the bow and crossbow guards shoot and can be pickpocketed`() = runGuards {
        assertEquals(5, RangedGuards.attacks.size)
        for ((type, attack) in RangedGuards.attacks) {
            assertEquals(NpcAttackStyle.Ranged, attack.style)
            assertEquals("guard", PickpocketTargets.forNpc(npcTypes[type])?.key)
        }
    }

    @Test
    fun GameTestState.`a crossbow guard hurts through protect from melee but not missiles`() =
        runGuards { deps ->
            pray(varbits.protect_from_melee)
            assertTrue(hurts(deps, RangedGuardNpcs.crossbow_guard), "melee prayer stopped it")
            pray(varbits.protect_from_missiles)
            assertFalse(hurts(deps, RangedGuardNpcs.crossbow_guard), "missiles prayer let it in")
            pray(null)
        }

    @Test
    fun GameTestState.`a longbow guard hurts through protect from melee but not missiles`() =
        runGuards { deps ->
            pray(varbits.protect_from_melee)
            assertTrue(hurts(deps, RangedGuardNpcs.longbow_guard_1), "melee prayer stopped it")
            pray(varbits.protect_from_missiles)
            assertFalse(hurts(deps, RangedGuardNpcs.longbow_guard_1), "missiles prayer let it in")
            pray(null)
        }

    @Test
    fun GameTestState.`the packed guard types carry their range and weapon swings`() = runGuards {
        for ((type, _) in RangedGuards.attacks) {
            assertEquals(RangedGuards.ATTACK_RANGE, npcTypes[type].attackRange, "range of $type")
        }
        assertEquals(15, MeleeWeaponAnims.swings.size)
        for ((type, anim) in MeleeWeaponAnims.swings) {
            assertEquals(anim.id, npcTypes[type].param(params.attack_anim).id, "swing of $type")
        }
    }

    @Test
    fun GameTestState.`a struck crossbow guard shoots back from where it stands`() =
        runGuards { deps ->
            pray(null)
            val at = player.coords.translateX(5)
            allocZoneCollision(at)
            val guard =
                spawnNpc(at, npcTypes[RangedGuardNpcs.crossbow_guard]).also {
                    it.infoProtocol =
                        object : NpcInfoProtocol by NoopNpcInfo {
                            override fun isActive(): Boolean = true
                        }
                }
            player.stats[stats.defence] = 1
            advance(ticks = 12)
            guard.queueCombatRetaliate(player)
            var hurt = false
            var closest = Int.MAX_VALUE
            repeat(60) {
                player.stats[stats.hitpoints] = 99
                advance()
                if (player.stats[stats.hitpoints] < 99) hurt = true
                closest = minOf(closest, guard.distanceTo(player))
            }
            assertEquals(NpcMode.ApPlayer2, guard.mode)
            assertTrue(hurt, "the guard never hit")
            assertTrue(closest >= 4, "the guard walked up to ${closest} tiles")
            deps.registry.del(guard)
        }
}
