package org.rsmod.content.areas.misc.isleofsouls.corp

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.events.interact.HeldEquipEvents.WearposChange
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.events.interact.LocUEvents
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueCorpTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueProgressVarps
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.game.entity.Player
import org.rsmod.game.interact.InteractionPlayerOp
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

class CorpRunTest {
    private object CorpModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(CorporealBeast::class.java).`in`(Scopes.SINGLETON)
            bind(CorpScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val corp: CorporealBeast,
        val script: CorpScript,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val collision: CollisionFlagMap,
        val locRepo: LocRepository,
        val locTypes: LocTypeList,
    )

    /** alice and bob, one team, in the lair's lobby (unless [enter] is false). */
    private fun GameTestState.runCorpTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            CorpModule,
            CorpScript::class,
            SpiritShieldsScript::class,
            LeagueKillTasks::class,
            LeagueCorpTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            NpcDeathScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 601L
            alice.observerUUID = 601L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 602L
            bob.observerUUID = 602L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                deps.corp.enter(alice)
                deps.corp.enter(bob)
            }
            body(deps, alice, bob)
        }

    private fun GameTestScope.topUp(vararg players: Player) {
        for (each in players) {
            each.stats[stats.hitpoints] = 99
        }
    }

    private fun GameTestScope.until(
        what: String,
        vararg players: Player,
        timeout: Int = 400,
        predicate: () -> Boolean,
    ): Int {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(*players)
            advance()
        }
        return ticks
    }

    /** Advances a tick at a time until [player] is sent [text] (messages last one tick). */
    private fun GameTestScope.untilMessage(text: String, player: Player, timeout: Int = 12) {
        repeat(timeout) {
            if (runCatching { assertMessageSent(text, player) }.isSuccess) {
                return
            }
            topUp(player)
            advance()
        }
        assertMessageSent(text, player)
    }

    /** Waits for the Beast, and returns the run. */
    private fun GameTestScope.lair(deps: Deps, alice: Player, bob: Player): CorpRun {
        val run = checkNotNull(deps.corp.runOf(alice))
        until("the Beast appears", alice, bob, timeout = 10) { run.boss != null }
        return run
    }

    private fun CorpRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    /** A floor tile of the room, a few tiles west of the Beast. */
    private fun CorpRun.roomTile(): CoordGrid = real(CoordGrid(2985, 4256, CorpArena.LEVEL))

    // The lair --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`entering puts the team in the lobby with the Beast in its room`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            assertEquals(CorpInstance.type, run.instance.type)
            assertEquals(run.real(CorpArena.start), alice.coords)
            assertEquals(run, deps.corp.runOf(bob))
            val boss = checkNotNull(run.boss)
            assertEquals(corp_npcs.beast.id, boss.type.id)
            assertEquals(run.real(CorpArena.bossSpot), boss.coords)
            assertTrue(deps.corp.inRoom(run, boss.coords))
            assertFalse(deps.corp.inRoom(alice), "the lobby is not the room")
            assertEquals(WaveState.InWave, run.state)
            advance(ticks = 5)
            assertNull(boss.interaction, "it leaves the lobby alone")
        }

    @Test
    fun GameTestState.`the start, the room and the cave's front are open floor`() =
        runCorpTest { deps, alice, _ ->
            val run = checkNotNull(deps.corp.runOf(alice))
            val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
            for (tile in listOf(run.real(CorpArena.start), run.roomTile(), CorpCave.front)) {
                assertEquals(0, deps.collision[tile.x, tile.z, tile.level] and blocked, "$tile")
            }
        }

    @Test
    fun GameTestState.`two teams get lairs of their own`() = runCorpTest { deps, alice, bob ->
        val carol = registerPlayer(player = Player().apply { username = "carol" })
        carol.uuid = 603L
        carol.observerUUID = 603L
        deps.teams.createTeam(2, "Beta")
        deps.teams.assign("carol", 2)
        deps.corp.enter(carol)
        val first = checkNotNull(deps.corp.runOf(alice))
        val second = checkNotNull(deps.corp.runOf(carol))
        assertTrue(first.instance !== second.instance)
        assertEquals(first, deps.corp.runOf(bob))
    }

    @Test
    fun GameTestState.`leaving the last player closes the lair`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            deps.corp.leave(alice)
            deps.corp.leave(bob)
            assertNull(deps.corp.runOf(alice))
            assertEquals(CorpCave.front, alice.coords)
            assertFalse(boss.isSlotAssigned, "the lair took its Beast with it")
        }

    @Test
    fun GameTestState.`the cave stands in the Revenant Caves`() =
        runCorpTest(enter = false) { deps, _, _ ->
            deps.script.placeCave()
            val cave = findLocs(CorpCave.sw).firstOrNull { it.id == corp_locs.cave.id }
            assertNotNull(cave)
            assertEquals(LocAngle.East.id, checkNotNull(cave).angleId)
        }

    @Test
    fun GameTestState.`the passage takes you into the room and back`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            // Test worlds load no map locs: the passage (shape 10, rot 1 in the map) is placed.
            val anchor = run.real(CoordGrid(2971, 4254, CorpArena.LEVEL))
            deps.locRepo.add(
                anchor,
                deps.locTypes[corp_locs.passage],
                duration = Int.MAX_VALUE,
                angle = LocAngle.North,
                shape = LocShape.CentrepieceStraight,
            )
            val info =
                findLocs(anchor).first { it.coords == anchor && it.id == corp_locs.passage.id }
            val passage = BoundLocInfo(info, deps.locTypes[corp_locs.passage])
            alice.opLoc1(passage)
            until("alice is through", alice, bob, timeout = 20) { deps.corp.inRoom(alice) }
            assertEquals(run.real(CoordGrid(2974, 4254, CorpArena.LEVEL)).x, alice.coords.x)
            alice.opLoc1(passage)
            until("alice is back", alice, bob, timeout = 20) { !deps.corp.inRoom(alice) }
            assertEquals(run.real(CoordGrid(2970, 4254, CorpArena.LEVEL)).x, alice.coords.x)
            assertEquals(
                "You look inside the passage and see one adventurer inside the cave.",
                CorpScript.peekMessage(1),
            )
        }

    // The fight ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Beast goes for the players in its room`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            alice.teleport(run.roomTile())
            assertTrue(deps.corp.inRoom(alice))
            assertEquals(1, deps.corp.teammatesInRoom(bob))
            until("it targets alice", alice, bob, timeout = 10) {
                (boss.interaction as? InteractionPlayerOp)?.target === alice
            }
            until("it attacks", alice, bob, timeout = 10) { boss.actionDelay > mapClock.cycle }
        }

    @Test
    fun GameTestState.`standing under it gets you trampled`() = runCorpTest { deps, alice, bob ->
        val run = lair(deps, alice, bob)
        val boss = checkNotNull(run.boss)
        // It steps out from under a player, so alice keeps getting back under it.
        repeat(10) {
            if (runCatching { assertMessageSent(TRAMPLED, alice) }.isSuccess) {
                return@runCorpTest
            }
            alice.teleport(boss.coords.translate(2, 2))
            topUp(alice)
            advance()
        }
        assertMessageSent(TRAMPLED, alice)
    }

    @Test
    fun GameTestState.`with its room empty it heals 75, then 85`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            boss.hitpoints = 1000
            val start = run.timerTicks
            until("the first heal", alice, bob, timeout = 8) { boss.hitpoints >= 1075 }
            assertTrue(boss.hitpoints <= 1076, "healed to ${boss.hitpoints}")
            assertEquals(1, run.emptyHeals)
            assertTrue(run.timerTicks - start <= 7)
            val after = boss.hitpoints
            until("the second heal", alice, bob, timeout = 8) { boss.hitpoints >= after + 85 }
            assertEquals(2, run.emptyHeals)
        }

    @Test
    fun GameTestState.`hits count on the overlay until the room empties`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            alice.teleport(run.roomTile())
            deps.corp.beastHit(boss, alice, 30)
            deps.corp.beastHit(boss, alice, 25)
            assertEquals(55, deps.corp.damageOf(alice))
            assertEquals(55, alice.vars[corp_varbits.damage])
            deps.corp.beastHit(boss, bob, 10)
            assertEquals(10, deps.corp.damageOf(bob))
            alice.teleport(run.real(CorpArena.start))
            until("the empty-room heal wipes the counts", alice, bob, timeout = 8) {
                deps.corp.damageOf(alice) == 0
            }
            assertEquals(0, alice.vars[corp_varbits.damage])
            assertEquals(0, deps.corp.damageOf(bob))
        }

    @Test
    fun GameTestState.`killing it drops loot, counts the kill and it is back 50 ticks later`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(corp_npcs.beast.id to table))
            alice.teleport(run.roomTile())
            deps.corp.beastHit(boss, alice, 40)
            boss.heroPoints(alice, 5)
            val dropAt = CorpAttacks.centreOf(boss.coords)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it dies", alice, bob, timeout = 20) { run.dead }
            assertEquals(0, alice.vars[corp_varbits.damage], "the count starts again")
            assertEquals(WaveState.WaitingForNextWave, run.state)
            until("the kill counts", alice, bob, timeout = 20) {
                deps.tracker.isComplete(alice, KILL)
            }
            assertTrue(deps.tracker.isComplete(bob, KILL), "for the whole team")
            until("the loot lands", alice, bob, timeout = 20) {
                objRepo.findAll(dropAt).any { it.type == objs.bones.id }
            }
            val back =
                until("the next Beast", alice, bob, timeout = 80) {
                    run.state == WaveState.InWave && run.boss != null && !run.dead
                }
            assertTrue(back in 30..60, "back after $back ticks")
        }

    @Test
    fun GameTestState.`the fiftieth kill completes the first kill-count task`() =
        runCorpTest { deps, alice, bob ->
            val team = checkNotNull(deps.teams.teamOf(alice))
            val counter = LeagueProgressVarps.kill_corp_50
            repeat(49) { deps.teams.incrementCounter(team, counter.internalNameValue, 50) }
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            assertFalse(deps.tracker.isComplete(alice, KILLS_50))
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the 50th kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILLS_50)
            }
            assertFalse(deps.tracker.isComplete(alice, KILLS_150))
        }

    @Test
    fun GameTestState.`a dark core leeches the players beside it and goes with the Beast`() =
        runCorpTest { deps, alice, bob ->
            val run = lair(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            alice.teleport(run.roomTile())
            var tries = 0
            while (run.core == null) {
                check(tries++ < 400) { "no core came out" }
                deps.corp.beastHit(boss, null, CorporealBeast.CORE_MIN_HIT)
            }
            val core = checkNotNull(run.core)
            boss.hitpoints = 1500
            until("it lands", alice, bob, timeout = 12) { core.landed }
            assertEquals(alice.coords, core.npc.coords, "it lands on the player furthest north")
            val before = boss.hitpoints
            untilMessage("The dark core creature steals some life from you for its master.", alice)
            advance()
            assertTrue(boss.hitpoints > before, "the Beast is healed by the leech")
            boss.hitpoints = 0
            boss.queueDeath()
            until("it dies", alice, bob, timeout = 20) { run.dead }
            assertNull(run.core)
            assertFalse(core.npc.isSlotAssigned, "the core goes with it")
        }

    @Test
    fun GameTestState.`melee reach, the stomp area and the core's choice`() =
        runCorpTest(enter = false) { _, alice, bob ->
            val beast = CoordGrid(3000, 3000, 0)
            assertTrue(CorpAttacks.inMeleeRange(beast, CoordGrid(3002, 2999, 0)), "south side")
            assertTrue(CorpAttacks.inMeleeRange(beast, CoordGrid(3005, 3004, 0)), "east side")
            assertFalse(CorpAttacks.inMeleeRange(beast, CoordGrid(2999, 2999, 0)), "a corner")
            assertFalse(CorpAttacks.inMeleeRange(beast, CoordGrid(3002, 3002, 0)), "under it")
            assertTrue(CorpAttacks.underneath(beast, CoordGrid(3004, 3004, 0)))
            assertFalse(CorpAttacks.underneath(beast, CoordGrid(3005, 3004, 0)))
            assertEquals(CoordGrid(3002, 3002, 0), CorpAttacks.centreOf(beast))
            assertEquals(1, CorpAttacks.ticksFor(21))
            assertEquals(5, CorpAttacks.ticksFor(121))
            alice.teleport(CoordGrid(3200, 3210, 0))
            bob.teleport(CoordGrid(3210, 3210, 0))
            assertEquals(bob, CorporealBeast.pickCoreTarget(listOf(alice, bob)), "east breaks ties")
            bob.teleport(CoordGrid(3210, 3200, 0))
            assertEquals(alice, CorporealBeast.pickCoreTarget(listOf(alice, bob)), "north first")
        }

    // Spirit shields and tasks
    // ----------------------------------------------------------------------

    private fun GameTestScope.useOn(
        player: Player,
        first: ObjType,
        firstSlot: Int,
        second: ObjType,
        slot: Int,
    ) {
        val event = HeldUEvents.Type(objTypes[first], firstSlot, objTypes[second], slot)
        player.withProtectedAccess { eventBus.publish(this, event) }
    }

    private fun GameTestScope.wear(player: Player, slot: Wearpos, obj: InvObj) {
        player.worn[slot.slot] = obj
        eventBus.publish(WearposChange(player, slot, objTypes[obj]))
    }

    @Test
    fun GameTestState.`a holy elixir blesses a spirit shield at 85 Prayer`() =
        runCorpTest(enter = false) { _, alice, _ ->
            alice.inv[0] = InvObj(corp_objs.holy_elixir)
            alice.inv[1] = InvObj(corp_objs.spirit_shield)
            alice.setBaseLevel(stats.prayer, 84)
            alice.setCurrentLevel(stats.prayer, 99)
            useOn(alice, corp_objs.holy_elixir, 0, corp_objs.spirit_shield, 1)
            untilMessage("You need a Prayer level of 85 to bless the spirit shield.", alice)
            alice.setBaseLevel(stats.prayer, 85)
            useOn(alice, corp_objs.holy_elixir, 0, corp_objs.spirit_shield, 1)
            advance()
            assertEquals(corp_objs.blessed_spirit_shield.id, alice.inv[1]?.id)
            assertNull(alice.inv[0], "the elixir is used")
        }

    @Test
    fun GameTestState.`a sigil on an anvil makes the shield at 90 Prayer and 85 Smithing`() =
        runCorpTest(enter = false) { deps, alice, _ ->
            val anvilType =
                deps.locTypes.values.first {
                    org.rsmod.content.skills.smithing.scripts.Smithing.isAnvil(it)
                }
            val spot = alice.coords.translate(1, 0)
            val info =
                deps.locRepo.add(spot, anvilType, 500, LocAngle.West, LocShape.CentrepieceStraight)
            val anvil = BoundLocInfo(info, anvilType)
            fun useSigil() {
                val event =
                    LocUEvents.Op(anvil, anvil, anvilType, objTypes[corp_objs.spectral_sigil], 0)
                alice.withProtectedAccess { eventBus.publish(this, event) }
            }
            alice.inv[0] = InvObj(corp_objs.spectral_sigil)
            alice.inv[1] = InvObj(corp_objs.blessed_spirit_shield)
            alice.setBaseLevel(stats.prayer, 90)
            alice.setCurrentLevel(stats.prayer, 90)
            alice.setBaseLevel(stats.smithing, 80)
            alice.setCurrentLevel(stats.smithing, 80)
            useSigil()
            untilMessage("You need a hammer to attach the sigil.", alice)
            alice.inv[2] = InvObj(corp_objs.hammer)
            useSigil()
            untilMessage("You need 90 Prayer and 85 Smithing to attach the sigil.", alice)
            alice.setCurrentLevel(stats.smithing, 85)
            val xp = alice.statMap.getXP(stats.smithing)
            useSigil()
            advance()
            assertEquals(corp_objs.spectral_spirit_shield.id, alice.inv[1]?.id)
            assertNull(alice.inv[0], "the sigil is used")
            assertTrue(alice.statMap.getXP(stats.smithing) > xp, "smithing experience")
        }

    @Test
    fun GameTestState.`wearing the spirit shields completes their tasks`() =
        runCorpTest(enter = false) { deps, alice, _ ->
            assertFalse(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_BLESSED))
            wear(alice, Wearpos.LeftHand, InvObj(corp_objs.blessed_spirit_shield))
            assertTrue(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_BLESSED))
            assertFalse(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_SPECTRAL_OR_ARCANE))
            wear(alice, Wearpos.LeftHand, InvObj(corp_objs.arcane_spirit_shield))
            assertTrue(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_SPECTRAL_OR_ARCANE))
            assertFalse(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_ELYSIAN))
            wear(alice, Wearpos.LeftHand, InvObj(corp_objs.elysian_spirit_shield))
            assertTrue(deps.tracker.isComplete(alice, LeagueCorpTasks.TASK_ELYSIAN))
        }

    private companion object {
        const val KILL = 1004
        const val KILLS_50 = 1005
        const val KILLS_150 = 1006
        const val TRAMPLED = "You get trampled under the Beast's massive legs."
    }
}
