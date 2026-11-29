package org.rsmod.content.areas.misc.isleofsouls.prayer

import com.google.inject.AbstractModule
import com.google.inject.Provides
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.timers
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.events.PlayerTimerEvent
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.content.interfaces.prayer.tab.PrayerRepository
import org.rsmod.content.interfaces.prayer.tab.scripts.PrayerDrainScript
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.type.obj.ObjTypeList

private object DrainPrayerRepositoryModule : AbstractModule() {
    @Provides
    fun repository(enumResolver: EnumTypeMapResolver, objTypes: ObjTypeList): PrayerRepository {
        val repo = PrayerRepository(enumResolver, objTypes)
        repo.load()
        return repo
    }
}

/**
 * Boss attacks (Vasa, Olm, Akkha, the Wardens, Sol Heredit, ...) switch protection prayers off by
 * writing their varbits directly, which leaves the prayer drain timer running. The drain used to
 * throw "Prayer drain timer should have been manually cleared." on the next tick.
 */
class PrayerDrainSwitchOffTest {
    private fun GameTestState.runDrainTest(body: GameTestScope.() -> Unit) =
        runInjectedGameTest(
            PrayerRepository::class,
            DrainPrayerRepositoryModule,
            PrayerDrainScript::class,
        ) { _ ->
            body()
        }

    private fun GameTestScope.fireDrain() {
        eventBus.publish(PlayerTimerEvent.Soft(player, timers.prayer_drain.id))
    }

    @Test
    fun GameTestState.`a prayer switched off by a boss stops the drain timer`() = runDrainTest {
        VarPlayerIntMapSetter.set(player, varbits.protect_from_magic, 1)
        VarPlayerIntMapSetter.set(player, varbits.quickprayer_active, 1)
        player.softTimer(timers.prayer_drain, 1)

        // What Vasa's prayer block does.
        VarPlayerIntMapSetter.set(player, varbits.protect_from_magic, 0)
        fireDrain()

        assertNull(player.softTimerRemaining(timers.prayer_drain))
        assertEquals(0, player.vars[varbits.prayer_drain_counter])
        assertEquals(0, player.vars[varbits.quickprayer_active])
    }

    @Test
    fun GameTestState.`the drain keeps running while a prayer is still on`() = runDrainTest {
        VarPlayerIntMapSetter.set(player, varbits.protect_from_magic, 1)
        VarPlayerIntMapSetter.set(player, varbits.protect_from_melee, 1)
        player.softTimer(timers.prayer_drain, 1)

        // Only one of the two is knocked off.
        VarPlayerIntMapSetter.set(player, varbits.protect_from_magic, 0)
        fireDrain()

        assertNotNull(player.softTimerRemaining(timers.prayer_drain))
        assertEquals(1, player.vars[varbits.protect_from_melee])
    }
}
