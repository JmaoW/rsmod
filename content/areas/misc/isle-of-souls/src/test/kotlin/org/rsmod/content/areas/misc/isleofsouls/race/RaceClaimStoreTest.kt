package org.rsmod.content.areas.misc.isleofsouls.race

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RaceClaimStoreTest {
    @Test
    fun `claims and counters round-trip through json`() {
        val store = RaceClaimStore()
        store.put(
            RaceClaim(
                "B07",
                1234L,
                listOf(RaceClaimant(1, "alice", "Alice"), RaceClaimant(2, "carl", "Carl")),
            )
        )
        store.addTeamCounter(1, "bossKills", 4)
        store.addPlayerCounter("alice", "slayerTasks", 2)

        val copy = RaceClaimStore.parse(store.toJson())

        assertEquals(store.all.toList(), copy.all.toList())
        assertEquals(listOf(1, 2), copy["B07"]?.teamIds)
        assertEquals(4, copy.teamCounter(1, "bossKills"))
        assertEquals(2, copy.playerCounter("alice", "slayerTasks"))
    }

    @Test
    fun `a claim naming nobody is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            RaceClaimStore.parse("""{"claims":{"S01":{"at":1,"claimants":[]}}}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RaceClaimStore.parse("""{"claims":{"S01":{"claimants":[{"team":1,"player":"a"}]}}}""")
        }
    }
}
