package org.rsmod.content.areas.misc.isleofsouls.construction

import jakarta.inject.Inject
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.events.interact.LocEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.spam
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.stat.stat
import org.rsmod.api.player.stat.statBase
import org.rsmod.api.player.ui.ifClose
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onOpLoc3
import org.rsmod.api.script.onOpLoc4
import org.rsmod.api.script.onOpLoc5
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.areas.misc.isleofsouls.dungeons.DungeonEntered
import org.rsmod.content.areas.misc.isleofsouls.dungeons.PlayerPoison
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicPlace
import org.rsmod.content.areas.misc.isleofsouls.relics.TeleportRelic
import org.rsmod.content.areas.misc.isleofsouls.relics.TeleportRelicPlaces
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.zulrah.PlayerVenom
import org.rsmod.content.skills.magic.utility.scripts.TeleportDestinations
import org.rsmod.content.skills.prayer.configs.PrayerBones
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.enums.EnumTypeList
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.stat.StatTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * What the furniture of a team house does (plan, "Furniture with real behaviour"): the superior
 * garden's pools, the chapel's altar and burners, the achievement gallery's jewellery box, the
 * mounted glory, the portal chamber and the portal nexus (to the isle's own places), the kitchen,
 * the workshop's tools and workbench, and the study's lecterns. Everything else is for looks.
 *
 * The furniture only works outside building mode, in the player's own team's house.
 */
class HouseFurnitureScript
@Inject
constructor(
    private val houses: TeamHouses,
    private val building: HouseBuilding,
    private val locTypes: LocTypeList,
    private val objTypes: ObjTypeList,
    private val statTypes: StatTypeList,
    private val enumTypes: EnumTypeList,
    private val xpMods: XpModifiers,
    private val world: WorldRepository,
    private val places: TeleportRelicPlaces,
    private val destinations: TeleportDestinations,
    private val poison: PlayerPoison,
    private val venom: PlayerVenom,
    private val tracker: LeagueTaskTracker,
    private val eventBus: EventBus,
    private val launcher: ProtectedAccessLauncher,
) : PluginScript() {
    private val data: ConstructionData
        get() = houses.data

    /** Loc ops this script took, so no loc gets the same op twice. */
    private val taken = hashSetOf<Pair<Int, Int>>()

    /** The lectern each player has open: its tablets, by slot. */
    private val lecterns = hashMapOf<Int, List<ObjType>>()
    private val lecternTablet = hashMapOf<Int, Int>()
    private val lecternAmount = hashMapOf<Int, Int>()

    override fun ScriptContext.startup() {
        registerPools()
        registerChapel()
        registerGallery()
        registerPortals()
        registerKitchen()
        registerWorkshop()
        registerStudy()
        registerUpgrades()
    }

    // ---- Where furniture is ----

    /** The furniture [loc] is, in a house [player] may use it in: its copy, room and hotspot. */
    private class Spot(
        val copy: HouseCopy,
        val house: TeamHouse,
        val pos: RoomPos,
        val hotspot: String,
        val piece: String,
    )

    private fun ProtectedAccess.spot(loc: BoundLocInfo, quiet: Boolean = false): Spot? {
        val copy = houses.copyAt(loc.coords) ?: return null
        if (copy.mode == HouseMode.Building) {
            if (!quiet) {
                mes("You can't use that in building mode.")
            }
            return null
        }
        val house = houses.house(copy.owner)
        val pos = copy.slotAt(loc.coords)
        val hotspot = building.furnitureHotspotAt(copy, house, pos, loc) ?: return null
        val piece = house.room(pos)?.furniture?.get(hotspot) ?: return null
        return Spot(copy, house, pos, hotspot, piece)
    }

    /** Every loc id (and multiloc variant) of the pieces [keys]. */
    private fun locsOf(vararg keys: String): Set<Int> = locsOf(keys.toList())

    private fun locsOf(keys: Collection<String>): Set<Int> {
        val ids =
            keys.flatMap { data.furniture[it]?.locs.orEmpty() }.filter { it >= 0 }.toMutableSet()
        for (id in ids.toList()) {
            val type = locTypes[id] ?: continue
            type.multiLoc.forEach { variant -> if (variant >= 0) ids += variant.toInt() }
        }
        return ids
    }

    private fun opIndex(id: Int, name: String): Int? {
        val type = locTypes[id] ?: return null
        val index = type.op.indexOfFirst { it.equals(name, ignoreCase = true) }
        return if (index in 0..4) index + 1 else null
    }

    /** Registers [action] on the op named [name] of each loc in [ids] that has one. */
    private fun ScriptContext.onOp(
        ids: Collection<Int>,
        name: String,
        action: suspend ProtectedAccess.(BoundLocInfo) -> Unit,
    ) {
        for (id in ids) {
            val op = opIndex(id, name) ?: continue
            val type = locTypes[id] ?: continue
            if (!taken.add(id to op)) {
                continue
            }
            val event =
                when (op) {
                    1 -> LocEvents.Op1::class.java
                    2 -> LocEvents.Op2::class.java
                    3 -> LocEvents.Op3::class.java
                    4 -> LocEvents.Op4::class.java
                    else -> LocEvents.Op5::class.java
                }
            if (eventBus.contains(event, id)) {
                continue
            }
            when (op) {
                1 -> onOpLoc1(type) { action(it.loc) }
                2 -> onOpLoc2(type) { action(it.loc) }
                3 -> onOpLoc3(type) { action(it.loc) }
                4 -> onOpLoc4(type) { action(it.loc) }
                else -> onOpLoc5(type) { action(it.loc) }
            }
        }
    }

    // ---- Superior garden: pools ----

    private fun ScriptContext.registerPools() {
        for ((key, tier) in POOLS) {
            onOp(locsOf(key), "Drink") { loc -> drink(loc, tier) }
        }
    }

    /**
     * Each pool restores what the one below it does and more (Wiki: Superior garden; tsps
     * `RejuvenationPool.plugin.js`): special attack, then run energy, Prayer, lowered stats, and
     * hitpoints with poison and venom cured.
     */
    private fun ProtectedAccess.drink(loc: BoundLocInfo, tier: Int) {
        spot(loc) ?: return
        anim(poh_seqs.pool_drink)
        VarPlayerIntMapSetter.set(player, varps.sa_energy, FULL_SPECIAL)
        if (tier >= 1) {
            player.runEnergy = constants.run_max_energy
        }
        if (tier >= 2) {
            restoreUp(stats.prayer)
        }
        if (tier >= 3) {
            for (stat in statTypes.values) {
                if (stat.id != stats.hitpoints.id && stat.id != stats.prayer.id) {
                    restoreUp(stat)
                }
            }
        }
        if (tier >= 4) {
            restoreUp(stats.hitpoints)
            poison.cure(player)
            venom.cure(player)
        }
    }

    /** Brings [stat] back up to its base level; a boosted stat is left as it is. */
    private fun ProtectedAccess.restoreUp(stat: org.rsmod.game.type.stat.StatType) {
        val missing = player.statBase(stat) - player.stat(stat)
        if (missing > 0) {
            statAdd(stat, missing, percent = 0)
        }
    }

    // ---- Chapel: altar and burners ----

    private fun ScriptContext.registerChapel() {
        val altars = locsOf(ALTAR_BONUS.keys)
        onOp(altars, "Pray") { loc -> pray(loc) }
        for (id in altars) {
            val type = locTypes[id] ?: continue
            onOpLocU(type) { offerBones(it.loc, it.objType) }
        }
        val burners = locsOf(TeamHouses.BURNERS) + locsOf(TeamHouses.BURNERS).map { it + 1 }
        onOp(burners, "Light") { loc -> lightBurner(loc) }
        onOp(burners, "Re-light") { loc -> lightBurner(loc) }
        onOp(burners, "Remove") { loc -> with(building) { remove(loc) } }
        for (id in burners) {
            val type = locTypes[id] ?: continue
            onOpLocU(type) { lightBurner(it.loc) }
        }
    }

    private fun ProtectedAccess.pray(loc: BoundLocInfo) {
        spot(loc) ?: return
        if (player.stat(stats.prayer) >= player.statBase(stats.prayer)) {
            mes("You already have full Prayer points.")
            return
        }
        anim(poh_seqs.pray)
        statRestore(stats.prayer)
        mes("You recharge your Prayer points.")
    }

    /**
     * Bones on the house altar, one every 3 ticks while they last: the altar's bonus plus 50% for
     * each lit burner (Wiki: Chapel; tsps `Altars.Construction.js`).
     */
    private suspend fun ProtectedAccess.offerBones(loc: BoundLocInfo, obj: ObjType) {
        val bone = PrayerBones.forObj(obj)
        if (bone == null) {
            mes("Nothing interesting happens.")
            return
        }
        while (true) {
            val spot = spot(loc) ?: return
            val bonus = ALTAR_BONUS[spot.piece] ?: return
            if (inv.count(objTypes[bone.obj]) == 0) {
                return
            }
            anim(poh_seqs.offer_bones)
            delay(OFFER_TICKS)
            val now = spot(loc, quiet = true) ?: return
            if (invDel(inv, objTypes[bone.obj], 1).failure) {
                return
            }
            val burners = litBurners(now)
            val xp = bone.xp * (bonus + burners * BURNER_BONUS) * xpMods.get(player, stats.prayer)
            statAdvance(stats.prayer, xp)
            spotanimMap(world, poh_spotanims.offer_bones, loc.coords)
            spam(OFFERING_MESSAGES[burners.coerceIn(0, 2)])
        }
    }

    /** The lit burners in the altar's room: both of a lamp space's when it is lit. */
    private fun litBurners(spot: Spot): Int {
        val room = spot.house.room(spot.pos) ?: return 0
        var lit = 0
        for ((hotspot, piece) in room.furniture) {
            if (piece in TeamHouses.BURNERS && houses.isLit(spot.copy.owner, spot.pos, hotspot)) {
                lit +=
                    houses
                        .hotspotPlacements(spot.copy, spot.house, spot.pos, hotspot)
                        .size
                        .coerceAtLeast(1)
            }
        }
        return lit.coerceAtMost(2)
    }

    /** Light: a tinderbox and clean marrentill, Firemaking 30 (Wiki: Incense burner). */
    private fun ProtectedAccess.lightBurner(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        if (spot.piece !in TeamHouses.BURNERS) {
            return
        }
        if (inv.count(objTypes[poh_objs.tinderbox]) == 0) {
            mes("You need a tinderbox to light the fire.")
            return
        }
        val level = player.stat(stats.firemaking)
        if (level < BURNER_LEVEL) {
            mes("You need Firemaking level $BURNER_LEVEL to light incense.")
            return
        }
        if (invDel(inv, objTypes[poh_objs.marrentill], 1).failure) {
            mes("Incense burners must be lit with Marrentill.")
            return
        }
        anim(poh_seqs.light_torch)
        spam("You burn some marrentill in the incense burner.")
        val until = mapClock + BURNER_TICKS + level + random.of(0, level)
        houses.light(spot.copy.owner, spot.pos, spot.hotspot, until)
    }

    // ---- Achievement gallery and quest hall: jewellery box, mounted glory ----

    private fun ScriptContext.registerGallery() {
        for ((key, slots) in JEWELLERY_BOXES) {
            onOp(locsOf(key), "Teleport Menu") { loc -> jewelleryMenu(loc, slots) }
        }
        val glory = locsOf("MOUNTED_AMULET_OF_GLORY")
        for ((label, placeKey) in GLORY) {
            onOp(glory, label) { loc ->
                spot(loc) ?: return@onOp
                val place = placeKey?.let(::placeByKey)
                if (place == null) {
                    mes("$label is not on the Isle of Souls.")
                    return@onOp
                }
                teleport(place)
            }
        }
    }

    /** The box's destinations that the isle has, as far as its tier reaches (tsps order). */
    private suspend fun ProtectedAccess.jewelleryMenu(loc: BoundLocInfo, slots: Int) {
        spot(loc) ?: return
        val offered =
            JEWELLERY.take(slots).mapNotNull { (label, key) ->
                key?.let(::placeByKey)?.let { label to it }
            }
        if (offered.isEmpty()) {
            mes("None of this box's destinations are on the Isle of Souls.")
            return
        }
        val picked = menu("Jewellery Box", hotkeys = true, offered.map { it.first })
        val place = offered.getOrNull(picked)?.second ?: return
        ifClose()
        teleport(place)
    }

    // ---- Portal chamber and portal nexus ----

    private fun ScriptContext.registerPortals() {
        onOp(locsOf("TELEPORT_FOCUS", "GREATER_TELEPORT_FOCUS"), "Direct-portal") { loc ->
            directPortal(loc)
        }
        val directed = TeamHouses.DIRECTED_PORTALS.values.flatten().toSet()
        onOp(directed, "Enter") { loc -> enterPortal(loc) }
        onOp(directed, "Remove") { loc -> with(building) { remove(loc) } }
        val nexus = locsOf(NEXUSES)
        onOp(nexus, "Teleport Menu") { loc -> nexusMenu(loc) }
        onOp(nexus, "Teleport") { loc -> nexusLast(loc) }
        onOp(nexus, "Configuration") { loc ->
            spot(loc) ?: return@onOp
            mes(
                "On the isle the nexus reaches every place the isle's teleports know; there is nothing to set."
            )
        }
    }

    /** "Direct-portal": which portal, then where it goes (the nexus's places). */
    private suspend fun ProtectedAccess.directPortal(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        val room = spot.house.room(spot.pos) ?: return
        val portals = PORTAL_HOTSPOTS.filter { room.furniture[it] != null }
        if (portals.isEmpty()) {
            mesbox("There are no portal frames in this room to direct.")
            return
        }
        val labels =
            portals.map { hotspot ->
                val target =
                    spot.house.portals[spot.house.portalKey(spot.pos, hotspot)]?.let(::placeByKey)
                "Portal ${hotspot.last()}: ${target?.name ?: "nowhere"}"
            }
        val which = menu("Direct which portal?", hotkeys = true, labels)
        val hotspot = portals.getOrNull(which) ?: return
        val place = choosePlace("Direct the portal to") ?: return
        val owner = spot.copy.owner
        houses.house(owner).portals[spot.house.portalKey(spot.pos, hotspot)] = place.key
        houses.changed(owner)
        houses.refreshRoom(owner, spot.pos)
        mes("The portal is now directed to ${place.name}.")
    }

    private suspend fun ProtectedAccess.enterPortal(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        val key = spot.house.portals[spot.house.portalKey(spot.pos, spot.hotspot)]
        val place = key?.let(::placeByKey)
        if (place == null) {
            mesbox("This portal is not directed anywhere. Use the teleport focus to direct it.")
            return
        }
        teleport(place)
    }

    private suspend fun ProtectedAccess.nexusMenu(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        val place = choosePlace("Portal Nexus") ?: return
        val owner = spot.copy.owner
        houses.house(owner).nexusLast = place.key
        houses.changed(owner)
        ifClose()
        teleport(place)
        tracker.complete(player, ConstructionTasks.TASK_NEXUS)
    }

    private suspend fun ProtectedAccess.nexusLast(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        val place = spot.house.nexusLast?.let(::placeByKey)
        if (place == null) {
            mes("The nexus has not taken you anywhere yet. Use its Teleport Menu first.")
            return
        }
        teleport(place)
        tracker.complete(player, ConstructionTasks.TASK_NEXUS)
    }

    /** Every isle place the teleport relics know, under their headings. */
    private val placeGroups by lazy { TeleportRelic.entries.flatMap { places.groups(it) } }

    private fun placeByKey(key: String): RelicPlace? =
        placeGroups.firstNotNullOfOrNull { group -> group.places.firstOrNull { it.key == key } }

    private suspend fun ProtectedAccess.choosePlace(title: String): RelicPlace? {
        val group =
            placeGroups.getOrNull(menu(title, hotkeys = true, placeGroups.map { it.title }))
                ?: return null
        val place =
            group.places.getOrNull(menu(group.title, hotkeys = true, group.places.map { it.name }))
        ifClose()
        return place
    }

    /** As the relics teleport (`LeagueTeleportRelics`): the standard spell's look, 3 ticks. */
    private suspend fun ProtectedAccess.teleport(place: RelicPlace) {
        place.refusal(player)?.let { reason ->
            mes(reason)
            return
        }
        val dest = places.landing(place)
        anim(poh_seqs.cast_teleport)
        spotanim(poh_spotanims.teleport, height = SPOTANIM_HEIGHT)
        soundSynth(synths.teleport_all)
        beginTeleport(TELEPORT_TICKS)
        delay(TELEPORT_TICKS)
        telejump(dest)
        soundSynth(synths.teleport_reverse)
        anim(poh_seqs.cast_teleport_reverse)
        resetSpotanim()
        place.dungeon?.let { publish(DungeonEntered(player, it)) }
    }

    // ---- Kitchen ----

    private fun ScriptContext.registerKitchen() {
        for ((key, items) in LARDERS) {
            onOp(locsOf(key), "Search") { loc -> takeFrom(loc, "Larder", items) }
        }
        for ((key, items) in SHELVES) {
            onOp(locsOf(key), "Search") { loc -> takeFrom(loc, "Shelves", items) }
        }
        for (id in locsOf(SINKS)) {
            val type = locTypes[id] ?: continue
            for ((empty, full) in VESSELS) {
                onOpLocU(type, objTypes[empty]) { fill(it.loc, empty, full) }
            }
        }
    }

    /** Four at a time, with More... (tsps, as captured); each item is free and unlimited. */
    private suspend fun ProtectedAccess.takeFrom(
        loc: BoundLocInfo,
        title: String,
        items: List<Pair<String, Int>>,
    ) {
        spot(loc) ?: return
        var page = 0
        while (true) {
            val shown = items.drop(page * 4).take(4)
            val more = items.size > (page + 1) * 4 || page > 0
            val labels = shown.map { it.first } + if (more) listOf("More...") else emptyList()
            val picked = choiceMenu(title, labels)
            if (picked < 0) {
                return
            }
            if (picked == shown.size) {
                page = if ((page + 1) * 4 < items.size) page + 1 else 0
                continue
            }
            val obj = objTypes[shown[picked].second] ?: return
            if (inv.isFull()) {
                mes("You don't have enough inventory space.")
                return
            }
            invAdd(inv, obj, 1)
            return
        }
    }

    /** Fills every empty one of [empty] carried, as a sink or pump does. */
    private fun ProtectedAccess.fill(loc: BoundLocInfo, empty: ObjType, full: ObjType) {
        spot(loc) ?: return
        val count = inv.count(objTypes[empty])
        if (count == 0) {
            return
        }
        invDel(inv, objTypes[empty], count)
        invAdd(inv, objTypes[full], count)
        mes("You fill the ${objTypes[empty].name.lowercase()} with water.")
    }

    /** A chat menu of up to five [labels]; the pick (0-based), or `-1` if none was made. */
    private suspend fun ProtectedAccess.choiceMenu(title: String, labels: List<String>): Int =
        when (labels.size) {
            0 -> -1
            1 -> 0
            2 -> choice2(labels[0], 0, labels[1], 1, title = title)
            3 -> choice3(labels[0], 0, labels[1], 1, labels[2], 2, title = title)
            4 -> choice4(labels[0], 0, labels[1], 1, labels[2], 2, labels[3], 3, title = title)
            else ->
                choice5(
                    labels[0],
                    0,
                    labels[1],
                    1,
                    labels[2],
                    2,
                    labels[3],
                    3,
                    labels[4],
                    4,
                    title = title,
                )
        }

    // ---- Workshop: tool stores and workbench ----

    private fun ScriptContext.registerWorkshop() {
        for ((loc, tools) in TOOL_STORES) {
            onOp(listOf(loc), "Search") { bound ->
                takeFrom(bound, "Tools", tools.map { id -> (objTypes[id]?.name ?: "Tool") to id })
            }
        }
        onOp(locsOf(building.workbench.benches.keys), "Work-at") { loc -> workAt(loc) }
    }

    /**
     * Work-at: the categories (interface 397, script 348), then the category's furniture in the
     * build menu's flatpack mode; a flatpack takes the piece's materials and gives its experience
     * (tsps `Workbench.Construction.js`).
     */
    private suspend fun ProtectedAccess.workAt(loc: BoundLocInfo) {
        val spot = spot(loc) ?: return
        val limit = building.workbench.benches[spot.piece] ?: return
        val categories = building.workbench.categories
        ifOpenMainModal(poh_interfaces.furniture_menu)
        runClientScript(
            CATEGORY_SCRIPT,
            poh_components.furniture_menu_list.packed,
            poh_components.furniture_menu_scrollbar.packed,
        )
        ifSetEvents(poh_components.furniture_menu_list, 0..CATEGORY_ROWS, IfEvent.PauseButton)
        val category = categories.getOrNull(pauseButton().subcomponent / 3)
        ifClose()
        category ?: return
        val choices = category.flatpacks.mapNotNull { (key, _) -> data.furniture[key] }
        if (choices.isEmpty()) {
            return
        }
        ifOpenMainModal(poh_interfaces.furniture_creation)
        choices.forEachIndexed { index, piece ->
            val ok = piece.level <= limit && building.buildRefusal(player, null, piece) == null
            runClientScript(
                HouseBuilding.FURNITURE_ENTRY_SCRIPT,
                index + 1,
                piece.row,
                piece.level,
                flatpackText(piece),
                if (ok) 1 else 0,
            )
        }
        runClientScript(HouseBuilding.FURNITURE_LIST_SCRIPT, choices.size, 1)
        ifSetEvents(poh_components.furniture_contents, 1..choices.size, IfEvent.PauseButton)
        val piece = choices.getOrNull(pauseButton().subcomponent - 1)
        ifClose()
        piece ?: return
        if (piece.level > limit) {
            mes("This workbench can only make furniture up to level $limit.")
            return
        }
        val refusal = building.buildRefusal(player, null, piece)
        if (
            refusal != null || building.flatpackHeld(player, piece) != null && !hasMaterials(piece)
        ) {
            refusal?.let { with(building) { refuse(it) } }
            return
        }
        anim(poh_seqs.build)
        soundSynth(poh_synths.build)
        delay(FLATPACK_TICKS)
        if (building.buildRefusal(player, null, piece) != null) {
            return
        }
        val flatpack = objTypes[building.workbench.flatpackOf.getValue(piece.key)] ?: return
        with(building) {
            takeMaterials(piece)
            rewardBuild(piece)
        }
        invAdd(inv, flatpack, 1)
    }

    /** Whether [player] carries [piece]'s materials themselves (not just its flatpack). */
    private fun ProtectedAccess.hasMaterials(piece: Furniture): Boolean =
        piece.materials.all { m ->
            m.obj == HouseBuilding.NAILS_ANY ||
                inv.count(objTypes[m.obj] ?: return@all false) >= m.count
        }

    private fun flatpackText(piece: Furniture): String {
        val name = piece.name.lowercase().replaceFirstChar { it.uppercase() }
        val lines =
            piece.materials.take(4).map { "${objTypes[it.obj]?.name ?: "Nails"}: ${it.count}" }
        return name + "|" + (lines + List(4) { "" }).take(4).joinToString("<br>")
    }

    // ---- Study: lecterns and tablets ----

    private fun ScriptContext.registerStudy() {
        for ((key, enumId) in LECTERNS) {
            onOp(locsOf(key), "Study") { loc -> study(loc, enumId) }
        }
        for (tab in poh_components.teletabs_tabs.withIndex()) {
            onIfModalButton(tab.value) { pickTablet(player, tab.index + 1) }
        }
        onIfModalButton(poh_components.teletabs_make_1) { setAmount(player, 1) }
        onIfModalButton(poh_components.teletabs_make_5) { setAmount(player, 5) }
        onIfModalButton(poh_components.teletabs_make_10) { setAmount(player, 10) }
        onIfModalButton(poh_components.teletabs_make_all) { setAmount(player, MAKE_ALL) }
        onIfModalButton(poh_components.teletabs_make_x) { setAmount(player, MAKE_ALL) }
        onIfModalButton(poh_components.teletabs_confirm) {
            val tablets = lecterns.remove(player.accountId) ?: return@onIfModalButton
            val slot = lecternTablet[player.accountId] ?: 0
            val tablet = tablets.getOrNull(slot - 1) ?: return@onIfModalButton
            val amount = lecternAmount[player.accountId] ?: 1
            player.ifClose(eventBus)
            launchMake(player, tablet, amount)
        }
        // Breaking the teleport tablets the isle has places for.
        for ((tablet, spell) in TABLET_SPELLS) {
            val type = objTypes[tablet] ?: continue
            onOpHeld1(type) { breakTablet(type, spell) }
        }
    }

    private fun launchMake(player: Player, tablet: ObjType, amount: Int) {
        launcher.launch(player) { makeTablets(tablet, amount) }
    }

    /** Study: the lectern's tablets (its cache enum) in interface 403 (tsps, as captured). */
    private fun ProtectedAccess.study(loc: BoundLocInfo, enumId: Int) {
        spot(loc) ?: return
        val enum = enumTypes[enumId] ?: return
        val tablets =
            enum.primitiveMap.entries
                .sortedBy { (it.key as? Int) ?: 0 }
                .mapNotNull { entry ->
                    val id =
                        (entry.value as? Int)
                            ?: (entry.value as? ObjType)?.id
                            ?: return@mapNotNull null
                    objTypes[id]
                }
        lecterns[player.accountId] = tablets
        VarPlayerIntMapSetter.set(player, poh_varbits.tablet_spellbook, 0)
        VarPlayerIntMapSetter.set(player, poh_varps.teletab_enum, enumId)
        VarPlayerIntMapSetter.set(
            player,
            poh_varbits.tablet_to_make,
            lecternTablet[player.accountId] ?: 0,
        )
        VarPlayerIntMapSetter.set(
            player,
            poh_varps.makexcrafting,
            lecternAmount[player.accountId] ?: 1,
        )
        ifOpenMainModal(poh_interfaces.teletabs)
    }

    private fun pickTablet(player: Player, slot: Int) {
        val tablets = lecterns[player.accountId] ?: return
        if (slot > tablets.size) {
            return
        }
        lecternTablet[player.accountId] = slot
        VarPlayerIntMapSetter.set(player, poh_varbits.tablet_to_make, slot)
    }

    private fun setAmount(player: Player, amount: Int) {
        val value =
            if (amount == MAKE_ALL) player.inv.count(objTypes[poh_objs.soft_clay]).coerceAtLeast(1)
            else amount
        lecternAmount[player.accountId] = value
        VarPlayerIntMapSetter.set(player, poh_varps.makexcrafting, value)
    }

    /** One tablet every 4 ticks: soft clay and the runes, Magic experience (Wiki: Magic tablet). */
    private suspend fun ProtectedAccess.makeTablets(tablet: ObjType, amount: Int) {
        val recipe = TABLETS[tablet.id]
        if (recipe == null) {
            mes("That tablet has no use on the Isle of Souls.")
            return
        }
        repeat(amount) {
            if (houses.copyOf(player) == null) {
                return
            }
            if (player.stat(stats.magic) < recipe.level) {
                mes("You need a Magic level of ${recipe.level} to make that tablet.")
                return
            }
            if (inv.count(objTypes[poh_objs.soft_clay]) == 0) {
                mes("You need some soft clay to use this lectern.")
                return
            }
            val missing =
                recipe.runes.firstOrNull { (rune, count) ->
                    inv.count(objTypes[rune] ?: return@firstOrNull true) < count
                }
            if (missing != null) {
                mes(
                    "You do not have enough ${objTypes[missing.first]?.name ?: "runes"}s to make that tablet."
                )
                return
            }
            anim(poh_seqs.create_tablet)
            delay(1)
            invDel(inv, objTypes[poh_objs.soft_clay], 1)
            for ((rune, count) in recipe.runes) {
                invDel(inv, objTypes[rune]!!, count)
            }
            invAdd(inv, tablet, 1)
            statAdvance(stats.magic, recipe.xp * xpMods.get(player, stats.magic))
            delay(TABLET_INTERVAL - 1)
        }
    }

    private suspend fun ProtectedAccess.breakTablet(type: ObjType, spell: ObjType) {
        val dest = destinations.destination(spell)
        if (dest == null) {
            mes("That tablet has nowhere to take you on the Isle of Souls.")
            return
        }
        if (invDel(inv, type, 1).failure) {
            return
        }
        anim(poh_seqs.smash_tablet)
        beginTeleport(TABLET_TICKS + 1)
        delay(1)
        anim(poh_seqs.absorb_tablet)
        spotanim(poh_spotanims.tablet)
        soundSynth(synths.teleport_all)
        delay(TABLET_TICKS)
        telejump(dest)
        resetAnim()
        resetSpotanim()
    }

    // ---- Upgrades ----

    /** "Upgrade" on pools, tool stores, jewellery boxes and the nexus: building mode's upgrade. */
    private fun ScriptContext.registerUpgrades() {
        val ids =
            data.allFurnitureLocs.flatMap { id ->
                listOf(id) + (locTypes[id]?.multiLoc?.map { it.toInt() } ?: emptyList())
            }
        onOp(ids.filter { it >= 0 }.toSet(), "Upgrade") { loc -> with(building) { upgrade(loc) } }
        // Multiloc variants (the jewellery box) are only reached through their own ids.
        val variants =
            data.allFurnitureLocs.flatMap { id ->
                locTypes[id]?.multiLoc?.map { it.toInt() } ?: emptyList()
            }
        onOp(variants.filter { it >= 0 }.toSet(), "Remove") { loc ->
            with(building) { remove(loc) }
        }
    }

    private class Tablet(val level: Int, val xp: Double, val runes: List<Pair<Int, Int>>)

    companion object {
        private const val FULL_SPECIAL = 1000
        private const val OFFER_TICKS = 3
        private const val BURNER_LEVEL = 30
        private const val BURNER_TICKS = 200
        private const val BURNER_BONUS = 0.5
        private const val TELEPORT_TICKS = 3
        private const val TABLET_TICKS = 2
        private const val TABLET_INTERVAL = 4
        private const val SPOTANIM_HEIGHT = 92
        private const val CATEGORY_SCRIPT = 348
        private const val CATEGORY_ROWS = 48
        private const val FLATPACK_TICKS = 4
        private const val MAKE_ALL = -1

        private val POOLS =
            mapOf(
                "RESTORATION_POOL" to 0,
                "REVITALISATION_POOL" to 1,
                "REJUVENATION_POOL" to 2,
                "FANCY_REJUVENATION_POOL" to 3,
                "ORNATE_REJUVENATION_POOL" to 4,
            )

        /** Each altar's multiple of a bone's experience (Wiki: Chapel). */
        private val ALTAR_BONUS =
            mapOf(
                "OAK_ALTAR" to 1.0,
                "TEAK_ALTAR" to 1.1,
                "CLOTH_ALTAR" to 1.25,
                "MAHOGANY_ALTAR" to 1.5,
                "LIMESTONE_ALTAR" to 1.75,
                "MARBLE_ALTAR" to 2.0,
                "GILDED_ALTAR" to 2.5,
            )

        private val OFFERING_MESSAGES =
            listOf(
                "The gods accept your offering.",
                "The gods are pleased with your offering.",
                "The gods are very pleased with your offering.",
            )

        private val JEWELLERY_BOXES =
            mapOf(
                "BASIC_JEWELLERY_BOX" to 9,
                "FANCY_JEWELLERY_BOX" to 19,
                "ORNATE_JEWELLERY_BOX" to 27,
            )

        /**
         * The box's 27 destinations in its own order (tsps `jewellery-box.json`), each with the
         * isle place it goes to, or `null` where the isle has no such place.
         */
        private val JEWELLERY: List<Pair<String, String?>> =
            listOf(
                "Emir's Arena" to null,
                "Castle Wars" to null,
                "Ferox Enclave" to null,
                "Fortis Colosseum" to "minigame_colosseum",
                "Burthorpe" to null,
                "Barbarian Outpost" to null,
                "Corporeal Beast" to null,
                "Tears of Guthix" to null,
                "Wintertodt Camp" to null,
                "Warriors' Guild" to null,
                "Champions' Guild" to null,
                "Monastery" to null,
                "Ranging Guild" to null,
                "Fishing Guild" to null,
                "Mining Guild" to "skill_mining_guild",
                "Crafting Guild" to null,
                "Cooking Guild" to null,
                "Woodcutting Guild" to null,
                "Farming Guild" to "skill_farm",
                "Miscellania" to null,
                "Grand Exchange" to "bank_soul_wars",
                "Falador Park" to null,
                "Dondakan's Rock" to null,
                "Edgeville" to "bank_soul_wars",
                "Karamja" to "skill_agility_arena",
                "Draynor Village" to null,
                "Al Kharid" to "boss_kalphite_queen",
            )

        /**
         * The mounted glory's four ops, each to an isle place (guesses: the lobby for Edgeville,
         * Brimhaven's arena for Karamja, the Kalphite Lair for Al Kharid; Draynor has none).
         */
        private val GLORY: List<Pair<String, String?>> =
            listOf(
                "Edgeville" to "bank_soul_wars",
                "Karamja" to "skill_agility_arena",
                "Draynor Village" to null,
                "Al Kharid" to "boss_kalphite_queen",
            )

        private val PORTAL_HOTSPOTS = listOf("PORTAL_1", "PORTAL_2", "PORTAL_3")
        private val NEXUSES =
            listOf("MARBLE_PORTAL_NEXUS", "GILDED_PORTAL_NEXUS", "CRYSTALLINE_PORTAL_NEXUS")

        /** Larders and shelves (tsps `kitchen.json`, from the Wiki and captures). */
        private val LARDERS: Map<String, List<Pair<String, Int>>> =
            mapOf(
                "WOODEN_LARDER" to listOf("Tea" to 7738, "Milk" to 1927),
                "OAK_LARDER" to
                    listOf("Tea" to 7738, "Milk" to 1927, "Egg" to 1944, "Flour" to 1933),
                "TEAK_LARDER" to
                    listOf(
                        "Tea" to 7738,
                        "Milk" to 1927,
                        "Egg" to 1944,
                        "Flour" to 1933,
                        "Potatoes" to 1942,
                        "Garlic" to 1550,
                        "Onions" to 1957,
                        "Cheese" to 1985,
                    ),
            )

        private val SHELVES: Map<String, List<Pair<String, Int>>> =
            mapOf(
                "WOODEN_SHELVES_1" to listOf("Kettle" to 7688, "Teapot" to 7702, "Cup" to 7728),
                "WOODEN_SHELVES_2" to
                    listOf("Kettle" to 7688, "Teapot" to 7702, "Cup" to 7728, "Beer glass" to 1919),
                "WOODEN_SHELVES_3" to
                    listOf(
                        "Kettle" to 7688,
                        "Teapot" to 7702,
                        "Cup" to 7728,
                        "Beer glass" to 1919,
                        "Cake tin" to 1887,
                    ),
                "OAK_SHELVES_1" to
                    listOf(
                        "Kettle" to 7688,
                        "Teapot" to 7714,
                        "Cup" to 7732,
                        "Beer glass" to 1919,
                        "Cake tin" to 1887,
                        "Bowl" to 1923,
                    ),
                "OAK_SHELVES_2" to
                    listOf(
                        "Kettle" to 7688,
                        "Teapot" to 7714,
                        "Cup" to 7732,
                        "Beer glass" to 1919,
                        "Cake tin" to 1887,
                        "Bowl" to 1923,
                        "Pie dish" to 2313,
                    ),
                "TEAK_SHELVES_1" to
                    listOf(
                        "Kettle" to 7688,
                        "Teapot" to 7726,
                        "Cup" to 7735,
                        "Beer glass" to 1919,
                        "Cake tin" to 1887,
                        "Bowl" to 1923,
                        "Pie dish" to 2313,
                        "Pot" to 1931,
                    ),
                "TEAK_SHELVES_2" to
                    listOf(
                        "Kettle" to 7688,
                        "Teapot" to 7726,
                        "Cup" to 7735,
                        "Beer glass" to 1919,
                        "Cake tin" to 1887,
                        "Bowl" to 1923,
                        "Pie dish" to 2313,
                        "Pot" to 1931,
                        "Chef's hat" to 1949,
                    ),
            )

        private val SINKS = listOf("PUMP_AND_DRAIN", "PUMP_AND_TUB", "SINK")

        private val VESSELS =
            listOf(
                poh_objs.bucket_empty to poh_objs.bucket_water,
                poh_objs.jug_empty to poh_objs.jug_water,
                poh_objs.bowl_empty to poh_objs.bowl_water,
                poh_objs.vial_empty to poh_objs.vial_water,
            )

        /** Each tool rack loc's tools (tsps `workshop.json`, from the Wiki and captures). */
        private val TOOL_STORES: Map<Int, List<Int>> =
            mapOf(
                6786 to listOf(8794, 2347, 1755, 1735),
                6787 to listOf(1925, 946, 952, 590),
                6788 to listOf(1757, 1785, 1733),
                6789 to listOf(1595, 1597, 1592, 1599, 11065, 5523),
                6790 to listOf(5341, 952, 5325, 5343, 5340, 5329),
            )

        /** Each lectern's tablet list, a cache enum (tsps `lectern.json`). */
        private val LECTERNS =
            mapOf(
                "OAK_LECTERN" to 4108,
                "EAGLE_LECTERN" to 4178,
                "DEMON_LECTERN" to 4179,
                "TEAK_EAGLE_LECTERN" to 5267,
                "TEAK_DEMON_LECTERN" to 5268,
                "MAHOGANY_EAGLE_LECTERN" to 5269,
                "MAHOGANY_DEMON_LECTERN" to 5270,
                "MARBLE_LECTERN" to 5271,
            )

        private const val AIR = 556
        private const val WATER = 555
        private const val EARTH = 557
        private const val FIRE = 554
        private const val LAW = 563

        /**
         * The tablets the isle makes: the teleports it has places for, and the house tablet
         * (levels, experience and runes from the Wiki via tsps `lectern.json`).
         */
        private val TABLETS: Map<Int, Tablet> =
            mapOf(
                8007 to Tablet(25, 35.0, listOf(AIR to 3, FIRE to 1, LAW to 1)),
                8008 to Tablet(31, 41.0, listOf(AIR to 3, EARTH to 1, LAW to 1)),
                8009 to Tablet(37, 48.0, listOf(AIR to 3, WATER to 1, LAW to 1)),
                8010 to Tablet(45, 55.5, listOf(AIR to 5, LAW to 1)),
                8011 to Tablet(51, 61.0, listOf(WATER to 2, LAW to 2)),
                8012 to Tablet(58, 68.0, listOf(EARTH to 2, LAW to 2)),
                8013 to Tablet(40, 30.0, listOf(AIR to 1, EARTH to 1, LAW to 1)),
                28790 to Tablet(48, 58.0, listOf(FIRE to 1, WATER to 1, LAW to 2)),
                28824 to Tablet(54, 64.0, listOf(EARTH to 1, FIRE to 1, LAW to 2)),
            )

        /** The teleport tablets and the spell whose isle destination each takes the player to. */
        private val TABLET_SPELLS: Map<Int, ObjType> by lazy {
            mapOf(
                8007 to org.rsmod.api.config.refs.objs.spell_varrock_teleport,
                8008 to org.rsmod.api.config.refs.objs.spell_lumbridge_teleport,
                8009 to org.rsmod.api.config.refs.objs.spell_falador_teleport,
                8010 to org.rsmod.api.config.refs.objs.spell_camelot_teleport,
                8011 to org.rsmod.api.config.refs.objs.spell_ardougne_teleport,
                8012 to org.rsmod.api.config.refs.objs.spell_watchtower_teleport,
                28790 to org.rsmod.api.config.refs.objs.spell_kourendcastle_teleport,
                28824 to org.rsmod.api.config.refs.objs.spell_civitas_fortis_teleport,
            )
        }
    }
}
