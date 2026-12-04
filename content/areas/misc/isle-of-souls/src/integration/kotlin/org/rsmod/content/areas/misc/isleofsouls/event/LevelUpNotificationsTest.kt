package org.rsmod.content.areas.misc.isleofsouls.event

import com.google.inject.AbstractModule
import com.google.inject.Scopes
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.stats
import org.rsmod.api.testing.GameTestState

class LevelUpNotificationsTest {
    private object SingletonModule : AbstractModule() {
        override fun configure() {
            bind(LevelUpNotifications::class.java).`in`(Scopes.SINGLETON)
        }
    }

    class Deps @Inject constructor(val notifications: LevelUpNotifications)

    @Test
    fun GameTestState.`a level-up sends the chat message and opens the pop-up`() =
        runInjectedGameTest(Deps::class) { deps ->
            deps.notifications.login(player)
            deps.notifications.announce(player, stats.attack, 10)
            assertMessageSent(
                "Congratulations, you've just advanced your Attack level. You are now level 10."
            )

            deps.notifications.tick()
            assertTrue(player.ui.containsModal(levelup_interfaces.display))

            deps.notifications.continued(player)
            assertFalse(player.ui.containsModal(levelup_interfaces.display))
        }

    @Test
    fun GameTestState.`level 99 says the highest possible level`() =
        runInjectedGameTest(Deps::class) { deps ->
            deps.notifications.login(player)
            deps.notifications.announce(player, stats.mining, 99)
            assertMessageSent(
                "Congratulations, you've reached the highest possible Mining level of 99."
            )
        }

    @Test
    fun GameTestState.`disabling the interface keeps the message but skips the pop-up`() =
        runInjectedGameTest(Deps::class) { deps ->
            deps.notifications.login(player)
            deps.notifications.store(player, 1)
            assertFalse(deps.notifications.popupsEnabled(player))

            deps.notifications.announce(player, stats.fishing, 20)
            assertMessageSent(
                "Congratulations, you've just advanced your Fishing level. You are now level 20."
            )
            deps.notifications.tick()
            assertFalse(player.ui.containsModal(levelup_interfaces.display))

            deps.notifications.store(player, 0)
            assertTrue(deps.notifications.popupsEnabled(player))
        }

    @Test
    fun GameTestState.`the script opens the pop-up on the next tick and closes it on Continue`() =
        runInjectedGameTest(Deps::class, SingletonModule, LevelUpScript::class) { deps ->
            deps.notifications.login(player)
            deps.notifications.announce(player, stats.cooking, 30)
            advance()
            assertTrue(player.ui.containsModal(levelup_interfaces.display))

            deps.notifications.continued(player)
            advance()
            assertFalse(player.ui.containsModal(levelup_interfaces.display))
        }
}
