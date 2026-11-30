package org.rsmod.content.areas.misc.isleofsouls.dagannothkings

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.hit.queueHit
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.dungeons.PlayerPoison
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
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.map.CoordGrid

class EchoDagannothKingsTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(DagannothKings::class.java).`in`(Scopes.SINGLETON)
            bind(EchoDagannothKings::class.java).`in`(Scopes.SINGLETON)
            bind(DkScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val dks: DagannothKings,
        val echo: EchoDagannothKings,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val poison: PlayerPoison,
        val npcs: NpcRepository,
        val hitModifier: NpcHitModifier,
        val locRepo: LocRepository,
        val script: DkScript,
        val attacks: DkAttacks,
    )

    /** alice and bob, one team, in the Echo kings' lair before they have appeared. */
    private fun GameTestState.runEchoTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            DkScript::class,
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
            alice.uuid = 901L
            alice.observerUUID = 901L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 902L
            bob.observerUUID = 902L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            topUp(alice, bob)
            if (enter) {
                deps.echo.enter(alice)
                deps.echo.enter(bob)
            }
            body(deps, alice, bob)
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

    /** Waits for the three Echo kings to appear, and returns the run and its fight. */
    private fun GameTestScope.echoRun(deps: Deps, alice: Player, bob: Player): DkRun {
        val run = checkNotNull(deps.echo.runOf(alice))
        until("they appear", alice, bob, timeout = 30) {
            run.echo != null && run.kings.values.all { it.npc != null }
        }
        advance(ticks = 2)
        return run
    }

    private fun DkRun.king(king: DkKing): Npc = checkNotNull(kings.getValue(king).npc)

    private fun DkRun.fight(): EchoDkFight = checkNotNull(echo)

    private fun DkRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    /** A hit of [damage] from [player] on [npc], landing next tick, modified as in combat. */
    private fun Deps.hit(npc: Npc, player: Player, damage: Int, type: HitType = HitType.Typeless) {
        npc.queueHit(player, 1, type, damage, hitModifier)
    }

    // The types -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo kings have the wiki's names, levels, pool and their own models`() =
        runEchoTest(enter = false) { _, _, _ ->
            for (echo in EchoDkKing.entries) {
                val type = npcTypes[echo.type]
                assertEquals(echo.title, type.name)
                assertEquals(echo.combatLevel, type.vislevel)
                assertEquals(EchoDkLook.HITPOINTS, type.hitpoints)
                assertEquals(echo.attack, type.attack)
                assertEquals(echo.magic, type.magic)
                assertEquals(echo.ranged, type.ranged)
                assertEquals(listOf(echo.model), type.models.toList())
                assertEquals(DkKing.SIZE, type.size)
                assertEquals(EchoDagannothKings.CYCLE, type.param(params.attackrate))
                assertEquals(35, type.param(params.slayer_task_id), "a Dagannoth task")
            }
            assertEquals("Dagannoth Rex", npcTypes[dk_npcs.rex].name, "the normal king is left")
            assertEquals(255, npcTypes[echo_dk_npcs.supreme].param(params.defence_magic))
            assertEquals(10, npcTypes[echo_dk_npcs.supreme].param(params.defence_stab))
        }

    @Test
    fun GameTestState.`the uniques have their cache stats`() =
        runEchoTest(enter = false) { _, _, _ ->
            val amulet = objTypes[echo_dk_objs.amulet]
            assertEquals("Amulet of the monarchs", amulet.name)
            assertEquals(30, amulet.param(params.attack_stab))
            val ring = objTypes[echo_dk_objs.ring]
            assertEquals("Emperor ring", ring.name)
            assertEquals(30, ring.param(params.attack_stab))
            assertEquals("Fremennik echo orb", objTypes[echo_dk_objs.orb].name)
        }

    // The lair --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo lair is its own, with three Echo kings and 13 spinolyps`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            assertEquals(EchoDkInstance.type, run.instance.type)
            assertNull(deps.dks.runOf(alice), "not the normal lair")
            for (echo in EchoDkKing.entries) {
                val npc = run.king(echo.king)
                assertEquals(echo.type.id, npc.type.id)
                assertEquals(EchoDkLook.HITPOINTS, npc.hitpoints)
            }
            assertEquals(EchoDagannothKings.SPINOLYP_HOMES.size, run.echoSpinolyps.size)
            val types = setOf(echo_dk_npcs.spinolyp.id, echo_dk_npcs.submerged.id)
            assertTrue(run.echoSpinolyps.all { it.type.id in types }, "seen or under the water")
            assertTrue(run.spinolyps.all { it.npc == null }, "no attackable spinolyps")
            assertTrue(deps.echo.leave(alice))
            assertEquals(DkArena.exit, alice.coords)
        }

    // The pool, the prayers, the rumble ---------------------------------------------------------

    @Test
    fun GameTestState.`a hit on one king comes off the pool all three share`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            deps.hit(run.king(DkKing.Supreme), alice, 100)
            advance(ticks = 2)
            assertEquals(1700, run.fight().pool)
            for (king in DkKing.entries) {
                assertEquals(1700, run.king(king).hitpoints, "$king follows the pool")
            }
            deps.hit(run.king(DkKing.Rex), alice, 50)
            advance(ticks = 2)
            assertEquals(1650, run.fight().pool)
            assertEquals(1650, run.king(DkKing.Prime).hitpoints)
        }

    @Test
    fun GameTestState.`Prime and Rex pray against every style, Supreme does not`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            assertTrue(deps.echo.isProtected(run.king(DkKing.Rex)))
            assertTrue(deps.echo.isProtected(run.king(DkKing.Prime)))
            assertFalse(deps.echo.isProtected(run.king(DkKing.Supreme)))
            deps.hit(run.king(DkKing.Rex), alice, 40, HitType.Melee)
            deps.hit(run.king(DkKing.Prime), alice, 40, HitType.Ranged)
            advance(ticks = 2)
            assertEquals(EchoDkLook.HITPOINTS, run.fight().pool, "both prayed")
            deps.hit(run.king(DkKing.Supreme), alice, 40, HitType.Melee)
            advance(ticks = 2)
            assertEquals(EchoDkLook.HITPOINTS - 40, run.fight().pool, "Supreme did not")
        }

    @Test
    fun GameTestState
        .`250 dealt since the last change moves the prayers on at Prime's tick, then poison`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val fight = run.fight()
            fun offset(tick: Int) = Math.floorMod(tick - fight.cycleStart, EchoDagannothKings.CYCLE)
            // 400 at once: one change, and the 150 past the 250 does not count towards the next.
            deps.hit(run.king(DkKing.Supreme), alice, 400)
            until("the prayers move on", alice, bob, timeout = 10) { fight.rumbles == 1 }
            assertEquals(0, offset(fight.rumbledAt), "on Prime's tick")
            assertEquals(DkKing.Rex, fight.unprotected, "Rex stops praying next")
            assertFalse(deps.echo.isProtected(run.king(DkKing.Rex)))
            assertTrue(deps.echo.isProtected(run.king(DkKing.Supreme)))
            // A tick later the volley, landing 4 ticks after that.
            until("the poison lands", alice, bob, timeout = 10) { fight.pools.isNotEmpty() }
            assertTrue(fight.pools.size >= 2, "one at each player and more about: ${fight.pools}")

            deps.hit(run.king(DkKing.Rex), alice, 100)
            repeat(10) {
                topUp(alice, bob)
                advance()
            }
            assertEquals(1, fight.rumbles, "only 100 since the change")
            deps.hit(run.king(DkKing.Rex), alice, 150)
            until("then Prime", alice, bob, timeout = 10) { fight.rumbles == 2 }
            assertEquals(DkKing.Prime, fight.unprotected)
            deps.hit(run.king(DkKing.Prime), alice, 250)
            until("then Supreme again", alice, bob, timeout = 10) { fight.rumbles == 3 }
            assertEquals(DkKing.Supreme, fight.unprotected)
        }

    @Test
    fun GameTestState.`the prayer that counts is the one up on the king's attack tick`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val fight = run.fight()
            // The kings stay on bob, far away; alice is attacked only here. Bob prays against
            // Prime, so that Prime's and Supreme's hits landing together never kill him.
            fight.target = bob
            bob.telejump(run.real(DkArena.start))
            bob.setVarBit(varbits.protect_from_magic, 1)
            alice.telejump(run.king(DkKing.Prime).coords.translate(-6, 0))
            val prime = run.king(DkKing.Prime)

            // Prayed on the attack tick, dropped before it lands: blocked.
            var lost = 0
            repeat(10) {
                topUp(alice, bob)
                alice.setVarBit(varbits.protect_from_magic, 1)
                deps.attacks.echoKing(prime, DkKing.Prime, alice)
                alice.setVarBit(varbits.protect_from_magic, 0)
                repeat(5) {
                    advance()
                    lost += 99 - alice.hitpoints
                    topUp(alice, bob)
                }
            }
            assertEquals(0, lost, "the prayer was up on Prime's tick")
            assertEquals(bob, fight.target, "still on bob")

            // Raised only after the attack tick: too late.
            repeat(10) {
                topUp(alice, bob)
                alice.setVarBit(varbits.protect_from_magic, 0)
                deps.attacks.echoKing(prime, DkKing.Prime, alice)
                alice.setVarBit(varbits.protect_from_magic, 1)
                repeat(5) {
                    advance()
                    lost += 99 - alice.hitpoints
                    topUp(alice, bob)
                }
            }
            alice.setVarBit(varbits.protect_from_magic, 0)
            assertTrue(lost > 0, "raised as it flew, it did not help")
        }

    @Test
    fun GameTestState.`Rex stands for his first ticks, then walks up`() =
        runEchoTest { deps, alice, bob ->
            val run = checkNotNull(deps.echo.runOf(alice))
            until("they appear", alice, bob, timeout = 30) {
                run.echo != null && run.kings.values.all { it.npc != null }
            }
            val fight = run.fight()
            val rex = run.king(DkKing.Rex)
            val home = rex.coords
            until("his wait is over", alice, bob, timeout = 10) {
                mapClock.cycle >= fight.rexFreeAt
            }
            assertEquals(home, rex.coords, "he stood")
            until("he walks", alice, bob, timeout = 10) { rex.coords != home }
        }

    @Test
    fun GameTestState.`a pool of poison hurts and poisons whoever stands in it`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val fight = run.fight()
            // Keep the kings off alice: nobody to aim at but bob, far away.
            val tile = alice.coords
            deps.echo.land(run, fight, tile, mapClock.cycle)
            assertTrue(tile in fight.pools)
            fight.lastAttack.clear()
            var worst = 0
            repeat(4) {
                alice.stats[stats.hitpoints] = 99
                advance()
                worst = maxOf(worst, 99 - alice.hitpoints)
            }
            assertTrue(worst in 6..7 + DkAttacks.ECHO_PRIME_MAX, "the poison hurt: $worst")
            assertTrue(deps.poison.isPoisoned(alice), "and poisoned")
        }

    @Test
    fun GameTestState
        .`at 350 they enrage, spit the tick after, then every cycle on Supreme's tick`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val fight = run.fight()
            deps.hit(run.king(DkKing.Supreme), alice, EchoDkLook.HITPOINTS - 340)
            until("they enrage", alice, bob, timeout = 5) { fight.enraged }
            for (king in DkKing.entries) {
                assertFalse(deps.echo.isProtected(run.king(king)), "$king stopped praying")
            }
            val first = fight.nextEnragedVolley
            val cycle = EchoDagannothKings.CYCLE
            fun offset(tick: Int) = Math.floorMod(tick - fight.cycleStart, cycle)
            val seen = ArrayList<EchoDkSpine>()
            repeat(cycle * 3) {
                topUp(alice, bob)
                advance()
                seen += fight.spines.filter { it !in seen }
            }
            val thrown = seen.map { it.thrownAt }.toSortedSet()
            assertEquals(first, thrown.first(), "the first volley the tick after the enrage")
            val later = thrown.filter { it > first }
            assertTrue(later.size >= 2, "a volley every cycle: $thrown")
            assertEquals(
                setOf(EchoDagannothKings.turnOf(DkKing.Supreme)),
                later.map(::offset).toSet(),
                "on Supreme's tick",
            )
            assertTrue(seen.all { it.landsAt - it.thrownAt == EchoDagannothKings.LOB_FLIGHT })
        }

    @Test
    fun GameTestState
        .`a pool of poison stays until the three die, and each volley hits every player`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val fight = run.fight()
            val inside = listOf(alice, bob)
            deps.echo.volley(run, fight, inside, total = 10)
            val tiles = fight.spines.map { it.tile }
            assertEquals(10, tiles.toSet().size, "ten tiles: $tiles")
            assertTrue(alice.coords in tiles && bob.coords in tiles, "one under each player")
            assertTrue(tiles.all { run.instance.contains(it) })
            fight.spines.clear()
            // The first volley of a fight has 12-28 globs (recorded); this is the second.
            deps.echo.volley(run, fight, inside)
            assertTrue(fight.spines.size in 2..EchoDagannothKings.LATER_VOLLEY.last)
            fight.spines.removeAll { it.tile != alice.coords }
            val aliceTile = alice.coords
            alice.telejump(run.real(DkArena.start).translate(0, 3))
            bob.telejump(run.real(DkArena.start).translate(0, -3))
            advance(ticks = EchoDagannothKings.LOB_FLIGHT - 1)
            assertFalse(aliceTile in fight.pools, "still in the air")
            advance(ticks = 2)
            assertTrue(aliceTile in fight.pools, "it landed")
            repeat(200) {
                topUp(alice, bob)
                advance()
            }
            assertTrue(aliceTile in fight.pools, "and is still there")
            assertTrue(
                deps.locRepo.findExact(aliceTile, echo_dk_locs.poison) != null,
                "on the map too",
            )
            deps.hit(run.king(DkKing.Supreme), alice, EchoDkLook.HITPOINTS)
            until("all three are gone", alice, bob, timeout = 30) {
                run.kings.values.all { it.npc == null }
            }
            assertTrue(fight.pools.isEmpty(), "gone with the kill")
            assertTrue(deps.locRepo.findExact(aliceTile, echo_dk_locs.poison) == null)
        }

    // The cycle -------------------------------------------------------------------------------

    @Test
    fun GameTestState.`left alone all three go for one player on Prime, Supreme, Rex ticks`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            deps.echo.leave(bob)
            val fight = run.fight()
            val seen = HashMap<DkKing, MutableSet<Int>>()
            repeat(80) {
                topUp(alice)
                advance()
                for ((king, tick) in fight.lastAttack) {
                    seen.getOrPut(king) { HashSet() } += tick
                }
            }
            assertEquals(alice, fight.target)
            for (king in listOf(DkKing.Prime, DkKing.Supreme)) {
                val ticks = checkNotNull(seen[king]) { "$king attacked" }
                for (tick in ticks) {
                    val offset = Math.floorMod(tick - fight.cycleStart, EchoDagannothKings.CYCLE)
                    assertEquals(EchoDagannothKings.turnOf(king), offset, "$king on its tick")
                }
            }
            seen[DkKing.Rex]?.forEach { tick ->
                val offset = Math.floorMod(tick - fight.cycleStart, EchoDagannothKings.CYCLE)
                assertEquals(EchoDagannothKings.turnOf(DkKing.Rex), offset, "Rex on its tick")
            }
            assertTrue(seen.containsKey(DkKing.Rex), "Rex walked over and attacked")
        }

    @Test
    fun `the prayers go round Supreme, Rex, Prime`() {
        assertEquals(DkKing.Rex, EchoDagannothKings.nextUnprotected(DkKing.Supreme))
        assertEquals(DkKing.Prime, EchoDagannothKings.nextUnprotected(DkKing.Rex))
        assertEquals(DkKing.Supreme, EchoDagannothKings.nextUnprotected(DkKing.Prime))
    }

    // The kill --------------------------------------------------------------------------------

    @Test
    fun GameTestState
        .`emptying the pool kills all three, each drops its own table, then they return`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            val bones = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(
                mapOf(
                    echo_dk_npcs.rex.id to bones,
                    echo_dk_npcs.prime.id to bones,
                    echo_dk_npcs.supreme.id to bones,
                )
            )
            val rex = run.king(DkKing.Rex)
            val prime = run.king(DkKing.Prime)
            val supreme = run.king(DkKing.Supreme)
            val rexCentre = rex.coords.translate(1, 1)
            val primeCentre = prime.coords.translate(1, 1)
            rex.heroPoints(bob, 50)
            supreme.heroPoints(alice, 500)
            deps.hit(supreme, alice, EchoDkLook.HITPOINTS)
            // Rex walks after alice, so its drops fall where it ends up.
            var rexAt = rexCentre
            until("all three are gone", alice, bob, timeout = 30) {
                run.kings.getValue(DkKing.Rex).npc?.let { rexAt = it.coords.translate(1, 1) }
                run.kings.values.all { it.npc == null }
            }
            // Each king's own drops land as its death animation ends.
            until("Rex drops for bob, who hit it", alice, bob, timeout = 30) {
                objRepo.findAll(rexAt).toList().isNotEmpty()
            }
            advance(ticks = 3)
            assertTrue(objRepo.findAll(primeCentre).toList().isEmpty(), "nobody hit Prime")
            assertEquals(1, alice.vars[echo_dk_varps.kills], "the kill is alice's, the top damage")
            assertEquals(0, bob.vars[echo_dk_varps.kills])
            assertTrue(deps.tracker.isComplete(alice, 1790), "an echo boss killed")

            val respawn = deps.npcs.respawnSpeed.scale(EchoDagannothKings.RESPAWN_TICKS)
            until("they are back", alice, bob, timeout = respawn + 20) {
                run.kings.values.all { it.npc != null }
            }
            assertEquals(EchoDkLook.HITPOINTS, run.fight().pool)
            assertTrue(run.fight().alive)
            assertEquals(DkKing.Supreme, run.fight().unprotected)
        }

    @Test
    fun GameTestState.`the 50th kill gives both uniques to the top damage`() =
        runEchoTest { deps, alice, bob ->
            val run = echoRun(deps, alice, bob)
            // Nothing rolled: the promise alone gives the two.
            val nothing = DropTable("uniques")
            deps.dropTables.replaceAll(mapOf(echo_dk_npcs.uniques.id to nothing))
            VarPlayerIntMapSetter.set(
                alice,
                echo_dk_varps.kills,
                EchoPromises.DAGANNOTH_KINGS.promisedKill - 1,
            )
            val supreme = run.king(DkKing.Supreme)
            val centre = supreme.coords.translate(1, 1)
            supreme.heroPoints(alice, 500)
            deps.hit(supreme, alice, EchoDkLook.HITPOINTS)
            until("the kill is counted", alice, bob, timeout = 30) {
                alice.vars[echo_dk_varps.kills] == 50
            }
            advance(ticks = 3)
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(echo_dk_objs.amulet.id in dropped, "the amulet: $dropped")
            assertTrue(echo_dk_objs.ring.id in dropped, "the ring: $dropped")
            assertEquals(1, alice.vars[echo_dk_varps.amulet])
            assertEquals(1, alice.vars[echo_dk_varps.ring])
        }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo at the ladder`() =
        runEchoTest(enter = false) { deps, alice, bob ->
            allocZoneCollision(DkLadder.coords)
            deps.script.placeLadder()
            val info =
                checkNotNull(
                    findLocs(DkLadder.coords).firstOrNull {
                        it.coords == DkLadder.coords && it.id == dk_locs.entrance.id
                    }
                )
            deps.echo.enter(alice)
            assertFalse(echo_dk_objs.orb in bob.inv)
            bob.placeAt(DkLadder.front)
            bob.opLoc1(BoundLocInfo(info, locTypes[dk_locs.entrance]))
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 10)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's lair" }
            assertTrue(run === deps.echo.runOf(alice), "the same lair as alice")
            assertNull(deps.dks.runOf(bob))
        }
}
