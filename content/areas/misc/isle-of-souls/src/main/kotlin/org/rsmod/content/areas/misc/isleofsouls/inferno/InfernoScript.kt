package org.rsmod.content.areas.misc.isleofsouls.inferno

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onApLoc1
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerQueue
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveScript
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.cave_npcs
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.morulrek.morulrek_npcs
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Inferno's entrance and exit handlers, and the timer that runs an Inferno. The way in is the
 * real pit in the middle of Mor Ul Rek's inner city: a 6x6 multiloc that only shows "Jump-in" to a
 * player who has given up a fire cape to TzHaar-Ket-Keh (`MorUlRekScript`). Who may enter is
 * [InfernoUnlock]; the run itself is [Inferno].
 *
 * The jump and the fall are as recorded (tsps `Entry.Inferno.js`, rsprox 20261116T222326, three
 * runs the same each time): the player walks to [InfernoArena.jumpTile] and, the tick after they
 * get there, leaps 11 tiles north into the chasm. Message boxes without a continue button tell the
 * fall while the screen fades out and back in around the landing in the centre of the arena, and
 * the player is held still until the last box closes. Times are in ticks from the leap.
 */
class InfernoScript
@Inject
constructor(
    private val inferno: Inferno,
    private val zuk: InfernoZuk,
    private val unlock: InfernoUnlock,
    private val instances: TeamInstances,
    private val npcTypes: NpcTypeList,
    private val collision: CollisionFlagMap,
) : PluginScript() {
    private val logger = InlineLogger()

    /** The players in the middle of a jump into the chasm, by account. */
    private val falling = HashSet<Int>()

    override fun ScriptContext.startup() {
        instances.register(InfernoInstance.type)
        inferno.settings = InfernoSettings.load()
        logger.info { "Inferno mode: ${inferno.settings.mode.key}" }

        // The pit's rim cannot be walked to, so the pit is used from range (the rim does not block
        // line of sight) and the player then walks to the spot they jump from.
        onApLoc1(inferno_locs.entrance) {
            if (isWithinApRange(it.loc, PIT_RANGE)) {
                jumpIn()
            }
        }
        onOpLoc1(inferno_locs.entrance) { jumpIn() }
        onOpLoc1(inferno_locs.exit) { leaveInferno() }
        onOpLoc2(inferno_locs.exit) { leaveInferno() }

        onPlayerSoftTimer(inferno_timers.tick) {
            if (!inferno.tick(player)) {
                player.clearSoftTimer(inferno_timers.tick)
                player.client.resetNpcViewDistance()
                zuk.hideHud(player)
            }
        }
        onPlayerLogout {
            falling -= player.accountId
            inferno.sweep(except = player)
        }
        onPlayerLogin {
            unlock.syncClient(player)
            outOfThePit(player)
        }

        onPlayerQueue(inferno_queues.zuk_intro) { zukIntro() }
        onPlayerQueue(inferno_queues.win) { gatekeeperSays(WIN_TEXT) }
    }

    private suspend fun ProtectedAccess.jumpIn() {
        if (!unlock.isUnlocked(player)) {
            mes("TzHaar-Ket-Keh will not let you in until you have given up a fire cape.")
            return
        }
        if (inferno.runOf(player) != null) {
            mes("You are already in the Inferno.")
            return
        }
        if (player.accountId in falling) {
            return
        }
        if (!walkToJumpTile()) {
            return
        }
        falling += player.accountId
        try {
            fall()
        } finally {
            falling -= player.accountId
        }
    }

    /** Walks the player to where they jump from. Returns `false` if they cannot get there. */
    private suspend fun ProtectedAccess.walkToJumpTile(): Boolean {
        val tile = InfernoArena.jumpTile
        if (player.coords == tile) {
            return true
        }
        walk(tile)
        var waited = 0
        while (player.coords != tile) {
            if (waited++ >= MAX_WALK_TICKS) {
                return false
            }
            delay(1)
            if (player.coords != tile && !player.hasMovedPreviousCycle && waited > 1) {
                return false
            }
        }
        return true
    }

    private suspend fun ProtectedAccess.fall() {
        // They jump the tick after getting there.
        delay(1)
        val from = player.coords
        anim(inferno_seqs.jump_in)
        exactMove(from, from.translateZ(LEAP_TILES), 0, LEAP_CYCLES, NORTH)
        delay(5)
        mesboxNp(FALL_1)
        delay(1)
        fadeOverlay(0, 255, 0, 0, FADE_CYCLES)
        delay(5)
        mesboxNp(FALL_2)
        delay(3)
        mesboxNp(FALL_3)
        delay(2)
        when (inferno.enter(player)) {
            EnterResult.Entered -> {}
            else -> {
                // No room to put them in: back on the walkway, as if they had never jumped.
                telejump(InfernoArena.jumpTile)
                closeFadeOverlay(cycles = 1)
                ifClose()
                mes("There is no room for another Inferno right now. Try again.")
                return
            }
        }
        anim(inferno_seqs.landing)
        mesboxNp(FALL_4)
        delay(1)
        fadeOverlay(0, 0, 0, 255, FADE_CYCLES)
        closeFadeOverlay(cycles = FADE_CLOSE_TICKS)
        delay(RELEASE_TICKS)
        ifClose()
    }

    /**
     * A player who logged out in mid-air was saved standing in the chasm: they are put back on the
     * walkway they jumped from.
     */
    private fun outOfThePit(player: Player) {
        val pit = InfernoArena.pit
        val x = player.coords.x - pit.x
        val z = player.coords.z - pit.z
        if (player.coords.level == pit.level && x in 0 until PIT_SIZE && z in 0 until PIT_SIZE) {
            PathingEntityCommon.telejump(player, collision, InfernoArena.jumpTile)
        }
    }

    /**
     * As Zuk's prison breaks, TzHaar-Ket-Keh's line (tsps, the wiki transcript) and the player held
     * still until the opening of the fight is over.
     */
    private suspend fun ProtectedAccess.zukIntro() {
        startDialogue {
            chatNpcSpecificNp(KET_KEH_NAME, npcTypes[morulrek_npcs.ket_keh], worried, KET_KEH_LINE)
        }
        delay(InfernoZuk.INTRO_TICKS - 1)
        ifClose()
    }

    private fun ProtectedAccess.leaveInferno() {
        inferno.leave(player)
    }

    /** TzHaar-Mej-Jal speaking to a player who is inside the Inferno, not standing next to him. */
    private suspend fun ProtectedAccess.gatekeeperSays(text: String) {
        startDialogue {
            chatNpcSpecific(
                FightCaveScript.GATEKEEPER_NAME,
                npcTypes[cave_npcs.gatekeeper],
                neutral,
                text,
            )
        }
    }

    private fun CoordGrid.translateZ(dz: Int): CoordGrid = CoordGrid(x, z + dz, level)

    companion object {
        /**
         * How far from the pit a player can use it: far enough to reach the jump tile on the
         * walkway, nine tiles south of the pit's south edge (z 5124), so that a player coming from
         * TzHaar-Ket-Keh's side does not walk past it and back.
         */
        const val PIT_RANGE = 10

        /** The pit is a 6x6 loc. */
        const val PIT_SIZE = 6

        /** A walk to the jump tile that takes longer than this is given up. */
        const val MAX_WALK_TICKS = 30

        /** The leap: 11 tiles north, over 15 client cycles, facing north (exact-move angle). */
        const val LEAP_TILES = 11
        const val LEAP_CYCLES = 15
        const val NORTH = 1024

        /** Each fade takes 50 client cycles. */
        const val FADE_CYCLES = 50

        /** The fade overlay closes 2 ticks after the fade in starts (tsps). */
        const val FADE_CLOSE_TICKS = 2

        /** The last box closes and the player is let go 26 ticks after the leap (9 after 17). */
        const val RELEASE_TICKS = 9

        const val FALL_1 =
            "You jump into the fiery cauldron of the Inferno. Your heart is pulsating."
        const val FALL_2 = "You fall and fall and feel the temperature rising."
        const val FALL_3 = "Your heart is in your throat..."
        const val FALL_4 = "You hit the ground in the centre of The Inferno."

        const val KET_KEH_NAME = "TzHaar-Ket-Keh"
        const val KET_KEH_LINE =
            "No! TzKal-Zuk's prison is breaking down. There's nothing I can do for you now, JalYt!"

        const val WIN_TEXT =
            "You have defeated TzKal-Zuk! I am most impressed. Please accept this gift."
    }
}
