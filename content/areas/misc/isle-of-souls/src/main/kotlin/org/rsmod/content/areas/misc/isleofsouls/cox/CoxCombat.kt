package org.rsmod.content.areas.misc.isleofsouls.cox

import jakarta.inject.Inject
import kotlin.math.max
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.commons.types.MeleeAttackType
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.output.Camera
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpcU
import org.rsmod.api.spells.MagicSpellRegistry
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
import org.rsmod.content.areas.misc.isleofsouls.event.CoxSynths
import org.rsmod.content.areas.misc.isleofsouls.toa.ToaProjAnims
import org.rsmod.content.skills.mining.scripts.Mining.Companion.pickaxeLevelReq
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** Small shared rules the rooms read. */
object CoxCombat {
    /** Whether [player]'s spell is a fire spell (by their autocast; set by [CoxCombatScript]). */
    var isFireSpell: (Player) -> Boolean = { false }

    /** Whether [player]'s autocast is a water or ice spell (or Humidify) that douses flames. */
    var isWaterOrIceSpell: (Player) -> Boolean = { false }

    /** The wielded weapon's name, lower case ("" when unarmed). */
    var weaponName: (Player) -> String = { "" }

    fun wieldsPickaxe(player: Player): Boolean = weaponName(player).endsWith("pickaxe")

    fun wieldsHalberd(player: Player): Boolean = weaponName(player).contains("halberd")

    /** The wielded pickaxe's Mining level (0 for none; set by [CoxCombatScript]). */
    var pickaxeLevel: (Player) -> Int = { 0 }
}

/** The combat rooms and scavengers, and the room locs they share (fires, tendrils, crystals). */
class CoxCombatScript
@Inject
constructor(
    private val rooms: CoxRoomRegistry,
    private val raids: CoxRaids,
    private val npcRepo: NpcRepository,
    private val objTypes: ObjTypeList,
    private val spells: MagicSpellRegistry,
) : PluginScript() {
    override fun ScriptContext.startup() {
        CoxCombat.isFireSpell = { player ->
            val spell = spells.getAutocastSpell(player.vars[varbits.autocast_spell])
            spell != null && objTypes[spell.obj].name.lowercase().startsWith("fire")
        }
        CoxCombat.isWaterOrIceSpell = { player ->
            val spell = spells.getAutocastSpell(player.vars[varbits.autocast_spell])
            val name = spell?.let { objTypes[it.obj].name.lowercase() } ?: ""
            name.startsWith("water") || name.startsWith("ice") || name.startsWith("humidify")
        }
        CoxCombat.weaponName = { player ->
            player.worn[WEAPON_SLOT]?.let { objTypes[it].name.lowercase() } ?: ""
        }
        CoxCombat.pickaxeLevel = { player ->
            player.worn[WEAPON_SLOT]?.let { objTypes[it].pickaxeLevelReq } ?: 0
        }

        rooms.register(CoxRoomType.SmallScavengers) { env, raid, room ->
            CoxScavengers(env, raid, room)
        }
        rooms.register(CoxRoomType.LargeScavengers) { env, raid, room ->
            CoxScavengers(env, raid, room)
        }
        rooms.register(CoxRoomType.Tekton) { env, raid, room -> CoxTekton(env, raid, room) }
        rooms.register(CoxRoomType.Muttadiles) { env, raid, room -> CoxMuttadiles(env, raid, room) }
        rooms.register(CoxRoomType.Vanguards) { env, raid, room -> CoxVanguards(env, raid, room) }
        rooms.register(CoxRoomType.Vasa) { env, raid, room -> CoxVasa(env, raid, room) }
        rooms.register(CoxRoomType.Vespula) { env, raid, room -> CoxVespula(env, raid, room) }
        rooms.register(CoxRoomType.Guardians) { env, raid, room -> CoxGuardians(env, raid, room) }
        rooms.register(CoxRoomType.Shamans) { env, raid, room -> CoxShamans(env, raid, room) }
        rooms.register(CoxRoomType.Mystics) { env, raid, room -> CoxMystics(env, raid, room) }

        for (loc in listOf(cox_locs.tekton_fire, cox_locs.vasa_fire)) onOpLoc1(loc) {
            crossOver(it.loc)
        }
        for (loc in
            listOf(cox_locs.mutt_tendrils, cox_locs.shaman_tendrils, cox_locs.vespula_tendrils)) {
            onOpLoc1(loc) { crossOver(it.loc) }
        }
        onOpLoc1(cox_locs.corridor_rocks) { shortcut(it.loc) }
        onOpLoc1(cox_locs.corridor_roots) { shortcut(it.loc) }
        onOpLoc1(cox_locs.vespula_herb) { pickBlossom() }
        for (grub in listOf(cox_npcs.grub_healthy, cox_npcs.grub_sickly, cox_npcs.grub_infected)) {
            onOpNpcU(grub, cox_objs.vespula_herb) { feedGrub(it.npc) }
        }
        onOpNpc1(cox_npcs.meat_tree) { chopTree(it.npc) }
        // The mystics' portals: start to end, end to start, the middle either way (TSPS).
        onOpLoc1(cox_locs.mystic_portal_start) { travel(2) }
        onOpLoc1(cox_locs.mystic_portal_end) { travel(0) }
        onOpLoc1(cox_locs.mystic_portal_middle) { travelFromMiddle() }

        coxMonsterDeaths(
            rooms,
            npcRepo,
            mapOf(
                cox_npcs.scavenger_a to cox_seqs.scavenger_death,
                cox_npcs.scavenger_b to cox_seqs.scavenger_death,
                cox_npcs.shaman_a to cox_seqs.shaman_death,
                cox_npcs.shaman_b to cox_seqs.shaman_death,
                cox_npcs.shaman_spawn to null,
                cox_npcs.mystic_a to cox_seqs.mystic_death,
                cox_npcs.mystic_b to cox_seqs.mystic_death,
                cox_npcs.mystic_c to cox_seqs.mystic_death,
                cox_npcs.soldier_flying to cox_seqs.vespula_death,
                cox_npcs.soldier_walking to null,
                cox_npcs.vasa_crystal to null,
                cox_npcs.mutt_small to null,
            ),
        )
        coxBosses(
            rooms,
            listOf(
                cox_npcs.tekton_waiting,
                cox_npcs.tekton_walking,
                cox_npcs.tekton_fighting,
                cox_npcs.tekton_walking_enraged,
                cox_npcs.tekton_fighting_enraged,
                cox_npcs.tekton_hammering,
                cox_npcs.mutt_submerged,
                cox_npcs.mutt_large,
                cox_npcs.vanguard_dormant,
                cox_npcs.vanguard_walking,
                cox_npcs.vanguard_melee,
                cox_npcs.vanguard_ranged,
                cox_npcs.vanguard_magic,
                cox_npcs.vasa_dormant,
                cox_npcs.vasa_walking,
                cox_npcs.vasa_healing,
                cox_npcs.vespula_flying,
                cox_npcs.vespula_enraged,
                cox_npcs.vespula_walking,
                cox_npcs.vespula_portal,
                cox_npcs.grub_healthy,
                cox_npcs.grub_sickly,
                cox_npcs.grub_infected,
                cox_npcs.guardian_left,
                cox_npcs.guardian_right,
                cox_npcs.meat_tree,
            ),
        )
    }

    private fun ProtectedAccess.runtime(): CoxRoomRuntime? {
        val raid = raids.raidOf(player) ?: return null
        val room = raid.roomAt(player.coords) ?: return null
        return rooms.runtime(raid, room)
    }

    private fun ProtectedAccess.crossOver(loc: BoundLocInfo) {
        val footprint =
            (0 until loc.adjustedWidth).flatMap { dx ->
                (0 until loc.adjustedLength).map { dz -> loc.coords.translate(dx, dz) }
            }
        raids.crossOver(player, footprint)
    }

    private suspend fun ProtectedAccess.shortcut(loc: BoundLocInfo) {
        val room = runtime() as? CoxScavengers ?: return
        room.swing(this, loc)
    }

    private fun ProtectedAccess.pickBlossom() {
        if (inv.isFull()) {
            mes("You don't have room for a blossom.")
            return
        }
        anim(cox_seqs.picking)
        soundSynth(CoxSynths.pick_blossom)
        invAdd(inv, cox_objs.vespula_herb, 1)
    }

    private fun ProtectedAccess.feedGrub(npc: Npc) {
        val room = runtime() as? CoxVespula ?: return
        invDel(inv, cox_objs.vespula_herb, 1)
        soundSynth(CoxSynths.eat)
        room.feed(player, npc)
    }

    private fun ProtectedAccess.travel(index: Int) {
        val room = runtime() as? CoxMystics ?: return
        val to = room.portalTile(index)
        soundSynth(CoxSynths.mystic_portal)
        room.later(2) { room.teleport(player, to) }
    }

    private suspend fun ProtectedAccess.travelFromMiddle() {
        val room = runtime() as? CoxMystics ?: return
        var index = -1
        startDialogue {
            index = choice2("End of the room", 2, "Start of the room", 0, title = "Choose location")
        }
        if (index >= 0) travel(index)
    }

    private suspend fun ProtectedAccess.chopTree(npc: Npc) {
        val room = runtime() as? CoxMuttadiles ?: return
        anim(cox_seqs.woodcutting)
        mes("You swing your axe...")
        delay(CHOP_TICKS)
        room.chop(player)
    }

    private companion object {
        const val WEAPON_SLOT = 3
        const val CHOP_TICKS = 5
    }
}

// Scavengers
// -------------------------------------------------------------------------------------------------

/**
 * Scavenger beasts (Wiki): their number follows the party, each drops three items. TSPS's counts (1
 * solo, 2 up to 4, 3 to 7, 4 to 15, then one more each 8) and its captures (one comes back 4 ticks
 * after another dies). The large room's shortcut (rocks or a rotten sapling) gives 5 x its level in
 * points; the level is random between the party's lowest and highest (TSPS's guess). Drops: the
 * Wiki's secondaries (stinkhorn 3-11, cicely 3-6, juice 5-14, each 2/18); the rest of the table
 * (cave worms, planks, seeds, gourds) is a guess.
 */
class CoxScavengers(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private var shortcut: LocInfo? = null
    private var shortcutLevel = 1
    private var shortcutCleared = false

    override fun build() {
        complete()
        if (checkNotNull(room).type == CoxRoomType.LargeScavengers) {
            val type = if (chance(2)) cox_locs.corridor_rocks else cox_locs.corridor_roots
            shortcut = placeLoc(pick3(SHORTCUTS), type)
        }
    }

    override fun onEntered(player: Player) {
        if (!raid.started || monsters.isNotEmpty() || shortcutLevel > 1) return
        val levels = raid.raiders.map { it.player.statBase(stats.mining) }
        shortcutLevel = roll(levels.minOrNull() ?: 1, (levels.maxOrNull() ?: 1) + 2).coerceIn(1, 99)
        repeat(count(raid.scaling.size)) { spawnBeast() }
    }

    private fun count(raiders: Int): Int =
        when {
            raiders <= 1 -> 1
            raiders <= 4 -> 2
            raiders <= 7 -> 3
            raiders <= 15 -> 4
            else -> minOf(8, 4 + (raiders - 8) / 8)
        }

    private fun spawnBeast() {
        val centre = tile(checkNotNull(room).type.sourceX(variant) + 16, room.type.sourceZ + 16)
        repeat(30) {
            val at = centre.translate(roll(-5, 5), roll(-5, 5))
            if (walkable(at) && walkable(at.translate(1, 1)) && inRoom(at)) {
                val npc =
                    spawnAt(
                        if (chance(2)) cox_npcs.scavenger_a else cox_npcs.scavenger_b,
                        at,
                        CoxScaling.Bases.scavenger,
                    )
                val attack =
                    NpcAttack(
                        NpcAttackStyle.Melee,
                        anim = cox_seqs.scavenger_attack,
                        maxHit = scaledMaxHit(CoxScaling.Bases.scavenger, 13),
                    )
                monster(npc, attack, range = 1, speed = 4)
                return
            }
        }
    }

    override fun onAfter() {
        driveMonsters()
    }

    override fun monsterDied(npc: Npc) {
        val at = npc.coords
        repeat(3) { dropOne(at) }
        later(RESPAWN_TICKS) { if (!raid.ended) spawnBeast() }
    }

    private fun dropOne(at: CoordGrid) {
        when (roll(1, 18)) {
            1,
            2 -> drop(cox_objs.stinkhorn, at, roll(3, 11))
            3,
            4 -> drop(cox_objs.cicely, at, roll(3, 6))
            5,
            6 -> drop(cox_objs.endarkened_juice, at, roll(5, 14))
            7,
            8,
            9 -> drop(cox_objs.cave_worms, at, roll(5, 12))
            10,
            11,
            12 -> drop(cox_objs.plank, at, roll(1, 3))
            13 -> drop(cox_objs.golpar_seed, at, roll(1, 3))
            14 -> drop(cox_objs.buchu_seed, at, roll(1, 3))
            15 -> drop(cox_objs.noxifer_seed, at, roll(1, 2))
            16,
            17 -> drop(cox_objs.gourd_vial, at, roll(1, 3))
            else -> Unit
        }
    }

    suspend fun swing(access: ProtectedAccess, loc: BoundLocInfo) {
        val player = access.player
        if (shortcutCleared) return
        val rocks = env.locRepo.findExact(loc.coords, env.locTypes[cox_locs.corridor_rocks]) != null
        val stat = if (rocks) stats.mining else stats.woodcutting
        if (player.stat(stat) < shortcutLevel) {
            player.mes(
                "You need a ${if (rocks) "Mining" else "Woodcutting"} level of $shortcutLevel to clear this."
            )
            return
        }
        access.anim(if (rocks) cox_seqs.hammer else cox_seqs.woodcutting)
        access.delay(4)
        playerSound(player, if (rocks) CoxSynths.seal_hit else CoxSynths.chop_sapling)
        val odds = (raid.scaling.size / 3).coerceIn(5, 20)
        if (!chance(odds)) return
        shortcutCleared = true
        val current = shortcut ?: return
        swapLoc(
            current,
            if (rocks) cox_locs.corridor_rocks_cleared else cox_locs.corridor_roots_cleared,
        )
        areaSound(if (rocks) CoxSynths.mine_rock else CoxSynths.tree_stump, loc.coords, range = 4)
        env.raids.addPoints(raid, player, shortcutLevel * 5)
        player.mes("You clear the way.")
    }

    override fun pointsPerHitpoint(npc: Npc): Int = POINTS_PER_HP

    companion object {
        const val RESPAWN_TICKS = 4
        val SHORTCUTS =
            listOf(CoordGrid(3272, 5222, 0), CoordGrid(3314, 5238, 0), CoordGrid(3353, 5224, 0))
    }
}

// Tekton
// -------------------------------------------------------------------------------------------------

/**
 * Tekton (Wiki, TSPS's captures): immune to ranged, magic does a fifth. He wakes on a 4-tick pulse
 * once a raider is within 4 tiles; he rises, the fire shuts the way in and he walks to the raiders,
 * stomping anyone under him (1-3). In reach he plants himself and swings 3 ticks later (2 enraged),
 * then every 3, hitting everyone in reach (stab, slash or crush, 52 at the base scale; 59 enraged).
 * After 9 swings (16 after each repair), or with nobody in reach when a swing is due, he goes back
 * to his anvil for 12-21 ticks, sending two sparks at each raider every 4 ticks (a 3x3, 10-20) and
 * healing 1% + 1 every 3 ticks; then he comes back enraged until his 6th swing. Drops 5 stinkhorn.
 */
class CoxTekton(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private lateinit var tekton: Npc
    private var woken = false
    private var walkFrom = 0
    private var planted = false
    private var swings = 0
    private var limit = FIRST_SWINGS
    private var anvilUntil = -1
    private var enragedSwings = 0
    private var nextSwing = 0
    private var fire: LocInfo? = null

    override fun build() {
        tekton =
            spawn(cox_npcs.tekton_waiting, pick3(ANVIL), CoxScaling.Bases.tekton, tekton = true)
        blockExit(listOf(pick3(CRYSTAL)), cox_locs.crystal_orange)
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    private fun wake() {
        woken = true
        fire = placeLoc(pick3(FIRE), cox_locs.tekton_fire)
        tekton.anim(cox_seqs.tekton_rise)
        transform(tekton, cox_npcs.tekton_walking)
        walkFrom = now + RISE_TICKS
    }

    override fun onTick() {
        if (!tekton.isSlotAssigned) return
        if (!woken) {
            if (now % PULSE == 0 && fightPlayers().any { gap(tekton, it.coords) <= WAKE_RANGE }) {
                wake()
            }
            return
        }
        if (anvilUntil > 0) {
            anvil()
            return
        }
        if (now < walkFrom) return
        val players = fightPlayers()
        val enraged = enragedSwings > 0
        if (!planted) {
            for (player in players) if (gap(tekton, player.coords) == 0) hurt(player, roll(1, 3))
        }
        val target = players.minByOrNull { gap(tekton, it.coords) } ?: return
        val inReach = players.filter { gap(tekton, it.coords) == 1 }
        if (inReach.isEmpty()) {
            if (planted && now >= nextSwing) {
                // Nobody in reach when he looks: back to the anvil (wiki).
                toAnvil()
                return
            }
            if (planted) return
            tekton.facePlayer(target)
            if (now % STEP_SOUND_TICKS == 0) {
                areaSound(CoxSynths.tekton_step, tekton.coords, range = 7)
            }
            stepToward(tekton, target.coords)
            return
        }
        if (!planted) {
            planted = true
            tekton.resetMovement()
            transform(
                tekton,
                if (enraged) cox_npcs.tekton_fighting_enraged else cox_npcs.tekton_fighting,
            )
            tekton.anim(if (enraged) cox_seqs.tekton_stance_enraged else cox_seqs.tekton_stance)
            nextSwing = now + if (enraged) 2 else SWING_TICKS
            return
        }
        tekton.facePlayer(target)
        if (now < nextSwing) return
        nextSwing = now + SWING_TICKS
        val type = pick(listOf(MeleeAttackType.Stab, MeleeAttackType.Slash, MeleeAttackType.Crush))
        val attack =
            NpcAttack(
                NpcAttackStyle.Melee,
                maxHit = scaledMaxHit(CoxScaling.Bases.tekton, if (enraged) 59 else 52),
                meleeType = type,
            )
        // He hits the side in front of him and the side to his right: everyone in reach here.
        for ((index, player) in inReach.withIndex()) {
            strike(tekton, player, attack, playAnim = index == 0)
        }
        if (enraged && --enragedSwings == 0) restat(tekton, CoxScaling.Bases.tekton, tekton = true)
        if (++swings >= limit) {
            swings = 0
            limit = AFTER_REPAIR
            toAnvil()
        }
    }

    private fun toAnvil() {
        planted = false
        enragedSwings = 0
        tekton.anim(cox_seqs.tekton_to_anvil)
        transform(tekton, cox_npcs.tekton_hammering)
        PathingEntityCommon.telejump(tekton, env.collision, tile(pick3(ANVIL), tekton.size))
        anvilUntil = now + pick(ANVIL_TICKS)
    }

    private fun anvil() {
        val left = anvilUntil - now
        if (left % SPARK_TICKS == 0) {
            for (player in fightPlayers()) {
                repeat(2) {
                    val at = player.coords.translate(roll(-1, 1), roll(-1, 1))
                    val land =
                        projectileBy(
                            tekton.coords,
                            at,
                            cox_spots.meteor,
                            delay = 0,
                            base = 60,
                            perTile = 5,
                            type = ToaProjAnims.lob,
                        )
                    areaSound(CoxSynths.spark, tekton.coords, range = 8)
                    // A spark burns the 3x3 it lands on (wiki).
                    later(land) {
                        areaSound(CoxSynths.spark_hit, at, range = 8)
                        for (p in fightPlayers()) if (chebyshev(p.coords, at) <= 1) {
                            hurt(p, roll(10, 20))
                        }
                    }
                }
            }
        }
        // 1% + 1 every 3 ticks, not on his last (TSPS's capture: 85 at 8,400).
        if (left > 0 && left % HEAL_TICKS == 0) heal(tekton, tekton.baseHitpointsLvl / 100 + 1)
        if (now >= anvilUntil) {
            anvilUntil = -1
            enragedSwings = ENRAGED_SWINGS
            CoxScaling.apply(
                tekton,
                CoxScaling.scale(ENRAGED_BASE, scaling, tekton = true),
                keepHitpoints = true,
            )
            transform(tekton, cox_npcs.tekton_walking_enraged)
            tekton.anim(cox_seqs.tekton_rise_enraged)
            walkFrom = now + RISE_TICKS
        }
    }

    /** Wiki (Mod Ash): his stats recover 1 per 15 ticks. */
    override fun restoreTicks(npc: Npc): Int = if (npc === tekton) 15 else 0

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc !== tekton) return
        if (!woken) {
            hit.damage = 0
            return
        }
        when (hit.type) {
            HitType.Ranged -> hit.damage = 0
            HitType.Magic -> hit.damage /= 5
            else -> Unit
        }
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc !== tekton || completed) return
        for (p in roomPlayers()) drop(cox_objs.stinkhorn, p.coords, 5)
        despawn(tekton)
        fire?.let { removeLoc(it) }
        complete()
    }

    companion object {
        const val FIRST_SWINGS = 9
        const val AFTER_REPAIR = 16
        const val ENRAGED_SWINGS = 6
        const val SWING_TICKS = 3
        const val SPARK_TICKS = 4
        const val HEAL_TICKS = 3
        const val PULSE = 4

        /** He makes a footstep sound this often while walking. */
        const val STEP_SOUND_TICKS = 4
        const val WAKE_RANGE = 4
        const val RISE_TICKS = 2
        val ANVIL_TICKS = listOf(12, 15, 18, 21)
        val ENRAGED_BASE = CoxBase(300, 390, 390, 280, 1, 280, magicDefends = true)
        val ANVIL =
            listOf(CoordGrid(3279, 5298, 0), CoordGrid(3307, 5294, 0), CoordGrid(3341, 5298, 0))
        val CRYSTAL =
            listOf(CoordGrid(3270, 5294, 0), CoordGrid(3310, 5304, 0), CoordGrid(3352, 5296, 0))
        val FIRE =
            listOf(CoordGrid(3279, 5281, 0), CoordGrid(3311, 5281, 0), CoordGrid(3343, 5281, 0))
    }
}

// Muttadiles
// -------------------------------------------------------------------------------------------------

/**
 * Muttadiles (Wiki, TSPS's captures). The small one bites up close (28 at the base scale) and spits
 * at range (30); the large one waits submerged, its erratic magic (23) picking each raider it sees
 * 1 time in 3 every 6 ticks. When the small one dies the large one crawls out: up close it bites
 * (48) or stomps everyone in reach for half again (72); at range it keeps one style (ranged 45,
 * magic 23) for at least three attacks. Below half health either walks to the meat tree and eats 3
 * bites of 15% (at most three meals, giving up after 25 ticks), unless the raiders have cut it
 * down: it has 5 x the party's total Woodcutting (at least 100), a chop lands 20% at level 1 to 78%
 * at 99 for level / 2 -7 to +3. Each drops 1-3 stinkhorn mushrooms.
 */
class CoxMuttadiles(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private lateinit var small: Npc
    private lateinit var large: Npc
    private lateinit var tree: Npc
    private var treeHp = 100
    private val meals = HashMap<Npc, Int>()
    private var eating: Npc? = null
    private var eatBites = 0
    private var eatGiveUp = 0
    private var largeOut = false
    private var nextMagic = 0
    private var largeStyle = NpcAttackStyle.Ranged
    private var styleLeft = 0
    private val tendrils = ArrayList<LocInfo>()

    override fun build() {
        tree = spawn(cox_npcs.meat_tree, pick3(TREE))
        small = spawn(cox_npcs.mutt_small, pick3(SMALL), CoxScaling.Bases.muttadile_small)
        large = spawn(cox_npcs.mutt_submerged, pick3(LARGE), CoxScaling.Bases.muttadile_large)
        blockExit(listOf(pick3(CRYSTAL)))
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    override fun onStart() {
        for (t in pick3(TENDRILS)) tendrils += placeLoc(t, cox_locs.mutt_tendrils)
        val woodcutting = raid.active.sumOf { it.player.statBase(stats.woodcutting) }
        treeHp = max(TREE_MIN, TREE_PER_LEVEL * woodcutting)
        tree.baseHitpointsLvl = treeHp
        tree.hitpoints = treeHp
        monster(small, smallBite(), range = 7, speed = 4)
        nextMagic = now + MAGIC_TICKS
    }

    private fun smallBite() =
        NpcAttack(
            NpcAttackStyle.Melee,
            anim = cox_seqs.mutt_bite,
            sound = BossSynths.cox_slam,
            maxHit = scaledMaxHit(CoxScaling.Bases.muttadile_small, 28),
        )

    override fun swing(monster: CoxMonster, target: Player) {
        val npc = monster.npc
        val up = gap(npc, target.coords) == 1
        if (npc === small) {
            if (up) {
                strike(npc, target, smallBite())
            } else {
                spit(npc, target, scaledMaxHit(CoxScaling.Bases.muttadile_small, 30))
            }
            return
        }
        if (npc !== large) return
        val base = CoxScaling.Bases.muttadile_large
        if (up) {
            if (chance(2)) {
                // The stomp hits everyone in reach for half again its melee (wiki).
                npc.anim(cox_seqs.mutt_stomp)
                for (p in fightPlayers()) if (gap(npc, p.coords) <= 1) {
                    strike(
                        npc,
                        p,
                        NpcAttack(
                            NpcAttackStyle.Melee,
                            maxHit = scaledMaxHit(base, 72),
                            meleeType = MeleeAttackType.Crush,
                        ),
                        playAnim = false,
                    )
                }
            } else {
                strike(
                    npc,
                    target,
                    NpcAttack(
                        NpcAttackStyle.Melee,
                        anim = cox_seqs.mutt_bite,
                        sound = BossSynths.cox_slam,
                        maxHit = scaledMaxHit(base, 48),
                    ),
                )
            }
            return
        }
        if (styleLeft <= 0) {
            largeStyle = if (chance(2)) NpcAttackStyle.Ranged else NpcAttackStyle.Magic
            styleLeft = 3
        }
        styleLeft--
        if (largeStyle == NpcAttackStyle.Ranged) {
            spit(npc, target, scaledMaxHit(base, 45))
        } else {
            magic(npc, target, scaledMaxHit(base, 23), anim = true)
        }
    }

    private fun spit(npc: Npc, target: Player, max: Int) {
        strike(
            npc,
            target,
            NpcAttack(
                NpcAttackStyle.Ranged,
                anim = cox_seqs.mutt_ranged,
                sound = BossSynths.cox_spit,
                projectile = cox_spots.spit,
                projanim = ToaProjAnims.lob,
                maxHit = max,
            ),
            through = 33,
        )
    }

    private fun magic(npc: Npc, target: Player, max: Int, anim: Boolean) {
        strike(
            npc,
            target,
            NpcAttack(
                NpcAttackStyle.Magic,
                anim = if (anim) cox_seqs.mutt_magic else null,
                sound = BossSynths.cox_magic_cast,
                projectile = cox_spots.dragon_fire,
                projanim = ToaProjAnims.orb,
                maxHit = max,
            ),
            through = 33,
            playAnim = anim,
        )
    }

    override fun onTick() {
        if (eating != null) {
            eat()
            return
        }
        driveMonsters()
        if (!largeOut && large.isSlotAssigned && now >= nextMagic) {
            nextMagic = now + MAGIC_TICKS
            // Erratic: each raider it sees has a 1 in 3 chance of being picked (wiki).
            for (target in fightPlayers()) {
                if (canSee(large, target.coords) && chance(3)) {
                    magic(large, target, scaledMaxHit(CoxScaling.Bases.muttadile_large, 23), false)
                }
            }
        }
        for (npc in listOf(small, large)) {
            if (!npc.isSlotAssigned || npc.hitpoints <= 0) continue
            if (npc === large && !largeOut) continue
            val eaten = meals[npc] ?: 0
            if (treeHp > 0 && eaten < MEALS && npc.hitpoints * 2 < npc.baseHitpointsLvl) {
                eating = npc
                eatBites = 0
                eatGiveUp = now + GIVE_UP_TICKS
                meals[npc] = eaten + 1
                monsters[npc]?.scripted = true
                return
            }
        }
    }

    private fun eat() {
        val npc = eating ?: return
        if (!npc.isSlotAssigned || treeHp <= 0 || now >= eatGiveUp && eatBites == 0) {
            stopEating(npc)
            return
        }
        if (gap(npc, tree.coords) > 1 && eatBites == 0) {
            stepToward(npc, tree.coords)
            return
        }
        npc.resetMovement()
        npc.faceNpc(tree)
        npc.anim(cox_seqs.mutt_bite)
        heal(npc, npc.baseHitpointsLvl * 15 / 100)
        if (++eatBites >= BITES) stopEating(npc)
    }

    private fun stopEating(npc: Npc) {
        monsters[npc]?.scripted = false
        eating = null
    }

    fun chop(player: Player) {
        if (treeHp <= 0) return
        val level = player.statBase(stats.woodcutting).coerceIn(1, 99)
        val odds = 20 + 58 * (level - 1) / 98
        if (env.random.of(100) >= odds) return
        val damage = max(1, level / 2 + roll(-7, 3))
        treeHp = (treeHp - damage).coerceAtLeast(0)
        tree.hitpoints = treeHp.coerceAtLeast(1)
        player.mes("You hack away some of the meat.")
        env.raids.addPoints(raid, player, TREE_POINTS)
        playerSound(player, CoxSynths.chop_sapling)
        if (treeHp <= 0) {
            for (p in roomPlayers()) playerSound(p, CoxSynths.tree_stump)
            despawn(tree)
            for (p in roomPlayers()) p.mes("The meat tree has been cut down.")
        }
    }

    override fun monsterDied(npc: Npc) {
        if (npc === small) emerge()
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc === large && largeOut && !completed) {
            despawn(large)
            for (p in roomPlayers()) drop(cox_objs.stinkhorn, p.coords, roll(1, 3))
            tendrils.forEach(::removeLoc)
            complete()
        }
    }

    private fun emerge() {
        for (p in roomPlayers()) drop(cox_objs.stinkhorn, p.coords, roll(1, 3))
        large.anim(cox_seqs.mutt_emerge)
        later(EMERGE_TICKS) {
            largeOut = true
            transform(large, cox_npcs.mutt_large)
            val bite =
                NpcAttack(
                    NpcAttackStyle.Melee,
                    anim = cox_seqs.mutt_bite,
                    sound = BossSynths.cox_slam,
                    maxHit = scaledMaxHit(CoxScaling.Bases.muttadile_large, 48),
                )
            monster(large, bite, range = 7, speed = 4)
        }
    }

    /** Wiki (Mod Ash): 1 per 15 ticks. */
    override fun restoreTicks(npc: Npc): Int = if (npc === small || npc === large) 15 else 0

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc === large && !largeOut) hit.damage = 0
        if (npc === tree) hit.damage = 0
    }

    companion object {
        const val TREE_MIN = 100
        const val TREE_PER_LEVEL = 5
        const val TREE_POINTS = 2
        const val MEALS = 3
        const val BITES = 3
        const val GIVE_UP_TICKS = 25
        const val MAGIC_TICKS = 6
        const val EMERGE_TICKS = 5
        val TREE =
            listOf(CoordGrid(3269, 5320, 0), CoordGrid(3301, 5320, 0), CoordGrid(3350, 5317, 0))

        /** TSPS's captured tiles (the north and east versions; the west one unchecked there). */
        val TENDRILS =
            listOf(
                listOf(CoordGrid(3279, 5313, 0), CoordGrid(3280, 5313, 0)),
                listOf(CoordGrid(3311, 5313, 0), CoordGrid(3312, 5313, 0)),
                listOf(CoordGrid(3343, 5313, 0), CoordGrid(3344, 5313, 0)),
            )
        val CRYSTAL =
            listOf(CoordGrid(3270, 5328, 0), CoordGrid(3308, 5335, 0), CoordGrid(3352, 5327, 0))
        val LARGE =
            listOf(CoordGrid(3282, 5332, 0), CoordGrid(3314, 5330, 0), CoordGrid(3337, 5330, 0))
        val SMALL =
            listOf(CoordGrid(3279, 5317, 0), CoordGrid(3311, 5317, 0), CoordGrid(3343, 5318, 0))
    }
}

// Vanguards
// -------------------------------------------------------------------------------------------------

/**
 * Vanguards (Wiki, TSPS's captures): three, one for each style, rising 5 ticks after the party
 * walks in; each attacks every 4 ticks, three at a time: the melee one hits its target three times
 * (18 each at the base scale), the ranged and magic ones (22) fire at their target and two tiles
 * near it. Protection prayers let a third through. Their balance is checked every 2 ticks: past 40%
 * between any two (33.3% in parties of five or more) they fall into their shells at once, heal to
 * full 4 ticks in and stand up 9-13 ticks later, each a spot round from its own (all one way);
 * otherwise they shuffle the same way, without healing, every 20-36 ticks. In their shells they
 * can't be hurt (a fatal hit leaves 1) and their drained stats come back. All three must die.
 */
class CoxVanguards(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private val guards = ArrayList<Npc>()
    private val roles = HashMap<Npc, Int>()
    private var nextShuffle = 0
    private var shelled = false
    private var healAt = -1
    private var standAt = -1
    private var spin = 1
    private val forms =
        listOf(cox_npcs.vanguard_melee, cox_npcs.vanguard_ranged, cox_npcs.vanguard_magic)

    override fun build() {
        for (t in pick3(SPOTS)) guards +=
            spawn(cox_npcs.vanguard_dormant, t, CoxScaling.Bases.vanguard)
        guards.forEachIndexed { i, npc -> roles[npc] = i }
        blockExit(listOf(pick3(CRYSTAL)))
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    override fun onStart() {
        guards.forEach { it.anim(cox_seqs.vanguard_spawn) }
        later(RISE_TICKS) {
            standUp(firstAttack = FIRST_ATTACK)
            nextShuffle = now + roll(20, 36)
        }
    }

    private fun standUp(firstAttack: Int) {
        shelled = false
        for (npc in guards) {
            val role = roles.getValue(npc)
            transform(npc, forms[role])
            npc.anim(
                when (role) {
                    0 -> cox_seqs.vanguard_rise_melee
                    1 -> cox_seqs.vanguard_rise_ranged
                    else -> cox_seqs.vanguard_rise_magic
                }
            )
            val max = scaledMaxHit(CoxScaling.Bases.vanguard, if (role == 0) 18 else 22)
            val style =
                when (role) {
                    0 -> NpcAttackStyle.Melee
                    1 -> NpcAttackStyle.Ranged
                    else -> NpcAttackStyle.Magic
                }
            val monster =
                monster(
                    npc,
                    NpcAttack(style, maxHit = max),
                    range = if (role == 0) 1 else 10,
                    speed = 4,
                    through = THROUGH,
                    delay = firstAttack,
                )
            monster.stationary = role != 0
        }
    }

    override fun swing(monster: CoxMonster, target: Player) {
        val npc = monster.npc
        val role = roles[npc] ?: return
        val max = monster.attack.maxHit ?: 0
        when (role) {
            0 -> {
                npc.anim(cox_seqs.vanguard_melee)
                target.soundSynth(BossSynths.cox_vanguard_melee)
                repeat(3) {
                    strike(
                        npc,
                        target,
                        NpcAttack(NpcAttackStyle.Melee, maxHit = max),
                        through = THROUGH,
                        playAnim = false,
                    )
                }
            }
            else -> {
                val magic = role == 2
                npc.anim(if (magic) cox_seqs.vanguard_magic else cox_seqs.vanguard_ranged)
                val spot = if (magic) cox_spots.vanguard_magic else cox_spots.vanguard_range
                val impact = if (magic) cox_spots.meteor else cox_spots.rock_splash
                strike(
                    npc,
                    target,
                    NpcAttack(
                        if (magic) NpcAttackStyle.Magic else NpcAttackStyle.Ranged,
                        projectile = spot,
                        projanim = ToaProjAnims.lob,
                        impactSpot = impact,
                        sound =
                            if (magic) BossSynths.cox_vanguard_magic
                            else BossSynths.cox_vanguard_ranged,
                        maxHit = max,
                    ),
                    through = THROUGH,
                    playAnim = false,
                )
                // The first lands about two ticks on (tsps: ranged 360, magic 156).
                areaSound(
                    if (magic) CoxSynths.spark_hit else CoxSynths.vanguard_ranged_hit,
                    target.coords,
                    delay = 60,
                    range = 8,
                )
                // Two more land on tiles near the target (wiki), on whoever stands there.
                val style = if (magic) NpcAttackStyle.Magic else NpcAttackStyle.Ranged
                repeat(2) {
                    val at = target.coords.translate(roll(-2, 2), roll(-2, 2))
                    val land =
                        projectileBy(npc.coords, at, spot, 30, 40, 6, type = ToaProjAnims.lob)
                    later(land) {
                        graphicAt(impact, at)
                        areaSound(
                            if (magic) CoxSynths.spark_hit else CoxSynths.vanguard_ranged_hit,
                            at,
                            range = 8,
                        )
                        for (p in fightPlayers()) if (p.coords == at && p !== target) {
                            val damage = roll(0, max)
                            hurt(p, if (prays(p, style)) damage * THROUGH / 100 else damage)
                        }
                    }
                }
            }
        }
    }

    override fun onTick() {
        if (shelled) {
            tickShells()
            return
        }
        driveMonsters()
        val alive = guards.filter { it.isSlotAssigned && it.hitpoints > 0 }
        if (alive.size >= 2 && now % BALANCE_TICKS == 0) {
            val shares = alive.map { it.hitpoints * 100 / it.baseHitpointsLvl.coerceAtLeast(1) }
            val limit = if (raid.scaling.size >= 5) 33 else 40
            if (shares.max() - shares.min() > limit) {
                intoShells(heal = true)
                return
            }
        }
        if (nextShuffle in 1..now && alive.size >= 2) intoShells(heal = false)
    }

    private fun intoShells(heal: Boolean) {
        shelled = true
        spin = if (chance(2)) 1 else -1
        for (npc in guards) {
            monsters.remove(npc)
            npc.resetMovement()
            npc.anim(
                when (roles[npc]) {
                    0 -> cox_seqs.vanguard_fall_melee
                    1 -> cox_seqs.vanguard_fall_ranged
                    else -> cox_seqs.vanguard_fall_magic
                }
            )
            transform(npc, cox_npcs.vanguard_walking)
            // Retreating into their shells restores their drained stats (wiki).
            restat(npc, CoxScaling.Bases.vanguard)
        }
        healAt = if (heal) now + HEAL_TICKS else -1
        standAt = now + roll(9, 13)
    }

    private fun tickShells() {
        if (healAt in 1..now) {
            healAt = -1
            for (npc in guards) {
                npc.anim(cox_seqs.vanguard_heal)
                heal(npc, npc.baseHitpointsLvl)
            }
        }
        if (now < standAt) return
        // Each takes the spot along from its own, all the same way round.
        val spots = guards.map { it.coords }
        val count = guards.size
        guards.forEachIndexed { i, npc ->
            val to = spots[Math.floorMod(i + spin, count)]
            PathingEntityCommon.telejump(npc, env.collision, to)
        }
        standUp(firstAttack = FIRST_ATTACK)
        nextShuffle = now + roll(20, 36)
    }

    override fun landing(npc: Npc, hit: org.rsmod.game.hit.Hit, damage: Int): Int {
        if (npc in guards && shelled) return 0
        return damage
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc !in guards) return
        if (shelled) {
            npc.hitpoints = 1
            return
        }
        guards -= npc
        roles.remove(npc)
        despawn(npc)
        if (guards.isEmpty()) complete()
    }

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc !in guards) return
        if (shelled || npc.visType.id == env.npcTypes[cox_npcs.vanguard_dormant].id) {
            hit.damage = 0
        }
    }

    companion object {
        const val RISE_TICKS = 5
        const val FIRST_ATTACK = 5
        const val BALANCE_TICKS = 2
        const val HEAL_TICKS = 4
        const val THROUGH = 33
        val SPOTS =
            listOf(
                listOf(
                    CoordGrid(3285, 5329, 0),
                    CoordGrid(3277, 5334, 0),
                    CoordGrid(3276, 5324, 0),
                ),
                listOf(
                    CoordGrid(3317, 5330, 0),
                    CoordGrid(3309, 5334, 0),
                    CoordGrid(3309, 5324, 0),
                ),
                listOf(CoordGrid(3347, 5325, 0), CoordGrid(3341, 5334, 0), CoordGrid(3337, 5325, 0)),
            )

        /** TSPS's captured exit crystal tiles. */
        val CRYSTAL =
            listOf(CoordGrid(3267, 5327, 0), CoordGrid(3311, 5339, 0), CoordGrid(3350, 5328, 0))
    }
}

// Vasa Nistirio
// -------------------------------------------------------------------------------------------------

/**
 * Vasa Nistirio (Wiki, TSPS's captures). He wakes on a 4-tick pulse once a raider is within 7 tiles
 * of him, raises the fire at the way in and opens with his special:
 * - 3 ticks in, the party is teleported, half (always one) beside him, stunned and their prayers
 *   blocked for 13 ticks, the rest out by the walls; 12 ticks in, the blast deals the total of
 *   those beside him's hitpoints less 5 each, shared by everyone within 4 tiles (those thrown to
 *   the walls take nothing with Protect from Magic). He can't be hurt while preparing it.
 * - Then he lights a crystal and walks to it, throwing a boulder at each raider every 3 ticks (a
 *   3x3, 18 at the base scale, a third through Protect from Missiles) and stomping anyone under him
 *   (up to 8 a tick, unless they pray melee).
 * - At the crystal he siphons, taking no damage: 1% and Defence 10% + 1 every 2 ticks. A 66-67 tick
 *   timer runs only while he siphons; when it runs out he takes back all he siphoned in one heal,
 *   goes back to the centre and casts his special again. A crystal felled first loses the healing.
 * - The crystals are immune to Ranged, take a third from Magic and only the one he siphons can be
 *   hurt. Drops 5 endarkened juice.
 */
class CoxVasa(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private enum class State {
        Asleep,
        Special,
        Aiming,
        Walking,
        Siphoning,
        Returning,
    }

    private lateinit var vasa: Npc
    private var home = CoordGrid(0, 0, 0)
    private var state = State.Asleep
    private var crystal: Npc? = null
    private var current = -1
    private var timer = 0
    private var siphoned = 0
    private var siphonTicks = 0
    private var boulderTicks = 0
    private var waited = 0
    private var homeWait = 0
    private var specialNext = false
    private var near = emptyList<Player>()
    private var far = emptyList<Player>()
    private var blast = 0
    private var fire: LocInfo? = null

    override fun build() {
        vasa = spawn(cox_npcs.vasa_dormant, pick3(CENTRE), CoxScaling.Bases.vasa)
        home = vasa.coords
        blockExit(pick3(EXITS), cox_locs.crystal_purple_small)
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    private fun centre(): CoordGrid = vasa.coords.translate(2, 2)

    override fun onTick() {
        if (!vasa.isSlotAssigned || vasa.hitpoints <= 0) return
        if (state == State.Asleep) {
            if (now % PULSE == 0 && fightPlayers().any { chebyshev(it.coords, centre()) <= 7 }) {
                wake()
            }
            return
        }
        for (player in fightPlayers()) {
            if (gap(vasa, player.coords) == 0 && !prays(player, NpcAttackStyle.Melee)) {
                hurt(player, roll(1, STOMP_MAX))
            }
        }
        when (state) {
            State.Aiming -> {
                boulders()
                if (now % PULSE == 0) chooseCrystal()
            }
            State.Walking -> walking()
            State.Siphoning -> siphon()
            State.Returning -> returning()
            else -> Unit
        }
    }

    private fun wake() {
        state = State.Special
        vasa.anim(cox_seqs.vasa_spawn)
        areaSound(CoxSynths.vasa_wake, centre(), range = 15)
        areaSound(CoxSynths.vasa_wake_2, centre(), delay = 15, range = 15)
        later(WAKE_FIRE) { fire = placeLoc(pick3(FIRE), cox_locs.vasa_fire) }
        later(WAKE_SPECIAL) {
            transform(vasa, cox_npcs.vasa_walking)
            special()
        }
    }

    private fun special() {
        if (!vasa.isSlotAssigned) return
        state = State.Special
        vasa.anim(cox_seqs.vasa_stun_spawn)
        later(SPECIAL_TELEPORT) { teleport() }
        later(SPECIAL_EXPLODE) {
            if (vasa.isSlotAssigned) {
                vasa.anim(cox_seqs.vasa_attack)
                areaSound(CoxSynths.vasa_explode, centre(), range = 15)
            }
        }
        later(SPECIAL_BLAST) { explode() }
        later(SPECIAL_AIM) {
            if (!vasa.isSlotAssigned) return@later
            state = State.Aiming
            boulderTicks = 0
        }
    }

    private fun teleport() {
        val raiders = shuffled(fightPlayers().filter { it.stat(stats.hitpoints) > 0 })
        blast = 0
        if (raiders.isEmpty()) {
            near = emptyList()
            far = emptyList()
            return
        }
        val n = ArrayList<Player>()
        val f = ArrayList<Player>()
        n += raiders.first()
        for (player in raiders.drop(1)) (if (f.size < n.size) f else n) += player
        near = n
        far = f
        val middle = centre()
        for (player in far) teleport(player, tileAround(middle, FAR_MIN, FAR_MAX))
        for (player in near) {
            teleport(player, tileAround(middle, NEAR, NEAR))
            graphicAt(cox_spots.stunned, player.coords, height = 124)
            playerSound(player, CoxSynths.stun)
            playerSound(player, CoxSynths.vasa_prayers)
            player.delay = now + STUN_TICKS
            blockPrayers(player, PRAYER_BLOCK, "Vasa Nistirio has blocked your use of prayers.")
            player.mes("Vasa Nistirio has blocked your use of prayers.")
            blast += max(0, minOf(99, player.stat(stats.hitpoints)) - 5)
        }
    }

    private fun explode() {
        if (!vasa.isSlotAssigned) return
        val middle = centre()
        areaSound(CoxSynths.vasa_blast, middle, delay = 5, range = 15)
        val close = fightPlayers().filter { chebyshev(it.coords, middle) <= 4 }
        if (close.isEmpty() || blast <= 0) return
        val damage = minOf(99, blast / close.size)
        for (player in close) {
            if (player in far && prays(player, NpcAttackStyle.Magic)) continue
            hurt(player, damage)
        }
    }

    private fun tileAround(middle: CoordGrid, min: Int, max: Int): CoordGrid {
        repeat(50) {
            val at = middle.translate(roll(-max, max), roll(-max, max))
            if (chebyshev(at, middle) >= min && walkable(at) && inRoom(at)) return at
        }
        return open(middle)
    }

    private fun chooseCrystal() {
        val choices = (0 until 4).filter { it != current }
        current = pick(choices)
        val at = pick3(CRYSTALS)[current]
        crystal?.let { despawn(it) }
        crystal = spawn(cox_npcs.vasa_crystal, at, CoxScaling.Bases.glowing_crystal, crystal = true)
        if (timer <= 0) timer = roll(66, 67)
        state = State.Walking
        siphoned = 0
    }

    private fun walking() {
        val target = crystal
        if (target == null || !target.isSlotAssigned || target.hitpoints <= 0) {
            goHome(special = false)
            return
        }
        boulders()
        if (gap(vasa, target.coords) > CRYSTAL_REACH) {
            stomp()
            stepToward(vasa, target.coords)
            return
        }
        vasa.resetMovement()
        state = State.Siphoning
        siphonTicks = 0
        vasa.anim(cox_seqs.vasa_heal_spawn)
        transform(vasa, cox_npcs.vasa_healing)
    }

    private fun siphon() {
        val target = crystal
        if (target == null || !target.isSlotAssigned || target.hitpoints <= 0) {
            // A crystal felled first loses what he siphoned.
            siphoned = 0
            vasa.anim(cox_seqs.vasa_healed)
            transform(vasa, cox_npcs.vasa_walking)
            goHome(special = false)
            return
        }
        if (++siphonTicks % 2 == 1) {
            areaSound(CoxSynths.siphon, centre(), range = 12)
            siphoned += max(1, vasa.baseHitpointsLvl / 100)
            vasa.defenceLvl =
                minOf(vasa.baseDefenceLvl, vasa.defenceLvl + vasa.baseDefenceLvl / 10 + 1)
        }
        if (--timer <= 0) {
            vasa.anim(cox_seqs.vasa_healed)
            transform(vasa, cox_npcs.vasa_walking)
            heal(vasa, siphoned)
            siphoned = 0
            val gone = target
            crystal = null
            later(2) { despawn(gone) }
            goHome(special = true)
        }
    }

    private fun goHome(special: Boolean) {
        state = State.Returning
        specialNext = special
        waited = 0
        homeWait = 0
    }

    private fun returning() {
        if (vasa.coords != home) {
            boulders()
            if (++waited < RETURN_LIMIT) {
                stomp()
                stepToward(vasa, home.translate(2, 2), keepOff = false)
                return
            }
            PathingEntityCommon.telejump(vasa, env.collision, home)
            waited = 0
        }
        if (specialNext) {
            specialNext = false
            special()
            return
        }
        if (++homeWait >= 3) {
            homeWait = 0
            chooseCrystal()
        }
    }

    /** His footsteps: twice a tick, the second a few cycles late. */
    private fun stomp() {
        areaSound(CoxSynths.vasa_step, vasa.coords, range = 12)
        areaSound(CoxSynths.vasa_step, vasa.coords, delay = roll(5, 9), range = 12)
    }

    private fun boulders() {
        if (boulderTicks++ % BOULDER_TICKS != 0) return
        val middle = centre()
        areaSound(CoxSynths.vasa_boulder, middle, range = 15, loops = fightPlayers().size)
        val max = scaledMaxHit(CoxScaling.Bases.vasa, BOULDER_BASE)
        for (player in fightPlayers()) {
            if (gap(vasa, player.coords) == 0 || chebyshev(player.coords, middle) > BOULDER_RANGE) {
                continue
            }
            val at = player.coords
            val land =
                projectileBy(
                    middle,
                    at,
                    cox_spots.vasa_range_travel,
                    0,
                    60,
                    0,
                    type = ToaProjAnims.lob,
                )
            later(land) {
                if (!vasa.isSlotAssigned) return@later
                graphicAt(cox_spots.vasa_range_impact, at)
                areaSound(CoxSynths.rock_hit, at, range = 8)
                for (p in fightPlayers()) if (chebyshev(p.coords, at) <= 1) {
                    val damage = roll(0, max)
                    hurt(p, if (prays(p, NpcAttackStyle.Ranged)) damage / 3 else damage)
                }
            }
        }
    }

    override fun monsterDied(npc: Npc) {
        if (npc === crystal) crystal = null
    }

    /** Wiki (Mod Ash): 1 per 10 ticks on him, 1 per 9 on the crystals. */
    override fun restoreTicks(npc: Npc): Int =
        when {
            npc === vasa -> 10
            npc === crystal -> 9
            else -> 0
        }

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc === vasa) {
            if (state == State.Asleep || state == State.Special) {
                hit.damage = 0
                source?.mes(
                    "Vasa Nistirio is preparing a powerful spell and can ignore your puny attack."
                )
            } else if (state == State.Siphoning) {
                hit.damage = 0
            }
            return
        }
        if (npc === crystal) {
            when {
                state != State.Siphoning -> {
                    hit.damage = 0
                    source?.mes("The crystal is currently invulnerable to damage.")
                }
                hit.type == HitType.Ranged -> hit.damage = 0
                hit.type == HitType.Magic -> hit.damage /= 3
            }
        }
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc !== vasa || completed) return
        vasa.anim(cox_seqs.vasa_death)
        clearPrayerBlocks()
        for (p in roomPlayers()) drop(cox_objs.endarkened_juice, p.coords, 5)
        crystal?.let { despawn(it) }
        later(3) { despawn(vasa) }
        fire?.let { removeLoc(it) }
        complete()
    }

    companion object {
        const val PULSE = 4
        const val WAKE_FIRE = 4
        const val WAKE_SPECIAL = 5
        const val SPECIAL_TELEPORT = 3
        const val SPECIAL_EXPLODE = 8
        const val SPECIAL_BLAST = 12
        const val SPECIAL_AIM = 13
        const val PRAYER_BLOCK = 13
        const val STUN_TICKS = 6
        const val NEAR = 3
        const val FAR_MIN = 10
        const val FAR_MAX = 14
        const val BOULDER_TICKS = 3
        const val BOULDER_BASE = 18
        const val BOULDER_RANGE = 10
        const val STOMP_MAX = 8
        const val CRYSTAL_REACH = 6
        const val RETURN_LIMIT = 20
        val CRYSTALS =
            listOf(
                listOf(
                    CoordGrid(3270, 5285, 0),
                    CoordGrid(3270, 5303, 0),
                    CoordGrid(3287, 5303, 0),
                    CoordGrid(3287, 5285, 0),
                ),
                listOf(
                    CoordGrid(3301, 5285, 0),
                    CoordGrid(3301, 5302, 0),
                    CoordGrid(3319, 5302, 0),
                    CoordGrid(3319, 5285, 0),
                ),
                listOf(
                    CoordGrid(3333, 5285, 0),
                    CoordGrid(3333, 5303, 0),
                    CoordGrid(3350, 5303, 0),
                    CoordGrid(3350, 5285, 0),
                ),
            )
        val EXITS =
            listOf(
                listOf(CoordGrid(3268, 5295, 0), CoordGrid(3268, 5296, 0)),
                listOf(CoordGrid(3311, 5307, 0), CoordGrid(3312, 5307, 0)),
                listOf(CoordGrid(3355, 5296, 0), CoordGrid(3355, 5295, 0)),
            )
        val FIRE =
            listOf(CoordGrid(3279, 5281, 0), CoordGrid(3311, 5281, 0), CoordGrid(3343, 5281, 0))
        val CENTRE =
            listOf(CoordGrid(3278, 5293, 0), CoordGrid(3309, 5294, 0), CoordGrid(3341, 5294, 0))
    }
}

// Vespula
// -------------------------------------------------------------------------------------------------

/**
 * Vespula (Wiki, TSPS's captures). She flies over the room (only magic, ranged and halberds reach
 * her) stinging the lux grubs: a stung grub (125 hitpoints) drops to 71 and loses one a tick, a
 * medivaemia blossom gives it back 30, and at 0 a vespine soldier hatches (the grub is healthy
 * again 37 ticks later). Soldiers heal her and the portal 17 every 5 ticks, land at 20% health and
 * burst 33 ticks later (15-30 within 3 tiles). She isn't aggressive: hit, she answers with ranged
 * (14 at the base scale, poisoning 1 in 4). Hitting the portal enrages her: she closes the tendrils
 * and stings anyone in reach for 5-20 every 3 ticks, stomping anyone under her (2-8). From 20%
 * health she may land each time she's hit, and does at 1 hitpoint, for 33 ticks. While under attack
 * the portal drains 3 Prayer (3 hitpoints with none) from everyone within 8 tiles of it every 2
 * ticks. When it falls everything dies with it ("As the link to the Abyss disintegrates, the
 * abyssal creatures perish.") and it leaves its potions.
 */
class CoxVespula(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private class Grub(var hp: Int, var stung: Boolean = false, var regrowAt: Int = -1)

    private lateinit var vespula: Npc
    private lateinit var portal: Npc
    private val grubs = LinkedHashMap<Npc, Grub>()
    private var nextSting = 0
    private var landedUntil = -1
    private var portalHitAt = Int.MIN_VALUE / 2
    private var provokedAt = Int.MIN_VALUE / 2
    private var tendrilsShut = false
    private val tendrils = ArrayList<LocInfo>()
    private val soldiers = LinkedHashMap<Npc, Int>()
    private val landedSoldiers = HashMap<Npc, Int>()

    private val enraged: Boolean
        get() = now - portalHitAt < ENRAGED_TICKS

    override fun build() {
        portal = spawn(cox_npcs.vespula_portal, pick3(PORTAL), CoxScaling.Bases.abyssal_portal)
        vespula = spawn(cox_npcs.vespula_flying, pick3(VESPULA), CoxScaling.Bases.vespula)
        for (t in pick3(GRUBS)) grubs[spawn(cox_npcs.grub_healthy, t, hitpoints = GRUB_HP)] =
            Grub(GRUB_HP)
        blockExit(pick3(BOILS), cox_locs.vespula_boil)
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    override fun onStart() {
        nextSting = now + 4
    }

    override fun onTick() {
        driveMonsters()
        tickGrubs()
        tickSoldiers()
        if (enraged && now % PORTAL_TICKS == 0) drainPrayer()
        if (landedUntil in 1..now) {
            landedUntil = -1
            heal(vespula, vespula.baseHitpointsLvl / 10)
            transform(vespula, if (enraged) cox_npcs.vespula_enraged else cox_npcs.vespula_flying)
        }
        if (enraged && landedUntil < 0) {
            for (p in fightPlayers()) if (gap(vespula, p.coords) == 0) hurt(p, roll(2, 8))
        }
        if (now < nextSting || !vespula.isSlotAssigned || landedUntil > 0) return
        if (enraged) {
            nextSting = now + ENRAGED_STING
            val target = fightPlayers().filter { gap(vespula, it.coords) <= 1 }.randomOrNull()
            if (target != null) {
                vespula.facePlayer(target)
                vespula.anim(cox_seqs.vespula_sting)
                val at = target.coords
                areaSound(CoxSynths.vespula_enraged, at, range = 5)
                later(1) { for (p in fightPlayers()) if (p.coords == at) hurt(p, roll(5, 20)) }
            }
            return
        }
        nextSting = now + STING_TICKS
        if (now - provokedAt < ENRAGED_TICKS) {
            val target = fightPlayers().randomOrNull()
            if (target != null) {
                vespula.facePlayer(target)
                strike(
                    vespula,
                    target,
                    NpcAttack(
                        NpcAttackStyle.Ranged,
                        anim = cox_seqs.vespula_sting,
                        sound = BossSynths.cox_sting,
                        projectile = cox_spots.vespula_poison,
                        projanim = ToaProjAnims.orb,
                        maxHit = scaledMaxHit(CoxScaling.Bases.vespula, 14),
                    ),
                    playAnim = true,
                ) { victim, hit ->
                    if (hit.damage > 0 && chance(4)) env.poison.poison(victim, 20)
                }
                return
            }
        }
        val healthy =
            grubs.entries.filter { it.key.isSlotAssigned && !it.value.stung && it.value.hp > 0 }
        val grub = healthy.randomOrNull() ?: return
        vespula.faceNpc(grub.key)
        vespula.anim(cox_seqs.vespula_sting)
        areaSound(CoxSynths.vespula_sting, grub.key.coords, delay = 15, range = 8)
        grub.value.stung = true
        grub.value.hp = minOf(grub.value.hp, STUNG_HP)
        transform(grub.key, cox_npcs.grub_sickly)
    }

    private fun <T> List<T>.randomOrNull(): T? = if (isEmpty()) null else pick(this)

    private fun tickGrubs() {
        for ((npc, grub) in grubs) {
            if (!npc.isSlotAssigned) continue
            if (grub.regrowAt in 1..now) {
                grub.regrowAt = -1
                grub.hp = GRUB_HP
                grub.stung = false
                transform(npc, cox_npcs.grub_healthy)
                continue
            }
            if (!grub.stung || grub.hp <= 0) continue
            grub.hp--
            transform(
                npc,
                when {
                    grub.hp <= 0 -> cox_npcs.grub_dead
                    grub.hp * 3 < GRUB_HP -> cox_npcs.grub_infected
                    else -> cox_npcs.grub_sickly
                },
            )
            if (grub.hp <= 0) {
                hatch(npc)
                grub.regrowAt = now + REGROW_TICKS
            }
        }
    }

    private fun hatch(grub: Npc) {
        graphicAt(cox_spots.vespine_hatch, grub.coords)
        val soldier =
            spawnAt(cox_npcs.soldier_flying, grub.coords, CoxScaling.Bases.vespine_soldier)
        soldier.anim(cox_seqs.vespine_hatch)
        soldiers[soldier] = now + SOLDIER_HEAL_EVERY
        val max = if (raid.scaling.challenge) SOLDIER_MAX_CM else SOLDIER_MAX
        monster(
            soldier,
            NpcAttack(NpcAttackStyle.Melee, anim = cox_seqs.vespula_sting, maxHit = max),
            range = 1,
            speed = 4,
        )
    }

    private fun tickSoldiers() {
        for ((soldier, healAt) in soldiers.toList()) {
            if (!soldier.isSlotAssigned || soldier.hitpoints <= 0) {
                soldiers.remove(soldier)
                landedSoldiers.remove(soldier)
                continue
            }
            if (now >= healAt) {
                soldiers[soldier] = now + SOLDIER_HEAL_EVERY
                soldier.spotanim(cox_spots.vespine_heal, height = 200)
                areaSound(CoxSynths.vespula_heal, soldier.coords, range = 6)
                heal(portal, SOLDIER_HEAL)
                heal(vespula, SOLDIER_HEAL)
            }
            val explodeAt = landedSoldiers[soldier]
            if (explodeAt == null && soldier.hitpoints * 5 <= soldier.baseHitpointsLvl) {
                landedSoldiers[soldier] = now + SOLDIER_FUSE
                transform(soldier, cox_npcs.soldier_walking)
            } else if (explodeAt != null && now >= explodeAt) {
                val at = soldier.coords
                areaSound(CoxSynths.vespula_soldier_death, at, range = 10)
                for (p in fightPlayers()) if (chebyshev(p.coords, at) <= 3) hurt(p, roll(15, 30))
                soldiers.remove(soldier)
                landedSoldiers.remove(soldier)
                despawn(soldier)
            }
        }
    }

    private fun drainPrayer() {
        for (player in fightPlayers()) {
            if (gap(portal, player.coords) > PORTAL_REACH) continue
            val prayer = player.stat(stats.prayer)
            playerSound(player, CoxSynths.siphon)
            if (prayer > 0) {
                player.statSub(stats.prayer, minOf(prayer, PORTAL_DRAIN), 0)
            } else {
                hurt(player, PORTAL_DRAIN)
            }
        }
    }

    fun feed(player: Player, grubNpc: Npc) {
        val grub = grubs[grubNpc] ?: return
        if (grub.hp <= 0) {
            player.mes("This grub is beyond help.")
            return
        }
        grub.hp = minOf(GRUB_HP, grub.hp + BLOSSOM_HEAL)
        if (grub.hp >= GRUB_HP) {
            grub.stung = false
            transform(grubNpc, cox_npcs.grub_healthy)
        }
        player.mes("You feed the grub the blossom.")
    }

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc in grubs) {
            hit.damage = 0
            return
        }
        if (npc === portal) {
            portalAttacked()
            return
        }
        val flying =
            (npc === vespula && landedUntil < 0) || (npc in soldiers && npc !in landedSoldiers)
        if (flying && hit.type == HitType.Melee) {
            if (source == null || !CoxCombat.wieldsHalberd(source)) hit.damage = 0
        }
        if (npc === vespula) {
            provokedAt = now
            // From 20% health she may land each time she's hit (wiki).
            if (landedUntil < 0 && vespula.hitpoints * 5 <= vespula.baseHitpointsLvl && chance(4)) {
                land()
            }
        }
    }

    /** The portal was hit: Vespula is enraged and the tendrils close (TSPS's captures). */
    fun portalAttacked() {
        portalHitAt = now
        if (!tendrilsShut) {
            tendrilsShut = true
            for (t in pick3(TENDRILS)) tendrils += placeLoc(t, cox_locs.vespula_tendrils)
        }
        if (landedUntil < 0) transform(vespula, cox_npcs.vespula_enraged)
    }

    private fun land() {
        landedUntil = now + LANDED_TICKS
        transform(vespula, cox_npcs.vespula_walking)
    }

    override fun hitpointsGone(npc: Npc) {
        when {
            npc === portal && !completed -> {
                for (p in roomPlayers()) p.mes(
                    "As the link to the Abyss disintegrates, the abyssal creatures perish."
                )
                val at = tile(pick3(POTION_TILE))
                for (soldier in soldiers.keys) {
                    areaSound(CoxSynths.vespula_soldier_death, soldier.coords, range = 10)
                }
                areaSound(CoxSynths.vespula_boil, at, range = 10)
                for (obj in POTIONS) drop(obj, at)
                for (other in npcs.toList()) despawn(other)
                tendrils.forEach(::removeLoc)
                complete()
            }
            npc === vespula -> {
                // She can't die before the portal: at 1 hitpoint she lands (wiki).
                vespula.hitpoints = 1
                if (landedUntil < 0) land()
            }
        }
    }

    override fun onIdle() {}

    companion object {
        const val GRUB_HP = 125
        const val STUNG_HP = 71
        const val BLOSSOM_HEAL = 30
        const val PORTAL_TICKS = 2
        const val PORTAL_REACH = 8
        const val PORTAL_DRAIN = 3
        const val LANDED_TICKS = 33
        const val REGROW_TICKS = 37
        const val ENRAGED_TICKS = 20
        const val ENRAGED_STING = 3
        const val STING_TICKS = 5
        const val SOLDIER_HEAL = 17
        const val SOLDIER_HEAL_EVERY = 5
        const val SOLDIER_FUSE = 33
        const val SOLDIER_MAX = 14
        const val SOLDIER_MAX_CM = 20
        val POTIONS =
            listOf(
                cox_objs.xerics_aid_strong,
                cox_objs.xerics_aid_strong,
                cox_objs.revitalisation_strong,
                cox_objs.prayer_enhance_strong,
                cox_objs.overload_strong,
            )

        /** The grubs' south-west tiles (TSPS gives their middles; they are 3 tiles across). */
        val GRUBS =
            listOf(
                listOf(
                    CoordGrid(3286, 5288, 0),
                    CoordGrid(3284, 5293, 0),
                    CoordGrid(3276, 5285, 0),
                    CoordGrid(3277, 5293, 0),
                ),
                listOf(
                    CoordGrid(3311, 5288, 0),
                    CoordGrid(3303, 5290, 0),
                    CoordGrid(3311, 5296, 0),
                    CoordGrid(3303, 5296, 0),
                ),
                listOf(
                    CoordGrid(3343, 5293, 0),
                    CoordGrid(3336, 5285, 0),
                    CoordGrid(3336, 5293, 0),
                    CoordGrid(3333, 5289, 0),
                ),
            )
        val BOILS =
            listOf(
                listOf(CoordGrid(3267, 5295, 0), CoordGrid(3267, 5296, 0)),
                listOf(CoordGrid(3311, 5308, 0), CoordGrid(3312, 5308, 0)),
                listOf(CoordGrid(3356, 5296, 0), CoordGrid(3356, 5295, 0)),
            )

        /** A tile further in than first thought (TSPS's fit of three recordings). */
        val TENDRILS =
            listOf(
                listOf(CoordGrid(3279, 5281, 0), CoordGrid(3280, 5281, 0)),
                listOf(CoordGrid(3311, 5281, 0), CoordGrid(3312, 5281, 0)),
                listOf(CoordGrid(3343, 5281, 0), CoordGrid(3344, 5281, 0)),
            )
        val PORTAL =
            listOf(CoordGrid(3281, 5300, 0), CoordGrid(3318, 5291, 0), CoordGrid(3339, 5300, 0))
        val VESPULA =
            listOf(CoordGrid(3279, 5288, 0), CoordGrid(3306, 5290, 0), CoordGrid(3339, 5288, 0))
        val POTION_TILE =
            listOf(CoordGrid(3281, 5293, 0), CoordGrid(3311, 5293, 0), CoordGrid(3341, 5293, 0))
    }
}

// Guardians
// -------------------------------------------------------------------------------------------------

/**
 * The Guardians (Wiki, TSPS's captures): two stand in the gap; only pickaxes hurt them, the damage
 * times (50 + Mining + the pickaxe's level, no higher than a dragon pickaxe's) / 150; hitpoints 151
 * x (1 + team / 2) + the average Mining x team (+50% in Challenge Mode). They swing every 4 ticks
 * (20 at the base scale) and stomp, 1 in 4 up close and always from further off: a rock falls on
 * the 3x3 round the tile in front of the guardian towards its target. Stepping on the gap's far row
 * gets you swept a tile back, hit by each (0-15) for 38 points from each. Both down: they crumble,
 * each dropping 3-5 of each herb seed, and the gap opens.
 */
class CoxGuardians(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private val guardians = ArrayList<Npc>()
    private val blockers = ArrayList<LocInfo>()

    override fun build() {
        val tiles = pick3(GUARDIANS)
        guardians += spawn(cox_npcs.guardian_left, tiles[0], CoxScaling.Bases.guardian)
        guardians += spawn(cox_npcs.guardian_right, tiles[1], CoxScaling.Bases.guardian)
        for (t in pick3(BLOCKED)) blockers += placeLoc(t, cox_locs.invisible_blocker)
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    /** Wiki: 151 x (1 + team / 2) + average Mining x team; +50% in Challenge Mode. */
    private fun hitpoints(): Int {
        val team = scaling.size.coerceAtLeast(1)
        val hp = 151 * (1 + team / 2) + scaling.averageMining * team
        return if (scaling.challenge) hp * 3 / 2 else hp
    }

    override fun onStart() {
        val hp = hitpoints()
        for (g in guardians) {
            CoxScaling.apply(g, CoxScaling.scale(CoxScaling.Bases.guardian, scaling))
            spawnedHitpoints += hp - g.baseHitpointsLvl
            g.baseHitpointsLvl = hp
            g.hitpoints = hp
            monster(
                    g,
                    NpcAttack(
                        NpcAttackStyle.Melee,
                        anim = cox_seqs.guardian_attack,
                        sound = BossSynths.cox_guardian_melee,
                        maxHit = scaledMaxHit(CoxScaling.Bases.guardian, 20),
                    ),
                    range = 6,
                    speed = 4,
                )
                .stationary = true
        }
    }

    override fun swing(monster: CoxMonster, target: Player) {
        val npc = monster.npc
        if (gap(npc, target.coords) > 1 || chance(4)) {
            npc.anim(cox_seqs.guardian_stomp)
            // The tile in front of the guardian towards its target, or the target's own beside it.
            val centreX = npc.coords.x + npc.size / 2
            val centreZ = npc.coords.z + npc.size / 2
            val at =
                if (gap(npc, target.coords) <= 1) target.coords
                else
                    CoordGrid(
                        centreX + Integer.signum(target.coords.x - centreX) * (npc.size / 2 + 1),
                        centreZ + Integer.signum(target.coords.z - centreZ) * (npc.size / 2 + 1),
                        npc.coords.level,
                    )
            val land =
                projectileBy(
                    at,
                    at,
                    cox_spots.rockfall,
                    delay = 15,
                    base = 15,
                    perTile = 0,
                    heights = 900 to 25,
                    type = ToaProjAnims.lob,
                )
            areaSound(CoxSynths.guardian_stomp, npc.coords, range = 6)
            later(land) {
                graphicAt(cox_spots.rock_splash, at)
                areaSound(CoxSynths.vanguard_ranged_hit, at, range = 6)
                val max = scaledMaxHit(CoxScaling.Bases.guardian, 20)
                for (p in fightPlayers()) if (chebyshev(p.coords, at) <= 1) hurt(p, roll(0, max))
            }
            return
        }
        super.swing(monster, target)
    }

    override fun onTick() {
        driveMonsters()
        if (guardians.isEmpty()) return
        // The far row of the gap: whoever steps on it is swept back a tile (TSPS's captures).
        val far = pick3(GUARDIANS).drop(2).map { tile(it) }
        val past = pick3(BLOCKED).map { tile(it) }
        for (player in fightPlayers()) {
            val index = far.indexOf(player.coords)
            if (index < 0) continue
            val row = far[index]
            val beyond = past[index]
            val back = CoordGrid(2 * row.x - beyond.x, 2 * row.z - beyond.z, row.level)
            for (g in guardians) g.anim(cox_seqs.guardian_sweep)
            areaSound(CoxSynths.guardian_sweep, row, range = 4)
            player.anim(cox_seqs.knocked_back)
            knockback(player, back, cycles = 10)
            for (g in guardians) {
                hurt(player, roll(0, KNOCK_BACK_MAX))
                env.raids.addPoints(raid, player, KNOCK_BACK_POINTS)
            }
        }
    }

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        if (npc !in guardians) return
        if (source == null || !CoxCombat.wieldsPickaxe(source)) {
            hit.damage = 0
            return
        }
        // Wiki: x (50 + Mining + pickaxe level, capped at a dragon pickaxe's 61) / 150.
        val mining = source.stat(stats.mining).coerceIn(1, 99)
        val pickaxe = CoxCombat.pickaxeLevel(source).coerceIn(1, DRAGON_PICKAXE)
        hit.damage = hit.damage * (50 + mining + pickaxe) / 150
    }

    override fun hitpointsGone(npc: Npc) {
        if (npc !in guardians) return
        guardians -= npc
        npc.anim(cox_seqs.guardian_crumble)
        areaSound(CoxSynths.guardian_crumble, npc.coords, range = 6)
        monsters.remove(npc)
        later(2) {
            transform(
                npc,
                if (npc.type.id == env.npcTypes[cox_npcs.guardian_left].id)
                    cox_npcs.guardian_left_dead
                else cox_npcs.guardian_right_dead,
            )
            val at = open(npc.coords)
            for (seed in listOf(cox_objs.buchu_seed, cox_objs.noxifer_seed, cox_objs.golpar_seed)) {
                drop(seed, at, roll(3, 5))
            }
            for (p in roomPlayers()) p.mes(
                "The Stone Guardian has crumbled and dropped seeds for all."
            )
        }
        if (guardians.isEmpty()) {
            later(5) {
                blockers.forEach(::removeLoc)
                complete()
            }
        }
    }

    companion object {
        const val KNOCK_BACK_MAX = 15
        const val KNOCK_BACK_POINTS = 38
        const val DRAGON_PICKAXE = 61

        /** The two guardians, then the gap's far row (TSPS's tiles). */
        val GUARDIANS =
            listOf(
                listOf(
                    CoordGrid(3276, 5265, 0),
                    CoordGrid(3276, 5269, 0),
                    CoordGrid(3276, 5267, 0),
                    CoordGrid(3276, 5268, 0),
                ),
                listOf(
                    CoordGrid(3312, 5271, 0),
                    CoordGrid(3308, 5271, 0),
                    CoordGrid(3310, 5271, 0),
                    CoordGrid(3311, 5271, 0),
                ),
                listOf(
                    CoordGrid(3344, 5268, 0),
                    CoordGrid(3344, 5272, 0),
                    CoordGrid(3344, 5271, 0),
                    CoordGrid(3344, 5270, 0),
                ),
            )

        /** Past the far row, in the same order. */
        val BLOCKED =
            listOf(
                listOf(CoordGrid(3275, 5267, 0), CoordGrid(3275, 5268, 0)),
                listOf(CoordGrid(3310, 5270, 0), CoordGrid(3311, 5270, 0)),
                listOf(CoordGrid(3343, 5271, 0), CoordGrid(3343, 5270, 0)),
            )
    }
}

// Lizardman shamans
// -------------------------------------------------------------------------------------------------

/**
 * Lizardman shamans (Wiki, TSPS's captures): 2 at scale 1-4, 3 at 5-9, 4 at 10-14 and 5 from 15.
 * They leave raiders alone until attacked or within 8 tiles. They spit (ranged 21 at the base
 * scale), swipe up close (31), throw a poison blob (31-39 on the 3x3 it lands on, poisoning 1 in 4
 * from 12), jump onto a raider (20-25 on the 3x3) and summon three spawn that chase for 6 ticks and
 * burst on a 5x5 for 5-10 by distance. All dead: the blockers by the way on burst.
 */
class CoxShamans(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private val shamans = ArrayList<Npc>()
    private val blockers = ArrayList<Npc>()
    private val tendrils = ArrayList<LocInfo>()

    private fun count(): Int =
        when {
            scaling.size >= 15 -> 5
            scaling.size >= 10 -> 4
            scaling.size >= 5 -> 3
            else -> 2
        }

    override fun build() {
        for (pair in pick3(BLOCKERS)) for (t in pair) blockers += spawn(cox_npcs.shaman_spawn, t)
    }

    override fun onEntered(player: Player) {
        if (raid.started && !started) start()
    }

    override fun onStart() {
        for (t in pick3(TENDRILS)) tendrils += placeLoc(t, cox_locs.shaman_tendrils)
        val tiles = pick3(SHAMANS)
        repeat(count()) { i ->
            val t = if (i < tiles.size) tiles[i] else tiles[i % tiles.size].translate(1, 1)
            val npc =
                spawn(
                    if (chance(2)) cox_npcs.shaman_a else cox_npcs.shaman_b,
                    t,
                    CoxScaling.Bases.shaman,
                )
            shamans += npc
            monster(
                npc,
                NpcAttack(
                    NpcAttackStyle.Ranged,
                    anim = cox_seqs.shaman_ranged,
                    sound = BossSynths.cox_spit,
                    projectile = cox_spots.spit,
                    projanim = ToaProjAnims.lob,
                    maxHit = scaledMaxHit(CoxScaling.Bases.shaman, 21),
                ),
                range = 8,
                speed = 4,
                aggressive = false,
            )
        }
    }

    override fun swing(monster: CoxMonster, target: Player) {
        val npc = monster.npc
        when (roll(1, 8)) {
            1 -> {
                npc.anim(cox_seqs.shaman_ranged)
                val at = target.coords
                val land =
                    projectileBy(
                        npc.coords,
                        at,
                        cox_spots.acid,
                        delay = 61,
                        base = 90,
                        perTile = 10,
                        type = ToaProjAnims.lob,
                    )
                later(land) {
                    graphicAt(cox_spots.acid_splash, at)
                    areaSound(CoxSynths.shaman_acid, at, range = 8)
                    for (p in fightPlayers()) if (chebyshev(p.coords, at) <= 1) {
                        hurtPoison(p, roll(BLOB_MIN, BLOB_MAX))
                        if (chance(4)) env.poison.poison(p, BLOB_POISON)
                    }
                }
            }
            2 -> {
                npc.anim(cox_seqs.shaman_jump)
                areaSound(CoxSynths.shaman_jump_up, npc.coords, range = 8)
                val at = target.coords
                later(JUMP_TICKS) {
                    if (!npc.isSlotAssigned) return@later
                    PathingEntityCommon.telejump(npc, env.collision, open(at))
                    npc.anim(cox_seqs.shaman_land)
                    areaSound(CoxSynths.shaman_jump_down, npc.coords, range = 8)
                    for (p in fightPlayers()) if (gap(npc, p.coords) <= 1) {
                        hurt(p, roll(20, 25))
                        // The jump shakes the camera of those it lands on (TSPS's captures).
                        later(1) { Camera.camShake(p, 0, 10, 5, 0) }
                        later(4) { Camera.camShake(p, 0, 0, 0, 0) }
                    }
                }
            }
            3 -> {
                repeat(SPAWNS) {
                    val at = open(target.coords.translate(roll(-2, 2), roll(-2, 2)))
                    val spawn = spawnAt(cox_npcs.shaman_spawn, at)
                    chase(spawn, target, SPAWN_TICKS)
                }
            }
            else ->
                if (gap(npc, target.coords) <= 1) {
                    strike(
                        npc,
                        target,
                        NpcAttack(
                            NpcAttackStyle.Melee,
                            anim = cox_seqs.shaman_melee,
                            maxHit = scaledMaxHit(CoxScaling.Bases.shaman, 31),
                        ),
                    )
                } else {
                    super.swing(monster, target)
                }
        }
    }

    /** A spawn chases [target] for [ticks] ticks, raises its hands and bursts on a 5x5. */
    private fun chase(spawn: Npc, target: Player, ticks: Int) {
        if (!spawn.isSlotAssigned) return
        if (ticks > 0) {
            if (target.isValidTarget() && inRoom(target.coords) && gap(spawn, target.coords) > 1) {
                spawn.facePlayer(target)
                stepToward(spawn, target.coords)
            }
            later(1) { chase(spawn, target, ticks - 1) }
            return
        }
        spawn.resetMovement()
        spawn.anim(cox_seqs.shaman_spawn_explode)
        areaSound(CoxSynths.shaman_hands, spawn.coords, range = 7)
        later(SPAWN_FUSE) {
            if (!spawn.isSlotAssigned) return@later
            graphicAt(cox_spots.spawn_explode, spawn.coords)
            areaSound(CoxSynths.rock_hit, spawn.coords, range = 5)
            for (p in fightPlayers()) {
                val distance = gap(spawn, p.coords)
                if (distance <= 2) hurt(p, max(SPAWN_MIN, SPAWN_MAX - distance * 5 / 2))
            }
            despawn(spawn)
        }
    }

    override fun onTick() {
        // They take on anyone within 8 tiles (TSPS's captures).
        for (npc in shamans) {
            val monster = monsters[npc] ?: continue
            if (
                !monster.provoked && fightPlayers().any { gap(npc, it.coords) <= AGGRESSION_RANGE }
            ) {
                monster.provoked = true
            }
        }
        driveMonsters()
    }

    override fun monsterDied(npc: Npc) {
        if (npc !in shamans) return
        shamans -= npc
        if (shamans.isEmpty()) {
            later(5) {
                blockers.forEach {
                    it.anim(cox_seqs.shaman_spawn_explode)
                    areaSound(CoxSynths.shaman_hands, it.coords, range = 7)
                }
            }
            later(8) {
                blockers.forEach {
                    graphicAt(cox_spots.spawn_explode, it.coords)
                    areaSound(CoxSynths.rock_hit, it.coords, range = 5)
                    despawn(it)
                }
                tendrils.forEach(::removeLoc)
                complete()
            }
        }
    }

    override fun pointsPerHitpoint(npc: Npc): Int = if (npc in blockers) 0 else POINTS_PER_HP

    companion object {
        const val JUMP_TICKS = 3
        const val SPAWN_TICKS = 6
        const val SPAWN_FUSE = 2
        const val SPAWNS = 3
        const val SPAWN_MIN = 5
        const val SPAWN_MAX = 10
        const val BLOB_MIN = 31
        const val BLOB_MAX = 39
        const val BLOB_POISON = 12
        const val AGGRESSION_RANGE = 8
        val SHAMANS =
            listOf(
                listOf(
                    CoordGrid(3273, 5270, 0),
                    CoordGrid(3281, 5269, 0),
                    CoordGrid(3278, 5262, 0),
                    CoordGrid(3273, 5255, 0),
                ),
                listOf(
                    CoordGrid(3306, 5260, 0),
                    CoordGrid(3306, 5267, 0),
                    CoordGrid(3315, 5267, 0),
                    CoordGrid(3316, 5259, 0),
                ),
                listOf(
                    CoordGrid(3340, 5258, 0),
                    CoordGrid(3346, 5259, 0),
                    CoordGrid(3341, 5268, 0),
                    CoordGrid(3347, 5270, 0),
                ),
            )
        val TENDRILS =
            listOf(
                listOf(CoordGrid(3279, 5249, 0), CoordGrid(3280, 5249, 0)),
                listOf(CoordGrid(3311, 5251, 0), CoordGrid(3310, 5251, 0)),
                listOf(CoordGrid(3342, 5251, 0), CoordGrid(3343, 5251, 0)),
            )
        val BLOCKERS =
            listOf(
                    listOf(
                        CoordGrid(3268, 5263, 0),
                        CoordGrid(3269, 5263, 0),
                        CoordGrid(3268, 5264, 0),
                        CoordGrid(3269, 5264, 0),
                    ),
                    listOf(
                        CoordGrid(3311, 5275, 0),
                        CoordGrid(3311, 5274, 0),
                        CoordGrid(3312, 5275, 0),
                        CoordGrid(3312, 5274, 0),
                    ),
                    listOf(
                        CoordGrid(3353, 5265, 0),
                        CoordGrid(3352, 5265, 0),
                        CoordGrid(3353, 5264, 0),
                        CoordGrid(3352, 5264, 0),
                    ),
                )
                .map { listOf(it) }
    }
}

// Skeletal mystics
// -------------------------------------------------------------------------------------------------

/**
 * Skeletal mystics (Wiki, TSPS's captures): 3 at scale 1-2, then one more every 3 up to 12 at 27+.
 * They leave raiders alone until attacked or within 6 tiles. At range (10) they cast fire (25 at
 * the base scale) or, 7 times in 20, a damaging Vulnerability; one that can reach a raider praying
 * against magic swings at them instead (25). All dead: the Mark of Power goes and the portals open
 * between the room's start, middle and end.
 */
class CoxMystics(env: CoxRoomEnv, raid: CoxRaid, room: CoxPlacement) :
    CoxRoomRuntime(env, raid, room) {
    private val mystics = ArrayList<Npc>()
    private var mark: LocInfo? = null

    override fun build() {
        mark = placeLoc(pick3(MARK), cox_locs.mystic_mark)
    }

    override fun onEntered(player: Player) {
        if (!raid.started || started) return
        val count = minOf(MAX_MYSTICS, 3 + raid.scaling.size / 3)
        val types = listOf(cox_npcs.mystic_a, cox_npcs.mystic_b, cox_npcs.mystic_c)
        val tiles = pick3(SPAWNS)
        repeat(count) { i ->
            val base = tiles[i % tiles.size]
            val t = if (i < tiles.size) base else base.translate(i / tiles.size, -(i / tiles.size))
            val npc = spawn(pick(types), t, CoxScaling.Bases.mystic)
            mystics += npc
            monster(npc, fire(), range = RANGE, speed = 4, aggressive = false)
        }
        start()
    }

    private fun fire() =
        NpcAttack(
            NpcAttackStyle.Magic,
            anim = cox_seqs.mystic_cast,
            sound = BossSynths.cox_mystic_fire,
            castSpot = cox_spots.mystic_red,
            projectile = cox_spots.fire_travel,
            projanim = ToaProjAnims.orb,
            impactSpot = cox_spots.fire_impact,
            maxHit = scaledMaxHit(CoxScaling.Bases.mystic, 25),
        )

    private fun vulnerability() =
        NpcAttack(
            NpcAttackStyle.Magic,
            anim = cox_seqs.mystic_cast,
            sound = BossSynths.cox_mystic_curse,
            castSpot = cox_spots.mystic_purple,
            projectile = cox_spots.curse_travel,
            projanim = ToaProjAnims.orb,
            impactSpot = cox_spots.curse_impact,
            maxHit = scaledMaxHit(CoxScaling.Bases.mystic, 25),
        )

    override fun swing(monster: CoxMonster, target: Player) {
        val npc = monster.npc
        if (gap(npc, target.coords) <= 1 && prays(target, NpcAttackStyle.Magic)) {
            strike(
                npc,
                target,
                NpcAttack(
                    NpcAttackStyle.Melee,
                    anim = cox_seqs.mystic_melee,
                    sound = CoxSynths.mystic_melee,
                    maxHit = scaledMaxHit(CoxScaling.Bases.mystic, 25),
                ),
            )
            return
        }
        // Protect from Magic about halves them (Strategies).
        val curse = roll(1, 20) <= 7
        strike(npc, target, if (curse) vulnerability() else fire(), through = 50)
        // The landing sound comes with the flight (about 80 cycles, tsps varies it by distance).
        playerSound(target, if (curse) CoxSynths.mystic_vuln_land else CoxSynths.spark_hit, 80)
    }

    override fun onTick() {
        for (npc in mystics) {
            val monster = monsters[npc] ?: continue
            if (
                !monster.provoked && fightPlayers().any { gap(npc, it.coords) <= AGGRESSION_RANGE }
            ) {
                monster.provoked = true
            }
        }
        driveMonsters()
    }

    override fun monsterDied(npc: Npc) {
        mystics -= npc
        if (mystics.isEmpty() && !completed) {
            mark?.let { removeLoc(it) }
            mark = null
            val portals = pick3(PORTALS)
            placeLoc(portals[0], cox_locs.mystic_portal_start)
            placeLoc(portals[1], cox_locs.mystic_portal_middle)
            placeLoc(portals[2], cox_locs.mystic_portal_end)
            complete()
        }
    }

    /** Where a portal sends a raider: 0 the start, 1 the middle, 2 the end. */
    fun portalTile(index: Int): CoordGrid = open(tile(pick3(PORTALS)[index]))

    companion object {
        const val MAX_MYSTICS = 12
        const val RANGE = 10
        const val AGGRESSION_RANGE = 6
        val SPAWNS =
            listOf(
                listOf(
                    CoordGrid(3278, 5261, 0),
                    CoordGrid(3286, 5265, 0),
                    CoordGrid(3284, 5271, 0),
                    CoordGrid(3277, 5273, 0),
                    CoordGrid(3273, 5265, 0),
                    CoordGrid(3278, 5270, 0),
                ),
                listOf(
                    CoordGrid(3315, 5262, 0),
                    CoordGrid(3318, 5259, 0),
                    CoordGrid(3309, 5258, 0),
                    CoordGrid(3301, 5256, 0),
                    CoordGrid(3306, 5264, 0),
                    CoordGrid(3312, 5259, 0),
                ),
                listOf(
                    CoordGrid(3342, 5262, 0),
                    CoordGrid(3342, 5266, 0),
                    CoordGrid(3340, 5268, 0),
                    CoordGrid(3338, 5274, 0),
                    CoordGrid(3337, 5268, 0),
                    CoordGrid(3338, 5260, 0),
                ),
            )

        /** TSPS's captured tiles: the Mark of Power, and the start, middle and end portals. */
        val MARK =
            listOf(CoordGrid(3270, 5264, 0), CoordGrid(3309, 5272, 0), CoordGrid(3348, 5268, 0))
        val PORTALS =
            listOf(
                listOf(
                    CoordGrid(3278, 5250, 0),
                    CoordGrid(3284, 5266, 0),
                    CoordGrid(3271, 5266, 0),
                ),
                listOf(
                    CoordGrid(3311, 5250, 0),
                    CoordGrid(3308, 5260, 0),
                    CoordGrid(3307, 5270, 0),
                ),
                listOf(CoordGrid(3341, 5255, 0), CoordGrid(3342, 5268, 0), CoordGrid(3348, 5271, 0)),
            )
    }
}
