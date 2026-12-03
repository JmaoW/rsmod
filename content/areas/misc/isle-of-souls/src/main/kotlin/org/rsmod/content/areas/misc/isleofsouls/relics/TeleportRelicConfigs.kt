package org.rsmod.content.areas.misc.isleofsouls.relics

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.editors.struct.StructEditor
import org.rsmod.api.type.refs.param.ParamReferences
import org.rsmod.api.type.refs.struct.StructReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.varp.VarpType

/**
 * The three tier 3 teleport relics, with their item and the varp that remembers the last place each
 * took the player (the [RelicPlace.key]'s hash code; `0` = none yet).
 */
enum class TeleportRelic(val relic: RelicItem, val item: ObjType, val lastPlace: VarpType) {
    ClueCompass(
        RelicItem.ClueCompass,
        isle_objs.clue_compass,
        TeleportRelicVarps.last_clue_compass,
    ),
    BankHeist(RelicItem.BankHeist, isle_objs.bankers_briefcase, TeleportRelicVarps.last_bank_heist),
    FairysFlight(
        RelicItem.FairysFlight,
        isle_objs.fairy_mushroom,
        TeleportRelicVarps.last_fairys_flight,
    ),
}

/** Needs `packCache`. */
internal object TeleportRelicVarpBuilder : VarpBuilder() {
    init {
        build("isle_relic_last_clue_compass") { permanent = true }
        build("isle_relic_last_bank_heist") { permanent = true }
        build("isle_relic_last_fairys_flight") { permanent = true }
    }
}

object TeleportRelicVarps : VarpReferences() {
    val last_clue_compass = find("isle_relic_last_clue_compass")
    val last_bank_heist = find("isle_relic_last_bank_heist")
    val last_fairys_flight = find("isle_relic_last_fairys_flight")
}

/** The relic struct params the Relics screen reads (see [RelicData.relicStructs]). */
internal object RelicStructParams : ParamReferences() {
    val name = find<String>("league_relic_name")
    val description = find<String>("league_relic_desc")
}

/** The tier 3 relic structs (1120, 1121, 1725), named in `.data/symbols/struct.sym`. */
internal object TeleportRelicStructs : StructReferences() {
    val clue_compass = find("league_relic_clue_compass")
    val bank_heist = find("league_relic_bank_heist")
    val fairys_flight = find("league_relic_fairys_flight")
}

/**
 * The isle's wording for the three relics on the Relics screen. The names stay; the descriptions
 * named STASH units, fairy rings, clue steps, area unlocks and the Wilderness, none of which the
 * isle has. Needs `packCache`.
 */
object TeleportRelicTexts {
    private const val LAST =
        "- The <col=ffffff>Last-destination</col> option takes you straight back to the last place " +
            "you chose."

    private const val ANYWHERE =
        "- This item works anywhere: in combat, in the Wilderness and inside instances. A place " +
            "that needs a level or an item to enter still needs it."

    const val CLUE_COMPASS =
        "- This item will allow you to <col=ffffff>Teleport</col> to the way into any boss, raid " +
            "or minigame, or into any slayer dungeon.<br><br>$LAST<br><br>$ANYWHERE"

    const val BANK_HEIST =
        "- This item will allow you to <col=ffffff>Teleport</col> to any bank chest, bank booth " +
            "or deposit box you can reach from the Isle of Souls.<br><br>$LAST<br><br>$ANYWHERE"

    const val FAIRYS_FLIGHT =
        "- This item will allow you to <col=ffffff>Teleport</col> to the isle's skilling spots: " +
            "its mines, trees, fishing shores and hunting grounds, the farm, the furnace, the " +
            "thieving ruins and more.<br><br>$LAST<br><br>$ANYWHERE"
}

internal object TeleportRelicStructEdits : StructEditor() {
    init {
        edit(TeleportRelicStructs.clue_compass) {
            param[RelicStructParams.description] = TeleportRelicTexts.CLUE_COMPASS
        }
        edit(TeleportRelicStructs.bank_heist) {
            param[RelicStructParams.description] = TeleportRelicTexts.BANK_HEIST
        }
        edit(TeleportRelicStructs.fairys_flight) {
            param[RelicStructParams.description] = TeleportRelicTexts.FAIRYS_FLIGHT
        }
    }
}

/**
 * The same three options on every item: Teleport, Wear and Last-destination in the pack, Teleport
 * and Last-destination when worn. The compass loses "Current-step" (no treasure trails) and the
 * mushroom its fairy ring, spirit tree and leprechaun options. The server only lets option 2 wear
 * an item, so the compass's and mushroom's wear options move there. Worn options cannot be taken
 * out of a cache item, only blanked; the client hides a blank one. Needs `packCache`.
 */
internal object TeleportRelicObjEdits : ObjEditor() {
    init {
        edit(isle_objs.bankers_briefcase) {
            desc = "Allows travel to every bank you can reach from the Isle of Souls."
        }
        edit(isle_objs.clue_compass) {
            desc = "A compass that points the way to the isle's greatest dangers."
            iop1 = "Teleport"
            iop2 = "Wear"
            iop3 = "Last-destination"
            iop5 = "Destroy"
            param[params.wear_op1] = "Teleport"
            param[params.wear_op2] = "Last-destination"
            param[params.wear_op3] = ""
        }
        edit(isle_objs.fairy_mushroom) {
            desc = "A squishy mushroom that knows every corner of the isle."
            iop1 = "Teleport"
            iop2 = "Wield"
            iop3 = "Last-destination"
            iop5 = "Destroy"
            param[params.wear_op1] = "Teleport"
            param[params.wear_op2] = "Last-destination"
            param[params.wear_op3] = ""
            param[params.wear_op4] = ""
        }
    }
}
