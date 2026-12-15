package org.rsmod.content.interfaces.bank

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.content.interfaces.bank.scripts.BankInvScript

/**
 * The open bank's stock for content outside the bank module, such as the rune pouch's panel in the
 * bank: take from it and put back into it as the bank's own ops would.
 */
class BankStock @Inject constructor(private val script: BankInvScript) {
    fun of(access: ProtectedAccess): BankMaterials = with(script) { access.bankMaterials() }
}
