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
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.player.events.interact.HeldObjEvents
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.spells.events.SpellHit
import org.rsmod.api.spells.runes.combo.ComboRuneRepository
import org.rsmod.api.spells.runes.combo.ComboRuneScript
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneScript
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.factory.npcTypeFactory
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.weapons.WeaponAttackManager
import org.rsmod.api.weapons.WeaponRegistry
import org.rsmod.api.weapons.WeaponRepository
import org.rsmod.api.weapons.attack
import org.rsmod.content.interfaces.bank.BankMaterials
import org.rsmod.content.interfaces.bank.BankObjEvents
import org.rsmod.content.other.special.attacks.configs.TridentVarps
import org.rsmod.content.other.special.attacks.configs.trident_objs
import org.rsmod.content.other.special.attacks.magic.TridentCharging
import org.rsmod.content.other.special.attacks.magic.TridentForm
import org.rsmod.content.other.special.attacks.magic.TridentVenom
import org.rsmod.content.other.special.attacks.support.DotKind
import org.rsmod.content.other.special.attacks.support.SpecialDots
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
            bind(ComboRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(CompactRuneRepository::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val weapons: WeaponRegistry,
        val compact: CompactRuneRepository,
        val dots: SpecialDots,
    )

    @Suppress("UNCHECKED_CAST")
    private fun script(name: String) = Class.forName(name).kotlin as KClass<out PluginScript>

    private fun GameTestState.runTridentTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            TridentModule,
            script("org.rsmod.api.weapons.scripts.WeaponScript"),
            TridentCharging::class,
            TridentVenom::class,
            ComboRuneScript::class,
            CompactRuneScript::class,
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

    // Combination runes and the rune pouch --------------------------------------------------------

    @Test
    fun GameTestState.`lava runes pay for the fire runes`() = runTridentTest {
        player.inv[0] = InvObj(trident_objs.seas_uncharged)
        player.inv[1] = InvObj(trident_objs.death_rune, 100)
        player.inv[2] = InvObj(trident_objs.chaos_rune, 100)
        player.inv[3] = InvObj(trident_objs.fire_rune, 20)
        player.inv[4] = InvObj(trident_objs.lava_rune, 500)
        player.inv[5] = InvObj(trident_objs.coins, 1_000)
        useOn(trident_objs.seas_uncharged, 0, trident_objs.lava_rune, 4)
        advance(ticks = 1)
        player.resumeCountDialog(10)
        untilMessage("You add 10 charges to your Trident of the seas. It now has 10.")
        // 50 fire runes: the 20 plain ones first, then 30 lava runes.
        assertEquals(0, player.inv.count(trident_objs.fire_rune))
        assertEquals(470, player.inv.count(trident_objs.lava_rune))
    }

    @Test
    fun GameTestState.`runes in a rune pouch count`() = runTridentTest { deps ->
        player.inv[0] = InvObj(trident_objs.seas_uncharged)
        player.inv[1] = InvObj(objs.rune_pouch)
        player.inv[2] = InvObj(trident_objs.chaos_rune, 100)
        player.inv[3] = InvObj(trident_objs.fire_rune, 500)
        player.inv[4] = InvObj(trident_objs.coins, 1_000)
        player.inv[5] = InvObj(trident_objs.death_rune, 5)
        val death = checkNotNull(deps.compact[trident_objs.death_rune])
        VarPlayerIntMapSetter.set(player, varbits.rune_pouch_type_2, death)
        VarPlayerIntMapSetter.set(player, varbits.rune_pouch_quantity_2, 30)
        useOn(trident_objs.seas_uncharged, 0, trident_objs.chaos_rune, 2)
        advance(ticks = 1)
        player.resumeCountDialog(1_000)
        untilMessage("You add 35 charges to your Trident of the seas. It now has 35.")
        assertEquals(0, player.inv.count(trident_objs.death_rune))
        assertEquals(0, player.vars[varbits.rune_pouch_quantity_2])
    }

    // Configure-Charges in the bank ---------------------------------------------------------------

    /** A bank holding [stock], counting what is taken. */
    private class FakeBank(vararg stock: Pair<ObjType, Int>) : BankMaterials {
        val held = stock.associate { (type, count) -> type.id to count }.toMutableMap()

        override fun count(type: ObjType): Int = held[type.id] ?: 0

        override fun take(type: ObjType, count: Int): Boolean {
            val have = count(type)
            if (have < count) {
                return false
            }
            held[type.id] = have - count
            return true
        }

        override fun add(type: ObjType, count: Int): Int {
            held[type.id] = count(type) + count
            return count
        }
    }

    private fun GameTestScope.withdrawn(type: ObjType, slot: Int, bank: FakeBank) {
        val event = BankObjEvents.Withdrawn(objTypes[type], slot, bank)
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    @Test
    fun GameTestState.`Configure-Charges sets the charges given on withdrawal`() = runTridentTest {
        val event = BankObjEvents.ConfigureCharges(objTypes[trident_objs.swamp], 0)
        player.withProtectedAccess { eventBus.publish(this, event) }
        advance(ticks = 1)
        player.resumeCountDialog(50_000)
        untilMessage(
            "Your Trident of the swamp will be charged up to 2,500 charges, from your bank, " +
                "as you withdraw it."
        )
        assertEquals(2_500, player.vars[TridentVarps.bank_swamp])
    }

    @Test
    fun GameTestState.`a withdrawn trident is topped up from the bank`() = runTridentTest {
        VarPlayerIntMapSetter.set(player, TridentVarps.bank_seas, 300)
        player.inv[0] = charged(trident_objs.seas, 100)
        val bank =
            FakeBank(
                trident_objs.death_rune to 1_000,
                trident_objs.chaos_rune to 1_000,
                trident_objs.smoke_rune to 2_000,
                trident_objs.coins to 100_000,
            )
        withdrawn(trident_objs.seas, 0, bank)
        untilMessage("Your Trident of the seas is charged from your bank. It has 300 charges.")
        assertEquals(300, chargesOf(player.inv[0]))
        assertEquals(800, bank.count(trident_objs.death_rune))
        assertEquals(1_000, bank.count(trident_objs.smoke_rune))
        assertEquals(98_000, bank.count(trident_objs.coins))
    }

    @Test
    fun GameTestState.`a short bank charges what it can and says so`() = runTridentTest {
        VarPlayerIntMapSetter.set(player, TridentVarps.bank_seas, 300)
        player.inv[0] = charged(trident_objs.seas, 100)
        val bank =
            FakeBank(
                trident_objs.death_rune to 50,
                trident_objs.chaos_rune to 1_000,
                trident_objs.fire_rune to 5_000,
                trident_objs.coins to 100_000,
            )
        withdrawn(trident_objs.seas, 0, bank)
        untilMessage(
            "You don't have enough in your bank to charge your Trident of the seas to 300. It " +
                "has 150 charges."
        )
        assertEquals(150, chargesOf(player.inv[0]))
    }

    @Test
    fun GameTestState.`nothing happens on withdrawal when it is not configured`() = runTridentTest {
        player.inv[0] = charged(trident_objs.seas, 100)
        val bank = FakeBank(trident_objs.death_rune to 1_000)
        withdrawn(trident_objs.seas, 0, bank)
        advance(ticks = 1)
        assertEquals(100, chargesOf(player.inv[0]))
        assertEquals(1_000, bank.count(trident_objs.death_rune))
    }

    // Venom from spells cast by hand ------------------------------------------------------------

    private fun GameTestScope.spellHit(target: Npc) {
        eventBus.publish(SpellHit(player, target, objs.spell_fire_wave, damage = 10, hitDelay = 2))
    }

    @Test
    fun GameTestState.`a hand-cast spell with a charged swamp trident can envenom`() =
        runTridentTest { deps ->
            val npc = dummy()
            player.worn[Wearpos.RightHand.slot] = charged(trident_objs.swamp_e, 10)
            random.next = 0
            spellHit(npc)
            advance(ticks = 2)
            assertTrue(deps.dots.has(npc, DotKind.Venom))
            assertEquals(10, chargesOf(player.worn[Wearpos.RightHand.slot]), "no charge is used")
        }

    @Test
    fun GameTestState.`the seas trident and an empty swamp trident do not envenom`() =
        runTridentTest { deps ->
            val npc = dummy()
            random.next = 0
            player.worn[Wearpos.RightHand.slot] = charged(trident_objs.seas, 10)
            spellHit(npc)
            player.worn[Wearpos.RightHand.slot] = InvObj(trident_objs.swamp_uncharged)
            spellHit(npc)
            advance(ticks = 3)
            assertTrue(!deps.dots.has(npc, DotKind.Venom))
        }
}
