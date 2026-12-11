package org.rsmod.content.other.special.attacks

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import kotlin.reflect.KClass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.commons.styles.MagicAttackStyle
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.player.events.interact.HeldObjEvents
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponRegistry
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.api.weapons.attack
import org.rsmod.content.other.special.attacks.configs.trident_objs
import org.rsmod.content.other.special.attacks.magic.TridentCharging
import org.rsmod.content.other.special.attacks.magic.TridentForm
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.inv.InvObj
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

class TridentTest {
    private object TridentModule : AbstractModule() {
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

    class Deps @Inject constructor(val weapons: WeaponRegistry)

    @Suppress("UNCHECKED_CAST")
    private fun script(name: String) = Class.forName(name).kotlin as KClass<out PluginScript>

    private fun GameTestState.runTridentTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            TridentModule,
            script("org.rsmod.api.weapons.scripts.WeaponScript"),
            TridentCharging::class,
            WeaponAttackStylesScript::class,
            NpcHitScript::class,
            PlayerHitScript::class,
        ) { deps ->
            for (stat in listOf(stats.magic, stats.hitpoints, stats.defence)) {
                player.stats[stat] = 99
            }
            player.observerUUID = player.uuid
            body(deps)
        }

    private fun charged(type: ObjType, charges: Int): InvObj =
        InvObj(type, 1, 0.withBits(varobjs.trident_charges.bits, charges))

    private fun chargesOf(obj: InvObj?): Int =
        obj?.vars?.getBits(varobjs.trident_charges.bits) ?: -1

    private fun GameTestScope.dummy(): Npc {
        val type =
            npcTypeFactory.create {
                name = "Trident dummy"
                vislevel = 50
                defence = 1
                hitpoints = 10_000
                defaultMode = NpcMode.None
            }
        val npc = spawnNpc(CoordGrid(0, 50, 50, 10, 10), type)
        player.placeAt(npc.coords.translateX(-4))
        return npc
    }

    /** Casts the trident in hand at [target] once, as the combat script would. */
    private fun GameTestScope.cast(deps: Deps, target: Npc) {
        val obj = checkNotNull(player.worn[Wearpos.RightHand.slot])
        val weapon = checkNotNull(deps.weapons.getMagic(obj)) { "no magic weapon for $obj" }
        player.withProtectedAccess {
            weapon.attack(this, target, CombatAttack.Staff(obj, MagicAttackStyle.Accurate))
        }
    }

    private fun GameTestScope.useOn(first: ObjType, firstSlot: Int, second: ObjType, slot: Int) {
        val event = HeldUEvents.Type(objTypes[first], firstSlot, objTypes[second], slot)
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    private fun GameTestScope.op(slot: Int, op: Int) {
        val obj = checkNotNull(player.inv[slot])
        val type = objTypes[obj]
        val event =
            when (op) {
                3 -> HeldObjEvents.Op3(slot, obj, type, player.inv)
                4 -> HeldObjEvents.Op4(slot, obj, type, player.inv)
                else -> error("op $op")
            }
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    /** Advances a tick at a time until [player] is sent [text] (messages last one tick). */
    private fun GameTestScope.untilMessage(
        text: String,
        player: Player = this.player,
        timeout: Int = 10,
    ) {
        repeat(timeout) {
            // A handler that runs at once sends it before the next tick clears the messages.
            if (runCatching { assertMessageSent(text, player) }.isSuccess) {
                return
            }
            advance()
        }
        assertMessageSent(text, player)
    }

    // The spell ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the spells' max hits follow the wiki's formulas`() = runTridentTest {
        val (seas, seasE, swamp, swampE) = TridentForm.all
        assertEquals(28, seas.baseMaxHit(99))
        assertEquals(28, seasE.baseMaxHit(99))
        assertEquals(31, swamp.baseMaxHit(99))
        assertEquals(31, swampE.baseMaxHit(99))
        assertEquals(20, seas.baseMaxHit(75))
        assertEquals(24, swamp.baseMaxHit(78))
        assertEquals(2_500, seas.maxCharges)
        assertEquals(20_000, seasE.maxCharges)
    }

    @Test
    fun GameTestState.`a cast spends a charge and hits no higher than the max`() =
        runTridentTest { deps ->
            val npc = dummy()
            player.worn[Wearpos.RightHand.slot] = charged(trident_objs.seas, 1_000)
            repeat(20) {
                player.worn[Wearpos.RightHand.slot] =
                    charged(trident_objs.seas, chargesOf(player.worn[Wearpos.RightHand.slot]))
                cast(deps, npc)
                advance(ticks = 1)
            }
            advance(ticks = 6)
            assertEquals(980, chargesOf(player.worn[Wearpos.RightHand.slot]))
            val dealt = 10_000 - npc.hitpoints
            assertTrue(dealt in 1..(20 * 28)) { "dealt $dealt in 20 casts" }
        }

    @Test
    fun GameTestState.`the last charge turns it into the uncharged trident`() =
        runTridentTest { deps ->
            val npc = dummy()
            player.worn[Wearpos.RightHand.slot] = charged(trident_objs.seas, 1)
            cast(deps, npc)
            assertEquals(trident_objs.seas_uncharged.id, player.worn[Wearpos.RightHand.slot]?.id)
            assertMessageSent("Your Trident of the seas has run out of charges.")
        }

    @Test
    fun GameTestState.`an uncharged trident will not cast`() = runTridentTest { deps ->
        val npc = dummy()
        player.worn[Wearpos.RightHand.slot] = InvObj(trident_objs.seas_uncharged)
        cast(deps, npc)
        untilMessage(
            "Your trident has no charges. It needs to be charged with death runes, chaos " +
                "runes, fire runes and coins."
        )
        advance(ticks = 6)
        assertEquals(10_000, npc.hitpoints)
    }

    @Test
    fun GameTestState.`the Kraken's full trident opens into one holding 2,499 after a cast`() =
        runTridentTest { deps ->
            val npc = dummy()
            player.worn[Wearpos.RightHand.slot] = InvObj(trident_objs.seas_full)
            cast(deps, npc)
            val worn = player.worn[Wearpos.RightHand.slot]
            assertEquals(trident_objs.seas.id, worn?.id)
            assertEquals(2_499, chargesOf(worn))
        }

    @Test
    fun GameTestState.`a swamp trident spends a charge too`() = runTridentTest { deps ->
        val npc = dummy()
        player.worn[Wearpos.RightHand.slot] = charged(trident_objs.swamp, 50)
        cast(deps, npc)
        assertEquals(49, chargesOf(player.worn[Wearpos.RightHand.slot]))
    }

    // Charging and uncharging -------------------------------------------------------------------

    @Test
    fun GameTestState.`runes and coins charge an uncharged trident`() = runTridentTest {
        player.inv[0] = InvObj(trident_objs.seas_uncharged)
        player.inv[1] = InvObj(trident_objs.death_rune, 100)
        player.inv[2] = InvObj(trident_objs.chaos_rune, 100)
        player.inv[3] = InvObj(trident_objs.fire_rune, 500)
        player.inv[4] = InvObj(trident_objs.coins, 1_000)
        useOn(trident_objs.seas_uncharged, 0, trident_objs.death_rune, 1)
        advance(ticks = 1)
        player.resumeCountDialog(40)
        untilMessage("You add 40 charges to your Trident of the seas. It now has 40.")
        assertEquals(trident_objs.seas.id, player.inv[0]?.id)
        assertEquals(40, chargesOf(player.inv[0]))
        assertEquals(60, player.inv.count(trident_objs.death_rune))
        assertEquals(60, player.inv.count(trident_objs.chaos_rune))
        assertEquals(300, player.inv.count(trident_objs.fire_rune))
        assertEquals(600, player.inv.count(trident_objs.coins))

        op(0, 3)
        untilMessage("Your Trident of the seas has 40 charges.")
    }

    @Test
    fun GameTestState.`the count is capped by what the player carries`() = runTridentTest {
        player.inv[0] = InvObj(trident_objs.swamp_uncharged)
        player.inv[1] = InvObj(trident_objs.death_rune, 100)
        player.inv[2] = InvObj(trident_objs.chaos_rune, 100)
        player.inv[3] = InvObj(trident_objs.fire_rune, 500)
        player.inv[4] = InvObj(trident_objs.zulrahs_scales, 30)
        useOn(trident_objs.swamp_uncharged, 0, trident_objs.zulrahs_scales, 4)
        advance(ticks = 1)
        player.resumeCountDialog(1_000)
        advance(ticks = 2)
        assertEquals(trident_objs.swamp.id, player.inv[0]?.id)
        assertEquals(30, chargesOf(player.inv[0]))
        assertEquals(0, player.inv.count(trident_objs.zulrahs_scales))
        assertEquals(70, player.inv.count(trident_objs.death_rune))
    }

    @Test
    fun GameTestState.`charging needs the Magic level`() = runTridentTest {
        player.setBaseLevel(stats.magic, 74)
        player.inv[0] = InvObj(trident_objs.seas_uncharged)
        player.inv[1] = InvObj(trident_objs.death_rune, 100)
        useOn(trident_objs.seas_uncharged, 0, trident_objs.death_rune, 1)
        untilMessage("You need a Magic level of 75 to charge the Trident of the seas.")
        assertEquals(trident_objs.seas_uncharged.id, player.inv[0]?.id)
    }

    @Test
    fun GameTestState.`uncharging gives the runes back but not the coins`() = runTridentTest {
        player.inv[0] = charged(trident_objs.seas, 50)
        op(0, 4)
        advance(ticks = 1)
        player.resumePauseButton(components.chatmenu_pbutton, 1)
        advance(ticks = 2)
        assertEquals(trident_objs.seas_uncharged.id, player.inv[0]?.id)
        assertEquals(50, player.inv.count(trident_objs.death_rune))
        assertEquals(50, player.inv.count(trident_objs.chaos_rune))
        assertEquals(250, player.inv.count(trident_objs.fire_rune))
        assertEquals(0, player.inv.count(trident_objs.coins))
    }

    @Test
    fun GameTestState.`uncharging the full trident returns 2,500 charges of runes`() =
        runTridentTest {
            player.inv[0] = InvObj(trident_objs.seas_full)
            op(0, 4)
            advance(ticks = 1)
            player.resumePauseButton(components.chatmenu_pbutton, 1)
            advance(ticks = 2)
            assertEquals(trident_objs.seas_uncharged.id, player.inv[0]?.id)
            assertEquals(2_500, player.inv.count(trident_objs.death_rune))
            assertEquals(12_500, player.inv.count(trident_objs.fire_rune))
        }
}
