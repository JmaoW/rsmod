package org.rsmod.content.other.special.weapons.scripts.charge

import jakarta.inject.Inject
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.synths
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.bonus.BlowpipeDarts
import org.rsmod.api.player.events.ObjTaken
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.righthand
import org.rsmod.api.player.worn.HeldEquipResult
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onOpHeld2
import org.rsmod.api.script.onOpHeld3
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeld5
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * Loading and charging the toxic blowpipe and its Blazing (ornament) form (OSRS Wiki, "Toxic
 * blowpipe").
 * - Unpoisoned darts ([BlowpipeDarts.DARTS]) used on the empty or the loaded blowpipe load the
 *   whole stack, up to [MAX_DARTS]. The empty one becomes the loaded one.
 * - A different kind swaps: the darts it held go back to the inventory first (since 2020).
 * - Zulrah's scales used on either charge it the same way, up to [MAX_SCALES].
 * - **Check** tells its darts and scales; **Unload** gives the darts back, and the blowpipe goes
 *   back to empty if it holds no scales either.
 * - **Uncharge** asks first, then gives back all its darts and scales and leaves it empty (the
 *   wiki: "Uncharging the blowpipe will return all remaining darts and scales").
 * - **Wield** needs scales in it: it "cannot be wielded if it is uncharged".
 * - The Trailblazer reloaded ornament kit used on the empty toxic blowpipe makes the empty Blazing
 *   blowpipe; **Dismantle** on that one gives the blowpipe and the kit back ("can be reverted
 *   anytime, returning the blowpipe and kit"). The blowpipe must be empty first.
 * - **Dismantle** on the empty toxic blowpipe gives 20,000 Zulrah's scales, after a Yes/No (as the
 *   wiki's transcript for the fang). The fang's own Dismantle is the Isle of Souls Zulrah script's
 *   (`ZulrahScript`), which also counts its league task.
 * - Zulrah's scales picked up go straight into the blowpipe when it is the only scale-using item in
 *   the inventory (the wiki's changes, 7 October 2020: "This only applies if it is the only
 *   scale-using item in the player's inventory"). What does not fit stays in the inventory.
 * - Darts picked up go "directly into a blowpipe with matching contents even if the blowpipe is in
 *   your inventory rather than equipped" (24 August 2017), when "Ammo-picking behaviour" is on
 *   (`take_ammo_toggle`; on unless the player turned it off, see the login module's
 *   `PickingSettings`). A wielded blowpipe is filled first, then those in the inventory; the
 *   Drygore blowpipe too, as it keeps its darts the same way.
 *
 * The shot, and what it spends, are in `special-attacks` (`ToxicBlowpipeWeapons`,
 * `ToxicBlowpipeAmmo`); making the blowpipe from the fang is a Fletching recipe.
 *
 * Guesses (the wiki is silent): the empty blowpipe takes darts and turns into the loaded one,
 * scales go in all at once with no count dialog, the wording of the messages and of the Uncharge
 * question, the empty form on unloading with no scales left, that the Blazing blowpipe's Dismantle
 * is its revert, and that picked-up scales also go into an empty blowpipe (it uses scales too) but
 * not into a wielded one (the wiki speaks of the inventory only).
 */
class ToxicBlowpipeCharging @Inject constructor(private val objTypes: ObjTypeList) :
    PluginScript() {
    override fun ScriptContext.startup() {
        for ((empty, loaded) in FORMS) {
            for (dart in BlowpipeDarts.DARTS) {
                onOpHeldU(dart, empty) { load(dart, it.secondSlot, loaded) }
                onOpHeldU(dart, loaded) { load(dart, it.secondSlot, loaded) }
            }
            onOpHeld3(loaded) { check(it.obj) }
            onOpHeld4(loaded) { unload(it.slot, empty) }
            onOpHeld5(loaded) { uncharge(it.slot, empty) }
            onOpHeldU(objs.zulrahs_scales, empty) { charge(it.secondSlot, loaded) }
            onOpHeldU(objs.zulrahs_scales, loaded) { charge(it.secondSlot, loaded) }
            onOpWorn2(loaded) { player.righthand?.let { check(it) } }
            onOpHeld2(loaded) { wield(it.slot) }
        }
        onOpHeldU(objs.toxic_blowpipe_ornament_kit, objs.toxic_blowpipe) {
            attachKit(it.firstSlot, it.secondSlot)
        }
        onOpHeldU(objs.toxic_blowpipe_ornament_kit, objs.toxic_blowpipe_loaded) {
            mes("Your blowpipe must be empty of darts and scales before you can attach the kit.")
        }
        onOpHeld4(objs.toxic_blowpipe_ornament) { revert(it.slot) }
        onOpHeld4(objs.toxic_blowpipe) { dismantle(it.slot, "Toxic blowpipe (empty)") }
        onEvent<ObjTaken> {
            if (objId == objs.zulrahs_scales.id) {
                takeScales(player, count)
            } else {
                val dart = BlowpipeDarts.DARTS.firstOrNull { it.id == objId }
                if (dart != null && player.vars[varbits.take_ammo_toggle] == 1) {
                    takeDarts(player, dart, count)
                }
            }
        }
    }

    /** Moves the [picked] [dart]s just picked up into blowpipes already holding them. */
    private fun takeDarts(player: Player, dart: ObjType, picked: Int) {
        var left = minOf(picked, player.inv.count(objTypes[dart]))
        val hand = Wearpos.RightHand.slot
        val worn = player.worn[hand]
        if (left > 0 && worn != null && holdsSame(worn, dart)) {
            val moving = fill(player, worn, dart, left)
            if (moving > 0) {
                player.worn[hand] = withMore(worn, dart, moving)
                left -= moving
            }
        }
        for (slot in player.inv.indices) {
            val blowpipe = player.inv[slot]
            if (left <= 0) {
                break
            }
            if (blowpipe != null && holdsSame(blowpipe, dart)) {
                val moving = fill(player, blowpipe, dart, left)
                if (moving > 0) {
                    player.inv[slot] = withMore(blowpipe, dart, moving)
                    left -= moving
                }
            }
        }
    }

    private fun holdsSame(obj: InvObj, dart: ObjType): Boolean =
        obj.id in DART_BLOWPIPE_IDS && BlowpipeDarts.loadedDart(obj)?.id == dart.id

    /** Takes up to [count] of [dart] out of the inventory for [blowpipe]; returns how many. */
    private fun fill(player: Player, blowpipe: InvObj, dart: ObjType, count: Int): Int {
        val moving = minOf(count, MAX_DARTS - BlowpipeDarts.darts(blowpipe))
        if (moving <= 0 || player.invDel(player.inv, dart, moving).failure) {
            return 0
        }
        return moving
    }

    private fun withMore(blowpipe: InvObj, dart: ObjType, more: Int): InvObj {
        val total = BlowpipeDarts.darts(blowpipe) + more
        return blowpipe.copy(vars = BlowpipeDarts.vars(blowpipe.vars, dart, total))
    }

    /** Moves the [picked] scales just picked up into the blowpipe, if the rule allows. */
    private fun takeScales(player: Player, picked: Int) {
        val inv = player.inv
        val users = inv.indices.filter { slot -> inv[slot]?.id in ScaleUsers.ids }
        if (users.size != 1) {
            return
        }
        val slot = users.single()
        val blowpipe = inv[slot] ?: return
        val loaded =
            FORMS.firstOrNull { (empty, loaded) ->
                    blowpipe.id == empty.id || blowpipe.id == loaded.id
                }
                ?.second ?: return
        val held = scales(blowpipe)
        val moving = minOf(picked, MAX_SCALES - held, inv.count(objTypes[objs.zulrahs_scales]))
        if (moving <= 0 || player.invDel(inv, objs.zulrahs_scales, moving).failure) {
            return
        }
        inv[slot] = InvObj(loaded, 1, blowpipe.vars.withBits(SCALE_BITS, held + moving))
    }

    private fun ProtectedAccess.wield(slot: Int) {
        val blowpipe = inv[slot] ?: return
        if (scales(blowpipe) <= 0) {
            mes("Your blowpipe needs to be charged with Zulrah's scales.")
            return
        }
        val result = invEquip(slot)
        if (result is HeldEquipResult.Fail) {
            result.messages.forEach { mes(it) }
        }
    }

    private fun ProtectedAccess.attachKit(kitSlot: Int, blowpipeSlot: Int) {
        if (invDel(inv, objs.toxic_blowpipe_ornament_kit, 1, slot = kitSlot).failure) {
            return
        }
        inv[blowpipeSlot] = InvObj(objs.toxic_blowpipe_ornament, 1)
        soundSynth(synths.found_gem)
        mes("You attach the ornament kit to your blowpipe.")
    }

    private fun ProtectedAccess.revert(slot: Int) {
        if (inv.freeSpace() < 1) {
            mes("You need a free inventory space to take the ornament kit off.")
            return
        }
        inv[slot] = InvObj(objs.toxic_blowpipe, 1)
        if (invAdd(inv, objs.toxic_blowpipe_ornament_kit, 1).failure) {
            inv[slot] = InvObj(objs.toxic_blowpipe_ornament, 1)
            return
        }
        mes("You take the ornament kit off your blowpipe.")
    }

    private suspend fun ProtectedAccess.dismantle(slot: Int, name: String) {
        val obj = inv[slot] ?: return
        val confirmed = choice2("Yes.", true, "No.", false, title = "Dismantle $name?")
        if (!confirmed || inv[slot] != obj) {
            return
        }
        inv[slot] = null
        if (invAdd(inv, objs.zulrahs_scales, DISMANTLE_SCALES).failure) {
            inv[slot] = obj
            mes("You do not have enough room for the scales.")
            return
        }
        mes("You dismantle the $name into ${DISMANTLE_SCALES.formatAmount} Zulrah's scales.")
    }

    private fun ProtectedAccess.load(dart: ObjType, slot: Int, loaded: ObjType) {
        val blowpipe = inv[slot] ?: return
        val held = BlowpipeDarts.loadedDart(blowpipe)
        val sameKind = held != null && held.id == dart.id
        val heldCount = if (held != null) BlowpipeDarts.darts(blowpipe) else 0

        val room = MAX_DARTS - if (sameKind) heldCount else 0
        if (room <= 0) {
            mes("Your blowpipe cannot hold any more darts.")
            return
        }
        val adding = minOf(room, invTotal(inv, dart))
        if (adding <= 0 || invDel(inv, dart, adding).failure) {
            return
        }

        // A different kind: the darts it held go back first.
        if (held != null && !sameKind) {
            if (invAdd(inv, held, heldCount).failure) {
                invAdd(inv, dart, adding)
                mes("You need more inventory space to swap the darts in your blowpipe.")
                return
            }
        }

        val total = adding + if (sameKind) heldCount else 0
        inv[slot] = InvObj(loaded, 1, BlowpipeDarts.vars(blowpipe.vars, dart, total))
        mes("You load your blowpipe with ${adding.formatAmount} ${objTypes[dart].name}s.")
    }

    private fun ProtectedAccess.check(blowpipe: InvObj) {
        val dart = BlowpipeDarts.loadedDart(blowpipe)
        val darts =
            if (dart == null) "None"
            else "${objTypes[dart].name} x ${BlowpipeDarts.darts(blowpipe).formatAmount}"
        val scales = scales(blowpipe)
        val percent = String.format("%.1f", scales * 100.0 / MAX_SCALES)
        mes("Darts: $darts. Scales: ${scales.formatAmount} ($percent%).")
    }

    private fun ProtectedAccess.unload(slot: Int, empty: ObjType) {
        val blowpipe = inv[slot] ?: return
        val dart = BlowpipeDarts.loadedDart(blowpipe)
        if (dart == null) {
            mes("Your blowpipe has no darts in it.")
            return
        }
        if (invAdd(inv, dart, BlowpipeDarts.darts(blowpipe)).failure) {
            mes("You need more inventory space to unload your blowpipe.")
            return
        }
        val vars = BlowpipeDarts.vars(blowpipe.vars, null, 0)
        inv[slot] = if (scales(blowpipe) > 0) blowpipe.copy(vars = vars) else InvObj(empty, 1)
        mes("You unload your blowpipe.")
    }

    private fun ProtectedAccess.charge(slot: Int, loaded: ObjType) {
        val blowpipe = inv[slot] ?: return
        val held = scales(blowpipe)
        val room = MAX_SCALES - held
        if (room <= 0) {
            mes("Your blowpipe cannot hold any more scales.")
            return
        }
        val adding = minOf(room, invTotal(inv, objs.zulrahs_scales))
        if (adding <= 0 || invDel(inv, objs.zulrahs_scales, adding).failure) {
            return
        }
        val vars = blowpipe.vars.withBits(SCALE_BITS, held + adding)
        inv[slot] = InvObj(loaded, 1, vars)
        mes("You charge your blowpipe with ${adding.formatAmount} Zulrah's scales.")
    }

    private suspend fun ProtectedAccess.uncharge(slot: Int, empty: ObjType) {
        val blowpipe = inv[slot] ?: return
        val dart = BlowpipeDarts.loadedDart(blowpipe)
        val darts = if (dart != null) BlowpipeDarts.darts(blowpipe) else 0
        val scales = scales(blowpipe)
        if (dart == null && scales <= 0) {
            inv[slot] = InvObj(empty, 1)
            return
        }

        var spaceReq = 0
        if (dart != null && dart !in inv) {
            spaceReq++
        }
        if (scales > 0 && objs.zulrahs_scales !in inv) {
            spaceReq++
        }
        if (inv.freeSpace() < spaceReq) {
            mes("You need more inventory space to uncharge your blowpipe.")
            return
        }

        val confirmed =
            choice2(
                "Yes.",
                true,
                "No.",
                false,
                title = "Uncharge your blowpipe? Its darts and scales will be returned.",
            )
        // The blowpipe may have moved or changed while the question was open.
        if (!confirmed || inv[slot] != blowpipe) {
            return
        }

        if (dart != null && invAdd(inv, dart, darts).failure) {
            mes("You need more inventory space to uncharge your blowpipe.")
            return
        }
        if (scales > 0 && invAdd(inv, objs.zulrahs_scales, scales).failure) {
            if (dart != null) {
                invDel(inv, dart, darts)
            }
            mes("You need more inventory space to uncharge your blowpipe.")
            return
        }
        inv[slot] = InvObj(empty, 1)
        mes("You uncharge your blowpipe.")
    }

    private fun scales(blowpipe: InvObj): Int = blowpipe.vars.getBits(SCALE_BITS)

    private companion object {
        const val MAX_DARTS = 16383
        const val MAX_SCALES = 16383

        /** The loaded blowpipes picked-up darts can go into. */
        val DART_BLOWPIPE_IDS: Set<Int> by lazy {
            setOf(
                objs.toxic_blowpipe_loaded.id,
                objs.toxic_blowpipe_loaded_ornament.id,
                objs.drygore_blowpipe_loaded.id,
            )
        }

        /** What dismantling the empty blowpipe gives (wiki). */
        const val DISMANTLE_SCALES = 20_000

        val SCALE_BITS
            get() = varobjs.snakeboss_blowpipe_flakes.bits

        /** Each empty form and the loaded form darts turn it into. */
        val FORMS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                objs.toxic_blowpipe to objs.toxic_blowpipe_loaded,
                objs.toxic_blowpipe_ornament to objs.toxic_blowpipe_loaded_ornament,
            )
        }
    }
}

/** Every item that is charged with Zulrah's scales, for the pick-up rule. */
internal object ScaleUsers : ObjReferences() {
    private val all =
        listOf(
            find("toxic_blowpipe"),
            find("toxic_blowpipe_loaded"),
            find("toxic_blowpipe_ornament"),
            find("toxic_blowpipe_loaded_ornament"),
            find("toxic_tots_charged"),
            find("toxic_tots_uncharged"),
            find("toxic_tots_i_charged"),
            find("toxic_tots_i_uncharged"),
            find("toxic_sotd"),
            find("toxic_sotd_charged"),
            find("serpentine_helm"),
            find("serpentine_helm_charged"),
            find("serpentine_helm_cyan"),
            find("serpentine_helm_charged_cyan"),
            find("serpentine_helm_red"),
            find("serpentine_helm_charged_red"),
        )

    val ids: Set<Int> by lazy { all.mapTo(HashSet()) { it.id } }
}
