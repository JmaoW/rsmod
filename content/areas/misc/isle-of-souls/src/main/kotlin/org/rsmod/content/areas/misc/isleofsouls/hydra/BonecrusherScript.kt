package org.rsmod.content.areas.misc.isleofsouls.hydra

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statAdvance
import org.rsmod.api.player.stat.statHeal
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeld5
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.script.onOpWorn3
import org.rsmod.api.script.onOpWorn4
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.api.type.builders.varobjbit.VarObjBitBuilder
import org.rsmod.content.skills.prayer.configs.PrayerBones
import org.rsmod.content.skills.prayer.scripts.Burying
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

typealias bonecrusher_varobjs = BonecrusherVarObjs

/** Set when "Activity" has turned a bonecrusher (or its necklace) off. */
object BonecrusherVarObjs : VarObjBitBuilder() {
    val inactive =
        build("bonecrusher_inactive") {
            startBit = 0
            endBit = 0
        }
}

/**
 * The bonecrusher and the bonecrusher necklace (OSRS Wiki for each; tsps captures for the
 * bonecrusher's lines).
 * - A bonecrusher in the inventory, or a bonecrusher necklace worn, crushes the bones a kill gives
 *   its owner as the loot lands, for half the bones' burying experience (the full amount needs the
 *   elite Morytania Diary, which the isle does not have). Bones that drop noted are left alone.
 * - The necklace worn, and a dragonbone necklace worn, also give back each bone's Prayer restore
 *   ([RESTORE]), from crushing and from burying.
 * - "Activity" turns either off and on again; "Check" tells which it is.
 * - The necklace is a bonecrusher, a dragonbone necklace and a hydra tail, combined with no level
 *   after the Wiki's question, and "Dismantle" gives the three back.
 *
 * On the isle the bonecrusher needs no charges: the Slayer shop sells it ready to use (the real one
 * is a Morytania Diary reward charged with ectotokens), so "Check" leaves the count out and
 * "Uncharge" has nothing to take out.
 */
class BonecrusherScript @Inject constructor(private val xpMods: XpModifiers) : PluginScript() {
    override fun ScriptContext.startup() {
        onOpHeld2(hydra_objs.bonecrusher) { mes(status(inv[it.slot])) }
        onOpHeld3(hydra_objs.bonecrusher) { toggle(inv, it.slot) }
        onOpHeld4(hydra_objs.bonecrusher) { mes(NO_CHARGES) }

        onOpHeld3(hydra_objs.bonecrusher_necklace) { toggle(inv, it.slot) }
        onOpHeld4(hydra_objs.bonecrusher_necklace) { mes(status(inv[it.slot])) }
        onOpHeld5(hydra_objs.bonecrusher_necklace) { dismantle(it.slot) }
        onOpWorn2(hydra_objs.bonecrusher_necklace) { mes(status(player.worn[it.slot])) }
        onOpWorn3(hydra_objs.bonecrusher_necklace) { toggle(player.worn, it.slot) }
        onOpWorn4(hydra_objs.bonecrusher_necklace) { mes(NO_CHARGES) }

        for (i in NECKLACE_PARTS.indices) {
            for (j in i + 1 until NECKLACE_PARTS.size) {
                onOpHeldU(NECKLACE_PARTS[i], NECKLACE_PARTS[j]) { combine() }
            }
        }

        onEvent<NpcDropEvents.Claim> { crush(hero, drops) }
        onEvent<Burying.BoneBuried> { restore(player, bone, 1) }
    }

    private fun ProtectedAccess.toggle(inventory: Inventory, slot: Int) {
        val obj = inventory[slot] ?: return
        val on = !active(obj)
        inventory[slot] =
            obj.copy(vars = obj.vars.withBits(bonecrusher_varobjs.inactive.bits, if (on) 0 else 1))
        mes(if (on) ACTIVE else INACTIVE)
    }

    private suspend fun ProtectedAccess.combine() {
        if (NECKLACE_PARTS.any { it !in inv }) {
            return
        }
        var yes = false
        startDialogue { yes = choice2("Yes.", true, "No.", false, title = COMBINE_CONFIRM) }
        if (!yes || NECKLACE_PARTS.any { it !in inv }) {
            return
        }
        for (part in NECKLACE_PARTS) {
            invDel(inv, part, 1)
        }
        invAdd(inv, hydra_objs.bonecrusher_necklace, 1)
        startDialogue { objbox(hydra_objs.bonecrusher_necklace, COMBINE_DONE) }
    }

    private suspend fun ProtectedAccess.dismantle(slot: Int) {
        var yes = false
        startDialogue { yes = choice2("Yes.", true, "No.", false, title = DISMANTLE_CONFIRM) }
        if (!yes || !inv[slot].isType(hydra_objs.bonecrusher_necklace)) {
            return
        }
        if (inv.freeSpace() < 2) {
            mes("You need two free inventory spaces to dismantle the necklace.")
            return
        }
        inv[slot] = InvObj(hydra_objs.bonecrusher)
        invAdd(inv, hydra_objs.dragonbone_necklace, 1)
        invAdd(inv, hydra_objs.hydra_tail, 1)
        mes(DISMANTLE_DONE)
    }

    /** Takes the bones out of [drops] that [hero]'s bonecrusher crushes. */
    private fun crush(hero: Player, drops: MutableList<org.rsmod.api.drops.DropResult>) {
        if (!crushes(hero)) {
            return
        }
        val iterator = drops.listIterator()
        while (iterator.hasNext()) {
            val drop = iterator.next()
            val bone = PrayerBones.forObj(drop.obj) ?: continue
            val xp = bone.xp * CRUSH_XP * drop.count * xpMods.get(hero, stats.prayer)
            hero.statAdvance(stats.prayer, xp)
            restore(hero, drop.obj, drop.count)
            iterator.remove()
        }
    }

    private fun crushes(player: Player): Boolean {
        val necklace = player.worn[Wearpos.Front.slot]
        if (necklace.isType(hydra_objs.bonecrusher_necklace) && active(necklace)) {
            return true
        }
        return player.inv.any { it.isType(hydra_objs.bonecrusher) && active(it) }
    }

    /** A worn dragonbone or bonecrusher necklace gives back [bone]'s restore, [count] times. */
    private fun restore(player: Player, bone: ObjType, count: Int) {
        val necklace = player.worn[Wearpos.Front.slot] ?: return
        val restores =
            necklace.isType(hydra_objs.dragonbone_necklace) ||
                (necklace.isType(hydra_objs.bonecrusher_necklace) && active(necklace))
        if (!restores) {
            return
        }
        val points = RESTORE[bone.internalName] ?: return
        player.statHeal(stats.prayer, points * count, 0)
    }

    companion object {
        /** The share of a bone's burying experience a crushed bone gives (no Morytania Diary). */
        const val CRUSH_XP = 0.5

        const val ACTIVE = "The bonecrusher is active and ready to crush bones."
        const val INACTIVE = "The bonecrusher has been deactivated, and will not crush bones now."
        const val NO_CHARGES =
            "The bonecrusher needs no charges here: there is nothing to take out."

        const val COMBINE_CONFIRM =
            "Are you sure you wish to combine the Hydra Tail, Dragonbone Necklace, and the " +
                "Bonecrusher"
        const val COMBINE_DONE =
            "You successfully combine the Hydra Tail, Dragonbone Necklace, and the Bonecrusher " +
                "into the Bonecrusher Necklace."
        const val DISMANTLE_CONFIRM =
            "Are you sure you wish to dismantle your Bonecrusher Necklace into a Hydra Tail, " +
                "Dragonbone Necklace and Bonecrusher?"
        /** A guess: the Wiki has the question but not the line after it. */
        const val DISMANTLE_DONE = "You dismantle the Bonecrusher Necklace."

        /** The Prayer points each bone gives back with the necklace (Wiki, Dragonbone necklace). */
        val RESTORE: Map<String, Int> =
            mapOf(
                "bones" to 1,
                "bones_burnt" to 1,
                "wolf_bones" to 1,
                "bat_bones" to 1,
                "big_bones" to 2,
                "zogre_bones" to 2,
                "babydragon_bones" to 3,
                "wyrm_bones" to 3,
                "dragon_bones" to 4,
                "wyvern_bones" to 4,
                "drake_bones" to 4,
                "zogre_ancestral_bones_fayg" to 4,
                "lava_dragon_bones" to 4,
                "zogre_ancestral_bones_raurg" to 4,
                "hydra_bones" to 4,
                "dagannoth_king_bones" to 4,
                "zogre_ancestral_bones_ourg" to 5,
                "dragon_bones_superior" to 5,
            )

        val NECKLACE_PARTS: List<ObjType> by lazy {
            listOf(hydra_objs.bonecrusher, hydra_objs.dragonbone_necklace, hydra_objs.hydra_tail)
        }

        fun active(obj: InvObj?): Boolean =
            obj != null && obj.vars.getBits(bonecrusher_varobjs.inactive.bits) == 0

        fun status(obj: InvObj?): String = if (active(obj)) ACTIVE else INACTIVE
    }
}
