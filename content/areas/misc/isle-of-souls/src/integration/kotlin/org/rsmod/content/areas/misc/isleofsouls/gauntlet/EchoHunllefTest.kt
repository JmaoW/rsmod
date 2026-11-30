package org.rsmod.content.areas.misc.isleofsouls.gauntlet

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.other.special.attacks.support.SpecialPlayerEvents
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NoopNpcInfo
import org.rsmod.game.entity.npc.NpcInfoProtocol
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Corrupted Hunllef (Echo): the way in with the orb (from either entrance), the recorded kit,
 * the closed maze, its looks and hitpoints, its arrival, the triple prayer and the crystal dagger,
 * the marks, the route and summoned tornadoes, the attack cycle, its hits, the prayer inversion,
 * the floor, its kill, death pose and chest extras.
 */
class EchoHunllefTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(Gauntlet::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val gauntlet: Gauntlet,
        val teams: LeagueTeams,
        val collision: CollisionFlagMap,
        val hunllef: GauntletHunllef,
        val rewards: GauntletRewards,
    )

    private fun GameTestScope.templates(deps: Deps) {
        val collision = deps.collision
        val origins = ArrayList<Pair<Int, Int>>()
        for (offset in listOf(0, 8)) {
            for (chunkX in listOf(232, 234, 236)) {
                for (chunkZ in listOf(704, 706, 708, 710)) {
                    origins += (chunkX + offset) to chunkZ
                }
            }
            origins += (238 + offset) to 708
            origins += (238 + offset) to 710
        }
        for ((chunkX, chunkZ) in origins) {
            for (level in 0..3) {
                for (x in 0 until 2) {
                    for (z in 0 until 2) {
                        collision.allocateIfAbsent((chunkX + x) * 8, (chunkZ + z) * 8, level)
                    }
                }
            }
        }
        for (x in 2..13) {
            for (z in 2..13) {
                placeMapLoc(
                    org.rsmod.map.CoordGrid((238 + 8) * 8 + x, 710 * 8 + z, 1),
                    gauntlet_locs.floor_hm,
                )
            }
        }
        collision.allocateIfAbsent(Gauntlet.LOBBY.x, Gauntlet.LOBBY.z, Gauntlet.LOBBY.level)
    }

    /** alice (carrying an orb) and bob are teammates, briefed, with a Gauntlet completion. */
    private fun GameTestState.runEchoTest(
        pick: (Int) -> Int = { 0 },
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            GauntletScript::class,
            GauntletCombatScript::class,
            GauntletHunllefScript::class,
            PlayerHitScript::class,
            NpcHitScript::class,
        ) { deps ->
            templates(deps)
            deps.gauntlet.pick = pick
            val alice = player
            alice.username = "alice"
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            for (p in listOf(alice, bob)) {
                VarPlayerIntMapSetter.set(p, gauntlet_varps.bryn, 1)
                VarPlayerIntMapSetter.set(p, gauntlet_varps.done, 1)
                p.stats[stats.hitpoints] = 99
                p.stats[stats.prayer] = 99
            }
            alice.invAdd(alice.inv, echo_hunllef_objs.orb, 1)
            body(deps, alice, bob)
        }

    private fun GameTestScope.enterEcho(deps: Deps, alice: Player, bob: Player): GauntletRun {
        assertEquals(
            GauntletEntry.Entered,
            deps.gauntlet.enter(alice, GauntletMode.Corrupted, true),
        )
        assertEquals(GauntletEntry.Entered, deps.gauntlet.enter(bob, GauntletMode.Corrupted))
        return checkNotNull(deps.gauntlet.runOf(alice))
    }

    /** Both in, the fight begun, standing on tiles no route tornado walks over. */
    private fun GameTestScope.startEcho(deps: Deps, alice: Player, bob: Player): GauntletRun {
        val run = enterEcho(deps, alice, bob)
        deps.gauntlet.startBossPhase(run, forced = false)
        alice.coords = deps.hunllef.arenaTile(run, 2, 5)
        bob.coords = deps.hunllef.arenaTile(run, 2, 7)
        return run
    }

    /** Keeps the fight to its attacks: no summons, no floor. */
    private fun quiet(fight: HunllefFight) {
        checkNotNull(fight.echo).nextSummon = Int.MAX_VALUE
        fight.nextPattern = Int.MAX_VALUE
    }

    private fun Player.count(type: ObjType): Int = inv.objs.count { it?.id == type.id }

    /** One tick, the players kept alive. */
    private fun GameTestScope.tick(vararg players: Player) {
        advance()
        for (p in players) p.stats[stats.hitpoints] = 99
    }

    // The way in --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the orb takes the team into an echo run with the recorded kit`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            assertTrue(run.echo)
            assertTrue(deps.gauntlet.runOf(bob) === run, "the partner joins the echo run")
            val items = GauntletCorruptedItems
            val food = GauntletShared.food
            val potion = echo_hunllef_objs.egniol_4
            for (p in listOf(alice, bob)) {
                assertEquals(items.helm.last().id, p.worn[Wearpos.Hat.slot]?.id)
                assertEquals(items.body.last().id, p.worn[Wearpos.Torso.slot]?.id)
                assertEquals(items.legs.last().id, p.worn[Wearpos.Legs.slot]?.id)
                assertEquals(items.halberd.last().id, p.worn[Wearpos.RightHand.slot]?.id)
                assertEquals(14, p.count(food))
                assertEquals(2, p.count(potion))
                assertEquals(0, p.count(items.axe), "no tools")
            }
            // Bob's pack, in the recorded order (alice's starts with her orb).
            val expected =
                listOf(items.bow.last(), food, food, potion, items.staff.last(), food, food) +
                    listOf(potion, echo_hunllef_objs.dagger) +
                    List(10) { food }
            assertEquals(expected.map { it.id }, bob.inv.objs.filterNotNull().map { it.id })
            assertEquals(1, alice.count(echo_hunllef_objs.orb), "the orb is not used up")
        }

    @Test
    fun GameTestState.`a partner may join the echo run from the normal entrance`() =
        runEchoTest { deps, alice, bob ->
            assertEquals(
                GauntletEntry.Entered,
                deps.gauntlet.enter(alice, GauntletMode.Corrupted, true),
            )
            assertEquals(GauntletEntry.Entered, deps.gauntlet.enter(bob, GauntletMode.Regular))
            assertTrue(deps.gauntlet.runOf(bob) === deps.gauntlet.runOf(alice))
        }

    @Test
    fun GameTestState.`there is no preparation clock in an echo run`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            repeat(10) { advance() }
            assertEquals(GauntletMode.Corrupted.prepTicks, run.prepLeft)
            assertEquals(GauntletStage.Prep, run.stage)
        }

    @Test
    fun GameTestState.`leaving takes the kit but not the orb`() = runEchoTest { deps, alice, bob ->
        enterEcho(deps, alice, bob)
        deps.gauntlet.leave(alice, GauntletExit.Exit)
        assertEquals(1, alice.count(echo_hunllef_objs.orb))
        assertEquals(1, alice.inv.occupiedSpace())
        assertTrue(alice.worn.isEmpty())
    }

    @Test
    fun GameTestState.`an orb may be carried into the normal Corrupted Gauntlet`() =
        runEchoTest { deps, alice, _ ->
            assertEquals(GauntletEntry.Entered, deps.gauntlet.enter(alice, GauntletMode.Corrupted))
            val run = checkNotNull(deps.gauntlet.runOf(alice))
            assertFalse(run.echo)
            assertNull(checkNotNull(run.hunllef).echo)
            assertEquals(1, alice.count(echo_hunllef_objs.orb))
        }

    // Its looks, arrival and prayers ------------------------------------------------------------

    @Test
    fun GameTestState.`it has the Echo's model and name and 1100 hitpoints`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            assertNotNull(fight.echo)
            assertEquals(1100, fight.npc.hitpoints)
            assertEquals(1100, fight.maxHitpoints)
            assertEquals(EchoHunllefLook.MODELS, fight.npc.bodyModels)
            assertEquals(EchoHunllefLook.NAME, fight.npc.nameOverride)
            assertEquals(EchoHunllefLook.COMBAT_LEVEL, fight.npc.combatLevelOverride)
            deps.hunllef.dressDeath(run)
            assertEquals(EchoHunllefLook.DEATH_MODELS, fight.npc.bodyModels)
        }

    @Test
    fun GameTestState.`5 ticks after the arrival it prays and the first route tornado comes`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val echo = checkNotNull(fight.echo)
            advance(EchoHunllef.TRIPLE_PRAYER_TICK - 1)
            assertFalse(echo.triple)
            assertTrue(echo.route.isEmpty())
            advance()
            assertTrue(echo.triple)
            val tornado = echo.route.single()
            assertEquals(gauntlet_npcs.tornado.id, tornado.npc.type.id, "the normal type")
            assertEquals(EchoHunllef.FIRST_ROUTE_STEP, tornado.step)
            assertEquals(deps.hunllef.arenaTile(run, 0, 1), tornado.npc.coords)
            // It walks before the fight begins.
            advance(3)
            assertEquals(EchoHunllef.FIRST_ROUTE_STEP + 3, tornado.step)
            assertEquals(deps.hunllef.arenaTile(run, 0, 4), tornado.npc.coords)
        }

    @Test
    fun GameTestState.`the dagger takes its prayer down until the next attack`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val icons = ArrayList<Int>()
            fight.npc.infoProtocol =
                object : NpcInfoProtocol by NoopNpcInfo {
                    override fun setHeadIcon(slot: Int, graphic: Int, index: Int) {
                        icons += index
                    }
                }
            advance(EchoHunllef.TRIPLE_PRAYER_TICK)
            for (style in HunllefStyle.entries) {
                repeat(GauntletHunllef.OFF_PRAYER_HITS_PER_SWITCH) {
                    assertTrue(deps.hunllef.onHit(run, style), "$style through the triple prayer")
                }
            }
            eventBus.publish(SpecialPlayerEvents.PrayerPierced(alice, fight.npc))
            val echo = checkNotNull(fight.echo)
            assertFalse(echo.triple)
            assertTrue(echo.pierced)
            // The special's own two hits, queued with it, meet no prayer.
            val before = fight.protecting
            assertFalse(deps.hunllef.onHit(run, before))
            assertFalse(deps.hunllef.onHit(run, before))
            assertEquals(before, fight.protecting)
            advance()
            // The next attack: it prays against that style, and the hit does nothing.
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Magic))
            assertEquals(HunllefStyle.Magic, fight.protecting)
            assertFalse(echo.pierced)
            assertFalse(deps.hunllef.onHit(run, HunllefStyle.Ranged))
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Magic))
            assertEquals(listOf(EchoHunllef.TRIPLE_ICON, -1, HunllefStyle.Magic.ordinal), icons)
        }

    @Test
    fun GameTestState.`at each mark it prays all three again and route tornadoes join`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val echo = checkNotNull(fight.echo)
            quiet(fight)
            advance(EchoHunllef.TRIPLE_PRAYER_TICK)
            assertEquals(1, echo.route.size, "one from the start")
            assertTrue(echo.triple)

            // Never broken, past 75%: at the next attack it prays again all the same.
            fight.npc.hitpoints = 825
            advance()
            assertEquals(0, echo.marksPassed, "nothing until a player attacks")
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Ranged))
            assertEquals(1, echo.marksPassed)
            assertEquals(fight.ticks + EchoHunllef.REPRAY_ATTACK_TICKS, fight.nextAttack)
            assertEquals(1, echo.route.size, "a tick later")
            advance()
            assertEquals(2, echo.route.size)

            // Broken, then past two marks at once: both count, one tornado a tick.
            deps.hunllef.pierce(run)
            assertFalse(echo.triple)
            fight.npc.hitpoints = 200
            advance()
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Magic))
            assertTrue(echo.triple)
            assertEquals(3, echo.marksPassed)
            advance()
            assertEquals(3, echo.route.size)
            advance()
            assertEquals(4, echo.route.size)
            val first = echo.route.first().step
            val size = EchoHunllef.ROUTE.size
            assertEquals(
                listOf(44, 66, 22),
                echo.route.drop(1).map { Math.floorMod(it.step - first, size) },
            )
        }

    // Tornadoes ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`a route tornado hurts a player who ended the tick on its tile`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            quiet(fight)
            fight.nextAttack = Int.MAX_VALUE
            advance(EchoHunllef.TRIPLE_PRAYER_TICK)
            val tornado = checkNotNull(fight.echo).route.single()
            // Where it steps to next tick: alice ends that tick on it, and is hurt the next.
            val (nx, nz) = EchoHunllef.ROUTE[tornado.step + 1]
            alice.coords = deps.hunllef.arenaTile(run, nx, nz)
            VarPlayerIntMapSetter.set(alice, varbits.protect_from_missiles, 1)
            advance()
            assertEquals(99, alice.hitpoints)
            advance(2)
            val lost = 99 - alice.hitpoints
            assertTrue(
                lost in EchoHunllef.ROUTE_DAMAGE_MIN..EchoHunllef.ROUTE_DAMAGE_MAX,
                "lost $lost",
            )
            assertEquals(0, alice.vars[varbits.protect_from_missiles])
        }

    @Test
    fun GameTestState.`the route is an 88-tile loop over every edge and both diagonals`() =
        runEchoTest { _, _, _ ->
            val route = EchoHunllef.ROUTE.toSet()
            val edge = GauntletHunllef.ARENA_SIZE - 1
            for (i in 0..edge) {
                for (tile in listOf(0 to i, edge to i, i to 0, i to edge, i to i, i to edge - i)) {
                    assertTrue(tile in route, "$tile")
                }
            }
            assertFalse((2 to 5) in route)
            assertEquals(88, EchoHunllef.ROUTE.size)
            assertEquals(0 to 1, EchoHunllef.ROUTE[EchoHunllef.FIRST_ROUTE_STEP])
        }

    @Test
    fun GameTestState.`its summon brings its own tornadoes three ticks later`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val echo = checkNotNull(fight.echo)
            assertEquals(EchoHunllef.FIRST_SUMMON_MIN, echo.nextSummon)
            fight.nextPattern = Int.MAX_VALUE
            // A style's 4th attack is never a summon: it passes to the next.
            echo.nextSummon = 4
            while (fight.attacks < 4) tick(alice, bob)
            assertTrue(echo.summonsDue.isEmpty())
            assertTrue(fight.tornadoes.isEmpty())
            while (fight.attacks < 5) tick(alice, bob)
            val (due, count) = echo.summonsDue.single()
            assertEquals(fight.ticks + EchoHunllef.SUMMON_DELAY, due)
            assertEquals(GauntletHunllef.TORNADOES[1][0], count)
            assertEquals(4 + 1 + EchoHunllef.SUMMON_EVERY_MIN, echo.nextSummon)
            repeat(EchoHunllef.SUMMON_DELAY - 1) { tick(alice, bob) }
            assertTrue(fight.tornadoes.isEmpty())
            tick(alice, bob)
            assertEquals(count, fight.tornadoes.size)
            for (tornado in fight.tornadoes) {
                assertEquals(EchoHunllefNpcs.tornado.id, tornado.npc.type.id)
            }
        }

    // Its attacks -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`it attacks every four ticks and five after a change of style`() =
        runEchoTest(pick = { if (it == 100) 99 else 0 }) { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            quiet(fight)
            val at = ArrayList<Int>()
            repeat(60) {
                val before = fight.attacks
                advance()
                if (fight.attacks > before) at += fight.ticks
                for (p in listOf(alice, bob)) p.stats[stats.hitpoints] = 99
            }
            assertEquals(EchoHunllef.FIRST_ATTACK_TICKS, at.first())
            assertEquals(
                listOf(4, 4, 4, 5, 4, 4, 4, 5, 4, 4, 4, 5),
                at.zipWithNext { a, b -> b - a }.take(12),
            )
        }

    @Test
    fun GameTestState.`hits are capped at 7 against the right prayer and land less often`() =
        runEchoTest { _, _, _ ->
            val perfected = 3
            val always = { _: Int -> 0 }
            assertEquals(7, EchoHunllef.hitDamage(35, true, perfected, always))
            assertEquals(35, EchoHunllef.hitDamage(35, false, perfected, always))
            assertEquals(0, EchoHunllef.hitDamage(4, true, perfected, always))
            // Without the prayer one roll; with it, two.
            val once = ArrayDeque(listOf(EchoHunllef.HIT_PERCENT - 1, EchoHunllef.HIT_PERCENT))
            assertEquals(0, EchoHunllef.hitDamage(35, true, perfected) { once.removeFirst() })
            assertEquals(
                35,
                EchoHunllef.hitDamage(35, false, perfected) { EchoHunllef.HIT_PERCENT - 1 },
            )
            assertEquals(0, EchoHunllef.hitDamage(35, false, perfected) { EchoHunllef.HIT_PERCENT })
            for (rolled in 0..35) {
                assertTrue(EchoHunllef.hitDamage(rolled, true, perfected, always) in 0..7)
            }
        }

    @Test
    fun GameTestState.`the prayer-disabling shot follows the recorded rules`() =
        runEchoTest { _, _, _ ->
            assertEquals(77, EchoHunllef.disablePercent(lastRunInverted = false, position = 0))
            assertEquals(0, EchoHunllef.disablePercent(lastRunInverted = true, position = 0))
            assertEquals(12, EchoHunllef.disablePercent(lastRunInverted = false, position = 2))
            assertEquals(12, EchoHunllef.disablePercent(lastRunInverted = true, position = 1))
        }

    @Test
    fun GameTestState.`the prayer inversion punishes an overhead prayer`() =
        runEchoTest(pick = { if (it == 100) 50 else 0 }) { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val echo = checkNotNull(fight.echo)
            deps.gauntlet.leave(bob, GauntletExit.Escape)
            quiet(fight)
            val drops = ArrayList<Int>()
            var drained = false
            var inverted = false
            repeat(40) {
                VarPlayerIntMapSetter.set(alice, varbits.protect_from_missiles, 1)
                VarPlayerIntMapSetter.set(alice, varbits.protect_from_magic, 1)
                alice.stats[stats.hitpoints] = 99
                alice.stats[stats.prayer] = 99
                advance()
                inverted = inverted || echo.lastRunInverted
                drops += 99 - alice.hitpoints
                if (alice.stats[stats.prayer] <= 99 - EchoHunllef.INVERSION_DRAIN_MIN) {
                    drained = true
                }
            }
            assertTrue(inverted, "the 4th Ranged attack was the inversion")
            assertTrue(drained, "prayer drained")
            val big = drops.filter { it > 2 * EchoHunllef.PRAYED_CAPS[3] }
            assertTrue(big.isNotEmpty(), "drops $drops")
            for (drop in big) {
                assertTrue(drop in EchoHunllef.INVERSION_MIN..EchoHunllef.INVERSION_MAX, "$drops")
            }
        }

    // The floor ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the floor starts 7 ticks in and hurts a player who stayed on orange`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            checkNotNull(fight.echo).nextSummon = Int.MAX_VALUE
            fight.nextAttack = Int.MAX_VALUE
            deps.gauntlet.leave(bob, GauntletExit.Escape)
            alice.coords = deps.hunllef.arenaTile(run, 2, 4)
            advanceUntil({ fight.floor.isNotEmpty() }) { "a pattern" }
            assertEquals(EchoHunllef.FIRST_PATTERN_TICKS, fight.ticks)
            val tile = checkNotNull(fight.floor[2 to 4])
            val orangeAt = fight.ticks + EchoHunllef.FIRST_WARN_TICKS
            assertEquals(orangeAt, tile.orangeAt)
            assertEquals(orangeAt + EchoHunllef.FIRST_ORANGE_TICKS, tile.clearAt)
            assertEquals(tile.clearAt, fight.nextPattern, "the next as it clears")
            while (fight.ticks < orangeAt) {
                fight.nextAttack = Int.MAX_VALUE
                alice.stats[stats.hitpoints] = 99
                advance()
            }
            assertTrue(tile.orange)
            assertEquals(99, alice.hitpoints, "not on the tick it turns")
            advance(2)
            assertTrue(alice.hitpoints < 99)
        }

    // Its kill and the chest --------------------------------------------------------------------

    @Test
    fun GameTestState.`its kill counts for the echo and not the Corrupted Hunllef`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            deps.gauntlet.hunllefDied(run)
            for (p in listOf(alice, bob)) {
                assertEquals(1, p.vars[echo_hunllef_varps.kills])
                assertEquals(0, p.vars[gauntlet_varps.kc_hm])
                assertEquals(0, p.vars[gauntlet_varps.done_hm])
            }
            repeat(Gauntlet.COMPLETE_DELAY + 2) { advance() }
            assertTrue(deps.rewards.pendingEcho(alice))
            assertEquals(
                RewardKind.Completed to GauntletMode.Corrupted,
                deps.rewards.pending(alice),
            )
        }

    @Test
    fun GameTestState.`its chest has 7-12 shards and three Corrupted rolls`() =
        runEchoTest { deps, _, _ ->
            for (low in listOf(true, false)) {
                val items =
                    deps.rewards.roll(RewardKind.Completed, GauntletMode.Corrupted, true) { n ->
                        if (low) 0 else n - 1
                    }
                val shards =
                    items.single { it.obj.id == GauntletRewardObjs.prif_crystal_shard.id }.count
                assertEquals(if (low) 7 else 12, shards)
            }
        }

    @Test
    fun GameTestState.`the chest gives the orb and the blessing by the rules`() =
        runEchoTest { deps, alice, _ ->
            val rewards = deps.rewards
            val done = RewardKind.Completed
            val hm = GauntletMode.Corrupted
            fun objs(list: List<RewardItem>) = list.map { it.obj.id }

            assertEquals(
                listOf(echo_hunllef_objs.orb.id),
                objs(rewards.echoExtras(alice, done, hm, echo = false, ownsOrb = false) { 0 }),
            )
            // Guaranteed (the event's rule): an unlucky roll still gives it.
            assertEquals(
                listOf(echo_hunllef_objs.orb.id),
                objs(rewards.echoExtras(alice, done, hm, echo = false, ownsOrb = false) { 1 }),
            )
            assertTrue(rewards.echoExtras(alice, done, hm, false, ownsOrb = true) { 0 }.isEmpty())
            assertTrue(
                rewards.echoExtras(alice, done, GauntletMode.Regular, false, false) { 0 }.isEmpty()
            )

            // The blessing: unlucky rolls give nothing until the 30th kill.
            VarPlayerIntMapSetter.set(alice, echo_hunllef_varps.kills, 29)
            assertTrue(rewards.echoExtras(alice, done, hm, true, false) { 1 }.isEmpty())
            VarPlayerIntMapSetter.set(alice, echo_hunllef_varps.kills, 30)
            assertEquals(
                listOf(echo_hunllef_objs.blessing.id),
                objs(rewards.echoExtras(alice, done, hm, true, false) { 1 }),
            )
            assertEquals(1, alice.vars[echo_hunllef_varps.blessing])
            // Once had, only the roll can give another.
            assertTrue(rewards.echoExtras(alice, done, hm, true, false) { 1 }.isEmpty())
            assertEquals(1, rewards.echoExtras(alice, done, hm, true, false) { 0 }.size)
        }
}
