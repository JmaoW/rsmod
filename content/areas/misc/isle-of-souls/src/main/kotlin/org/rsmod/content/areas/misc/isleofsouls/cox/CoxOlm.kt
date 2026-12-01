package org.rsmod.content.areas.misc.isleofsouls.cox

import jakarta.inject.Inject
import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.output.Camera
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpNpc1
import org.rsmod.content.areas.misc.isleofsouls.event.BossSynths
import org.rsmod.content.areas.misc.isleofsouls.event.CoxSynths
import org.rsmod.content.areas.misc.isleofsouls.toa.ToaProjAnims
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitBuilder
import org.rsmod.game.hit.HitType
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.npc.NpcType
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** The barrier, the Olm's room and the ancient chest's handlers. */
class CoxOlmScript
@Inject
constructor(private val rooms: CoxRoomRegistry, private val raids: CoxRaids) : PluginScript() {
    override fun ScriptContext.startup() {
        rooms.olmFactory = { env, raid -> CoxOlm(env, raid) }
        onOpLoc1(cox_locs.olm_barrier) { pass(ask = true) }
        onOpLoc2(cox_locs.olm_barrier) { pass(ask = false) }
        onOpNpc1(cox_npcs.olm_firewall) { douse(it.npc) }
        coxBosses(
            rooms,
            listOf(
                cox_npcs.olm_head,
                cox_npcs.olm_head_spawning,
                cox_npcs.olm_left,
                cox_npcs.olm_left_spawning,
                cox_npcs.olm_right,
                cox_npcs.olm_right_spawning,
            ),
        )
    }

    private suspend fun ProtectedAccess.pass(ask: Boolean) {
        val raid = raids.raidOf(player) ?: return
        val olm = rooms.olm(raid) as? CoxOlm ?: return
        if (raid.olmTile(CoxTiles.OLM_CENTRE).z <= coords.z) return
        if (ask) {
            var go = false
            startDialogue {
                go =
                    choice2(
                        "Yes.",
                        true,
                        "No.",
                        false,
                        title = "Pass the barrier? You won't be able to come back.",
                    )
            }
            if (!go) return
        }
        olm.pass(player)
    }

    /**
     * Douse is the fire's own option (TSPS, all 8 captured douses): a water or ice spell (by the
     * autocast), Humidify's water, or a water-filled gourd puts that flame out.
     */
    private fun ProtectedAccess.douse(npc: Npc) {
        val raid = raids.raidOf(player) ?: return
        val olm = rooms.olm(raid) as? CoxOlm ?: return
        val usesGourd = !CoxCombat.isWaterOrIceSpell(player) && inv.contains(cox_objs.gourd_water)
        if (!CoxCombat.isWaterOrIceSpell(player) && !usesGourd) {
            mes("Only water, ice spells or humidify can douse this flame!")
            return
        }
        if (usesGourd) {
            invDel(inv, cox_objs.gourd_water, 1)
            invAdd(inv, cox_objs.gourd_vial, 1)
        }
        if (olm.douse(npc)) {
            soundSynth(CoxSynths.olm_douse, delay = 60)
            mes("You douse the flame.")
        }
    }
}

/**
 * The Great Olm. Wiki rules, with TSPS's rsprox notes for tiles, timings and wording:
 * - Passing the barrier wakes it; 7 ticks later it rises on a random side with a power (acid,
 *   flame, crystal): all three are used before any comes again (Strategies). Its first attack is
 *   the tick after it first rises and 4 ticks after it rises later.
 * - Its head acts every 4 ticks through the rotation: standard, empty, standard, Crystal Burst,
 *   standard, empty, standard, Lightning, standard, empty, standard, Swap (and in the last phase
 *   standard, empty, standard, the infinity sign). It faces the zone with most raiders (or the claw
 *   hit in the last 4 ticks), turning its head and skipping that step when it changes; a skipped
 *   standard attack is caught up on the next empty step. A standard attack is magic or ranged (1 in
 *   5 to switch after each; prayer lets 20% through), now and then a sphere (1 in 20), and 1 in 3
 *   (1 in 2 in the last phase) the power's phase attack instead.
 * - Claw phases: 3 + raiders / 8. Both claws down: the head falls, crystals rain on the chamber and
 *   it rises on the other side 38 ticks later. In the last phase the claws must fall within 34
 *   ticks of each other or the first comes back; then the head's final stand. Before the last phase
 *   the head heals whatever is done to it.
 * - The left claw clenches when hit for at least a twentieth of its health at once (44 ticks, no
 *   damage). In the last phase its infinity sign makes damage heal it for 16 ticks.
 * - In the final stand it may cast Life Siphon (1 in 16, 10 attacks apart): two safe tiles, and
 *   everyone off them is sapped while the Olm heals five times what it took.
 * - The head takes a third of Magic damage; the left (melee) claw a third of Magic and Ranged; the
 *   right (mage) claw a third of Ranged.
 */
class CoxOlm(env: CoxRoomEnv, raid: CoxRaid) : CoxRoomRuntime(env, raid, null) {
    override fun tile(template: CoordGrid, size: Int): CoordGrid = raid.olmTile(template)

    override fun template(coords: CoordGrid): CoordGrid = raid.olmReal(coords)

    override fun inRoom(coords: CoordGrid): Boolean {
        if (!raid.inOlmChamber(coords)) return false
        val real = raid.olmReal(coords)
        return real.x in ARENA_MIN_X..ARENA_MAX_X && real.z in ARENA_MIN_Z..ARENA_MAX_Z
    }

    private enum class Power(val label: String) {
        Acid("<col=00ff00>acid</col>"),
        Flame("<col=ff0000>flame</col>"),
        Crystal("<col=ff00ff>crystal</col>"),
    }

    private class Burn(var left: Int, var nextAt: Int)

    private class FireWall(val tiles: List<CoordGrid>, val rows: Pair<Int, Int>) {
        val npcs = ArrayList<Npc>()
        val locs = ArrayList<LocInfo>()
    }

    private var side = 0
    private var phase = 0
    private var phases = 4
    private var power: Power? = null
    private val usedPowers = HashSet<Power>()
    private var head: Npc? = null
    private var left: Npc? = null
    private var right: Npc? = null
    private var risen = false
    private var step = 0
    private var nextAction = 0
    private var magic = true
    private var skipped = false
    private var facing = 1
    private var finalStand = false
    private var leftDownAt = -1
    private var rightDownAt = -1
    private var leftHitAt = Int.MIN_VALUE / 2
    private var rightHitAt = Int.MIN_VALUE / 2
    private var clenchUntil = -1
    private var infinityUntil = -1
    private var siphonCooldown = 0
    private val hazards = ArrayList<LocInfo>()
    private val acid = HashMap<CoordGrid, Int>()
    private val burning = HashMap<Player, Burn>()
    private val walls = ArrayList<FireWall>()
    private var exitCrystal: LocInfo? = null
    private var defeated = false

    private val lastPhase: Boolean
        get() = phase >= phases - 1

    override fun build() {
        exitCrystal = placeLoc(EXIT_CRYSTAL, cox_locs.crystal_green)
        side = roll(0, 1)
    }

    fun pass(player: Player) {
        val at = tile(CoordGrid(player.coords.let { raid.olmReal(it).x }, BARRIER_Z + 1, 0))
        env.raids.move(player, open(at))
        if (!started) {
            phases = 3 + raid.scaling.size / 8 + 1
            start()
            later(RISE_AFTER_BARRIER) { rise() }
        }
    }

    private fun rise() {
        if (defeated) return
        phase++
        power =
            if (lastPhase) {
                null
            } else {
                var options = Power.entries.filter { it !in usedPowers }
                if (options.isEmpty()) {
                    usedPowers.clear()
                    options = Power.entries.filter { it != power }
                }
                pick(options).also { usedPowers += it }
            }
        val s = SIDES[side]
        val headHp = CoxScaling.olmHitpoints(raid.scaling.size, head = true)
        val clawHp = CoxScaling.olmHitpoints(raid.scaling.size, head = false)
        head?.let(::despawn)
        left?.let(::despawn)
        right?.let(::despawn)
        head = spawnOlm(cox_npcs.olm_head, s.head, CoxScaling.Bases.olm_head, headHp)
        left = spawnOlm(cox_npcs.olm_left, s.left, CoxScaling.Bases.olm_left_claw, clawHp)
        right = spawnOlm(cox_npcs.olm_right, s.right, CoxScaling.Bases.olm_right_claw, clawHp)
        head?.anim(if (lastPhase) cox_seqs.olm_head_spawn_enraged else cox_seqs.olm_head_spawn)
        areaSound(CoxSynths.olm_rise, s.head, delay = 30, range = 15)
        left?.anim(cox_seqs.olm_left_spawn)
        right?.anim(cox_seqs.olm_right_spawn)
        leftDownAt = -1
        rightDownAt = -1
        clenchUntil = -1
        infinityUntil = -1
        risen = false
        facing = 1
        // No line for the last rise (TSPS's captures).
        power?.let { p ->
            for (player in roomPlayers() + raidPlayers()) {
                player.mes("The Great Olm rises with the power of ${p.label}.")
            }
        }
        val first = phase == 1
        later(RISEN_TICKS) {
            risen = true
            step = 0
            nextAction = now + if (first) 1 else LATER_FIRST_ATTACK
        }
    }

    private fun raidPlayers(): List<Player> =
        raid.active
            .map { it.player }
            .filter { raid.inOlmChamber(it.coords) && it !in roomPlayers() }

    private fun spawnOlm(type: NpcType, at: CoordGrid, base: CoxBase, hp: Int): Npc =
        spawnAt(type, tile(at), base, hitpoints = hp, ignoreCollision = true)

    override fun onTick() {
        tickHazards()
        if (!risen || defeated) return
        if (finalStand && head?.isSlotAssigned != true) return
        lastPhaseClaws()
        if (now < nextAction) return
        nextAction = now + ATTACK_TICKS
        val sequence = if (lastPhase) LAST_ROTATION else ROTATION
        val action = sequence[step % sequence.size]
        step++
        val players = fightPlayers()
        if (players.isEmpty()) return
        when (action) {
            "auto" -> standardOrPhase(players)
            "skip" ->
                if (skipped) {
                    skipped = false
                    standardOrPhase(players)
                }
            "burst" -> if (left.alive() && !clenched()) crystalBurst(players)
            "lightning" -> if (left.alive() && !clenched()) lightning()
            "swap" -> if (left.alive() && !clenched()) swap(players)
            "protect" ->
                if (left.alive() && !clenched()) {
                    left?.anim(cox_seqs.olm_left_cast_heal)
                    infinityUntil = now + INFINITY_TICKS
                }
        }
    }

    private fun Npc?.alive(): Boolean = this != null && isSlotAssigned && hitpoints > 0

    private fun clenched(): Boolean = now < clenchUntil

    /** The zone it wants to face: a claw hit in the last 4 ticks draws it, else the busiest. */
    private fun wantedZone(players: List<Player>): Int {
        val s = SIDES[side]
        val leftZone = zoneOfReal(s.left.z + 2)
        val rightZone = zoneOfReal(s.right.z + 2)
        val leftRecent = now - leftHitAt <= CLAW_DRAW
        val rightRecent = now - rightHitAt <= CLAW_DRAW
        return when {
            leftRecent && (!rightRecent || leftHitAt >= rightHitAt) -> leftZone
            rightRecent -> rightZone
            else -> bestZone(players)
        }
    }

    /** A sound from the head's face, 12 cycles in, heard up to 15 tiles away (tsps). */
    private fun headSound(synth: org.rsmod.game.type.synth.SynthType) {
        val h = head ?: return
        areaSound(synth, h.coords, delay = 12, range = 15)
    }

    private fun standardOrPhase(players: List<Player>) {
        if (siphonCooldown > 0) siphonCooldown--
        val zone = wantedZone(players)
        if (zone != facing) {
            facing = zone
            val h = head
            h?.anim(
                when (zone) {
                    0 ->
                        if (side == 0) cox_seqs.olm_head_idle_right else cox_seqs.olm_head_idle_left
                    2 ->
                        if (side == 0) cox_seqs.olm_head_idle_left else cox_seqs.olm_head_idle_right
                    else -> cox_seqs.olm_head_idle_front
                }
            )
            skipped = true
            return
        }
        if (finalStand && siphonCooldown == 0 && chance(SIPHON_ONE_IN)) {
            siphonCooldown = SIPHON_COOLDOWN
            lifeSiphon()
            return
        }
        if (chance(if (lastPhase) 2 else 3)) {
            phaseAttack(players)
            return
        }
        if (chance(SPHERE_CHANCE)) {
            spheres(players)
            return
        }
        val targets = players.filter { zoneOf(it) == facing }
        if (targets.isEmpty()) {
            skipped = true
            return
        }
        val h = head ?: return
        h.anim(
            if (finalStand) cox_seqs.olm_head_attack_front_enraged
            else cox_seqs.olm_head_attack_front
        )
        for (target in targets) {
            val style = if (magic) NpcAttackStyle.Magic else NpcAttackStyle.Ranged
            strike(
                h,
                target,
                NpcAttack(
                    style,
                    projectile = if (magic) cox_spots.olm_firebreath else cox_spots.olm_range_proj,
                    projanim = ToaProjAnims.orb,
                    sound = if (magic) BossSynths.cox_olm_magic else BossSynths.cox_olm_ranged,
                    maxHit = BASE_MAX + (phase - 1).coerceIn(0, 2),
                ),
                through = PRAYER_THROUGH,
                playAnim = false,
            )
        }
        if (chance(5)) magic = !magic
    }

    private fun zoneOfReal(z: Int): Int =
        when {
            z < SOUTH_MIDDLE_Z -> 0
            z < NORTH_MIDDLE_Z -> 1
            else -> 2
        }

    private fun zoneOf(player: Player): Int = zoneOfReal(raid.olmReal(player.coords).z)

    private fun bestZone(players: List<Player>): Int =
        players.groupingBy(::zoneOf).eachCount().maxByOrNull { it.value }?.key ?: 1

    // Phase attacks
    // ---------------------------------------------------------------------------------------------

    private fun phaseAttack(players: List<Player>) {
        when (power ?: pick(Power.entries)) {
            Power.Acid -> if (chance(2)) acidSpray() else acidDrip(pick(players))
            Power.Flame -> if (chance(2)) deepBurn(pick(players)) else fireWall(pick(players))
            Power.Crystal -> if (chance(2)) fallingCrystals(pick(players)) else crystalBombs()
        }
    }

    private fun arenaTile(): CoordGrid =
        tile(CoordGrid(roll(ARENA_MIN_X, ARENA_MAX_X), roll(ARENA_MIN_Z, ARENA_MAX_Z), 0))

    /** 7-10 pools solo, 7-15 in a bigger raid (TSPS's captures). */
    private fun acidSpray() {
        val pools = roll(7, if (raid.scaling.size > 1) 15 else 10)
        headSound(CoxSynths.olm_ranged)
        repeat(pools) {
            val at = arenaTile()
            val from = head?.coords ?: return
            val land =
                projectileBy(
                    from,
                    at,
                    cox_spots.olm_acid,
                    delay = 32,
                    base = 46,
                    perTile = 5,
                    type = ToaProjAnims.lob,
                )
            later(land) { pool(at) }
        }
    }

    private fun acidDrip(target: Player) {
        target.mes("The Great Olm has smothered you in acid. It starts to drip off slowly.")
        repeat(DRIP_TICKS) { i -> later(i) { if (target.isSlotAssigned) pool(target.coords) } }
    }

    private fun pool(at: CoordGrid) {
        if (at in acid) return
        acid[at] = now + roll(POOL_MIN, POOL_MAX)
        hazards += placeLocAt(at, cox_locs.olm_acid_pool, org.rsmod.game.loc.LocShape.GroundDecor)
    }

    private fun deepBurn(target: Player) {
        target.mes("The Great Olm infects you with a burning overwhelming power.")
        burning[target] = Burn(BURN_HITS, now + 1)
        playerSound(target, CoxSynths.olm_deep_burn)
    }

    /**
     * The two walls either side of the target: their blocking locs and the leap at 2 ticks, the
     * fire npcs at 4, everything gone at 10; anyone still between them then takes 50-65 (TSPS's
     * captures, the wiki's numbers). Each flame can be doused.
     */
    private fun fireWall(target: Player) {
        val real = raid.olmReal(target.coords)
        val rows = (real.z - 1).coerceAtLeast(ARENA_MIN_Z) to (real.z + 1).coerceAtMost(ARENA_MAX_Z)
        val tiles =
            listOf(rows.first, rows.second).flatMap { z ->
                (ARENA_MIN_X..ARENA_MAX_X).map { x -> tile(CoordGrid(x, z, 0)) }
            }
        val wall = FireWall(tiles, rows)
        walls += wall
        headSound(CoxSynths.olm_firewall)
        val from = head?.coords
        if (from != null) {
            for (t in tiles) projectileBy(
                from,
                t,
                cox_spots.olm_firewall,
                32,
                60,
                0,
                type = ToaProjAnims.lob,
            )
        }
        later(FIRE_BLOCK) {
            if (wall !in walls) return@later
            for (t in tiles) wall.locs += placeLocAt(t, cox_locs.invisible_blocker)
            // Anyone on a wall's tiles leaps out for 8-10 (wiki).
            for (p in fightPlayers()) {
                if (p.coords !in tiles) continue
                hurt(p, roll(8, 10))
                val z = raid.olmReal(p.coords).z
                val out = if (z == rows.first) z - 1 else z + 1
                knockback(p, open(tile(CoordGrid(raid.olmReal(p.coords).x, out, 0))))
            }
        }
        later(FIRE_NPCS) {
            if (wall !in walls) return@later
            for (t in tiles) wall.npcs += spawnAt(cox_npcs.olm_firewall, t)
        }
        later(FIRE_END) {
            if (wall !in walls) return@later
            for (p in fightPlayers()) {
                val z = raid.olmReal(p.coords).z
                if (z > rows.first && z < rows.second) hurt(p, roll(50, 65))
            }
            clearWall(wall)
        }
    }

    private fun clearWall(wall: FireWall) {
        walls -= wall
        for (npc in wall.npcs) despawn(npc)
        for (loc in wall.locs) removeLoc(loc)
    }

    /** Puts out one flame: its fire and the blocker under it go. */
    fun douse(npc: Npc): Boolean {
        val wall = walls.firstOrNull { npc in it.npcs } ?: return false
        wall.npcs -= npc
        val at = npc.coords
        despawn(npc)
        wall.locs
            .firstOrNull { it.coords == at }
            ?.let {
                wall.locs -= it
                removeLoc(it)
            }
        return true
    }

    private fun fallingCrystals(target: Player) {
        target.mes("The Great Olm has chosen you as its target - watch out!")
        repeat(FALLING_CRYSTALS) { i ->
            later(i * 2) {
                if (!target.isSlotAssigned) return@later
                val at = target.coords
                graphicAt(cox_spots.olm_falling_crystal, at)
                later(2) {
                    areaSound(CoxSynths.crystal_shatter, at, range = 10)
                    if (target.coords == at) {
                        target.mes("The falling crystal shatters into you.")
                        hurt(target, roll(15, 20))
                    }
                }
            }
        }
    }

    /** As many bombs as raiders, sometimes one more (TSPS's captures). */
    private fun crystalBombs() {
        val count = fightPlayers().size + roll(0, 1)
        repeat(count) {
            val at = arenaTile()
            val bomb = placeLocAt(at, cox_locs.olm_bomb)
            areaSound(CoxSynths.olm_bomb, at, range = 10)
            hazards += bomb
            later(BOMB_FUSE) {
                removeLoc(bomb)
                hazards -= bomb
                graphicAt(cox_spots.olm_bomb_explode, at)
                areaSound(CoxSynths.rock_hit, at, range = 10)
                for (p in fightPlayers()) {
                    val d = max(abs(p.coords.x - at.x), abs(p.coords.z - at.z))
                    if (d <= BOMB_RADIUS) hurt(p, 15 + 15 * (BOMB_RADIUS - d))
                }
            }
        }
    }

    /**
     * A sphere at each raider, half their hitpoints unless they pray the right style; praying
     * anything as it is launched turns prayers off and halves their Prayer (wiki).
     */
    private fun spheres(players: List<Player>) {
        val styles = listOf(NpcAttackStyle.Melee, NpcAttackStyle.Ranged, NpcAttackStyle.Magic)
        headSound(CoxSynths.olm_ranged)
        for (p in players) {
            val style = pick(styles)
            val spot =
                when (style) {
                    NpcAttackStyle.Melee -> cox_spots.olm_melee_sphere
                    NpcAttackStyle.Ranged -> cox_spots.olm_range_sphere
                    NpcAttackStyle.Magic -> cox_spots.olm_mage_proj
                }
            p.mes(
                when (style) {
                    NpcAttackStyle.Melee ->
                        "<col=ff3045>The Great Olm fires a sphere of aggression your way.</col>"
                    NpcAttackStyle.Ranged ->
                        "<col=229628>The Great Olm fires a sphere of accuracy and dexterity " +
                            "your way.</col>"
                    NpcAttackStyle.Magic ->
                        "<col=3366ff>The Great Olm fires a sphere of magical power your way.</col>"
                }
            )
            val praying =
                p.vars[varbits.protect_from_melee] == 1 ||
                    p.vars[varbits.protect_from_missiles] == 1 ||
                    p.vars[varbits.protect_from_magic] == 1
            if (praying) {
                dropProtection(p)
                p.statSub(stats.prayer, p.stat(stats.prayer) / 2, 0)
                p.mes(" Your prayers have been sapped.")
            }
            val from = head?.coords ?: return
            val land = projectile(from, p.coords, spot, 32..180, heights = 120 to 31)
            later(land) {
                if (p.isSlotAssigned && !prays(p, style)) {
                    hurt(p, (p.stat(stats.hitpoints) / 2).coerceAtLeast(1))
                }
            }
        }
    }

    // The left claw's specials
    // ---------------------------------------------------------------------------------------------

    /** A crystal under everyone; 3-4 ticks later it grows and shunts whoever stayed (wiki). */
    /** The claw's sound as it signs a special (tsps: from the claw, heard across the chamber). */
    private fun clawSign() {
        val claw = left ?: return
        areaSound(CoxSynths.olm_claw_sign, claw.coords, range = 15)
    }

    private fun crystalBurst(players: List<Player>) {
        left?.anim(cox_seqs.olm_left_cast_stun)
        clawSign()
        for (p in players) {
            val at = p.coords
            val crystal = placeLocAt(at, cox_locs.olm_crystal_small)
            hazards += crystal
            later(roll(3, 4)) {
                removeLoc(crystal)
                hazards -= crystal
                graphicAt(cox_spots.olm_crystal_explode, at)
                areaSound(CoxSynths.crystal_shatter, at, range = 10)
                for (q in fightPlayers()) {
                    if (q.coords != at) continue
                    q.mes("The crystal beneath your feet grows rapidly and shunts you to the side.")
                    hurt(q, roll(10, 40))
                    val shove =
                        listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
                            .map { (dx, dz) -> at.translate(dx, dz) }
                            .filter { walkable(it) && inRoom(it) }
                    if (shove.isNotEmpty()) knockback(q, pick(shove))
                }
            }
        }
        for (p in players) p.mes("The crystal beneath your feet grows...")
    }

    /**
     * Bolts run wall to wall down a column a tile a tick: 4 solo and up to three raiders, 6 with
     * four or more, one more in the last phase. A bolt hits for 5-13, binds and blocks protection
     * prayers for 5 ticks (TSPS's captures).
     */
    private fun lightning() {
        left?.anim(cox_seqs.olm_left_cast_shock)
        clawSign()
        val bolts = (if (fightPlayers().size >= 4) 6 else 4) + if (lastPhase) 1 else 0
        repeat(bolts) {
            val x = roll(ARENA_MIN_X, ARENA_MAX_X)
            val north = chance(2)
            val length = ARENA_MAX_Z - ARENA_MIN_Z
            for (i in 0..length) {
                val z = if (north) ARENA_MIN_Z + i else ARENA_MAX_Z - i
                later(i) {
                    if (defeated) return@later
                    val at = tile(CoordGrid(x, z, 0))
                    graphicAt(cox_spots.olm_shockwave, at)
                    areaSound(CoxSynths.olm_lightning, at, range = 10)
                    for (p in fightPlayers()) {
                        if (p.coords != at) continue
                        hurt(p, roll(5, 13))
                        p.mes("<col=ff0000>You've been electrocuted to the spot!</col>")
                        p.mes(
                            "<col=ff3045>You've been injured and can't use protection prayers!</col>"
                        )
                        p.freeze(LIGHTNING_BLOCK)
                        blockPrayers(
                            p,
                            LIGHTNING_BLOCK,
                            "You've been injured and can't use that prayer!",
                        )
                    }
                }
            }
        }
    }

    /**
     * Pairs swap places, 5 a tile apart up to 50; an unpaired raider gets a lone tile within 10
     * tiles and is taken to a random spot if not on it when it goes off (TSPS's captures).
     */
    private fun swap(players: List<Player>) {
        left?.anim(cox_seqs.olm_left_cast_quake)
        clawSign()
        val shuffled = shuffled(players)
        var i = 0
        while (i + 1 < shuffled.size) {
            val a = shuffled[i]
            val b = shuffled[i + 1]
            val colour = cox_spots.olm_swap[i / 2 % 4]
            graphicAt(colour, a.coords)
            graphicAt(colour, b.coords)
            later(SWAP_TICKS) {
                if (!a.isSlotAssigned || !b.isSlotAssigned) return@later
                val distance = max(abs(a.coords.x - b.coords.x), abs(a.coords.z - b.coords.z))
                if (distance == 0) {
                    a.mes("The teleport attack has no effect!")
                    return@later
                }
                val at = a.coords
                areaSound(CoxSynths.olm_swap, at, range = 10)
                areaSound(CoxSynths.olm_swap, b.coords, range = 10)
                PathingEntityCommon.telejump(a, env.collision, b.coords)
                PathingEntityCommon.telejump(b, env.collision, at)
                a.mes("Yourself and ${b.displayName} have swapped places!")
                b.mes("Yourself and ${a.displayName} have swapped places!")
                val damage = (distance * 5).coerceAtMost(SWAP_MAX)
                hurt(a, damage)
                hurt(b, damage)
            }
            i += 2
        }
        if (shuffled.size % 2 == 1) {
            val lone = shuffled.last()
            lone.mes(
                "The Great Olm had no one to pair you with! The magical power will enact soon..."
            )
            var spot = arenaTile()
            repeat(20) {
                val at = arenaTile()
                if (chebyshev(at, lone.coords) <= 10) spot = at
            }
            graphicAt(cox_spots.olm_swap[3], spot)
            later(SWAP_TICKS) {
                if (!lone.isSlotAssigned) return@later
                if (lone.coords == spot) {
                    lone.mes("The teleport attack has no effect!")
                    return@later
                }
                lone.mes("As you had no pairing... you are taken to a random spot.")
                PathingEntityCommon.telejump(lone, env.collision, open(arenaTile()))
            }
        }
    }

    /**
     * Life Siphon (final stand): two safe tiles; at 8 ticks everyone off them is sapped and the Olm
     * heals five times the total (wiki; TSPS's captures for the timing and lines).
     */
    private fun lifeSiphon() {
        val h = head ?: return
        h.anim(cox_seqs.olm_head_attack_front_enraged)
        for (p in fightPlayers()) {
            p.mes("The Great Olm prepares to absorb energy from anyone unprotected...")
        }
        val safe = listOf(arenaTile(), arenaTile())
        for (tile in safe) graphicAt(cox_spots.olm_heal, tile)
        later(SIPHON_TICKS) {
            if (defeated || !h.isSlotAssigned) return@later
            var total = 0
            for (p in fightPlayers()) {
                if (p.coords in safe) continue
                val damage = roll(SIPHON_MIN, SIPHON_MAX)
                hurt(p, damage)
                p.mes("Your health is sapped!")
                playerSound(p, CoxSynths.olm_siphon_hit)
                total += damage
            }
            areaSound(CoxSynths.olm_siphon_hit, h.coords, range = 15)
            if (total > 0) heal(h, total * 5)
        }
    }

    // Hazards
    // ---------------------------------------------------------------------------------------------

    private fun tickHazards() {
        if (acid.isNotEmpty()) {
            for ((tile, until) in acid.entries.toList()) {
                if (now >= until) {
                    acid.remove(tile)
                    hazards
                        .firstOrNull { it.coords == tile }
                        ?.let {
                            removeLoc(it)
                            hazards -= it
                        }
                }
            }
            for (p in fightPlayers()) {
                if (p.coords in acid) {
                    hurtPoison(p, roll(3, 6))
                    env.poison.poison(p, ACID_POISON)
                }
            }
        }
        // The deep burn: on landing and every 8 ticks, -2 to all five combat stats and 5 damage a
        // tick later, six times, spreading to those beside and resetting the host's (wiki, TSPS).
        for ((p, burn) in burning.entries.toList()) {
            if (!p.isSlotAssigned || p !in fightPlayers()) {
                burning.remove(p)
                continue
            }
            if (now < burn.nextAt) continue
            burn.nextAt = now + BURN_EVERY
            for (stat in
                listOf(stats.attack, stats.strength, stats.defence, stats.ranged, stats.magic)) {
                p.statSub(stat, 2, 0)
            }
            later(1) { hurt(p, 5) }
            p.say("Burn with me!")
            var spread = false
            for (q in fightPlayers()) {
                if (q !== p && q !in burning && chebyshev(q.coords, p.coords) <= 1) {
                    burning[q] = Burn(BURN_HITS, now + BURN_EVERY)
                    q.say("I will burn with you.")
                    spread = true
                }
            }
            if (spread) {
                burn.left = BURN_HITS
            } else if (--burn.left <= 0) {
                burning.remove(p)
                p.mes("You feel the deep burning inside dissipate.")
            }
        }
    }

    // Damage and claws
    // ---------------------------------------------------------------------------------------------

    override fun modifyHit(npc: Npc, hit: HitBuilder, source: Player?) {
        when (npc) {
            head -> {
                // Before the last phase the head heals whatever is done to it (wiki).
                if (!lastPhase) {
                    hit.damage = 0
                    return
                }
                if (hit.type == HitType.Magic) hit.damage /= 3
            }
            left -> {
                if (hit.type == HitType.Magic || hit.type == HitType.Ranged) hit.damage /= 3
                if (clenched()) {
                    hit.damage = 0
                    return
                }
                if (now < infinityUntil && hit.damage > 0) {
                    heal(npc, hit.damage)
                    hit.damage = 0
                    return
                }
                if (hit.damage > 0) leftHitAt = now
                if (hit.damage * 20 >= npc.baseHitpointsLvl && hit.damage > 0) {
                    clenchUntil = now + CLENCH_TICKS
                    npc.anim(cox_seqs.olm_left_clench)
                    for (p in fightPlayers()) {
                        p.mes("The Great Olm's left claw clenches to protect itself temporarily.")
                    }
                }
            }
            right -> {
                if (hit.type == HitType.Ranged) hit.damage /= 3
                if (hit.damage > 0) rightHitAt = now
            }
        }
    }

    override fun hitpointsGone(npc: Npc) {
        when (npc) {
            left -> clawDown(isLeft = true)
            right -> clawDown(isLeft = false)
            head -> if (finalStand) die() else npc.hitpoints = 1
        }
    }

    private fun clawDown(isLeft: Boolean) {
        val claw = (if (isLeft) left else right) ?: return
        claw.anim(if (isLeft) cox_seqs.olm_left_death else cox_seqs.olm_right_death)
        claw.hitpoints = 0
        areaSound(CoxSynths.olm_rise, claw.coords, range = 15)
        if (isLeft) leftDownAt = now else rightDownAt = now
        later(3) {
            despawn(claw)
            if (isLeft) left = null else right = null
            checkPhase()
        }
    }

    /** In the last claw phase the claws must fall close together. */
    private fun lastPhaseClaws() {
        if (phase != phases - 1) return
        val l = leftDownAt
        val r = rightDownAt
        val first = listOf(l, r).filter { it >= 0 }
        if (first.size == 1 && now - first[0] > CLAW_WINDOW) {
            val clawHp = CoxScaling.olmHitpoints(raid.scaling.size, head = false)
            val s = SIDES[side]
            if (l >= 0) {
                left = spawnOlm(cox_npcs.olm_left, s.left, CoxScaling.Bases.olm_left_claw, clawHp)
                leftDownAt = -1
            } else {
                right =
                    spawnOlm(cox_npcs.olm_right, s.right, CoxScaling.Bases.olm_right_claw, clawHp)
                rightDownAt = -1
            }
            for (p in fightPlayers()) p.mes("The Great Olm's claw regrows!")
        }
    }

    private fun checkPhase() {
        if (left != null || right != null || defeated) return
        if (lastPhase && !finalStand) {
            finalStand = true
            later(4) {
                for (p in fightPlayers()) p.mes(
                    "The Great Olm is giving its all. This is its final stand."
                )
            }
            head?.anim(cox_seqs.olm_head_attack_front_enraged)
            return
        }
        risen = false
        head?.anim(cox_seqs.olm_head_death)
        head?.let { areaSound(CoxSynths.olm_rise, it.coords, range = 15) }
        later(HEAD_GONE) {
            head?.let(::despawn)
            head = null
        }
        // Crystals every 2 ticks from 10 ticks in until it rises: one on a raider, then one in
        // each third of the chamber (two each with four or more raiders); 16-25 under, 10-16
        // beside (TSPS's captures, the wiki's numbers).
        var tick = CRYSTALS_FROM
        while (tick < NEXT_RISE - 2) {
            later(tick) { transitionCrystals() }
            tick += 2
        }
        side = 1 - side
        later(NEXT_RISE) {
            for (p in fightPlayers()) for (axis in 0..2) Camera.camShake(p, axis, 0, 0, 0)
            rise()
        }
    }

    private fun transitionCrystals() {
        if (defeated) return
        val players = fightPlayers()
        val tiles = ArrayList<CoordGrid>()
        if (players.isNotEmpty()) tiles += pick(players).coords
        val each = if (players.size >= 4) 2 else 1
        val third = (ARENA_MAX_Z - ARENA_MIN_Z + 1) / 3
        for (part in 0 until 3) {
            repeat(each) {
                val z = ARENA_MIN_Z + part * third + roll(0, third - 1)
                tiles += tile(CoordGrid(roll(ARENA_MIN_X, ARENA_MAX_X), z, 0))
            }
        }
        // Each volley shakes the chamber, 2-5 on each of the first three axes (TSPS's captures).
        for (p in players) {
            for (axis in 0..2) Camera.camShake(p, axis, roll(2, 5), 0, 0)
        }
        for (at in tiles) {
            graphicAt(cox_spots.olm_falling_crystal, at)
            later(3) {
                areaSound(CoxSynths.rock_hit, at, range = 10)
                areaSound(
                    CoxSynths.vasa_step,
                    tile(
                        CoordGrid(
                            (ARENA_MIN_X + ARENA_MAX_X) / 2,
                            (ARENA_MIN_Z + ARENA_MAX_Z) / 2,
                            0,
                        )
                    ),
                    range = 15,
                )
                for (p in fightPlayers()) {
                    val d = chebyshev(p.coords, at)
                    if (d == 0) hurt(p, roll(16, 25)) else if (d == 1) hurt(p, roll(10, 16))
                }
            }
        }
    }

    private fun die() {
        if (defeated) return
        defeated = true
        val h = head ?: return
        h.anim(cox_seqs.olm_head_death)
        areaSound(CoxSynths.olm_rise, h.coords, range = 15)
        hazards.toList().forEach(::removeLoc)
        hazards.clear()
        acid.clear()
        burning.clear()
        walls.toList().forEach(::clearWall)
        clearPrayerBlocks()
        later(HEAD_GONE) { despawn(h) }
        exitCrystal?.let { crystal ->
            animLoc(crystal, cox_seqs.crystal_smash)
            later(4) { removeLoc(crystal) }
        }
        complete()
        env.raids.olmDefeated(raid)
    }

    private class Side(
        val head: CoordGrid,
        val left: CoordGrid,
        val right: CoordGrid,
        val angle: LocAngle,
    )

    companion object {
        const val ARENA_MIN_X = 3228
        const val ARENA_MAX_X = 3237
        const val ARENA_MIN_Z = 5731
        const val ARENA_MAX_Z = 5748
        const val BARRIER_Z = 5729
        const val SOUTH_MIDDLE_Z = 5734
        const val NORTH_MIDDLE_Z = 5746
        const val RISE_AFTER_BARRIER = 7
        const val RISEN_TICKS = 6
        const val LATER_FIRST_ATTACK = 4
        const val ATTACK_TICKS = 4
        const val NEXT_RISE = 38
        const val HEAD_GONE = 6
        const val CRYSTALS_FROM = 10
        const val CLAW_WINDOW = 34
        const val CLAW_DRAW = 4
        const val BASE_MAX = 27
        const val PRAYER_THROUGH = 20
        const val SPHERE_CHANCE = 20
        const val DRIP_TICKS = 12
        const val POOL_MIN = 14
        const val POOL_MAX = 15
        const val ACID_POISON = 2
        const val BURN_HITS = 6
        const val BURN_EVERY = 8
        const val FIRE_BLOCK = 2
        const val FIRE_NPCS = 4
        const val FIRE_END = 10
        const val FALLING_CRYSTALS = 11
        const val BOMB_FUSE = 11
        const val BOMB_RADIUS = 4
        const val LIGHTNING_BLOCK = 5
        const val SWAP_TICKS = 8
        const val SWAP_MAX = 50
        const val CLENCH_TICKS = 44
        const val INFINITY_TICKS = 16
        const val SIPHON_ONE_IN = 16
        const val SIPHON_COOLDOWN = 10
        const val SIPHON_TICKS = 8
        const val SIPHON_MIN = 10
        const val SIPHON_MAX = 20

        val ROTATION =
            listOf(
                "auto",
                "skip",
                "auto",
                "burst",
                "auto",
                "skip",
                "auto",
                "lightning",
                "auto",
                "skip",
                "auto",
                "swap",
            )
        val LAST_ROTATION = ROTATION + listOf("auto", "skip", "auto", "protect")

        /** The cache tiles of the exit crystal, by the chest, and the chest. */
        val EXIT_CRYSTAL = CoordGrid(3232, 5749, 0)
        val CHEST = CoordGrid(3233, 5751, 0)

        /**
         * The two sides (TSPS's capture notes): the head and claws' npc tiles (5 by 5), west and
         * east of the arena. The left claw is to the head's left.
         */
        private val SIDES =
            listOf(
                Side(
                    CoordGrid(3223, 5738, 0),
                    CoordGrid(3223, 5743, 0),
                    CoordGrid(3223, 5733, 0),
                    LocAngle.South,
                ),
                Side(
                    CoordGrid(3238, 5738, 0),
                    CoordGrid(3238, 5733, 0),
                    CoordGrid(3238, 5743, 0),
                    LocAngle.North,
                ),
            )
    }
}
