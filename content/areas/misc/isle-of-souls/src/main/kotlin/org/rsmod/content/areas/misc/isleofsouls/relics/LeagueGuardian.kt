package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.varps
import org.rsmod.api.death.PlayerDeathEvents
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.game.process.npc.NpcFollowWalker
import org.rsmod.api.npc.hit.modifier.NpcHitModifier
import org.rsmod.api.npc.hit.queueHit
import org.rsmod.api.npc.isValidTarget
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.player.vars.typeNpcUidVarp
import org.rsmod.api.random.GameRandom
import org.rsmod.api.registry.npc.NpcRegistry
import org.rsmod.api.registry.npc.isSuccess
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.NpcList
import org.rsmod.game.entity.PathingEntity
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcUid
import org.rsmod.game.hit.HitType
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

object GuardianNpcs : NpcReferences() {
    /** The cache's own guardian: a hooded figure in a purple robe with a mace. */
    val guardian = find("league_guardian")

    /**
     * The guardian's outfits, in "Change-outfit" order: its own look first, then three armoured
     * humans as alternatives.
     */
    val outfits =
        listOf(
            guardian,
            find("kourend_royal_guard_female"),
            find("kourend_royal_guard_male"),
            find("white_knight"),
        )
}

object GuardianSeqs : SeqReferences() {
    val summon = find("trailblazer_summon_guardian_player_01")
    val summon_female = find("trailblazer_summon_guardian_player_01_female")
    val spawn = find("trailblazer_spawn_guardian_01")
    val cast = find("league05_guardian_attack_magic_01")
    val punch = find("human_unarmedpunch")
    val idle = find("trailblazer_guardian_01_idle_01")
    val walk = find("human_walk_f")
    val walk_back = find("human_walk_b")
    val walk_left = find("human_walk_l")
    val walk_right = find("human_walk_r")
    val run = find("human_running")
}

/**
 * The cache's `league_guardian` has models and colours but no name and no stand or walk animations
 * (the real game sends those from the server), so it would stand in its model's base pose and
 * glide. Its models are built for the human skeleton, as are its own idle and attack animations, so
 * it gets its idle and the human walk and run.
 */
internal object GuardianNpcEdits : NpcEditor() {
    init {
        edit(GuardianNpcs.guardian) {
            name = "Guardian"
            readyAnim = GuardianSeqs.idle.id
            walkAnim = GuardianSeqs.walk.id
            turnBackAnim = GuardianSeqs.walk_back.id
            turnLeftAnim = GuardianSeqs.walk_left.id
            turnRightAnim = GuardianSeqs.walk_right.id
            runAnim = GuardianSeqs.run.id
        }
    }
}

/**
 * The horn's settings, kept over logout in one varp: bit 0 = area attacks off, bit 1 = auto-summon
 * on, bits 2-3 = the outfit (an index into [GuardianNpcs.outfits]). Needs `packCache`.
 */
internal object GuardianVarpBuilder : VarpBuilder() {
    init {
        build("isle_guardian_modes") { permanent = true }
    }
}

object GuardianVarps : VarpReferences() {
    val modes = find("isle_guardian_modes")
}

object GuardianSpotanims : SpotanimReferences() {
    val summon = find("league5_summon_guardian_player_01_spotanim_01")
    val cast = find("league5_guardian_01_attack_magic_01_spotanim_01")
    val magic_travel = find("league5_guardian_01_attack_magic_01_projanim_01")
    val ranged_travel = find("league5_guardian_01_attack_ranged_01_projanim_01")
    val magic_impact = find("trailblazer_guardian_01_attack_magic_01_impactanim_01")
    val ranged_impact = find("trailblazer_guardian_01_attack_ranged_01_impactanim_01")
}

/**
 * The Guardian relic (tier 7 in the code, "tier 8" in the plan and on the wiki). Its guardian horn
 * summons a guardian that follows the player for [DURATION_TICKS] ticks (30 minutes) and, every
 * [ATTACK_INTERVAL] ticks, attacks the npc the player is fighting:
 * - with the style the npc has the lowest defence bonus against (melee, ranged or magic);
 * - with an accuracy roll of [ACCURACY], hitting [MIN_HIT]-[MAX_HIT] (a miss is a 0);
 * - with ranged or magic in a multi-combat area (the whole isle is one), also hitting the other
 *   npcs next to the target, unless "Toggle-modes" has switched that off.
 *
 * The hits are the player's, so the kills and drops are theirs. It never attacks players, works
 * alongside an Arceuus thrall, and leaves when the player dies or logs out.
 *
 * "Toggle-modes" offers two switches, both kept over logout with the outfit
 * ([GuardianVarps.modes]): the area attack (on at first) and auto-summon (off at first). With
 * auto-summon on, a guardian appears by itself whenever an npc within [RANGE] is fighting the
 * player and none is out, as long as the horn is in the pack. Dismissing it with the horn holds
 * auto-summon back until the horn summons one again or auto-summon is switched back on.
 *
 * It appears beside its owner and walks behind them ([NpcFollowWalker]), looking at its owner, or
 * at the npc they are fighting while that is within [RANGE].
 *
 * With melee it walks up to the target and strikes from beside it; with ranged or magic it attacks
 * from where it stands.
 *
 * Guesses: the area attack reaches the npcs within one tile of the target; ranged and magic reach
 * [RANGE] tiles, like the Arceuus thralls; "Toggle-modes" is a two-option menu; auto-summon needs
 * the horn in the pack (not the bank) and counts "in combat" as an npc fighting the player; a
 * dismissal holds it back as described above.
 */
class LeagueGuardian
@Inject
constructor(
    private val tools: LeagueRelicTools,
    private val npcRegistry: NpcRegistry,
    private val npcList: NpcList,
    private val npcTypes: NpcTypeList,
    private val worldQueues: WorldQueueList,
    private val worldRepo: WorldRepository,
    private val modifier: NpcHitModifier,
    private val walker: NpcFollowWalker,
    private val random: GameRandom,
) : PluginScript() {
    private class Guardian(val npc: Npc, val expires: Int) {
        var nextAttack: Int = 0
        val trail = NpcFollowWalker.Trail()
    }

    private val guardians = WeakHashMap<Player, Guardian>()

    /** Players with auto-summon on, checked every tick. */
    private val autoSummoners = WeakHashMap<Player, Unit>()

    /** Players who dismissed their guardian with the horn: auto-summon waits for a new summon. */
    private val heldBack = WeakHashMap<Player, Unit>()

    private var Player.aggressiveNpc: NpcUid? by typeNpcUidVarp(varps.aggressive_npc)

    /** The guardian [player] has summoned, if it is still out. */
    fun guardianOf(player: Player): Npc? = guardians[player]?.npc

    override fun ScriptContext.startup() {
        onOpHeld1(isle_objs.guardian_horn) { summon() }
        onOpHeld2(isle_objs.guardian_horn) { dismissByHorn() }
        onOpHeld3(isle_objs.guardian_horn) { toggleModes() }
        onOpHeld4(isle_objs.guardian_horn) { changeOutfit() }
        onPlayerLogin { if (isAutoSummon(player)) autoSummoners[player] = Unit }
        onPlayerLogout {
            dismiss(player)
            autoSummoners.remove(player)
            heldBack.remove(player)
        }
        onEvent<PlayerDeathEvents.Died> { dismiss(player) }
        // In the line behind the owner the guardian walks last, after a pet and a thrall.
        walker.register(NpcFollowWalker.Rank.Guardian) { lateCycle() }
        onEvent<GameLifecycle.LateCycle> {
            autoSummons()
            walker.lateCycle()
        }
    }

    fun isAreaOff(player: Player): Boolean = player.vars[GuardianVarps.modes] and AREA_OFF != 0

    fun isAutoSummon(player: Player): Boolean =
        player.vars[GuardianVarps.modes] and AUTO_SUMMON != 0

    private fun outfitOf(player: Player): Int =
        ((player.vars[GuardianVarps.modes] shr OUTFIT_SHIFT) and OUTFIT_MASK).coerceIn(
            0,
            GuardianNpcs.outfits.lastIndex,
        )

    private fun setModes(player: Player, modes: Int) {
        VarPlayerIntMapSetter.set(player, GuardianVarps.modes, modes)
    }

    private fun ProtectedAccess.summon() {
        if (!usable()) {
            return
        }
        dismiss(player)
        heldBack.remove(player)
        if (!spawn(player)) {
            mes("There is no room for your guardian here.")
            return
        }
        anim(if (isBodyTypeB()) GuardianSeqs.summon_female else GuardianSeqs.summon)
        spotanim(GuardianSpotanims.summon)
        mes("You blow the horn and your guardian answers.")
    }

    /** Spawns [player]'s guardian beside them. @return whether there was room for it. */
    private fun spawn(player: Player, expires: Int? = null): Boolean {
        val outfit = GuardianNpcs.outfits[outfitOf(player)]
        val type = npcTypes[outfit]
        val npc = Npc(type, walker.tileBeside(player, type.size))
        walker.claim(npc)
        npc.facePlayer(player)
        if (!npcRegistry.add(npc).isSuccess()) {
            return false
        }
        npc.hideAllOps()
        npc.anim(GuardianSeqs.spawn)
        val clock = player.currentMapClock
        val guardian = Guardian(npc, expires ?: (clock + DURATION_TICKS))
        guardians[player] = guardian
        worldQueues.add(1) { tick(player, guardian) }
        return true
    }

    private fun ProtectedAccess.dismissByHorn() {
        if (guardians[player] == null) {
            mes("You have no guardian to dismiss.")
            return
        }
        dismiss(player)
        if (isAutoSummon(player)) {
            heldBack[player] = Unit
        }
        mes("Your guardian departs.")
    }

    private suspend fun ProtectedAccess.toggleModes() {
        if (!usable()) {
            return
        }
        val area = if (isAreaOff(player)) "off" else "on"
        val auto = if (isAutoSummon(player)) "on" else "off"
        val pickArea =
            choice2(
                "Area attacks in multi-combat (now $area).",
                true,
                "Auto-summon in combat (now $auto).",
                false,
                title = "Toggle which mode?",
            )
        if (pickArea) toggleArea() else toggleAutoSummon()
    }

    private fun ProtectedAccess.toggleArea() {
        val off = !isAreaOff(player)
        setModes(player, player.vars[GuardianVarps.modes] xor AREA_OFF)
        val state = if (off) "will no longer" else "will now"
        mes("Your guardian ${LeagueChat.blue(state)} use area attacks in multi-combat.")
    }

    private fun ProtectedAccess.toggleAutoSummon() {
        val on = !isAutoSummon(player)
        setModes(player, player.vars[GuardianVarps.modes] xor AUTO_SUMMON)
        heldBack.remove(player)
        if (on) {
            autoSummoners[player] = Unit
        } else {
            autoSummoners.remove(player)
        }
        val state = if (on) "will now" else "will no longer"
        mes("Your guardian ${LeagueChat.blue(state)} answer by itself when you are in combat.")
    }

    private fun ProtectedAccess.changeOutfit() {
        if (!usable()) {
            return
        }
        val next = (outfitOf(player) + 1) % GuardianNpcs.outfits.size
        val modes = player.vars[GuardianVarps.modes] and (OUTFIT_MASK shl OUTFIT_SHIFT).inv()
        setModes(player, modes or (next shl OUTFIT_SHIFT))
        // Only the look changes: the same npc is transmogged, keeping its tile, walk and facing.
        val npc = guardians[player]?.npc
        if (npc != null) {
            val type = npcTypes[GuardianNpcs.outfits[next]]
            if (npc.type.isType(type)) {
                npc.resetTransmog()
            } else {
                npc.transmog(type, Int.MAX_VALUE)
            }
        }
        mes("Your guardian takes on a new look.")
    }

    private fun tick(owner: Player, guardian: Guardian) {
        if (guardians[owner] !== guardian) {
            return
        }
        val clock = owner.currentMapClock
        val gone =
            owner.slotId == PathingEntity.INVALID_SLOT ||
                guardian.npc.slotId == PathingEntity.INVALID_SLOT
        if (gone || clock >= guardian.expires) {
            dismiss(owner)
            if (!gone) {
                owner.mes("Your guardian's watch is over.")
            }
            return
        }
        if (clock >= guardian.nextAttack && attack(owner, guardian.npc)) {
            guardian.nextAttack = clock + ATTACK_INTERVAL
        }
        worldQueues.add(1) { tick(owner, guardian) }
    }

    /**
     * Once a tick: summons a guardian for every player with auto-summon on who has none out while
     * an npc nearby is fighting them.
     */
    private fun autoSummons() {
        if (autoSummoners.isEmpty()) {
            return
        }
        for (player in autoSummoners.keys.toList()) {
            if (guardians[player] != null || player in heldBack) {
                continue
            }
            if (player.slotId == PathingEntity.INVALID_SLOT || player.hitpoints <= 0) {
                continue
            }
            val foe = foe(player)
            if (foe == null || !player.isWithinDistance(foe, RANGE)) {
                continue
            }
            if (!tools.isChosen(player, RelicItem.Guardian)) {
                continue
            }
            if (!player.inv.contains(isle_objs.guardian_horn)) {
                continue
            }
            if (spawn(player)) {
                player.mes("Your guardian answers the call of battle.")
            }
        }
    }

    /**
     * Once a tick, after players have moved: every guardian walks behind its owner (jumping back
     * after a teleport or a ladder), looking at what they are fighting while it is within reach,
     * and at its owner otherwise.
     */
    private fun lateCycle() {
        if (guardians.isEmpty()) {
            return
        }
        for ((owner, guardian) in guardians.entries.toList()) {
            val npc = guardian.npc
            if (
                owner.slotId == PathingEntity.INVALID_SLOT ||
                    npc.slotId == PathingEntity.INVALID_SLOT
            ) {
                continue
            }
            val target = target(owner, npc)
            val melee = target != null && weakestStyle(target) == HitType.Melee
            if (
                melee &&
                    npc.coords.level == owner.coords.level &&
                    npc.isWithinDistance(owner, LEASH)
            ) {
                walker.approach(npc, checkNotNull(target), guardian.trail)
            } else {
                walker.walk(npc, owner, guardian.trail, LEASH)
            }
            if (target != null) {
                npc.faceNpc(target)
            } else {
                npc.facePlayer(owner)
            }
        }
    }

    /** The npc [owner] is fighting, while it can be attacked and is within the guardian's reach. */
    private fun target(owner: Player, npc: Npc): Npc? =
        foe(owner)?.takeIf { npc.isWithinDistance(it, RANGE) }

    /** The npc fighting [player], while it is alive and can be attacked. */
    private fun foe(player: Player): Npc? {
        val uid = player.aggressiveNpc ?: return null
        val target = npcList[uid.slotId] ?: return null
        if (target.uid != uid || !target.isValidTarget() || target.hitpoints <= 0) {
            return null
        }
        return target
    }

    /** Attacks what [owner] is fighting, if that is near. @return whether it attacked. */
    private fun attack(owner: Player, npc: Npc): Boolean {
        val target = target(owner, npc) ?: return false
        val style = weakestStyle(target)
        if (style == HitType.Melee && !walker.inMeleeReach(npc, target)) {
            // Melee strikes only from beside the target; it is still walking up.
            return false
        }
        npc.faceNpc(target)
        when (style) {
            HitType.Melee -> {
                // Its own punch: the target's attack animation is built for the target's skeleton.
                npc.anim(GuardianSeqs.punch)
                hit(owner, target, style, delay = 1)
            }
            else -> {
                npc.anim(GuardianSeqs.cast)
                npc.spotanim(GuardianSpotanims.cast)
                cast(owner, npc, target, style)
                if (!isAreaOff(owner)) {
                    for (other in neighbours(target)) {
                        cast(owner, npc, other, style)
                    }
                }
            }
        }
        return true
    }

    private fun cast(owner: Player, npc: Npc, target: Npc, style: HitType) {
        val magic = style == HitType.Magic
        val travel = if (magic) GuardianSpotanims.magic_travel else GuardianSpotanims.ranged_travel
        val proj =
            worldRepo.projAnim(
                npc,
                target,
                travel,
                if (magic) projanims.magic_spell else projanims.arrow,
            )
        val impact = if (magic) GuardianSpotanims.magic_impact else GuardianSpotanims.ranged_impact
        target.spotanim(impact, delay = proj.clientCycles)
        hit(owner, target, style, delay = proj.serverCycles)
    }

    private fun hit(owner: Player, target: Npc, style: HitType, delay: Int) {
        val damage = if (rollHit(target, style)) random.of(MIN_HIT, MAX_HIT) else 0
        target.queueHit(owner, delay = delay, type = style, damage = damage, modifier = modifier)
    }

    /** The attackable npcs within one tile of [target], for the area attack. */
    private fun neighbours(target: Npc): List<Npc> {
        val found = ArrayList<Npc>()
        val centre = target.coords
        for (dx in -AREA_RADIUS..AREA_RADIUS) {
            for (dz in -AREA_RADIUS..AREA_RADIUS) {
                val tile = CoordGrid(centre.x + dx, centre.z + dz, centre.level)
                for (other in npcRegistry.findAll(tile)) {
                    if (other !== target && other !in found && isAttackable(other)) {
                        found += other
                    }
                }
            }
        }
        return found
    }

    private fun isAttackable(npc: Npc): Boolean =
        npc.isValidTarget() &&
            npc.hitpoints > 0 &&
            npc.visType.op.any { it.equals("Attack", ignoreCase = true) }

    /** Whether the [ACCURACY] roll beats [target]'s defence roll against [style]. */
    private fun rollHit(target: Npc, style: HitType): Boolean {
        val type = target.visType
        val (level, bonus) =
            when (style) {
                HitType.Magic -> target.magicLvl to type.param(params.defence_magic)
                HitType.Ranged -> target.defenceLvl to type.param(params.defence_ranged)
                else -> target.defenceLvl to meleeDefence(target)
            }
        val defence = (level + 9) * (bonus + 64)
        val chance =
            if (ACCURACY > defence) {
                1.0 - (defence + 2.0) / (2.0 * (ACCURACY + 1))
            } else {
                ACCURACY / (2.0 * (defence + 1))
            }
        return random.randomDouble() < chance
    }

    /** The style [target] is weakest against: its lowest defence bonus, melee first on a tie. */
    fun weakestStyle(target: Npc): HitType {
        val type = target.visType
        val melee = meleeDefence(target)
        val ranged = type.param(params.defence_ranged)
        val magic = type.param(params.defence_magic)
        return when {
            melee <= ranged && melee <= magic -> HitType.Melee
            ranged <= magic -> HitType.Ranged
            else -> HitType.Magic
        }
    }

    private fun meleeDefence(target: Npc): Int {
        val type = target.visType
        return minOf(
            type.param(params.defence_stab),
            type.param(params.defence_slash),
            type.param(params.defence_crush),
        )
    }

    private fun dismiss(player: Player) {
        val guardian = guardians.remove(player) ?: return
        removeNpc(guardian)
    }

    private fun removeNpc(guardian: Guardian) {
        if (guardian.npc.slotId != PathingEntity.INVALID_SLOT) {
            npcRegistry.del(guardian.npc)
        }
    }

    private fun ProtectedAccess.usable(): Boolean {
        if (tools.isChosen(player, RelicItem.Guardian)) {
            return true
        }
        mes("Only someone with the Guardian relic can blow the horn.")
        return false
    }

    companion object {
        const val DURATION_TICKS = 3000
        const val ATTACK_INTERVAL = 4
        const val ACCURACY = 45_000
        const val MIN_HIT = 5
        const val MAX_HIT = 13
        const val RANGE = 10
        const val AREA_RADIUS = 1
        const val LEASH = 15

        private const val AREA_OFF = 1
        private const val AUTO_SUMMON = 2
        private const val OUTFIT_SHIFT = 2
        private const val OUTFIT_MASK = 3
    }
}
