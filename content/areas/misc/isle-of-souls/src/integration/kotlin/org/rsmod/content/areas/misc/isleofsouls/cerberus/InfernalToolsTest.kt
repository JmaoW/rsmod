package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.inv.HeldUOpScript
import org.rsmod.api.inv.WornOpScript
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueGatheringRelics
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicItem
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicToggle
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicToggles
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicVarBits
import org.rsmod.content.skills.cooking.scripts.Cooking
import org.rsmod.content.skills.firemaking.scripts.Firemaking
import org.rsmod.content.skills.fishing.scripts.Fishing
import org.rsmod.content.skills.mining.scripts.Mining
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.stat.StatType
import org.rsmod.game.ui.Component
import org.rsmod.map.CoordGrid

internal object InfernalTestComponents : ComponentReferences() {
    val weapon_slot = find("wornitems:slot3")
}

class InfernalToolsTest {
    class Deps @Inject constructor(val xpMods: XpModifiers)

    private val tree =
        BoundLocInfo(
            coords = CoordGrid(0, 50, 50, 0, 0),
            entity = LocEntity(1, LocShape.CentrepieceStraight.id, LocAngle.West.id),
            layer = 0,
            width = 1,
            length = 1,
            forceApproachFlags = 0,
        )

    private fun GameTestState.runInfernalTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            null,
            CerberusItemsScript::class,
            LeagueGatheringRelics::class,
            HeldUOpScript::class,
            HeldOpScript::class,
            WornOpScript::class,
        ) { deps ->
            player.clearInv()
            body(deps)
        }

    private fun GameTestScope.useOn(first: Int, second: Int) {
        val comp = Component(components.inv_items.packed)
        val firstObj = objTypes[player.inv[first]!!]
        val secondObj = objTypes[player.inv[second]!!]
        eventBus.publish(IfOverlayButtonT(player, first, firstObj, second, secondObj, comp, comp))
    }

    /** Clicks option [op] (3 or 4) of the item in [slot]. */
    private fun GameTestScope.option(slot: Int, op: Int) {
        val obj = objTypes[player.inv[slot]!!]
        val button = if (op == 3) IfButtonOp.Op4 else IfButtonOp.Op6
        eventBus.publish(IfOverlayButton(player, components.inv_items, slot, obj, button))
    }

    /** Clicks the wielded tool's worn option [op] (`wear_op1` is `Op2`). */
    private fun GameTestScope.wornOption(op: IfButtonOp) {
        val obj = objTypes[player.worn[Wearpos.RightHand.slot]!!]
        eventBus.publish(IfOverlayButton(player, InfernalTestComponents.weapon_slot, 0, obj, op))
    }

    private fun GameTestScope.level(stat: StatType, level: Int) {
        player.setBaseLevel(stat, level)
        player.stats[stat] = level
    }

    private fun GameTestScope.xp(stat: StatType): Int = player.statMap.getFineXP(stat)

    /** The fine experience that [xp] in [stat] gives after the league's experience modifiers. */
    private fun GameTestScope.fine(deps: Deps, stat: StatType, xp: Double): Int =
        (xp * deps.xpMods.get(player, stat) * 10).toInt()

    /** [gained] is [burnt] lots of [each], give or take the rounding of each one. */
    private fun assertXp(burnt: Int, each: Int, gained: Int) {
        assertTrue(gained in burnt * each - burnt..burnt * each + burnt, "$gained for $burnt")
    }

    private fun GameTestScope.charges(slot: Int, tool: InfernalTool): Int =
        InfernalTools.charges(player.inv[slot]!!, tool)

    private fun GameTestScope.cutRoll(logs: ObjType): Woodcutting.CutRoll {
        val roll = Woodcutting.CutRoll(player, tree, success = true)
        roll.logs = objTypes[logs]
        eventBus.publish(roll)
        return roll
    }

    private fun GameTestScope.mineRoll(ore: ObjType): Mining.MineRoll {
        val roll = Mining.MineRoll(player, tree, success = true)
        roll.ore = objTypes[ore]
        eventBus.publish(roll)
        return roll
    }

    private fun GameTestScope.catchRoll(fish: ObjType, harpoon: Boolean = true): Fishing.CatchRoll {
        val spot = spawnNpc(CoordGrid(0, 50, 50, 34, 31), npcTypes.values.first())
        val roll = Fishing.CatchRoll(player, spot, objTypes[fish], success = true)
        roll.harpoon = harpoon
        eventBus.publish(roll)
        return roll
    }

    // Making and recharging --------------------------------------------------------------------

    @Test
    fun GameTestState.`the stone makes a full infernal axe for 61 Woodcutting and 85 Firemaking`() =
        runInfernalTest { deps ->
            player.inv[0] = InvObj(objs.dragon_axe)
            player.inv[1] = InvObj(cerberus_objs.smouldering_stone)
            level(stats.firemaking, 85)
            level(stats.woodcutting, 60)
            useOn(1, 0)
            assertEquals(1, player.count(objs.dragon_axe), "60 Woodcutting is not enough")
            assertMessageSent(
                "You need 61 Woodcutting and 85 Firemaking to fuse the smouldering stone with that."
            )

            level(stats.woodcutting, 61)
            val wc = xp(stats.woodcutting)
            val fm = xp(stats.firemaking)
            useOn(1, 0)
            assertEquals(infernal_objs.axe.id, player.inv[0]?.id)
            assertEquals(0, player.count(cerberus_objs.smouldering_stone))
            assertEquals(InfernalTools.FULL, charges(0, InfernalTools.AXE))
            assertEquals(fine(deps, stats.woodcutting, 200.0), xp(stats.woodcutting) - wc)
            assertEquals(fine(deps, stats.firemaking, 350.0), xp(stats.firemaking) - fm)
        }

    @Test
    fun GameTestState.`a stone or a dragon tool adds 5000 charges, charged or not`() =
        runInfernalTest { deps ->
            level(stats.mining, 61)
            level(stats.smithing, 85)
            val pickaxe = InfernalTools.PICKAXE
            player.inv[0] = InfernalTools.withCharges(InvObj(pickaxe.charged), pickaxe.charged, 10)
            player.inv[1] = InvObj(cerberus_objs.smouldering_stone)
            val smithing = xp(stats.smithing)
            useOn(1, 0)
            assertEquals(5_010, charges(0, pickaxe), "recharged before it ran out")
            assertEquals(0, player.count(cerberus_objs.smouldering_stone))
            assertEquals(fine(deps, stats.smithing, 350.0), xp(stats.smithing) - smithing)
            assertMessageSent("You add 5,000 charges to your infernal pickaxe.")

            player.inv[0] = InvObj(pickaxe.uncharged)
            player.inv[1] = InvObj(objs.dragon_pickaxe)
            useOn(1, 0)
            assertEquals(pickaxe.charged.id, player.inv[0]?.id)
            assertEquals(InfernalTools.FULL, charges(0, pickaxe))
            assertNull(player.inv[1], "the dragon pickaxe is used up")

            player.inv[0] =
                InfernalTools.withCharges(InvObj(pickaxe.charged), pickaxe.charged, 12_000)
            player.inv[1] = InvObj(cerberus_objs.smouldering_stone)
            useOn(1, 0)
            assertEquals(12_000, charges(0, pickaxe))
            assertEquals(1, player.count(cerberus_objs.smouldering_stone))
            assertMessageSent("Your infernal pickaxe cannot hold any more charges.")
        }

    @Test
    fun GameTestState.`check gives the charges left`() = runInfernalTest { _ ->
        val axe = InfernalTools.AXE
        player.inv[0] = InfernalTools.withCharges(InvObj(axe.charged), axe.charged, 2_500)
        option(0, 3)
        assertMessageSent("Your infernal axe has 50% of its charge left (2,500 charges).")

        player.worn[Wearpos.RightHand.slot] = InvObj(axe.charged)
        wornOption(IfButtonOp.Op2)
        assertMessageSent("Your infernal axe has 100% of its charge left (5,000 charges).")
    }

    @Test
    fun GameTestState.`toggle switches the burning off and on, in the pack and worn`() =
        runInfernalTest { _ ->
            level(stats.woodcutting, 99)
            val axe = InfernalTools.AXE
            player.inv[0] = InvObj(axe.charged)
            option(0, 4)
            assertFalse(InfernalTools.burns(player.inv[0]!!))
            assertMessageSent("Your infernal axe will no longer burn the logs it gathers.")
            repeat(60) { assertFalse(cutRoll(objs.logs).consume, "switched off") }
            assertEquals(InfernalTools.FULL, charges(0, axe))

            option(0, 4)
            assertTrue(InfernalTools.burns(player.inv[0]!!))
            assertMessageSent("Your infernal axe will now burn the logs it gathers.")

            player.inv[0] = InvObj(axe.uncharged)
            option(0, 3)
            assertFalse(InfernalTools.burns(player.inv[0]!!), "the uncharged one toggles too")

            player.inv[0] = null
            player.worn[Wearpos.RightHand.slot] = InvObj(axe.charged)
            wornOption(IfButtonOp.Op3)
            assertFalse(InfernalTools.burns(player.worn[Wearpos.RightHand.slot]!!))
        }

    // Burning ----------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the axe burns a third of logs for half the firemaking xp`() =
        runInfernalTest { deps ->
            level(stats.firemaking, 1)
            player.inv[0] = InvObj(infernal_objs.axe)
            val before = xp(stats.firemaking)
            var burnt = 0
            repeat(600) { if (cutRoll(objs.yew_logs).consume) burnt++ }
            assertTrue(burnt in 150..250, "about one in three: $burnt")
            assertEquals(InfernalTools.FULL - burnt, charges(0, InfernalTools.AXE))
            // Half of burning yew logs; no Firemaking level needed.
            val yew = Firemaking.logXp(objTypes[objs.yew_logs])!!
            assertXp(burnt, fine(deps, stats.firemaking, yew / 2), xp(stats.firemaking) - before)
        }

    @Test
    fun GameTestState.`a wielded axe burns too, and the last charge leaves it uncharged`() =
        runInfernalTest { _ ->
            val axe = InfernalTools.AXE
            player.worn[Wearpos.RightHand.slot] =
                InfernalTools.withCharges(InvObj(axe.charged), axe.charged, 1)
            var tries = 0
            while (!cutRoll(objs.logs).consume) {
                tries++
                assertTrue(tries < 200, "never burnt")
            }
            assertEquals(axe.uncharged.id, player.worn[Wearpos.RightHand.slot]?.id)
            assertMessageSent("<col=ef1020>Your infernal axe has run out of charges.</col>")
            repeat(60) { assertFalse(cutRoll(objs.logs).consume, "uncharged") }
        }

    @Test
    fun GameTestState.`the pickaxe smelts only the ores on the wiki's list`() =
        runInfernalTest { deps ->
            player.inv[0] = InvObj(infernal_objs.pickaxe)
            val before = xp(stats.smithing)
            var burnt = 0
            repeat(600) { if (mineRoll(objs.runite_ore).consume) burnt++ }
            assertTrue(burnt in 150..250, "about one in three: $burnt")
            assertXp(burnt, fine(deps, stats.smithing, 25.0), xp(stats.smithing) - before)
            repeat(60) { assertFalse(mineRoll(objs.clay).consume, "clay is not smelted") }
        }

    @Test
    fun GameTestState.`the harpoon cooks only fish caught with a harpoon`() =
        runInfernalTest { deps ->
            level(stats.cooking, 1)
            player.inv[0] = InvObj(infernal_objs.harpoon)
            val shark = isle_objs.raw_shark
            val before = xp(stats.cooking)
            var burnt = 0
            repeat(300) { if (catchRoll(shark).consume) burnt++ }
            assertTrue(burnt in 65..135, "about one in three: $burnt")
            val cooked = Cooking.recipe(objTypes[shark])!!.xp
            assertXp(burnt, fine(deps, stats.cooking, cooked / 2), xp(stats.cooking) - before)
            repeat(60) { assertFalse(catchRoll(shark, harpoon = false).consume, "not a harpoon") }
        }

    @Test
    fun GameTestState.`a relic's auto-burn goes first and the axe keeps its charges`() =
        runInfernalTest { _ ->
            VarPlayerIntMapSetter.set(
                player,
                RelicVarBits.selection[RelicItem.Lumberjack.tier],
                RelicItem.Lumberjack.option,
            )
            player.inv[0] = InvObj(RelicItem.Lumberjack.item)
            player.inv[1] = InvObj(infernal_objs.axe)
            RelicToggles().set(player, RelicToggle.AutoBurn, true)
            repeat(60) { assertTrue(cutRoll(objs.logs).consume, "the relic burns every log") }
            assertEquals(InfernalTools.FULL, charges(1, InfernalTools.AXE))
        }

    // Cache edits (need packCache) -------------------------------------------------------------

    @Test
    fun GameTestState.`the uncharged axe is an axe and the tools have toggle options`() =
        runInfernalTest { _ ->
            val uncharged = objTypes[infernal_objs.axe_uncharged]
            assertTrue(uncharged.isContentType(content.woodcutting_axe))
            assertEquals(61, uncharged.param(params.levelrequire))
            for (tool in InfernalTools.ALL) {
                val charged = objTypes[tool.charged]
                assertEquals("Check", charged.iop[2])
                assertEquals("Toggle", charged.iop[3])
                assertEquals("Toggle", charged.param(params.wear_op2))
                assertEquals("Toggle", objTypes[tool.uncharged].iop[2])
            }
        }
}
