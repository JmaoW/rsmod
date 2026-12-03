package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.config.refs.synths
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.script.onOpWorn3
import org.rsmod.content.areas.misc.isleofsouls.dungeons.DungeonEntered
import org.rsmod.content.skills.magic.utility.configs.utility_seqs
import org.rsmod.content.skills.magic.utility.configs.utility_spotanims
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The three tier 3 teleport relics (Clue Compass, Bank Heist and Fairy's Flight), reworked for the
 * isle: each item's "Teleport" opens a list of places ([TeleportRelicPlaces] says which) and
 * "Last-destination" goes straight back to the last one picked. Both work from the pack and worn.
 *
 * The user's rules (2026-12-02): the items work anywhere (in combat, in the Wilderness, inside
 * instances), cost nothing and have no cooldown, and teleport like a normal spell: the standard
 * spellbook's animation and the same 3 ticks. A place that needs a level or an item to walk into
 * still needs it (the Mining Guild, Mor Ul Rek's inner city).
 */
class LeagueTeleportRelics
@Inject
constructor(
    private val tools: LeagueRelicTools,
    private val places: TeleportRelicPlaces,
    private val objTypes: ObjTypeList,
) : PluginScript() {
    override fun ScriptContext.startup() {
        for (relic in TeleportRelic.entries) {
            onOpHeld1(relic.item) { choose(relic) }
            onOpHeld3(relic.item) { lastDestination(relic) }
            onOpWorn2(relic.item) { choose(relic) }
            onOpWorn3(relic.item) { lastDestination(relic) }
        }
    }

    private fun ProtectedAccess.allowed(relic: TeleportRelic): Boolean {
        if (tools.isChosen(player, relic.relic)) {
            return true
        }
        val relicName = RelicData.names[relic.relic.tier][relic.relic.option - 1]
        mes("Only someone with the $relicName relic can use the ${itemName(relic)}.")
        return false
    }

    private fun itemName(relic: TeleportRelic): String = objTypes[relic.item].name

    private suspend fun ProtectedAccess.choose(relic: TeleportRelic) {
        if (!allowed(relic)) {
            return
        }
        val groups = places.groups(relic)
        val group =
            if (groups.size == 1) {
                groups.single()
            } else {
                val picked = menu(itemName(relic), hotkeys = true, groups.map { it.title })
                groups.getOrNull(picked) ?: return
            }
        val title = if (groups.size == 1) itemName(relic) else group.title
        val picked = menu(title, hotkeys = true, group.places.map { it.name })
        val place = group.places.getOrNull(picked) ?: return
        // The menu only closes at the end of the tick. Close it now, or the teleport's delay would
        // see the main modal change under it and end the script.
        ifClose()
        teleport(relic, place)
    }

    private suspend fun ProtectedAccess.lastDestination(relic: TeleportRelic) {
        if (!allowed(relic)) {
            return
        }
        val place = places.byKeyHash(relic, player.vars[relic.lastPlace])
        if (place == null) {
            mes("The ${itemName(relic)} has not taken you anywhere yet. Choose Teleport first.")
            return
        }
        teleport(relic, place)
    }

    private suspend fun ProtectedAccess.teleport(relic: TeleportRelic, place: RelicPlace) {
        place.refusal(player)?.let { reason ->
            mes(reason)
            return
        }
        VarPlayerIntMapSetter.set(player, relic.lastPlace, place.key.hashCode())
        val dest = places.landing(place)
        anim(utility_seqs.cast_teleport)
        spotanim(utility_spotanims.teleport, height = SPOTANIM_HEIGHT)
        soundSynth(synths.teleport_all)
        beginTeleport(TELEPORT_TICKS)
        delay(TELEPORT_TICKS)
        telejump(dest)
        soundSynth(synths.teleport_reverse)
        anim(utility_seqs.cast_teleport_reverse)
        resetSpotanim()
        place.dungeon?.let { publish(DungeonEntered(player, it)) }
    }

    private companion object {
        /** The standard spellbook's teleports take 3 ticks (`Teleports` in the magic module). */
        const val TELEPORT_TICKS = 3
        const val SPOTANIM_HEIGHT = 92
    }
}
