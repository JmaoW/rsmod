package org.rsmod.content.areas.misc.isleofsouls.morulrek

import jakarta.inject.Inject
import org.rsmod.api.config.constants
import org.rsmod.api.player.dialogue.Dialogue
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc3
import org.rsmod.api.shops.Shops
import org.rsmod.api.shops.operation.ShopOperationMap
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoUnlock
import org.rsmod.content.areas.misc.isleofsouls.inferno.inferno_objs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Mor Ul Rek's inner city, as in the real game:
 * - **The hot vent doors** let a player into the inner city only while they carry or wear a fire
 *   cape (they keep it), or once they have given one up for the Inferno (otherwise that cape, often
 *   their only one, would lock them out of the pit it paid for). The way out is always open.
 * - **TzHaar-Ket-Keh**, by the Inferno pit, takes one fire cape, once, and the pit is theirs for
 *   good (see [InfernoUnlock]). His "Exchange" (shown after a Zuk kill) trades an infernal cape for
 *   a 1/100 roll at Jal-Nib-Rek.
 * - **TzHaar-Hur-Zal and TzHaar-Hur-Rin** sell equipment and ore and gems for Tokkul.
 *
 * The npcs are the world spawns' own; the bank chest and deposit box are the generic ones and the
 * bankers join the generic banker group in [MorUlRekNpcEdits].
 */
class MorUlRekScript
@Inject
constructor(
    private val unlock: InfernoUnlock,
    private val shops: Shops,
    private val operationMap: ShopOperationMap,
    private val tokkulOperations: TokkulShopOperations,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { registerCurrency() }

        onOpLoc1(morulrek_locs.hot_vent_door) { passDoor(it.loc) }
        for (guard in listOf(morulrek_npcs.barrier_guard, morulrek_npcs.barrier_guard_pool)) {
            onOpNpc1(guard) { talkToGuard(it.npc) }
        }

        // The multinpc's clicks come in under the base type, whichever variant shows.
        onOpNpc1(morulrek_npcs.ket_keh) { talkToKetKeh(it.npc) }
        onOpNpc3(morulrek_npcs.ket_keh) { exchange(it.npc) }

        onOpNpc1(morulrek_npcs.hur_zal) { talkToShopkeeper(it.npc, equipment = true) }
        onOpNpc3(morulrek_npcs.hur_zal) { player.openEquipmentShop(it.npc) }
        onOpNpc1(morulrek_npcs.hur_rin) { talkToShopkeeper(it.npc, equipment = false) }
        onOpNpc3(morulrek_npcs.hur_rin) { player.openOreAndGemShop(it.npc) }
    }

    /**
     * Teaches the shop code to take Tokkul. Runs when the server starts, because a currency's id is
     * only known once the type references are resolved.
     */
    fun registerCurrency() {
        operationMap.register(MorUlRekCurrencies.tokkul, tokkulOperations)
    }

    /** Whether the barrier guards let [player] into the inner city. */
    fun mayEnterInnerCity(player: Player): Boolean =
        unlock.hasFireCape(player) || unlock.isUnlocked(player)

    private suspend fun ProtectedAccess.passDoor(loc: BoundLocInfo) {
        arriveDelay()
        val door = HotVentDoor.at(loc.coords) ?: return
        val entering = coords == door.outside
        if (entering && !mayEnterInnerCity(player)) {
            startDialogue {
                guardSays(
                    "JalYt, only those who show us a cape of fire may enter the inner city. " +
                        "Earn one in the Fight Cave."
                )
            }
            return
        }
        val dest = if (entering) door.inside else door.outside
        exactMove(coords, dest, 0, PASS_CYCLES, facing(coords, dest))
        delay(PASS_TICKS)
        if (entering) {
            mes("The heat of the vent washes over you as you pass into the inner city.")
        }
    }

    private suspend fun ProtectedAccess.talkToGuard(npc: Npc) {
        startDialogue(npc) {
            when {
                unlock.hasFireCape(player) ->
                    chatNpc(neutral, "You carry a cape of fire, JalYt. You may pass.")
                unlock.isUnlocked(player) ->
                    chatNpc(
                        neutral,
                        "You gave a cape of fire to TzKal-Zuk. You may pass whenever you wish, JalYt.",
                    )
                else -> {
                    chatNpc(neutral, "Only JalYt who show a cape of fire may enter the inner city.")
                    chatPlayer(quiz, "How do I get one?")
                    chatNpc(
                        neutral,
                        "Defeat TzTok-Jad in the Fight Cave, to the north-west. " +
                            "Then come back and show it to us.",
                    )
                }
            }
        }
    }

    private suspend fun ProtectedAccess.talkToKetKeh(npc: Npc) {
        startDialogue(npc) {
            if (unlock.isUnlocked(player)) {
                ketKehSays(
                    "TzKal-Zuk has had your cape, JalYt. Jump into the pit when you are ready " +
                        "to face him."
                )
                return@startDialogue
            }
            ketKehSays(
                "TzKal-Zuk hungers, JalYt. Only a cape of fire keeps him at bay. Sacrifice one " +
                    "and the Inferno is open to you."
            )
            if (!unlock.hasFireCape(player)) {
                chatPlayer(neutral, "I don't have a fire cape.")
                ketKehSays("Then go to the Fight Cave and return when you do.")
                return@startDialogue
            }
            val sacrifice =
                choice2(
                    "Sacrifice my fire cape.",
                    true,
                    "Not right now.",
                    false,
                    title = "Sacrifice your fire cape? You will not get it back.",
                )
            if (!sacrifice) {
                chatPlayer(neutral, "Not right now.")
                return@startDialogue
            }
            if (!unlock.sacrifice(player)) {
                ketKehSays("You have no cape of fire to give, JalYt.")
                return@startDialogue
            }
            ketKehSays(
                "TzKal-Zuk accepts your offering. The Inferno is open to you, JalYt. You may " +
                    "enter as often as you dare."
            )
        }
    }

    private suspend fun ProtectedAccess.exchange(npc: Npc) {
        startDialogue(npc) {
            if (inferno_objs.infernal_cape !in player.inv) {
                ketKehSays("Bring me an infernal cape and TzKal-Zuk may give something back.")
                return@startDialogue
            }
            if (unlock.ownsPet(player)) {
                ketKehSays("You already have a Jal-Nib-Rek, JalYt. Keep your cape.")
                return@startDialogue
            }
            val give =
                choice2(
                    "Exchange an infernal cape.",
                    true,
                    "Keep it.",
                    false,
                    title = "Give up an infernal cape for a chance at the pet?",
                )
            if (!give) {
                return@startDialogue
            }
            when (unlock.tradeInCape(player)) {
                true -> ketKehSays("TzKal-Zuk has given you something, JalYt. Look after it.")
                false -> ketKehSays("TzKal-Zuk takes the cape. He gives nothing back this time.")
                null -> ketKehSays("You have no infernal cape to give, JalYt.")
            }
        }
    }

    private suspend fun ProtectedAccess.talkToShopkeeper(npc: Npc, equipment: Boolean) {
        startDialogue(npc) {
            chatNpc(neutral, "Can I help you, JalYt? I trade only in Tokkul.")
            val trade = choice2("What do you have for trade?", true, "No, thanks.", false)
            if (!trade) {
                chatPlayer(neutral, "No, thanks.")
                return@startDialogue
            }
            if (equipment) player.openEquipmentShop(npc) else player.openOreAndGemShop(npc)
        }
    }

    private fun Player.openEquipmentShop(npc: Npc) {
        shops.open(
            this,
            npc,
            "TzHaar-Hur-Zal's Equipment Store",
            morulrek_invs.equipment_shop,
            currency = MorUlRekCurrencies.tokkul,
        )
    }

    private fun Player.openOreAndGemShop(npc: Npc) {
        shops.open(
            this,
            npc,
            "TzHaar-Hur-Rin's Ore and Gem Store",
            morulrek_invs.ore_and_gem_shop,
            currency = MorUlRekCurrencies.tokkul,
        )
    }

    /** Ket-Keh's own head: the map's npc is a multinpc whose base type has no model. */
    private suspend fun Dialogue.ketKehSays(text: String) {
        chatNpcSpecific(KET_KEH_NAME, morulrek_npcs.ket_keh_talk, neutral, text)
    }

    /** A barrier guard speaking to a player at a door, rather than one they clicked. */
    private suspend fun Dialogue.guardSays(text: String) {
        chatNpcSpecific(GUARD_NAME, morulrek_npcs.barrier_guard, neutral, text)
    }

    private fun facing(from: CoordGrid, to: CoordGrid): Int =
        when {
            to.z < from.z -> constants.em_face_south
            to.z > from.z -> constants.em_face_north
            to.x > from.x -> constants.em_face_east
            else -> constants.em_face_west
        }

    companion object {
        const val KET_KEH_NAME = "TzHaar-Ket-Keh"
        const val GUARD_NAME = "TzHaar-Ket"

        /** Passing a door is two tiles, at walking pace. */
        const val PASS_TICKS = 2
        const val PASS_CYCLES = PASS_TICKS * 30
    }
}

/**
 * A hot vent door between Mor Ul Rek's outer and inner city: [outside] and [inside] are the tiles
 * on either side that a player passes between (checked against the map: from [outside] the outer
 * city is reachable, from [inside] it is not without the door).
 */
data class HotVentDoor(val coords: CoordGrid, val outside: CoordGrid, val inside: CoordGrid) {
    companion object {
        val all: List<HotVentDoor> =
            listOf(
                door(2436, 5120, outside = 0 to 1),
                door(2457, 5119, outside = 0 to 1),
                door(2474, 5137, outside = 0 to 1),
                door(2494, 5174, outside = -1 to 0),
                door(2495, 5157, outside = -1 to 0),
            )

        fun at(coords: CoordGrid): HotVentDoor? = all.firstOrNull { it.coords == coords }

        private fun door(x: Int, z: Int, outside: Pair<Int, Int>): HotVentDoor {
            val (dx, dz) = outside
            return HotVentDoor(
                coords = CoordGrid(x, z, 0),
                outside = CoordGrid(x + dx, z + dz, 0),
                inside = CoordGrid(x - dx, z - dz, 0),
            )
        }
    }
}
