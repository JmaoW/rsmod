package org.rsmod.content.skills.prayer.scripts

import jakarta.inject.Inject
import java.util.WeakHashMap
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.player.events.interact.HeldObjEvents
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onPlayerQueueWithArgs
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.prayer.configs.PrayerAsh
import org.rsmod.content.skills.prayer.configs.PrayerAshes
import org.rsmod.content.skills.prayer.configs.PrayerBone
import org.rsmod.content.skills.prayer.configs.PrayerBones
import org.rsmod.content.skills.prayer.configs.PrayerQueues
import org.rsmod.content.skills.prayer.configs.PrayerSeqs
import org.rsmod.content.skills.prayer.configs.PrayerSynths
import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

// TODO:
// - the burying sound (there is no named synth for it in the symbols yet)
// - the bonecrusher and ensouled heads
//
// The bone is used up and the experience given when the option is clicked, and the second chat
// message follows a tick later from a weak queue. A bone cannot be buried again until
// [BURY_INTERVAL] ticks have passed, which is kept in a per-player cooldown rather than by holding
// the player with a delay, so they can walk away or click something else at any time. The wiki
// does not give the interval, so it is a choice, not a copy.
class Burying
@Inject
constructor(private val objTypes: ObjTypeList, private val xpMods: XpModifiers) : PluginScript() {
    /** The cycle each player can next bury a bone. */
    private val ready = WeakHashMap<Player, Int>()

    override fun ScriptContext.startup() {
        for (bone in PrayerBones.all) {
            onOpHeld1(bone.obj) { bury(it, bone) }
        }
        for (ash in PrayerAshes.all) {
            onOpHeld1(ash.obj) { scatter(it, ash) }
        }
        onPlayerQueueWithArgs<String>(PrayerQueues.bury_message) { mes("You bury the ${it.args}.") }
    }

    /**
     * Scattering an ash gives its Prayer experience at once, with no animation delay. It shares the
     * burying cooldown so the two cannot be spammed past each other.
     */
    private fun ProtectedAccess.scatter(event: HeldObjEvents.Op1, ash: PrayerAsh) {
        if (mapClock < (ready[player] ?: Int.MIN_VALUE)) {
            return
        }
        if (invDel(event.inventory, ash.obj, 1, slot = event.slot).failure) {
            return
        }
        ready[player] = mapClock + BURY_INTERVAL

        val xp = ash.xp * xpMods.get(player, stats.prayer)
        statAdvance(stats.prayer, xp)
        publish(AshScattered(player, ash.obj))

        anim(PrayerSeqs.bury)
        soundSynth(PrayerSynths.scatter)
        mes("You scatter the ${objTypes[ash.obj].name.lowercase()}.")
    }

    private fun ProtectedAccess.bury(event: HeldObjEvents.Op1, bone: PrayerBone) {
        if (mapClock < (ready[player] ?: Int.MIN_VALUE)) {
            return
        }
        if (invDel(event.inventory, bone.obj, 1, slot = event.slot).failure) {
            return
        }
        ready[player] = mapClock + BURY_INTERVAL

        val xp = bone.xp * xpMods.get(player, stats.prayer)
        statAdvance(stats.prayer, xp)
        publish(BoneBuried(player, bone.obj))

        val name = objTypes[bone.obj].name.lowercase()
        anim(PrayerSeqs.bury)
        soundSynth(synths.bury_bones)
        mes("You dig a hole in the ground...")
        weakQueue(PrayerQueues.bury_message, 1, name)
    }

    /** Published once a bone has been buried. */
    class BoneBuried(val player: Player, val bone: ObjType) : UnboundEvent

    /** Published once an ash has been scattered. Kept apart from [BoneBuried] so bone tasks ignore it. */
    class AshScattered(val player: Player, val ash: ObjType) : UnboundEvent

    private companion object {
        /** Ticks between one bone being buried and the next. */
        const val BURY_INTERVAL = 2
    }
}
