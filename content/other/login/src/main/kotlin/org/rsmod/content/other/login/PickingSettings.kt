package org.rsmod.content.other.login

import org.rsmod.api.config.refs.varbits
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.game.entity.Player
import org.rsmod.game.type.varbit.VarBitType

/**
 * The all-settings "Ammo-picking behaviour" (305, `take_ammo_toggle`) and "Rune-picking behaviour"
 * (306, `take_runes_toggle`) toggles.
 *
 * The client flips both with a client-side `set_varbit` that never reaches the server. The patched
 * `[proc,settings_clicked_toggle]` (isle-of-souls `LevelUpScripts`) reports the new value as the
 * `pickammo <value>` / `pickrunes <value>` commands, and [store] keeps it.
 *
 * Both are off in vanilla; here a character that never had them gets both on, once. Bit 30 of their
 * varp (`xbows_pouch_number1`, 1598: bits 0-27 are the bolt pouch counts, 28 ammo, 29 runes), which
 * no varbit reads, marks that this was done, so a player who turns either off keeps it off.
 */
object PickingSettings {
    private const val DEFAULTS_GIVEN = 1 shl 30

    val ammo: VarBitType
        get() = varbits.take_ammo_toggle

    val runes: VarBitType
        get() = varbits.take_runes_toggle

    /** Gives [player] both toggles on if they never had them. Run at login, before vars go out. */
    fun applyDefaults(player: Player) {
        val varp = runes.baseVar
        if (player.vars[varp] and DEFAULTS_GIVEN != 0) {
            return
        }
        VarPlayerIntMapSetter.set(player, ammo, 1)
        VarPlayerIntMapSetter.set(player, runes, 1)
        VarPlayerIntMapSetter.set(player, varp, player.vars[varp] or DEFAULTS_GIVEN)
    }

    /** Keeps the value the client reported for [varbit]: 1 on, anything else off. */
    fun store(player: Player, varbit: VarBitType, reported: Int) {
        VarPlayerIntMapSetter.set(player, varbit, if (reported == 1) 1 else 0)
    }
}
