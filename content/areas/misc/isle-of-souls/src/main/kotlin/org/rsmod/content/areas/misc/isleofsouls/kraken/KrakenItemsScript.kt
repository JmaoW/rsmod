package org.rsmod.content.areas.misc.isleofsouls.kraken

import jakarta.inject.Inject
import org.rsmod.api.combat.manager.PlayerAttackEvents
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.invtx.invAddOrDrop
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.righthand
import org.rsmod.api.player.stat.stat
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeld5
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpNpc1
import org.rsmod.api.script.onOpNpcU
import org.rsmod.api.script.onOpWorn2
import org.rsmod.api.utils.format.formatAmount
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.HitType
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.map.Direction
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * The items that come from the Kraken Cove (OSRS Wiki pages for each):
 * - **Abyssal tentacle**: a kraken tentacle used on an abyssal whip (either way round), after the
 *   wiki's warning. It wears out after [TENTACLE_ATTACKS] attacks, hits or misses, and leaves the
 *   kraken tentacle behind. "Check" tells how many attacks are left; "Dissolve" destroys the whip
 *   at once, leaving the kraken tentacle. Using one tentacle on another combines their attacks, up
 *   to [MAX_TENTACLE_ATTACKS], and destroys the one that was used.
 * - **Toxic tridents**: a magic fang used on an uncharged trident (or uncharged enhanced trident)
 *   with a chisel and 59 Crafting; "Dismantle" takes the fang back off.
 * - **Lieve McCracken** (in Kraken Cove, near its entrance) enhances an uncharged trident or toxic
 *   trident for [ENHANCE_TENTACLES] kraken tentacles.
 * - The league tasks "Enhance a Trident of the Seas" (720) and "Craft a Toxic Trident" (545).
 *
 * The attacks a tentacle has made are kept in its `charges_16383` var (0 for a new one), so any
 * tentacle, however it was made, starts with all of them; attacks beyond 10,000 from combining are
 * kept in [KrakenVarObjs.tentacle_extra] and used first. The wiki leaves the bare kraken tentacle
 * in the weapon slot once the whip is gone; here it goes to the inventory (or the floor), since the
 * kraken tentacle is not something that can be worn.
 */
class KrakenItemsScript
@Inject
constructor(
    private val tracker: LeagueTaskTracker,
    private val objRepo: ObjRepository,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup {
            val lieve = Npc(npcTypes[kraken_npcs.lieve], LIEVE_SPOT).standFacing(Direction.East)
            npcRepo.add(lieve, Int.MAX_VALUE)
        }

        onOpHeldU(kraken_objs.kraken_tentacle, kraken_objs.abyssal_whip) {
            makeTentacle(it.firstSlot, it.secondSlot)
        }
        onOpHeld4(kraken_objs.abyssal_tentacle) { checkTentacle(inv[it.slot]) }
        onOpWorn2(kraken_objs.abyssal_tentacle) { checkTentacle(player.righthand) }
        onOpHeld5(kraken_objs.abyssal_tentacle) { dissolve(it.slot) }
        onOpHeldU(kraken_objs.abyssal_tentacle, kraken_objs.abyssal_tentacle) {
            combineTentacles(it.firstSlot, it.secondSlot)
        }
        onEvent<PlayerAttackEvents.Hit> { if (type == HitType.Melee) wearTentacle(source) }

        for ((plain, toxic) in TOXIC_FORMS) {
            onOpHeldU(kraken_objs.magic_fang, plain) { attachFang(it.secondSlot, toxic) }
            onOpHeld4(toxic) { dismantle(it.slot, plain) }
        }
        for (charged in CHARGED_PLAIN) {
            onOpHeldU(kraken_objs.magic_fang, charged) {
                mes("You need to uncharge the trident before you can attach the fang.")
            }
        }

        onOpNpc1(kraken_npcs.lieve) { talkToLieve(it.npc) }
        for ((plain, enhanced) in ENHANCED_FORMS) {
            onOpNpcU(kraken_npcs.lieve, plain) { enhance(it.npc, it.invSlot, enhanced) }
        }
        for (charged in CHARGED_ALL) {
            onOpNpcU(kraken_npcs.lieve, charged) {
                startDialogue(it.npc) {
                    chatNpc(neutral, "Ye'll need to uncharge that trident before I work on it.")
                }
            }
        }
    }

    private suspend fun ProtectedAccess.makeTentacle(tentacleSlot: Int, whipSlot: Int) {
        var confirmed = false
        startDialogue {
            mesbox(
                "The tentacle will gradually consume your whip and destroy it. You won't be able " +
                    "to get the whip out again. The combined item is not tradeable."
            )
            confirmed = choice2("Proceed.", true, "Cancel.", false, title = "Make the tentacle?")
        }
        if (!confirmed) {
            return
        }
        val tentacle = inv[tentacleSlot]
        val whip = inv[whipSlot]
        if (
            tentacle == null ||
                whip == null ||
                !tentacle.isType(kraken_objs.kraken_tentacle) ||
                !whip.isType(kraken_objs.abyssal_whip)
        ) {
            return
        }
        inv[tentacleSlot] = null
        inv[whipSlot] = InvObj(kraken_objs.abyssal_tentacle)
        mes("You attach the kraken tentacle to the whip.")
    }

    private fun ProtectedAccess.checkTentacle(obj: InvObj?) {
        if (obj == null || !obj.isType(kraken_objs.abyssal_tentacle)) {
            return
        }
        mes("Your abyssal tentacle can perform ${attacksLeft(obj)} more attacks.")
    }

    private suspend fun ProtectedAccess.dissolve(slot: Int) {
        var confirmed = false
        startDialogue {
            confirmed =
                choice2(
                    "Yes, dissolve the whip.",
                    true,
                    "No.",
                    false,
                    title = "This will dissolve your whip immediately. It will be lost.",
                )
        }
        val obj = inv[slot]
        if (!confirmed || obj == null || !obj.isType(kraken_objs.abyssal_tentacle)) {
            return
        }
        inv[slot] = InvObj(kraken_objs.kraken_tentacle)
        mes("The tentacle dissolves the whip, leaving only the kraken tentacle.")
    }

    /**
     * Combines two tentacles (OSRS Wiki, "Abyssal tentacle": "up to a maximum of 20,000 charges").
     * The tentacle used is destroyed and the one it was used on keeps both's attacks. Refused if
     * they would add up to more than [MAX_TENTACLE_ATTACKS], so none are lost.
     */
    private suspend fun ProtectedAccess.combineTentacles(usedSlot: Int, ontoSlot: Int) {
        val used = inv[usedSlot]
        val onto = inv[ontoSlot]
        if (usedSlot == ontoSlot || used == null || onto == null) {
            return
        }
        val total = attacksLeft(used) + attacksLeft(onto)
        if (total > MAX_TENTACLE_ATTACKS) {
            mes(
                "Those tentacles have ${total.formatAmount} attacks between them; a tentacle can " +
                    "hold at most ${MAX_TENTACLE_ATTACKS.formatAmount}."
            )
            return
        }
        var confirmed = false
        startDialogue {
            confirmed =
                choice2(
                    "Yes, combine them.",
                    true,
                    "No.",
                    false,
                    title = "Combine the tentacles? One of them will be destroyed.",
                )
        }
        // The dialogue gave the player time: both must still be where they were.
        if (!confirmed || inv[usedSlot] !== used || inv[ontoSlot] !== onto) {
            return
        }
        inv[usedSlot] = null
        inv[ontoSlot] = withAttacksLeft(onto, total)
        mes(
            "You combine the tentacles. Your abyssal tentacle can perform ${total.formatAmount} " +
                "more attacks."
        )
    }

    /** One more attack with the tentacle in [player]'s hand, if it is wielding one. */
    private fun wearTentacle(player: Player) {
        val worn = player.righthand ?: return
        if (!worn.isType(kraken_objs.abyssal_tentacle)) {
            return
        }
        val left = attacksLeft(worn) - 1
        if (left > 0) {
            player.worn[RIGHT_HAND] = withAttacksLeft(worn, left)
            return
        }
        player.worn[RIGHT_HAND] = null
        player.invAddOrDrop(objRepo, kraken_objs.kraken_tentacle)
        player.mes(
            "Your abyssal tentacle has consumed your whip, leaving only the kraken tentacle."
        )
    }

    private fun ProtectedAccess.attachFang(tridentSlot: Int, toxic: ObjType) {
        if (player.stat(stats.crafting) < FANG_CRAFTING) {
            mes("You need a Crafting level of $FANG_CRAFTING to attach the fang.")
            return
        }
        if (kraken_objs.chisel !in inv) {
            mes("You need a chisel to attach the fang.")
            return
        }
        val deleted = invDel(inv, kraken_objs.magic_fang, 1)
        if (deleted.failure) {
            return
        }
        inv[tridentSlot] = InvObj(toxic)
        mes("You attach the magic fang to the trident.")
        tracker.complete(player, TASK_TOXIC_TRIDENT)
    }

    private fun ProtectedAccess.dismantle(slot: Int, plain: ObjType) {
        if (inv.freeSpace() < 1) {
            mes("You need a free inventory space to take the fang off.")
            return
        }
        inv[slot] = InvObj(plain)
        invAddOrDrop(objRepo, kraken_objs.magic_fang)
        mes("You take the magic fang off the trident.")
    }

    private suspend fun ProtectedAccess.talkToLieve(npc: Npc) {
        startDialogue(npc) {
            chatNpc(happy, "Ahoy! Ye've come to see the Kraken, have ye?")
            chatNpc(
                neutral,
                "Bring me an uncharged trident and $ENHANCE_TENTACLES kraken tentacles and I'll " +
                    "make it hold a good deal more charge. Toxic tridents too.",
            )
            chatPlayer(neutral, "Thanks, I'll remember that.")
        }
    }

    private suspend fun ProtectedAccess.enhance(npc: Npc, slot: Int, enhanced: ObjType) {
        if (invTotal(inv, kraken_objs.kraken_tentacle) < ENHANCE_TENTACLES) {
            startDialogue(npc) {
                chatNpc(
                    neutral,
                    "I'll need $ENHANCE_TENTACLES kraken tentacles to enhance that trident.",
                )
            }
            return
        }
        var confirmed = false
        startDialogue(npc) {
            confirmed =
                choice2(
                    "Yes, enhance it.",
                    true,
                    "No.",
                    false,
                    title = "Give $ENHANCE_TENTACLES kraken tentacles to enhance the trident?",
                )
        }
        val trident = inv[slot]
        if (!confirmed || trident == null) {
            return
        }
        val plain = ENHANCED_FORMS.firstOrNull { trident.isType(it.first) }?.first ?: return
        val paid = invDel(inv, kraken_objs.kraken_tentacle, ENHANCE_TENTACLES)
        if (paid.failure) {
            return
        }
        inv[slot] = InvObj(enhanced)
        startDialogue(npc) {
            chatNpc(happy, "There ye go. That'll hold twenty thousand charges now.")
        }
        if (plain === kraken_objs.trident_uncharged) {
            tracker.complete(player, TASK_ENHANCE)
        }
    }

    companion object {
        const val TENTACLE_ATTACKS = 10_000

        /** The most attacks combining tentacles can give one. */
        const val MAX_TENTACLE_ATTACKS = 20_000
        const val FANG_CRAFTING = 59
        const val ENHANCE_TENTACLES = 10

        const val TASK_ENHANCE = 720
        const val TASK_TOXIC_TRIDENT = 545

        /** Lieve's spot: just inside Kraken Cove, beside the way out. */
        val LIEVE_SPOT = CoordGrid(2274, 9989, 0)

        private val RIGHT_HAND = Wearpos.RightHand.slot

        fun attacksLeft(obj: InvObj): Int {
            val used = obj.vars.getBits(varobjs.charges_16383.bits)
            val extra = obj.vars.getBits(KrakenVarObjs.tentacle_extra.bits)
            return maxOf(0, TENTACLE_ATTACKS + extra - used)
        }

        /** [obj] holding [left] attacks: past 10,000 they are extra, below it some are used. */
        fun withAttacksLeft(obj: InvObj, left: Int): InvObj {
            val used = maxOf(0, TENTACLE_ATTACKS - left)
            val extra = maxOf(0, left - TENTACLE_ATTACKS)
            val vars =
                obj.vars
                    .withBits(varobjs.charges_16383.bits, used)
                    .withBits(KrakenVarObjs.tentacle_extra.bits, extra)
            return obj.copy(vars = vars)
        }

        private val TOXIC_FORMS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                kraken_objs.trident_uncharged to kraken_objs.toxic_trident_uncharged,
                kraken_objs.trident_e_uncharged to kraken_objs.toxic_trident_e_uncharged,
            )
        }

        private val ENHANCED_FORMS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                kraken_objs.trident_uncharged to kraken_objs.trident_e_uncharged,
                kraken_objs.toxic_trident_uncharged to kraken_objs.toxic_trident_e_uncharged,
            )
        }

        private val CHARGED_PLAIN: List<ObjType> by lazy {
            listOf(kraken_objs.trident, kraken_objs.trident_full, kraken_objs.trident_e)
        }

        private val CHARGED_ALL: List<ObjType> by lazy {
            listOf(kraken_objs.trident, kraken_objs.trident_full, kraken_objs.toxic_trident)
        }
    }
}
