package org.rsmod.content.areas.misc.isleofsouls.hydra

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
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.events.interact.HeldEquipEvents.WearposChange
import org.rsmod.api.player.events.interact.HeldUEvents
import org.rsmod.api.player.events.interact.LocUEvents
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.stat.stat
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueHydraTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.waves.WaveState
import org.rsmod.content.skills.slayer.configs.SlayerUnlocks
import org.rsmod.content.skills.slayer.scripts.SlayerEngine
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.loc.UnpackedLocType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.utils.bits.withBits

class HydraRunTest {
    private object HydraModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(AlchemicalHydra::class.java).`in`(Scopes.SINGLETON)
            bind(HydraScript::class.java).`in`(Scopes.SINGLETON)
            bind(HydraItemsScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val hydra: AlchemicalHydra,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val locRepo: LocRepository,
        val locTypes: LocTypeList,
        val slayer: SlayerEngine,
        val items: HydraItemsScript,
    )

    /** alice and bob, one team, in the observation room by the door, with 95 Slayer. */
    private fun GameTestState.runHydraTest(
        enter: Boolean = true,
        body: GameTestScope.(Deps, Player, Player) -> Unit,
    ) =
        runInjectedGameTest(
            Deps::class,
            HydraModule,
            HydraScript::class,
            HydraItemsScript::class,
            BonecrusherScript::class,
            KaruulmHeatScript::class,
            LeagueKillTasks::class,
            LeagueHydraTasks::class,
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
            bob.uuid = 702L
            bob.observerUUID = 702L
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            deps.teams.assign("bob", 1)
            for (each in listOf(alice, bob)) {
                each.setBaseLevel(stats.slayer, 95)
                each.setCurrentLevel(stats.slayer, 95)
                each.placeAt(HydraArena.exit)
            }
            topUp(alice, bob)
            if (enter) {
                deps.hydra.enter(alice)
                deps.hydra.enter(bob)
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

    private fun GameTestScope.chamber(deps: Deps, alice: Player, bob: Player): HydraRun {
        val run = checkNotNull(deps.hydra.runOf(alice))
        until("the Hydra appears", alice, bob, timeout = 10) { run.boss != null }
        return run
    }

    private fun HydraRun.real(spot: CoordGrid): CoordGrid = instance.region.normal[spot]

    /** Places the Alchemical door (shape 0, facing east in the map) at [at]. */
    private fun GameTestScope.door(deps: Deps, at: CoordGrid, type: UnpackedLocType): BoundLocInfo {
        allocZoneCollision(at)
        val info = deps.locRepo.add(at, type, Int.MAX_VALUE, LocAngle.East, LocShape.WallStraight)
        return BoundLocInfo(info, type)
    }

    /** Waits for the dialogue to be up, clicks [button] ([comsub] for a menu), and lets it run. */
    private fun GameTestScope.answer(player: Player, button: ComponentType, comsub: Int = -1) {
        advance(ticks = 2)
        player.resumePauseButton(button, comsub)
        advance(ticks = 2)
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

    private fun GameTestScope.wear(player: Player, slot: Wearpos, obj: InvObj) {
        player.worn[slot.slot] = obj
        eventBus.publish(WearposChange(player, slot, objTypes[obj]))
    }

    /** Puts [boss] in its enraged form, as after its third change. */
    private fun GameTestScope.enrage(boss: Npc, fight: HydraFight) {
        fight.phase = HydraPhase.Enraged
        fight.shielded = false
        boss.transmog(npcTypes[hydra_npcs.enraged], Int.MAX_VALUE)
    }

    // The chamber -----------------------------------------------------------------------------

    @Test
    fun GameTestState.`the door turns away anyone under 95 Slayer`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            val door =
                door(deps, CoordGrid(HydraArena.DOOR_X, 10259, 0), deps.locTypes[hydra_locs.door])
            alice.setBaseLevel(stats.slayer, 94)
            alice.setCurrentLevel(stats.slayer, 99)
            alice.opLoc1(door)
            untilMessage(HydraScript.LEVEL_MESSAGE, alice)
            assertNull(deps.hydra.runOf(alice), "a boost does not count")
        }

    @Test
    fun GameTestState.`95 Slayer opens the door into the team's chamber with its Hydra`() =
        runHydraTest(enter = false) { deps, alice, bob ->
            val door =
                door(deps, CoordGrid(HydraArena.DOOR_X, 10259, 0), deps.locTypes[hydra_locs.door])
            alice.opLoc1(door)
            until("alice is inside", alice, timeout = 20) { deps.hydra.runOf(alice) != null }
            val run = chamber(deps, alice, bob)
            assertEquals(run.real(HydraArena.entry), alice.coords)
            assertEquals(HydraInstance.type, run.instance.type)
            val boss = checkNotNull(run.boss)
            assertEquals(hydra_npcs.serpentine.id, boss.type.id)
            assertEquals(run.real(HydraArena.spawn), boss.coords)
            deps.hydra.enter(bob)
            assertEquals(run, deps.hydra.runOf(bob), "the team shares it")
            assertEquals(WaveState.InWave, run.state)
        }

    @Test
    fun GameTestState.`the door is jammed while the Hydra lives`() =
        runHydraTest { deps, alice, bob ->
            val run = chamber(deps, alice, bob)
            val inside =
                door(
                    deps,
                    run.real(CoordGrid(HydraArena.DOOR_X, 10259, 0)),
                    deps.locTypes[hydra_locs.door],
                )
            alice.opLoc1(inside)
            untilMessage(HydraScript.DOOR_JAMMED, alice, timeout = 20)
            assertEquals(run, deps.hydra.runOf(alice))
            val boss = checkNotNull(run.boss)
            enrage(boss, checkNotNull(run.fight))
            boss.hitpoints = 0
            boss.queueDeath()
            until("it dies", alice, bob, timeout = 30) { run.dead }
            alice.opLoc1(inside)
            until("alice leaves", alice, bob, timeout = 20) { deps.hydra.runOf(alice) == null }
            assertEquals(HydraArena.exit, alice.coords)
        }

    @Test
    fun GameTestState.`two teams get chambers of their own`() = runHydraTest { deps, alice, _ ->
        val carol = registerPlayer(player = Player().apply { username = "carol" })
        carol.uuid = 703L
        carol.observerUUID = 703L
        deps.teams.createTeam(2, "Beta")
        deps.teams.assign("carol", 2)
        deps.hydra.enter(carol)
        val first = checkNotNull(deps.hydra.runOf(alice))
        val second = checkNotNull(deps.hydra.runOf(carol))
        assertTrue(first.instance !== second.instance)
    }

    // The fight ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`at 75 percent a head falls off and it comes back electric and shielded`() =
        runHydraTest { deps, alice, bob ->
            val run = chamber(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            val fight = checkNotNull(run.fight)
            fight.shielded = false
            // A little under, as it regenerates now and then.
            boss.hitpoints = boss.baseHitpointsLvl * 3 / 4 - 10
            until("it changes", alice, bob, timeout = 5) {
                boss.visType.id == hydra_npcs.to_electric.id
            }
            assertEquals(HydraPhase.Electric, fight.phase)
            assertTrue(fight.shielded, "each new form starts shielded")
            assertTrue(fight.transitioning)
            until("the electric form", alice, bob, timeout = 5) {
                boss.visType.id == hydra_npcs.electric.id
            }
        }

    @Test
    fun GameTestState.`it cannot die before it is enraged`() = runHydraTest { deps, alice, bob ->
        val run = chamber(deps, alice, bob)
        val boss = checkNotNull(run.boss)
        boss.hitpoints = 0
        boss.queueDeath()
        advance(ticks = 2)
        assertFalse(run.dead)
        assertTrue(boss.hitpoints >= 1)
    }

    @Test
    fun GameTestState.`a shielded Hydra takes a quarter of the damage`() =
        runHydraTest { deps, alice, bob ->
            val run = chamber(deps, alice, bob)
            val fight = checkNotNull(run.fight)
            assertTrue(fight.shielded)
            assertEquals(10, fight.reduce(40))
            assertEquals(0, fight.reduce(3))
        }

    @Test
    fun GameTestState.`killing it drops loot, counts the kill, and it is back for the team`() =
        runHydraTest { deps, alice, bob ->
            val run = chamber(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            val fight = checkNotNull(run.fight)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(hydra_npcs.serpentine.id to table))
            alice.teleport(run.real(CoordGrid(1360, 10260, 0)))
            boss.heroPoints(alice, 5)
            fight.firstAttackClock = 0
            enrage(boss, fight)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it dies", alice, bob, timeout = 30) { run.dead }
            assertEquals(WaveState.WaitingForNextWave, run.state)
            val dropAt = checkNotNull(run.dropAt)
            until("the loot lands", alice, bob, timeout = 20) {
                objRepo.findAll(dropAt).any { it.type == objs.bones.id }
            }
            until("the kill counts", alice, bob, timeout = 20) {
                deps.tracker.isComplete(alice, LeagueHydraTasksKill)
            }
            assertTrue(deps.tracker.isComplete(bob, LeagueHydraTasksKill), "for the whole team")
            assertTrue(alice.vars[hydra_varps.best_ticks] > 0, "a personal best is kept")
            val back =
                until("the next Hydra", alice, bob, timeout = 80) {
                    run.state == WaveState.InWave && run.boss != null && !run.dead
                }
            assertTrue(back in 20..60, "back after $back ticks")
        }

    // The ring's pieces -------------------------------------------------------------------------

    @Test
    fun GameTestState.`the ring's pieces come eye, fang, heart`() =
        runHydraTest { deps, alice, bob ->
            val run = chamber(deps, alice, bob)
            val boss = checkNotNull(run.boss)
            fun cut(): Set<Int> {
                val modify = NpcDropEvents.Modify(boss, alice)
                eventBus.publish(modify)
                return HydraScript.RING_PIECES.map { it.id }
                    .filter { modify.chanceMultipliers[it] == HydraScript.NEVER }
                    .toSet()
            }
            assertEquals(setOf(hydra_objs.hydra_fang.id, hydra_objs.hydra_heart.id), cut())
            val eye = DropResult(objTypes[hydra_objs.hydra_eye], 1)
            eventBus.publish(NpcDropEvents.Rolled(boss, alice, listOf(eye), boss.coords))
            assertEquals(1, alice.vars[hydra_varps.ring_pieces])
            assertEquals(setOf(hydra_objs.hydra_eye.id, hydra_objs.hydra_heart.id), cut())
            assertEquals(hydra_objs.hydra_eye.id, HydraScript.nextPiece(3).id, "then round again")
        }

    // Items -------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the three pieces make a brimstone ring`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            alice.inv[0] = InvObj(hydra_objs.hydra_eye)
            alice.inv[1] = InvObj(hydra_objs.hydra_fang)
            var made: Boolean? = null
            alice.withProtectedAccess { with(deps.items) { made = combineRing() } }
            advance()
            assertEquals(false, made, "a piece is missing")
            alice.inv[2] = InvObj(hydra_objs.hydra_heart)
            alice.withProtectedAccess { with(deps.items) { made = combineRing() } }
            advance()
            assertEquals(true, made)
            assertEquals(1, alice.inv.count { it.isType(hydra_objs.brimstone_ring) })
            assertTrue(HydraItemsScript.RING_PARTS.none { it in alice.inv })
        }

    @Test
    fun GameTestState.`the claw and a hasta make a dragon hunter lance`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            alice.inv[0] = InvObj(hydra_objs.hydra_claw)
            alice.inv[1] = InvObj(hydra_objs.zamorak_hasta)
            var made: Boolean? = null
            alice.withProtectedAccess { with(deps.items) { made = combineLance() } }
            advance()
            assertEquals(true, made)
            assertEquals(hydra_objs.dragonhunter_lance.id, alice.inv[0]?.id)
            assertNull(alice.inv[1])
        }

    @Test
    fun GameTestState.`a drake's claw on boots of stone makes boots of brimstone`() =
        runHydraTest(enter = false) { _, alice, _ ->
            alice.inv[0] = InvObj(hydra_objs.drake_claw)
            alice.inv[1] = InvObj(hydra_objs.boots_of_stone)
            useOn(alice, hydra_objs.drake_claw, 0, hydra_objs.boots_of_stone, 1)
            advance()
            assertEquals(1, alice.inv.count { it.isType(hydra_objs.boots_of_brimstone) })
            assertFalse(hydra_objs.drake_claw in alice.inv)
        }

    @Test
    fun GameTestState.`the machine makes ferocious gloves with a hammer, and back`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            val type = deps.locTypes[hydra_locs.gloves_machine]
            allocZoneCollision(HydraItemsScript.MACHINE_AT)
            deps.items.place()
            val info =
                findLocs(HydraItemsScript.MACHINE_AT).first {
                    it.id == hydra_locs.gloves_machine.id
                }
            val machine = BoundLocInfo(info, type)
            fun use(obj: ObjType) {
                val event = LocUEvents.Op(machine, machine, type, objTypes[obj], 0)
                alice.withProtectedAccess { eventBus.publish(this, event) }
            }
            fun feed(recipe: HydraItemsScript.GloveRecipe) {
                alice.withProtectedAccess { with(deps.items) { feedMachine(machine, recipe) } }
                advance(ticks = HydraItemsScript.MACHINE_DONE_TICK + 1)
            }
            val (make, revert) = HydraItemsScript.GLOVE_RECIPES
            alice.placeAt(HydraItemsScript.MACHINE_AT.translateX(1))
            alice.inv[0] = InvObj(hydra_objs.hydra_leather)
            feed(make)
            assertEquals(hydra_objs.hydra_leather.id, alice.inv[0]?.id, "no hammer")
            alice.inv[1] = InvObj(hydra_objs.hammer)
            feed(make)
            assertEquals(hydra_objs.ferocious_gloves.id, alice.inv[0]?.id)
            feed(revert)
            assertEquals(hydra_objs.hydra_leather.id, alice.inv[0]?.id)
            use(hydra_objs.hydra_leather)
            advance()
        }

    @Test
    fun GameTestState.`the heads go on a Slayer helmet once Use More Head is bought`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            alice.inv[0] = InvObj(hydra_objs.hydra_heads)
            alice.inv[1] = InvObj(hydra_objs.slayer_helm)
            useOn(alice, hydra_objs.hydra_heads, 0, hydra_objs.slayer_helm, 1)
            untilMessage(HydraItemsScript.HELM_LOCKED, alice)
            deps.slayer.setUnlocked(alice, SlayerUnlocks.USE_MORE_HEAD, true)
            useOn(alice, hydra_objs.hydra_heads, 0, hydra_objs.slayer_helm, 1)
            advance()
            assertEquals(1, alice.inv.count { it.isType(hydra_objs.slayer_helm_hydra) })
            assertFalse(hydra_objs.hydra_heads in alice.inv)
        }

    @Test
    fun GameTestState.`otto turns a spear into a hasta for 300,000 coins`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            deps.items.place()
            val otto = checkNotNull(npcRepo.findAll(HydraItemsScript.OTTO_AT).firstOrNull())
            alice.placeAt(HydraItemsScript.OTTO_AT.translateX(-1))
            alice.inv[0] = InvObj(hydra_objs.zamorak_spear)
            alice.inv[1] = InvObj(hydra_objs.coins, 300_000)
            alice.opNpc1(otto)
            advance(ticks = 2)
            // The topic, Otto's reply, the menu's first option (the spear), the question and the
            // price, then "Yes.".
            answer(alice, components.chat_right_pbutton)
            advance()
            answer(alice, components.chat_left_pbutton)
            advance()
            answer(alice, components.chatmenu_pbutton, 1)
            advance()
            answer(alice, components.chat_right_pbutton)
            advance()
            answer(alice, components.chat_left_pbutton)
            advance()
            answer(alice, components.chatmenu_pbutton, 1)
            advance()
            assertEquals(hydra_objs.zamorak_hasta.id, alice.inv[0]?.id)
            assertNull(alice.inv[1], "the coins are spent")
        }

    @Test
    fun GameTestState.`a bonecrusher crushes a kill's bones for half their experience`() =
        runHydraTest(enter = false) { _, alice, _ ->
            val npc = Npc(npcTypes[hydra_npcs.serpentine], alice.coords)
            val bones = objTypes[hydra_objs.hydra_bones]
            alice.inv[0] = InvObj(hydra_objs.bonecrusher)
            val before = alice.statMap.getXP(stats.prayer)
            val drops = mutableListOf(DropResult(bones, 2), DropResult(objTypes[objs.coins], 5))
            eventBus.publish(NpcDropEvents.Claim(npc, alice, drops))
            assertEquals(listOf(objs.coins.id), drops.map { it.obj.id })
            assertTrue(alice.statMap.getXP(stats.prayer) > before)

            // Turned off, it leaves them.
            val crusher = checkNotNull(alice.inv[0])
            alice.inv[0] =
                crusher.copy(vars = crusher.vars.withBits(bonecrusher_varobjs.inactive.bits, 1))
            val kept = mutableListOf(DropResult(bones, 1))
            eventBus.publish(NpcDropEvents.Claim(npc, alice, kept))
            assertEquals(1, kept.size)
        }

    @Test
    fun GameTestState.`the bonecrusher necklace restores prayer as it crushes`() =
        runHydraTest(enter = false) { _, alice, _ ->
            val npc = Npc(npcTypes[hydra_npcs.serpentine], alice.coords)
            alice.setBaseLevel(stats.prayer, 70)
            alice.setCurrentLevel(stats.prayer, 50)
            wear(alice, Wearpos.Front, InvObj(hydra_objs.bonecrusher_necklace))
            val drops = mutableListOf(DropResult(objTypes[hydra_objs.hydra_bones], 2))
            eventBus.publish(NpcDropEvents.Claim(npc, alice, drops))
            assertTrue(drops.isEmpty())
            assertEquals(58, alice.stat(stats.prayer), "4 a bone")
        }

    @Test
    fun GameTestState.`karuulm's floor burns without the right boots`() =
        runHydraTest(enter = false) { _, alice, _ ->
            val hot = CoordGrid(1330, 10230, 0)
            assertTrue(KaruulmHeatScript.inHeat(hot))
            assertFalse(KaruulmHeatScript.inHeat(CoordGrid(1311, 10189, 0)), "the entrance room")
            assertFalse(KaruulmHeatScript.inHeat(HydraArena.spawn), "the chamber")
            alice.placeAt(hot)
            assertFalse(KaruulmHeatScript.protected(alice))
            wear(alice, Wearpos.Feet, InvObj(hydra_objs.boots_of_brimstone))
            assertTrue(KaruulmHeatScript.protected(alice))
            alice.worn[Wearpos.Feet.slot] = null
            alice.softTimer(hydra_timers.heat, 1)
            val start = alice.hitpoints
            advance(ticks = 4)
            assertTrue(alice.hitpoints < start, "it burns")
        }

    @Test
    fun GameTestState.`wearing the Hydra's items completes their tasks`() =
        runHydraTest(enter = false) { deps, alice, _ ->
            val gear =
                listOf(
                    Wearpos.Feet to hydra_objs.boots_of_brimstone,
                    Wearpos.Hands to hydra_objs.ferocious_gloves,
                    Wearpos.RightHand to hydra_objs.dragonhunter_lance,
                    Wearpos.Ring to hydra_objs.brimstone_ring,
                    Wearpos.Front to hydra_objs.bonecrusher_necklace,
                )
            for ((slot, obj) in gear) {
                wear(alice, slot, InvObj(obj))
            }
            for ((task, _) in LeagueHydraTasks.GEAR) {
                assertTrue(deps.tracker.isComplete(alice, task), "task $task")
            }
        }

    private companion object {
        const val LeagueHydraTasksKill = 110
    }
}
