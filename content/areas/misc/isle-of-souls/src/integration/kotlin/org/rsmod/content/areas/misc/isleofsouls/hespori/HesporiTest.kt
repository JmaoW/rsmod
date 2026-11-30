package org.rsmod.content.areas.misc.isleofsouls.hespori

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.combat.commons.CombatAttack
import org.rsmod.api.combat.weapon.scripts.WeaponAttackStylesScript
import org.rsmod.api.combat.weapon.scripts.WeaponAttackTypesScript
import org.rsmod.api.combat.weapon.styles.AttackStyles
import org.rsmod.api.combat.weapon.types.AttackTypes
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.plugin.NpcDeathScript
import org.rsmod.api.drops.DropStack
import org.rsmod.api.drops.DropTable
import org.rsmod.api.drops.DropTables
import org.rsmod.api.hit.plugin.NpcHitScript
import org.rsmod.api.hit.plugin.PlayerHitScript
import org.rsmod.api.inv.LocUOpScript
import org.rsmod.api.npc.queueDeath
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.weapons.MagicWeapon
import org.rsmod.api.weapons.MeleeWeapon
import org.rsmod.api.weapons.RangedWeapon
import org.rsmod.api.weapons.WeaponRegistry
import org.rsmod.content.areas.misc.isleofsouls.instances.InstanceTargetScope
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromiseScript
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueEchoTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueHesporiTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueKillTasks
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.skills.farming.FarmingEvents
import org.rsmod.content.skills.farming.Farms
import org.rsmod.content.skills.farming.configs.FarmingLocs
import org.rsmod.content.skills.farming.configs.FarmingPatch
import org.rsmod.content.skills.farming.model.FarmingCrops
import org.rsmod.content.skills.farming.scripts.FarmingScript
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.type.obj.WeaponCategory
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid

class HesporiTest {
    private object HesporiModule : AbstractModule() {
        override fun configure() {
            bind(LeagueTeams::class.java).`in`(Scopes.SINGLETON)
            bind(TeamInstances::class.java).`in`(Scopes.SINGLETON)
            bind(HesporiFights::class.java).`in`(Scopes.SINGLETON)
            bind(HesporiScript::class.java).`in`(Scopes.SINGLETON)
            bind(AttackStyles::class.java).`in`(Scopes.SINGLETON)
            bind(AttackTypes::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps
    @Inject
    constructor(
        val teams: LeagueTeams,
        val instances: TeamInstances,
        val fights: HesporiFights,
        val farms: Farms,
        val tracker: LeagueTaskTracker,
        val dropTables: DropTables,
        val locRepo: LocRepository,
        val eventBus: EventBus,
    )

    /** alice (70 Farming, on a team of one) with a grown Hespori, outside her cave. */
    private fun GameTestState.runHesporiTest(body: GameTestScope.(Deps, Player) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            HesporiModule,
            HesporiScript::class,
            FarmingScript::class,
            LocUOpScript::class,
            EchoPromiseScript::class,
            LeagueEchoTasks::class,
            LeagueKillTasks::class,
            LeagueHesporiTasks::class,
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
            deps.teams.createTeam(1, "Alpha")
            deps.teams.assign("alice", 1)
            alice.stats[stats.farming] = 70
            alice.statMap.setXP(stats.farming, 0)
            topUp(alice)
            body(deps, alice)
        }

    private fun GameTestScope.topUp(player: Player) {
        player.stats[stats.hitpoints] = 99
        player.stats[stats.prayer] = 99
    }

    private fun GameTestScope.until(
        what: String,
        alice: Player,
        timeout: Int = 60,
        predicate: () -> Boolean,
    ) {
        var ticks = 0
        while (!predicate()) {
            check(ticks++ < timeout) { "never happened: $what" }
            topUp(alice)
            advance()
        }
    }

    /** bob, on alice's team, 70 Farming, not yet in the cave. */
    private fun GameTestScope.teammate(deps: Deps): Player {
        val bob = registerPlayer(CoordGrid(3200, 3200, 0))
        bob.username = "bob"
        bob.uuid = 702L
        bob.observerUUID = 702L
        deps.teams.assign("bob", 1)
        bob.stats[stats.farming] = 70
        topUp(bob)
        return bob
    }

    private fun growHespori(deps: Deps, player: Player) {
        val crop = FarmingCrops.of(org.rsmod.content.skills.farming.configs.PatchKind.Hespori)
        deps.farms.set(player, FarmingPatch.Hespori, deps.farms.planted(crop.first(), 0, 0))
    }

    /**
     * The patch in [run]'s cave, ready to be clicked. The test server loads no map locs, so the
     * first call puts the cave's patch where the map has it.
     */
    private fun GameTestScope.patchOf(run: HesporiRun, locRepo: LocRepository): BoundLocInfo {
        val coords = run.instance.region.normal[HesporiCave.patch]
        val info = findLoc(coords, FarmingLocs.hespori)
        if (info != null) {
            return BoundLocInfo(info, locTypes[FarmingLocs.hespori])
        }
        val loc =
            locRepo.add(
                coords,
                FarmingLocs.hespori,
                Int.MAX_VALUE,
                LocAngle.West,
                LocShape.CentrepieceStraight,
            )
        return BoundLocInfo(loc, locTypes[FarmingLocs.hespori])
    }

    /** alice digs at her grown Hespori in her cave; returns the run once it has risen. */
    private fun GameTestScope.wake(deps: Deps, alice: Player): Pair<HesporiRun, Npc> {
        growHespori(deps, alice)
        alice.inv[0] = InvObj(hespori_objs.spade)
        deps.fights.enterCave(alice, echo = false)
        val run = checkNotNull(deps.fights.runOf(alice))
        // The copy of the cave is built as she arrives: the patch goes in after that.
        advance(ticks = 2)
        val patch = patchOf(run, deps.locRepo)
        alice.telejump(run.instance.region.normal[HesporiCave.patch.translate(-1, 1)])
        advance()
        alice.opLoc1(patch)
        until("it wakes", alice) { run.boss != null }
        val fight = checkNotNull(run.fight)
        until("it is ready", alice) { fight.phase > 0 }
        return run to checkNotNull(run.boss)
    }

    // Types ------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`the Echo's types and Nature's reprisal are made from the cache's spares`() =
        runHesporiTest { _, _ ->
            val echo = npcTypes[hespori_npcs.echo_boss]
            assertEquals(EchoHesporiLook.NAME, echo.name)
            assertEquals(EchoHesporiLook.HITPOINTS, echo.hitpoints)
            assertEquals(EchoHesporiLook.COMBAT_LEVEL, echo.vislevel)
            assertEquals(listOf(EchoHesporiLook.MODEL), echo.models.toList())
            for (flower in listOf(hespori_npcs.echo_flower_open, hespori_npcs.echo_flower_closed)) {
                assertEquals(listOf(EchoHesporiLook.FLOWER_MODEL), npcTypes[flower].models.toList())
            }
            assertEquals("Hespori", npcTypes[hespori_npcs.boss].name)
            assertEquals(
                HesporiFights.FLOWER_HITPOINTS,
                npcTypes[hespori_npcs.flower_open].hitpoints,
            )
            val reprisal = objTypes[hespori_objs.reprisal]
            assertEquals(WeaponCategory.Salamander.id, reprisal.weaponCategory)
        }

    // The cave ---------------------------------------------------------------------------------

    @Test
    fun GameTestState.`a team shares one cave, and another team gets its own`() =
        runHesporiTest { deps, alice ->
            val bob = teammate(deps)
            val carol = registerPlayer(CoordGrid(3200, 3200, 0))
            carol.username = "carol"
            deps.teams.createTeam(2, "Beta")
            deps.teams.assign("carol", 2)
            deps.fights.enterCave(alice, echo = false)
            deps.fights.enterCave(bob, echo = false)
            deps.fights.enterCave(carol, echo = false)
            val a = checkNotNull(deps.fights.runOf(alice))
            assertTrue(deps.fights.runOf(bob) === a, "bob is in alice's cave")
            val c = checkNotNull(deps.fights.runOf(carol))
            assertNotEquals(a.instance.region.southWest, c.instance.region.southWest)
            assertEquals(4, a.flowers.size)
            assertTrue(a.flowers.all { !it.open })
            assertTrue(deps.fights.leave(alice))
        }

    // The fight --------------------------------------------------------------------------------

    @Test
    fun GameTestState
        .`digging wakes it, its buds open, and while they are open it takes nothing`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = wake(deps, alice)
            assertEquals(hespori_npcs.boss.id, boss.type.id)
            assertNull(run.hiddenPatch?.let { findLoc(it.coords, FarmingLocs.hespori) })
            assertTrue(run.flowers.all { it.open }, "the buds open at the start")
            assertEquals(0, deps.fights.landing(boss, 30), "immune")
            // One hit of anything kills a bud, which closes again.
            for (flower in run.flowers) {
                checkNotNull(flower.npc).queueHit(alice, 1, HitType.Melee, 1)
            }
            until("the buds are killed", alice) { run.flowers.none { it.open } }
            assertTrue(run.flowers.all { it.npc?.isSlotAssigned == true }, "they live on")
            assertEquals(30, deps.fights.landing(boss, 30), "it can be hurt now")
        }

    @Test
    fun GameTestState.`a hit that would pass 66 percent stops there and opens the buds`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = wake(deps, alice)
            run.flowers.forEach { checkNotNull(it.npc).let(deps.fights::flowerKilled) }
            boss.hitpoints = 210
            assertEquals(12, deps.fights.landing(boss, 100), "it stops at 198 (66%)")
            assertTrue(run.flowers.all { it.open })
            assertEquals(2, checkNotNull(run.fight).phase)
        }

    @Test
    fun GameTestState.`the vines root, six clicks break them, and unbroken they hit 40+`() =
        runHesporiTest { deps, alice ->
            val (run, _) = wake(deps, alice)
            val fight = checkNotNull(run.fight)
            fight.nextSpecialAt = 0
            fight.nextAttackAt = 0
            until("it entangles", alice) { fight.entangle != null }
            assertMessageSent("<col=ef1020>${HesporiFights.ENTANGLE_MESSAGE}</col>", alice)
            assertTrue(alice.isFrozen)
            val dest = alice.coords.translate(0, -2)
            repeat(HesporiFights.LOOSEN_MESSAGES + 1) {
                alice.moveGameClick(dest)
                topUp(alice)
                advance()
            }
            assertNull(fight.entangle, "freed")
            assertFalse(alice.isFrozen)
            assertMessageSent(HesporiFights.FREED_MESSAGE, alice)

            // Again, without struggling: the vines hit when they run out.
            fight.nextSpecialAt = 0
            fight.nextAttackAt = 0
            until("it entangles again", alice) { fight.entangle != null }
            fight.nextAttackAt = Int.MAX_VALUE
            topUp(alice)
            var worst = 0
            repeat(HesporiFights.ENTANGLE_TICKS + 4) {
                advance()
                worst = maxOf(worst, 99 - alice.hitpoints)
            }
            assertTrue(worst >= HesporiFights.ENTANGLE_MIN, "the vines hit $worst")
        }

    @Test
    fun GameTestState.`its spores are prayed down to a quarter`() = runHesporiTest { _, _ ->
        // 8 becomes 2 and 14 becomes 3 (wiki).
        assertEquals(2, 8 * HesporiFights.PRAYED_PERCENT / 100)
        assertEquals(3, 14 * HesporiFights.PRAYED_PERCENT / 100)
        assertEquals(listOf(100, 66, 33), HesporiFights.thresholds(echo = false))
        assertEquals(listOf(75, 50, 25), HesporiFights.thresholds(echo = true))
        assertTrue(HesporiFights.hurts(FlowerGuard.Melee, HitType.Ranged))
        assertFalse(HesporiFights.hurts(FlowerGuard.Melee, HitType.Melee))
        assertTrue(HesporiFights.hurts(FlowerGuard.RangedAndMagic, HitType.Melee))
        assertFalse(HesporiFights.hurts(FlowerGuard.RangedAndMagic, HitType.Magic))
        val middle = HesporiCave.middle
        assertEquals(0, HesporiFights.quarterOf(middle, middle.translate(-3, -3)))
        assertEquals(3, HesporiFights.quarterOf(middle, middle.translate(3, 3)))
    }

    // Death and the drops ----------------------------------------------------------------------

    @Test
    fun GameTestState.`it dies into the dead plant, which a spade clears for its drops and orb`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = wake(deps, alice)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(hespori_npcs.boss.id to table))
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it is dead", alice) { deps.farms.hesporiDefeated(alice) && run.boss == null }
            assertTrue(deps.tracker.isComplete(alice, LeagueHesporiTasks.TASK_KILL))
            assertTrue(run.flowers.none { it.open })
            val patch = patchOf(run, deps.locRepo)
            alice.inv[0] = InvObj(hespori_objs.spade)
            alice.opLoc1(patch)
            until("it is cleared", alice) { !deps.farms.hesporiDefeated(alice) }
            advance(ticks = 2)
            assertTrue(alice.inv.count(hespori_objs.orb) == 1, "the orb")
            assertTrue(alice.inv.count(objs.bones) == 1, "the table's drop")
            val xp = alice.statMap.getFineXP(stats.farming) / 10.0
            assertTrue(xp >= 12_600.0, "the farming experience: $xp")
        }

    @Test
    fun GameTestState.`a teammate who helped gets the kill count and a roll of their own`() =
        runHesporiTest { deps, alice ->
            val bob = teammate(deps)
            growHespori(deps, bob)
            val (run, boss) = wake(deps, alice)
            deps.fights.enterCave(bob, echo = false)
            assertTrue(deps.fights.runOf(bob) === run)
            assertTrue(run.owner === alice, "alice woke it, so it is hers")
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(hespori_npcs.boss.id to table))
            // bob did the most damage: the kill and the dead plant are still alice's.
            boss.heroPoints(bob, 50)
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it is dead", alice) { deps.farms.hesporiDefeated(alice) && run.boss == null }
            assertFalse(deps.farms.hesporiDefeated(bob), "bob's own patch is left alone")
            assertTrue(
                deps.farms.state(bob, FarmingPatch.Hespori).cropType != null,
                "bob's seed still grows",
            )
            assertEquals(1, bob.inv.count(objs.bones), "bob's roll, straight away")
            assertEquals(1, bob.inv.count(hespori_objs.orb), "and the orb")
            assertEquals(0, alice.inv.count(objs.bones), "alice's waits for the clearing")
            assertTrue(deps.tracker.isComplete(alice, LeagueHesporiTasks.TASK_KILL))
        }

    // The Echo ---------------------------------------------------------------------------------

    /** alice (with the orb) enters for the Echo; returns the run once it has risen. */
    private fun GameTestScope.echo(deps: Deps, alice: Player): Pair<HesporiRun, Npc> {
        growHespori(deps, alice)
        alice.inv[0] = InvObj(hespori_objs.orb)
        alice.inv[1] = InvObj(hespori_objs.spade)
        deps.fights.enterCave(alice, echo = true)
        val run = checkNotNull(deps.fights.runOf(alice))
        advance()
        patchOf(run, deps.locRepo)
        assertTrue(run.echo)
        assertNull(deps.farms.state(alice, FarmingPatch.Hespori).cropType, "the patch is emptied")
        until("the Echo rises", alice) { run.boss != null }
        advance(ticks = HesporiFights.RISE_TICKS + 1)
        return run to checkNotNull(run.boss)
    }

    @Test
    fun GameTestState.`a teammate with no orb joins the Echo and shares its kill`() =
        runHesporiTest { deps, alice ->
            val bob = teammate(deps)
            growHespori(deps, bob)
            val (run, boss) = echo(deps, alice)
            assertFalse(hespori_objs.orb in bob.inv)
            deps.fights.enterCave(bob, echo = false)
            assertTrue(deps.fights.runOf(bob) === run, "bob is in the Echo's cave")
            assertTrue(run.owner === alice)
            assertTrue(
                deps.farms.state(bob, FarmingPatch.Hespori).cropType != null,
                "bob's patch is not emptied",
            )
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(hespori_npcs.echo_boss.id to table))
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it is dead", alice) { deps.farms.hesporiDefeated(alice) && run.boss == null }
            assertEquals(1, alice.vars[hespori_varps.echo_kills])
            assertEquals(1, bob.vars[hespori_varps.echo_kills], "bob's echo kill count")
            assertEquals(1, bob.inv.count(objs.bones), "bob's roll")
            assertEquals(0, bob.vars[hespori_varps.echo_dead], "nothing for bob to clear")
        }

    @Test
    fun GameTestState.`the Echo has 14 flowers, which open at 75 percent with their prayers`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = echo(deps, alice)
            assertEquals(hespori_npcs.echo_boss.id, boss.type.id)
            assertEquals(14, run.flowers.size)
            assertTrue(run.flowers.none { it.open }, "nothing opens at the start")
            boss.hitpoints = 700
            assertEquals(25, deps.fights.landing(boss, 100), "it stops at 675 (75%)")
            assertTrue(run.flowers.all { it.open })
            for (flower in run.flowers) {
                val expected =
                    if (flower.side == FlowerSide.East) FlowerGuard.Melee
                    else FlowerGuard.RangedAndMagic
                assertEquals(expected, flower.guard, "${flower.side} at ${flower.spot}")
            }
            // A melee hit does nothing to an east flower; ranged kills it.
            val east = run.flowers.first { it.side == FlowerSide.East }
            val npc = checkNotNull(east.npc)
            npc.queueHit(alice, 1, HitType.Melee, 5)
            advance(ticks = 2)
            assertTrue(east.open, "melee is prayed against")
            npc.queueHit(alice, 1, HitType.Ranged, 1)
            until("the east flower dies", alice) { !east.open }
        }

    @Test
    fun GameTestState.`at 50 percent the east flowers and four to six others open, melee-proof`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = echo(deps, alice)
            val fight = checkNotNull(run.fight)
            fight.phase = 1
            boss.hitpoints = 460
            assertEquals(10, deps.fights.landing(boss, 100), "it stops at 450 (50%)")
            val open = run.flowers.filter { it.open }
            assertTrue(open.count { it.side == FlowerSide.East } == 4)
            val others = open.count { it.side != FlowerSide.East }
            assertTrue(others in 4..6, "others: $others")
            assertTrue(open.all { it.guard == FlowerGuard.Melee })
        }

    @Test
    fun GameTestState
        .`the Echo's 30th kill promises Nature's reprisal, given when it is cleared`() =
        runHesporiTest { deps, alice ->
            val (run, boss) = echo(deps, alice)
            val table = DropTable("test", always = listOf(DropStack(objTypes[objs.bones], 1, 1)))
            deps.dropTables.replaceAll(mapOf(hespori_npcs.echo_boss.id to table))
            VarPlayerIntMapSetter.set(
                alice,
                hespori_varps.echo_kills,
                EchoPromises.HESPORI.promisedKill - 1,
            )
            boss.heroPoints(alice, 5)
            boss.hitpoints = 0
            boss.queueDeath()
            until("it is dead", alice) { deps.farms.hesporiDefeated(alice) && run.boss == null }
            assertEquals(EchoPromises.HESPORI.promisedKill, alice.vars[hespori_varps.echo_kills])
            assertEquals(1, alice.vars[hespori_varps.echo_dead])
            assertTrue(deps.tracker.isComplete(alice, 1790), "an echo boss")
            assertTrue(deps.tracker.isComplete(alice, LeagueHesporiTasks.TASK_ECHO_KILL))
            alice.opLoc1(patchOf(run, deps.locRepo))
            until("it is cleared", alice) { !deps.farms.hesporiDefeated(alice) }
            advance(ticks = 2)
            assertEquals(1, alice.inv.count(hespori_objs.reprisal_uncharged), "the promise")
            assertEquals(1, alice.vars[hespori_varps.echo_reprisal])
            assertEquals(0, alice.vars[hespori_varps.echo_dead])
            assertTrue(deps.tracker.isComplete(alice, LeagueHesporiTasks.TASK_REPRISAL))
        }

    // Seeds ------------------------------------------------------------------------------------

    @Test
    fun GameTestState.`finishing a harvest can turn up a Hespori seed`() =
        runHesporiTest { deps, alice ->
            val guam = FarmingCrops.byKey("guam")!!
            // The roll is 1 in 25: an unqueued roll is 0, a find.
            deps.eventBus.publish(FarmingEvents.HarvestDone(alice, FarmingPatch.Herb, guam, 3))
            assertEquals(1, alice.inv.count(hespori_objs.seed))
            random.next = 7
            deps.eventBus.publish(FarmingEvents.HarvestDone(alice, FarmingPatch.Herb, guam, 3))
            assertEquals(1, alice.inv.count(hespori_objs.seed), "no find this time")
        }

    // Nature's reprisal ------------------------------------------------------------------------

    @Test
    fun GameTestState.`Nature's reprisal spends a charge an attack and uncharges at the last`() =
        runHesporiTest { _, alice ->
            assertEquals(31, NaturesReprisal.magicMaxHit(99))
            assertEquals(23, NaturesReprisal.magicMaxHit(75))
            val charged = NaturesReprisal.withCharges(InvObj(hespori_objs.reprisal_uncharged, 1), 2)
            assertEquals(2, NaturesReprisal.charges(charged))
            alice.worn[Wearpos.RightHand.slot] = charged
            assertTrue(NaturesReprisal.spend(alice))
            assertEquals(1, NaturesReprisal.charges(alice.worn[Wearpos.RightHand.slot]))
            assertTrue(NaturesReprisal.spend(alice))
            val after = checkNotNull(alice.worn[Wearpos.RightHand.slot])
            assertEquals(hespori_objs.reprisal_uncharged.id, after.id)
            assertFalse(NaturesReprisal.spend(alice))
            assertEquals(
                NaturesReprisal.MAX_CHARGES,
                NaturesReprisal.charges(NaturesReprisal.withCharges(charged, 99_999)),
            )
        }

    @Test
    fun GameTestState.`one obj can have a melee, a ranged and a magic weapon`() =
        runHesporiTest { _, _ ->
            val registry = WeaponRegistry()
            val obj = InvObj(hespori_objs.reprisal)
            val type = objTypes[hespori_objs.reprisal]
            val melee =
                object : MeleeWeapon {
                    override suspend fun ProtectedAccess.attack(
                        target: Npc,
                        attack: CombatAttack.Melee,
                    ) = true

                    override suspend fun ProtectedAccess.attack(
                        target: Player,
                        attack: CombatAttack.Melee,
                    ) = true
                }
            val ranged =
                object : RangedWeapon {
                    override suspend fun ProtectedAccess.attack(
                        target: Npc,
                        attack: CombatAttack.Ranged,
                    ) = true

                    override suspend fun ProtectedAccess.attack(
                        target: Player,
                        attack: CombatAttack.Ranged,
                    ) = true
                }
            val magic =
                object : MagicWeapon {
                    override suspend fun ProtectedAccess.attack(
                        target: Npc,
                        attack: CombatAttack.Staff,
                    ) = true

                    override suspend fun ProtectedAccess.attack(
                        target: Player,
                        attack: CombatAttack.Staff,
                    ) = true
                }
            assertEquals(WeaponRegistry.Result.Add.Success, registry.add(type, melee))
            assertEquals(WeaponRegistry.Result.Add.Success, registry.add(type, ranged))
            assertEquals(WeaponRegistry.Result.Add.Success, registry.add(type, magic))
            assertEquals(WeaponRegistry.Result.Add.AlreadyAdded, registry.add(type, melee))
            assertNotNull(registry.getMelee(obj))
            assertNotNull(registry.getRanged(obj))
            assertNotNull(registry.getMagic(obj))
        }
}
