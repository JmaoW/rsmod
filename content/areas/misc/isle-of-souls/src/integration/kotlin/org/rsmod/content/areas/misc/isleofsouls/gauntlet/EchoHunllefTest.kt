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
 * The Corrupted Hunllef (Echo): the way in with the orb, the kit, the closed maze, its looks and
 * hitpoints, the triple prayer and the crystal dagger, the marks, the purple tornadoes, the faster
 * double attacks, the prayer inversion, its kill and its chest extras.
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

    /** Both in, the fight begun, standing on tiles no purple tornado walks over. */
    private fun GameTestScope.startEcho(deps: Deps, alice: Player, bob: Player): GauntletRun {
        val run = enterEcho(deps, alice, bob)
        deps.gauntlet.startBossPhase(run, forced = false)
        alice.coords = deps.hunllef.arenaTile(run, 2, 5)
        bob.coords = deps.hunllef.arenaTile(run, 2, 7)
        return run
    }

    private fun Player.count(type: ObjType): Int = inv.objs.count { it?.id == type.id }

    // The way in --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the orb takes the team into an echo run with the perfected kit`() =
        runEchoTest { deps, alice, bob ->
            val run = enterEcho(deps, alice, bob)
            assertTrue(run.echo)
            assertTrue(deps.gauntlet.runOf(bob) === run, "the partner joins the echo run")
            val items = GauntletCorruptedItems
            for (p in listOf(alice, bob)) {
                assertEquals(items.helm.last().id, p.worn[Wearpos.Hat.slot]?.id)
                assertEquals(items.body.last().id, p.worn[Wearpos.Torso.slot]?.id)
                assertEquals(items.legs.last().id, p.worn[Wearpos.Legs.slot]?.id)
                assertEquals(items.bow.last().id, p.worn[Wearpos.RightHand.slot]?.id)
                assertEquals(1, p.count(items.halberd.last()))
                assertEquals(1, p.count(items.staff.last()))
                assertEquals(1, p.count(echo_hunllef_objs.dagger))
                assertEquals(14, p.count(GauntletShared.food))
                assertEquals(2, p.count(echo_hunllef_objs.egniol_4))
                assertEquals(0, p.count(items.axe), "no tools")
            }
            assertEquals(1, alice.count(echo_hunllef_objs.orb), "the orb is not used up")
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

    // Its looks and prayers ---------------------------------------------------------------------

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
        }

    @Test
    fun GameTestState.`the triple prayer stops every style until the dagger pierces it`() =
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
            for (style in HunllefStyle.entries) {
                repeat(GauntletHunllef.OFF_PRAYER_HITS_PER_SWITCH) {
                    assertTrue(deps.hunllef.onHit(run, style), "$style through the triple prayer")
                }
            }
            eventBus.publish(SpecialPlayerEvents.PrayerPierced(alice, fight.npc))
            val echo = checkNotNull(fight.echo)
            assertFalse(echo.triple)
            assertTrue(echo.pierced)
            // The next hit chooses its prayer.
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Magic))
            assertEquals(HunllefStyle.Magic, fight.protecting)
            assertFalse(echo.pierced)
            assertFalse(deps.hunllef.onHit(run, HunllefStyle.Ranged))
            assertTrue(deps.hunllef.onHit(run, HunllefStyle.Magic))
            assertEquals(listOf(-1, HunllefStyle.Magic.ordinal), icons)
        }

    @Test
    fun GameTestState.`at each mark another purple tornado comes and the triple prayer returns`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            val echo = checkNotNull(fight.echo)
            fight.nextTornado = Int.MAX_VALUE
            fight.nextPattern = Int.MAX_VALUE
            advance()
            assertEquals(1, echo.purple.size, "one from the start")

            deps.hunllef.pierce(run)
            assertFalse(echo.triple)
            fight.npc.hitpoints = 825
            advance()
            assertEquals(2, echo.purple.size)
            assertTrue(echo.triple)

            // Past two marks at once: both count.
            fight.npc.hitpoints = 200
            advance()
            assertEquals(4, echo.purple.size)
            assertEquals(3, echo.marksPassed)
        }

    // Tornadoes and attacks ---------------------------------------------------------------------

    @Test
    fun GameTestState.`purple tornadoes walk the route and disable a player's prayers`() =
        runEchoTest { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            fight.nextTornado = Int.MAX_VALUE
            fight.nextPattern = Int.MAX_VALUE
            fight.nextAttack = Int.MAX_VALUE
            advance()
            val tornado = checkNotNull(fight.echo).purple.single()
            val (x, z) = EchoHunllef.ROUTE[tornado.index]
            assertEquals(deps.hunllef.arenaTile(run, x, z), tornado.npc.coords)

            // Stand on its next tile with a protection prayer on.
            val (nx, nz) = EchoHunllef.ROUTE[(tornado.index + 1) % EchoHunllef.ROUTE.size]
            alice.coords = deps.hunllef.arenaTile(run, nx, nz)
            VarPlayerIntMapSetter.set(alice, varbits.protect_from_missiles, 1)
            fight.nextAttack = Int.MAX_VALUE
            advance()
            advance()
            assertTrue(alice.hitpoints < 99, "caught by the tornado")
            assertEquals(0, alice.vars[varbits.protect_from_missiles])
        }

    @Test
    fun GameTestState.`the route covers every edge and both diagonals`() = runEchoTest { _, _, _ ->
        val route = EchoHunllef.ROUTE.toSet()
        val edge = GauntletHunllef.ARENA_SIZE - 1
        for (i in 0..edge) {
            for (tile in listOf(0 to i, edge to i, i to 0, i to edge, i to i, i to edge - i)) {
                assertTrue(tile in route, "$tile")
            }
        }
        assertFalse((2 to 5) in route)
        assertEquals(8 * edge, EchoHunllef.ROUTE.size)
        assertEquals(8, EchoHunllef.CORNERS.size)
    }

    @Test
    fun GameTestState.`it attacks every four ticks`() =
        runEchoTest(pick = { 1 }) { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            repeat(80) {
                advance()
                fight.nextTornado = Int.MAX_VALUE
                fight.nextPattern = Int.MAX_VALUE
                for (p in listOf(alice, bob)) p.stats[stats.hitpoints] = 99
            }
            assertTrue(fight.attacks in 18..21, "${fight.attacks} attacks in 80 ticks")
        }

    @Test
    fun GameTestState.`the prayer inversion punishes an overhead prayer`() =
        runEchoTest(pick = { 0 }) { deps, alice, bob ->
            val run = startEcho(deps, alice, bob)
            val fight = checkNotNull(run.hunllef)
            deps.gauntlet.leave(bob, GauntletExit.Escape)
            var drained = false
            repeat(40) {
                fight.nextTornado = Int.MAX_VALUE
                fight.nextPattern = Int.MAX_VALUE
                VarPlayerIntMapSetter.set(alice, varbits.protect_from_missiles, 1)
                alice.stats[stats.hitpoints] = 99
                advance()
                if (alice.stats[stats.prayer] <= 99 - EchoHunllef.INVERSION_DRAIN_MIN) {
                    drained = true
                }
            }
            assertTrue(fight.attacks >= 4)
            assertTrue(drained, "prayer ${alice.stats[stats.prayer]}")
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
