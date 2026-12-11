package org.rsmod.content.areas.misc.isleofsouls.barrows

import jakarta.inject.Inject
import kotlin.random.Random
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.PvnRules
import org.rsmod.api.combat.commons.npc.combatDefaultRetaliateAp
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.hit.healHitpoints
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.startInvTransmit
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.ui.ifSetModel
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onIfOpen
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc2
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueRelicTracker
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.content.interfaces.collectionlog.CollectionLog
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.obj.Obj
import org.rsmod.game.obj.ObjEntity
import org.rsmod.game.obj.ObjScope
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.interf.IfSubType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** The collection log's chest counter, which is a varp of its own module. */
internal object BarrowsClogVarps : VarpReferences() {
    val chests_opened = find("clog_kc_barrows_chests_opened")
}

/**
 * The Barrows: the Swamp Boaty on the isle's shore and Cyreg, the hill with its mounds and the
 * crypts below them, the tunnels with their doors and the chest. See [Barrows] for the run's state
 * and `docs/isle_of_souls_barrows.md` for what differs from the real game.
 */
class BarrowsScript
@Inject
constructor(
    private val barrows: Barrows,
    private val gear: BarrowsGear,
    private val attacks: NpcAttacks,
    private val npcDeath: NpcDeath,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val objRepo: ObjRepository,
    private val interactions: AiPlayerInteractions,
    private val mapClock: MapClock,
    private val pvnRules: PvnRules,
    private val random: GameRandom,
    private val collectionLog: CollectionLog,
    private val killCounts: CollectionKillCounts,
    private val tracker: LeagueTaskTracker,
    private val relics: LeagueRelicTracker,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup {
            placeBoat()
            placeCyregs()
            closeGate()
            placeSpade()
        }

        // The way there and back.
        onOpLoc1(barrows_locs.boat) { sail() }
        onOpLoc2(barrows_locs.boat) { sail() }
        onOpNpc1(barrows_npcs.cyreg) { talkToCyreg(it.npc) }
        onOpNpc2(barrows_npcs.cyreg) { talkToCyreg(it.npc) }
        onOpNpc3(barrows_npcs.cyreg) { talkToCyreg(it.npc) }

        // The mounds and the crypts.
        onOpHeld1(barrows_objs.spade) { dig() }
        for (brother in Brother.entries) {
            onOpLoc1(brother.stairsLoc) { climbStairs(brother) }
            onOpLoc1(brother.sarcophagusLoc) { search(brother) }
        }

        // The tunnels.
        onOpLoc1(barrows_locs.door_unlocked_r) { openDoor(it.loc) }
        onOpLoc1(barrows_locs.door_unlocked_l) { openDoor(it.loc) }
        for ((slot, button) in BarrowsComponents.puzzle_buttons.withIndex()) {
            onIfModalButton(button) { answerPuzzle(slot) }
        }
        onOpLoc1(barrows_locs.ladder) { climbLadder() }
        onOpLoc1(barrows_locs.chest_closed) { openChest() }
        onOpLoc1(barrows_locs.chest_open) { searchChest() }
        onOpLoc2(barrows_locs.chest_open) { closeChest() }
        // The reward screen's frame is built by the `steelborder` script: its close button is one
        // of the frame layer's children, so every child gets a click and any click closes it.
        onIfOpen(barrows_interfaces.reward) {
            player.ifSetEvents(BarrowsComponents.reward_frame, FRAME_CHILDREN, IfEvent.Op1)
        }
        onIfModalButton(BarrowsComponents.reward_frame) { ifClose() }

        // The brothers and their crypts' creatures only fight the player they came for.
        pvnRules.register { attacker, target ->
            val owner = barrows.ownerOf(target)
            if (owner != null && owner != attacker.accountId) "That is not your fight." else null
        }
        for (brother in Brother.entries) {
            onAiOpPlayer2(brother.type) { fightBrother(brother, it.target) }
            onAiApPlayer2(brother.type) { fightBrother(brother, it.target) }
            if (brother.ranged) {
                // Ahrim and Karil fight back from where they stand, not by walking up.
                onNpcQueue(brother.type, queues.com_retaliate_player) {
                    npc.combatDefaultRetaliateAp(interactions)
                }
            }
            onNpcQueue(brother.type, queues.death) { die() }
        }
        for (type in CREATURES) {
            onAiOpPlayer2(type) { fightCreature(it.target) }
            onAiApPlayer2(type) { fightCreature(it.target) }
            onNpcQueue(type, queues.death) { die() }
        }

        // What the hill and the tunnels do to a player in them.
        onPlayerLogin { player.softTimer(barrows_timers.tick, 1) }
        onPlayerSoftTimer(barrows_timers.tick) {
            barrows.tick(player)
            gear.tick(player, barrows.now)
        }
        onPlayerLogout { barrows.loggedOut(player) }

        onCommand("barrowsdegrade") {
            modLevel = modlevels.admin
            desc = "Switch the wearing out of Barrows gear on or off"
            invalidArgs = "Use as ::barrowsdegrade on|off"
            cheat {
                when (args.getOrNull(0)?.lowercase()) {
                    "on" -> gear.degrading = true
                    "off" -> gear.degrading = false
                    else -> {}
                }
                player.mes("Barrows gear degrading is ${if (gear.degrading) "on" else "off"}.")
            }
        }
        onCommand("barrowsreset") {
            modLevel = modlevels.admin
            desc = "Start your Barrows run over"
            cheat {
                barrows.resetRun(player)
                player.mes("Your Barrows run is reset.")
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Placement
    // ---------------------------------------------------------------------------------------

    private fun placeBoat() {
        locRepo.add(
            BarrowsMap.ISLE_BOAT,
            locTypes[barrows_locs.boat],
            duration = Int.MAX_VALUE,
            angle = LocAngle.West,
            shape = LocShape.CentrepieceStraight,
        )
    }

    private fun placeCyregs() {
        npcRepo.add(
            Npc(npcTypes[barrows_npcs.cyreg], BarrowsMap.ISLE_CYREG).standFacing(Direction.East),
            Int.MAX_VALUE,
        )
        npcRepo.add(
            Npc(npcTypes[barrows_npcs.cyreg], BarrowsMap.CYREG).standFacing(Direction.South),
            Int.MAX_VALUE,
        )
    }

    /**
     * Closes the hill's north gate with three pieces of the dry stone wall that rings the rest of
     * the hill, so the only ways off are Cyreg and teleports.
     */
    private fun closeGate() {
        val wall = locTypes[barrows_locs.drystone_wall]
        for (coords in BarrowsMap.GATE_WALLS) {
            locRepo.add(coords, wall, Int.MAX_VALUE, LocAngle.South, LocShape.WallStraight)
        }
    }

    /** A spade by the arrival, a permanent spawn that the object repository puts back. */
    private fun placeSpade() {
        val entity = ObjEntity(barrows_objs.spade.id, 1, ObjScope.Perm.id)
        objRepo.add(
            Obj(BarrowsMap.SPADE, entity, mapClock.cycle, Obj.NULL_OBSERVER_ID),
            Int.MAX_VALUE,
        )
    }

    // ---------------------------------------------------------------------------------------
    // The boat and Cyreg
    // ---------------------------------------------------------------------------------------

    private fun ProtectedAccess.sail() {
        if (BarrowsMap.isOnHill(player.coords)) {
            return
        }
        mes("You board the boat and sail to the Barrows.")
        telejump(BarrowsMap.ARRIVAL)
    }

    private suspend fun ProtectedAccess.talkToCyreg(npc: Npc) {
        val onHill = BarrowsMap.isOnHill(npc.coords)
        startDialogue(npc) {
            if (!onHill) {
                chatNpc(happy, "The Barrows lie east of here, across the swamp. I can take you.")
                val choice = choice2("Take me to the Barrows.", 1, "Not now.", 2)
                if (choice == 1) {
                    chatPlayer(happy, "Take me to the Barrows.")
                    telejump(BarrowsMap.ARRIVAL)
                } else {
                    chatPlayer(neutral, "Not now.")
                }
                return@startDialogue
            }
            chatNpc(neutral, "Careful on that hill. I can take you home, or see to your armour.")
            val choice =
                choice3(
                    "Take me back to the isle.",
                    1,
                    "Repair my Barrows equipment.",
                    2,
                    "Never mind.",
                    3,
                )
            when (choice) {
                1 -> {
                    chatPlayer(happy, "Take me back to the isle.")
                    telejump(BarrowsMap.ISLE_RETURN)
                }
                2 -> {
                    chatPlayer(neutral, "Repair my Barrows equipment.")
                    chatNpc(neutral, this@talkToCyreg.repair())
                }
                else -> chatPlayer(neutral, "Never mind.")
            }
        }
    }

    /**
     * Repairs every degraded piece in the inventory for coins: each point of wear costs a rate.
     * Returns what Cyreg says about it.
     */
    private fun ProtectedAccess.repair(): String {
        val inv = player.inv
        val pieces = LinkedHashSet<BarrowsPiece>()
        for (slot in inv.indices) {
            val (piece, state) = gear.identify(inv[slot]) ?: continue
            if (state != 0) {
                pieces += piece
            }
        }
        if (pieces.isEmpty()) {
            return "You have nothing here that needs mending."
        }
        val cost = pieces.sumOf { gear.repairCost(player, it) }
        if (invTotal(inv, barrows_objs.coins) < cost) {
            return "That will be $cost coins. You do not have enough."
        }
        if (cost > 0) {
            invDel(inv, barrows_objs.coins, cost)
        }
        for (slot in inv.indices) {
            val (piece, state) = gear.identify(inv[slot]) ?: continue
            if (state != 0) {
                inv[slot] = InvObj(BarrowsGearObjs.states.getValue(piece)[0], 1)
            }
        }
        for (piece in pieces) {
            gear.setWear(player, piece, 0)
        }
        return "There. $cost coins, and good as new."
    }

    // ---------------------------------------------------------------------------------------
    // Digging, the crypts and their brothers
    // ---------------------------------------------------------------------------------------

    /** The dig shows on the mound for two ticks before the player drops into the crypt (tsps). */
    private suspend fun ProtectedAccess.dig() {
        val brother = Brother.ofMound(player.coords)
        anim(barrows_seqs.dig)
        if (brother == null) {
            mes("You dig into the ground, but find nothing.")
            return
        }
        // A looted run ends as the next crypt is dug into (tsps, from recordings).
        if (barrows.isLooted(player)) {
            barrows.resetRun(player)
        }
        mes("You've broken into a crypt!")
        delay(2)
        barrows.despawnOwned(player)
        telejump(brother.arrival)
    }

    private fun ProtectedAccess.climbStairs(brother: Brother) {
        barrows.despawnOwned(player)
        telejump(brother.surface)
    }

    /**
     * The sarcophagus, as tsps has it: the tunnel brother's only ever offers the hidden tunnel (he
     * rises at the chest instead); another's wakes its brother unless he is dead or one is up.
     */
    private suspend fun ProtectedAccess.search(brother: Brother) {
        val tunnel = barrows.ensureTunnelBrother(player)
        if (brother == tunnel) {
            mesbox(TUNNEL_PROMPT)
            val enter = choice2("Yeah I'm fearless!", true, "No way, that looks scary!", false)
            if (enter) {
                enterTunnel()
            }
            return
        }
        if (barrows.hasKilled(player, brother) || barrows.livingBrothers(player).isNotEmpty()) {
            mes("The sarcophagus appears to be empty.")
            return
        }
        mes("You don't find anything.")
        barrows.summonBrother(player, brother, brother.spawn, "You dare disturb my rest!")
    }

    /** First entry rolls the layout and the corner the tunnel starts in; later ones reuse them. */
    private fun ProtectedAccess.enterTunnel() {
        var layout = barrows.layoutOf(player)
        if (layout == null) {
            val corner = BarrowsMap.CORNER_ROOMS[random.of(BarrowsMap.CORNER_ROOMS.size)]
            barrows.reshuffle(player, corner)
            layout = barrows.layoutOf(player)
        }
        val index = BarrowsMap.CORNER_ROOMS.indexOf(layout?.startRoom ?: 0).coerceAtLeast(0)
        barrows.despawnOwned(player, farewell = true)
        telejump(BarrowsMap.CORNER_ARRIVALS[index])
    }

    /** The ladders climb to the tunnel brother's crypt; a looted run ends there (tsps). */
    private fun ProtectedAccess.climbLadder() {
        val brother = barrows.tunnelBrother(player) ?: Brother.AHRIM
        barrows.despawnOwned(player)
        if (barrows.isLooted(player)) {
            barrows.resetRun(player)
        }
        telejump(brother.arrival)
    }

    // ---------------------------------------------------------------------------------------
    // The tunnels' doors
    // ---------------------------------------------------------------------------------------

    /**
     * A crossing, as tsps has it: the player walks through the doorway (the door's wall stays shut
     * for everyone else), the leaves show open to them alone for two ticks, and a monster rises
     * beside the tile beyond on the same tick. The door into the middle room asks its puzzle first;
     * a solve only unlocks it, the next click crosses.
     */
    private fun ProtectedAccess.openDoor(clicked: BoundLocInfo) {
        val site = BarrowsDoors.siteAt(clicked.coords) ?: return
        // The map's leaves, as the server holds them (the base multilocs, not what they show as).
        val leaves =
            listOf(site.a, site.b)
                .mapNotNull { locRepo.findExact(it, LocShape.WallStraight) }
                .ifEmpty { listOf(LocInfo(clicked.layer, clicked.coords, clicked.entity)) }
        // The player stands on one side of the doorway (by either leaf); they step to the other
        // side of the leaf they clicked, diagonally if they stood by the other one (tsps).
        val side =
            leaves.firstNotNullOfOrNull { leaf ->
                doorSides(leaf.coords, leaf.angle).indexOf(player.coords).takeIf { it >= 0 }
            } ?: return
        val across = doorSides(clicked.coords, clicked.angle)[1 - side]
        val layout = barrows.layoutOf(player) ?: return
        val intoCentre = site.letter in BarrowsLayout.CENTRE_EDGES
        val inCentre = BarrowsMap.roomOf(player.coords) == BarrowsMap.CENTRE_ROOM
        if (
            intoCentre &&
                site.letter == layout.puzzleDoor &&
                !inCentre &&
                !barrows.isPuzzleSolved(player) &&
                !barrows.isLooted(player)
        ) {
            mes(PUZZLE_LOCKED)
            showPuzzle()
            return
        }
        crossDoor(leaves, across)
    }

    private fun ProtectedAccess.crossDoor(leaves: List<LocInfo>, across: CoordGrid) {
        val opened = leaves.map(::openLeaf)
        barrows.startCrossing(player, leaves, opened, barrows_locs.inviswall.id)
        soundSynth(synths.door_open)
        val from = player.coords
        // A one-tile move at walk speed, which the client draws as a walk step: it happens on the
        // click's own tick, past the door's wall, and no click can cut it short (a queued walk
        // waited a tick for the movement phase and the next click replaced it, door open and the
        // player left behind).
        teleport(across)
        spawnEncounter(across, from)
    }

    /**
     * The open leaf a crossing shows for [leaf]: on the tile beyond its wall edge, a left leaf
     * turned three quarters and a right one a quarter from the door (tsps, from recordings).
     */
    private fun openLeaf(leaf: LocInfo): LocInfo {
        val right =
            leaf.id == barrows_locs.door_unlocked_r.id ||
                barrows_locs.doors_r.any { it.id == leaf.id }
        val type = if (right) barrows_locs.door_inactive_r else barrows_locs.door_inactive_l
        val angle = (leaf.angleId + if (right) 1 else 3) % 4
        val outer =
            when (leaf.angle) {
                LocAngle.West -> leaf.coords.translateX(-1)
                LocAngle.North -> leaf.coords.translateZ(1)
                LocAngle.East -> leaf.coords.translateX(1)
                LocAngle.South -> leaf.coords.translateZ(-1)
            }
        return LocInfo(leaf.layer, outer, LocEntity(type.id, leaf.shapeId, angle))
    }

    /**
     * A crossing's monster rises on a free tile beside [arrival], on the far side of the door from
     * [from] (never in the doorway, which would block the step through).
     */
    private fun ProtectedAccess.spawnEncounter(arrival: CoordGrid, from: CoordGrid) {
        val room = BarrowsMap.roomOf(arrival)
        if (barrows.ownedInRoom(player, room) >= Barrows.ROOM_CAP) {
            return
        }
        val dx = Integer.signum(arrival.x - from.x)
        val dz = Integer.signum(arrival.z - from.z)
        val tile =
            NEIGHBOURS.map { (nx, nz) -> arrival.translate(nx, nz) }
                .filter {
                    // Not back towards the door: no step against the crossing's direction.
                    val back =
                        (dx != 0 && Integer.signum(it.x - arrival.x) == -dx) ||
                            (dz != 0 && Integer.signum(it.z - arrival.z) == -dz)
                    !back && barrows.isFree(it)
                }
                .shuffled(Random(random.of(Int.MAX_VALUE)))
                .firstOrNull() ?: return
        when (val monster = barrows.rollDoorMonster(player)) {
            is Brother -> barrows.summonBrother(player, monster, tile)
            is NpcType -> barrows.summonCreature(player, monster, tile)
            else -> {}
        }
    }

    /**
     * The two tiles a door leaf at [at] stands between, by the edge of the tile its [angle] puts it
     * on: west, north, east or south (tsps's doorSides).
     */
    private fun doorSides(at: CoordGrid, angle: LocAngle): List<CoordGrid> =
        when (angle) {
            LocAngle.West -> listOf(at.translateX(-1), at)
            LocAngle.East -> listOf(at, at.translateX(1))
            LocAngle.North -> listOf(at, at.translateZ(1))
            LocAngle.South -> listOf(at.translateZ(-1), at)
        }

    /**
     * The door into the middle room is held shut by the pattern puzzle (interface 25), as tsps
     * opens it: one of the four patterns, its three shapes, and its three answers in a random
     * order.
     */
    private fun ProtectedAccess.showPuzzle() {
        val index = random.of(BarrowsPuzzles.ALL.size)
        val order = listOf(0, 1, 2).shuffled(Random(random.of(Int.MAX_VALUE)))
        val puzzle = BarrowsPuzzles.ALL[index]
        barrows.setPuzzle(
            player,
            Barrows.Puzzle(index, order, player.coords, player.vars[barrows_varps.layout]),
        )
        ifOpenSub(barrows_interfaces.puzzle, BarrowsComponents.puzzle_target, IfSubType.Modal)
        for (slot in 0 until 3) {
            player.ifSetModel(BarrowsComponents.puzzle_sequence[slot], puzzle.sequence[slot])
            player.ifSetModel(BarrowsComponents.puzzle_pics[slot], puzzle.options[order[slot]])
            ifSetEvents(BarrowsComponents.puzzle_buttons[slot], -1..-1, IfEvent.Op1)
        }
    }

    /**
     * An answer: the right one unlocks the door until the run ends or the passages shift (the next
     * click crosses), a wrong one shifts the passages. Nothing happens if the player moved away or
     * the tunnels changed since the puzzle came up (tsps).
     */
    private fun ProtectedAccess.answerPuzzle(slot: Int) {
        val pending = barrows.takePuzzle(player)
        ifCloseSub(barrows_interfaces.puzzle)
        pending ?: return
        if (
            pending.from != player.coords ||
                pending.layout != player.vars[barrows_varps.layout] ||
                !BarrowsMap.isUnderground(player.coords)
        ) {
            return
        }
        val layout = barrows.layoutOf(player) ?: return
        if (pending.order[slot] != 0) {
            barrows.reshuffle(player, layout.startRoom)
            mes("Wrong! The passages shift around you.")
            return
        }
        barrows.markPuzzleSolved(player)
        mes("You hear the doors' locking mechanism grind open.")
    }

    // ---------------------------------------------------------------------------------------
    // The chest
    // ---------------------------------------------------------------------------------------

    /**
     * Opening the chest always lifts its lid; if the tunnel's brother is not dead (and none is up)
     * he rises beside it (tsps).
     */
    private fun ProtectedAccess.openChest() {
        if (barrows.isLooted(player)) {
            mes("The chest is empty.")
            return
        }
        barrows.markChestOpen(player, true)
        val tunnel = barrows.ensureTunnelBrother(player)
        if (!barrows.hasKilled(player, tunnel) && barrows.livingBrothers(player).isEmpty()) {
            barrows.summonBrother(
                player,
                tunnel,
                BarrowsMap.CHEST_BROTHER,
                "You dare steal from us!",
            )
        }
    }

    private fun ProtectedAccess.closeChest() {
        barrows.markChestOpen(player, false)
    }

    /**
     * Rolls the chest's rewards as the wiki and tsps describe: one roll, and one more for each
     * brother killed. A roll's Barrows item is one of the killed brothers' pieces not yet won this
     * chest; otherwise it lands on the main table at a point up to the reward potential, which also
     * sets how much it gives. Each roll may add an elite clue (at most one).
     */
    private fun ProtectedAccess.searchChest() {
        if (barrows.isLooted(player)) {
            mes("The chest is empty.")
            return
        }
        val kills = barrows.killedCount(player)
        val potential = barrows.potential(player).coerceAtMost(BarrowsLoot.ROWS.last().to)
        val kotlinRandom = Random(random.of(Int.MAX_VALUE))
        val rewards = LinkedHashMap<ObjType, Int>()
        val pieces =
            Brother.entries
                .filter { barrows.hasKilled(player, it) }
                .flatMap { it.gearPieces() }
                .toMutableList()
        var clue = false
        // The league's drop-rate relics make the Barrows pieces likelier, as they do monster drops.
        val uniqueOdds =
            (BarrowsLoot.uniqueOdds(kills) / relics.dropMultiplier(player)).toInt().coerceAtLeast(1)
        if (potential > 0) {
            repeat(BarrowsLoot.rolls(kills)) {
                if (pieces.isNotEmpty() && random.of(uniqueOdds) == 0) {
                    val piece = pieces.removeAt(random.of(pieces.size))
                    rewards.merge(BarrowsGearObjs.states.getValue(piece)[0], 1, Int::plus)
                } else {
                    val value = 1 + random.of(potential)
                    val row = BarrowsLoot.rowOf(value)
                    val count = BarrowsLoot.quantity(value, kotlinRandom)
                    if (row != null && count > 0) {
                        rewards.merge(row.obj(), count, Int::plus)
                    }
                }
                if (!clue && random.of(BarrowsLoot.ELITE_CLUE_ODDS) == 0) {
                    clue = true
                    rewards.merge(barrows_objs.clue_box_elite, 1, Int::plus)
                }
            }
        }
        for ((obj, count) in rewards) {
            invAddOrDrop(objRepo, obj, count)
            collectionLog.receive(player, obj.id, count)
        }
        killCounts.add(player, BarrowsClogVarps.chests_opened)
        val chests = player.vars[BarrowsClogVarps.chests_opened]
        VarPlayerIntMapSetter.set(
            player,
            barrows_varps.flags,
            player.vars[barrows_varps.flags] or Barrows.LOOTED,
        )
        tracker.complete(player, TASK_LOOT_CHEST)
        mes("Your Barrows chest count is: <col=ff0000>$chests</col>.")
        showRewards(rewards)
    }

    /**
     * The reward screen (interface 155) as tsps opens it: a main modal whose script
     * `barrows_reward_init` draws the reward inventory (and redraws it when it arrives), with the
     * items examinable.
     */
    private fun ProtectedAccess.showRewards(rewards: Map<ObjType, Int>) {
        val inv = inv(BarrowsInvs.reward)
        for (slot in inv.indices) {
            inv[slot] = null
        }
        for ((obj, count) in rewards) {
            invAdd(inv, obj, count, strict = false)
        }
        player.startInvTransmit(inv)
        ifOpenMainModal(barrows_interfaces.reward)
        ifSetEvents(BarrowsComponents.reward_items, 0 until REWARD_SLOTS, IfEvent.Op10)
        runClientScript(BARROWS_REWARD_INIT, BarrowsComponents.reward_items.packed)
    }

    // ---------------------------------------------------------------------------------------
    // The monsters
    // ---------------------------------------------------------------------------------------

    private fun StandardNpcAccess.fightBrother(brother: Brother, target: Player) {
        if (!target.isValidTarget() || actionDelay > mapClock) {
            return
        }
        val special = random.of(SPECIAL_ODDS) == 0
        val attack: NpcAttack
        var listener: NpcImpactListener? = null
        when (brother) {
            Brother.AHRIM -> {
                attack = AHRIM
                if (special) {
                    listener = NpcImpactListener { player, hit ->
                        if (hit.damage > 0) player.statSub(stats.strength, 5, 0)
                    }
                }
            }
            Brother.DHAROK -> {
                // Hits harder the less hitpoints it has left (wiki: up to double).
                val missing = (npc.baseHitpointsLvl - npc.hitpoints).coerceAtLeast(0)
                val max = brother.maxHit + brother.maxHit * missing / npc.baseHitpointsLvl
                attack = DHAROK.copy(maxHit = max)
            }
            Brother.GUTHAN -> {
                attack = GUTHAN
                if (special) {
                    listener = NpcImpactListener { _, hit ->
                        if (hit.damage > 0) npc.healHitpoints(hit.damage)
                    }
                }
            }
            Brother.KARIL -> {
                attack = KARIL
                if (special) {
                    listener = NpcImpactListener { player, hit ->
                        if (hit.damage > 0) player.statSub(stats.agility, 0, 20)
                    }
                }
            }
            Brother.TORAG -> {
                attack = TORAG
                if (special) {
                    listener = NpcImpactListener { player, hit ->
                        if (hit.damage > 0) player.runEnergy = player.runEnergy * 8 / 10
                    }
                }
            }
            Brother.VERAC -> attack = if (special) VERAC_SPECIAL else VERAC
        }
        attacks.attack(npc, target, attack, onImpact = listener)
        actionDelay = mapClock + brother.attackRate
    }

    private fun StandardNpcAccess.fightCreature(target: Player) {
        if (!target.isValidTarget() || actionDelay > mapClock) {
            return
        }
        attacks.attack(npc, target, CREATURE)
        actionDelay = mapClock + CREATURE_RATE
    }

    private suspend fun StandardNpcAccess.die() {
        barrows.died(npc)
        npcDeath.deathNoDrops(this)
    }

    private companion object {
        /** "Loot a Barrows Chest", the only Barrows task besides the two equip ones. */
        const val TASK_LOOT_CHEST = 932
        const val SPECIAL_ODDS = 4
        const val CREATURE_RATE = 4

        /** `barrows_reward_init`: draws the reward inventory on the items component. */
        const val BARROWS_REWARD_INIT = 1065
        const val REWARD_SLOTS = 12

        /** The children of the reward screen's frame layer, its close button among them. */
        val FRAME_CHILDREN = 0..15

        val CREATURES =
            listOf(
                barrows_npcs.skeleton_armed,
                barrows_npcs.skeleton_armed_2,
                barrows_npcs.skeleton_unarmed,
                barrows_npcs.skeleton_unarmed_2,
                barrows_npcs.bloodworm,
                barrows_npcs.rat,
                barrows_npcs.giant_rat,
                barrows_npcs.giant_rat_2,
                barrows_npcs.giant_rat_3,
                barrows_npcs.spider,
                barrows_npcs.giant_spider,
            )

        val CREATURE = NpcAttack(style = NpcAttackStyle.Melee, meleeType = MeleeAttackType.Slash)

        /** The tiles round a crossing's arrival, cardinals first as tsps tries them. */
        val NEIGHBOURS =
            listOf(0 to 1, 1 to 0, 0 to -1, -1 to 0, 1 to 1, 1 to -1, -1 to 1, -1 to -1)

        const val TUNNEL_PROMPT = "You've found a hidden tunnel, do you want to enter?"
        const val PUZZLE_LOCKED = "The door is locked with a strange puzzle."

        val AHRIM =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = barrows_seqs.ahrim_attack,
                castSpot = barrows_spotanims.ahrim_cast,
                projectile = barrows_spotanims.ahrim_travel,
                projanim = projanims.magic_spell,
                impactSpot = barrows_spotanims.ahrim_impact,
                maxHit = 20,
            )

        val DHAROK =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = barrows_seqs.dharok_attack,
                meleeType = MeleeAttackType.Slash,
                maxHit = 29,
            )

        val GUTHAN =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = barrows_seqs.guthan_attack,
                meleeType = MeleeAttackType.Stab,
                maxHit = 24,
            )

        val KARIL =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = barrows_seqs.karil_attack,
                projectile = barrows_spotanims.karil_travel,
                projanim = projanims.arrow,
                maxHit = 20,
            )

        val TORAG =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = barrows_seqs.torag_attack,
                meleeType = MeleeAttackType.Crush,
                maxHit = 23,
            )

        val VERAC =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = barrows_seqs.verac_attack,
                meleeType = MeleeAttackType.Crush,
                maxHit = 23,
            )

        /** Verac's hit that ignores prayer and armour: always lands, and no prayer touches it. */
        val VERAC_SPECIAL =
            NpcAttack(
                style = NpcAttackStyle.Melee,
                anim = barrows_seqs.verac_attack,
                meleeType = MeleeAttackType.Crush,
                maxHit = 23,
                minHit = 1,
                alwaysHits = true,
                typeless = true,
            )
    }
}

/**
 * The four pattern puzzles of the door into the chest room, as cache model ids (tsps): three shapes
 * of the pattern, and three answers of which the first is the right one.
 */
internal object BarrowsPuzzles {
    class Pattern(val sequence: List<Int>, val options: List<Int>)

    val ALL =
        listOf(
            Pattern(listOf(6716, 6717, 6718), listOf(6713, 6714, 6715)),
            Pattern(listOf(6722, 6723, 6724), listOf(6719, 6720, 6721)),
            Pattern(listOf(6728, 6729, 6730), listOf(6725, 6726, 6727)),
            Pattern(listOf(6734, 6735, 6736), listOf(6731, 6732, 6733)),
        )
}
