package org.rsmod.content.areas.misc.isleofsouls.cox

import jakarta.inject.Inject
import org.rsmod.api.death.PlayerDeathEvents
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onIfOverlayButton
import org.rsmod.api.script.onIfPauseButton
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.content.interfaces.bank.BankAccess
import org.rsmod.game.entity.Npc
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag

/**
 * Mount Quidamortem and the ways round the raid: the Mountain Guide there and back, the fence that
 * keeps the mountain apart from the rest of Kebos, Xeric's talisman, the recruiting board, the
 * entrance, and inside the raid the start button, passages, holes, ropes, steps and the bank chest.
 */
class CoxScript
@Inject
constructor(
    private val board: CoxBoard,
    private val parties: CoxParties,
    private val raids: CoxRaids,
    private val hud: CoxHud,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val objTypes: ObjTypeList,
    private val collision: CollisionFlagMap,
    private val bankAccess: BankAccess,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup {
            placeGuides()
            fence()
        }
        onOpNpc1(cox_npcs.mountain_guide) { talkToGuide(it.npc) }
        onOpNpc3(cox_npcs.mountain_guide) { travel(it.npc.coords) }
        onOpNpc1(cox_npcs.mountain_guide_temple) { talkToGuide(it.npc) }
        onOpNpc3(cox_npcs.mountain_guide_temple) { travel(it.npc.coords) }

        onOpLoc1(cox_locs.recruiting_board) { board.openBoard(player) }
        onIfPauseButton(cox_components.list_buttons) { board.clickBoard(player, comsub) }
        onIfPauseButton(cox_components.list_rows) { board.clickRow(player, comsub) }
        onIfPauseButton(cox_components.details_buttons) { board.clickParty(player, comsub) }
        onOpLoc1(cox_locs.entrance) { enter() }
        onOpLoc1(cox_locs.lobby_bank) { bankAccess.open(this) }
        onOpLoc1(cox_locs.minecart) {
            mes("The minecart doesn't run while the mountain is closed off.")
        }
        // The score board's Read is the Challenge Timeboard (CoxTimeboardScript).

        onOpHeld3(cox_objs.xeric_talisman) { rubTalisman() }
        onOpHeld4(cox_objs.xeric_talisman) {
            mes("Your talisman has unlimited charges in this league.")
        }
        onOpHeld1(cox_objs.ancient_tablet) { readTablet() }

        // Inside.
        onIfOverlayButton(cox_components.sidepanel_start) { startRaid(player) }
        onOpLoc1(cox_locs.passage) { passage(it.loc) }
        for (hole in listOf(cox_locs.hole_down, cox_locs.hole_down_lower, cox_locs.boss_hole)) {
            onOpLoc1(hole) { descend() }
        }
        for (rope in listOf(cox_locs.rope_up, cox_locs.rope_up_lower, cox_locs.boss_rope)) {
            onOpLoc1(rope) { climb() }
        }
        onOpLoc1(cox_locs.exit_steps) { leaveBySteps() }
        // The first room's steps are a multi-loc: its ops reach the server on the base loc.
        onOpLoc1(cox_locs.exit_steps_multi) { leaveBySteps() }
        onOpLoc2(cox_locs.exit_steps_multi) { reloadRaid() }
        onOpLoc1(cox_locs.inside_bank) {
            if (raids.raidOf(player)?.started == true) {
                mes("The bank chest can only be used before the raid begins.")
            } else {
                bankAccess.open(this)
            }
        }
        onOpLoc1(cox_locs.energy_well) {
            player.runEnergy = org.rsmod.api.config.constants.run_max_energy
            mes("You feel refreshed.")
        }

        onEvent<GameLifecycle.StartCycle> { raids.tick() }
        onEvent<PlayerDeathEvents.Died> { raids.died(player) }
        onPlayerLogout {
            raids.leave(player, CoxExit.LoggedOut)
            parties.partyOf(player)?.let { party ->
                if (party.raid == null) {
                    parties.leave(party, player)
                    board.refreshViewers(party)
                }
            }
            parties.forget(player)
        }
    }

    // The isle and the mountain
    // ---------------------------------------------------------------------------------------------

    /**
     * The Mountain Guide on the isle. The way back is the world spawns' guide at the camp on the
     * mountain, where this one drops players ([CoxMountain.ARRIVAL]).
     */
    private fun placeGuides() {
        npcRepo.add(Npc(npcTypes[cox_npcs.mountain_guide], CoxMountain.ISLE_GUIDE), Int.MAX_VALUE)
    }

    /** Blocks the mountain's paths down into Kebos: one row the flood-fill showed seals it. */
    private fun fence() {
        for (x in CoxMountain.FENCE_X) {
            collision.add(x, CoxMountain.FENCE_Z, 0, CollisionFlag.BLOCK_WALK)
        }
    }

    /**
     * The guide's talk (in our own words): up to Mount Quidamortem from anywhere but the mountain,
     * and back down to the isle from it. The world spawns' guide on the mountain shows the
     * Talk-to-only form, so it takes players home too.
     */
    private suspend fun ProtectedAccess.talkToGuide(npc: Npc) {
        val onMountain = CoxMountain.contains(npc.coords)
        var go = false
        startDialogue(npc) {
            if (onMountain) {
                chatNpc(neutral, "Had enough of the mountain air? I can lead you back to the isle.")
                go = choice2("Take me back to the isle.", true, "Not yet.", false)
            } else {
                chatNpc(
                    neutral,
                    "Hello there. I lead folk up Mount Quidamortem, where Xeric's old chambers " +
                        "lie beneath the rock. Fancy the climb?",
                )
                go = choice2("Take me to Mount Quidamortem.", true, "Not now.", false)
            }
        }
        if (go) {
            travel(npc.coords)
        }
    }

    private fun ProtectedAccess.travel(from: CoordGrid) {
        if (CoxMountain.contains(from)) {
            mes("The guide leads you back to the isle.")
            telejump(CoxMountain.ISLE_RETURN)
        } else {
            mes("The guide leads you up Mount Quidamortem.")
            telejump(CoxMountain.ARRIVAL)
        }
    }

    private suspend fun ProtectedAccess.rubTalisman() {
        var go = false
        startDialogue {
            go =
                choice5(
                    "Xeric's Lookout",
                    false,
                    "Xeric's Glade",
                    false,
                    "Xeric's Inferno",
                    false,
                    "Xeric's Heart",
                    false,
                    "Xeric's Honour",
                    true,
                    title = "Where would you like to teleport to?",
                )
        }
        if (!go) {
            mes("That part of Kourend is not open in this league.")
            return
        }
        if (player.vars[CoxTalismanVars.honour_unlocked] == 0) {
            mes(
                "You need to read an ancient tablet from the Chambers of Xeric to use this teleport."
            )
            return
        }
        if (raids.raidOf(player) != null) {
            mes("You cannot teleport from the Chambers of Xeric.")
            return
        }
        CoxTalisman.honourUsed(player)
        telejump(CoxMountain.HONOUR)
    }

    private suspend fun ProtectedAccess.readTablet() {
        if (player.vars[CoxTalismanVars.honour_unlocked] != 0) {
            mes("You have already learnt the secrets of the tablet.")
            return
        }
        player.invDel(player.inv, objTypes[cox_objs.ancient_tablet], 1)
        VarPlayerIntMapSetter.set(player, CoxTalismanVars.honour_unlocked, 1)
        startDialogue {
            mesbox(
                "You read the tablet and learn how to use Xeric's talisman to reach " +
                    "Xeric's Honour."
            )
        }
    }

    private suspend fun ProtectedAccess.enter() {
        val party = parties.partyOf(player)
        if (party == null) {
            startDialogue {
                mesbox("You need to be in a raiding party to enter. Read the recruiting board.")
            }
            return
        }
        if (player.vars[cox_varbits.itemloss_warning] == 0) {
            var accept = false
            startDialogue {
                mesbox(
                    "Items left in a dungeon cannot be retrieved. Participants may be ejected at " +
                        "any time. Don't risk dropping items that you want to keep."
                )
                accept =
                    choice2("Accept warning and proceed.", true, "Cancel.", false, title = "Enter?")
            }
            if (!accept) return
            VarPlayerIntMapSetter.set(player, cox_varbits.itemloss_warning, 1)
        }
        val building = party.raid == null
        if (building && party.isLeader(player)) {
            mes("Please wait a few moments as your raid is being constructed...")
        }
        when (raids.enter(player)) {
            CoxEntry.Entered -> Unit
            CoxEntry.NoParty -> mes("You need to be in a raiding party to enter.")
            CoxEntry.LeaderFirst ->
                startDialogue {
                    mesbox("Your party leader, ${party.leader?.displayName}, must go in first.")
                }
            CoxEntry.AlreadyStarted -> mes("Your party's raid has already begun without you.")
            CoxEntry.NoSpace ->
                mes("There is no room for another raid right now. Try again shortly.")
        }
    }

    // Inside
    // ---------------------------------------------------------------------------------------------

    private fun startRaid(player: org.rsmod.game.entity.Player) {
        val raid = raids.raidOf(player) ?: return
        if (!raid.isLeader(player)) {
            player.mes("Only your party's leader may start the raid.")
            return
        }
        if (raids.start(player)) {
            for (member in raid.active) {
                if (member.player !== player) member.player.mes("Your raid has begun!")
            }
        }
    }

    private suspend fun ProtectedAccess.passage(loc: BoundLocInfo) {
        val raid = raids.raidOf(player) ?: return
        val width = loc.adjustedWidth
        val length = loc.adjustedLength
        val footprint =
            (0 until width).flatMap { dx ->
                (0 until length).map { dz -> loc.coords.translate(dx, dz) }
            }
        when (raids.passage(player, footprint)) {
            CoxRaids.PassResult.Moved,
            CoxRaids.PassResult.NotHere -> Unit
            CoxRaids.PassResult.NotStarted ->
                startDialogue {
                    if (raid.isLeader(player)) {
                        mesbox(
                            "Use the controls on the <col=7f0000>side-panel</col><br>when you are " +
                                "ready to begin the raid."
                        )
                    } else {
                        mesbox(
                            "You cannot proceed until ${raid.leader()?.displayName} has started the raid."
                        )
                    }
                }
            CoxRaids.PassResult.Blocked -> mes("The way on is blocked.")
        }
    }

    private suspend fun ProtectedAccess.descend() {
        anim(cox_seqs.climb_down)
        delay(1)
        raids.descend(player)
    }

    private suspend fun ProtectedAccess.climb() {
        anim(cox_seqs.climb_up)
        delay(1)
        raids.climb(player)
    }

    private suspend fun ProtectedAccess.reloadRaid() {
        val raid = raids.raidOf(player) ?: return
        if (raid.started) {
            mes("The raid has already begun.")
            return
        }
        if (!raid.isLeader(player)) {
            mes("Only the party leader can reload the raid.")
            return
        }
        var reload = false
        startDialogue {
            reload =
                choice2(
                    "Yes, reload the raid.",
                    true,
                    "No, keep the existing layout.",
                    false,
                    title = "Reload the raid to generate a new layout?",
                )
        }
        if (reload) raids.reload(player)
    }

    private suspend fun ProtectedAccess.leaveBySteps() {
        if (raids.raidOf(player) == null) return
        var leave = false
        startDialogue {
            leave =
                choice2("Leave.", true, "Stay.", false, title = "You won't be able to re-enter.")
        }
        if (leave) raids.leave(player, CoxExit.Steps)
    }
}

/** Mount Quidamortem's tiles (picked off the cache map with the census tools). */
object CoxMountain {
    /** The isle's Mountain Guide, at the little camp by the flax field. Players come home south. */
    val ISLE_GUIDE = CoordGrid(2167, 2980, 0)
    val ISLE_RETURN = CoordGrid(2167, 2979, 0)

    /**
     * Where the guide drops players on the mountain: the little camp of the world spawns' Mountain
     * Guide (at [TEMPLE_GUIDE]), who takes them home.
     */
    val ARRIVAL = CoordGrid(1278, 3559, 0)
    val TEMPLE_GUIDE = CoordGrid(1276, 3559, 0)

    /** A box round the mountain, north of the fence: guides in it take players home. */
    private val MOUNTAIN_X = 1180..1320
    private val MOUNTAIN_Z = 3533..3650

    fun contains(coords: CoordGrid): Boolean =
        coords.level == 0 && coords.x in MOUNTAIN_X && coords.z in MOUNTAIN_Z

    /** Xeric's Honour, on the mountain. */
    val HONOUR = CoordGrid(1254, 3559, 0)

    /** A row of blocked tiles across every path down (flood-filled from the board: it seals). */
    const val FENCE_Z = 3532
    val FENCE_X = 1205..1290
}

internal object CoxTalismanVars : VarBitReferences() {
    /** Read the ancient tablet: Xeric's Honour works. */
    val honour_unlocked = find("raids_guide_travel_unlock")
}

/** League task hooks for the talisman (set by the task script). */
object CoxTalisman {
    var honourUsed: (org.rsmod.game.entity.Player) -> Unit = {}
}
