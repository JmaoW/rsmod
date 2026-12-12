package org.rsmod.content.areas.misc.isleofsouls.relics

import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.editors.struct.StructEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.struct.StructReferences
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs

/**
 * The cache locs a Pocket Workshop sets up. Each is a 1 by 1 version of its station (the altar is 2
 * by 1), named and opped so the station skills already treat it as one.
 */
object PocketWorkshopLocs : LocReferences() {
    /** "Furnace" with "Smelt" (the Wilderness resource area's). */
    val furnace = find("wilderness_resource_furnace")

    /** "Anvil" with "Smith". */
    val anvil = find("anvil")

    /** "Range" with "Cook" (Port Piscarilius'). */
    val range = find("piscarilius_range")

    /** "Spinning wheel" with "Spin". */
    val spinning_wheel = find("spinningwheel")

    /** "Altar" with "Pray-at", the usual 2 by 1 chapel altar. */
    val altar = find("altar")
}

object PocketWorkshopSpotanims : SpotanimReferences() {
    val open = find("league_5_pocket_kingdom_open")
    val close = find("league_5_pocket_kingdom_close")
}

/** The tier 7 relic struct (1126), named in `.data/symbols/struct.sym`. */
internal object PocketWorkshopStructs : StructReferences() {
    val pocket_kingdom = find("league_relic_pocket_kingdom")
}

/** The isle's wording for the relic that replaces Pocket Kingdom. Needs `packCache`. */
object PocketWorkshopTexts {
    const val NAME = "Pocket Workshop"

    const val DESCRIPTION =
        "- Receive a <col=ffffff>Pocket workshop</col>. Its <col=ffffff>Set up</col> option puts " +
            "a furnace, anvil, range, spinning wheel, sawmill or altar down next to you, " +
            "anywhere there is room.<br><br>" +
            "- Workshop stations take your materials straight from the bank and bank what you " +
            "make, and work twice as fast.<br><br>" +
            "- Only you and your teammate can use them, and they never block anyone's way. A " +
            "station packs itself away after 5 minutes unused, or when you walk away."
}

internal object PocketWorkshopStructEdits : StructEditor() {
    init {
        edit(PocketWorkshopStructs.pocket_kingdom) {
            param[RelicStructParams.name] = PocketWorkshopTexts.NAME
            param[RelicStructParams.description] = PocketWorkshopTexts.DESCRIPTION
        }
    }
}

/** The pocket kingdom item becomes the Pocket workshop. Needs `packCache`. */
internal object PocketWorkshopObjEdits : ObjEditor() {
    init {
        edit(isle_objs.pocket_workshop) {
            name = "Pocket workshop"
            desc = "A whole workshop that folds up small enough to carry."
            iop1 = "Set up"
            iop2 = "Last-station"
            iop5 = "Destroy"
        }
    }
}
