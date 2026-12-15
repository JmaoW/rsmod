package org.rsmod.content.other.special.attacks.magic

import jakarta.inject.Inject
import org.rsmod.api.player.righthand
import org.rsmod.api.script.onEvent
import org.rsmod.api.spells.events.SpellHit
import org.rsmod.content.other.special.attacks.ranged.ToxicBlowpipeAmmo
import org.rsmod.content.other.special.attacks.support.SpecialDots
import org.rsmod.game.inv.isType
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The trident of the swamp's venom on spells cast by hand (OSRS Wiki, "Trident of the swamp"): a
 * successful hit of any combat spell cast while wielding a charged swamp trident (normal or
 * enhanced) envenoms the target one time in four, or always against a monster when a serpentine
 * helm is worn (the blowpipe's rule, [ToxicBlowpipeAmmo.rollVenom]). It uses up no charges, but the
 * trident must hold at least one. The built-in spell's own venom is in [TridentWeapons].
 */
class TridentVenom
@Inject
constructor(
    private val dots: SpecialDots,
    private val blowpipeAmmo: ToxicBlowpipeAmmo,
    private val worldQueues: WorldQueueList,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<SpellHit> { venomFromSpell(this) }
    }

    private fun venomFromSpell(hit: SpellHit) {
        val player = hit.player
        val weapon = player.righthand ?: return
        val swamp = TridentForm.all.any { it.swamp && weapon.isType(it.charged) }
        if (!swamp || TridentForm.charges(weapon) <= 0) {
            return
        }
        if (!blowpipeAmmo.rollVenom(player, hit.target)) {
            return
        }
        val target = hit.target
        worldQueues.add(hit.hitDelay) { dots.venom(target, player) }
    }
}
