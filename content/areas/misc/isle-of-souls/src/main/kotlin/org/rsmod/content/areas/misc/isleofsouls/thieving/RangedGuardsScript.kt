package org.rsmod.content.areas.misc.isleofsouls.thieving

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcAttack
import org.rsmod.api.combat.NpcAttackStyle
import org.rsmod.api.combat.NpcAttacks
import org.rsmod.api.combat.commons.npc.attackRate
import org.rsmod.api.combat.commons.npc.combatDefaultRetaliateAp
import org.rsmod.api.config.refs.projanims
import org.rsmod.api.config.refs.queues
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.player.isValidTarget
import org.rsmod.api.script.onAiApPlayer2
import org.rsmod.api.script.onAiOpPlayer2
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.game.entity.Player
import org.rsmod.game.type.npc.NpcType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Falador guards that carry a bow or crossbow shoot instead of punching. Which ones do was read
 * from the cache: `fai_falador_guard2` (and its female form) stands with the crossbow ready anim
 * and wears the crossbow model, and guards 4, 5 and 6 wear the longbow model. The others carry a
 * sword or battleaxe and keep the standard melee fight.
 *
 * Damage, accuracy and attack speed are the guards' own cache stats (Ranged 26, a max hit of about
 * 3) through the standard formulas. The anims and projectiles are the player crossbow and longbow
 *    ones, a guess to check in a client.
 *
 * A struck guard fights back from where it stands (the npc's ap mode) instead of the standard
 * retaliation, which walks up next to the attacker first. How far it shoots is its `attackRange`.
 */
class RangedGuardsScript
@Inject
constructor(private val attacks: NpcAttacks, private val interactions: AiPlayerInteractions) :
    PluginScript() {
    override fun ScriptContext.startup() {
        for ((type, attack) in RangedGuards.attacks) {
            onAiOpPlayer2(type) { shoot(attack, it.target) }
            onAiApPlayer2(type) { shoot(attack, it.target) }
            onNpcQueue(type, queues.com_retaliate_player) {
                npc.combatDefaultRetaliateAp(interactions)
            }
        }
    }

    private fun StandardNpcAccess.shoot(attack: NpcAttack, target: Player) {
        if (!target.isValidTarget() || actionDelay > mapClock) {
            return
        }
        attacks.attack(npc, target, attack)
        actionDelay = mapClock + npc.attackRate()
    }
}

object RangedGuards {
    /**
     * How far a guard shoots from, in tiles. Needs `packCache`; until then they shoot point blank.
     */
    const val ATTACK_RANGE = 7

    private val crossbow =
        NpcAttack(
            style = NpcAttackStyle.Ranged,
            anim = RangedGuardSeqs.crossbow,
            projectile = RangedGuardSpotanims.bolt,
            projanim = projanims.bolt,
        )

    private val longbow =
        NpcAttack(
            style = NpcAttackStyle.Ranged,
            anim = RangedGuardSeqs.longbow,
            castSpot = RangedGuardSpotanims.arrow_launch,
            castHeight = ARROW_LAUNCH_HEIGHT,
            projectile = RangedGuardSpotanims.arrow,
            projanim = projanims.arrow,
        )

    val attacks: List<Pair<NpcType, NpcAttack>> =
        listOf(
            RangedGuardNpcs.crossbow_guard to crossbow,
            RangedGuardNpcs.crossbow_guard_f to crossbow,
            RangedGuardNpcs.longbow_guard_1 to longbow,
            RangedGuardNpcs.longbow_guard_2 to longbow,
            RangedGuardNpcs.longbow_guard_3 to longbow,
        )

    private const val ARROW_LAUNCH_HEIGHT = 96
}

object RangedGuardNpcs : NpcReferences() {
    val crossbow_guard = find("fai_falador_guard2")
    val crossbow_guard_f = find("fai_falador_guard2_f")
    val longbow_guard_1 = find("fai_falador_guard4")
    val longbow_guard_2 = find("fai_falador_guard5")
    val longbow_guard_3 = find("fai_falador_guard6")
}

object RangedGuardSeqs : SeqReferences() {
    val crossbow = find("xbows_human_fire_and_reload")
    val longbow = find("human_bow")
}

object RangedGuardSpotanims : SpotanimReferences() {
    val bolt = find("crossbowbolt_travel")
    val arrow = find("iron_arrow_travel")
    val arrow_launch = find("iron_arrow_launch")
}

/** Lets the bow and crossbow guards shoot from a distance. Needs `packCache`. */
internal object RangedGuardNpcEdits : NpcEditor() {
    init {
        for ((type, _) in RangedGuards.attacks) {
            edit(type) { attackRange = RangedGuards.ATTACK_RANGE }
        }
    }
}
