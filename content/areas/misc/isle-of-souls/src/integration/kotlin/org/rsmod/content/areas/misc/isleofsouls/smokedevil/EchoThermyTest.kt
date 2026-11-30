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
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.dungeons.SmokeObjs
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.EchoThermy.Companion.distance
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromiseScript
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid

class EchoThermyTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Thermy::class.java).`in`(Scopes.SINGLETON)
            bind(EchoThermy::class.java).`in`(Scopes.SINGLETON)
            bind(ThermyScript::class.java).`in`(Scopes.SINGLETON)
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
        val echo: EchoThermy,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val npcRepo: NpcRepository,
    )

    /** alice (masked, on a team of one) in the Echo's lair, before it has appeared. */
    private fun GameTestState.runEchoTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            ThermyScript::class,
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
            alice.uuid = 601L
            alice.observerUUID = 601L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            alice.worn[Wearpos.Hat.slot] = InvObj(SmokeObjs.face_mask)
            topUp(alice)
            if (enter) {
                deps.echo.enter(alice)
            }
            body(deps, alice)
        }

    private fun GameTestScope.topUp(player: Player) {
        player.stats[stats.hitpoints] = 99
        player.stats[stats.prayer] = 99
    }

    private fun GameTestScope.until(
        what: String,
        alice: Player,
        timeout: Int = 120,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(alice)
            advance()
        }
    }

    /** Takes the lair's smoke devils away for good, so only the Echo hurts alice. */
    private fun clearDevils(deps: Deps, run: ThermyRun) {
        for (devil in run.devils) {
            devil.npc?.let { if (it.isSlotAssigned) deps.npcRepo.del(it, Int.MAX_VALUE) }
            devil.npc = null
            devil.respawnAt = Int.MAX_VALUE
        }
    }

    /** Waits for the Echo to appear and raise its ring; returns the run and its boss. */
    private fun GameTestScope.ringUp(deps: Deps, alice: Player): Pair<ThermyRun, Npc> {
        val run = checkNotNull(deps.echo.runOf(alice))
        until("its ring rises", alice) { run.echo?.started == true }
        return run to checkNotNull(run.boss)
    }

    // Its type ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo's type has its name, stats and colours`() =
        runEchoTest(enter = false) { _, _ ->
            val type = npcTypes[thermy_npcs.echo_boss]
            assertEquals(EchoThermyLook.NAME, type.name)
            assertEquals(EchoThermyLook.HITPOINTS, type.hitpoints)
            assertEquals(EchoThermyLook.COMBAT_LEVEL, type.vislevel)
            assertEquals(324, type.defence)
            assertEquals(387, type.ranged)
            assertEquals(listOf(EchoThermyLook.MODEL), type.models.toList())
            assertEquals("Thermonuclear smoke devil", npcTypes[thermy_npcs.boss].name)
        }

    @Test
    fun `its orbs, special and ring follow the wiki`() {
        val styles = (0 until EchoThermy.ORBS).map { EchoThermy.styleOf(it, null) }
        val r = EchoOrbStyle.Ranged
        val m = EchoOrbStyle.Magic
        assertEquals(listOf(r, r, r, m, m, m, r, r, r, m, m, m), styles)
        val mrm = EchoThermy.ENRAGED_MAGIC_PATTERN
        assertEquals(
            List(4) { listOf(m, r, m) }.flatten(),
            (0 until 12).map { EchoThermy.styleOf(it, mrm) },
        )
        assertEquals(40, EchoThermy.orbDamage(40, onTile = false, prayed = true), "off a tile")
        assertEquals(0, EchoThermy.orbDamage(40, onTile = true, prayed = true), "tile and prayer")
        assertEquals(20, EchoThermy.orbDamage(40, onTile = true, prayed = false), "tile alone")
        assertEquals(130, EchoThermy.specialDamage(0))
        assertEquals(117, EchoThermy.specialDamage(1))
        assertEquals(EchoThermy.SPECIAL_MIN, EchoThermy.specialDamage(12), "the edge")
        val boss = ThermyArena.bossSpot
        val ring = EchoThermy.ringTiles(boss)
        assertEquals(12, ring.size)
        assertEquals(12, ring.toSet().size)
        assertTrue(ring.all { distance(boss, it) == 2 }, "one tile out from it")
    }

    // The lair ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`its lair is its own, and it raises 12 tiles round itself`() =
        runEchoTest { deps, alice ->
            val run = checkNotNull(deps.echo.runOf(alice))
            assertEquals(EchoThermyInstance.type, run.instance.type)
            assertNull(deps.thermy.runOf(alice))
            val (_, boss) = ringUp(deps, alice)
            assertEquals(thermy_npcs.echo_boss.id, boss.type.id)
            val fight = checkNotNull(run.echo)
            assertEquals(12, fight.tiles.size)
            assertTrue(fight.tiles.all { it.active })
            assertTrue(deps.echo.leave(alice))
            assertEquals(ThermyArena.exit, alice.coords)
        }

    // Its orbs ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`on a tile with the right prayer an orb does nothing and uses the tile`() =
        runEchoTest { deps, alice ->
            val (run, _) = ringUp(deps, alice)
            clearDevils(deps, run)
            val fight = checkNotNull(run.echo)
            val tile = fight.tiles.first()
            alice.telejump(tile.coords)
            alice.setVarBit(varbits.protect_from_missiles, 1)
            advance()
            topUp(alice)
            var lost = 0
            until("the first orb is thrown", alice) { fight.thrown >= 1 }
            // Only the first orb: the next would land on the used-up tile.
            fight.nextOrbAt = Int.MAX_VALUE
            until("it lands", alice) {
                lost += 99 - alice.hitpoints
                fight.orbs.isEmpty()
            }
            repeat(2) {
                advance()
                lost += 99 - alice.hitpoints
                topUp(alice)
            }
            assertEquals(0, lost, "blocked")
            assertFalse(tile.active, "the tile is used up")
        }

    @Test
    fun GameTestState.`off a tile an orb hits whatever the prayer`() = runEchoTest { deps, alice ->
        val (run, boss) = ringUp(deps, alice)
        val fight = checkNotNull(run.echo)
        // Off the ring: beside it, and not on a tile.
        val spot = boss.coords.translate(-4, -4)
        assertTrue(fight.tiles.none { it.coords == spot })
        alice.telejump(spot)
        alice.setVarBit(varbits.protect_from_missiles, 1)
        advance()
        var lost = 0
        topUp(alice)
        until("the first orb lands", alice) { fight.thrown >= 1 && fight.orbs.isEmpty() }
        repeat(2) {
            advance()
            lost = maxOf(lost, 99 - alice.hitpoints)
        }
        assertTrue(lost >= EchoThermy.ORB_MIN, "it hits: $lost")
    }

    // Its special ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`after 12 orbs its special hits by distance and it prays the last style`() =
        runEchoTest { deps, alice ->
            val (run, boss) = ringUp(deps, alice)
            val fight = checkNotNull(run.echo)
            // Skip to the end of the cycle: every orb thrown, none in flight.
            fight.thrown = EchoThermy.ORBS
            fight.lastStyle = HitType.Magic
            val spot = boss.coords.translate(-6, 0)
            alice.telejump(spot)
            advance()
            topUp(alice)
            until("it charges", alice, timeout = 10) { fight.chargedAt >= 0 }
            val expected = EchoThermy.specialDamage(distance(boss.coords, spot))
            var worst = 0
            until("the special lands and a new cycle starts", alice, timeout = 40) {
                worst = maxOf(worst, 99 - alice.hitpoints)
                fight.thrown == 0
            }
            advance(ticks = 2)
            worst = maxOf(worst, 99 - alice.hitpoints)
            assertEquals(expected, worst, "the special's damage at ${distance(boss.coords, spot)}")
            assertEquals(HitType.Magic, fight.praying, "it prays against magic now")
            assertEquals(12, fight.tiles.count { it.active }, "the ring is back")
        }

    @Test
    fun GameTestState.`below half its hitpoints its groups follow one enraged pattern`() =
        runEchoTest { deps, alice ->
            val (run, boss) = ringUp(deps, alice)
            val fight = checkNotNull(run.echo)
            boss.hitpoints = EchoThermyLook.HITPOINTS / 2 - 1
            until("it throws again", alice) { fight.enragedPattern != null }
            val pattern = checkNotNull(fight.enragedPattern)
            assertTrue(
                pattern == EchoThermy.ENRAGED_MAGIC_PATTERN ||
                    pattern == EchoThermy.ENRAGED_RANGED_PATTERN
            )
        }

    // Its death --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`its 50th kill gives the devil's element and counts the echo tasks`() =
        runEchoTest { deps, alice ->
            val (run, boss) = ringUp(deps, alice)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(thermy_npcs.echo_boss.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                echo_thermy_varps.kills,
                EchoPromises.THERMY.promisedKill - 1,
            )
            val centre = boss.coords.translate(2, 2)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, timeout = 60) {
                deps.tracker.isComplete(alice, 1790)
            }
            assertEquals(EchoPromises.THERMY.promisedKill, alice.vars[echo_thermy_varps.kills])
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(EchoThermyObjs.devils_element.id in dropped, "the element: $dropped")
            assertEquals(1, alice.vars[echo_thermy_varps.element])
            assertNull(run.echo, "its fight is over")
            until("it comes back", alice, timeout = 60) { run.echo != null }
            assertNotNull(run.boss)
        }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo at the crevice`() =
        runEchoTest(enter = false) { deps, alice ->
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            deps.teams.assign("bob", 1)
            val at = CoordGrid(2378, 9452, 0)
            allocZoneCollision(at)
            val crevice =
                placeMapLoc(at, thermy_locs.entrance, LocShape.WallStraight, LocAngle.East)
            deps.echo.enter(alice)
            assertFalse(EchoThermyObjs.orb in bob.inv)
            bob.placeAt(ThermyArena.exit)
            bob.setBaseLevel(stats.slayer, 93)
            bob.setCurrentLevel(stats.slayer, 93)
            bob.opLoc1(crevice)
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 10)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's lair" }
            assertTrue(run === deps.echo.runOf(alice), "the same lair as alice")
            assertNull(deps.thermy.runOf(bob))
        }
}
