package org.rsmod.content.areas.misc.isleofsouls.masteries

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import net.rsprot.protocol.game.outgoing.zone.payload.MapProjAnimV2
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.commons.CombatStance
import org.rsmod.api.combat.manager.CombatChargeManager
import org.rsmod.api.combat.mastery.MasteryStyle
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.random.GameRandom
import org.rsmod.api.registry.zone.ZoneUpdateMap
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.testing.scope.TestCombatMasteries
import org.rsmod.api.weapons.MeleeWeapon
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponRegistry
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.content.areas.misc.isleofsouls.hespori.NaturesReprisal
import org.rsmod.content.areas.misc.isleofsouls.hespori.NaturesReprisalWeapons
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_objs
import org.rsmod.content.areas.misc.isleofsouls.tob.TobItemObjs
import org.rsmod.content.areas.misc.isleofsouls.tob.TobWeapons
import org.rsmod.game.entity.Npc
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey
import org.rsmod.utils.bits.withBits

/**
 * Weapons with their own melee attack keep the combat mastery's melee echoes. With every random
 * roll at 0 each echo chance succeeds, so a mastery-six chain always runs to its cap of eight
 * echoes and each sends one ghost: eight ghosts mean echoes were rolled once for the whole swing.
 */
class MasteryEchoWeaponsTest {
    class Deps
    @Inject
    constructor(
        val manager: WeaponAttackManager,
        val charges: CombatChargeManager,
        val random: GameRandom,
        val repository: WeaponRepository,
        val registry: WeaponRegistry,
        val zoneUpdates: ZoneUpdateMap,
    )

    private object WeaponsModule : AbstractModule() {
        override fun configure() {
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponRegistry::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponRepository::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponAttackManager::class.java).`in`(Scopes.SINGLETON)
        }
    }

    private fun GameTestState.runEchoTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            WeaponsModule,
            WeaponAttackStylesScript::class,
            NpcHitScript::class,
        ) { deps ->
            with(TobWeapons(deps.charges, deps.random)) { deps.repository.register(deps.manager) }
            with(NaturesReprisalWeapons()) { deps.repository.register(deps.manager) }
            player.stats[stats.attack] = 99
            player.stats[stats.strength] = 99
            body(deps)
        }

    private val here = CoordGrid(0, 50, 50, 0, 0)

    private val swing = CombatAttack.Melee(null, null, null, CombatStance.Stance1)

    /** A monster of at least [size] tiles a side with plenty of hitpoints, next to the player. */
    private fun GameTestScope.target(size: Int): Npc {
        allocZoneCollision(here)
        val type = npcTypes.values.first { it.size >= size && it.hitpoints in 300..5_000 }
        val npc = spawnNpc(here, type)
        // East of it: still in the same zone as the npc's south-west tile, where the ghosts show.
        val stand = here.translateX(type.size)
        allocZoneCollision(stand)
        player.placeAt(stand)
        return npc
    }

    private fun Deps.ghosts(npc: Npc): Int =
        zoneUpdates[ZoneKey.from(npc.coords)]
            ?.toList()
            .orEmpty()
            .filterIsInstance<MapProjAnimV2>()
            .count { it.id in ECHO_GHOSTS }

    private fun GameTestScope.swingWith(deps: Deps, weapon: InvObj, npc: Npc) {
        player.worn[Wearpos.RightHand.slot] = weapon
        val handler: MeleeWeapon = checkNotNull(deps.registry.getMelee(weapon))
        repeat(ROLLS) { random.next = 0 }
        player.withProtectedAccess { with(handler) { attack(npc, swing) } }
    }

    @Test
    fun GameTestState.`the scythe rolls echoes once a swing, not once a hit`() =
        runEchoTest { deps ->
            val npc = target(size = 3)
            TestCombatMasteries.set(player, MasteryStyle.Melee, 6)
            val scythe =
                InvObj(TobItemObjs.scythe, vars = 0.withBits(varobjs.tob_charges.bits, 100))
            val before = deps.ghosts(npc)

            swingWith(deps, scythe, npc)

            assertEquals(MAX_ECHOES, deps.ghosts(npc) - before)
        }

    @Test
    fun GameTestState.`the scythe has no echoes without the mastery`() = runEchoTest { deps ->
        val npc = target(size = 3)
        val scythe = InvObj(TobItemObjs.scythe, vars = 0.withBits(varobjs.tob_charges.bits, 100))
        val before = deps.ghosts(npc)

        swingWith(deps, scythe, npc)

        assertEquals(0, deps.ghosts(npc) - before)
    }

    @Test
    fun GameTestState.`Nature's reprisal's melee swing echoes`() = runEchoTest { deps ->
        val npc = target(size = 1)
        TestCombatMasteries.set(player, MasteryStyle.Melee, 6)
        val reprisal = NaturesReprisal.withCharges(InvObj(hespori_objs.reprisal_uncharged, 1), 10)
        val before = deps.ghosts(npc)

        swingWith(deps, reprisal, npc)

        assertEquals(MAX_ECHOES, deps.ghosts(npc) - before)
    }

    private companion object {
        const val MAX_ECHOES = 8

        /** Enough zero rolls for the swing, its hits and a full chain of echoes. */
        const val ROLLS = 120

        /** The three `vfx_league_5_melee_mastery` spotanims an echo ghost flies as. */
        val ECHO_GHOSTS = 3185..3187
    }
}
