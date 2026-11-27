package org.rsmod.content.other.cluescrolls

import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.invs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.player.events.ClueRoll
import org.rsmod.api.player.events.ClueSource
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.events.SkillingPet
import org.rsmod.api.player.events.SkillingPetRoll
import org.rsmod.api.player.ui.IfOverlayButton
import org.rsmod.api.script.onEvent
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.content.interfaces.collectionlog.CollectionLog
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** Stands in for the Treasure Arbiter relic. */
class ArbiterStub : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<ClueEvents.Modifiers> {
            creatureFloor = 1.0 / 15
            vesselMultiplier = 10.0
            maxRolls = true
        }
    }
}

class ClueScrollsTest {
    class Deps
    @Inject
    constructor(
        val clues: ClueScrolls,
        val tables: ClueCasketTables,
        val kills: CollectionKillCounts,
        val log: CollectionLog,
        val invTypes: InvTypeList,
    )

    private fun GameTestState.runClueTest(
        vararg extra: kotlin.reflect.KClass<out PluginScript>,
        body: GameTestScope.(Deps) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            null,
            ClueScrollScript::class,
            HeldOpScript::class,
            *extra,
        ) { deps ->
            player.clearInv()
            player.clearInv(player.invMap.getOrPut(deps.invTypes[invs.bank]))
            body(deps)
        }

    /** Clicks the first option of the item in [slot] (handled at once, within the tick). */
    private fun GameTestScope.option1(slot: Int) {
        val obj = objTypes[player.inv[slot]!!]
        eventBus.publish(IfOverlayButton(player, components.inv_items, slot, obj, IfButtonOp.Op2))
    }

    private fun GameTestScope.scrollTier(deps: Deps, slot: Int): ClueTier? =
        player.inv[slot]?.let { deps.clues.scrollTier(it.id) }

    private fun GameTestScope.put(slot: Int, obj: ObjType, count: Int = 1) {
        player.inv[slot] = InvObj(obj, count)
    }

    @Test
    fun GameTestState.`every tier has clue scrolls and a full casket table`() =
        runClueTest { deps ->
            for (tier in ClueTier.entries) {
                check(deps.clues.scrolls[tier].orEmpty().isNotEmpty()) { "No $tier clue scrolls." }
                val total = deps.tables.rows(tier).sumOf { it.weight }
                check(total in 0.99..1.01) { "$tier casket rows add up to $total." }
            }
            // The beginner scroll is the cache's only one; the others have many trail steps.
            check(deps.clues.scrolls.getValue(ClueTier.Beginner).size == 1)
            check(deps.clues.scrolls.getValue(ClueTier.Easy).size > 50)
        }

    @Test
    fun GameTestState.`a scroll box gives a clue scroll only while none of the tier is held`() =
        runClueTest { deps ->
            put(0, clue_objs.box_easy, 2)
            random.next = 0 // The first easy clue scroll.

            option1(0)
            assertMessageSent("You open the scroll box and find a clue scroll.")
            check(player.count(clue_objs.box_easy) == 1) { "One box should be left." }
            check(scrollTier(deps, 1) == ClueTier.Easy) { "Expected an easy clue in slot 1." }

            option1(0)
            assertMessageSent(ClueScrolls.BOX_REFUSES)
            check(player.count(clue_objs.box_easy) == 1) { "The box should not open." }

            // A clue of the tier in the bank also counts.
            val bank = player.invMap.getOrPut(deps.invTypes[invs.bank])
            bank[0] = player.inv[1]
            player.inv[1] = null
            option1(0)
            check(player.count(clue_objs.box_easy) == 1) { "A banked clue should stop it." }
        }

    @Test
    fun GameTestState.`reading a clue scroll swaps it for the casket`() = runClueTest { deps ->
        val scroll = deps.clues.scrolls.getValue(ClueTier.Hard).first()
        put(3, scroll)

        option1(3)
        assertMessageSent("Well done, you've completed the Treasure Trail!")
        check(player.inv[3]?.id == clue_objs.casket_hard.id) { "Expected the casket in slot 3." }
    }

    @Test
    fun GameTestState.`opening a casket rolls its table and counts the clue`() =
        runClueTest { deps ->
            put(0, clue_objs.casket_easy, 2)
            random.next = 2 // Two rolls.
            random.next = 0 // Both rolls hit the first row of the easy table.
            random.next = 0
            random.next = 1 // No master clue (1 in 50).

            option1(0)
            assertMessageSent("You have completed <col=ff0000>1</col> easy Treasure Trail.")

            val first = deps.tables.rows(ClueTier.Easy).first()
            check(player.count(first.obj) == 2) { "Expected two ${first.obj.name}." }
            check(player.count(clue_objs.casket_easy) == 1) { "One casket should be left." }
            check(deps.kills.get(player, ClueVarps.easy_completed) == 1) {
                "Easy count should be 1."
            }
            check(deps.kills.get(player, ClueVarps.total_completed) == 1) { "Total should be 1." }
        }

    @Test
    fun GameTestState.`an elite casket can hold a master scroll box`() = runClueTest { deps ->
        put(0, clue_objs.casket_elite)
        random.next = 4
        repeat(4) { random.next = 0 }
        random.next = 0 // The master clue (1 in 5).

        option1(0)

        check(player.count(clue_objs.box_master) == 1) { "Expected a master scroll box." }
    }

    @Test
    fun GameTestState.`treasure arbiter rolls a casket the most times`() =
        runClueTest(ArbiterStub::class) { deps ->
            val rewards = run {
                repeat(6) { random.next = 0 } // No roll count is drawn: six rolls, then the master.
                deps.clues.rollCasket(player, ClueTier.Hard)
            }
            check(rewards.size == 6) { "Expected six rewards, got ${rewards.size}." }
        }

    @Test
    fun GameTestState.`skilling pet rolls also roll geodes, nests and bottles`() = runClueTest {
        player.stats[stats.mining] = 99
        random.next = 0 // Beginner geode: hit.
        repeat(4) { random.next = 99 } // Easy to elite: miss.

        eventBus.publish(SkillingPetRoll(player, SkillingPet.RockGolem, 741_600))

        check(player.count(clue_objs.geode_beginner) == 1) { "Expected a beginner geode." }
        assertMessageSent("<col=ef1020>You find a clue geode (beginner)!</col>")

        // Opening it gives the beginner clue scroll.
        random.next = 0
        option1(0)
        assertMessageSent("You find a clue scroll in the geode.")
        check(player.count(clue_objs.geode_beginner) == 0) { "The geode should be used up." }
    }

    @Test
    fun GameTestState.`a clue nest leaves an empty bird nest`() = runClueTest {
        put(0, clue_objs.nest_medium)
        random.next = 0

        option1(0)
        check(player.count(clue_objs.bird_nest_empty) == 1) { "Expected an empty bird nest." }
    }

    @Test
    fun GameTestState.`a pickpocket's clue roll gives a scroll box`() = runClueTest {
        random.next = 1 // 0.01 is under 1 in 50.
        eventBus.publish(ClueRoll(player, ClueTier.Easy, 50, ClueSource.Pickpocket))
        check(player.count(clue_objs.box_easy) == 1) { "Expected an easy scroll box." }

        random.next = 2 // 0.02 is not.
        eventBus.publish(ClueRoll(player, ClueTier.Easy, 50, ClueSource.Pickpocket))
        check(player.count(clue_objs.box_easy) == 1) { "Expected no second box." }
    }

    @Test
    fun GameTestState.`treasure arbiter makes an impling clue at least 1 in 15`() =
        runClueTest(ArbiterStub::class) {
            random.next = 6 // 0.06 is under 1 in 15, but not under 1 in 25.
            eventBus.publish(ClueRoll(player, ClueTier.Hard, 25, ClueSource.Impling))
            check(player.count(clue_objs.box_hard) == 1) { "Expected a hard scroll box." }
        }
}
