package org.rsmod.content.other.special.attacks

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import kotlin.reflect.KClass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.commons.styles.RangedAttackStyle
import org.rsmod.api.combat.commons.types.RangedAttackType
import org.rsmod.api.combat.manager.PlayerVenomEvents
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponRegistry
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.api.weapons.attack
import org.rsmod.content.other.special.attacks.ranged.ToxicBlowpipeAmmo
import org.rsmod.content.other.special.attacks.support.DotKind
import org.rsmod.content.other.special.attacks.support.SpecialDots
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.inv.InvObj
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.ParamMapBuilder
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

class ToxicBlowpipeTest {
    private object BlowpipeModule : AbstractModule() {
        override fun configure() {
            install(org.rsmod.api.specials.SpecialAttackModule())
            install(SpecialAttackModule())
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(WorldQueueList::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponRegistry::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponRepository::class.java).`in`(Scopes.SINGLETON)
            bind(WeaponAttackManager::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val ammo: ToxicBlowpipeAmmo,
        val dots: SpecialDots,
        val weapons: WeaponRegistry,
    )

    @Suppress("UNCHECKED_CAST")
    private fun script(name: String) = Class.forName(name).kotlin as KClass<out PluginScript>

    private fun GameTestState.runBlowpipeTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            BlowpipeModule,
            script("org.rsmod.api.weapons.scripts.WeaponScript"),
            WeaponAttackStylesScript::class,
            NpcHitScript::class,
            PlayerHitScript::class,
        ) { deps ->
            body(deps)
        }

    private fun blowpipe(
        dart: ObjType?,
        darts: Int,
        scales: Int,
        type: ObjType = objs.toxic_blowpipe_loaded,
    ): InvObj {
        val vars = BlowpipeDarts.vars(0, dart, darts)
        return InvObj(type, 1, vars.withBits(varobjs.snakeboss_blowpipe_flakes.bits, scales))
    }

    private fun scales(obj: InvObj?): Int =
        obj?.vars?.getBits(varobjs.snakeboss_blowpipe_flakes.bits) ?: 0

    private fun GameTestScope.obj(internal: String): ObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.dummy(venomImmune: Boolean = false): Npc {
        val type =
            npcTypeFactory.create {
                name = "Blowpipe dummy"
                vislevel = 50
                defence = 1
                hitpoints = 10_000
                defaultMode = NpcMode.None
                if (venomImmune) {
                    paramMap =
                        ParamMapBuilder().apply { this[params.venom_immunity] = 1 }.toParamMap()
                }
            }
        val npc = spawnNpc(CoordGrid(0, 50, 50, 10, 10), type)
        player.placeAt(npc.coords.translateX(-3))
        return npc
    }

    private fun GameTestScope.arm(blowpipe: InvObj) {
        for (stat in listOf(stats.ranged, stats.hitpoints, stats.defence)) {
            player.stats[stat] = 99
        }
        player.worn[Wearpos.RightHand.slot] = blowpipe
        player.observerUUID = player.uuid
    }

    private fun GameTestScope.shoot(deps: Deps, target: Npc): Boolean {
        val weapon = checkNotNull(deps.weapons.getRanged(player.worn[Wearpos.RightHand.slot]!!))
        var handled = false
        player.withProtectedAccess {
            val attack =
                CombatAttack.Ranged(
                    player.worn[Wearpos.RightHand.slot]!!,
                    RangedAttackType.Standard,
                    RangedAttackStyle.Accurate,
                )
            handled = weapon.attack(this, target, attack)
        }
        return handled
    }

    // What a shot spends ------------------------------------------------------------------------

    @Test
    fun GameTestState.`a shot spends a dart and a scale`() = runBlowpipeTest { deps ->
        random.next = 50 // the Ava's roll (no device: never saved)
        random.next = 1 // the scale roll: used
        val after = deps.ammo.spend(player, blowpipe(objs.rune_dart, 500, 1_000))
        assertEquals(499, BlowpipeDarts.darts(after))
        assertEquals(999, scales(after))
        assertEquals(objs.toxic_blowpipe_loaded.id, after.id)
    }

    @Test
    fun GameTestState.`one shot in three keeps its scale`() = runBlowpipeTest { deps ->
        random.next = 50
        random.next = 0
        val after = deps.ammo.spend(player, blowpipe(objs.rune_dart, 500, 1_000))
        assertEquals(499, BlowpipeDarts.darts(after))
        assertEquals(1_000, scales(after))
    }

    @Test
    fun GameTestState.`an Ava's assembler saves most darts`() = runBlowpipeTest { deps ->
        player.worn[Wearpos.Back.slot] = InvObj(obj("avas_assembler"))
        val rate = objTypes[obj("avas_assembler")].param(params.ammo_recovery_rate)
        assertEquals(80, rate)
        random.next = 79 // under the rate: saved
        random.next = 1
        val saved = deps.ammo.spend(player, blowpipe(objs.rune_dart, 500, 1_000))
        assertEquals(500, BlowpipeDarts.darts(saved))

        random.next = 80 // the rate itself: not saved
        random.next = 1
        val lost = deps.ammo.spend(player, blowpipe(objs.rune_dart, 500, 1_000))
        assertEquals(499, BlowpipeDarts.darts(lost))
    }

    @Test
    fun GameTestState.`fully spent it turns into the empty form`() = runBlowpipeTest { deps ->
        random.next = 50
        random.next = 1
        assertEquals(
            InvObj(objs.toxic_blowpipe),
            deps.ammo.spend(player, blowpipe(objs.rune_dart, 1, 1)),
        )
        random.next = 50
        random.next = 1
        val blazing = blowpipe(objs.rune_dart, 1, 1, objs.toxic_blowpipe_loaded_ornament)
        assertEquals(InvObj(objs.toxic_blowpipe_ornament), deps.ammo.spend(player, blazing))
        assertMessageSent("Your blowpipe has run out of darts.")
    }

    @Test
    fun GameTestState.`it warns at 100 darts and 1 percent of scales`() = runBlowpipeTest { deps
        ->
        random.next = 50
        random.next = 1
        deps.ammo.spend(player, blowpipe(objs.rune_dart, 101, 1_000))
        assertMessageSent("Your blowpipe has 100 darts left.")

        random.next = 50
        random.next = 1
        deps.ammo.spend(player, blowpipe(objs.rune_dart, 500, ToxicBlowpipeAmmo.LOW_SCALES + 1))
        assertMessageSent("Your blowpipe has 1% of its scales left.")
    }

    @Test
    fun GameTestState.`it will not shoot without darts or scales`() = runBlowpipeTest { deps ->
        assertEquals(
            "Your blowpipe has no darts in it.",
            deps.ammo.cannotShoot(blowpipe(null, 0, 100)),
        )
        assertEquals(
            "Your blowpipe needs to be charged with Zulrah's scales.",
            deps.ammo.cannotShoot(blowpipe(objs.rune_dart, 10, 0)),
        )
        assertNull(deps.ammo.cannotShoot(blowpipe(objs.rune_dart, 10, 10)))
    }

    // Venom -------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`a quarter of hits envenom, all of them with a serpentine helm`() =
        runBlowpipeTest { deps ->
            val npc = dummy()
            random.next = 0
            assertTrue(deps.ammo.rollVenom(player, npc))
            random.next = 1
            assertFalse(deps.ammo.rollVenom(player, npc))

            player.worn[Wearpos.Hat.slot] = InvObj(objs.serpentine_helm_charged)
            random.next = 1
            assertTrue(deps.ammo.rollVenom(player, npc), "the helm, against an npc")
        }

    @Test
    fun GameTestState.`venom hits an npc for 6 then 8 every 30 ticks`() =
        runBlowpipeTest { deps ->
            val npc = dummy()
            assertTrue(deps.dots.venom(npc, player))
            assertTrue(deps.dots.has(npc, DotKind.Venom))
            assertFalse(deps.dots.venom(npc, player), "a second dose is no worse")
            assertEquals(6, deps.dots.nextHit(npc, DotKind.Venom))
            advance(ticks = 32)
            assertEquals(10_000 - 6, npc.hitpoints)
            assertEquals(8, deps.dots.nextHit(npc, DotKind.Venom))
            advance(ticks = 30)
            assertEquals(10_000 - 6 - 8, npc.hitpoints)
        }

    @Test
    fun GameTestState.`venom replaces poison`() = runBlowpipeTest { deps ->
        val npc = dummy()
        assertTrue(deps.dots.poison(npc, player, 4))
        assertTrue(deps.dots.venom(npc, player))
        assertFalse(deps.dots.has(npc, DotKind.Poison))
    }

    @Test
    fun GameTestState.`an npc immune to venom is poisoned instead`() = runBlowpipeTest { deps ->
        val npc = dummy(venomImmune = true)
        assertTrue(deps.dots.venom(npc, player))
        assertFalse(deps.dots.has(npc, DotKind.Venom))
        assertTrue(deps.dots.has(npc, DotKind.Poison))
        assertEquals(6, deps.dots.nextHit(npc, DotKind.Poison))
    }

    @Test
    fun GameTestState.`a player is envenomed through their own venom`() = runBlowpipeTest { deps
        ->
        val asked = mutableListOf<PlayerVenomEvents.Apply>()
        eventBus.subscribeUnbound(PlayerVenomEvents.Apply::class.java) {
            asked += this
            applied = true
        }
        val bob = registerPlayer(player = Player().apply { username = "bob" })
        assertTrue(deps.dots.venom(bob, player))
        assertEquals(1, asked.size)
        assertEquals(bob, asked.single().target)
        assertFalse(deps.dots.has(bob, DotKind.Venom), "the player's own venom does it")
    }

    // The shot ----------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the shot fires a dart and spends it`() = runBlowpipeTest { deps ->
        val npc = dummy()
        arm(blowpipe(objs.dragon_dart, 50, 50))
        assertTrue(shoot(deps, npc))
        val after = player.worn[Wearpos.RightHand.slot]
        assertEquals(49, BlowpipeDarts.darts(after))
        assertTrue(scales(after) in 49..50)
        advance(ticks = 5)
        assertTrue(npc.hitpoints <= 10_000)
    }

    @Test
    fun GameTestState.`the shot stops with no scales`() = runBlowpipeTest { deps ->
        val npc = dummy()
        arm(blowpipe(objs.dragon_dart, 50, 0))
        assertTrue(shoot(deps, npc))
        assertMessageSent("Your blowpipe needs to be charged with Zulrah's scales.")
        assertEquals(50, BlowpipeDarts.darts(player.worn[Wearpos.RightHand.slot]))
    }

    @Test
    fun GameTestState.`both forms, empty and loaded, have the shot`() = runBlowpipeTest { deps ->
        for ((empty, loaded) in ToxicBlowpipeAmmo.FORMS) {
            assertTrue(deps.weapons.getRanged(InvObj(empty)) != null)
            assertTrue(deps.weapons.getRanged(InvObj(loaded)) != null)
        }
    }

    @Test
    fun GameTestState.`it is one tick slower against players`() = runBlowpipeTest { deps ->
        val bob = registerPlayer(player = Player().apply { username = "bob" })
        arm(blowpipe(objs.dragon_dart, 50, 50))
        bob.placeAt(player.coords.translateX(3))
        player.actionDelay = player.currentMapClock + 3
        val weapon = checkNotNull(deps.weapons.getRanged(player.worn[Wearpos.RightHand.slot]!!))
        player.withProtectedAccess {
            val attack =
                CombatAttack.Ranged(
                    player.worn[Wearpos.RightHand.slot]!!,
                    RangedAttackType.Standard,
                    RangedAttackStyle.Accurate,
                )
            weapon.attack(this, bob, attack)
        }
        assertEquals(player.currentMapClock + 4, player.actionDelay)
    }
}
