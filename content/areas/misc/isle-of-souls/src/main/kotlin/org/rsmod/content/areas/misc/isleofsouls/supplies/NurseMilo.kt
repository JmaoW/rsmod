package org.rsmod.content.areas.misc.isleofsouls.supplies

import jakarta.inject.Inject
import kotlin.math.ceil
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varps
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.statRestoreAll
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.script.onApNpc2
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpc2
import org.rsmod.api.script.onOpNpc3
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.skills.herblore.configs.PoisonCure
import org.rsmod.content.skills.herblore.configs.VenomCure
import org.rsmod.content.skills.herblore.scripts.SicknessTreatment
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.map.Direction
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Nurse Milo, in the Soul Wars lobby by Probita, hands out a ration of supplies
 * ([GlobalSupplyTables.ration]) once per hour of playtime (`rationMinutes`). A ration that is not
 * collected does not pile up: the next hour only starts once the last one is collected.
 *
 * The ration goes into the inventory, noted if it does not fit unnoted. "Talk-to" explains it and
 * hands it over when it is ready; "Collect" does the same without the talk.
 */
class NurseMilo
@Inject
constructor(
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val objTypes: ObjTypeList,
    private val sickness: SicknessTreatment,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup {
            val npc = Npc(npcTypes[supply_npcs.nurse_milo], SPAWN).standFacing(Direction.West)
            npcRepo.add(npc, Int.MAX_VALUE)
        }
        onOpNpc1(supply_npcs.nurse_milo) { talk(it.npc) }
        // Heal is op2, and the engine reads any op2 npc as attackable: without this, clicking Heal
        // from within attack range (ranged, magic, or a long weapon) hits her instead. Walk to her
        // and heal once touched, as the op trigger does.
        onApNpc2(supply_npcs.nurse_milo) { apRange(-1) }
        onOpNpc2(supply_npcs.nurse_milo) { heal(player) }
        onOpNpc3(supply_npcs.nurse_milo) { collect(player) }
    }

    /**
     * Restores [player]'s hitpoints and prayer to their base levels and cures any poison and venom.
     * Free, and not limited by the ration timer.
     */
    fun heal(player: Player) {
        player.statRestoreAll(listOf(stats.hitpoints, stats.prayer))
        sickness.treat(player, PoisonCure.Cure, VenomCure.Cure)
        player.mes("Nurse Milo tends to you. You feel restored.")
    }

    private suspend fun ProtectedAccess.talk(npc: Npc) {
        val left = ticksLeft(player)
        startDialogue(npc) {
            chatNpc(
                happy,
                "Hello! I'm Nurse Milo. I keep the island's fighters patched up and fed, so " +
                    "you can spend your time out there rather than at the cooking range.",
            )
            chatNpc(
                neutral,
                "Every hour you spend on the island, I put a ration aside for you: twenty " +
                    "sharks, four prayer potions and two super restores.",
            )
            if (left > 0) {
                chatNpc(
                    neutral,
                    "Your next one will be ready in ${minutes(left)}. Rations don't keep, mind: " +
                        "I only start the next one once you've collected the last.",
                )
            } else {
                chatNpc(happy, "Your ration is ready. Here you go!")
            }
        }
        if (left <= 0) {
            collect(player)
        }
    }

    /** Gives [player] their ration if it is ready. `true` if they got it. */
    fun collect(player: Player): Boolean {
        val left = ticksLeft(player)
        if (left > 0) {
            player.mes("Your next ration from Nurse Milo is ready in ${minutes(left)}.")
            return false
        }
        val ration = GlobalSupplyTables.ration
        val slots = ration.sumOf { (obj, count) -> if (objTypes[obj].isStackable) 1 else count }
        val noted = player.inv.freeSpace() < slots
        if (noted && player.inv.freeSpace() < ration.size) {
            player.mes("You need ${ration.size} free inventory spaces to carry your ration.")
            return false
        }
        for ((obj, count) in ration) {
            val type = if (noted) objTypes.cert(objTypes[obj]) else objTypes[obj]
            player.invAdd(player.inv, type, count)
        }
        VarPlayerIntMapSetter.set(player, supply_varps.ration_at, player.vars[varps.playtime])
        if (noted) {
            player.mes("Nurse Milo hands you your ration, noted, as your pack is too full for it.")
        } else {
            player.mes("Nurse Milo hands you your ration.")
        }
        return true
    }

    /** Ticks of playtime until [player]'s next ration is ready; 0 or less when it is. */
    fun ticksLeft(player: Player): Int {
        val wait = EventSettings.current.supplies.rationMinutes * TICKS_PER_MINUTE
        val since = player.vars[varps.playtime] - player.vars[supply_varps.ration_at]
        return wait - since
    }

    private fun minutes(ticks: Int): String {
        val minutes = ceil(ticks / TICKS_PER_MINUTE.toDouble()).toInt().coerceAtLeast(1)
        return if (minutes == 1) "1 minute" else "$minutes minutes"
    }

    companion object {
        /** In the Soul Wars lobby by the bank, facing west and staying on her tile. */
        val SPAWN = CoordGrid(2215, 2858, 0)

        /** 100 game ticks of 0.6 seconds. */
        const val TICKS_PER_MINUTE = 100
    }
}
