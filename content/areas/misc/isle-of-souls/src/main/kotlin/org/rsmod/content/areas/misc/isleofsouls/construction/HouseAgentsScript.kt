package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import java.text.NumberFormat
import java.util.Locale
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.script.onOpNpc4
import org.rsmod.api.script.onOpNpcU
import org.rsmod.content.areas.misc.isleofsouls.relics.PocketWorkshop
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.game.entity.Npc
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** A plank the sawmill operator makes: the log it takes and its fee (plan decision 6). */
class PlankRecipe(val name: String, val log: ObjType, val plank: ObjType, val cost: Int)

/**
 * The two NPCs either side of the lobby's house portal: the sawmill operator, who turns logs into
 * planks for coins (tsps `Sawmill.plugin.js`, with the plan's fees), and the estate agent, who only
 * redecorates (tsps `EstateAgent.Construction.js`, "Choose a style:").
 *
 * A Pocket Workshop's sawmill is a sawmill operator too: only its owner's team may use it, and for
 * them it takes logs and coins from the bank (after the inventory) and banks the planks.
 */
class HouseAgentsScript
@Inject
constructor(
    private val houses: TeamHouses,
    private val npcTypes: NpcTypeList,
    private val objTypes: ObjTypeList,
    private val tracker: LeagueTaskTracker,
    private val workshop: PocketWorkshop,
) : PluginScript() {
    /** The amount the plank menu opens on, per player: the last one chosen. */
    private val lastAmount = hashMapOf<Int, Int>()

    val recipes: List<PlankRecipe> by lazy {
        listOf(
            PlankRecipe("Wood", poh_objs.logs, poh_objs.plank, PLANK_COST),
            PlankRecipe("Oak", poh_objs.oak_logs, poh_objs.plank_oak, OAK_COST),
            PlankRecipe("Teak", poh_objs.teak_logs, poh_objs.plank_teak, TEAK_COST),
            PlankRecipe("Mahogany", poh_objs.mahogany_logs, poh_objs.plank_mahogany, MAHOGANY_COST),
        )
    }

    override fun ScriptContext.startup() {
        val operator = npcTypes[poh_npcs.sawmill_operator]
        onOpNpc1(poh_npcs.sawmill_operator) {
            if (!refused(it.npc)) {
                talkToOperator(it.npc)
            }
        }
        // Buy-plank and Trade: the isle has only the planks to sell.
        for (op in listOf(3, 4)) {
            val text = operator.op.getOrNull(op - 1) ?: continue
            if (
                text.equals("Buy-plank", ignoreCase = true) ||
                    text.equals("Trade", ignoreCase = true)
            ) {
                when (op) {
                    3 ->
                        onOpNpc3(poh_npcs.sawmill_operator) {
                            if (!refused(it.npc)) plankMenu(it.npc)
                        }
                    4 ->
                        onOpNpc4(poh_npcs.sawmill_operator) {
                            if (!refused(it.npc)) plankMenu(it.npc)
                        }
                }
            }
        }
        for (recipe in recipes) {
            onOpNpcU(poh_npcs.sawmill_operator, recipe.log) {
                if (!refused(it.npc)) convert(it.npc, recipe, 1)
            }
        }

        val agent = npcTypes[poh_npcs.estate_agent]
        onOpNpc1(poh_npcs.estate_agent) { talkToAgent(it.npc) }
        for (op in listOf(3, 4)) {
            val text = agent.op.getOrNull(op - 1) ?: continue
            if (text.equals("Redecorate", ignoreCase = true)) {
                when (op) {
                    3 -> onOpNpc3(poh_npcs.estate_agent) { redecorate(it.npc) }
                    4 -> onOpNpc4(poh_npcs.estate_agent) { redecorate(it.npc) }
                }
            }
        }
    }

    // ---- The sawmill operator ----

    /** Whether [npc] is someone else's Pocket Workshop sawmill, telling the player so. */
    private fun ProtectedAccess.refused(npc: Npc): Boolean {
        val station = workshop.stationOf(npc) ?: return false
        if (workshop.canUse(player, station)) {
            workshop.touch(player, station)
            return false
        }
        mes(PocketWorkshop.REFUSAL)
        return true
    }

    /** Whether [npc] is a (usable) Pocket Workshop sawmill, which works from the bank. */
    private fun linked(npc: Npc): Boolean = workshop.stationOf(npc) != null

    private suspend fun ProtectedAccess.talkToOperator(npc: Npc) {
        startDialogue(npc) {
            chatNpc(happy, "Do you want me to make some planks for you? Bring me logs and coins.")
            val yes =
                choice2(
                    "Yes, please make me some planks.",
                    true,
                    "No, thanks.",
                    false,
                    title = "Select an option",
                )
            if (!yes) {
                chatPlayer(neutral, "No, thanks.")
                return@startDialogue
            }
        }
        plankMenu(npc)
    }

    /** "How many do you wish to make?": at most the logs carried, opening on the last amount. */
    private suspend fun ProtectedAccess.plankMenu(npc: Npc) {
        val linked = linked(npc)
        val held =
            recipes.sumOf {
                val log = objTypes[it.log]
                inv.count(log) + if (linked) bank.count(log) else 0
            }
        if (held == 0) {
            startDialogue(npc) { chatNpc(neutral, NO_LOGS) }
            return
        }
        val max = if (linked) held else held.coerceIn(1, 28)
        val suggested = (lastAmount[player.accountId] ?: max).coerceIn(1, max)
        val choice =
            skillMulti(
                title = MENU_TITLE,
                options = recipes.map { it.log },
                maxQuantity = max,
                suggestedQuantity = suggested,
                labels = recipes.map { "${it.name} - ${number.format(it.cost)}gp" },
            )
        lastAmount[player.accountId] = choice.quantity
        convert(npc, recipes[choice.index], choice.quantity)
    }

    /** Plank by plank until the amount, the logs or the coins run out (tsps, as captured). */
    private suspend fun ProtectedAccess.convert(npc: Npc, recipe: PlankRecipe, amount: Int) {
        if (linked(npc)) {
            convertFromBank(npc, recipe, amount)
            return
        }
        val log = objTypes[recipe.log]
        val plank = objTypes[recipe.plank]
        val coins = objTypes[objs.coins]
        if (inv.count(log) == 0) {
            startDialogue(npc) { chatNpc(neutral, NO_LOGS) }
            return
        }
        var made = 0
        var shortOfCoins = false
        while (made < amount && inv.count(log) > 0) {
            if (inv.count(coins) < recipe.cost) {
                shortOfCoins = true
                break
            }
            if (invDel(inv, coins, recipe.cost).failure) {
                shortOfCoins = true
                break
            }
            invDel(inv, log, 1)
            invAdd(inv, plank, 1)
            made++
        }
        if (made > 0) {
            tracker.complete(player, ConstructionTasks.TASK_PLANK)
        }
        if (shortOfCoins) {
            startDialogue(npc) { chatNpc(neutral, noCoins(recipe.cost)) }
        }
    }

    /**
     * A Pocket Workshop sawmill: logs and coins come from the inventory and then the bank, and the
     * planks go to the bank (the inventory if the bank is full).
     */
    private suspend fun ProtectedAccess.convertFromBank(
        npc: Npc,
        recipe: PlankRecipe,
        amount: Int,
    ) {
        val log = objTypes[recipe.log]
        val plank = objTypes[recipe.plank]
        val coins = objTypes[objs.coins]
        var made = 0
        var shortOfCoins = false
        while (made < amount) {
            val logs =
                when {
                    inv.count(log) > 0 -> inv
                    bank.count(log) > 0 -> bank
                    else -> break
                }
            val purse =
                when {
                    inv.count(coins) >= recipe.cost -> inv
                    bank.count(coins) >= recipe.cost -> bank
                    else -> {
                        shortOfCoins = true
                        break
                    }
                }
            if (invDel(purse, coins, recipe.cost).failure) {
                shortOfCoins = true
                break
            }
            invDel(logs, log, 1)
            if (invAdd(bank, plank, 1).failure) {
                invAdd(inv, plank, 1)
            }
            made++
        }
        if (made == 0 && !shortOfCoins) {
            startDialogue(npc) { chatNpc(neutral, NO_LOGS) }
            return
        }
        if (made > 0) {
            tracker.complete(player, ConstructionTasks.TASK_PLANK)
            mes(
                "The sawmill operator sends $made ${if (made == 1) "plank" else "planks"} to your bank."
            )
        }
        if (shortOfCoins) {
            startDialogue(npc) { chatNpc(neutral, noCoins(recipe.cost)) }
        }
    }

    // ---- The estate agent ----

    private suspend fun ProtectedAccess.talkToAgent(npc: Npc) {
        var wantsStyle = false
        startDialogue(npc) {
            chatNpc(happy, "Hello. Welcome to the Gielinor Housing Agency! What can I do for you?")
            val choice =
                choice3(
                    "Can you redecorate my house please?",
                    1,
                    "Tell me about houses.",
                    2,
                    "Nothing, thanks.",
                    3,
                    title = "What would you like to say?",
                )
            when (choice) {
                1 -> {
                    chatPlayer(happy, "Can you redecorate my house please?")
                    wantsStyle = true
                }
                2 -> {
                    chatPlayer(quiz, "Tell me about houses.")
                    chatNpc(
                        happy,
                        "Your team shares one house. Go through the portal here, and enter " +
                            "building mode with a hammer, a saw and materials to build.",
                    )
                    chatNpc(
                        happy,
                        "Rooms are built through door hotspots in building mode. The sawmill " +
                            "operator next door will turn your logs into planks.",
                    )
                }
                else -> chatPlayer(neutral, "Nothing, thanks.")
            }
        }
        if (wantsStyle) {
            redecorate(npc)
        }
    }

    /** "Choose a style:" with each style the isle has, then the agent's lines (tsps captures). */
    private suspend fun ProtectedAccess.redecorate(npc: Npc) {
        val styles = houses.data.styles.filter { it.available }
        val level = player.stat(stats.construction)
        val labels =
            styles.map { style ->
                val label = "${style.name} - ${number.format(style.cost)} coins"
                if (level < style.level) "<col=$LOCKED_COLOUR>$label</col>" else label
            }
        val pick = menu("Choose a style:", hotkeys = false, choices = labels + "Cancel")
        val style = styles.getOrNull(pick) ?: return
        val owner = houses.ownerOf(player)
        val house = houses.house(owner)
        if (house.style == style.index) {
            startDialogue(npc) {
                chatNpc(neutral, "Your house is already decorated in that style.")
            }
            return
        }
        if (level < style.level) {
            startDialogue(npc) {
                chatNpc(
                    neutral,
                    "You need a Construction level of ${style.level} to have your house " +
                        "decorated in that style.",
                )
            }
            return
        }
        if (style.cost > 0 && !invTakeFee(style.cost)) {
            startDialogue(npc) {
                chatNpc(
                    neutral,
                    "Hmph. Come back when you have ${number.format(style.cost)} coins.",
                )
            }
            return
        }
        house.style = style.index
        houses.changed(owner)
        houses.rebuildRooms(owner)
        startDialogue(npc) { chatNpc(happy, "Your house has been redecorated.") }
    }

    companion object {
        const val PLANK_COST = 100
        const val OAK_COST = 250
        const val TEAK_COST = 500
        const val MAHOGANY_COST = 1500

        const val MENU_TITLE = "How many do you wish to make?"
        const val NO_LOGS = "You'll need to bring me some more logs."
        private const val LOCKED_COLOUR = "5f5f5f"

        fun noCoins(cost: Int) =
            "Those planks cost $cost coins. You don't have enough money for all of them."

        private val number: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)
    }
}
