package org.rsmod.content.areas.misc.isleofsouls.thieving

import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.stats
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.skills.thieving.configs.PickpocketTargets
import org.rsmod.content.skills.thieving.configs.Stalls
import org.rsmod.content.skills.thieving.configs.ThievingLocs
import org.rsmod.content.skills.thieving.scripts.Pickpocketing
import org.rsmod.content.skills.thieving.scripts.StallThieving
import org.rsmod.game.entity.Npc
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

class IsleThievingSpawnsTest {
    class Deps
    @Inject
    constructor(
        val script: IsleThievingSpawnsScript,
        val npcRepo: NpcRepository,
        val locRepo: LocRepository,
        val collision: CollisionFlagMap,
    )

    private fun GameTestState.runSpawns(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            null,
            IsleThievingSpawnsScript::class,
            Pickpocketing::class,
            StallThieving::class,
        ) { deps ->
            body(deps)
        }

    private val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC

    private fun Deps.placed(spawn: IsleThievingSpawns.Spawn): Npc =
        npcRepo.findAll(spawn.coords).single { it.type.isType(spawn.type) }

    @Test
    fun GameTestState.`every target stands on free ground and can be robbed`() = runSpawns { deps ->
        deps.script.place()
        val areas =
            listOf(
                Triple(IsleThievingSpawns.LOBBY, "man", 5),
                Triple(IsleThievingSpawns.GENERAL_STORE, "guard", 5),
                Triple(IsleThievingSpawns.WEST_RUINS, "knight", 10),
                Triple(IsleThievingSpawns.MIDDLE_RUINS, "paladin", 8),
                Triple(IsleThievingSpawns.EAST_RUINS, "hero", 6),
                Triple(IsleThievingSpawns.FARM, "master_farmer", 8),
                Triple(IsleThievingSpawns.VER_SINHAZA, "vyre", 8),
                Triple(IsleThievingSpawns.GAUNTLET_LOBBY, "elf_prifddinas", 8),
            )
        for ((spawns, key, count) in areas) {
            assertEquals(count, spawns.size, "spawns for $key")
            assertEquals(count, spawns.map { it.coords }.toSet().size, "shared tiles for $key")
        }
        val expected = areas.flatMap { (spawns, key, _) -> spawns.map { it to key } }
        assertEquals(IsleThievingSpawns.all.size, expected.size)
        for ((spawn, key) in expected) {
            val at = spawn.coords
            assertEquals(0, deps.collision[at.x, at.z, at.level] and blocked, "blocked at $at")
            val npc = deps.placed(spawn)
            assertEquals(key, PickpocketTargets.forNpc(npc.type)?.key, "target at $at")
        }
    }

    @Test
    fun GameTestState.`a vyre in Ver Sinhaza can be pickpocketed`() = runSpawns { deps ->
        deps.script.place()
        val spawn = IsleThievingSpawns.VER_SINHAZA.first()
        val vyre = deps.placed(spawn)
        player.clearInv()
        player.stats[stats.thieving] = 82
        player.stats[stats.hitpoints] = 99
        player.teleport(spawn.coords.translateX(-1))
        // A new player counts as just out of combat until the map clock has run on a little.
        advance(ticks = 12)
        val target = checkNotNull(PickpocketTargets.forNpc(vyre.type))
        when (target.opIndex(vyre.type) + 1) {
            1 -> player.opNpc1(vyre)
            2 -> player.opNpc2(vyre)
            3 -> player.opNpc3(vyre)
            4 -> player.opNpc4(vyre)
            else -> player.opNpc5(vyre)
        }
        val line = "You attempt to pick ${vyre.name}'s pocket."
        repeat(4) {
            advance()
            if (runCatching { assertMessageSent(line) }.isSuccess) return@runSpawns
        }
        assertMessageSent(line)
    }

    @Test
    fun GameTestState.`every stall stands where it was put and can be robbed`() =
        runSpawns { deps ->
            deps.script.place()
            assertEquals(15, IsleThievingSpawns.STALLS.size)
            for (spot in IsleThievingSpawns.STALLS) {
                checkNotNull(deps.locRepo.findExact(spot.coords, spot.loc)) {
                    "no stall at ${spot.coords}"
                }
                val stall = Stalls.all.firstOrNull { s -> s.locs.any { it.loc.id == spot.loc.id } }
                checkNotNull(stall) { "${spot.coords} is not a stall thieving knows" }
            }
        }

    @Test
    fun GameTestState.`the west ruins silk stall empties and refills`() = runSpawns { deps ->
        deps.script.place()
        val spot = IsleThievingSpawns.STALLS.single { it.loc.id == ThievingLocs.silkthiefstall.id }
        val loc = checkNotNull(deps.locRepo.findExact(spot.coords, spot.loc))
        player.clearInv()
        player.stats[stats.thieving] = 20
        player.teleport(spot.coords.translateX(-1))
        player.opLoc2(BoundLocInfo(loc, locTypes[spot.loc]))
        val line = "You steal a silk from the silk stall."
        var stolen = false
        repeat(6) {
            if (!stolen) {
                advance()
                stolen = runCatching { assertMessageSent(line) }.isSuccess
            }
        }
        assertMessageSent(line)
        checkNotNull(deps.locRepo.findExact(spot.coords, ThievingLocs.market)) { "not emptied" }
        advance(ticks = 60)
        checkNotNull(deps.locRepo.findExact(spot.coords, spot.loc)) { "not refilled" }
    }
}
