package org.rsmod.content.areas.misc.isleofsouls.kingblackdragon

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
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.lefthand
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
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
import org.rsmod.content.areas.misc.isleofsouls.zulrah.PlayerVenom
import org.rsmod.content.other.dragonfire.Breath
import org.rsmod.content.other.dragonfire.DragonObjs
import org.rsmod.content.other.dragonfire.Dragonfire
import org.rsmod.content.other.special.attacks.support.KhopeshLightning
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.map.CoordGrid

class EchoKingBlackDragonTest {
    private object EchoModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(KingBlackDragon::class.java).`in`(Scopes.SINGLETON)
            bind(EchoKingBlackDragon::class.java).`in`(Scopes.SINGLETON)
            bind(KbdScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
            // The khopesh's bolt waits in the world queue the game processes.
            bind(WorldQueueList::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val kbd: KingBlackDragon,
        val echo: EchoKingBlackDragon,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val poison: PlayerPoison,
        val venom: PlayerVenom,
        val dragonfire: Dragonfire,
        val lightning: KhopeshLightning,
        val script: KbdScript,
    )

    /** alice and bob, one team, in the Echo's lair before it has appeared. */
    private fun GameTestState.runEchoTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            EchoModule,
            KbdScript::class,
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
            alice.uuid = 801L
            alice.observerUUID = 801L
            val bob = registerPlayer(player = Player().apply { username = "bob" })
            bob.uuid = 802L
            bob.observerUUID = 802L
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

    /** Waits for the Echo to appear, and returns its run. It will not breathe on its own. */
    private fun GameTestScope.quietRun(deps: Deps, alice: Player, bob: Player): KbdRun {
        val run = checkNotNull(deps.echo.runOf(alice))
        until("it appears", alice, bob, timeout = 60) { run.echo != null }
        advance(ticks = 2)
        quiet(checkNotNull(run.echo))
        return run
    }

    private fun GameTestScope.quiet(fight: EchoKbdFight) {
        fight.attackAt = mapClock.cycle + 100_000
    }

    /** The total damage each of [players] takes over [ticks], kept alive. */
    private fun GameTestScope.damageOver(ticks: Int, vararg players: Player): Map<Player, Int> {
        val taken = HashMap<Player, Int>()
        repeat(ticks) {
            topUp(*players)
            advance()
            for (each in players) {
                taken.merge(each, 99 - each.hitpoints, Int::plus)
            }
        }
        topUp(*players)
        return taken
    }

    private fun KbdRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    /** Puts the two players on open floor in the south of the lair, away from the dragon. */
    private fun GameTestScope.place(run: KbdRun, alice: Player, bob: Player) {
        alice.telejump(run.real(CoordGrid(2264, 4684, 0)))
        bob.telejump(run.real(CoordGrid(2278, 4684, 0)))
    }

    // Its type ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo has the wiki's name, stats and the echo colours`() =
        runEchoTest(enter = false) { _, _, _ ->
            val type = npcTypes[echo_kbd_npcs.boss]
            assertEquals(EchoKbdLook.NAME, type.name)
            assertEquals(EchoKbdLook.COMBAT_LEVEL, type.vislevel)
            assertEquals(EchoKbdLook.HITPOINTS, type.hitpoints)
            assertEquals(300, type.attack)
            assertEquals(300, type.strength)
            assertEquals(300, type.defence)
            assertEquals(252, type.magic)
            assertEquals(listOf(EchoKbdLook.MODEL), type.models.toList())
            assertEquals(KbdArena.SIZE, type.size)
            assertEquals("King Black Dragon", npcTypes[kbd_npcs.boss].name)
            val dragon = npcTypes[echo_kbd_npcs.dragon]
            assertEquals(190, dragon.hitpoints, "a normal black dragon's")
        }

    @Test
    fun `its fire is an X and its shock a cross`() {
        val centre = CoordGrid(3200, 3200, 0)
        val x = EchoKingBlackDragon.xTiles(centre, 1).toSet()
        assertEquals(5, x.size)
        assertTrue(centre.translate(1, 1) in x && centre.translate(-1, -1) in x)
        assertFalse(centre.translate(1, 0) in x)
        val big = EchoKingBlackDragon.xTiles(centre, 2).toSet()
        assertEquals(9, big.size, "enraged: 5x5")
        assertTrue(centre.translate(2, -2) in big)
        val cross = EchoKingBlackDragon.crossTiles(centre).toSet()
        assertEquals(5, cross.size)
        assertTrue(centre.translate(0, 1) in cross)
        assertFalse(centre.translate(1, 1) in cross)
    }

    // The lair ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`its lair is its own and the exit lever sends players out`() =
        runEchoTest { deps, alice, bob ->
            val run = checkNotNull(deps.echo.runOf(alice))
            assertEquals(EchoKbdInstance.type, run.instance.type)
            assertNull(deps.kbd.runOf(alice))
            quietRun(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            assertEquals(echo_kbd_npcs.boss.id, boss.type.id)
            assertEquals(EchoKbdLook.HITPOINTS, boss.hitpoints)
            assertTrue(deps.echo.leave(alice))
            assertEquals(KbdArena.exit, alice.coords)
        }

    @Test
    fun GameTestState.`a teammate with no orb can join the team's Echo at the lever`() =
        runEchoTest(enter = false) { deps, alice, bob ->
            allocZoneCollision(KbdLever.coords)
            deps.script.placeLever()
            val info =
                checkNotNull(
                    findLocs(KbdLever.coords).firstOrNull {
                        it.coords == KbdLever.coords && it.id == kbd_locs.entrance.id
                    }
                )
            val lever = BoundLocInfo(info, locTypes[kbd_locs.entrance])

            // With nobody in the Echo's lair, no orb means the normal lair, no question asked.
            bob.placeAt(KbdLever.front)
            bob.opLoc1(lever)
            advance(ticks = 8)
            assertTrue(deps.kbd.runOf(bob) != null, "bob is in the normal lair")
            deps.kbd.leave(bob)
            advance(ticks = 2)

            // alice starts the Echo; bob, still without an orb, is offered it and joins her.
            assertFalse(echo_kbd_objs.orb in bob.inv)
            deps.echo.enter(alice)
            bob.placeAt(KbdLever.front)
            bob.opLoc1(lever)
            advance(ticks = 3)
            bob.resumePauseButton(components.chatmenu_pbutton, 2)
            advance(ticks = 5)
            val run = checkNotNull(deps.echo.runOf(bob)) { "bob is in the Echo's lair" }
            assertTrue(run === deps.echo.runOf(alice), "the same lair as alice")
            assertNull(deps.kbd.runOf(bob))
        }

    @Test
    fun GameTestState.`left alone it walks up to its target and breathes`() =
        runEchoTest { deps, alice, bob ->
            val run = checkNotNull(deps.echo.runOf(alice))
            until("it appears", alice, bob, timeout = 60) { run.echo != null }
            place(run, alice, bob)
            val fight = checkNotNull(run.echo)
            val taken = damageOver(120, alice, bob)
            assertTrue(fight.lastBreath != null, "it breathed")
            assertTrue((taken[alice] ?: 0) + (taken[bob] ?: 0) > 0, "and hurt someone: $taken")
        }

    // Its breaths ------------------------------------------------------------------------------

    @Test
    fun GameTestState
        .`its dragonfire burns the X where it lands, and nothing gets through the ward`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            var worst = 0
            var bobTook = 0
            repeat(6) {
                topUp(alice, bob)
                deps.echo.breathe(run, fight, alice, EchoKbdBreath.Dragonfire, mapClock.cycle)
                val taken = damageOver(10, alice, bob)
                worst = maxOf(worst, taken[alice] ?: 0)
                bobTook += taken[bob] ?: 0
            }
            assertTrue(worst in 1..65, "unprotected, up to the King Black Dragon's 65: $worst")
            assertEquals(0, bobTook, "bob is far from the X")

            alice.lefthand = InvObj(DragonObjs.thousand_dragon_ward)
            var warded = 0
            repeat(6) {
                deps.echo.breathe(run, fight, alice, EchoKbdBreath.Dragonfire, mapClock.cycle)
                warded += damageOver(10, alice)[alice] ?: 0
            }
            assertEquals(0, warded, "the ward stops dragonfire")
        }

    @Test
    fun GameTestState.`its shock drains every stat but hitpoints each tick it is stood in`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            alice.stats[stats.attack] = 99
            alice.stats[stats.mining] = 99
            bob.stats[stats.attack] = 99
            deps.echo.breathe(run, fight, alice, EchoKbdBreath.Shocking, mapClock.cycle)
            until("it lands", alice, bob, timeout = 10) { fight.shocks.isNotEmpty() }
            until("it fades", alice, bob, timeout = 10) { fight.shocks.isEmpty() }
            val drained = 99 - alice.stat(stats.attack)
            assertEquals(EchoKingBlackDragon.SHOCK_TICKS * EchoKingBlackDragon.SHOCK_DRAIN, drained)
            assertEquals(drained, 99 - alice.stat(stats.mining))
            assertEquals(99, bob.stat(stats.attack), "bob is off the cross")
        }

    @Test
    fun GameTestState.`its icy breath freezes, unless the ward is worn`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            deps.echo.breathe(run, fight, alice, EchoKbdBreath.Icy, mapClock.cycle)
            until("she is frozen", alice, bob, timeout = 10) { alice.isFrozen }
            advance(ticks = EchoKingBlackDragon.FREEZE_TICKS + 2)
            assertFalse(alice.isFrozen)

            alice.lefthand = InvObj(DragonObjs.thousand_dragon_ward)
            deps.echo.breathe(run, fight, alice, EchoKbdBreath.Icy, mapClock.cycle)
            repeat(10) {
                advance()
                assertFalse(alice.isFrozen, "the ward stops the freeze")
            }
        }

    @Test
    fun GameTestState
        .`its toxic breath envenoms and leaves pools of venom, which the ward ignores`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            deps.echo.breathe(run, fight, alice, EchoKbdBreath.Toxic, mapClock.cycle)
            until("she is envenomed", alice, bob, timeout = 10) { deps.venom.isVenomed(alice) }
            assertEquals(EchoKingBlackDragon.VENOM_POOLS, fight.venom.size, "five pools")
            assertTrue(fight.venom.keys.all { it.chebyshevDistance(alice.coords) <= 4 })
            deps.venom.cure(alice)

            alice.lefthand = InvObj(DragonObjs.thousand_dragon_ward)
            val pool = fight.venom.keys.first()
            alice.telejump(pool)
            advance(ticks = 3)
            assertFalse(deps.venom.isVenomed(alice), "the ward stops venom")
            alice.lefthand = null
            advance(ticks = 2)
            assertTrue(deps.venom.isVenomed(alice), "a pool envenoms whoever stands in it")
        }

    @Test
    fun GameTestState.`its corrupting breath follows the target and turns their prayers off`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            alice.setVarBit(varbits.enabled_prayers, 1)
            deps.echo.breathe(run, fight, alice, EchoKbdBreath.Corrupting, mapClock.cycle)
            alice.telejump(alice.coords.translate(2, 0))
            until("her prayers are off", alice, bob, timeout = 10) {
                alice.vars[varbits.enabled_prayers] == 0
            }
        }

    // Half its hitpoints -----------------------------------------------------------------------

    @Test
    fun GameTestState.`at half it summons four dragons and is immune until they die, then rages`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            val boss = fight.boss
            place(run, alice, bob)
            boss.queueHit(alice, 1, HitType.Melee, 600)
            until("it summons", alice, bob, timeout = 5) { fight.phase == EchoKbdPhase.Summoning }
            advance()
            assertEquals(EchoKbdLook.HITPOINTS / 2, boss.hitpoints, "the hit stops at half")
            assertEquals(4, run.monsters.size)
            assertTrue(run.monsters.all { it.type.id == echo_kbd_npcs.dragon.id })

            boss.queueHit(alice, 1, HitType.Melee, 100)
            advance(ticks = 2)
            assertEquals(EchoKbdLook.HITPOINTS / 2, boss.hitpoints, "immune while they live")

            for (dragon in run.monsters.toList()) {
                dragon.hitpoints = 0
                dragon.queueDeath()
            }
            until("it rages", alice, bob, timeout = 30) { fight.phase == EchoKbdPhase.Enraged }
            boss.queueHit(alice, 1, HitType.Melee, 100)
            advance(ticks = 2)
            assertEquals(EchoKbdLook.HITPOINTS / 2 - 100, boss.hitpoints, "it can be hurt again")
        }

    @Test
    fun GameTestState.`its dragonfire burns its own dragons`() = runEchoTest { deps, alice, bob ->
        val run = quietRun(deps, alice, bob)
        val fight = checkNotNull(run.echo)
        place(run, alice, bob)
        deps.echo.summon(run, fight)
        advance(ticks = 2)
        val dragon = run.monsters.first()
        val before = dragon.hitpoints
        val landing = EchoKbdLanding(EchoKbdBreath.Dragonfire, dragon.coords, alice, mapClock.cycle)
        deps.echo.land(run, fight, landing, mapClock.cycle)
        advance(ticks = 2)
        assertTrue(dragon.hitpoints < before, "${dragon.hitpoints} of $before")
    }

    @Test
    fun GameTestState.`enraged its fire is a 5x5 X and the venom erupts twice`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val fight = checkNotNull(run.echo)
            place(run, alice, bob)
            fight.phase = EchoKbdPhase.Enraged
            // bob stands two tiles diagonally from alice: only the enraged X reaches him.
            bob.telejump(alice.coords.translate(2, 2))
            val landing =
                EchoKbdLanding(EchoKbdBreath.Dragonfire, alice.coords, alice, mapClock.cycle)
            deps.echo.land(run, fight, landing, mapClock.cycle)
            var bobTook = 0
            repeat(20) {
                if (bobTook == 0) {
                    topUp(bob)
                    deps.echo.land(run, fight, landing, mapClock.cycle)
                    advance(ticks = 2)
                    bobTook += 99 - bob.hitpoints
                }
            }
            assertTrue(bobTook > 0, "the 5x5 X reaches two tiles out")

            fight.venom.clear()
            val toxic = EchoKbdLanding(EchoKbdBreath.Toxic, alice.coords, alice, mapClock.cycle)
            deps.echo.land(run, fight, toxic, mapClock.cycle)
            assertEquals(2 * EchoKingBlackDragon.VENOM_POOLS, fight.venom.size)
        }

    // Its death --------------------------------------------------------------------------------

    @Test
    fun GameTestState.`its 50th kill gives both uniques and counts the echo tasks`() =
        runEchoTest { deps, alice, bob ->
            val run = quietRun(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(echo_kbd_npcs.boss.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                echo_kbd_varps.kills,
                EchoPromises.KING_BLACK_DRAGON.promisedKill - 1,
            )
            val centre = boss.coords.translate(2, 2)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("the kill is counted", alice, bob, timeout = 60) {
                deps.tracker.isComplete(alice, 1790)
            }
            assertEquals(50, alice.vars[echo_kbd_varps.kills])
            advance(ticks = 5)
            val dropped = objRepo.findAll(centre).map { it.type }.toList()
            assertTrue(echo_kbd_objs.khopesh.id in dropped, "the khopesh: $dropped")
            assertTrue(echo_kbd_objs.ward.id in dropped, "the ward: $dropped")
            assertEquals(1, alice.vars[echo_kbd_varps.khopesh])
            assertEquals(1, alice.vars[echo_kbd_varps.ward])
            assertFalse(deps.tracker.isComplete(alice, NORMAL_KILL), "not the normal kill")
        }

    // The uniques ------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the ward stops poison, venom and every dragon's fire`() =
        runEchoTest(enter = false) { deps, alice, _ ->
            alice.lefthand = InvObj(DragonObjs.thousand_dragon_ward)
            assertFalse(deps.poison.poison(alice, 6), "no poison")
            assertFalse(deps.venom.envenom(alice), "no venom")
            val protection = deps.dragonfire.protectionOf(alice)
            assertTrue(protection.ward)
            for (breath in Breath.entries) {
                assertEquals(0, breath.maxHit(protection, burntRoll = true), breath.name)
            }
            alice.lefthand = null
            assertTrue(deps.poison.poison(alice, 6), "poison without it")
        }

    @Test
    fun GameTestState.`the khopesh's lightning strikes the 3x3 a moment later`() =
        runEchoTest(enter = false) { deps, alice, _ ->
            val tough: Npc.() -> Unit = {
                hitpoints = 10_000
                baseHitpointsLvl = 10_000
            }
            val near = spawnNpc(alice.coords.translate(4, 0), npcTypes[echo_kbd_npcs.dragon], tough)
            val away =
                spawnNpc(alice.coords.translate(12, 0), npcTypes[echo_kbd_npcs.dragon], tough)
            advance()
            var nearTook = 0
            repeat(10) {
                deps.lightning.summon(alice, near, 50, ThunderKhopeshSpots.bolt)
                assertEquals(10_000 - nearTook, near.hitpoints, "not at once")
                advance(ticks = KhopeshLightning.STRIKE_DELAY + 1)
                nearTook = 10_000 - near.hitpoints
            }
            assertTrue(nearTook in 1..500, "it strikes up to its max: $nearTook")
            assertEquals(10_000, away.hitpoints, "out of the 3x3")
        }

    private companion object {
        /** The league task "Defeat the King Black Dragon". */
        const val NORMAL_KILL = 1000
    }
}
