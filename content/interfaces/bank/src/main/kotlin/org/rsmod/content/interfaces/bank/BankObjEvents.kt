package org.rsmod.content.interfaces.bank

import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.events.SuspendEvent
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * Things done to objs in the bank, for the content that owns those objs. Each event is keyed by the
 * obj's type, so a module subscribes with `onProtectedEvent<BankObjEvents.X>(type.id) { ... }`.
 */
class BankObjEvents {
    /**
     * "Configure-Charges" on [type] in bank slot [slot]. In rev 233 this is op 9 of the bank's main
     * inventory; the client shows it only while the "Bank item options" setting is on, and only on
     * objs that carry param 2257 (the charged forms of most charged items).
     */
    class ConfigureCharges(val type: UnpackedObjType, val slot: Int) :
        SuspendEvent<ProtectedAccess> {
        override val id: Long = type.id.toLong()
    }

    /**
     * One [type] has just been withdrawn, unnoted, into inventory slot [invSlot]. Published once
     * per obj withdrawn, after the bank has tidied the slot it came from. [materials] takes what
     * the handler needs from the bank that is open.
     */
    class Withdrawn(val type: UnpackedObjType, val invSlot: Int, val materials: BankMaterials) :
        SuspendEvent<ProtectedAccess> {
        override val id: Long = type.id.toLong()
    }

    /**
     * Op 1 on [type] in inventory slot [invSlot] of the bank's side panel: "View" on the looting
     * bag and league second inventory, "Configure" on rune pouches and pre-pot devices (cs2
     * `bankside_drawitem`). The client switches the side panel by itself (it sets varbit
     * `bank_viewcontainer`); a handler keeps the server's copy in step and enables the panel's ops.
     */
    class SideView(val type: UnpackedObjType, val invSlot: Int) : SuspendEvent<ProtectedAccess> {
        override val id: Long = type.id.toLong()
    }

    /**
     * Op 9 on [type] in inventory slot [invSlot] of the bank's side panel, the obj's own extra op
     * (a rune pouch's "Empty", which empties it into the bank). Published before the bank's default
     * handling; a handler that does something sets [handled].
     */
    class SideExtraOp(val type: UnpackedObjType, val invSlot: Int) : SuspendEvent<ProtectedAccess> {
        override val id: Long = type.id.toLong()
        var handled: Boolean = false
    }

    /**
     * A withdrawal of [count] [type] from bank slot [bankSlot] while the side panel shows a
     * container (varbit `bank_viewcontainer` above 0): content that owns that container may put the
     * obj into it instead of the inventory, as a rune pouch shown in the bank does with runes. A
     * handler that does so sets [handled]; otherwise the obj is withdrawn as usual. [count] is what
     * the op asked for and may exceed the stack ("All").
     */
    class ViewWithdraw(
        val type: UnpackedObjType,
        val bankSlot: Int,
        val count: Int,
        val materials: BankMaterials,
    ) : SuspendEvent<ProtectedAccess> {
        override val id: Long = type.id.toLong()
        var handled: Boolean = false
    }
}

/** The bank's own stock, for content to take from and put back into (see [BankStock]). */
interface BankMaterials {
    /** How many of [type] the bank holds. */
    fun count(type: ObjType): Int

    /**
     * Takes [count] of [type] out of the bank, leaving a placeholder if the player always leaves
     * them. Returns false, and takes nothing, if the bank holds fewer.
     */
    fun take(type: ObjType, count: Int): Boolean

    /**
     * Puts up to [count] of [type] into the bank, as a deposit would: onto its stack or
     * placeholder, otherwise into the selected tab. Returns how many went in (0 with a full bank).
     */
    fun add(type: ObjType, count: Int): Int
}
