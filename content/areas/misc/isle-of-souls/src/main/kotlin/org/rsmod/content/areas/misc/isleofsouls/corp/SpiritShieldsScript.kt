package org.rsmod.content.areas.misc.isleofsouls.corp

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.smithing.scripts.Smithing
import org.rsmod.game.inv.isType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Making the spirit shields (OSRS Wiki, "Blessed spirit shield" and the sigils' pages):
 * - A holy elixir used on a spirit shield (either way round) blesses it. It needs [BLESS_PRAYER]
 *   Prayer, which cannot be boosted. "The spirit shield glows an eerie holy glow." (transcript).
 * - A sigil used on an anvil, with a hammer and a blessed spirit shield in the inventory, attaches
 *   it: [ATTACH_PRAYER] Prayer (not boostable) and [ATTACH_SMITHING] Smithing (boostable), for
 *   [ATTACH_XP] Smithing experience. The arcane, spectral and elysian sigils make the arcane,
 *   spectral and elysian spirit shields.
 *
 * The sigil's and the level messages are estimates (no transcript). Abbot Langley's paid service is
 * not built. The shields' passives: the elysian's is in the combat formulas (and [CorpAttacks] for
 * the Beast's fixed hits); the spectral's halves the Beast's prayer drain.
 */
class SpiritShieldsScript
@Inject
constructor(private val locTypes: LocTypeList, private val xpMods: XpModifiers) : PluginScript() {
    override fun ScriptContext.startup() {
        onOpHeldU(corp_objs.holy_elixir, corp_objs.spirit_shield) {
            bless(it.firstSlot, it.secondSlot)
        }

        for (type in locTypes.values) {
            if (!Smithing.isAnvil(type)) {
                continue
            }
            for ((sigil, shield) in SIGILS) {
                onOpLocU(type, sigil) { attach(sigil, shield) }
            }
        }
    }

    private suspend fun ProtectedAccess.bless(elixirSlot: Int, shieldSlot: Int) {
        if (player.statBase(stats.prayer) < BLESS_PRAYER) {
            mes("You need a Prayer level of $BLESS_PRAYER to bless the spirit shield.")
            return
        }
        val elixir = inv[elixirSlot]
        val shield = inv[shieldSlot]
        if (
            elixir == null ||
                shield == null ||
                !elixir.isType(corp_objs.holy_elixir) ||
                !shield.isType(corp_objs.spirit_shield)
        ) {
            return
        }
        invDel(inv, corp_objs.holy_elixir, 1, slot = elixirSlot)
        invDel(inv, corp_objs.spirit_shield, 1, slot = shieldSlot)
        invAdd(inv, corp_objs.blessed_spirit_shield, 1, slot = shieldSlot)
        objbox(corp_objs.blessed_spirit_shield, "The spirit shield glows an eerie holy glow.")
    }

    private suspend fun ProtectedAccess.attach(sigil: ObjType, result: ObjType) {
        if (corp_objs.blessed_spirit_shield !in inv) {
            mes("You need a blessed spirit shield to attach the sigil to.")
            return
        }
        if (corp_objs.hammer !in inv) {
            mes("You need a hammer to attach the sigil.")
            return
        }
        if (
            player.statBase(stats.prayer) < ATTACH_PRAYER ||
                player.stat(stats.smithing) < ATTACH_SMITHING
        ) {
            mes("You need $ATTACH_PRAYER Prayer and $ATTACH_SMITHING Smithing to attach the sigil.")
            return
        }
        val shieldSlot = inv.indexOfFirst { it?.isType(corp_objs.blessed_spirit_shield) == true }
        if (shieldSlot < 0 || invDel(inv, sigil, 1).failure) {
            return
        }
        invDel(inv, corp_objs.blessed_spirit_shield, 1, slot = shieldSlot)
        invAdd(inv, result, 1, slot = shieldSlot)
        statAdvance(stats.smithing, ATTACH_XP * xpMods.get(player, stats.smithing))
        objbox(result, "You attach the sigil to the blessed spirit shield.")
    }

    companion object {
        const val BLESS_PRAYER = 85
        const val ATTACH_PRAYER = 90
        const val ATTACH_SMITHING = 85
        const val ATTACH_XP = 1800.0

        /** Each sigil and the shield it makes. */
        val SIGILS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                corp_objs.arcane_sigil to corp_objs.arcane_spirit_shield,
                corp_objs.spectral_sigil to corp_objs.spectral_spirit_shield,
                corp_objs.elysian_sigil to corp_objs.elysian_spirit_shield,
            )
        }
    }
}
