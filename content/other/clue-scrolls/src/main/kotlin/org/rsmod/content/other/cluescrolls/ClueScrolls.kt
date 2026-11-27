package org.rsmod.content.other.cluescrolls

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.config.refs.invs
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invAddOrDrop
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.startInvTransmit
import org.rsmod.api.player.ui.ifOpenMainModal
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.content.interfaces.collectionlog.CollectionLog
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * Clue scrolls without treasure trails, laid out like the game's own items so real trails can be
 * added later with little to change:
 * - Monsters, pickpockets and impling jars give a **scroll box** of the tier (stackable).
 * - Mining, woodcutting and fishing give a **geode, nest or bottle** of the tier (stackable).
 * - Opening a box, geode, nest or bottle gives a **clue scroll** of the tier, a random one of the
 *   cache's scrolls for it, but only while the player holds no clue scroll of that tier in their
 *   inventory or bank (the game's rule). A nest leaves an empty bird nest behind.
 * - Reading a clue scroll completes its trail at once and swaps it for the tier's **reward
 *   casket**.
 * - Opening a casket rolls the tier's reward table (the wiki's number of rolls), counts the clue in
 *   the collection log, and shows the reward screen.
 */
@Singleton
class ClueScrolls
@Inject
constructor(
    private val objTypes: ObjTypeList,
    private val invTypes: InvTypeList,
    private val random: GameRandom,
    private val eventBus: EventBus,
    private val objRepo: ObjRepository,
    private val tables: ClueCasketTables,
    private val log: CollectionLog,
    private val kills: CollectionKillCounts,
) {
    /**
     * Every clue scroll of each tier: the cache's items called "Clue scroll (<tier>)" that read.
     */
    val scrolls: Map<ClueTier, List<UnpackedObjType>> by lazy {
        val byName = ClueTier.entries.associateBy { "clue scroll (${it.name.lowercase()})" }
        objTypes.values
            .filter { !it.isCert && !it.isPlaceholder && it.iop.getOrNull(0) == "Read" }
            .mapNotNull { type -> byName[type.name.lowercase()]?.let { it to type } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, types) -> types.sortedBy { it.id } }
    }

    private val scrollTiers: Map<Int, ClueTier> by lazy {
        scrolls.flatMap { (tier, types) -> types.map { it.id to tier } }.toMap()
    }

    /** The tier of the clue scroll [obj], or `null` if it is not one. */
    fun scrollTier(obj: Int): ClueTier? = scrollTiers[obj]

    /** The relics' changes for [player] (see [ClueEvents.Modifiers]). */
    fun modifiers(player: Player): ClueEvents.Modifiers =
        ClueEvents.Modifiers(player).also { eventBus.publish(it) }

    /** Whether [player] holds a clue scroll of [tier] in the inventory or the bank. */
    fun hasClue(player: Player, tier: ClueTier): Boolean =
        holdsScroll(player.inv, tier) || holdsScroll(bank(player), tier)

    private fun holdsScroll(inv: Inventory, tier: ClueTier): Boolean =
        inv.objs.any { obj -> obj != null && scrollTiers[obj.id] == tier }

    private fun bank(player: Player): Inventory = player.invMap.getOrPut(invTypes[invs.bank])

    /** Gives [player] a scroll box of [tier] (on the floor if the inventory is full). */
    fun giveBox(player: Player, tier: ClueTier, count: Int = 1) {
        player.invAddOrDrop(objRepo, ClueTierObjs.of(tier).box, count)
    }

    /**
     * Opens one [container] of [tier] from [slot] (a scroll box, geode, nest or bottle) for a clue
     * scroll. Returns whether it opened.
     */
    fun openForScroll(player: Player, container: ObjType, slot: Int, tier: ClueTier): Boolean {
        if (hasClue(player, tier)) {
            player.mes(
                if (container.id == ClueTierObjs.of(tier).box.id) BOX_REFUSES
                else "You already have a ${tier.name.lowercase()} clue scroll."
            )
            return false
        }
        val nest = ClueTierObjs.of(tier).nest?.id == container.id
        // The clue scroll (and a nest's empty nest) needs room; opening the last of a stack frees
        // its slot.
        val needed = (if (nest) 2 else 1) - (if (player.inv[slot]?.count == 1) 1 else 0)
        if (player.inv.freeSpace() < needed) {
            player.mes("You don't have enough inventory space.")
            return false
        }
        if (!player.invDel(player.inv, container, 1, slot = slot).success) {
            return false
        }
        val scroll = random.pick(scrolls.getValue(tier))
        player.invAddOrDrop(objRepo, scroll, 1)
        if (nest) {
            player.invAddOrDrop(objRepo, ClueObjs.bird_nest_empty, 1)
        }
        player.mes(
            when {
                nest -> "You take a clue scroll out of the bird's nest."
                ClueTierObjs.of(tier).geode?.id == container.id ->
                    "You find a clue scroll in the geode."
                ClueTierObjs.of(tier).bottle?.id == container.id ->
                    "You find a clue scroll in the bottle."
                else -> "You open the scroll box and find a clue scroll."
            }
        )
        return true
    }

    /**
     * Reads the clue scroll [scroll] in [slot]: the trail is done and the casket takes its place.
     */
    fun read(player: Player, scroll: ObjType, slot: Int): Boolean {
        val tier = scrollTier(scroll.id) ?: return false
        if (!player.invDel(player.inv, scroll, 1, slot = slot).success) {
            return false
        }
        val casket = ClueTierObjs.of(tier).casket
        if (!player.invAdd(player.inv, casket, 1, slot = slot).success) {
            player.invAddOrDrop(objRepo, casket, 1)
        }
        player.mes("Well done, you've completed the Treasure Trail!")
        eventBus.publish(ClueEvents.TrailCompleted(player, tier))
        return true
    }

    /** The rewards one casket of [tier] gives [player] (no items are handed out). */
    fun rollCasket(player: Player, tier: ClueTier): List<ClueCasketTables.Reward> {
        val range = ClueCasketTables.rollCount(tier)
        val rolls = if (modifiers(player).maxRolls) range.last else random.of(range)
        val rewards = ArrayList<ClueCasketTables.Reward>(rolls + 1)
        repeat(rolls) { tables.roll(tier, random)?.let(rewards::add) }
        val masterOdds = MASTER_CLUE_ODDS[tier]
        if (masterOdds != null && random.of(masterOdds) == 0) {
            val box = objTypes[ClueObjs.box_master]
            rewards += ClueCasketTables.Reward(box, 1, box, 1.0 / masterOdds)
        }
        return rewards
    }

    /**
     * Opens the casket [casket] of [tier] in [slot]: rolls it, hands the items over (anything that
     * does not fit goes on the floor), logs them, counts the clue and shows the reward screen.
     */
    fun openCasket(player: Player, casket: ObjType, slot: Int, tier: ClueTier): Boolean {
        if (!player.invDel(player.inv, casket, 1, slot = slot).success) {
            return false
        }
        val rewards = merge(rollCasket(player, tier))
        for (reward in rewards) {
            player.invAddOrDrop(objRepo, reward.obj, reward.count)
            log.receive(player, reward.base.id, reward.count)
        }
        kills.add(player, ClueVarps.completed(tier))
        kills.add(player, ClueVarps.total_completed)
        val completed = kills.get(player, ClueVarps.completed(tier))
        showRewards(player, rewards)
        player.mes(
            "You have completed <col=ff0000>$completed</col> ${tier.name.lowercase()} " +
                "Treasure Trail${if (completed == 1) "" else "s"}."
        )
        eventBus.publish(ClueEvents.CasketOpened(player, tier, rewards, completed))
        return true
    }

    /** Rolls of the same item come as one stack, as on the game's reward screen. */
    private fun merge(rewards: List<ClueCasketTables.Reward>): List<ClueCasketTables.Reward> =
        rewards
            .groupBy { it.obj.id }
            .map { (_, same) ->
                val first = same.first()
                val count = same.sumOf { it.count.toLong() }.coerceAtMost(Int.MAX_VALUE.toLong())
                ClueCasketTables.Reward(first.obj, count.toInt(), first.base, first.weight)
            }

    private fun showRewards(player: Player, rewards: List<ClueCasketTables.Reward>) {
        val inv = player.invMap.getOrPut(invTypes[ClueInvs.reward])
        for (slot in inv.indices) {
            inv[slot] = null
        }
        for (reward in rewards) {
            player.invAdd(inv, reward.obj, reward.count, strict = false)
        }
        player.startInvTransmit(inv)
        player.ifOpenMainModal(ClueInterfaces.reward_screen, eventBus)
        player.ifSetEvents(ClueComponents.reward_close, -1..-1, IfEvent.Op1)
    }

    companion object {
        const val BOX_REFUSES = "The clue box refuses to open - you already have a clue."

        /**
         * The wiki: a casket of these tiers also holds a master clue (here its scroll box) with a
         * chance of 1 in this many.
         */
        val MASTER_CLUE_ODDS =
            mapOf(
                ClueTier.Easy to 50,
                ClueTier.Medium to 30,
                ClueTier.Hard to 15,
                ClueTier.Elite to 5,
            )
    }
}
