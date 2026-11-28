package org.rsmod.api.combat.scripts

import jakarta.inject.Inject
import org.rsmod.api.combat.mastery.CombatMasteryEffects
import org.rsmod.api.player.hit.modifier.PlayerHitModifier
import org.rsmod.api.player.hit.modifier.PlayerHitModifiers
import org.rsmod.api.player.stat.PlayerHealModifier
import org.rsmod.api.player.stat.PlayerHealModifiers
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Hooks combat mastery passives into engine code that cannot be injected with
 * [CombatMasteryEffects]:
 * - passive 4 ("Damage taken is reduced by 15%") for hits that come from other players. Npc hits
 *   already get it where npc damage is rolled (`NpcAttacks`, `NvPCombat`), so this modifier only
 *   touches hits from players, to avoid reducing an npc's hit twice. It runs after the target's
 *   protection prayer, as every [PlayerHitModifiers] entry does; hits queued with no modifier at
 *   all (attacks that ignore protection prayers) skip it.
 * - passive 2 ("Healing from all sources is increased by 20%") for the heals that go through
 *   [PlayerHealModifiers] (the Redemption prayer).
 */
public class MasteryHooksScript @Inject constructor(private val masteries: CombatMasteryEffects) :
    PluginScript() {
    override fun ScriptContext.startup() {
        PlayerHitModifiers.register(DAMAGE_KEY, damageReduction)
        PlayerHealModifiers.register(HEAL_KEY, healBonus)
    }

    private val damageReduction = PlayerHitModifier { target ->
        if (isFromPlayer) {
            damage = masteries.reduceDamageTaken(target, damage)
        }
    }

    private val healBonus = PlayerHealModifier { player, heal ->
        masteries.healAmount(player, heal)
    }

    private companion object {
        const val DAMAGE_KEY = "combat_mastery_pvp_damage_reduction"
        const val HEAL_KEY = "combat_mastery_heal_bonus"
    }
}
