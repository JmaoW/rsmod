package org.rsmod.content.areas.misc.isleofsouls.cerberus

import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.player.output.mes
import org.rsmod.api.type.builders.varobjbit.VarObjBitBuilder
import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.stat.StatType
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * The three infernal tools (OSRS Wiki, the tools' pages). Each holds [InfernalTools.FULL] charges
 * when made. While a charged one is equipped or carried, every log, ore or fish it gathers has a
 * 1/3 chance to be burnt, smelted or cooked away for experience, spending one charge (see
 * [InfernalToolEffects]). With no charges left the tool becomes its uncharged form, which works
 * exactly like the dragon tool. A smouldering stone or the dragon tool used on either form adds
 * [InfernalTools.FULL] charges, charged or not.
 *
 * The charges live in the item's `charges_16383` var and the "Toggle" switch in its
 * `infernal_burn_off` var, so both go wherever the item goes. A charged tool with no charges stored
 * is a full one (a tool spawned or dropped as the charged item).
 */
class InfernalTool(
    val name: String,
    val charged: ObjType,
    val uncharged: ObjType,
    val dragon: ObjType,
    /** The gathering skill the tool belongs to, and the level the wiki asks for to make it. */
    val toolStat: StatType,
    val toolLevel: Int,
    /** The skill the burning trains, and the level the wiki asks for to make the tool. */
    val fuseStat: StatType,
    val fuseLevel: Int,
    /** What the tool does to its resource, for messages: "burn logs", "smelt ore", "cook fish". */
    val verb: String,
    val resource: String,
)

/** Where a player's infernal tool is: an [inventory] (worn or carried) and its [slot]. */
class HeldInfernalTool(val tool: InfernalTool, val inventory: Inventory, val slot: Int) {
    val obj: InvObj?
        get() = inventory[slot]
}

object InfernalTools {
    /** The charges a tool is made with, and that each smouldering stone or dragon tool adds. */
    const val FULL = 5_000

    /** The most charges the item var can hold. */
    const val MAX = 16_383

    /** One in three logs, ores or fish is burnt (wiki). */
    const val BURN_CHANCE = 3

    /** Experience for making or recharging a tool: 200 in its own skill, 350 in the other. */
    const val TOOL_XP = 200.0
    const val FUSE_XP = 350.0

    val AXE =
        InfernalTool(
            name = "infernal axe",
            charged = infernal_objs.axe,
            uncharged = infernal_objs.axe_uncharged,
            dragon = infernal_objs.dragon_axe,
            toolStat = stats.woodcutting,
            toolLevel = 61,
            fuseStat = stats.firemaking,
            fuseLevel = 85,
            verb = "burn",
            resource = "logs",
        )

    val PICKAXE =
        InfernalTool(
            name = "infernal pickaxe",
            charged = infernal_objs.pickaxe,
            uncharged = infernal_objs.pickaxe_uncharged,
            dragon = infernal_objs.dragon_pickaxe,
            toolStat = stats.mining,
            toolLevel = 61,
            fuseStat = stats.smithing,
            fuseLevel = 85,
            verb = "smelt",
            resource = "ore",
        )

    val HARPOON =
        InfernalTool(
            name = "infernal harpoon",
            charged = infernal_objs.harpoon,
            uncharged = infernal_objs.harpoon_uncharged,
            dragon = infernal_objs.dragon_harpoon,
            toolStat = stats.fishing,
            toolLevel = 75,
            fuseStat = stats.cooking,
            fuseLevel = 85,
            verb = "cook",
            resource = "fish",
        )

    val ALL = listOf(AXE, PICKAXE, HARPOON)

    /**
     * The Smithing experience an infernal pickaxe gives for each ore it smelts away: the wiki's
     * table, roughly half of smelting the ore's bar. Ores missing here (clay, amethyst, gems) are
     * never smelted, so the pickaxe acts as a dragon pickaxe on them.
     */
    val ORE_XP: Map<Int, Double> by lazy {
        mapOf(
            infernal_objs.copper_ore.id to 3.6,
            infernal_objs.tin_ore.id to 3.6,
            infernal_objs.blurite_ore.id to 4.0,
            infernal_objs.iron_ore.id to 5.5,
            infernal_objs.silver_ore.id to 5.5,
            infernal_objs.coal.id to 6.0,
            infernal_objs.gold_ore.id to 9.0,
            infernal_objs.mithril_ore.id to 12.0,
            infernal_objs.adamantite_ore.id to 18.75,
            infernal_objs.runite_ore.id to 25.0,
        )
    }

    /** The charges in [obj], a charged or uncharged form of an infernal tool. */
    fun charges(obj: InvObj, tool: InfernalTool): Int {
        if (!obj.isType(tool.charged)) {
            return 0
        }
        val stored = obj.vars.getBits(varobjs.charges_16383.bits)
        return if (stored == 0) FULL else stored
    }

    /** [obj] as [type] holding [charges] (its "Toggle" switch is kept). */
    fun withCharges(obj: InvObj, type: ObjType, charges: Int): InvObj =
        InvObj(type, 1, obj.vars.withBits(varobjs.charges_16383.bits, charges))

    /** Whether the tool [obj] burns what it gathers, which "Toggle" switches. On by default. */
    fun burns(obj: InvObj): Boolean = obj.vars.getBits(infernal_varobjs.burn_off.bits) == 0

    fun withBurns(obj: InvObj, on: Boolean): InvObj =
        obj.copy(vars = obj.vars.withBits(infernal_varobjs.burn_off.bits, if (on) 0 else 1))

    /** The tool for [obj], charged or uncharged, or `null` if it is not an infernal tool. */
    fun toolOf(obj: InvObj?): InfernalTool? =
        ALL.firstOrNull { obj.isType(it.charged) || obj.isType(it.uncharged) }

    /**
     * The charged [tool] that [player] wields or carries, the wielded one first, or `null` for
     * none. Only a charged tool burns anything.
     */
    fun findCharged(player: Player, tool: InfernalTool): HeldInfernalTool? {
        val hand = Wearpos.RightHand.slot
        if (player.worn[hand].isType(tool.charged)) {
            return HeldInfernalTool(tool, player.worn, hand)
        }
        val slot = player.inv.indexOfFirst { it.isType(tool.charged) }
        return if (slot >= 0) HeldInfernalTool(tool, player.inv, slot) else null
    }

    /**
     * Spends one charge of [held]. A tool that spends its last charge becomes the uncharged form,
     * and the player is told in red (the wiki: the message is highlighted).
     */
    fun spendCharge(player: Player, held: HeldInfernalTool) {
        val obj = held.obj ?: return
        val tool = held.tool
        val left = charges(obj, tool) - 1
        if (left <= 0) {
            held.inventory[held.slot] = withCharges(obj, tool.uncharged, 0)
            player.mes("<col=ef1020>Your ${tool.name} has run out of charges.</col>")
        } else {
            held.inventory[held.slot] = withCharges(obj, tool.charged, left)
        }
    }
}

typealias infernal_objs = InfernalObjs

typealias infernal_varobjs = InfernalVarObjs

object InfernalObjs : ObjReferences() {
    val axe = find("infernal_axe")
    val axe_uncharged = find("infernal_axe_empty")
    val pickaxe = find("infernal_pickaxe")
    val pickaxe_uncharged = find("infernal_pickaxe_empty")
    val harpoon = find("infernal_harpoon")
    val harpoon_uncharged = find("infernal_harpoon_empty")

    val dragon_axe = find("dragon_axe")
    val dragon_pickaxe = find("dragon_pickaxe")
    val dragon_harpoon = find("dragon_harpoon")

    val copper_ore = find("copper_ore")
    val tin_ore = find("tin_ore")
    val blurite_ore = find("blurite_ore")
    val iron_ore = find("iron_ore")
    val silver_ore = find("silver_ore")
    val coal = find("coal")
    val gold_ore = find("gold_ore")
    val mithril_ore = find("mithril_ore")
    val adamantite_ore = find("adamantite_ore")
    val runite_ore = find("runite_ore")
}

object InfernalVarObjs : VarObjBitBuilder() {
    /** Set when "Toggle" has turned a tool's burning off. Bit 14, above `charges_16383`. */
    val burn_off =
        build("infernal_burn_off") {
            startBit = 14
            endBit = 14
        }
}

/**
 * The tools' options, as on the wiki: a charged tool has Check and Toggle in the inventory and when
 * worn, an uncharged one only Toggle. The rev 233 cache gives the charged tools Check (3rd option)
 * and nothing else, so Toggle is added as the 4th inventory option of a charged tool and the 3rd of
 * an uncharged one, and the worn options are set to match. Needs `packCache`.
 */
internal object InfernalToolEdits : ObjEditor() {
    init {
        for (tool in InfernalTools.ALL) {
            edit(tool.charged) {
                iop3 = "Check"
                iop4 = "Toggle"
                param[params.wear_op1] = "Check"
                param[params.wear_op2] = "Toggle"
            }
            edit(tool.uncharged) {
                iop3 = "Toggle"
                param[params.wear_op1] = "Toggle"
            }
        }
    }
}
