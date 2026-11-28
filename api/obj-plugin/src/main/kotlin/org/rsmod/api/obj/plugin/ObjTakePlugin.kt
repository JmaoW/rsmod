package org.rsmod.api.obj.plugin

import jakarta.inject.Inject
import org.rsmod.api.config.Constants
import org.rsmod.api.config.refs.seqs
import org.rsmod.api.config.refs.synths
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.events.ObjTaken
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.advanced.onDefaultOpObj3
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.obj.Obj
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.objtx.TransactionResultList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The default "Take" of an obj on the ground: into the inventory, or, with "Ammo-picking behaviour"
 * on (`take_ammo_toggle`), straight into the worn ammo slot when that holds the same stackable ammo
 * (the setting: "ammo you pick up from the ground will attempt to equip itself to your quiver or
 * bolt pouch, if those contain matching ammo"). Ammo that goes to the ammo slot needs no inventory
 * space.
 */
public class ObjTakePlugin
@Inject
constructor(private val repo: ObjRepository, private val objTypes: ObjTypeList) : PluginScript() {
    override fun ScriptContext.startup() {
        onDefaultOpObj3 { triggerTake(it.obj) }
    }

    private suspend fun ProtectedAccess.triggerTake(obj: Obj) {
        if (!player.fitsQuiver(obj) && !player.hasInvSpace(obj)) {
            player.mes(Constants.dm_take_invspace)
            return
        }
        player.resetAnim()
        if (player.coords != obj.coords) {
            takeFar(obj)
        } else {
            soundSynth(synths.pick2)
            take(obj)
        }
    }

    private suspend fun ProtectedAccess.takeFar(obj: Obj) {
        delay(1)
        anim(seqs.human_pickuptable)
        soundSynth(synths.pick2)
        take(obj)
    }

    private fun ProtectedAccess.take(obj: Obj) {
        if (player.fitsQuiver(obj)) {
            player.takeIntoQuiver(obj)
            return
        }
        if (player.takeClose(obj)) {
            publish(ObjTaken(player, obj.type, obj.count))
        }
    }

    /** Takes [obj] into the inventory, returning whether it was taken. */
    private fun Player.takeClose(obj: Obj): Boolean {
        val removed = repo.del(obj)
        if (!removed) {
            mes(Constants.dm_take_taken)
            return false
        }
        val take = transaction(obj)
        if (take.failure) {
            mes(Constants.dm_take_invspace)
            return false
        }
        take.commitAll()
        return true
    }

    /** Whether [obj] would go straight onto the same stackable ammo in the worn ammo slot. */
    private fun Player.fitsQuiver(obj: Obj): Boolean {
        if (vars[varbits.take_ammo_toggle] != 1) {
            return false
        }
        val quiver = worn[QUIVER] ?: return false
        if (quiver.id != obj.type || !objTypes[quiver].isStackable) {
            return false
        }
        return quiver.count.toLong() + obj.count <= Int.MAX_VALUE
    }

    private fun Player.takeIntoQuiver(obj: Obj) {
        val quiver = worn[QUIVER] ?: return
        if (!repo.del(obj)) {
            mes(Constants.dm_take_taken)
            return
        }
        worn[QUIVER] = quiver.copy(count = quiver.count + obj.count)
    }

    private fun Player.hasInvSpace(obj: Obj): Boolean = transaction(obj).success

    private fun Player.transaction(obj: Obj): TransactionResultList<InvObj> =
        invAdd(inv, obj.type, obj.count, autoCommit = false)

    private companion object {
        val QUIVER = Wearpos.Quiver.slot
    }
}
