package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.script.onOpWorn3
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * What Cerberus' unique drops make (OSRS Wiki, the items' pages):
 * - A **crystal** on its boots upgrades them for good, for 60 Magic and 60 Runecraft (no boosts),
 *   and gives 200 experience in each: primordial (dragon boots), pegasian (ranger boots) and
 *   eternal (infinity boots).
 * - The **smouldering stone** on a dragon axe, pickaxe or harpoon turns it into the infernal one
 *   for good, with [InfernalTools.FULL] charges: 61 Woodcutting and 85 Firemaking for the axe, 61
 *   Mining and 85 Smithing for the pickaxe, 75 Fishing and 85 Cooking for the harpoon (no boosts).
 *   It gives 200 experience in the tool's skill and 350 in the other.
 * - A smouldering stone or the dragon tool used on an infernal tool, charged or not, adds
 *   [InfernalTools.FULL] charges for the same levels and experience (the wiki gives Firemaking as
 *   the recharge experience on all three pages; taken to be a copy slip for the pickaxe and
 *   harpoon, which get Smithing and Cooking as when made).
 * - **Check** tells the charges left, also as a percentage; **Toggle** switches the tool's burning
 *   on or off (see [InfernalToolEffects] for what it does, [InfernalToolEdits] for the options).
 */
class CerberusItemsScript @Inject constructor(private val xpMods: XpModifiers) : PluginScript() {
    override fun ScriptContext.startup() {
        for (recipe in BOOTS) {
            onOpHeldU(recipe.crystal, recipe.boots) { makeBoots(recipe) }
        }
        for (recipe in TOOLS) {
            onOpHeldU(cerberus_objs.smouldering_stone, recipe.tool) { makeTool(recipe) }
        }
        for (tool in InfernalTools.ALL) {
            for (form in listOf(tool.charged, tool.uncharged)) {
                onOpHeldU(cerberus_objs.smouldering_stone, form) {
                    recharge(tool, cerberus_objs.smouldering_stone, it.secondSlot)
                }
                onOpHeldU(tool.dragon, form) { recharge(tool, tool.dragon, it.secondSlot) }
            }
            onOpHeld3(tool.charged) { check(tool, it.obj) }
            onOpHeld4(tool.charged) { toggle(tool, it.inventory, it.slot) }
            onOpHeld3(tool.uncharged) { toggle(tool, it.inventory, it.slot) }
            // Worn, a charged tool's Check and Toggle are its `wear_op1` and `wear_op2` (Op2 and
            // Op3 of the worn item); an uncharged one's Toggle is its `wear_op1`.
            onOpWorn2(tool.charged) { check(tool, it.obj) }
            onOpWorn3(tool.charged) { toggle(tool, player.worn, it.slot) }
            onOpWorn2(tool.uncharged) { toggle(tool, player.worn, it.slot) }
        }
    }

    private fun ProtectedAccess.makeBoots(recipe: BootRecipe) {
        if (
            player.statBase(stats.magic) < BOOTS_LEVEL ||
                player.statBase(stats.runecrafting) < BOOTS_LEVEL
        ) {
            mes(
                "You need $BOOTS_LEVEL Magic and $BOOTS_LEVEL Runecraft to fuse the crystal with the boots."
            )
            return
        }
        if (invDel(inv, recipe.crystal, 1).failure) {
            return
        }
        if (invReplace(inv, recipe.boots, 1, recipe.result).failure) {
            return
        }
        statAdvance(stats.magic, BOOTS_XP * xpMods.get(player, stats.magic))
        statAdvance(stats.runecrafting, BOOTS_XP * xpMods.get(player, stats.runecrafting))
        mes("You fuse the crystal with the boots.")
    }

    private fun ProtectedAccess.makeTool(recipe: ToolRecipe) {
        val tool = recipe.infernal
        if (!hasLevels(tool, "fuse the smouldering stone with that")) {
            return
        }
        val slot = inv.indexOfFirst { it.isType(recipe.tool) }
        val dragon = inv[slot] ?: return
        if (invDel(inv, cerberus_objs.smouldering_stone, 1).failure) {
            return
        }
        inv[slot] = InfernalTools.withCharges(dragon, tool.charged, InfernalTools.FULL)
        advanceToolXp(tool)
        spotanim(cerberus_spotanims.smoulder)
        mes("You fuse the smouldering stone with the tool.")
    }

    /** [used] (a smouldering stone or the dragon tool) on the infernal [tool] in [slot]. */
    private fun ProtectedAccess.recharge(tool: InfernalTool, used: ObjType, slot: Int) {
        val obj = inv[slot] ?: return
        if (InfernalTools.toolOf(obj) !== tool) {
            return
        }
        if (!hasLevels(tool, "recharge your ${tool.name}")) {
            return
        }
        val charges = InfernalTools.charges(obj, tool) + InfernalTools.FULL
        if (charges > InfernalTools.MAX) {
            mes("Your ${tool.name} cannot hold any more charges.")
            return
        }
        if (invDel(inv, used, 1).failure) {
            return
        }
        inv[slot] = InfernalTools.withCharges(obj, tool.charged, charges)
        advanceToolXp(tool)
        spotanim(cerberus_spotanims.smoulder)
        mes("You add ${InfernalTools.FULL.formatAmount} charges to your ${tool.name}.")
    }

    private fun ProtectedAccess.check(tool: InfernalTool, obj: InvObj) {
        val charges = InfernalTools.charges(obj, tool)
        val percent = charges * 100 / InfernalTools.FULL
        mes("Your ${tool.name} has $percent% of its charge left (${charges.formatAmount} charges).")
    }

    private fun ProtectedAccess.toggle(tool: InfernalTool, inventory: Inventory, slot: Int) {
        val obj = inventory[slot] ?: return
        if (InfernalTools.toolOf(obj) !== tool) {
            return
        }
        val on = !InfernalTools.burns(obj)
        inventory[slot] = InfernalTools.withBurns(obj, on)
        val will = if (on) "will now" else "will no longer"
        mes("Your ${tool.name} $will ${tool.verb} the ${tool.resource} it gathers.")
    }

    private fun ProtectedAccess.hasLevels(tool: InfernalTool, action: String): Boolean {
        val needs = listOf(tool.toolStat to tool.toolLevel, tool.fuseStat to tool.fuseLevel)
        if (needs.all { (stat, level) -> player.statBase(stat) >= level }) {
            return true
        }
        val list = needs.joinToString(" and ") { (stat, level) -> "$level ${stat.displayName}" }
        mes("You need $list to $action.")
        return false
    }

    private fun ProtectedAccess.advanceToolXp(tool: InfernalTool) {
        statAdvance(tool.toolStat, InfernalTools.TOOL_XP * xpMods.get(player, tool.toolStat))
        statAdvance(tool.fuseStat, InfernalTools.FUSE_XP * xpMods.get(player, tool.fuseStat))
    }

    class BootRecipe(val crystal: ObjType, val boots: ObjType, val result: ObjType)

    class ToolRecipe(val tool: ObjType, val infernal: InfernalTool)

    companion object {
        const val BOOTS_LEVEL = 60
        const val BOOTS_XP = 200.0

        val BOOTS =
            listOf(
                BootRecipe(
                    cerberus_objs.primordial_crystal,
                    cerberus_objs.dragon_boots,
                    cerberus_objs.primordial_boots,
                ),
                BootRecipe(
                    cerberus_objs.pegasian_crystal,
                    cerberus_objs.ranger_boots,
                    cerberus_objs.pegasian_boots,
                ),
                BootRecipe(
                    cerberus_objs.eternal_crystal,
                    cerberus_objs.infinity_boots,
                    cerberus_objs.eternal_boots,
                ),
            )

        val TOOLS =
            listOf(
                ToolRecipe(cerberus_objs.dragon_axe, InfernalTools.AXE),
                ToolRecipe(cerberus_objs.dragon_pickaxe, InfernalTools.PICKAXE),
                ToolRecipe(cerberus_objs.dragon_harpoon, InfernalTools.HARPOON),
            )
    }
}
