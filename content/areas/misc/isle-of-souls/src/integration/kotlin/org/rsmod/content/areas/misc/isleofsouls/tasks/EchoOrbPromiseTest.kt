package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.invs
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invDel
import org.rsmod.api.testing.GameTestState
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_objs
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.npc.UnpackedNpcType

class EchoOrbPromiseTest {
    class Deps
    @Inject
    constructor(val eventBus: EventBus, val kills: CollectionKillCounts, val invTypes: InvTypeList)

    private fun Deps.promised(player: Player, type: UnpackedNpcType, orbId: Int): Boolean {
        val event = NpcDropEvents.Modify(Npc(type, player.coords), player)
        eventBus.publish(event)
        return event.guaranteed.any { it.obj.id == orbId }
    }

    @Test
    fun GameTestState.`every orb boss has a kill count the promise can read`() =
        runInjectedGameTest(Deps::class, null, EchoOrbPromiseScript::class) { deps ->
            for (promise in EchoOrbPromises.ALL) {
                val type = npcTypes[promise.npc()]
                assertTrue(deps.kills.addKill(player, type.name), "no kill count for ${type.name}")
            }
        }

    @Test
    fun GameTestState.`the 10th kill and later promise the orb to a player who has none`() =
        runInjectedGameTest(Deps::class, null, EchoOrbPromiseScript::class) { deps ->
            val type = npcTypes[cerberus_npcs.boss]
            val orb = cerberus_objs.echo_orb
            repeat(EchoOrbPromises.PROMISED_KILL - 1) { deps.kills.addKill(player, type.name) }
            assertEquals(false, deps.promised(player, type, orb.id), "not before the 10th kill")

            deps.kills.addKill(player, type.name)
            assertEquals(true, deps.promised(player, type, orb.id), "the 10th kill")
            deps.kills.addKill(player, type.name)
            assertEquals(true, deps.promised(player, type, orb.id), "still none: the 11th too")

            player.invAdd(player.inv, orb, 1)
            assertEquals(false, deps.promised(player, type, orb.id), "one in the pack")
            player.invDel(player.inv, orb, 1)

            val bank = player.invMap.getOrPut(deps.invTypes[invs.bank])
            player.invAdd(bank, orb, 1)
            assertEquals(false, deps.promised(player, type, orb.id), "one in the bank")
        }
}
