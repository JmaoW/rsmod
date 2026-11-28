package org.rsmod.api.player.bonus

import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.varobjs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * The darts a loaded blowpipe (toxic or Drygore) holds, kept in its obj vars in the toxic
 * blowpipe's bits: the kind as an index into [DARTS] (1 up, 0 none), and the count. Shared by
 * [WornBonuses] (the dart's ranged strength) and the blowpipes' content modules (loading, checking,
 * shooting).
 *
 * The cache has no table of which index is which dart, so the order here is this server's own;
 * anything that loads a blowpipe must write it through [vars].
 */
public object BlowpipeDarts {
    /** The unpoisoned darts a blowpipe takes, in the order of their index (from 1). */
    public val DARTS: List<ObjType> by lazy {
        listOf(
            objs.bronze_dart,
            objs.iron_dart,
            objs.steel_dart,
            objs.black_dart,
            objs.mithril_dart,
            objs.adamant_dart,
            objs.rune_dart,
            objs.amethyst_dart,
            objs.dragon_dart,
        )
    }

    public fun darts(obj: InvObj?): Int =
        obj?.vars?.getBits(varobjs.snakeboss_blowpipe_dartcount.bits) ?: 0

    /** The kind of dart [obj] holds, or null if none. */
    public fun dartType(obj: InvObj?): ObjType? {
        val index = obj?.vars?.getBits(varobjs.snakeboss_blowpipe_darrtype.bits) ?: 0
        return DARTS.getOrNull(index - 1)
    }

    /** The dart [obj] holds, or null if it holds none. */
    public fun loadedDart(obj: InvObj?): ObjType? = if (darts(obj) > 0) dartType(obj) else null

    /**
     * [from] with its dart bits set to [count] of [dart] (none when [dart] is null, [count] is 0 or
     * [dart] is not one of [DARTS]). Other bits (the toxic blowpipe's scales) are kept.
     */
    public fun vars(from: Int, dart: ObjType?, count: Int): Int {
        val index =
            if (dart == null || count <= 0) 0 else DARTS.indexOfFirst { it.id == dart.id } + 1
        var vars = from.withBits(varobjs.snakeboss_blowpipe_darrtype.bits, index)
        vars =
            vars.withBits(varobjs.snakeboss_blowpipe_dartcount.bits, if (index == 0) 0 else count)
        return vars
    }
}
