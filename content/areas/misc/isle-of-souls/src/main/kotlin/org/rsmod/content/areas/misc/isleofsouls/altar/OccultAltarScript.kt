package org.rsmod.content.areas.misc.isleofsouls.altar

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.magic.Spellbook
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLoc3
import org.rsmod.api.script.onOpLoc4
import org.rsmod.api.script.onOpLoc5
import org.rsmod.api.type.editors.loc.LocEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

object OccultAltarLocs : LocReferences() {
    /**
     * The Altar of the Occult from the cache's `osb5` set. It is the only one of the altar's locs
     * that carries the idle animation (the player-owned-house ones are multi-locs whose children
     * are still), and it has the altar's model but no name options, which [OccultAltarEdits] gives
     * it.
     */
    val occult_altar = find("osb5_altar_occult")
}

internal object OccultAltarSeqs : SeqReferences() {
    val pray = find("human_pray")
}

/**
 * Gives the animated Altar of the Occult the options the house altar has: "Venerate" to pick a
 * spellbook from a dialogue, then one option for each spellbook. Needs `packCache`.
 */
internal object OccultAltarEdits : LocEditor() {
    init {
        edit(OccultAltarLocs.occult_altar) {
            op1 = "Venerate"
            op2 = "Standard"
            op3 = "Ancient"
            op4 = "Lunar"
            op5 = "Arceuus"
        }
    }
}

/**
 * The Altar of the Occult south of the Soul Wars lobby. "Venerate" lets the player pick a spellbook
 * from a dialogue and the other options turn the player's spellbook to the one named, for free. It
 * is placed by `map-edits.json`, so the map editor can move it.
 */
class OccultAltarScript @Inject constructor() : PluginScript() {
    override fun ScriptContext.startup() {
        val altar = OccultAltarLocs.occult_altar
        onOpLoc1(altar) { venerate() }
        onOpLoc2(altar) { swapTo(Spellbook.Standard) }
        onOpLoc3(altar) { swapTo(Spellbook.Ancients) }
        onOpLoc4(altar) { swapTo(Spellbook.Lunars) }
        onOpLoc5(altar) { swapTo(Spellbook.Arceuus) }
    }

    private suspend fun ProtectedAccess.venerate() {
        val book =
            choice4(
                "Standard",
                Spellbook.Standard,
                "Ancient Magicks",
                Spellbook.Ancients,
                "Lunar",
                Spellbook.Lunars,
                "Arceuus",
                Spellbook.Arceuus,
                title = "Choose a spellbook",
            )
        swapTo(book)
    }

    private fun ProtectedAccess.swapTo(book: Spellbook) {
        if (player.vars[varbits.spellbook] == book.varValue) {
            mes("You are already using the ${nameOf(book)} spellbook.")
            return
        }
        anim(OccultAltarSeqs.pray)
        VarPlayerIntMapSetter.set(player, varbits.spellbook, book.varValue)
        mes("Your mind clears and you turn to the ${nameOf(book)} spellbook.")
    }

    private fun nameOf(book: Spellbook): String =
        when (book) {
            Spellbook.Standard -> "standard"
            Spellbook.Ancients -> "Ancient Magicks"
            Spellbook.Lunars -> "Lunar"
            Spellbook.Arceuus -> "Arceuus"
        }
}
