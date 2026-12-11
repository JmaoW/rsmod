package org.rsmod.content.areas.misc.isleofsouls.hydra

import jakarta.inject.Inject
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.spam
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The Alchemical door into the Hydra's chamber and back, the timer that runs a chamber, the rules
 * for hurting the Hydra, its death, and the order its brimstone ring pieces come in. The fight is
 * [AlchemicalHydra].
 *
 * The real chamber is one per player, behind the Alchemical door at the east end of the Karuulm
 * Slayer Dungeon; on the isle every team has a chamber of its own behind the same door. The real
 * Hydra can only be fought on a hydra task; on the isle it needs [SLAYER_LEVEL] Slayer (the real
 * level) and no task, as for the Kraken. While the Hydra lives the door is jammed (teleports still
 * work).
 * - While it is shielded a player's hit does a quarter of its damage, with the Wiki's message, and
 *   while it changes form it cannot be hurt. Before it is enraged no hit can kill it: it changes
 *   form at 75%, 50% and 25% instead.
 * - It dies in two steps (rsprox): its enraged form's death sequence, 3 ticks later its last form
 *   with the final one, and 7 ticks after that it is gone, its drops fall and the fight's duration
 *   and the kill count are told.
 * - Its brimstone ring pieces come in the Wiki's order: eye, fang, heart, then the eye again. The
 *   drop table's three piece rolls are cut to the one piece that is next ([NEVER] for the others),
 *   which makes a piece the Wiki's 1/181 a kill.
 */
class HydraScript
@Inject
constructor(
    private val hydra: AlchemicalHydra,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val worldRepo: WorldRepository,
    private val players: PlayerList,
    private val killCounts: CollectionKillCounts,
    private val collision: CollisionFlagMap,
    private val clock: MapClock,
) : PluginScript() {
    override fun ScriptContext.startup() {
        instances.register(HydraInstance.type)

        for (door in listOf(hydra_locs.door, hydra_locs.door_m)) {
            onOpLoc1(door) { openDoor(it.loc.coords) }
            onOpLoc2(door) { openDoor(it.loc.coords) }
        }

        onPlayerSoftTimer(hydra_timers.tick) {
            if (!hydra.tick(player)) {
                player.clearSoftTimer(hydra_timers.tick)
            }
        }
        onPlayerLogout { hydra.sweep(except = player) }

        for (form in FORMS) {
            // The run moves and aims it: being hit changes nothing.
            onNpcQueue(form, queues.com_retaliate_player) {}
        }
        onNpcQueue(hydra_npcs.enraged, queues.death) { die() }
        for (form in FORMS - hydra_npcs.enraged) {
            // Only the enraged form dies; anything else that reaches 0 waits for its change.
            onNpcQueue(form, queues.death) { holdOn() }
        }

        onEvent<NpcHitEvents.ModifyAny> { hitRules(npc, hit, source) }
        onEvent<NpcHitEvents.Landing> { capLanding(this) }

        onEvent<NpcDropEvents.Modify> { orderPieces(npc, hero, this) }
        onEvent<NpcDropEvents.Rolled> { countPieces(npc, hero, drops) }
    }

    // The door --------------------------------------------------------------------------------

    private suspend fun ProtectedAccess.openDoor(door: CoordGrid) {
        arriveDelay()
        if (hydra.runOf(player) != null) {
            if (hydra.hydraAlive(player)) {
                mes(DOOR_JAMMED)
                return
            }
            doorSounds(player.coords)
            hydra.leave(player)
            return
        }
        if (!canFace(player)) {
            mes(LEVEL_MESSAGE)
            return
        }
        val row = if (door.z in HydraArena.doorRows) door.z else HydraArena.entry.z
        when (hydra.enter(player)) {
            EnterResult.Entered -> {
                val run = hydra.runOf(player) ?: return
                val step = hydra.real(run, CoordGrid(HydraArena.DOOR_X + 1, row, 0))
                if (step != player.coords) {
                    PathingEntityCommon.telejump(player, collision, step)
                }
                doorSounds(step)
            }
            EnterResult.AlreadyInside -> {}
            EnterResult.NoSpace -> mes("There is no room for another chamber right now. Try again.")
            EnterResult.InvalidEntry -> mes(DOOR_JAMMED)
        }
    }

    /** The door's sounds as it lets a player through (rsprox: 4129, then 4102). */
    private fun doorSounds(at: CoordGrid) {
        worldRepo.soundArea(at, hydra_synths.door, radius = 3)
        worldRepo.soundArea(at, hydra_synths.door_close, delay = DOOR_CLOSE_DELAY, radius = 3)
    }

    // Hurting it ------------------------------------------------------------------------------

    private fun hitRules(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc.visType.id !in AlchemicalHydra.FORM_IDS) {
            return
        }
        val fight = hydra.fightOf(npc) ?: return
        if (fight.transitioning) {
            if (hit.isFromPlayer) {
                hit.damage = 0
                source?.mes(AlchemicalHydra.CHANGING_FORM)
            }
            return
        }
        if (fight.shielded && !fight.enraged && hit.damage > 0) {
            hit.damage = fight.reduce(hit.damage)
            source?.spam(AlchemicalHydra.ABSORBED)
        }
    }

    /** Before it is enraged no hit takes it below 1: it changes form instead. */
    private fun capLanding(event: NpcHitEvents.Landing) {
        val npc = event.npc
        if (npc.visType.id !in AlchemicalHydra.FORM_IDS) {
            return
        }
        val fight = hydra.fightOf(npc) ?: return
        if (fight.enraged) {
            return
        }
        event.damage = minOf(event.damage, maxOf(0, npc.hitpoints - 1))
    }

    private fun StandardNpcAccess.holdOn() {
        if (npc.hitpoints <= 0 && hydra.fightOf(npc) != null) {
            npc.hitpoints = 1
        }
    }

    // Its death -------------------------------------------------------------------------------

    private suspend fun StandardNpcAccess.die() {
        val fight = hydra.fightOf(npc)
        val firstAttack = fight?.firstAttackClock ?: -1
        val run = hydra.runOf(npc)
        val dropAt = hydra.bossDied(npc)
        if (run == null || dropAt == null) {
            npcDeath.deathWithDrops(this)
            return
        }
        val hero = npc.findHero(players)
        walk(coords)
        noneMode()
        hideAllOps()
        anim(hydra_seqs.death_start)
        worldRepo.soundArea(npc.coords, hydra_synths.death, radius = 15)
        delay(DEATH_START_TICKS)
        npc.transmog(npcTypes[hydra_npcs.dead], Int.MAX_VALUE)
        anim(hydra_seqs.death)
        delay(DEATH_TICKS)
        npcDeath.spawnDrops(this, dropAt)
        val removedAt = clock.cycle
        for (player in instances.playersIn(run.instance)) {
            if (firstAttack >= 0) {
                player.mes(fightDuration(player, maxOf(1, removedAt - firstAttack)))
            }
        }
        if (hero != null) {
            val kills = killCounts.killsOf(hero, KILL_NAME)
            if (kills > 0) {
                hero.mes("Your Alchemical Hydra kill count is: <col=ff0000>$kills</col>.")
            }
        }
        npcRepo.del(npc, Int.MAX_VALUE)
    }

    /** "Fight duration: ..." against [player]'s best, which it may replace. */
    private fun fightDuration(player: Player, ticks: Int): String {
        val best = player.vars[hydra_varps.best_ticks]
        val time = formatTicks(ticks)
        if (best <= 0 || ticks < best) {
            VarPlayerIntMapSetter.set(player, hydra_varps.best_ticks, ticks)
            return "Fight duration: <col=ff0000>$time</col> (new personal best)."
        }
        return "Fight duration: <col=ff0000>$time</col>. Personal best: ${formatTicks(best)}."
    }

    // The ring's pieces -----------------------------------------------------------------------

    private fun orderPieces(npc: Npc, hero: Player, event: NpcDropEvents.Modify) {
        if (npc.type.id !in AlchemicalHydra.FORM_IDS) {
            return
        }
        val next = nextPiece(hero.vars[hydra_varps.ring_pieces])
        for (piece in RING_PIECES) {
            if (piece.id != next.id) {
                event.chanceMultipliers[piece.id] = NEVER
            }
        }
    }

    private fun countPieces(npc: Npc, hero: Player, drops: List<DropResult>) {
        if (npc.type.id !in AlchemicalHydra.FORM_IDS) {
            return
        }
        val pieces = drops.count { drop -> RING_PIECES.any { it.id == drop.obj.id } }
        if (pieces > 0) {
            val count = hero.vars[hydra_varps.ring_pieces] + pieces
            VarPlayerIntMapSetter.set(hero, hydra_varps.ring_pieces, count)
        }
    }

    companion object {
        const val SLAYER_LEVEL = 95
        const val LEVEL_MESSAGE =
            "You need a Slayer level of $SLAYER_LEVEL to face the Alchemical Hydra."
        const val DOOR_JAMMED = "The door is jammed."
        const val DOOR_CLOSE_DELAY = 60
        const val KILL_NAME = "Alchemical Hydra"

        /**
         * The chance multiplier of a piece that is not next. The roller wants it positive; this one
         * makes the chance 0.0, and a roll is kept only below its chance, so it never comes.
         */
        const val NEVER = Double.MIN_VALUE

        /** rsprox: 3 ticks of the enraged death, then 7 of the final one (152 kills). */
        const val DEATH_START_TICKS = 3
        const val DEATH_TICKS = 7

        val FORMS by lazy {
            listOf(
                hydra_npcs.serpentine,
                hydra_npcs.electric,
                hydra_npcs.flame,
                hydra_npcs.enraged,
                hydra_npcs.to_electric,
                hydra_npcs.to_flame,
                hydra_npcs.to_enraged,
                hydra_npcs.dead,
            )
        }

        /** The brimstone ring's pieces in the order they come (Wiki, Alchemical_Hydra#Drops). */
        val RING_PIECES by lazy {
            listOf(hydra_objs.hydra_eye, hydra_objs.hydra_fang, hydra_objs.hydra_heart)
        }

        fun nextPiece(received: Int) = RING_PIECES[Math.floorMod(received, RING_PIECES.size)]

        /** Whether [player] may go in: the real Slayer level, boosts do not count. */
        fun canFace(player: Player): Boolean = player.statBase(stats.slayer) >= SLAYER_LEVEL

        /** A fight duration as shown with precise timing off: m:ss, rounded to the second. */
        fun formatTicks(ticks: Int): String {
            val total = Math.round(ticks * 0.6).toInt()
            return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
        }
    }
}
