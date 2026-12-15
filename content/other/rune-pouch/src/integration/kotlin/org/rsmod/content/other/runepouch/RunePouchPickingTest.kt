package org.rsmod.content.other.runepouch

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.obj.plugin.ObjTakePlugin
import org.rsmod.api.player.events.interact.ObjDefaultEvents
import org.rsmod.api.player.events.interact.OpDefaultEvent
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.spells.MagicSpellModule
import org.rsmod.api.spells.runes.combo.ComboRuneRepository
import org.rsmod.api.spells.runes.combo.ComboRuneScript
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneScript
import org.rsmod.api.spells.runes.fake.FakeRuneRepository
import org.rsmod.api.spells.runes.fake.FakeRuneScript
import org.rsmod.api.spells.runes.staves.StaffSubstituteRepository
import org.rsmod.api.spells.runes.staves.StaffSubstituteScript
import org.rsmod.api.spells.runes.subs.RuneSubstituteRepository
import org.rsmod.api.spells.runes.subs.RuneSubstituteScript
import org.rsmod.api.spells.runes.unlimited.UnlimitedRuneRepository
import org.rsmod.api.spells.runes.unlimited.UnlimitedRuneScript
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.skills.runecraft.scripts.Runecrafting
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.map.CoordGrid

/** "Rune-picking behaviour": ground pickups and altar runes into a pouch holding the same rune. */
class RunePouchPickingTest {
    class Deps @Inject constructor(val compact: CompactRuneRepository)

    private object PouchModule : AbstractModule() {
        override fun configure() {
            install(MagicSpellModule())
            for (repository in RUNE_REPOSITORIES) {
                bind(repository.java).`in`(Scopes.SINGLETON)
            }
        }
    }

    private companion object {
        val RUNE_REPOSITORIES =
            listOf(
                ComboRuneRepository::class,
                CompactRuneRepository::class,
                FakeRuneRepository::class,
                RuneSubstituteRepository::class,
                StaffSubstituteRepository::class,
                UnlimitedRuneRepository::class,
            )
        val COORDS = CoordGrid(0, 50, 50, 34, 31)
    }

    private fun GameTestState.runPickingTest(body: GameTestScope.(Deps) -> Unit) =
        runInjectedGameTest(
            Deps::class,
            PouchModule,
            RunePouchScript::class,
            ObjTakePlugin::class,
            Runecrafting::class,
            ComboRuneScript::class,
            CompactRuneScript::class,
            FakeRuneScript::class,
            RuneSubstituteScript::class,
            StaffSubstituteScript::class,
            UnlimitedRuneScript::class,
        ) { deps ->
            player.teleport(COORDS)
            player.clearInv()
            player.observerUUID = player.uuid
            body(deps)
        }

    private fun GameTestScope.obj(internal: String): UnpackedObjType =
        objTypes.values.first { it.internalName == internal }

    private fun GameTestScope.runePicking(on: Boolean) {
        VarPlayerIntMapSetter.set(player, varbits.take_runes_toggle, if (on) 1 else 0)
    }

    /** Carries a rune pouch holding [count] of [rune] in slot 1. */
    private fun GameTestScope.pouchWith(deps: Deps, rune: ObjType, count: Int) {
        player.inv[27] = InvObj(objs.rune_pouch)
        RunePouchSlots.set(player, 0, checkNotNull(deps.compact[rune]), count)
    }

    private fun GameTestScope.pouchCount(deps: Deps, rune: ObjType): Int {
        val compactId = checkNotNull(deps.compact[rune])
        val slot = RunePouchSlots.slotOf(player, compactId, RunePouchSlots.DIVINE_SLOTS)
        return if (slot < 0) 0 else RunePouchSlots.quantity(player, slot)
    }

    /** Puts [count] of [type] on the player's tile and takes it with the default Take. */
    private fun GameTestScope.pickUp(type: ObjType, count: Int) {
        val obj = objRepo.add(type, player.coords, 100, player, count)
        val take =
            checkNotNull(
                eventBus.suspend[ObjDefaultEvents.Op3::class.java, OpDefaultEvent.ID.toLong()]
            )
        player.withProtectedAccess { take(ObjDefaultEvents.Op3(obj)) }
    }

    private fun GameTestScope.invCount(type: ObjType): Int = player.inv.count(objTypes[type])

    @Test
    fun GameTestState.`a picked-up rune goes into the pouch holding it`() = runPickingTest { deps ->
        val air = obj("airrune")
        runePicking(true)
        pouchWith(deps, air, 100)

        pickUp(air, 25)

        check(pouchCount(deps, air) == 125) {
            "Expected 125 in the pouch: ${pouchCount(deps, air)}"
        }
        check(invCount(air) == 0) { "Expected none in the inventory: ${invCount(air)}" }
    }

    @Test
    fun GameTestState.`with rune-picking off it goes into the inventory`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(false)
            pouchWith(deps, air, 100)

            pickUp(air, 25)

            check(pouchCount(deps, air) == 100) { "The pouch should be unchanged." }
            check(invCount(air) == 25) { "Expected 25 in the inventory: ${invCount(air)}" }
        }

    @Test
    fun GameTestState.`a rune the pouch does not hold goes into the inventory`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            val fire = obj("firerune")
            runePicking(true)
            pouchWith(deps, air, 100)

            pickUp(fire, 10)

            check(pouchCount(deps, fire) == 0) { "An empty slot should not be filled." }
            check(invCount(fire) == 10) { "Expected 10 fire runes in the inventory." }
        }

    @Test
    fun GameTestState.`what the slot can't hold goes into the inventory`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(true)
            pouchWith(deps, air, RunePouchSlots.MAX_AMOUNT - 20)

            pickUp(air, 50)

            check(pouchCount(deps, air) == RunePouchSlots.MAX_AMOUNT) { "Expected a full slot." }
            check(invCount(air) == 30) {
                "Expected the other 30 in the inventory: ${invCount(air)}"
            }
        }

    @Test
    fun GameTestState.`a full inventory still takes runes into the pouch`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(true)
            pouchWith(deps, air, 100)
            val dagger = obj("bronze_dagger")
            for (slot in 0 until 27) {
                player.inv[slot] = InvObj(dagger)
            }

            pickUp(air, 25)

            check(pouchCount(deps, air) == 125) { "Expected 125 in the pouch." }
        }

    @Test
    fun GameTestState.`without a pouch the rune goes into the inventory`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(true)
            RunePouchSlots.set(player, 0, checkNotNull(deps.compact[air]), 100)

            pickUp(air, 25)

            check(RunePouchSlots.quantity(player, 0) == 100) { "The pouch should be unchanged." }
            check(invCount(air) == 25) { "Expected 25 in the inventory." }
        }

    @Test
    fun GameTestState.`runes made at an altar go into the pouch holding them`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(true)
            pouchWith(deps, air, 100)
            repeat(5) { player.inv[it] = InvObj(obj("blankrune")) }
            player.stats[stats.runecrafting] = 1
            val type = locTypes.values.first { it.internalName == "air_altar" }
            val altar = placeMapLoc(COORDS, type)
            player.teleport(altar.coords.translateX(-1))

            player.opLoc1(altar)
            advance()

            check(pouchCount(deps, air) == 105) {
                "Expected 105 in the pouch: ${pouchCount(deps, air)}"
            }
            check(invCount(air) == 0) { "Expected none in the inventory: ${invCount(air)}" }
            check(invCount(obj("blankrune")) == 0) { "Expected the essence to be used." }
        }

    @Test
    fun GameTestState.`altar runes go into the inventory with rune-picking off`() =
        runPickingTest { deps ->
            val air = obj("airrune")
            runePicking(false)
            pouchWith(deps, air, 100)
            repeat(5) { player.inv[it] = InvObj(obj("blankrune")) }
            player.stats[stats.runecrafting] = 1
            val type = locTypes.values.first { it.internalName == "air_altar" }
            val altar = placeMapLoc(COORDS, type)
            player.teleport(altar.coords.translateX(-1))

            player.opLoc1(altar)
            advance()

            check(pouchCount(deps, air) == 100) { "The pouch should be unchanged." }
            check(invCount(air) == 5) { "Expected 5 in the inventory: ${invCount(air)}" }
        }
}
