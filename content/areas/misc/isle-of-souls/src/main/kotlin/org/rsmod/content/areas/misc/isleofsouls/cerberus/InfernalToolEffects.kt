package org.rsmod.content.areas.misc.isleofsouls.cerberus

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.spam
import org.rsmod.api.player.stat.statAdvance
import org.rsmod.api.random.GameRandom
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.cooking.scripts.Cooking
import org.rsmod.content.skills.firemaking.scripts.Firemaking
import org.rsmod.content.skills.fishing.scripts.Fishing
import org.rsmod.content.skills.mining.scripts.Mining
import org.rsmod.content.skills.woodcutting.scripts.Woodcutting
import org.rsmod.game.entity.Player
import org.rsmod.game.type.stat.StatType

/**
 * What a charged infernal tool does to what it gathers (OSRS Wiki): each log, ore or fish has a
 * 1/[InfernalTools.BURN_CHANCE] chance to be burnt, smelted or cooked away, giving experience and
 * spending one charge. Nothing is given for it.
 * - The **axe** gives half the Firemaking experience of burning the logs, with no Firemaking level
 *   needed. Logs that cannot be lit are kept.
 * - The **pickaxe** gives the Smithing experience in [InfernalTools.ORE_XP]. Other ores are kept.
 * - The **harpoon** gives half the Cooking experience of cooking the fish, with no Cooking level
 *   needed, and only for fish caught with a harpoon.
 *
 * The rolls are handed in by
 * [org.rsmod.content.areas.misc.isleofsouls.relics.LeagueGatheringRelics] after the relics have had
 * their say, so a roll a relic already burnt, smelted, cooked or fletched is left alone (the relic
 * gives the full experience). "Toggle" turns a tool's burning off; a tool switched off is just a
 * dragon tool.
 */
class InfernalToolEffects
@Inject
constructor(private val random: GameRandom, private val xpMods: XpModifiers) {
    fun onCut(roll: Woodcutting.CutRoll) {
        if (!roll.success || roll.consume || roll.product != null) {
            return
        }
        val logs = roll.logs ?: return
        val xp = Firemaking.logXp(logs) ?: return
        if (burn(roll.player, InfernalTools.AXE, stats.firemaking, xp / 2)) {
            roll.consume = true
        }
    }

    fun onMine(roll: Mining.MineRoll) {
        if (!roll.success || roll.consume || roll.product != null) {
            return
        }
        val ore = roll.ore ?: return
        val xp = InfernalTools.ORE_XP[ore.id] ?: return
        if (burn(roll.player, InfernalTools.PICKAXE, stats.smithing, xp)) {
            roll.consume = true
        }
    }

    fun onCatch(roll: Fishing.CatchRoll) {
        if (!roll.success || !roll.harpoon || roll.consume || roll.product.id != roll.fish.id) {
            return
        }
        val recipe = Cooking.recipe(roll.fish) ?: return
        if (burn(roll.player, InfernalTools.HARPOON, stats.cooking, recipe.xp / 2)) {
            roll.consume = true
        }
    }

    /**
     * Rolls the 1/3 chance for [player]'s charged [tool]; on a hit gives [xp] in [stat] and spends
     * a charge. Returns whether the resource was burnt.
     */
    private fun burn(player: Player, tool: InfernalTool, stat: StatType, xp: Double): Boolean {
        val held = InfernalTools.findCharged(player, tool) ?: return false
        val obj = held.obj ?: return false
        if (!InfernalTools.burns(obj)) {
            return false
        }
        if (!random.randomBoolean(InfernalTools.BURN_CHANCE)) {
            return false
        }
        player.statAdvance(stat, xp * xpMods.get(player, stat))
        player.spam("Your ${tool.name} ${burnt(tool)} the ${tool.resource}.")
        InfernalTools.spendCharge(player, held)
        return true
    }

    private fun burnt(tool: InfernalTool): String =
        when (tool.verb) {
            "burn" -> "burns"
            "smelt" -> "smelts"
            else -> "cooks"
        }
}
