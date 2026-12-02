package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onApNpc2
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc2
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.game.entity.Npc
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Slayer Tower, on the real map (Morytania, x 3405-3452, z 3529-3580, three floors). It is not
 * part of the isle: players reach it only through Raulyn in its basement (the isle's Slayer Tower
 * Basement dungeon), who puts them just inside the front doors, and the doors never open. The way
 * back is the tower's own ladder down to the basement, whose ladder up returns to the isle. The
 * staircases and spiked chains between its floors are `Dungeon.links`.
 */
object SlayerTower {
    /** Just inside the front doors (3428-3429, 3535), on the ground floor. */
    val arrival = CoordGrid(3428, 3537, 0)

    /** On the top floor, in front of the roof entrance (a 4x4 at 3426, 3542). */
    val roofFront = CoordGrid(3427, 3541, 2)

    /** Wiki: 75 Slayer to face the Grotesque Guardians (boosts count). */
    const val SLAYER_LEVEL = 75
}

/**
 * Raulyn, the front doors, the windows that lead outside, and the roof entrance. The roof entrance
 * is locked until a brittle key (a drop of the tower's gargoyles, see `GuardianItemsScript`) is
 * used on it, which unlocks it for good (the cache's `gargboss_unlocked_roof` varbit, saved). Going
 * through it needs 75 Slayer and no Slayer task (as in Raging Echoes); a player carrying the
 * Morytania echo orb is asked whether to face the Guardians or their Echo. The orb is never used
 * up.
 */
class SlayerTowerScript
@Inject
constructor(private val guardians: GrotesqueGuardians, private val echo: EchoGrotesqueGuardians) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onOpNpc1(guardian_npcs.raulyn) { talkToRaulyn(it.npc) }
        onOpNpc2(guardian_npcs.raulyn) { goUp() }
        onApNpc2(guardian_npcs.raulyn) { apRange(-1) }

        onOpLoc1(guardian_locs.tower_door) { doorsShut() }
        onOpLoc1(guardian_locs.tower_door_mirror) { doorsShut() }
        onOpLoc1(guardian_locs.window_down) { mes(WINDOW_MESSAGE) }
        onOpLoc1(guardian_locs.window_through) { mes(WINDOW_MESSAGE) }
        onOpLoc1(guardian_locs.gravestone_chest) { mes(CHEST_MESSAGE) }

        onOpLoc2(guardian_locs.roof_entrance_locked) { unlock() }
        onOpLocU(guardian_locs.roof_entrance_locked, guardian_objs.brittle_key) { unlock() }
        onOpLoc1(guardian_locs.roof_entrance_unlocked) { goThrough() }
    }

    /**
     * Raulyn's talk, in our own words: he served the tower's builder, and takes players up into the
     * tower, warning them that it is cut off from the isle.
     */
    private suspend fun ProtectedAccess.talkToRaulyn(npc: Npc) {
        startDialogue(npc) {
            chatNpc(
                neutral,
                "Another visitor. Few come down here who do not mean to kill something.",
            )
            val choice =
                choice3("Can you take me up into the tower?", 1, "Who are you?", 2, "Goodbye.", 3)
            when (choice) {
                1 -> {
                    chatNpc(
                        neutral,
                        "I can. But the tower stands far from your island, and its doors are " +
                            "sealed. The only way back is the ladder down to this cellar.",
                    )
                    val go = choice2("Take me up.", true, "Not yet.", false)
                    if (!go) {
                        return@startDialogue
                    }
                    chatNpc(neutral, "Mind the gargoyles on the top floor.")
                }
                2 -> {
                    chatNpc(
                        sad,
                        "Raulyn. I served Viggora, who raised this tower long ago. I serve it still.",
                    )
                    return@startDialogue
                }
                else -> return@startDialogue
            }
        }
        goUp()
    }

    /** Raulyn's own travel option: takes the player up into the tower without the talk. */
    private fun ProtectedAccess.goUp() {
        if (player.coords.level == RAULYN_LEVEL) {
            telejump(SlayerTower.arrival)
            mes(ARRIVAL_MESSAGE)
        }
    }

    private fun ProtectedAccess.doorsShut() {
        mes(DOORS_MESSAGE)
    }

    /** The brittle key on the locked roof entrance unlocks it for good. */
    private fun ProtectedAccess.unlock() {
        if (player.vars[guardian_varbits.roof_unlocked] == 1) {
            return
        }
        if (guardian_objs.brittle_key !in player.inv) {
            mes(LOCKED_MESSAGE)
            return
        }
        invDel(player.inv, guardian_objs.brittle_key, 1)
        VarPlayerIntMapSetter.set(player, guardian_varbits.roof_unlocked, 1)
        mes(UNLOCKED_MESSAGE)
    }

    private suspend fun ProtectedAccess.goThrough() {
        if (player.vars[guardian_varbits.roof_unlocked] != 1) {
            mes(LOCKED_MESSAGE)
            return
        }
        if (player.stat(stats.slayer) < SlayerTower.SLAYER_LEVEL) {
            mes("You need a Slayer level of ${SlayerTower.SLAYER_LEVEL} to face the Guardians.")
            return
        }
        var director: GrotesqueGuardians = guardians
        val hasOrb = guardian_objs.orb in player.inv
        // A teammate already in the Echo's lair opened it for the whole team: no orb needed.
        val teamInEcho = echo.teamInside(player)
        if (hasOrb || teamInEcho) {
            var chooseEcho = false
            val title =
                if (hasOrb) {
                    "The echo orb hums. What will you face?"
                } else {
                    "Your team is facing the Echo. What will you face?"
                }
            startDialogue {
                chooseEcho =
                    choice2(
                        "The Grotesque Guardians.",
                        false,
                        "${EchoGuardianLook.NAME}.",
                        true,
                        title = title,
                    )
            }
            if (chooseEcho) {
                director = echo
            }
        }
        when (director.enter(player)) {
            EnterResult.Entered -> {}
            EnterResult.AlreadyInside -> mes("You are already on the roof.")
            EnterResult.NoSpace -> mes("There is no room for another roof right now. Try again.")
            EnterResult.InvalidEntry -> mes("The way to the roof is blocked.")
        }
    }

    companion object {
        /** Raulyn stands on level 3 of the basement's map square. */
        const val RAULYN_LEVEL = 3

        const val ARRIVAL_MESSAGE =
            "Raulyn takes you up into the Slayer Tower. The ladder down is your way back."
        const val DOORS_MESSAGE =
            "The doors are sealed shut. The ladder down to the basement is the way back."
        const val WINDOW_MESSAGE = "That leads outside the tower, and you cannot leave it that way."
        const val CHEST_MESSAGE = "The chest is empty: nothing here is lost when you die."
        const val LOCKED_MESSAGE = "The roof entrance is locked. A brittle key would open it."
        const val UNLOCKED_MESSAGE =
            "The brittle key crumbles as you turn it. The roof entrance is unlocked for good."
    }
}
