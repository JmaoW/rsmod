package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.inv.WornOpScript
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

internal object TeleportRelicTestComponents : ComponentReferences() {
    val shield_slot = find("wornitems:slot5")
}

class LeagueTeleportRelicsTest {
    class Deps
    @Inject
    constructor(val places: TeleportRelicPlaces, val collision: CollisionFlagMap)

    private val scripts =
        arrayOf(HeldOpScript::class, WornOpScript::class, LeagueTeleportRelics::class)

    /** Somewhere none of the relics go. */
    private val start = CoordGrid(2200, 2900, 0)

    private fun GameTestScope.choose(relic: RelicItem) {
        for (tier in 0 until RelicData.tierCount) {
            VarPlayerIntMapSetter.set(player, RelicVarBits.selection[tier], 0)
        }
        VarPlayerIntMapSetter.set(player, RelicVarBits.selection[relic.tier], relic.option)
    }

    /** Clicks option [op] (1 to 3) of the item in inventory slot 0. */
    private fun GameTestScope.option(op: Int) {
        val obj = objTypes[player.inv[0]!!]
        val button =
            when (op) {
                1 -> IfButtonOp.Op2
                2 -> IfButtonOp.Op3
                else -> IfButtonOp.Op4
            }
        eventBus.publish(IfOverlayButton(player, components.inv_items, 0, obj, button))
    }

    private fun GameTestScope.pick(index: Int) {
        player.resumePauseButton(components.menu_list, index)
        advance(1)
    }

    private fun GameTestScope.setUp(relic: RelicItem, item: ObjType) {
        player.clearInv()
        choose(relic)
        player.inv[0] = InvObj(item)
        player.teleport(start)
        advance(1)
    }

    private fun indexOf(places: List<RelicPlace>, key: String): Int =
        places.indexOfFirst { it.key == key }.also { check(it >= 0) { "No place $key." } }

    @Test
    fun GameTestState.`every place has a unique key and lands on walkable ground`() =
        runInjectedGameTest(Deps::class) { deps ->
            val all = TeleportRelic.entries.flatMap { relic -> deps.places.groups(relic) }
            val keys = all.flatMap { group -> group.places.map { it.key } }
            assertEquals(keys.size, keys.toSet().size, "duplicate keys")
            assertEquals(keys.size, keys.map { it.hashCode() }.toSet().size, "key hashes collide")
            for (place in all.flatMap { it.places }) {
                val tile = deps.places.landing(place)
                val flags = deps.collision[tile.x, tile.z, tile.level]
                assertTrue(
                    flags and CollisionFlag.BLOCK_WALK == 0,
                    "${place.name} lands on blocked ground at $tile",
                )
            }
        }

    @Test
    fun GameTestState.`the briefcase teleports to the chosen bank and back again`() =
        runInjectedGameTest(Deps::class, null, *scripts) { deps ->
            setUp(RelicItem.BankHeist, isle_objs.bankers_briefcase)
            val banks = deps.places.bankHeist.single().places
            val index = indexOf(banks, "bank_ver_sinhaza")
            val dest = deps.places.landing(banks[index])

            option(1)
            advance(1)
            pick(index)
            advance(5)
            assertEquals(dest, player.coords)

            player.teleport(start)
            advance(1)
            option(3)
            advance(6)
            assertEquals(dest, player.coords, "Last-destination goes back")
        }

    @Test
    fun GameTestState.`the compass asks for a heading first`() =
        runInjectedGameTest(Deps::class, null, *scripts) { deps ->
            setUp(RelicItem.ClueCompass, isle_objs.clue_compass)
            val groups = deps.places.clueCompass
            val raids = groups.indexOfFirst { it.title == "Raids and minigames" }
            val index = indexOf(groups[raids].places, "raid_tob")
            val dest = deps.places.landing(groups[raids].places[index])

            option(1)
            advance(1)
            pick(raids)
            pick(index)
            advance(5)
            assertEquals(dest, player.coords)
        }

    @Test
    fun GameTestState.`the worn mushroom goes to the last destination`() =
        runInjectedGameTest(Deps::class, null, *scripts) { deps ->
            player.clearInv()
            choose(RelicItem.FairysFlight)
            player.worn[Wearpos.LeftHand.slot] = InvObj(isle_objs.fairy_mushroom)
            player.teleport(start)
            val place =
                deps.places.fairysFlight.flatMap { it.places }.first { it.key == "skill_maples" }
            VarPlayerIntMapSetter.set(
                player,
                TeleportRelicVarps.last_fairys_flight,
                place.key.hashCode(),
            )
            advance(1)

            val obj = objTypes[isle_objs.fairy_mushroom]
            val slot = TeleportRelicTestComponents.shield_slot
            eventBus.publish(IfOverlayButton(player, slot, 0, obj, IfButtonOp.Op3))
            advance(6)
            assertEquals(deps.places.landing(place), player.coords)
        }

    @Test
    fun GameTestState.`nothing happens without the relic or a last destination`() =
        runGameTest(*scripts) {
            setUp(RelicItem.ClueCompass, isle_objs.bankers_briefcase)
            option(3)
            advance(6)
            assertEquals(start, player.coords, "not the Bank Heist relic")

            choose(RelicItem.BankHeist)
            VarPlayerIntMapSetter.set(player, TeleportRelicVarps.last_bank_heist, 0)
            option(3)
            advance(6)
            assertEquals(start, player.coords, "no last destination yet")
        }

    @Test
    fun GameTestState.`the mining guild still needs level 60`() =
        runInjectedGameTest(Deps::class, null, *scripts) { deps ->
            setUp(RelicItem.BankHeist, isle_objs.bankers_briefcase)
            player.setBaseLevel(stats.mining, 1)
            player.stats[stats.mining] = 1
            val banks = deps.places.bankHeist.single().places
            val index = indexOf(banks, "bank_mining_guild")

            option(1)
            advance(1)
            pick(index)
            advance(5)
            assertEquals(start, player.coords, "refused at level 1")

            player.setBaseLevel(stats.mining, 60)
            player.stats[stats.mining] = 60
            option(1)
            advance(1)
            pick(index)
            advance(5)
            assertEquals(deps.places.landing(banks[index]), player.coords, "let in at level 60")
        }
}
