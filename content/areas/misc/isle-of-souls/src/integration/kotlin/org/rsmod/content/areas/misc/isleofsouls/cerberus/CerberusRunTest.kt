package org.rsmod.content.areas.misc.isleofsouls.cerberus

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
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.inv.HeldUOpScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueCerberusTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.ui.Component
import org.rsmod.map.CoordGrid
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

class CerberusRunTest {
    private object CerberusModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(Cerberus::class.java).`in`(Scopes.SINGLETON)
            bind(CerberusScript::class.java).`in`(Scopes.SINGLETON)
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
        val cerberus: Cerberus,
        val script: CerberusScript,
        val attacks: CerberusAttacks,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val collision: CollisionFlagMap,
        val locRepo: LocRepository,
    )

    /** alice and bob, one team, in a lair whose Cerberus has not yet sat down. */
    private fun GameTestState.runCerberusTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            CerberusModule,
            CerberusScript::class,
            CerberusItemsScript::class,
            LeagueKillTasks::class,
            LeagueCerberusTasks::class,
            PlayerHitScript::class,
            NpcHitScript::class,
            WeaponAttackStylesScript::class,
            WeaponAttackTypesScript::class,
            InstanceTargetScope::class,
            HeldUOpScript::class,
        ) { deps ->
            val alice = player
            alice.username = "alice"
            alice.uuid = 301L
            alice.observerUUID = 301L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 302L
            bob.observerUUID = 302L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                deps.cerberus.enter(alice)
                deps.cerberus.enter(bob)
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

    private fun Deps.real(run: CerberusRun, normal: CoordGrid): CoordGrid =
        cerberus.real(run, normal)

    /** Waits for Cerberus to sit down in the lair, and returns the run. */
    private fun GameTestScope.runWithSitter(deps: Deps, alice: Player, bob: Player): CerberusRun {
        val run = checkNotNull(deps.cerberus.runOf(alice))
        until("she sits down", alice, bob, timeout = 30) { run.sitter != null }
        advance(ticks = 2)
        return run
    }

    /** Walks alice into the chamber (south of Cerberus) and waits for her to stand up. */
    private fun GameTestScope.wake(deps: Deps, run: CerberusRun, alice: Player, bob: Player): Npc {
        alice.telejump(deps.real(run, IN_CHAMBER))
        until("she stands up", alice, bob, timeout = 30) {
            run.phase == CerberusPhase.Awake && run.boss != null
        }
        advance(ticks = 1)
        return checkNotNull(run.boss)
    }

    /** The flame on [normal]'s tile (`findLocs` gives the whole zone's). */
    private fun GameTestScope.flameAt(deps: Deps, run: CerberusRun, normal: CoordGrid) =
        deps.real(run, normal).let { real ->
            findLocs(real).firstOrNull { it.coords == real && it.id == cerberus_locs.flames.id }
        }

    // The lair ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`entering puts the team in the passage and Cerberus sits at her spot`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            assertEquals(CerberusInstance.type, run.instance.type)
            assertEquals(deps.real(run, CerberusArena.start), alice.coords)
            assertEquals(run, deps.cerberus.runOf(bob))
            val sitter = checkNotNull(run.sitter)
            assertEquals(cerberus_npcs.sitting.id, sitter.type.id)
            assertEquals(deps.real(run, CerberusArena.bossSpot), sitter.coords)
            assertEquals(CerberusPhase.Asleep, run.phase)
        }

    @Test
    fun GameTestState.`she has the wiki's size and hitpoints from the cache`() =
        runCerberusTest { _, _, _ ->
            assertEquals(CerberusArena.SIZE, npcTypes[cerberus_npcs.boss].size)
            assertEquals(Cerberus.HITPOINTS, npcTypes[cerberus_npcs.boss].hitpoints)
            assertEquals(Cerberus.HITPOINTS, npcTypes[cerberus_npcs.sitting].hitpoints)
        }

    @Test
    fun GameTestState.`the start, her spot and the soul spots are open floor`() =
        runCerberusTest { deps, alice, _ ->
            val run = checkNotNull(deps.cerberus.runOf(alice))
            val blocked = CollisionFlag.BLOCK_WALK or CollisionFlag.LOC
            fun open(spot: CoordGrid, size: Int, what: String) {
                val real = deps.real(run, spot)
                for (dz in 0 until size) {
                    for (dx in 0 until size) {
                        val flags = deps.collision[real.x + dx, real.z + dz, real.level]
                        assertEquals(0, flags and blocked, "$what is blocked at +$dx,+$dz")
                    }
                }
            }
            open(CerberusArena.start, 1, "the start")
            open(CerberusArena.bossSpot, CerberusArena.SIZE, "her spot")
            open(IN_CHAMBER, 1, "the chamber")
            CerberusArena.soulSpots.forEach { open(it, 1, "a soul's spot") }
        }

    @Test
    fun GameTestState.`two teams get lairs of their own`() = runCerberusTest { deps, alice, bob ->
        val carol = registerPlayer(player = Player().apply { username = "carol" })
        carol.uuid = 303L
        carol.observerUUID = 303L
        deps.teams.createTeam(2, "Beta")
        deps.teams.assign("carol", 2)
        deps.cerberus.enter(carol)
        val first = checkNotNull(deps.cerberus.runOf(alice))
        val second = checkNotNull(deps.cerberus.runOf(carol))
        assertTrue(first !== second)
        assertTrue(first.instance !== second.instance)
        assertEquals(first, deps.cerberus.runOf(bob))
    }

    @Test
    fun GameTestState.`leaving goes back to the Key Master`() = runCerberusTest { deps, alice, _ ->
        assertTrue(deps.cerberus.leave(alice))
        assertEquals(CerberusRoom.keyMasterFront, alice.coords)
    }

    // Waking, the flames, sitting down again ---------------------------------------------------

    @Test
    fun GameTestState.`players in the passage do not wake her`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            repeat(20) {
                topUp(alice, bob)
                advance()
            }
            assertEquals(CerberusPhase.Asleep, run.phase)
            assertNull(flameAt(deps, run, CerberusArena.flames[1]), "no flames yet")
        }

    @Test
    fun GameTestState.`walking into the chamber wakes her and the flames go up behind`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            assertEquals(cerberus_npcs.boss.id, boss.type.id)
            assertNull(run.sitter, "the sitting one is gone")
            for (tile in CerberusArena.flames) {
                assertNotNull(flameAt(deps, run, tile), "a flame on $tile")
            }
        }

    @Test
    fun GameTestState.`passing the flames burns for 5 and crosses to the other side`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            wake(deps, run, alice, bob)
            val tile = CerberusArena.flames[1]
            val info = checkNotNull(flameAt(deps, run, tile))
            bob.telejump(deps.real(run, tile.translate(0, -1)))
            // A teleport is applied on the next tick, and drops anything clicked before it.
            advance(ticks = 1)
            topUp(bob)
            bob.opLoc1(BoundLocInfo(info, locTypes[cerberus_locs.flames]))
            val inside = deps.real(run, tile.translate(0, 1))
            var ticks = 0
            while (bob.coords != inside) {
                check(ticks++ < 10) { "bob never crossed: ${bob.coords}" }
                advance()
            }
            advance(ticks = 2)
            assertEquals(99 - CerberusScript.FLAMES_DAMAGE, bob.hitpoints)
        }

    @Test
    fun GameTestState.`with nobody in the chamber she sits down again with full hitpoints`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.hitpoints = 300
            alice.telejump(deps.real(run, CerberusArena.start))
            until("she sits down", alice, bob, timeout = Cerberus.RESET_TICKS + 10) {
                run.phase == CerberusPhase.Asleep && run.sitter != null
            }
            assertNull(run.boss)
            assertFalse(boss.isSlotAssigned, "the one that fought is gone")
            assertEquals(Cerberus.HITPOINTS, checkNotNull(run.sitter).hitpoints)
            assertNull(flameAt(deps, run, CerberusArena.flames[1]), "the flames are down")
        }

    // The fight --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`she attacks the player in the chamber for at most 23 a hit`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            wake(deps, run, alice, bob)
            val taken = ArrayList<Int>()
            repeat(300) {
                topUp(alice, bob)
                advance()
                val lost = 99 - alice.hitpoints
                if (lost > 0) taken += lost
            }
            assertTrue(run.attacks >= 20, "she attacks every 6 ticks: ${run.attacks}")
            assertTrue(taken.isNotEmpty(), "she hurts alice")
            // Two hits of the triple attack can land on the same tick.
            assertTrue(taken.all { it <= 2 * CerberusAttacks.MAX_HIT }, "nothing tops 23: $taken")
            assertEquals(99, bob.hitpoints, "bob, in the passage, is left alone")
        }

    @Test
    fun `her attacks follow the wiki's pattern`() {
        fun move(attack: Int, hp: Int, skip: Boolean = false) = Cerberus.nextMove(attack, hp, skip)
        assertEquals(CerberusMove.Triple, move(1, 600))
        assertEquals(CerberusMove.Triple, move(11, 100))
        assertEquals(CerberusMove.Triple, move(21, 100), "the triple beats the souls")
        assertEquals(CerberusMove.Standard, move(7, 400), "no souls at 400")
        assertEquals(CerberusMove.Souls, move(7, 399))
        assertEquals(CerberusMove.Souls, move(14, 150))
        assertEquals(CerberusMove.Standard, move(5, 200), "no lava at 200")
        assertEquals(CerberusMove.Lava, move(5, 199))
        assertEquals(CerberusMove.Souls, move(35, 100), "the souls beat the lava")
        assertEquals(CerberusMove.Standard, move(7, 100, skip = true), "one in ten is skipped")
        assertEquals(CerberusMove.Triple, move(1, 100, skip = true), "but never the triple")
        assertEquals(CerberusMove.Standard, move(2, 100))
    }

    @Test
    fun GameTestState.`under 400 hitpoints her seventh attack summons three souls`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.hitpoints = 399
            run.attacks = 6
            // The one in ten chance of a plain attack: try a few times.
            var tries = 0
            until("the souls rise", alice, bob, timeout = 200) {
                if (run.attacks >= 7 && run.souls.isEmpty() && !run.soulsSummoned) {
                    check(tries++ < 20)
                    run.attacks = 6
                }
                run.souls.size == 3
            }
            val styles = run.souls.map { it.style }.toSet()
            assertEquals(CerberusStyle.entries.toSet(), styles, "one of each style")
            for (soul in run.souls) {
                assertEquals(Cerberus.soulType(soul.style).id, soul.npc.type.id)
            }
            // West to east, two ticks apart.
            val order = run.souls.sortedBy { it.npc.coords.x }.map { it.attackAt }
            assertEquals(order.sorted(), order)
            assertTrue(run.soulsSummoned)
            until("they go back to the river", alice, bob, timeout = 60) { run.souls.isEmpty() }
        }

    @Test
    fun GameTestState.`a soul drains prayer if prayed against, else hits for 30`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            run.target = null

            alice.stats[stats.prayer] = 99
            deps.attacks.soulLands(boss, alice, protected = true)
            assertEquals(99 - CerberusAttacks.SOUL_DRAIN, alice.stat(stats.prayer))

            alice.stats[stats.prayer] = 99
            alice.worn[Wearpos.LeftHand.slot] = InvObj(cerberus_objs.spectral_spirit_shield)
            deps.attacks.soulLands(boss, alice, protected = true)
            assertEquals(99 - CerberusAttacks.SOUL_DRAIN / 2, alice.stat(stats.prayer))

            alice.worn[Wearpos.LeftHand.slot] = null
            alice.stats[stats.hitpoints] = 99
            deps.attacks.soulLands(boss, alice, protected = false)
            advance(ticks = 1)
            assertEquals(99 - CerberusAttacks.SOUL_DAMAGE, alice.hitpoints)

            alice.worn[Wearpos.LeftHand.slot] = InvObj(cerberus_objs.elysian_spirit_shield)
            alice.stats[stats.hitpoints] = 99
            deps.attacks.soulLands(boss, alice, protected = false)
            advance(ticks = 1)
            assertEquals(99 - CerberusAttacks.SOUL_DAMAGE_ELYSIAN, alice.hitpoints)
        }

    @Test
    fun GameTestState.`under 200 hitpoints her fifth attack spits three pools of lava`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            boss.hitpoints = 199
            run.attacks = 4
            var tries = 0
            until("the lava flies", alice, bob, timeout = 200) {
                if (run.attacks >= 5 && run.pools.isEmpty()) {
                    check(tries++ < 20)
                    run.attacks = 4
                }
                run.pools.size == 3
            }
            val tiles = run.pools.map { it.tile }
            assertEquals(3, tiles.toSet().size, "three tiles")
            assertTrue(alice.coords in tiles, "one lands on alice")
            for (tile in tiles) {
                assertTrue(CerberusArena.inChamber(deps.cerberus.normal(run, tile)), "$tile")
                assertFalse(Cerberus.underBoss(boss, tile), "$tile is under her")
            }
        }

    @Test
    fun GameTestState.`standing in lava splashes for 10 and then burns every second tick`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            // Keep her from attacking, so only the pool hurts alice.
            boss.actionDelay = Int.MAX_VALUE
            run.pending.clear()
            val now = mapClock.cycle
            run.pools += CerberusPool(alice.coords, now + 1, now + 1 + Cerberus.LAVA_TICKS)
            topUp(alice)
            advance(ticks = 3)
            assertEquals(99 - CerberusAttacks.LAVA_SPLASH, alice.hitpoints, "the splash")
            topUp(alice)
            advance(ticks = 2)
            assertEquals(99 - 15, alice.hitpoints, "a burn, unprotected")
        }

    // Death ------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`killing her counts the tasks for the team and drops loot at her middle`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(cerberus_npcs.boss.id to table))
            assertFalse(deps.tracker.isComplete(alice, KILL))

            boss.heroPoints(alice, 5)
            val centre = boss.coords.translate(2, 2)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILL)
            }
            assertTrue(deps.tracker.isComplete(bob, KILL), "the team's kill counts for bob too")
            assertTrue(deps.tracker.isComplete(alice, BEFORE_SOULS), "no souls came out")
            // League tasks are the team's: bob, in the passage, has it through alice.
            assertTrue(deps.tracker.isComplete(bob, BEFORE_SOULS), "the team has it")
            assertEquals(1, objRepo.findAll(centre).toList().size, "the loot lands at her middle")
            assertNull(flameAt(deps, run, CerberusArena.flames[1]), "the flames go")

            until("she sits down again", alice, bob, timeout = 60) {
                run.phase != CerberusPhase.Dead
            }
            assertNotNull(deps.instances.instanceOf(alice), "alice is still in the lair")
        }

    @Test
    fun GameTestState.`a kill after the souls came out is not before the souls`() =
        runCerberusTest { deps, alice, bob ->
            val run = runWithSitter(deps, alice, bob)
            val boss = wake(deps, run, alice, bob)
            deps.dropTables.replaceAll(emptyMap())
            run.soulsSummoned = true
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, KILL)
            }
            assertFalse(deps.tracker.isComplete(alice, BEFORE_SOULS))
        }

    // The way in -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`turning a winch needs 91 Slayer and takes the team into their lair`() =
        runCerberusTest(enter = false) { deps, alice, _ ->
            val coords = CerberusRoom.winches.first()
            allocZoneCollision(coords)
            val winch =
                placeMapLoc(
                    coords,
                    cerberus_locs.winch,
                    LocShape.CentrepieceStraight,
                    LocAngle.East,
                )
            alice.placeAt(coords.translate(0, -1))
            alice.setBaseLevel(stats.slayer, 90)
            alice.stats[stats.slayer] = 90
            alice.opLoc1(winch)
            advance(ticks = 8)
            assertNull(deps.cerberus.runOf(alice), "90 Slayer is not enough")

            alice.setBaseLevel(stats.slayer, 91)
            alice.stats[stats.slayer] = 91
            alice.opLoc1(winch)
            advance(ticks = 8)
            val run = checkNotNull(deps.cerberus.runOf(alice)) { "alice is in a lair" }
            assertEquals(deps.real(run, CerberusArena.start), alice.coords)
        }

    @Test
    fun GameTestState.`the Taverley cave leads to the Key Master and back`() =
        runCerberusTest(enter = false) { deps, alice, _ ->
            val coords = CerberusRoom.taverleyCave[1]
            allocZoneCollision(coords)
            val cave =
                placeMapLoc(
                    coords,
                    cerberus_locs.taverley_cave_c,
                    LocShape.CentrepieceStraight,
                    LocAngle.West,
                )
            alice.placeAt(CerberusRoom.taverleyFront)
            alice.opLoc1(cave)
            advance(ticks = 8)
            assertEquals(CerberusRoom.arrival, alice.coords)
        }

    // The items --------------------------------------------------------------------------------

    private fun GameTestScope.useOn(first: ObjType, second: ObjType) {
        val comp = Component(components.inv_items.packed)
        val firstSlot = player.inv.indexOfFirst { it?.id == first.id }
        val secondSlot = player.inv.indexOfFirst { it?.id == second.id }
        eventBus.publish(
            IfOverlayButtonT(
                player,
                firstSlot,
                objTypes[first],
                secondSlot,
                objTypes[second],
                comp,
                comp,
            )
        )
    }

    @Test
    fun GameTestState.`a crystal on its boots makes them, with 60 Magic and Runecraft`() =
        runCerberusTest(enter = false) { _, alice, _ ->
            alice.clearInv()
            alice.inv[0] = InvObj(cerberus_objs.dragon_boots)
            alice.inv[1] = InvObj(cerberus_objs.primordial_crystal)
            alice.setBaseLevel(stats.magic, 59)
            alice.setBaseLevel(stats.runecrafting, 60)
            useOn(cerberus_objs.primordial_crystal, cerberus_objs.dragon_boots)
            advance(ticks = 2)
            assertEquals(1, alice.count(cerberus_objs.dragon_boots), "59 Magic is not enough")

            alice.setBaseLevel(stats.magic, 60)
            val xp = alice.statMap.getFineXP(stats.magic)
            useOn(cerberus_objs.primordial_crystal, cerberus_objs.dragon_boots)
            advance(ticks = 2)
            assertEquals(1, alice.count(cerberus_objs.primordial_boots))
            assertEquals(0, alice.count(cerberus_objs.primordial_crystal))
            assertEquals(0, alice.count(cerberus_objs.dragon_boots))
            assertTrue(alice.statMap.getFineXP(stats.magic) > xp, "Magic experience")
        }

    @Test
    fun GameTestState.`the smouldering stone turns a dragon axe infernal, with 85 Firemaking`() =
        runCerberusTest(enter = false) { _, alice, _ ->
            alice.clearInv()
            alice.inv[0] = InvObj(cerberus_objs.dragon_axe)
            alice.inv[1] = InvObj(cerberus_objs.smouldering_stone)
            alice.setBaseLevel(stats.woodcutting, 61)
            alice.setBaseLevel(stats.firemaking, 84)
            useOn(cerberus_objs.smouldering_stone, cerberus_objs.dragon_axe)
            advance(ticks = 2)
            assertEquals(1, alice.count(cerberus_objs.dragon_axe), "84 Firemaking is not enough")

            alice.setBaseLevel(stats.firemaking, 85)
            useOn(cerberus_objs.smouldering_stone, cerberus_objs.dragon_axe)
            advance(ticks = 2)
            assertEquals(1, alice.count(cerberus_objs.infernal_axe))
            assertEquals(0, alice.count(cerberus_objs.smouldering_stone))
        }

    private companion object {
        /** A floor tile of the chamber, south of Cerberus' spot. */
        val IN_CHAMBER = CoordGrid(1240, 1245, 0)

        /** The league task "Defeat Cerberus". */
        const val KILL = 807

        /** The isle's own "Defeat Cerberus Before She Summons Souls". */
        const val BEFORE_SOULS = 1872
    }
}
