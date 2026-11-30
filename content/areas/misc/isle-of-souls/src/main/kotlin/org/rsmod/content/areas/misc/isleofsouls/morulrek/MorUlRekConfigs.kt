package org.rsmod.content.areas.misc.isleofsouls.morulrek

import jakarta.inject.Inject
import org.rsmod.api.config.refs.content
import org.rsmod.api.market.MarketPrices
import org.rsmod.api.shops.config.ShopParams
import org.rsmod.api.shops.operation.ObjCurrencyShopOperations
import org.rsmod.api.shops.restock.ShopRestockProcess
import org.rsmod.api.type.editors.inv.InvEditor
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.currency.CurrencyReferences
import org.rsmod.api.type.refs.inv.InvReferences
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.cave_objs
import org.rsmod.game.type.inv.InvScope
import org.rsmod.game.type.inv.InvStackType
import org.rsmod.game.type.obj.ObjTypeList

typealias morulrek_locs = MorUlRekLocs

typealias morulrek_npcs = MorUlRekNpcs

typealias morulrek_invs = MorUlRekInvs

typealias morulrek_objs = MorUlRekObjs

object MorUlRekLocs : LocReferences() {
    /** The five "Hot vent door"s between the outer city and the inner city ("Pass"). */
    val hot_vent_door = find("tzhaar_city_passthrough")
}

object MorUlRekNpcs : NpcReferences() {
    /**
     * The TzHaar-Ket who stand by the hot vent doors and look for a fire cape. The cache has two
     * types of them (same name, same options); the map uses both.
     */
    val barrier_guard = find("tzhaar_guard_border")
    val barrier_guard_pool = find("tzhaar_guard_spawningpool")

    /**
     * TzHaar-Ket-Keh, who takes the fire cape for the Inferno. The map's npc is a multinpc that
     * shows [ket_keh_talk] ("Talk-to") until the player's `total_zuk_kills` is above `0`, then
     * [ket_keh_exchange] ("Talk-to", "Exchange"). Option clicks arrive on the base type.
     */
    val ket_keh = find("inferno_master")
    val ket_keh_talk = find("inferno_master_1op")
    val ket_keh_exchange = find("inferno_master_2op")

    /** TzHaar-Hur-Zal (equipment) and TzHaar-Hur-Rin (ore and gems), the inner city's shops. */
    val hur_zal = find("tzhaar_merchant_cityequipment")
    val hur_rin = find("tzhaar_merchant_cityoreandgem")

    /** TzHaar-Ket-Zuh (the outer city's bank) and TzHaar-Ket-Yil (the inner city's east bank). */
    val banker_west = find("tzhaar_banker1")
    val banker_east = find("tzhaar_banker2")
}

object MorUlRekInvs : InvReferences() {
    val equipment_shop = find("tzhaar_shop_cityequipment")
    val ore_and_gem_shop = find("tzhaar_shop_cityoreandgem")
}

object MorUlRekCurrencies : CurrencyReferences() {
    val tokkul = find("tokkul")
}

object MorUlRekObjs : ObjReferences() {
    val tin_ore = find("tin_ore")
    val copper_ore = find("copper_ore")
    val iron_ore = find("iron_ore")
    val silver_ore = find("silver_ore")
    val coal = find("coal")
    val gold_ore = find("gold_ore")
    val mithril_ore = find("mithril_ore")
    val adamantite_ore = find("adamantite_ore")
    val runite_ore = find("runite_ore")
    val uncut_sapphire = find("uncut_sapphire")
    val uncut_emerald = find("uncut_emerald")
    val uncut_ruby = find("uncut_ruby")
    val uncut_diamond = find("uncut_diamond")
    val uncut_onyx = find("uncut_onyx")
    val onyx_bolt_tips = find("xbows_bolt_tips_onyx")

    val toktz_xil_ul = find("tzhaar_throwingring")
    val toktz_xil_ak = find("tzhaar_splitsword")
    val toktz_xil_ek = find("tzhaar_knife")
    val tzhaar_ket_om = find("tzhaar_maul")
    val toktz_mej_tal = find("tzhaar_staff")
    val tzhaar_ket_em = find("tzhaar_mace")
    val obsidian_cape = find("tzhaar_cape_obsidian")
    val toktz_ket_xil = find("tzhaar_spikeshield")
    val obsidian_helmet = find("obsidian_helmet")
    val obsidian_platebody = find("obsidian_platebody")
    val obsidian_platelegs = find("obsidian_platelegs")
}

/** The inner city's shops, which take Tokkul in place of coins. */
class TokkulShopOperations
@Inject
constructor(objTypes: ObjTypeList, restockProcess: ShopRestockProcess, marketPrices: MarketPrices) :
    ObjCurrencyShopOperations(objTypes, restockProcess, marketPrices, cave_objs.tokkul, "tokkul")

/**
 * The stock of the two inner-city shops, from the wiki (the standard accounts' table, without
 * Karamja gloves). The cache's invs have a size but no stock. Left out: the ore shop's uncut
 * dragonstone, which the wiki lists with a stock of 0. Restock times are the wiki's, in ticks.
 * Needs `packCache`.
 */
internal object MorUlRekInvEdits : InvEditor() {
    init {
        edit(morulrek_invs.ore_and_gem_shop) {
            scope = InvScope.Shared
            stack = InvStackType.Always
            autoSize = true
            restock = true
            stock += stock(morulrek_objs.tin_ore, count = 25, restockCycles = 100)
            stock += stock(morulrek_objs.copper_ore, count = 25, restockCycles = 100)
            stock += stock(morulrek_objs.iron_ore, count = 15, restockCycles = 100)
            stock += stock(morulrek_objs.silver_ore, count = 12, restockCycles = 100)
            stock += stock(morulrek_objs.coal, count = 20, restockCycles = 100)
            stock += stock(morulrek_objs.gold_ore, count = 12, restockCycles = 100)
            stock += stock(morulrek_objs.mithril_ore, count = 4, restockCycles = 100)
            stock += stock(morulrek_objs.adamantite_ore, count = 2, restockCycles = 100)
            stock += stock(morulrek_objs.runite_ore, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.uncut_sapphire, count = 16, restockCycles = 100)
            stock += stock(morulrek_objs.uncut_emerald, count = 12, restockCycles = 300)
            stock += stock(morulrek_objs.uncut_ruby, count = 8, restockCycles = 500)
            stock += stock(morulrek_objs.uncut_diamond, count = 6, restockCycles = 1000)
            stock += stock(morulrek_objs.uncut_onyx, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.onyx_bolt_tips, count = 50, restockCycles = 100)
        }

        edit(morulrek_invs.equipment_shop) {
            scope = InvScope.Shared
            stack = InvStackType.Always
            autoSize = true
            restock = true
            stock += stock(morulrek_objs.toktz_xil_ul, count = 500, restockCycles = 10)
            stock += stock(morulrek_objs.toktz_xil_ak, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.toktz_xil_ek, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.tzhaar_ket_om, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.toktz_mej_tal, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.tzhaar_ket_em, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.obsidian_cape, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.toktz_ket_xil, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.obsidian_helmet, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.obsidian_platebody, count = 1, restockCycles = 100)
            stock += stock(morulrek_objs.obsidian_platelegs, count = 1, restockCycles = 100)
        }
    }
}

/**
 * The shopkeepers sell at 150% of an item's value and buy at 15%, prices moving 2% an item (the
 * wiki; percentages in tenths). Both TzHaar bankers join the generic banker content group, so
 * "Bank" and "Collect" work on them. Needs `packCache`.
 */
internal object MorUlRekNpcEdits : NpcEditor() {
    init {
        for (shopkeeper in listOf(morulrek_npcs.hur_zal, morulrek_npcs.hur_rin)) {
            edit(shopkeeper) {
                param[ShopParams.shop_sell_percentage] = SELL_PERCENTAGE
                param[ShopParams.shop_buy_percentage] = BUY_PERCENTAGE
                param[ShopParams.shop_change_percentage] = CHANGE_PERCENTAGE
            }
        }
        edit(morulrek_npcs.banker_west) { contentGroup = content.banker }
        edit(morulrek_npcs.banker_east) { contentGroup = content.banker }
    }

    const val SELL_PERCENTAGE = 1500
    const val BUY_PERCENTAGE = 150
    const val CHANGE_PERCENTAGE = 20
}
