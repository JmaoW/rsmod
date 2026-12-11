package org.rsmod.content.areas.misc.isleofsouls.hydra

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.repo.loc.LocRepository
import org.rsmod.api.repo.npc.NpcRepository
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.onGameStartup
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld4
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onOpNpc1
import org.rsmod.content.areas.misc.isleofsouls.standFacing
import org.rsmod.content.skills.slayer.configs.SlayerUnlocks
import org.rsmod.content.skills.slayer.scripts.SlayerEngine
import org.rsmod.game.entity.Npc
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.isType
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocAngle
import org.rsmod.game.loc.LocShape
import org.rsmod.game.map.Direction
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjType
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * What the Alchemical Hydra's drops make (OSRS Wiki for each item; the flows and text from the tsps
 * rsprox captures where it has them):
 * - **Brimstone ring**: any two of the Hydra's eye, fang and heart used on each other with the
 *   third carried; a warning, then "Proceed with the combination." (tsps, Wiki transcript).
 * - **Dragon hunter lance**: the Hydra's claw on a Zamorakian hasta; the two-item warning, then
 *   "Proceed with the alchemical combination.", and a tick later the lance with its animation,
 *   spotanim and sound (tsps capture 1532).
 * - **Boots of brimstone**: a drake's claw on boots of stone (Wiki; no level). The message is a
 *   guess: no capture or transcript has it.
 * - **Ferocious gloves**: the Lithkren Vault's machinery, which on the isle stands outside the
 *   Hydra's door ([MACHINE_AT]); with a hammer it turns hydra leather into the gloves and back
 *   (tsps captures 1526 and 1527). The real machinery is a 3x3 multiloc that shows its working form
 *   after Dragon Slayer II; the isle places the working form itself, which is 1x1.
 * - **Hydra slayer helmet**: Alchemical hydra heads on a Slayer helmet or its imbued form, once the
 *   "Use More Head" unlock is bought; "Disassemble" takes the heads back off. Its messages are
 *   guesses.
 * - **Otto Godblessed** ([OTTO_AT], beside the God Wars Dungeon's hole on the Soul Wars island)
 *   turns a Zamorakian spear into a hasta for [HASTA_PRICE] coins and a hasta back into a spear for
 *   nothing (tsps, Otto's transcript). The real Otto asks for Barbarian Training first and shows a
 *   cutscene at his anvil; on the isle he converts at once.
 *
 * The bonecrusher and its necklace are [BonecrusherScript].
 */
class HydraItemsScript
@Inject
constructor(
    private val slayer: SlayerEngine,
    private val locRepo: LocRepository,
    private val locTypes: LocTypeList,
    private val npcRepo: NpcRepository,
    private val npcTypes: NpcTypeList,
    private val worldRepo: WorldRepository,
) : PluginScript() {
    override fun ScriptContext.startup() {
        onGameStartup { place() }

        val pieces = RING_PARTS
        for (i in pieces.indices) {
            for (j in i + 1 until pieces.size) {
                onOpHeldU(pieces[i], pieces[j]) { makeRing() }
            }
        }
        onOpHeldU(hydra_objs.hydra_claw, hydra_objs.zamorak_hasta) { makeLance() }
        onOpHeldU(hydra_objs.drake_claw, hydra_objs.boots_of_stone) { makeBoots() }

        onOpLoc1(hydra_locs.gloves_machine) { useMachine(it.loc) }
        onOpLocU(hydra_locs.gloves_machine, hydra_objs.hydra_leather) { useMachine(it.loc) }
        onOpLocU(hydra_locs.gloves_machine, hydra_objs.ferocious_gloves) { useMachine(it.loc) }
        onOpHeld1(hydra_objs.hydra_leather) { objbox(hydra_objs.hydra_leather, LEATHER_INSPECT) }

        for ((plain, themed) in HELMS) {
            onOpHeldU(hydra_objs.hydra_heads, plain) { themeHelm(plain, themed) }
            onOpHeld4(themed) { disassembleHelm(it.slot, themed, plain) }
        }

        onOpNpc1(hydra_npcs.otto) { talkToOtto(it.npc) }
    }

    /** Puts the Lithkren machinery by the Hydra's door and Otto by the God Wars Dungeon. */
    fun place() {
        locRepo.add(
            MACHINE_AT,
            locTypes[hydra_locs.gloves_machine],
            duration = Int.MAX_VALUE,
            angle = LocAngle.West,
            shape = LocShape.CentrepieceStraight,
        )
        val otto = Npc(npcTypes[hydra_npcs.otto], OTTO_AT).standFacing(Direction.West)
        npcRepo.add(otto, Int.MAX_VALUE)
    }

    // The brimstone ring ------------------------------------------------------------------------

    private suspend fun ProtectedAccess.makeRing() {
        if (RING_PARTS.any { it !in inv }) {
            return
        }
        var proceed = false
        startDialogue {
            mesbox(RING_CONFIRM)
            proceed = choice2(RING_PROCEED, true, CANCEL, false, title = MENU_TITLE)
        }
        if (proceed && combineRing()) {
            startDialogue { objbox(hydra_objs.brimstone_ring, RING_DONE) }
        }
    }

    /** Swaps the three pieces for the ring, if they are all still there. */
    fun ProtectedAccess.combineRing(): Boolean {
        if (RING_PARTS.any { it !in inv }) {
            return false
        }
        for (part in RING_PARTS) {
            invDel(inv, part, 1)
        }
        invAdd(inv, hydra_objs.brimstone_ring, 1)
        return true
    }

    // The dragon hunter lance -------------------------------------------------------------------

    private suspend fun ProtectedAccess.makeLance() {
        var proceed = false
        startDialogue {
            doubleobjbox(hydra_objs.zamorak_hasta, hydra_objs.hydra_claw, LANCE_CONFIRM)
            proceed = choice2(LANCE_PROCEED, true, CANCEL, false, title = MENU_TITLE)
        }
        if (!proceed) {
            return
        }
        delay(1)
        if (combineLance()) {
            startDialogue { objbox(hydra_objs.dragonhunter_lance, LANCE_DONE) }
        }
    }

    /** The lance takes the claw's slot and the hasta's slot empties (tsps capture 1532). */
    fun ProtectedAccess.combineLance(): Boolean {
        val clawSlot = inv.indexOfFirst { it.isType(hydra_objs.hydra_claw) }
        val hastaSlot = inv.indexOfFirst { it.isType(hydra_objs.zamorak_hasta) }
        if (clawSlot < 0 || hastaSlot < 0) {
            return false
        }
        inv[hastaSlot] = null
        inv[clawSlot] = InvObj(hydra_objs.dragonhunter_lance)
        anim(hydra_seqs.enchant_tips)
        spotanim(hydra_spotanims.enchant_tips)
        soundSynth(hydra_synths.machine)
        return true
    }

    // Boots of brimstone ------------------------------------------------------------------------

    private fun ProtectedAccess.makeBoots() {
        if (invDel(inv, hydra_objs.drake_claw, 1).failure) {
            return
        }
        if (invReplace(inv, hydra_objs.boots_of_stone, 1, hydra_objs.boots_of_brimstone).failure) {
            invAdd(inv, hydra_objs.drake_claw, 1)
            return
        }
        mes(BOOTS_DONE)
    }

    // The Lithkren machinery --------------------------------------------------------------------

    private suspend fun ProtectedAccess.useMachine(machine: BoundLocInfo) {
        val recipe = GLOVE_RECIPES.firstOrNull { it.from in inv }
        if (recipe == null) {
            startDialogue { mesbox(MACHINE_DORMANT) }
            return
        }
        if (!hasHammer()) {
            startDialogue { mesbox(MACHINE_NO_HAMMER) }
            return
        }
        var yes = false
        startDialogue { yes = choice2("Yes.", true, "No.", false, title = recipe.question) }
        if (yes) {
            feedMachine(machine, recipe)
        }
    }

    /** Feeds [recipe]'s item through [machine]: 7 ticks, holding the player there (tsps). */
    suspend fun ProtectedAccess.feedMachine(machine: BoundLocInfo, recipe: GloveRecipe) {
        if (recipe.from !in inv || !hasHammer()) {
            return
        }
        anim(hydra_seqs.smithing)
        delay(MACHINE_CAST_TICK)
        anim(hydra_seqs.casting)
        soundSynth(hydra_synths.machine)
        worldRepo.locAnim(machine, hydra_seqs.machine_active)
        delay(MACHINE_DONE_TICK - MACHINE_CAST_TICK)
        worldRepo.locAnim(machine, hydra_seqs.machine_inactive)
        val slot = inv.indexOfFirst { it.isType(recipe.from) }
        if (slot < 0) {
            return
        }
        inv[slot] = InvObj(recipe.to)
        mes(recipe.done)
        startDialogue { objbox(recipe.to, recipe.done) }
    }

    private fun ProtectedAccess.hasHammer(): Boolean = hydra_objs.hammer in inv

    // The Hydra slayer helmet -------------------------------------------------------------------

    private fun ProtectedAccess.themeHelm(plain: ObjType, themed: ObjType) {
        if (!slayer.isUnlocked(player, SlayerUnlocks.USE_MORE_HEAD)) {
            mes(HELM_LOCKED)
            return
        }
        if (invDel(inv, hydra_objs.hydra_heads, 1).failure) {
            return
        }
        if (invReplace(inv, plain, 1, themed).failure) {
            invAdd(inv, hydra_objs.hydra_heads, 1)
            return
        }
        mes(HELM_DONE)
    }

    private fun ProtectedAccess.disassembleHelm(slot: Int, themed: ObjType, plain: ObjType) {
        if (!inv[slot].isType(themed)) {
            return
        }
        if (inv.freeSpace() < 1) {
            mes("You need a free inventory space to take the heads off.")
            return
        }
        inv[slot] = InvObj(plain)
        invAdd(inv, hydra_objs.hydra_heads, 1)
        mes(HELM_TAKEN_APART)
    }

    // Otto Godblessed ---------------------------------------------------------------------------

    private suspend fun ProtectedAccess.talkToOtto(otto: Npc) {
        val spear = hydra_objs.zamorak_spear in inv
        val hasta = hydra_objs.zamorak_hasta in inv
        var service: OttoService? = null
        startDialogue(otto) {
            chatPlayer(quiz, OTTO_TOPIC)
            chatNpc(neutral, OTTO_TOPIC_REPLY)
            service =
                when {
                    spear && hasta ->
                        choice3(
                            OTTO_SPEAR,
                            OttoService.Spear,
                            OTTO_HASTA,
                            OttoService.Hasta,
                            OTTO_FORGET,
                            null,
                        )
                    spear -> choice2(OTTO_SPEAR, OttoService.Spear, OTTO_FORGET, null)
                    hasta -> choice2(OTTO_HASTA, OttoService.Hasta, OTTO_FORGET, null)
                    else -> {
                        chatNpc(neutral, OTTO_NOTHING)
                        return@startDialogue
                    }
                }
            if (service == null && (spear || hasta)) {
                chatPlayer(neutral, OTTO_FORGET)
                chatNpc(neutral, OTTO_AS_YOU_WISH)
            }
        }
        when (service) {
            OttoService.Spear -> convertSpear(otto)
            OttoService.Hasta -> convertHasta(otto)
            null -> {}
        }
    }

    private suspend fun ProtectedAccess.convertSpear(otto: Npc) {
        var yes = false
        startDialogue(otto) {
            chatPlayer(quiz, OTTO_SPEAR)
            chatNpc(neutral, OTTO_SPEAR_PRICE)
            if (invTotal(inv, hydra_objs.coins) < HASTA_PRICE) {
                chatPlayer(sad, OTTO_CANT_AFFORD)
                return@startDialogue
            }
            yes = choice2("Yes.", true, "No.", false, title = OTTO_SPEAR_PROMPT)
            if (!yes) {
                chatPlayer(neutral, OTTO_FORGET_IT)
                chatNpc(neutral, OTTO_AS_YOU_WISH)
            }
        }
        if (!yes || invTotal(inv, hydra_objs.coins) < HASTA_PRICE) {
            return
        }
        val slot = inv.indexOfFirst { it.isType(hydra_objs.zamorak_spear) }
        if (slot < 0 || invDel(inv, hydra_objs.coins, HASTA_PRICE).failure) {
            return
        }
        inv[slot] = InvObj(hydra_objs.zamorak_hasta)
        startDialogue { objbox(hydra_objs.zamorak_hasta, OTTO_SPEAR_DONE) }
    }

    private suspend fun ProtectedAccess.convertHasta(otto: Npc) {
        var yes = false
        startDialogue(otto) {
            chatPlayer(quiz, OTTO_HASTA)
            chatNpc(neutral, OTTO_HASTA_REPLY)
            yes = choice2("Yes.", true, "No.", false, title = OTTO_HASTA_PROMPT)
            if (!yes) {
                chatPlayer(neutral, OTTO_FORGET)
                chatNpc(neutral, OTTO_AS_YOU_WISH)
            }
        }
        if (!yes) {
            return
        }
        val slot = inv.indexOfFirst { it.isType(hydra_objs.zamorak_hasta) }
        if (slot < 0) {
            return
        }
        inv[slot] = InvObj(hydra_objs.zamorak_spear)
        startDialogue { objbox(hydra_objs.zamorak_spear, OTTO_HASTA_DONE) }
    }

    private enum class OttoService {
        Spear,
        Hasta,
    }

    class GloveRecipe(val from: ObjType, val to: ObjType, val question: String, val done: String)

    companion object {
        /** In the dead end north of the passage to the Hydra's door, out of everyone's way. */
        val MACHINE_AT = CoordGrid(1349, 10267, 0)

        /** East of the God Wars Dungeon's hole (2288, 2887), facing it. */
        val OTTO_AT = CoordGrid(2291, 2889, 0)

        /** The Wiki's price (half with the elite Kandarin Diary, which the isle does not have). */
        const val HASTA_PRICE = 300_000

        const val MENU_TITLE = "Select an option"
        const val CANCEL = "Cancel."

        const val RING_PROCEED = "Proceed with the combination."
        const val RING_CONFIRM =
            "Are you sure you wish to combine the <col=ff0000>Hydra Heart, the Hydra Eye, and " +
                "Hydra Fang into the Brimstone Ring? This cannot be reversed.</col>"
        const val RING_DONE =
            "You successfully combine the Hydra Heart, the Hydra Eye, and the Hydra Fang into " +
                "the Brimstone Ring."

        const val LANCE_PROCEED = "Proceed with the alchemical combination."
        const val LANCE_CONFIRM =
            "Are you sure you wish to combine the Hydra claw and the Zamorakian hasta to create " +
                "the Dragon hunter lance? This cannot be reversed."
        const val LANCE_DONE =
            "You successfully combine the Hydra claw and the Zamorakian hasta to create the " +
                "Dragon hunter lance."

        /** A guess: no capture or transcript has it. */
        const val BOOTS_DONE = "You combine the drake's claw with the boots of stone."

        const val MACHINE_DORMANT =
            "The machine seems to have a depression and various mechanisms. It looks dormant."
        const val MACHINE_NO_HAMMER = "You need a hammer to use the machine."
        const val LEATHER_INSPECT =
            "This leather looks pretty tough to work with... Maybe the dragonkin had a way."

        /** From the Yes to the casting and its sound, and to the swap (tsps, 1526 and 1527). */
        const val MACHINE_CAST_TICK = 4
        const val MACHINE_DONE_TICK = 7

        /** Guesses: no capture or transcript has them. */
        const val HELM_LOCKED =
            "You need to unlock the ability to do that from a Slayer master first."
        const val HELM_DONE = "You attach the hydra heads to your Slayer helmet."
        const val HELM_TAKEN_APART = "You take the hydra heads off your Slayer helmet."

        const val OTTO_TOPIC = "Can you help me with hastae?"
        const val OTTO_TOPIC_REPLY = "Perhaps. What do you need?"
        const val OTTO_SPEAR = "Can you convert Zamorakian spears into hastae?"
        const val OTTO_HASTA = "Can you convert Zamorakian hastae into spears?"
        const val OTTO_FORGET = "Actually, forget I asked."
        const val OTTO_FORGET_IT = "Actually, forget it."
        const val OTTO_AS_YOU_WISH = "As you wish."
        const val OTTO_SPEAR_PRICE =
            "Yes, I can convert a Zamorakian spear into a hasta. The spirits require me to " +
                "request 300,000 coins from you for this service."
        const val OTTO_CANT_AFFORD = "I can't afford that. Maybe another time."
        const val OTTO_SPEAR_PROMPT = "Do you wish to convert your spear?"
        const val OTTO_SPEAR_DONE = "Otto has converted your spear into a hasta."
        const val OTTO_HASTA_REPLY =
            "Yes, I can convert a Zamorakian hasta into a spear. I do not charge for this service."
        const val OTTO_HASTA_PROMPT = "Do you wish to convert your hasta?"
        const val OTTO_HASTA_DONE = "Otto has converted your hasta into a spear."

        /**
         * The isle's own line, for a player with neither: the real menu lists only what is carried.
         */
        const val OTTO_NOTHING =
            "Bring me a Zamorakian spear and I can make a hasta of it, or a hasta and I can make " +
                "a spear of it again."

        val RING_PARTS: List<ObjType> by lazy {
            listOf(hydra_objs.hydra_eye, hydra_objs.hydra_fang, hydra_objs.hydra_heart)
        }

        val GLOVE_RECIPES: List<GloveRecipe> by lazy {
            listOf(
                GloveRecipe(
                    hydra_objs.hydra_leather,
                    hydra_objs.ferocious_gloves,
                    "Are sure you want to make some ferocious gloves?",
                    "By feeding the tough to work leather through the machine, you manage to " +
                        "form a pair of gloves.",
                ),
                GloveRecipe(
                    hydra_objs.ferocious_gloves,
                    hydra_objs.hydra_leather,
                    "Would you like to revert your ferocious gloves into hydra leather?",
                    "By feeding the gloves through the machine, you manage to revert them into " +
                        "leather.",
                ),
            )
        }

        /** Each Slayer helmet and its Hydra form. */
        val HELMS: List<Pair<ObjType, ObjType>> by lazy {
            listOf(
                hydra_objs.slayer_helm to hydra_objs.slayer_helm_hydra,
                hydra_objs.slayer_helm_i to hydra_objs.slayer_helm_i_hydra,
            )
        }
    }
}
