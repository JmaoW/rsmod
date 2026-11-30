package org.rsmod.content.areas.misc.isleofsouls.kalphite

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.commons.styles.RangedAttackStyle
import org.rsmod.api.combat.commons.types.RangedAttackType
import org.rsmod.api.combat.formulas.accuracy.ranged.PvNRangedAccuracy
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.player.quiver
import org.rsmod.api.player.righthand
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromiseScript
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.LocAngle
import org.rsmod.map.CoordGrid

class EchoKalphiteQueenTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(KalphiteQueen::class.java).`in`(Scopes.SINGLETON)
            bind(EchoKalphiteQueen::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val queen: KalphiteQueen,
        val echo: EchoKalphiteQueen,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val accuracy: PvNRangedAccuracy,
        val bonuses: WornBonuses,
        val locRepo: LocRepository,
    )

    /** alice, bob and carol, one team, in the Echo's chamber before she has appeared. */
    private fun GameTestState.runEchoTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            KalphiteScript::class,
            KalphiteCombatScript::class,
            EchoPromiseScript::class,
            LeagueEchoTasks::class,
            LeagueKillTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            NpcDeathScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 701L
            alice.observerUUID = 701L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            val carol = registerPlayer(player = Player().apply { username = "carol" })
            deps.teams.createTeam(1, "Alpha")
            for (name in listOf("alice", "bob", "carol")) {
                deps.teams.assign(name, 1)
            }
            topUp(alice, bob, carol)
            if (enter) {
                deps.echo.enter(alice)
                deps.echo.enter(bob)
                deps.echo.enter(carol)
            }
            body(deps, alice, bob, carol)
        }

    private fun GameTestScope.topUp(vararg players: Player) {
        for (each in players) {
            each.stats[stats.hitpoints] = 99
            each.stats[stats.prayer] = 99
        }
    }

    private fun GameTestScope.until(
        what: String,
        vararg players: Player,
        timeout: Int = 120,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(*players)
            advance()
        }
    }

    /** Waits for the Echo to appear, and returns the run. */
    private fun GameTestScope.fightOf(deps: Deps, alice: Player, bob: Player): KalphiteRun {
        val run = checkNotNull(deps.echo.runOf(alice))
        until("she appears", alice, bob, timeout = 60) { run.fight != null }
        advance(ticks = 2)
        return run
    }

    /**
     * She is after [target], holds her ground, and will not attack or cast her special for a long
     * while.
     */
    private fun GameTestScope.quiet(fight: KalphiteFight, target: Player) {
        fight.engaged = true
        fight.target = target
        fight.attackAt = mapClock.cycle + 100_000
        fight.boss.abortRoute()
        fight.walkDest = null
        val echo = checkNotNull(fight.echo)
        echo.held = true
        echo.barStart = null
    }

    /** Her bar fills up on the next tick. */
    private fun GameTestScope.fullBar(echo: EchoKalphiteFight) {
        echo.barStart = mapClock.cycle - EchoKalphiteQueen.CHARGE_TICKS + 1
    }

    /** Counts, over [ticks], the ticks on which each of [players] lost hitpoints. */
    private fun GameTestScope.hitTicks(ticks: Int, vararg players: Player): Map<Player, Int> {
        val hits = HashMap<Player, Int>()
        repeat(ticks) {
            topUp(*players)
            advance()
            for (each in players) {
                if (each.hitpoints < 99) hits.merge(each, 1, Int::plus)
            }
        }
        return hits
    }

    private fun KalphiteRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    // Her types --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`both forms have the Echo's name, stats and colours`() =
        runEchoTest(enter = false) { _, _, _, _ ->
            val crawling = npcTypes[echo_kalphite_npcs.crawling]
            val airborne = npcTypes[echo_kalphite_npcs.airborne]
            for (type in listOf(crawling, airborne)) {
                assertEquals(EchoKalphiteLook.NAME, type.name)
                assertEquals(EchoKalphiteLook.HITPOINTS, type.hitpoints)
                assertEquals(375, type.attack)
                assertEquals(375, type.strength)
                assertEquals(300, type.defence)
                assertEquals(165, type.magic)
            }
            assertEquals(EchoKalphiteLook.CRAWLING_LEVEL, crawling.vislevel)
            assertEquals(EchoKalphiteLook.AIRBORNE_LEVEL, airborne.vislevel)
            assertEquals(listOf(EchoKalphiteLook.CRAWLING_MODEL), crawling.models.toList())
            assertEquals(listOf(EchoKalphiteLook.AIRBORNE_MODEL), airborne.models.toList())
            assertEquals("Kalphite Queen", npcTypes[kalphite_npcs.queen].name)
        }

    @Test
    fun `her special's ground follows the wiki`() {
        val boss = KalphiteArena.queenSpot
        val under = EchoKalphiteQueen.underTiles(boss)
        assertEquals(25, under.toSet().size)
        val ring = EchoKalphiteQueen.ringTiles(boss).toSet()
        assertEquals(13 * 13 - 25, ring.size, "four tiles out on every side")
        assertTrue(under.none { it in ring })

        val centre = boss.translate(2, 2)
        val east = EchoKalphiteQueen.lineTiles(boss, boss.translate(12, 2)).toSet()
        assertFalse(centre in east, "the tile in her middle is safe")
        assertTrue(centre.translate(6, 0) in east)
        assertTrue(centre.translate(6, 1) in east && centre.translate(6, -1) in east, "3 wide")
        assertFalse(centre.translate(6, 2) in east)
        assertFalse(centre.translate(-3, 0) in east, "only towards the aim")
        val diagonal = EchoKalphiteQueen.lineTiles(boss, centre.translate(8, 8)).toSet()
        assertTrue(centre.translate(5, 5) in diagonal)
        assertFalse(centre.translate(5, -5) in diagonal)
    }

    // The chamber ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`her chamber is her own and she has no workers`() =
        runEchoTest { deps, alice, bob, _ ->
            val run = checkNotNull(deps.echo.runOf(alice))
            assertEquals(EchoKalphiteInstance.type, run.instance.type)
            assertNull(deps.queen.runOf(alice))
            val fight = fightOf(deps, alice, bob).fight!!
            assertEquals(echo_kalphite_npcs.crawling.id, fight.boss.type.id)
            assertEquals(EchoKalphiteLook.HITPOINTS, fight.boss.hitpoints)
            assertTrue(fight.echo != null)
            quiet(fight, alice)
            repeat(2_000) { deps.echo.hurt(fight.boss, alice) }
            assertTrue(run.monsters.isEmpty(), "no workers hatch")
            assertTrue(deps.echo.leave(alice))
            assertEquals(KalphiteArena.exit, alice.coords)
        }

    // Her attacks ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`away from her crawling form she punishes through prayer`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val boss = fight.boss
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE + 5, 2))
            bob.telejump(run.real(KalphiteArena.start))
            carol.telejump(run.real(KalphiteArena.start))
            alice.setVarBit(varbits.protect_from_missiles, 1)
            alice.setVarBit(varbits.protect_from_magic, 1)
            var worst = 0
            repeat(20) {
                topUp(alice)
                deps.echo.punish(boss, alice)
                repeat(6) {
                    advance()
                    worst = maxOf(worst, 99 - alice.hitpoints)
                    topUp(alice)
                }
            }
            assertTrue(worst > 0, "prayer does not stop it: $worst")
            assertTrue(worst <= EchoKalphiteQueen.PUNISH_MAX)
        }

    @Test
    fun `her airborne lines end five tiles past the target, in eight directions`() {
        val m = CoordGrid(3200, 3200, 0)
        assertEquals(m.translate(8, 1), EchoKalphiteQueen.aimPast(m, m.translate(3, 1)))
        assertEquals(m.translate(8, 8), EchoKalphiteQueen.aimPast(m, m.translate(3, 3)))
        assertEquals(m.translate(1, 8), EchoKalphiteQueen.aimPast(m, m.translate(1, 3)))
        assertEquals(m.translate(-9, -1), EchoKalphiteQueen.aimPast(m, m.translate(-4, -1)))
        assertEquals(m.translate(0, -5), EchoKalphiteQueen.aimPast(m, m), "south from her middle")

        // Her shed legs: south 0, west 1, north 2, east 3 (LocAngle ids).
        assertEquals(LocAngle.West, EchoKalphiteQueen.legsAngle(m, m.translate(0, -4)))
        assertEquals(LocAngle.North, EchoKalphiteQueen.legsAngle(m, m.translate(-4, 1)))
        assertEquals(LocAngle.East, EchoKalphiteQueen.legsAngle(m, m.translate(1, 4)))
        assertEquals(LocAngle.South, EchoKalphiteQueen.legsAngle(m, m.translate(4, 0)))

        // Spines: 40 cycles at least, then 8 a tile; the hit 16 cycles before they land.
        assertEquals(40, EchoKalphiteQueen.spineCycles(m, m.translate(1, 0)))
        assertEquals(100, EchoKalphiteQueen.spineCycles(m, m.translate(10, 4)))
        assertEquals(1, EchoKalphiteQueen.spineLandingTicks(40))
        assertEquals(2, EchoKalphiteQueen.spineLandingTicks(100))
    }

    @Test
    fun GameTestState.`she attacks every 4 ticks, 5 after magic, and never casts twice running`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val echo = checkNotNull(fight.echo)
            val boss = fight.boss
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE, 2))
            bob.telejump(run.real(KalphiteArena.start))
            carol.telejump(run.real(KalphiteArena.start))
            // No special in this test.
            echo.barStart = mapClock.cycle + 100_000
            fight.attackAt = mapClock.cycle + 1
            val attacks = ArrayList<Pair<Int, Boolean>>()
            var lastAt = fight.attackAt
            repeat(150) {
                topUp(alice, bob, carol)
                val bolts = echo.bolts.size
                advance()
                if (fight.attackAt != lastAt) {
                    attacks += (fight.attackAt - lastAt) to (echo.bolts.size > bolts)
                    lastAt = fight.attackAt
                }
            }
            assertTrue(attacks.size >= 25, "she kept attacking: $attacks")
            assertTrue(attacks.any { it.second } && attacks.any { !it.second }, "$attacks")
            var since = -1
            for ((gap, magic) in attacks) {
                assertEquals(if (magic) 5 else 4, gap, "$attacks")
                if (magic) {
                    if (since >= 0) {
                        assertTrue(since in 1..3, "1 to 3 other attacks between casts: $attacks")
                    }
                    since = 0
                } else if (since >= 0) {
                    since++
                }
            }
        }

    @Test
    fun GameTestState.`she comes to her target for her first attack, then holds her ground`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val echo = checkNotNull(fight.echo)
            val boss = fight.boss
            quiet(fight, alice)
            echo.held = false
            fight.attackAt = mapClock.cycle
            bob.telejump(run.real(KalphiteArena.start))
            carol.telejump(run.real(KalphiteArena.start))
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE + 14, 2))
            val before = boss.coords
            until("her first attack", alice, bob, carol, timeout = 40) { echo.held }
            assertTrue(boss.coords != before, "she walked over")
            assertTrue(boss.distanceTo(alice) <= EchoKalphiteQueen.ENGAGE_DISTANCE)

            val spot = boss.coords
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE + 12, 2))
            var punished = 0
            repeat(20) {
                topUp(alice)
                advance()
                punished = maxOf(punished, 99 - alice.hitpoints)
            }
            assertEquals(spot, boss.coords, "she holds her ground")
            assertTrue(punished > 0, "and punishes the distance")
        }

    @Test
    fun GameTestState.`she falls, molts and leaves her legs turned to the player`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val boss = fight.boss
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(-3, 2))
            bob.telejump(run.real(KalphiteArena.start))
            carol.telejump(run.real(KalphiteArena.start))
            val tile = boss.coords
            val fell = mapClock.cycle
            boss.hitpoints = 0
            boss.queueDeath()
            until("her legs are left", alice, bob, carol, timeout = 20) {
                deps.locRepo.findExact(tile, echo_kalphite_locs.legs) != null
            }
            val legs = checkNotNull(deps.locRepo.findExact(tile, echo_kalphite_locs.legs))
            assertEquals(LocAngle.North, legs.angle, "turned west, where alice is")
            assertTrue(
                mapClock.cycle - fell >=
                    EchoKalphiteQueen.DEATH_LEAD + EchoKalphiteQueen.DEATH_TO_MOLT,
                "she falls first",
            )
            assertTrue(deps.echo.isAirborne(boss))
            until("the legs go", alice, bob, carol, timeout = 15) {
                deps.locRepo.findExact(tile, echo_kalphite_locs.legs) == null
            }
        }

    @Test
    fun GameTestState.`her magic is decided as it lands, and drains prayer when not prayed`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val echo = checkNotNull(fight.echo)
            val boss = fight.boss
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE + 4, 2))
            bob.telejump(run.real(KalphiteArena.start))
            carol.telejump(run.real(KalphiteArena.start))

            // Switching to Protect from Magic while the orb flies stops it.
            var lost = 0
            repeat(10) {
                topUp(alice)
                alice.setVarBit(varbits.protect_from_magic, 0)
                deps.echo.castMagic(boss, echo, alice, mapClock.cycle)
                alice.setVarBit(varbits.protect_from_magic, 1)
                repeat(8) {
                    advance()
                    lost += 99 - alice.hitpoints
                    topUp(alice)
                }
            }
            assertEquals(0, lost, "prayed in time")
            assertEquals(99, alice.stats[stats.prayer])

            // Without the prayer it hits (up to 49) and drains.
            alice.setVarBit(varbits.protect_from_magic, 0)
            var worst = 0
            var drained = false
            repeat(10) {
                alice.stats[stats.hitpoints] = 99
                alice.stats[stats.prayer] = 99
                deps.echo.castMagic(boss, echo, alice, mapClock.cycle)
                repeat(8) {
                    advance()
                    worst = maxOf(worst, 99 - alice.hitpoints)
                    if (alice.stats[stats.prayer] < 99) drained = true
                    alice.stats[stats.hitpoints] = 99
                }
            }
            assertTrue(worst in 1..EchoKalphiteQueen.MAGIC_MAX, "it hits: $worst")
            assertTrue(drained, "and drains prayer")
        }

    // Her special ------------------------------------------------------------------------------

    @Test
    fun GameTestState
        .`crawling, her lightning strikes round her three times and under her twice`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val echo = checkNotNull(fight.echo)
            val boss = fight.boss
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(2, 2))
            bob.telejump(boss.coords.translate(KalphiteArena.SIZE + 1, 2))
            carol.telejump(boss.coords.translate(KalphiteArena.SIZE + 6, 2))
            fullBar(echo)
            until("she screeches", alice, bob, carol, timeout = 5) { echo.casting }
            assertEquals(
                echo.specialAt + EchoKalphiteQueen.CRAWLING_RESUME,
                echo.resumeAt,
                "she attacks again 13 ticks after the screech",
            )
            // Up to her next attack, which would hit alice too.
            val hits = hitTicks(EchoKalphiteQueen.CRAWLING_RESUME - 1, alice, bob, carol)
            advance(ticks = 2)
            assertFalse(echo.casting, "the special is over")
            assertEquals(2, hits[alice] ?: 0, "under her: the two strikes under her")
            assertEquals(3, hits[bob] ?: 0, "beside her: the three strikes round her")
            assertEquals(0, hits[carol] ?: 0, "six tiles out: out of reach")
        }

    @Test
    fun GameTestState.`airborne, her six lines follow the target and miss the middle tile`() =
        runEchoTest { deps, alice, bob, carol ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val echo = checkNotNull(fight.echo)
            val boss = fight.boss
            fight.step = KalphiteStep.Molting
            deps.echo.beginMolt(boss)
            deps.echo.endMolt(boss)
            assertTrue(deps.echo.isAirborne(boss))
            assertEquals(echo_kalphite_npcs.airborne.id, boss.visType.id)
            quiet(fight, alice)
            alice.telejump(boss.coords.translate(KalphiteArena.SIZE + 3, 2))
            bob.telejump(boss.coords.translate(2, 2))
            carol.telejump(boss.coords.translate(2, KalphiteArena.SIZE + 5))
            fullBar(echo)
            until("she screeches", alice, bob, carol, timeout = 5) { echo.casting }
            assertEquals(echo.specialAt + EchoKalphiteQueen.AIRBORNE_RESUME, echo.resumeAt)
            // Up to her next attack, which would hit alice too.
            val hits = hitTicks(EchoKalphiteQueen.AIRBORNE_RESUME - 1, alice, bob, carol)
            advance(ticks = 2)
            assertFalse(echo.casting)
            assertEquals(6, hits[alice] ?: 0, "standing still in her aim: every line")
            assertEquals(0, hits[bob] ?: 0, "the middle tile is safe")
            assertEquals(0, hits[carol] ?: 0, "off to the side")
        }

    // Her death --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`her 40th kill gives the blowpipe and counts the echo tasks`() =
        runEchoTest { deps, alice, bob, _ ->
            val run = fightOf(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            val boss = fight.boss
            fight.step = KalphiteStep.Molting
            deps.echo.beginMolt(boss)
            deps.echo.endMolt(boss)
            fight.step = KalphiteStep.Molting
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(echo_kalphite_npcs.crawling.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                echo_kalphite_varps.kills,
                EchoPromises.KALPHITE_QUEEN.promisedKill - 1,
            )
            val centre = boss.coords.translate(2, 2)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, 1790)
            }
            assertEquals(40, alice.vars[echo_kalphite_varps.kills])
            advance(ticks = 15)
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(echo_kalphite_objs.blowpipe.id in dropped, "the blowpipe: $dropped")
            assertEquals(1, alice.vars[echo_kalphite_varps.blowpipe])
            assertFalse(
                deps.tracker.isComplete(alice, NORMAL_KILL),
                "not the Kalphite Queen's own kill",
            )
        }

    // The Drygore blowpipe ---------------------------------------------------------------------

    @Test
    fun GameTestState.`the blowpipe keeps its darts and spends one a shot`() =
        runEchoTest(enter = false) { _, _, _, _ ->
            val empty = InvObj(DrygoreObjs.empty)
            assertEquals(0, DrygoreBlowpipe.darts(empty))
            assertNull(DrygoreBlowpipe.dartType(empty))
            val loaded = DrygoreBlowpipe.loaded(empty, DrygoreObjs.adamant_dart, 500)
            assertEquals(DrygoreObjs.loaded.id, loaded.id)
            assertEquals(500, DrygoreBlowpipe.darts(loaded))
            assertEquals(DrygoreObjs.adamant_dart.id, DrygoreBlowpipe.dartType(loaded)?.id)
            val shot = DrygoreBlowpipe.spend(loaded)
            assertEquals(499, DrygoreBlowpipe.darts(shot))
            assertEquals(DrygoreObjs.adamant_dart.id, DrygoreBlowpipe.dartType(shot)?.id)
            val last =
                DrygoreBlowpipe.spend(DrygoreBlowpipe.loaded(empty, DrygoreObjs.dragon_dart, 1))
            assertEquals(0, DrygoreBlowpipe.darts(last))
            assertNull(DrygoreBlowpipe.dartType(last), "no darts, no kind")
            assertEquals(9, DrygoreBlowpipe.DARTS.size)
        }

    @Test
    fun GameTestState.`the loaded blowpipe rolls its accuracy twice`() =
        runEchoTest(enter = false) { deps, alice, _, _ ->
            val target = Npc(npcTypes[echo_kalphite_npcs.crawling])
            target.hitpoints = 561
            target.baseHitpointsLvl = 561

            fun chance(obj: InvObj): Int {
                alice.righthand = obj
                return deps.accuracy.getHitChance(
                    player = alice,
                    target = target,
                    attackType = RangedAttackType.Standard,
                    attackStyle = RangedAttackStyle.Rapid,
                    blockType = RangedAttackType.Standard,
                    specialMultiplier = 1.0,
                )
            }
            // Both forms have +50 ranged attack: only the loaded one has the passive.
            val once = chance(InvObj(DrygoreObjs.empty))
            val twice = chance(DrygoreBlowpipe.loaded(null, DrygoreObjs.rune_dart, 10))
            assertTrue(twice > once, "two rolls hit more often: $once -> $twice")
            val p = once / 10_000.0
            val expected = 1 - (1 - p) * (1 - p)
            assertEquals(expected, twice / 10_000.0, 0.05, "about two rolls' worth")
        }

    @Test
    fun GameTestState.`the loaded blowpipe adds its darts' ranged strength to its own`() =
        runEchoTest(enter = false) { deps, alice, _, _ ->
            fun strength(obj: InvObj?): Int {
                alice.righthand = obj
                return deps.bonuses.rangedStrengthBonus(alice)
            }
            val unloaded = strength(DrygoreBlowpipe.loaded(null, null, 0))
            assertEquals(10, unloaded, "the loaded blowpipe's own +10")
            for (dart in DrygoreBlowpipe.DARTS) {
                val dartStrength = objTypes[dart].param(params.ranged_strength)
                assertTrue(dartStrength > 0, "${objTypes[dart].name} has ranged strength")
                assertEquals(
                    10 + dartStrength,
                    strength(DrygoreBlowpipe.loaded(null, dart, 100)),
                    objTypes[dart].name,
                )
            }
            // It fires from itself: what is in the quiver adds nothing.
            alice.quiver = InvObj(DrygoreObjs.dragon_dart, 100)
            val dragon = objTypes[DrygoreObjs.dragon_dart].param(params.ranged_strength)
            assertEquals(10, strength(DrygoreBlowpipe.loaded(null, null, 0)))
            assertEquals(
                10 + dragon,
                strength(DrygoreBlowpipe.loaded(null, DrygoreObjs.dragon_dart, 5)),
            )
            alice.quiver = null
        }

    private companion object {
        /** The league task "Defeat the Kalphite Queen". */
        const val NORMAL_KILL = 864
    }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo at the tunnel`() =
        runEchoTest(enter = false) { deps, alice, bob, _ ->
            val at = KalphiteArena.exit.translate(1, 0)
            allocZoneCollision(at)
            val tunnel = placeMapLoc(at, kalphite_locs.entrance)
            deps.echo.enter(alice)
            assertFalse(echo_kalphite_objs.orb in bob.inv)
            bob.placeAt(KalphiteArena.exit)
            bob.opLoc1(tunnel)
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 10)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's chamber" }
            assertTrue(run === deps.echo.runOf(alice), "the same chamber as alice")
            assertNull(deps.queen.runOf(bob))
        }
}
