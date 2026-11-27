package org.rsmod.content.areas.misc.isleofsouls.smokedevil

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
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varns
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.npc.vars.intVarn
import org.rsmod.api.npc.vars.typePlayerUidVarn
import org.rsmod.api.player.events.interact.HeldEquipEvents
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.dungeons.SmokeObjs
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueProgressVarps
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueThermyTasks
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.movement.MoveRestrict
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/** Who last attacked a npc, as the combat scripts set it. */
private var Npc.aggressor by typePlayerUidVarn(varns.aggressive_player)

/** When a npc last attacked, as `NpcAttacks` sets it. */
private val Npc.lastAttacked: Int by intVarn(varns.lastattack)

class ThermyRunTest {
    private object ThermyModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Thermy::class.java).`in`(Scopes.SINGLETON)
            bind(ThermyScript::class.java).`in`(Scopes.SINGLETON)
            // The accuracy formulas read weapon styles that these scripts load.
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val thermy: Thermy,
        val script: ThermyScript,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val collision: CollisionFlagMap,
        val npcRepo: NpcRepository,
        val locRepo: LocRepository,
    )

    /** alice and bob, one team, both in face masks, in a lair the boss is about to appear in. */
    private fun GameTestState.runThermyTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            ThermyModule,
            ThermyScript::class,
            LeagueKillTasks::class,
            LeagueThermyTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            NpcDeathScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 401L
            alice.observerUUID = 401L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 402L
            bob.observerUUID = 402L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            for (each in listOf(alice, bob)) {
                each.worn[Wearpos.Hat.slot] = InvObj(SmokeObjs.face_mask)
            }
            topUp(alice, bob)
            if (enter) {
                deps.thermy.enter(alice)
                deps.thermy.enter(bob)
            }
            body(deps, alice, bob)
        }

    private fun GameTestScope.topUp(vararg players: Player) {
        for (each in players) {
            each.stats[stats.hitpoints] = 99
        }
    }

    /** Advances (keeping the players alive) until [predicate] holds. */
    private fun GameTestScope.until(
        what: String,
        vararg players: Player,
        timeout: Int = 400,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(*players)
            advance()
        }
    }

    /** Waits for the boss to appear, and returns the run. */
    private fun GameTestScope.runWithBoss(deps: Deps, alice: Player, bob: Player): ThermyRun {
        val run = checkNotNull(deps.thermy.runOf(alice))
        until("the boss appears", alice, bob, timeout = 30) { run.boss != null }
        // A npc added this tick is not processed until the next.
        advance(ticks = 2)
        return run
    }

    /** Removes the lair's smoke devils for good, so only the boss fights. */
    private fun clearDevils(deps: Deps, run: ThermyRun) {
        for (devil in run.devils) {
            devil.respawnAt = Int.MAX_VALUE
            val npc = devil.npc ?: continue
            if (npc.isSlotAssigned) {
                deps.npcRepo.del(npc, Int.MAX_VALUE)
            }
        }
    }

    private fun ThermyRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    // The lair -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`entering puts the team in the lair with the boss at its spot`() =
        runThermyTest { deps, alice, bob ->
            val run = checkNotNull(deps.thermy.runOf(alice))
            assertEquals(ThermyInstance.type, run.instance.type)
            assertEquals(run.real(ThermyArena.start), alice.coords)
            assertEquals(run, deps.thermy.runOf(bob))

            runWithBoss(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            assertEquals(thermy_npcs.boss.id, boss.type.id)
            assertEquals(run.real(ThermyArena.bossSpot), boss.coords, "it waits at its spot")
            assertFalse(run.engaged)
            assertEquals(WaveState.InWave, run.state)
        }

    @Test
    fun GameTestState.`the boss has the wiki's size, hitpoints and defences`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            val type = npcTypes[thermy_npcs.boss]
            assertEquals(ThermyArena.SIZE, type.size)
            assertEquals(240, boss.baseHitpointsLvl)
            assertEquals(310, boss.baseRangedLvl)
            assertEquals(800, type.param(params.defence_magic))
            assertEquals(900, type.param(params.defence_light))
            assertEquals(900, type.param(params.defence_standard))
            assertEquals(900, type.param(params.defence_heavy))
            assertEquals(1, type.param(params.poison_immunity))
            assertEquals(MoveRestrict.PassThru, type.moveRestrict, "it walks through players")
            assertEquals(8, type.attackRange, "the wiki's attack range")
        }

    @Test
    fun GameTestState
        .`the start, the boss's spot, the devils' spots and the exit are open floor`() =
        runThermyTest { deps, alice, _ ->
            val run = checkNotNull(deps.thermy.runOf(alice))
            val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
            fun open(real: CoordGrid, size: Int, what: String) {
                for (dz in 0 until size) {
                    for (dx in 0 until size) {
                        val flags = deps.collision[real.x + dx, real.z + dz, real.level]
                        assertEquals(0, flags and blocked, "$what is blocked at +$dx,+$dz")
                    }
                }
            }
            open(run.real(ThermyArena.start), 1, "the start")
            open(run.real(ThermyArena.bossSpot), ThermyArena.SIZE, "the boss's spot")
            for (spot in ThermyArena.devilSpots) {
                open(run.real(spot), 1, "the devil at $spot")
            }
            open(ThermyArena.exit, 1, "the exit")
        }

    @Test
    fun GameTestState.`two teams get lairs of their own`() = runThermyTest { deps, alice, bob ->
        val carol = registerPlayer(player = Player().apply { username = "carol" })
        carol.uuid = 403L
        carol.observerUUID = 403L
        deps.teams.createTeam(2, "Beta")
        deps.teams.assign("carol", 2)
        deps.thermy.enter(carol)
        val first = checkNotNull(deps.thermy.runOf(alice))
        val second = checkNotNull(deps.thermy.runOf(carol))
        assertTrue(first !== second)
        assertTrue(first.instance !== second.instance)
        assertEquals(first, deps.thermy.runOf(bob))
    }

    @Test
    fun GameTestState.`the crevice inside leads back to the dungeon`() =
        runThermyTest { deps, alice, _ ->
            val run = checkNotNull(deps.thermy.runOf(alice))
            // The lair's own crevice is a map loc of the copied zones, which the test scope cannot
            // place inside an instance: a copy of it, added as a loc, runs the same handler.
            val coords = run.real(EXIT_CREVICE)
            deps.locRepo.add(
                coords,
                locTypes[thermy_locs.exit],
                duration = Int.MAX_VALUE,
                angle = LocAngle.West,
                shape = LocShape.WallStraight,
            )
            val info = checkNotNull(findLoc(coords, thermy_locs.exit)) { "the crevice is there" }
            alice.opLoc1(BoundLocInfo(info, locTypes[thermy_locs.exit]))
            advance(ticks = 8)
            assertNull(deps.thermy.runOf(alice), "alice left the lair")
            assertEquals(ThermyArena.exit, alice.coords)
        }

    @Test
    fun GameTestState.`the crevice in the dungeon needs 93 Slayer, boosts do not count`() =
        runThermyTest(enter = false) { deps, alice, _ ->
            allocZoneCollision(ENTRANCE_CREVICE)
            val crevice =
                placeMapLoc(
                    ENTRANCE_CREVICE,
                    thermy_locs.entrance,
                    LocShape.WallStraight,
                    LocAngle.East,
                )
            alice.placeAt(ThermyArena.exit)
            alice.setBaseLevel(stats.slayer, 92)
            alice.setCurrentLevel(stats.slayer, 97)
            alice.opLoc1(crevice)
            advance(ticks = 8)
            assertNull(deps.thermy.runOf(alice), "92 Slayer boosted to 97 is not enough")

            alice.setBaseLevel(stats.slayer, 93)
            alice.setCurrentLevel(stats.slayer, 93)
            alice.opLoc1(crevice)
            advance(ticks = 8)
            val run = checkNotNull(deps.thermy.runOf(alice)) { "alice is in a lair" }
            assertEquals(run.real(ThermyArena.start), alice.coords)
        }

    @Test
    fun GameTestState.`peeking counts the team in the lair`() =
        runThermyTest(enter = false) { deps, alice, bob ->
            assertEquals(0, deps.thermy.teammatesInside(alice))
            deps.thermy.enter(bob)
            assertEquals(1, deps.thermy.teammatesInside(alice))
            assertEquals(
                "You peek into the smoke. One of your team is fighting in the lair.",
                ThermyScript.peekMessage(1),
            )
            deps.thermy.enter(alice)
            assertEquals(2, deps.thermy.teammatesInside(alice))
        }

    // The smoke devils -----------------------------------------------------------------------

    @Test
    fun GameTestState.`four smoke devils live in the lair, come back, and go when it closes`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            until("the devils are in", alice, bob, timeout = 10) {
                run.devils.all { it.npc?.isSlotAssigned == true }
            }
            assertEquals(4, run.devils.size)
            for (devil in run.devils) {
                val npc = checkNotNull(devil.npc)
                assertEquals(thermy_npcs.smoke_devil.id, npc.type.id)
                assertTrue(run.instance.contains(npc.coords))
            }

            val first = checkNotNull(run.devils[0].npc)
            first.hitpoints = 0
            first.queueDeath()
            until("the devil dies", alice, bob, timeout = 20) { !first.isSlotAssigned }
            until("another takes its place", alice, bob, timeout = 400) {
                run.devils[0].npc.let { it != null && it !== first && it.isSlotAssigned }
            }

            val devils = run.devils.mapNotNull { it.npc }
            deps.thermy.leave(alice)
            deps.thermy.leave(bob)
            assertTrue(devils.none { it.isSlotAssigned }, "the lair took its devils with it")
        }

    // The fight -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`it is not aggressive and waits for someone to attack it`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            val boss = checkNotNull(run.boss)
            alice.telejump(boss.coords.translate(-5, 0))
            bob.telejump(boss.coords.translate(ThermyArena.SIZE + 4, 0))
            repeat(30) {
                advance()
                assertEquals(99, alice.hitpoints)
                assertEquals(99, bob.hitpoints)
            }
            assertFalse(run.engaged)
            assertEquals(run.real(ThermyArena.bossSpot), boss.coords)
        }

    @Test
    fun GameTestState.`once attacked it throws smoke every 2 ticks that no prayer stops`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            val boss = checkNotNull(run.boss)
            alice.telejump(boss.coords.translate(-6, 1))
            bob.telejump(run.real(ThermyArena.start))
            VarPlayerIntMapSetter.set(alice, varbits.protect_from_magic, 1)
            VarPlayerIntMapSetter.set(alice, varbits.protect_from_missiles, 1)

            boss.aggressor = alice.uid
            deps.thermy.provoked(boss)
            assertTrue(run.engaged)
            assertEquals(NpcMode.ApPlayer2, boss.mode)

            val taken = ArrayList<Int>()
            var attacks = 0
            var last = boss.lastAttacked
            repeat(120) {
                topUp(alice, bob)
                advance()
                val lost = 99 - alice.hitpoints
                if (lost > 0) taken += lost
                if (boss.lastAttacked != last) {
                    attacks++
                    last = boss.lastAttacked
                }
            }
            assertTrue(attacks in 50..61, "about one attack every 2 ticks: $attacks")
            assertTrue(taken.isNotEmpty(), "it hurts alice through her prayers")
            assertTrue(taken.all { it <= Thermy.MAX_HIT }, "nothing tops ${Thermy.MAX_HIT}: $taken")
        }

    // The smoke -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the smoke hurts and drains a player with nothing over their face`() =
        runThermyTest(enter = false) { deps, alice, bob ->
            alice.worn[Wearpos.Hat.slot] = null
            alice.stats[stats.attack] = 99
            alice.stats[stats.agility] = 99
            alice.stats[stats.prayer] = 99
            deps.thermy.breathe(alice)
            advance(ticks = 2)
            assertEquals(99 - Thermy.SMOKE_DAMAGE, alice.hitpoints)
            assertEquals(98, alice.stat(stats.attack))
            assertEquals(98, alice.stat(stats.agility))
            assertEquals(99, alice.stat(stats.prayer), "prayer is not drained")

            // A face mask, or a slayer helmet, keeps it out.
            bob.stats[stats.attack] = 99
            deps.thermy.breathe(bob)
            advance(ticks = 2)
            assertEquals(99, bob.hitpoints)
            assertEquals(99, bob.stat(stats.attack))
        }

    @Test
    fun GameTestState.`the smoke never takes the last hitpoint or more than half a stat`() =
        runThermyTest(enter = false) { deps, alice, _ ->
            alice.worn[Wearpos.Hat.slot] = null
            alice.setCurrentLevel(stats.hitpoints, 2)
            alice.setBaseLevel(stats.attack, 99)
            alice.setCurrentLevel(stats.attack, 49)
            deps.thermy.breathe(alice)
            advance(ticks = 2)
            assertEquals(1, alice.hitpoints)
            assertEquals(49, alice.stat(stats.attack), "no drain below half of 99")
            deps.thermy.breathe(alice)
            advance(ticks = 2)
            assertEquals(1, alice.hitpoints, "at 1 hitpoint it only wheezes")
            alice.stats[stats.agility] = 1
            deps.thermy.breathe(alice)
            assertEquals(1, alice.stat(stats.agility), "a level 1 stat stays at 1")
        }

    @Test
    fun GameTestState.`the lair's smoke reaches an unmasked player every few ticks`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            alice.worn[Wearpos.Hat.slot] = null
            repeat(Thermy.SMOKE_INTERVAL * 3) { advance() }
            assertTrue(alice.hitpoints <= 99 - Thermy.SMOKE_DAMAGE * 2, "${alice.hitpoints}")
            assertEquals(99, bob.hitpoints, "bob's mask keeps it out")
        }

    // Death and the tasks ----------------------------------------------------------------------

    @Test
    fun GameTestState.`killing it counts the task for the team and drops loot at its middle`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            val boss = checkNotNull(run.boss)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(thermy_npcs.boss.id to table))
            assertFalse(deps.tracker.isComplete(alice, KILL))

            boss.heroPoints(alice, 5)
            val centre = boss.coords.translate(2, 2)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILL)
            }
            assertTrue(deps.tracker.isComplete(bob, KILL), "the team's kill counts for bob too")
            assertEquals(1, objRepo.findAll(centre).toList().size, "the loot lands at its middle")
            assertEquals(WaveState.WaitingForNextWave, run.state)
            assertNotNull(deps.instances.instanceOf(alice), "alice is still in the lair")
        }

    @Test
    fun GameTestState.`after a kill the next one appears at its spot`() =
        runThermyTest { deps, alice, bob ->
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            val dead = checkNotNull(run.boss)
            dead.hitpoints = 0
            dead.queueDeath()
            until("it is back", alice, bob, timeout = 120) {
                run.state == WaveState.InWave && run.boss !== dead && run.boss != null
            }
            val back = checkNotNull(run.boss)
            assertTrue(back.isSlotAssigned)
            assertFalse(run.engaged, "the new one waits to be attacked")
            assertEquals(240, back.baseHitpointsLvl)
        }

    @Test
    fun GameTestState.`the fiftieth kill completes the first kill-count task`() =
        runThermyTest { deps, alice, bob ->
            val team = checkNotNull(deps.teams.teamOf(alice))
            val counter = LeagueProgressVarps.kill_thermy_50
            repeat(49) { deps.teams.incrementCounter(team, counter.internalNameValue, 50) }
            val run = runWithBoss(deps, alice, bob)
            clearDevils(deps, run)
            val boss = checkNotNull(run.boss)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the 50th kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILLS_50)
            }
            assertFalse(deps.tracker.isComplete(alice, KILLS_150))
        }

    @Test
    fun GameTestState.`wearing an occult necklace completes its task`() =
        runThermyTest(enter = false) { deps, alice, _ ->
            val type = objTypes[thermy_objs.occult_necklace]
            assertFalse(deps.tracker.isComplete(alice, LeagueThermyTasks.TASK_OCCULT))
            alice.worn[Wearpos.Front.slot] = InvObj(type)
            eventBus.publish(HeldEquipEvents.WearposChange(alice, Wearpos.Front, type))
            assertTrue(deps.tracker.isComplete(alice, LeagueThermyTasks.TASK_OCCULT))
        }

    private companion object {
        /** "Defeat the Thermonuclear Smoke Devil" and the isle's 50 / 150 kill counts. */
        const val KILL = 719
        const val KILLS_50 = 1873
        const val KILLS_150 = 1874

        val EXIT_CREVICE = CoordGrid(2377, 9452, 0)
        val ENTRANCE_CREVICE = CoordGrid(2378, 9452, 0)
    }
}
