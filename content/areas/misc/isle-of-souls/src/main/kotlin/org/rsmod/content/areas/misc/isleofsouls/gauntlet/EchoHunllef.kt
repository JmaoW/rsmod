package org.rsmod.content.areas.misc.isleofsouls.gauntlet

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.disablePrayers
import org.rsmod.api.player.hit.queueHit
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.statSub
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.routefinder.collision.CollisionFlagMap

/** A purple tornado: where it is along [EchoHunllef.ROUTE]. */
class PurpleTornado(val npc: Npc, var index: Int)

/** What the Echo adds to a [HunllefFight]. */
class EchoHunllefFight {
    /** It prays against all three styles (until the crystal dagger's special pierces it). */
    var triple: Boolean = true

    /** The dagger pierced the triple prayer: the next hit of a style decides what it prays. */
    var pierced: Boolean = false

    /** How many of the 75% / 50% / 25% marks it has passed. */
    var marksPassed: Int = 0

    val purple: MutableList<PurpleTornado> = ArrayList()
}

/**
 * The Corrupted Hunllef (Echo) (wiki, Raging Echoes revision 14841218), on top of the Corrupted
 * Hunllef's fight in [GauntletHunllef]:
 * - 1,100 hitpoints and an attack every 4 ticks; every standard attack hits twice (each up to the
 *   normal Corrupted maximum, decided with the user);
 * - it prays against all three styles from the start. The crystal dagger's special pierces that;
 *   the next hit of a style makes it pray against that style. At 75%, 50% and 25% it prays against
 *   all three again, if it had been pierced;
 * - the last attack of a ranged cycle is, half the time, a prayer inversion: if the player has an
 *   overhead protection prayer on when it lands, up to 35 damage, prayers disabled and 25-30 prayer
 *   drained; nothing otherwise;
 * - purple tornadoes walk the arena's edge clockwise and its diagonals from the corners: one from
 *   the start and one more at each mark. They deal tornado damage and disable prayers.
 *
 * Guesses (the wiki is silent): the route's order, a tile per tick, where a new tornado starts (the
 * corner on the route farthest from the others), no damage from an inversion that finds no prayer.
 */
class EchoHunllef
@Inject
constructor(
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val collision: CollisionFlagMap,
    private val attacks: NpcAttacks,
) {
    /** The Echo's looks, name and combat level, for every player who sees it. */
    fun look(npc: Npc) {
        npc.customiseBody(models = EchoHunllefLook.MODELS)
        npc.overrideName(EchoHunllefLook.NAME)
        npc.overrideCombatLevel(EchoHunllefLook.COMBAT_LEVEL)
    }

    /** Makes the spawned Hunllef the Echo: looks, hitpoints and the triple prayer. */
    fun makeEcho(npc: Npc): EchoHunllefFight {
        look(npc)
        npc.baseHitpointsLvl = EchoHunllefLook.HITPOINTS
        npc.hitpoints = EchoHunllefLook.HITPOINTS
        showTriple(npc)
        return EchoHunllefFight()
    }

    /** The fight begins: the first purple tornado. */
    fun start(run: GauntletRun, hunllef: GauntletHunllef, pick: (Int) -> Int) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        spawnPurple(run, hunllef, echo, pick)
    }

    /** One tick of the Echo's own parts: the marks and the purple tornadoes. */
    fun tick(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        players: List<Player>,
        pick: (Int) -> Int,
    ) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        while (
            echo.marksPassed < MARKS &&
                fight.npc.hitpoints * MARKS_DIVISOR <=
                    fight.maxHitpoints * (MARKS - echo.marksPassed)
        ) {
            echo.marksPassed++
            spawnPurple(run, hunllef, echo, pick)
            if (!echo.triple) {
                echo.triple = true
                echo.pierced = false
                showTriple(fight.npc)
            }
        }
        for (tornado in echo.purple.toList()) {
            if (!tornado.npc.isSlotAssigned) {
                echo.purple.remove(tornado)
                continue
            }
            tornado.index = (tornado.index + 1) % ROUTE.size
            val (x, z) = ROUTE[tornado.index]
            PathingEntityCommon.teleport(tornado.npc, collision, hunllef.arenaTile(run, x, z))
            for (player in players.filter { it.coords == tornado.npc.coords }) {
                caught(run, hunllef, tornado.npc, player, pick)
            }
        }
    }

    private fun caught(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        tornado: Npc,
        player: Player,
        pick: (Int) -> Int,
    ) {
        val (min, max) = GauntletHunllef.TORNADO_DAMAGE[1][hunllef.armourTier(player, run.mode)]
        player.queueHit(tornado, 1, HitType.Typeless, min + pick(max - min + 1))
        player.spotanim(gauntlet_spotanims.tornado_hit)
        if (anyProtection(player)) {
            player.disablePrayers()
            player.mes("<col=ff0000>Your prayers have been disabled!</col>")
        }
    }

    private fun spawnPurple(
        run: GauntletRun,
        hunllef: GauntletHunllef,
        echo: EchoHunllefFight,
        pick: (Int) -> Int,
    ) {
        val index =
            if (echo.purple.isEmpty()) {
                CORNERS[pick(CORNERS.size)]
            } else {
                CORNERS.maxBy { corner -> echo.purple.minOf { routeDistance(corner, it.index) } }
            }
        val (x, z) = ROUTE[index]
        val npc = Npc(npcTypes[EchoHunllefNpcs.tornado], hunllef.arenaTile(run, x, z))
        npc.mode = NpcMode.None
        npcRepo.add(npc, GauntletMonsters.LIFETIME)
        echo.purple += PurpleTornado(npc, index)
    }

    /** Takes the purple tornadoes away. */
    fun clear(fight: HunllefFight) {
        val echo = fight.echo ?: return
        for (tornado in echo.purple) {
            if (tornado.npc.isSlotAssigned) {
                npcRepo.del(tornado.npc, Int.MAX_VALUE)
            }
        }
        echo.purple.clear()
    }

    // Prayers ------------------------------------------------------------------------------------

    /**
     * A player's hit of [style] on the Echo. Returns `true` if the hit must do nothing (it prays
     * against all three, or it is choosing its prayer from this hit), `false` to let the normal
     * protection rules decide.
     */
    fun onHit(run: GauntletRun, hunllef: GauntletHunllef, style: HunllefStyle): Boolean {
        val fight = run.hunllef ?: return false
        val echo = fight.echo ?: return false
        if (echo.triple) {
            fight.wrongStyleHits++
            return true
        }
        if (echo.pierced) {
            echo.pierced = false
            hunllef.protect(run, fight, style)
            return true
        }
        return false
    }

    /** The crystal dagger's special landed: the triple prayer falls until its next hit. */
    fun pierce(run: GauntletRun) {
        val fight = run.hunllef ?: return
        val echo = fight.echo ?: return
        if (!echo.triple) {
            return
        }
        echo.triple = false
        echo.pierced = true
        fight.npc.infoProtocol.setHeadIcon(0, -1, -1)
        for (member in run.members) {
            member.mes("The Hunllef's prayers shatter!")
        }
    }

    private fun showTriple(npc: Npc) {
        npc.infoProtocol.setHeadIcon(0, GauntletHunllef.HEAD_ICONS_PRAYER, TRIPLE_ICON)
    }

    // The prayer inversion ----------------------------------------------------------------------

    /** Whether this attack (the last of a ranged cycle) is a prayer inversion: half the time. */
    fun invertsNow(fight: HunllefFight, pick: (Int) -> Int): Boolean =
        fight.echo != null &&
            fight.style == HunllefStyle.Ranged &&
            fight.attacks % GauntletHunllef.ATTACKS_PER_STYLE ==
                GauntletHunllef.ATTACKS_PER_STYLE - 1 &&
            pick(2) == 0

    /**
     * The striped orb: a player with an overhead protection prayer on when it lands takes up to 35,
     * loses their prayers and 25-30 prayer points. Without one it does nothing.
     */
    fun inversion(fight: HunllefFight, target: Player, pick: (Int) -> Int) {
        val attack =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = gauntlet_seqs.hunllef_ranged,
                projectile = EchoHunllefSpotanims.inversion,
                projanim = projanims.magic_spell,
                impactSpot = EchoHunllefSpotanims.inversion_impact,
                maxHit = INVERSION_MAX,
                alwaysHits = true,
                typeless = true,
            )
        val listener = NpcImpactListener { player, hit ->
            if (!anyProtection(player)) {
                hit.damage = 0
                return@NpcImpactListener
            }
            player.disablePrayers()
            player.statSub(stats.prayer, INVERSION_DRAIN_MIN + pick(INVERSION_DRAIN_SPREAD), 0)
            player.mes("<col=ff0000>The Hunllef's attack inverts your prayers!</col>")
        }
        attacks.attack(fight.npc, target, attack, onImpact = listener)
    }

    private fun anyProtection(player: Player): Boolean =
        player.vars[varbits.protect_from_melee] == 1 ||
            player.vars[varbits.protect_from_missiles] == 1 ||
            player.vars[varbits.protect_from_magic] == 1

    companion object {
        /** The `headicons_prayer` sprite of all three protections (melee, missiles and magic). */
        const val TRIPLE_ICON = 9

        /** The 75%, 50% and 25% marks: hitpoints * 4 <= max * (3, 2, 1). */
        const val MARKS = 3
        const val MARKS_DIVISOR = 4

        const val ATTACK_SPEED = 4

        /** Wiki: "up to 35 damage" and "around 25-30 prayer points". */
        const val INVERSION_MAX = 35
        const val INVERSION_DRAIN_MIN = 25
        const val INVERSION_DRAIN_SPREAD = 6

        /** The far corner of the 12 by 12 arena floor. */
        private const val EDGE = GauntletHunllef.ARENA_SIZE - 1

        /**
         * The purple tornadoes' route, as arena offsets: up the west edge, across to the south-east
         * corner, along the south edge, across to the north-east, down the east edge, across to the
         * north-west, along the north edge, and across to the south-west where it began. Every edge
         * clockwise, both diagonals: the wiki's dangerous tiles.
         */
        val ROUTE: List<Pair<Int, Int>> = buildRoute()

        /** Where along [ROUTE] it passes a corner (the places a new tornado appears). */
        val CORNERS: List<Int> =
            ROUTE.indices.filter { i ->
                val (x, z) = ROUTE[i]
                (x == 0 || x == EDGE) && (z == 0 || z == EDGE)
            }

        private fun buildRoute(): List<Pair<Int, Int>> {
            val sw = 0 to 0
            val nw = 0 to EDGE
            val ne = EDGE to EDGE
            val se = EDGE to 0
            val legs =
                listOf(
                    sw to nw,
                    nw to se,
                    se to sw,
                    sw to ne,
                    ne to se,
                    se to nw,
                    nw to ne,
                    ne to sw,
                )
            val route = ArrayList<Pair<Int, Int>>()
            for ((from, to) in legs) {
                var (x, z) = from
                while (x != to.first || z != to.second) {
                    route += x to z
                    x += Integer.signum(to.first - x)
                    z += Integer.signum(to.second - z)
                }
            }
            return route
        }

        private fun routeDistance(a: Int, b: Int): Int {
            val d = Math.floorMod(a - b, ROUTE.size)
            return minOf(d, ROUTE.size - d)
        }
    }
}
