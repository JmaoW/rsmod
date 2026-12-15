package org.rsmod.content.areas.misc.isleofsouls.kraken

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.manager.PlayerAttackEvents
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.events.interact.HeldEquipEvents.WearposChange
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKrakenTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueProgressVarps
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

class KrakenRunTest {
    private object KrakenModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Kraken::class.java).`in`(Scopes.SINGLETON)
            bind(KrakenScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val kraken: Kraken,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val collision: CollisionFlagMap,
        val npcRepo: NpcRepository,
    )

    /** alice and bob, one team, with the Slayer level, in a pool (unless [enter] is false). */
    private fun GameTestState.runKrakenTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            KrakenModule,
            KrakenScript::class,
            KrakenItemsScript::class,
            LeagueKillTasks::class,
            LeagueKrakenTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            NpcDeathScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 501L
            alice.observerUUID = 501L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 502L
            bob.observerUUID = 502L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                deps.kraken.enter(alice)
                deps.kraken.enter(bob)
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
    private fun GameTestScope.untilMessage(text: String, player: Player, timeout: Int = 10) {
        repeat(timeout) {
            // A handler that runs at once sends it before the next tick clears the messages.
            if (runCatching { assertMessageSent(text, player) }.isSuccess) {
                return
            }
            advance()
        }
        assertMessageSent(text, player)
    }

    /** Waits for the five whirlpools, and returns the run. */
    private fun GameTestScope.pool(deps: Deps, alice: Player, bob: Player): KrakenRun {
        val run = checkNotNull(deps.kraken.runOf(alice))
        until("the whirlpools appear", alice, bob, timeout = 10) {
            run.bossWhirlpool != null && run.pools.all { it.whirlpool != null }
        }
        advance(ticks = 2)
        return run
    }

    /** Raises everything by disturbing the four tentacles and then the Kraken. */
    private fun GameTestScope.wake(deps: Deps, run: KrakenRun, alice: Player, bob: Player): Npc {
        for (pool in run.pools) {
            assertTrue(deps.kraken.disturbTentacle(alice, checkNotNull(pool.whirlpool)))
        }
        assertTrue(deps.kraken.disturbBoss(alice, checkNotNull(run.bossWhirlpool)))
        val boss = checkNotNull(run.boss)
        until("the Kraken has risen", alice, bob, timeout = 20) {
            boss.actionDelay <= mapClock.cycle
        }
        return boss
    }

    private fun KrakenRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    // The pool --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`entering puts the team in the pool with five whirlpools`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            assertEquals(KrakenInstance.type, run.instance.type)
            assertEquals(run.real(KrakenArena.start), alice.coords)
            assertEquals(run, deps.kraken.runOf(bob))
            val big = checkNotNull(run.bossWhirlpool)
            assertEquals(kraken_npcs.boss_whirlpool.id, big.type.id)
            assertEquals(run.real(KrakenArena.bossSpot), big.coords)
            for (pool in run.pools) {
                val small = checkNotNull(pool.whirlpool)
                assertEquals(kraken_npcs.tentacle_whirlpool.id, small.type.id)
                assertEquals(run.real(pool.spot), small.coords)
            }
            assertNull(run.boss)
            assertEquals(WaveState.InWave, run.state)
        }

    @Test
    fun GameTestState.`the start and the exit are open floor`() = runKrakenTest { deps, alice, _ ->
        val run = checkNotNull(deps.kraken.runOf(alice))
        val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
        val start = run.real(KrakenArena.start)
        assertEquals(0, deps.collision[start.x, start.z, start.level] and blocked)
        val exit = KrakenArena.exit
        assertEquals(0, deps.collision[exit.x, exit.z, exit.level] and blocked)
    }

    @Test
    fun GameTestState.`two teams get pools of their own`() = runKrakenTest { deps, alice, bob ->
        val carol = registerPlayer(player = Player().apply { username = "carol" })
        carol.uuid = 503L
        carol.observerUUID = 503L
        deps.teams.createTeam(2, "Beta")
        deps.teams.assign("carol", 2)
        deps.kraken.enter(carol)
        val first = checkNotNull(deps.kraken.runOf(alice))
        val second = checkNotNull(deps.kraken.runOf(carol))
        assertTrue(first !== second)
        assertTrue(first.instance !== second.instance)
        assertEquals(first, deps.kraken.runOf(bob))
        assertEquals(2, deps.kraken.teammatesInside(alice))
        assertEquals(1, deps.kraken.teammatesInside(carol))
    }

    @Test
    fun GameTestState.`the crevice needs 87 Slayer, boosts do not count`() =
        runKrakenTest(enter = false) { deps, alice, _ ->
            alice.setBaseLevel(stats.slayer, 86)
            alice.setCurrentLevel(stats.slayer, 95)
            assertFalse(KrakenScript.canFace(alice))
            alice.setBaseLevel(stats.slayer, 87)
            alice.setCurrentLevel(stats.slayer, 87)
            assertTrue(KrakenScript.canFace(alice))
            assertEquals(0, deps.kraken.teammatesInside(alice))
            assertEquals(
                "You peek through the crevice. One of your team is in the pool.",
                KrakenScript.peekMessage(1),
            )
        }

    @Test
    fun GameTestState.`leaving the last player closes the pool`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val npcs = run.allNpcs()
            assertEquals(5, npcs.size)
            deps.kraken.leave(alice)
            deps.kraken.leave(bob)
            assertNull(deps.kraken.runOf(alice))
            assertEquals(KrakenArena.exit, alice.coords)
            assertTrue(npcs.none { it.isSlotAssigned }, "the pool took its whirlpools with it")
        }

    // Waking it -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Kraken only rises once all four tentacles are up`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val big = checkNotNull(run.bossWhirlpool)
            assertFalse(deps.kraken.disturbBoss(alice, big), "nothing happens yet")
            for (pool in run.pools.dropLast(1)) {
                assertTrue(deps.kraken.disturbTentacle(alice, checkNotNull(pool.whirlpool)))
                val tentacle = checkNotNull(pool.tentacle)
                assertEquals(kraken_npcs.tentacle.id, tentacle.type.id)
                assertNull(pool.whirlpool)
            }
            assertFalse(deps.kraken.disturbBoss(alice, big), "one tentacle still sleeps")
            val last = run.pools.last()
            assertTrue(deps.kraken.disturbTentacle(alice, checkNotNull(last.whirlpool)))
            assertTrue(deps.kraken.disturbBoss(alice, big))
            val boss = checkNotNull(run.boss)
            assertEquals(kraken_npcs.boss.id, boss.type.id)
            assertEquals(run.real(KrakenArena.bossSpot), boss.coords)
            assertNull(run.bossWhirlpool)
            assertFalse(big.isSlotAssigned, "the whirlpool is gone")
        }

    @Test
    fun GameTestState.`an explosive from 3 tiles raises the tentacles in 8 ticks, it in 10`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val big = checkNotNull(run.bossWhirlpool)
            val thrown = mapClock.cycle
            assertEquals(Kraken.Throw.Thrown, deps.kraken.throwExplosive(alice, big, 3))
            // In the game the throw is handled during a tick: the test throws between two ticks,
            // so it counts one tick more before the tentacles than a player would see.
            assertEquals(8, run.tentaclesWakeAt - thrown, "tentacles")
            assertEquals(10, run.bossWakeAt - thrown, "the Kraken")
            assertEquals(Kraken.Throw.AlreadyWaking, deps.kraken.throwExplosive(alice, big, 3))
            assertFalse(deps.kraken.disturbBoss(alice, big), "no disturbing while it wakes")
            val tentacles =
                until("the tentacles rise", alice, bob, timeout = 20) {
                    run.pools.all { it.tentacle != null }
                }
            assertNull(run.boss, "the Kraken is still asleep")
            val boss = until("the Kraken rises", alice, bob, timeout = 20) { run.boss != null }
            assertEquals(9, tentacles, "tentacles, counted from between two ticks")
            assertEquals(2, boss, "the Kraken two ticks after them")
        }

    @Test
    fun GameTestState.`the explosive's flight follows the captures`() =
        runKrakenTest(enter = false) { _, _, _ ->
            assertEquals(6, Kraken.explosiveLandTicks(3))
            assertEquals(151, Kraken.explosiveEndCycle(3))
            assertEquals(3, Kraken.explosiveLandTicks(1))
            assertEquals(14, Kraken.explosiveLandTicks(10))
        }

    @Test
    fun GameTestState.`leaving before the tentacles rise calls the wake off`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val big = checkNotNull(run.bossWhirlpool)
            assertEquals(Kraken.Throw.Thrown, deps.kraken.throwExplosive(alice, big, 3))
            deps.kraken.leave(alice)
            repeat(15) {
                topUp(bob)
                advance()
            }
            assertTrue(run.pools.all { it.tentacle == null && it.whirlpool != null })
            assertNull(run.boss)
            assertFalse(run.waking)
        }

    // The fight -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Kraken and its tentacles have the wiki's stats and never move`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            val type = npcTypes[kraken_npcs.boss]
            assertEquals(4, type.size)
            assertEquals(255, boss.baseHitpointsLvl)
            assertEquals(130, type.param(params.defence_magic))
            assertEquals(300, type.param(params.defence_standard))
            assertEquals(20, type.attackRange, "it reaches the whole pool")
            val spot = boss.coords
            repeat(12) {
                topUp(alice, bob)
                advance()
            }
            assertEquals(spot, boss.coords)
        }

    @Test
    fun GameTestState.`once up they cast at the team every 4 ticks`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            wake(deps, run, alice, bob)
            val lost = ArrayList<Int>()
            repeat(40) {
                topUp(alice, bob)
                advance()
                lost += (99 - alice.hitpoints) + (99 - bob.hitpoints)
            }
            assertTrue(lost.any { it > 0 }, "the pool hurts")
            assertTrue(
                lost.all { it <= Kraken.BOSS_MAX_HIT + 4 * Kraken.TENTACLE_MAX_HIT },
                "$lost",
            )
        }

    @Test
    fun GameTestState.`ranged deals a seventh, melee nothing`() =
        runKrakenTest { deps, alice, bob ->
            assertEquals(0, KrakenScript.rangedDamage(0))
            assertEquals(1, KrakenScript.rangedDamage(1))
            assertEquals(1, KrakenScript.rangedDamage(13))
            assertEquals(2, KrakenScript.rangedDamage(14))
            assertEquals(10, KrakenScript.rangedDamage(70))

            val run = pool(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.hitpoints = 200
            boss.queueHit(alice, 1, HitType.Ranged, 70)
            advance(ticks = 2)
            assertEquals(190, boss.hitpoints)
            boss.queueHit(alice, 1, HitType.Melee, 50)
            untilMessage(KrakenScript.MELEE_MESSAGE, alice)
            advance()
            assertEquals(190, boss.hitpoints)
            boss.queueHit(alice, 1, HitType.Magic, 30)
            advance(ticks = 2)
            assertEquals(160, boss.hitpoints)
        }

    @Test
    fun GameTestState.`a tentacle killed while the Kraken sleeps comes back alone`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val pool = run.pools.first()
            deps.kraken.disturbTentacle(alice, checkNotNull(pool.whirlpool))
            val tentacle = checkNotNull(pool.tentacle)
            until("it has risen", alice, bob, timeout = 10) {
                tentacle.actionDelay <= mapClock.cycle
            }
            tentacle.hitpoints = 0
            tentacle.queueDeath()
            until("it dies", alice, bob, timeout = 20) { pool.tentacle == null }
            assertTrue(pool.returnAt > 0)
            until("its whirlpool is back", alice, bob, timeout = 200) { pool.whirlpool != null }
            assertTrue(run.pools.drop(1).all { it.whirlpool != null }, "the others never left")
        }

    @Test
    fun GameTestState.`a tentacle killed while the Kraken is up stays dead`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            wake(deps, run, alice, bob)
            val pool = run.pools.first()
            val tentacle = checkNotNull(pool.tentacle)
            tentacle.hitpoints = 0
            tentacle.queueDeath()
            until("it dies", alice, bob, timeout = 20) { pool.tentacle == null }
            repeat(60) {
                topUp(alice, bob)
                advance()
            }
            assertNull(pool.whirlpool)
            assertNull(pool.tentacle)
        }

    // Death, drops and tasks -------------------------------------------------------------------

    @Test
    fun GameTestState.`killing it drops loot under the hero and all five come back together`() =
        runKrakenTest { deps, alice, bob ->
            val run = pool(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(kraken_npcs.boss.id to table))
            val tentacles = run.pools.mapNotNull { it.tentacle }
            boss.heroPoints(alice, 5)
            val at = alice.coords
            boss.hitpoints = 0
            boss.queueDeath()
            until("it dies", alice, bob, timeout = 20) { run.dead }
            assertEquals(WaveState.WaitingForNextWave, run.state)
            assertTrue(tentacles.none { it.isSlotAssigned }, "the tentacles went with it")
            val back =
                until("the whirlpools are back", alice, bob, timeout = 40) {
                    run.state == WaveState.InWave &&
                        run.bossWhirlpool != null &&
                        run.pools.all { it.whirlpool != null }
                }
            assertTrue(back in 9..15, "back after $back ticks")
            until("the loot lands", alice, bob, timeout = 20) {
                objRepo.findAll(at).any { it.type == objs.bones.id }
            }
            assertNotNull(deps.instances.instanceOf(alice), "alice is still in the pool")
        }

    @Test
    fun GameTestState.`the fiftieth kill completes the first kill-count task`() =
        runKrakenTest { deps, alice, bob ->
            val team = checkNotNull(deps.teams.teamOf(alice))
            val counter = LeagueProgressVarps.kill_kraken_50
            repeat(49) { deps.teams.incrementCounter(team, counter.internalNameValue, 50) }
            val run = pool(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            assertFalse(deps.tracker.isComplete(alice, KILLS_50))
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the 50th kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILLS_50)
            }
            assertTrue(deps.tracker.isComplete(bob, KILLS_50), "for the whole team")
            assertFalse(deps.tracker.isComplete(alice, KILLS_150))
        }

    // The items ---------------------------------------------------------------------------------

    private fun GameTestScope.wear(player: Player, slot: Wearpos, obj: InvObj) {
        player.worn[slot.slot] = obj
        eventBus.publish(WearposChange(player, slot, objTypes[obj]))
    }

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

    @Test
    fun GameTestState.`wearing a trident and an abyssal tentacle completes their tasks`() =
        runKrakenTest(enter = false) { deps, alice, _ ->
            assertFalse(deps.tracker.isComplete(alice, LeagueKrakenTasks.TASK_TRIDENT))
            wear(alice, Wearpos.RightHand, InvObj(kraken_objs.trident_uncharged))
            assertTrue(deps.tracker.isComplete(alice, LeagueKrakenTasks.TASK_TRIDENT))
            assertFalse(deps.tracker.isComplete(alice, LeagueKrakenTasks.TASK_TENTACLE))
            wear(alice, Wearpos.RightHand, InvObj(kraken_objs.abyssal_tentacle))
            assertTrue(deps.tracker.isComplete(alice, LeagueKrakenTasks.TASK_TENTACLE))
        }

    @Test
    fun GameTestState.`a magic fang and a chisel make a toxic trident at 59 Crafting`() =
        runKrakenTest(enter = false) { deps, alice, _ ->
            alice.inv[0] = InvObj(kraken_objs.magic_fang)
            alice.inv[1] = InvObj(kraken_objs.trident_uncharged)
            alice.setBaseLevel(stats.crafting, 58)
            alice.setCurrentLevel(stats.crafting, 58)
            alice.inv[2] = InvObj(kraken_objs.chisel)
            useOn(alice, kraken_objs.magic_fang, 0, kraken_objs.trident_uncharged, 1)
            untilMessage("You need a Crafting level of 59 to attach the fang.", alice)
            alice.setBaseLevel(stats.crafting, 59)
            alice.setCurrentLevel(stats.crafting, 59)
            alice.inv[2] = null
            useOn(alice, kraken_objs.magic_fang, 0, kraken_objs.trident_uncharged, 1)
            untilMessage("You need a chisel to attach the fang.", alice)
            alice.inv[2] = InvObj(kraken_objs.chisel)
            useOn(alice, kraken_objs.magic_fang, 0, kraken_objs.trident_uncharged, 1)
            advance()
            assertEquals(kraken_objs.toxic_trident_uncharged.id, alice.inv[1]?.id)
            assertNull(alice.inv[0], "the fang is used")
            assertTrue(deps.tracker.isComplete(alice, KrakenItemsScript.TASK_TOXIC_TRIDENT))
        }

    @Test
    fun GameTestState.`the abyssal tentacle wears out after 10,000 attacks`() =
        runKrakenTest(enter = false) { _, alice, _ ->
            val used = KrakenItemsScript.TENTACLE_ATTACKS - 2
            val tentacle =
                InvObj(
                    kraken_objs.abyssal_tentacle,
                    1,
                    0.withBits(varobjs.charges_16383.bits, used),
                )
            alice.worn[Wearpos.RightHand.slot] = tentacle
            assertEquals(2, KrakenItemsScript.attacksLeft(tentacle))
            val target = alice
            eventBus.publish(PlayerAttackEvents.Hit(alice, target, HitType.Melee, 5, null))
            val worn = checkNotNull(alice.worn[Wearpos.RightHand.slot])
            assertEquals(used + 1, worn.vars.getBits(varobjs.charges_16383.bits))
            eventBus.publish(PlayerAttackEvents.Hit(alice, target, HitType.Ranged, 5, null))
            assertNotNull(alice.worn[Wearpos.RightHand.slot], "only melee wears it")
            eventBus.publish(PlayerAttackEvents.Hit(alice, target, HitType.Melee, 0, null))
            assertNull(alice.worn[Wearpos.RightHand.slot])
            assertEquals(1, alice.inv.count(kraken_objs.kraken_tentacle))
        }

    private fun tentacleWith(left: Int): InvObj =
        KrakenItemsScript.withAttacksLeft(InvObj(kraken_objs.abyssal_tentacle), left)

    @Test
    fun GameTestState.`two abyssal tentacles combine their attacks up to 20,000`() =
        runKrakenTest(enter = false) { _, alice, _ ->
            alice.inv[0] = tentacleWith(9_000)
            alice.inv[1] = tentacleWith(6_500)
            useOn(alice, kraken_objs.abyssal_tentacle, 0, kraken_objs.abyssal_tentacle, 1)
            advance()
            alice.resumePauseButton(components.chatmenu_pbutton, 1)
            untilMessage(
                "You combine the tentacles. Your abyssal tentacle can perform 15,500 more attacks.",
                alice,
            )
            assertNull(alice.inv[0], "the tentacle used is destroyed")
            val combined = checkNotNull(alice.inv[1])
            assertEquals(15_500, KrakenItemsScript.attacksLeft(combined))

            // Its extra attacks go first, and it still wears out at the end.
            alice.worn[Wearpos.RightHand.slot] = tentacleWith(10_001)
            val target = alice
            eventBus.publish(PlayerAttackEvents.Hit(alice, target, HitType.Melee, 5, null))
            val worn = checkNotNull(alice.worn[Wearpos.RightHand.slot])
            assertEquals(10_000, KrakenItemsScript.attacksLeft(worn))
            assertEquals(0, worn.vars.getBits(varobjs.charges_16383.bits))
        }

    @Test
    fun GameTestState.`tentacles that would pass 20,000 attacks are not combined`() =
        runKrakenTest(enter = false) { _, alice, _ ->
            alice.inv[0] = tentacleWith(12_000)
            alice.inv[1] = tentacleWith(9_000)
            useOn(alice, kraken_objs.abyssal_tentacle, 0, kraken_objs.abyssal_tentacle, 1)
            untilMessage(
                "Those tentacles have 21,000 attacks between them; a tentacle can hold at most " +
                    "20,000.",
                alice,
            )
            assertNotNull(alice.inv[0])
            assertEquals(12_000, KrakenItemsScript.attacksLeft(checkNotNull(alice.inv[0])))
        }

    private companion object {
        /** The isle's 50 / 150 Kraken kill counts. */
        const val KILLS_50 = 728
        const val KILLS_150 = 729
    }
}
