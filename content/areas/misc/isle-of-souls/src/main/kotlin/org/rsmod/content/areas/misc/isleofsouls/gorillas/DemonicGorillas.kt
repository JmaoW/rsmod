package org.rsmod.content.areas.misc.isleofsouls.gorillas

import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.NpcImpactListener
import org.rsmod.api.combat.NpcTargeting
import org.rsmod.api.combat.commons.npc.combatDefaultRetaliateAp
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.queues
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.opPlayer2
import org.rsmod.api.player.hit.modifier.PlayerHitModifier
import org.rsmod.api.player.hit.queueImpactHit
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

typealias gorilla_npcs = GorillaNpcs

typealias gorilla_seqs = GorillaSeqs

typealias gorilla_spotanims = GorillaSpotanims

object GorillaNpcs : NpcReferences() {
    /**
     * The two colours of demonic gorilla, one id for each protection prayer (melee/ranged/magic).
     */
    val demon_1_melee = find("mm2_demon_gorilla_1_melee")
    val demon_1_ranged = find("mm2_demon_gorilla_1_ranged")
    val demon_1_magic = find("mm2_demon_gorilla_1_magic")
    val demon_2_melee = find("mm2_demon_gorilla_2_melee")
    val demon_2_ranged = find("mm2_demon_gorilla_2_ranged")
    val demon_2_magic = find("mm2_demon_gorilla_2_magic")

    /** The level 141 tortured gorillas of the cavern: they change style but never pray. */
    val tortured_1 = find("mm2_tortured_gorilla_1")
    val tortured_2 = find("mm2_tortured_gorilla_2")
}

object GorillaSeqs : SeqReferences() {
    val punch = find("demonic_gorilla_punch")
    val range = find("demonic_gorilla_range")
    val magic = find("demonic_gorilla_magic")

    /** The chest beat: the boulder, and each change of prayer. */
    val smash_chest = find("demonic_gorilla_smash_chest")
    val defend = find("demonic_gorilla_defend")
    val death = find("demonic_gorilla_death")
}

object GorillaSpotanims : SpotanimReferences() {
    val stone = find("mm2_gorilla_stone")
    val stone_splat = find("mm2_gorilla_stonesplat")
    val spell = find("mm2_gorilla_spell")
    val spell_splat = find("mm2_gorilla_spellsplat")
    val boulder_splash = find("castlewars_catapult_splash")
}

enum class GorillaStyle {
    Melee,
    Ranged,
    Magic;

    companion object {
        fun of(type: HitType): GorillaStyle? =
            when (type) {
                HitType.Melee -> Melee
                HitType.Ranged -> Ranged
                HitType.Magic -> Magic
                HitType.Typeless -> null
            }
    }
}

/** One gorilla's fight: its style, missed hits in that style, and damage taken off-prayer. */
class GorillaState(var style: GorillaStyle, val tortured: Boolean) {
    var misses = 0
    var offPrayerHits = 0
    var offPrayerDamage = 0
}

/**
 * The Crash Site Cavern's demonic and tortured gorillas (OSRS Wiki, tsps
 * `docs/demonic-gorillas.md`).
 * - They attack every 5 ticks in one style at a time (melee, ranged or magic), starting at random.
 *   After three missed hits in that style (tortured gorillas: four) they shout "Rhaaaaaaa!" and
 *   change to one of the other two. A miss is a hit that does no damage, prayed against or not.
 * - A demonic gorilla protects against one style, shown by which of its three ids it is (the cache
 *   draws the overhead icon). Hits in that style do nothing. After four damaging hits and 70 damage
 *   in the other styles it protects against the style of the hit that took it there, and beats its
 *   chest.
 * - In ranged or magic, one attack in five is a boulder instead: it beats its chest and a rock
 *   lands 5 ticks later on the target's tile, taking a third of the current hitpoints of each
 *   player still there.
 *
 * Combat mastery passive 6 (prayer penetration) lets 60% of a prayed-against hit through.
 *
 * Not built: Verac's set and the ancient mace / dragon sword specials piercing the prayer (the
 * engine does not mark prayer-piercing hits), the anti-safespot style change, the cavern's
 * aggression rule and its multi-way edges. Ranged and magic reach (7), the boulder's frequency (1
 * in 5) and the tortured gorillas' max hit (14) are guesses.
 */
class DemonicGorillas
@Inject
constructor(
    private val attacks: NpcAttacks,
    private val targeting: NpcTargeting,
    private val interactions: AiPlayerInteractions,
    private val npcTypes: NpcTypeList,
    private val worldRepo: WorldRepository,
    private val random: GameRandom,
    private val masteries: CombatMasteryEffects,
    private val players: PlayerList,
) : PluginScript() {
    private val states = WeakHashMap<Npc, GorillaState>()

    override fun ScriptContext.startup() {
        for (type in ALL) {
            onAiApPlayer2(type) { fight(it.target) }
            onAiOpPlayer2(type) { fight(it.target) }
            // They shoot from where they stand, and walk up only to punch.
            onNpcQueue(type, queues.com_retaliate_player) {
                npc.combatDefaultRetaliateAp(interactions)
            }
        }
        onEvent<NpcHitEvents.ModifyAny> {
            if (isDemonic(npc) && blocks(npc, hit.type)) {
                // Combat mastery passive 6: that share of the damage gets through the prayer.
                hit.damage = hit.damage * penetration(source) / 100
            }
        }
        onEvent<NpcHitEvents.Landing> {
            if (!isDemonic(npc)) {
                return@onEvent
            }
            if (blocks(npc, hit.type)) {
                // Already cut down when queued; this catches a hit in flight as it switched prayer.
                val source = if (hit.isFromPlayer) hit.resolvePlayerSource(players) else null
                if (penetration(source) == 0) {
                    damage = 0
                }
            } else {
                countOffPrayer(npc, hit.type, damage)
            }
        }
    }

    private fun penetration(source: Player?): Int = source?.let(masteries::prayerPenetration) ?: 0

    private fun isDemonic(npc: Npc): Boolean = DEMONIC.any { it.id == npc.visType.id }

    private fun stateOf(npc: Npc): GorillaState =
        states.getOrPut(npc) {
            val tortured = TORTURED.any { it.id == npc.visType.id }
            GorillaState(GorillaStyle.entries[random.of(GorillaStyle.entries.size)], tortured)
        }

    /** The style a demonic gorilla protects against, which its id says. */
    private fun protecting(npc: Npc): GorillaStyle? {
        val id = npc.visType.id
        for (family in FAMILIES) {
            val index = family.indexOfFirst { it.id == id }
            if (index >= 0) {
                return GorillaStyle.entries[index]
            }
        }
        return null
    }

    private fun blocks(npc: Npc, type: HitType): Boolean {
        val style = GorillaStyle.of(type) ?: return false
        return style == protecting(npc)
    }

    /** Damage dealt in styles it is not praying against adds up; at the threshold it switches. */
    private fun countOffPrayer(npc: Npc, type: HitType, damage: Int) {
        val style = GorillaStyle.of(type) ?: return
        if (damage <= 0) {
            return
        }
        val state = stateOf(npc)
        state.offPrayerHits++
        state.offPrayerDamage += damage
        if (
            state.offPrayerHits < PRAYER_SWITCH_HITS || state.offPrayerDamage < PRAYER_SWITCH_DAMAGE
        ) {
            return
        }
        state.offPrayerHits = 0
        state.offPrayerDamage = 0
        val id = npc.visType.id
        val family = FAMILIES.first { f -> f.any { it.id == id } }
        npc.transmog(npcTypes[family[style.ordinal]], Int.MAX_VALUE)
        npc.anim(gorilla_seqs.smash_chest)
    }

    private fun StandardNpcAccess.fight(target: Player) {
        if (!target.isValidTarget() || actionDelay > mapClock) {
            return
        }
        val state = stateOf(npc)
        if (state.style == GorillaStyle.Melee && npc.coords.chebyshevDistance(target.coords) > 1) {
            // Only a punch needs it next to the player: walk up, and the op trigger attacks.
            npc.opPlayer2(target, interactions)
            return
        }
        actionDelay = mapClock + ATTACK_RATE
        if (state.style != GorillaStyle.Melee && !state.tortured && random.of(BOULDER_ODDS) == 0) {
            boulder(npc, target)
            return
        }
        val attack =
            when (state.style) {
                GorillaStyle.Melee -> MELEE
                GorillaStyle.Ranged -> RANGED
                GorillaStyle.Magic -> MAGIC
            }
        val style = state.style
        val onImpact = NpcImpactListener { _, hit ->
            if (hit.damage == 0) {
                countMiss(npc, state, style)
            }
        }
        attacks.attack(
            npc,
            target,
            if (state.tortured) attack.tortured() else attack,
            onImpact = onImpact,
        )
    }

    /** Three missed hits (tortured: four) in the style it is using, and it changes to another. */
    private fun countMiss(npc: Npc, state: GorillaState, style: GorillaStyle) {
        if (style != state.style) {
            return
        }
        state.misses++
        val limit = if (state.tortured) TORTURED_MISSES else MISSES_PER_SWITCH
        if (state.misses < limit) {
            return
        }
        val others = GorillaStyle.entries.filter { it != state.style }
        state.style = others[random.of(others.size)]
        state.misses = 0
        npc.say(STYLE_SHOUT)
    }

    /** It beats its chest and a rock falls on the target's tile 5 ticks later. */
    private fun boulder(npc: Npc, target: Player) {
        npc.anim(gorilla_seqs.smash_chest)
        val tile = target.coords
        val victims = targeting.inRange(npc).filter { it.coords == tile }.ifEmpty { listOf(target) }
        val landing = PlayerHitModifier { player ->
            // Only whoever is still on the tile when it lands, for a third of their hitpoints.
            damage = if (player.coords == tile) player.hitpoints / 3 else 0
        }
        for (victim in victims) {
            victim.queueImpactHit(
                npc,
                BOULDER_TICKS,
                HitType.Typeless,
                victim.hitpoints / 3,
                modifier = landing,
            )
        }
        worldRepo.spotanimMap(
            gorilla_spotanims.boulder_splash,
            tile,
            height = 10,
            delay = BOULDER_TICKS * 30,
        )
    }

    private fun NpcAttack.tortured(): NpcAttack = copy(maxHit = TORTURED_MAX)

    companion object {
        const val ATTACK_RATE = 5
        const val MAX_HIT = 31
        const val TORTURED_MAX = 14
        const val MISSES_PER_SWITCH = 3
        const val TORTURED_MISSES = 4
        const val PRAYER_SWITCH_HITS = 4
        const val PRAYER_SWITCH_DAMAGE = 70
        const val BOULDER_ODDS = 5
        const val BOULDER_TICKS = 5
        const val REACH = 7
        const val STYLE_SHOUT = "Rhaaaaaaa!"

        /** Each colour's three ids, in the order melee, ranged, magic. */
        val FAMILIES =
            listOf(
                listOf(
                    gorilla_npcs.demon_1_melee,
                    gorilla_npcs.demon_1_ranged,
                    gorilla_npcs.demon_1_magic,
                ),
                listOf(
                    gorilla_npcs.demon_2_melee,
                    gorilla_npcs.demon_2_ranged,
                    gorilla_npcs.demon_2_magic,
                ),
            )
        val DEMONIC = FAMILIES.flatten()
        val TORTURED = listOf(gorilla_npcs.tortured_1, gorilla_npcs.tortured_2)
        val ALL = DEMONIC + TORTURED

        val MELEE =
            NpcAttack(style = NpcAttackStyle.Melee, anim = gorilla_seqs.punch, maxHit = MAX_HIT)
        val RANGED =
            NpcAttack(
                style = NpcAttackStyle.Ranged,
                anim = gorilla_seqs.range,
                projectile = gorilla_spotanims.stone,
                projanim = projanims.arrow,
                impactSpot = gorilla_spotanims.stone_splat,
                maxHit = MAX_HIT,
            )
        val MAGIC =
            NpcAttack(
                style = NpcAttackStyle.Magic,
                anim = gorilla_seqs.magic,
                projectile = gorilla_spotanims.spell,
                projanim = projanims.magic_spell,
                impactSpot = gorilla_spotanims.spell_splat,
                maxHit = MAX_HIT,
            )
    }
}

/**
 * The gorillas shoot from [DemonicGorillas.REACH] tiles and punch only when next to the player, and
 * have their own block and death animations (the cache names them for no npc). Needs `packCache`.
 */
internal object GorillaNpcEdits : NpcEditor() {
    init {
        for (type in DemonicGorillas.ALL) {
            edit(type) {
                attackRange = DemonicGorillas.REACH
                param[params.attack_anim] = gorilla_seqs.punch
                param[params.defend_anim] = gorilla_seqs.defend
                param[params.death_anim] = gorilla_seqs.death
            }
        }
    }
}
