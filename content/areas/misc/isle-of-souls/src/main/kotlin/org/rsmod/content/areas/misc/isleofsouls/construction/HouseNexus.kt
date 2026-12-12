package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.startInvTransmit
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onIfClose
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onIfModalDrag
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.skills.magic.utility.scripts.TeleportDestinations
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.TypeListMap
import org.rsmod.game.type.enums.EnumTypeList
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The portal nexus's two screens, as tsps (`Nexus.Construction.js`, from rsprox captures) has them:
 * the Teleport Menu (`telenexus_teleport`) and the Configuration (`telenexus`).
 *
 * Destinations are cache enum 1377 (id to struct: name 660, runes 664-667 with amounts 668-671,
 * already 1,000 casts' worth, Magic level 673, alternate 679); enum 1375 lists them in the
 * configuration's order. Each player keeps their own slots (`poh_nexus_tele_<n>`) and left-click
 * destination (`poh_nexus_left_click`); the screens work on the `_temp` copies, with `poh_nexus_id`
 * the nexus's tier. Adding a destination costs its runes from the inventory and its Magic level
 * (Wiki); removing refunds nothing.
 *
 * On the isle a destination goes where its teleport spell goes here (`IsleTeleportDestinations`);
 * one whose spell has no isle place is refused. The alternates (Grand Exchange, Seers' Village,
 * Yanille) go where their spell does. Scry Mode is not on the isle.
 */
class HouseNexus
@Inject
constructor(
    private val houses: TeamHouses,
    private val objTypes: ObjTypeList,
    private val enumTypes: EnumTypeList,
    private val types: TypeListMap,
    private val destinations: TeleportDestinations,
    private val tracker: LeagueTaskTracker,
) {
    class Destination(
        val id: Int,
        val name: String,
        val runes: List<Pair<Int, Int>>,
        val level: Int,
        val alternate: Int?,
        val spell: ObjType?,
    )

    private class Config(
        val owner: Int,
        val tier: Int,
        val capacity: Int,
        val slots: MutableList<Int>,
        var left: Int,
    )

    private val configs = hashMapOf<Player, Config>()

    /** Every destination, by id, with the spell that says where it goes. */
    val all: Map<Int, Destination> by lazy { load() }

    /** The configuration's list order: row i is enum 1375's i-th destination. */
    private val listOrder: Map<Int, Int> by lazy {
        enumTypes[LIST_ENUM]
            ?.primitiveMap
            ?.entries
            ?.associate { (it.key as Int) to (it.value as Int) }
            .orEmpty()
    }

    private fun load(): Map<Int, Destination> {
        val enum = enumTypes[DESTINATION_ENUM] ?: return emptyMap()
        val structToId = hashMapOf<Int, Int>()
        for ((key, value) in enum.primitiveMap) {
            structToId[value as Int] = key as Int
        }
        val spells = spellsByName()
        val loaded = linkedMapOf<Int, Destination>()
        for ((key, value) in enum.primitiveMap) {
            val id = key as Int
            val params = types.structs.types[value as Int]?.paramMap?.primitiveMap ?: continue
            val name = params[NAME_PARAM] as? String ?: continue
            val runes =
                RUNE_PARAMS.zip(AMOUNT_PARAMS).mapNotNull { (rune, amount) ->
                    val obj = params[rune] as? Int ?: return@mapNotNull null
                    obj to (params[amount] as? Int ?: 0)
                }
            val alternate = (params[ALTERNATE_PARAM] as? Int)?.let(structToId::get)
            val spellName = "${SPELL_NAMES[name.lowercase()] ?: name.lowercase()} teleport"
            loaded[id] =
                Destination(
                    id = id,
                    name = name,
                    runes = runes,
                    level = params[LEVEL_PARAM] as? Int ?: 1,
                    alternate = alternate,
                    spell = spells[spellName],
                )
        }
        // An alternate goes where the spell it is the alternate of goes.
        for (base in loaded.values.toList()) {
            val alt = base.alternate?.let(loaded::get) ?: continue
            if (alt.spell == null && base.spell != null) {
                loaded[alt.id] =
                    Destination(alt.id, alt.name, alt.runes, alt.level, alt.alternate, base.spell)
            }
        }
        return loaded
    }

    /** The teleport spells the isle sends somewhere, by their lower-case spell name. */
    private fun spellsByName(): Map<String, ObjType> {
        val byName = hashMapOf<String, ObjType>()
        for (type in objTypes.values) {
            if (!destinations.has(type)) {
                continue
            }
            val name = type.paramOrNull(params.spell_name)?.lowercase() ?: continue
            byName.putIfAbsent(name, type)
        }
        return byName
    }

    /** Where destination [id] lands on the isle, or `null` if its spell goes nowhere here. */
    fun landing(id: Int): CoordGrid? = all[id]?.spell?.let(destinations::destination)

    // ---- Saved slots ----

    fun slotsOf(player: Player): List<Int> =
        poh_varbits.nexus_slots.map { player.vars[it] }.filter { it != 0 }

    private fun leftOf(player: Player): Int = player.vars[poh_varbits.nexus_left_click]

    private fun save(player: Player, slots: List<Int>, left: Int) {
        poh_varbits.nexus_slots.forEachIndexed { index, varbit ->
            VarPlayerIntMapSetter.set(player, varbit, slots.getOrElse(index) { 0 })
        }
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_left_click, left)
    }

    private fun sendTemp(player: Player, slots: List<Int>, left: Int) {
        poh_varbits.nexus_slots_temp.forEachIndexed { index, varbit ->
            VarPlayerIntMapSetter.set(player, varbit, slots.getOrElse(index) { 0 })
        }
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_left_click_temp, left)
    }

    /** The nexus was taken out, or its room: [player] pays for its destinations again (Wiki). */
    fun forget(player: Player) {
        save(player, emptyList(), 0)
    }

    fun close(player: Player) {
        configs.remove(player)
    }

    // ---- Registration ----

    fun ScriptContext.register() {
        onIfModalDrag(poh_components.nexus_slotted, poh_components.nexus_left_click_layer) {
            config()?.let { cfg ->
                val id = cfg.slots.getOrNull((it.selectedSlot ?: 0) - 1) ?: return@let
                cfg.left = id
                sendConfig(cfg)
            }
        }
        onIfModalDrag(poh_components.nexus_slotted, poh_components.nexus_slotted) {
            val cfg = config() ?: return@onIfModalDrag
            val a = (it.selectedSlot ?: 0) - 1
            val b = (it.targetSlot ?: 0) - 1
            if (a in cfg.slots.indices && b in cfg.slots.indices) {
                cfg.slots[a] = cfg.slots[b].also { cfg.slots[b] = cfg.slots[a] }
            }
            sendConfig(cfg)
        }
        onIfModalDrag(poh_components.nexus_slotted, poh_components.nexus_non_slotted) {
            val cfg = config() ?: return@onIfModalDrag
            val index = (it.selectedSlot ?: 0) - 1
            if (index in cfg.slots.indices) {
                val id = cfg.slots.removeAt(index)
                if (cfg.left == id || all[id]?.alternate == cfg.left) {
                    cfg.left = 0
                }
            }
            sendConfig(cfg)
        }
        onIfModalDrag(poh_components.nexus_non_slotted, poh_components.nexus_slotted) {
            val cfg = config() ?: return@onIfModalDrag
            val id = listOrder[it.selectedSlot ?: -1] ?: return@onIfModalDrag
            if (id in cfg.slots) {
                return@onIfModalDrag
            }
            if (cfg.slots.size >= cfg.capacity) {
                mes("This nexus can only hold ${cfg.capacity} destinations.")
                return@onIfModalDrag
            }
            val at = ((it.targetSlot ?: 1) - 1).coerceIn(0, cfg.slots.size)
            cfg.slots.add(at, id)
            sendConfig(cfg)
        }
        onIfModalButton(poh_components.nexus_left_text) {
            val cfg = config() ?: return@onIfModalButton
            if (cfg.left == 0) {
                mes("Drag from the slotted list to the portal to set the left click destination.")
            }
            cfg.left = 0
            sendConfig(cfg)
        }
        onIfModalButton(poh_components.nexus_left_click_options) {
            val cfg = config() ?: return@onIfModalButton
            val base = all.values.firstOrNull { d -> d.id == cfg.left || d.alternate == cfg.left }
            when {
                base == null -> Unit
                it.comsub == ALTERNATE_OPTION && base.alternate != null -> cfg.left = base.alternate
                it.comsub == BASE_OPTION -> cfg.left = base.id
            }
            sendConfig(cfg)
        }
        onIfModalButton(poh_components.nexus_done) {
            val cfg = config() ?: return@onIfModalButton
            // The client compares the sums of the slots: equal, it closes by itself; else it
            // shows the cost and waits for Confirm (tsps, telenexus_okbutton_click).
            if (cfg.slots.sum() == slotsOf(player).sum()) {
                done(cfg)
            }
        }
        onIfModalButton(poh_components.nexus_confirm) { config()?.let { done(it) } }
        onIfClose(poh_interfaces.nexus_config) { configs.remove(player) }
    }

    private fun ProtectedAccess.config(): Config? {
        val cfg = configs[player] ?: return null
        val copy = houses.copyOf(player)
        if (copy == null || copy.owner != cfg.owner) {
            configs.remove(player)
            ifClose()
            return null
        }
        return cfg
    }

    // ---- Teleport Menu ----

    /** "Teleport Menu": the player's slots, then the pick (tsps: it leaves at once). */
    suspend fun ProtectedAccess.teleportMenu(piece: String) {
        val tier = TIERS[piece] ?: return
        val slots = slotsOf(player)
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_id, tier.id)
        sendTemp(player, slots, leftOf(player))
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_scry_mode, 0)
        ifOpenMainModal(poh_interfaces.nexus_menu)
        ifSetEvents(poh_components.nexus_menu_rows, 0..30, IfEvent.PauseButton)
        ifSetEvents(poh_components.nexus_menu_keys, 0..30, IfEvent.PauseButton)
        ifSetEvents(poh_components.nexus_menu_alt_rows, 0..2, IfEvent.PauseButton)
        ifSetEvents(poh_components.nexus_menu_alt_keys, 0..2, IfEvent.PauseButton)
        ifSetEvents(poh_components.nexus_menu_options, 2..3, IfEvent.PauseButton)
        val input = pauseButton()
        ifClose()
        val clicked = input.component
        val id =
            when {
                clicked.isType(poh_components.nexus_menu_rows) ||
                    clicked.isType(poh_components.nexus_menu_keys) ->
                    slots.getOrNull(input.subcomponent)
                clicked.isType(poh_components.nexus_menu_alt_rows) ||
                    clicked.isType(poh_components.nexus_menu_alt_keys) ->
                    slots.mapNotNull { all[it]?.alternate }.getOrNull(input.subcomponent)
                clicked.isType(poh_components.nexus_menu_options) -> {
                    if (input.subcomponent == SCRY_OPTION) {
                        mes("The nexus can't be used for scrying on the Isle of Souls.")
                    }
                    null
                }
                else -> null
            } ?: return
        go(id)
    }

    /** Left-click "Teleport": the player faces the portal and leaves two ticks later. */
    suspend fun ProtectedAccess.leftClick(loc: BoundLocInfo, piece: String) {
        val left = leftOf(player)
        if (left == 0 || left !in slotsOf(player) && all.values.none { it.alternate == left }) {
            teleportMenu(piece)
            return
        }
        faceSquare(loc.coords)
        delay(LEFT_CLICK_TICKS)
        if (houses.copyOf(player) == null) {
            return
        }
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_id, TIERS[piece]?.id ?: 0)
        go(left)
    }

    private fun ProtectedAccess.go(id: Int) {
        val destination = all[id] ?: return
        val dest = landing(id)
        if (dest == null) {
            mes("${destination.name} is not on the Isle of Souls.")
            return
        }
        telejump(dest)
        tracker.complete(player, ConstructionTasks.TASK_NEXUS)
    }

    // ---- Configuration ----

    /** "Configuration": the player's own slots, to add, drop, reorder and pick a left click. */
    fun ProtectedAccess.configure(owner: Int, piece: String) {
        val tier = TIERS[piece] ?: return
        val cfg =
            Config(owner, tier.id, tier.slots, slotsOf(player).toMutableList(), leftOf(player))
        configs[player] = cfg
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_id, tier.id)
        sendConfig(cfg)
        ifOpenMainModal(poh_interfaces.nexus_config)
        // tsps sends Depth5 alone on the unslotted list and nothing on the portal; the engine
        // takes a drag only when both ends are drag targets, so they are here too.
        ifSetEvents(poh_components.nexus_slotted, 1..31, IfEvent.Depth5, IfEvent.DragTarget)
        ifSetEvents(poh_components.nexus_non_slotted, 1..31, IfEvent.Depth5, IfEvent.DragTarget)
        ifSetEvents(poh_components.nexus_left_click_layer, -1..-1, IfEvent.DragTarget)
        ifSetEvents(poh_components.nexus_left_click_options, 0..3, IfEvent.Op1)
        ifSetEvents(poh_components.nexus_confirm_details, 0..29, IfEvent.Op10)
        ifSetEvents(poh_components.nexus_left_text, -1..-1, IfEvent.Op1)
        ifSetEvents(poh_components.nexus_done, -1..-1, IfEvent.Op1)
        ifSetEvents(poh_components.nexus_confirm, -1..-1, IfEvent.Op1)
    }

    /** The temp slots, and the runes the new destinations will cost in the cost inventory. */
    private fun ProtectedAccess.sendConfig(cfg: Config) {
        sendTemp(player, cfg.slots, cfg.left)
        val cost = costOf(player, cfg)
        val costInv = inv(poh_invs.nexus_cost)
        for (slot in costInv.indices) {
            costInv[slot] = null
        }
        cost.entries.forEachIndexed { slot, (obj, count) ->
            if (slot < costInv.size) {
                costInv[slot] = InvObj(objTypes[obj]!!, count)
            }
        }
        player.startInvTransmit(costInv)
    }

    private fun costOf(player: Player, cfg: Config): Map<Int, Int> {
        val paid = slotsOf(player).toSet()
        val total = linkedMapOf<Int, Int>()
        for (id in cfg.slots) {
            if (id in paid) {
                continue
            }
            for ((rune, amount) in all[id]?.runes.orEmpty()) {
                total[rune] = (total[rune] ?: 0) + amount
            }
        }
        return total
    }

    /** Done or Confirm: the runes and Magic level for what was added, then saved and closed. */
    private fun ProtectedAccess.done(cfg: Config) {
        val paid = slotsOf(player)
        val added = cfg.slots.filter { it !in paid }.mapNotNull(all::get)
        val unreachable = added.firstOrNull { landing(it.id) == null }
        if (unreachable != null) {
            mes(
                "${unreachable.name} is not on the Isle of Souls, so the nexus can't take you there."
            )
            return
        }
        val magic = player.statBase(stats.magic)
        val tooHigh = added.firstOrNull { it.level > magic }
        if (tooHigh != null) {
            mes("You need a Magic level of ${tooHigh.level} to add ${tooHigh.name}.")
            return
        }
        val cost = costOf(player, cfg)
        val short = cost.any { (rune, amount) -> inv.count(objTypes[rune]!!) < amount }
        if (short) {
            mes(
                "You don't have the runes to add those destinations. " +
                    "(Combination runes, pouches and staffs cannot be used.)"
            )
            return
        }
        for ((rune, amount) in cost) {
            invDel(inv, objTypes[rune]!!, amount)
        }
        save(player, cfg.slots, cfg.left)
        VarPlayerIntMapSetter.set(player, poh_varbits.nexus_id, 0)
        configs.remove(player)
        ifClose()
    }

    data class Tier(val id: Int, val slots: Int)

    companion object {
        const val DESTINATION_ENUM = 1377
        const val LIST_ENUM = 1375
        private const val NAME_PARAM = 660
        private val RUNE_PARAMS = listOf(664, 665, 666, 667)
        private val AMOUNT_PARAMS = listOf(668, 669, 670, 671)
        private const val LEVEL_PARAM = 673
        private const val ALTERNATE_PARAM = 679
        private const val LEFT_CLICK_TICKS = 2

        /** options_layer's buttons: teleport (2) and Scry Mode (3). */
        private const val SCRY_OPTION = 3

        /** left_click_options: the destination (2) or its alternate (3). */
        private const val BASE_OPTION = 2
        private const val ALTERNATE_OPTION = 3

        /** Marble 4, gilded 8, crystalline 41 (Wiki); the rev 233 cache has 35 slot varbits. */
        val TIERS =
            mapOf(
                "MARBLE_PORTAL_NEXUS" to Tier(1, 4),
                "GILDED_PORTAL_NEXUS" to Tier(2, 8),
                "CRYSTALLINE_PORTAL_NEXUS" to Tier(3, poh_varbits.NEXUS_SLOT_VARBITS),
            )

        /** Struct names that differ from their spells' names (tsps). */
        private val SPELL_NAMES =
            mapOf(
                "marim" to "ape atoll",
                "lunar isle" to "moonclan",
                "waterbirth island" to "waterbirth",
                "fenken' castle" to "fenkenstrain's castle",
                "barbarian outpost" to "barbarian",
                "port khazard" to "khazard",
            )
    }
}
