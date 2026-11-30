package org.rsmod.content.areas.misc.isleofsouls.hespori

import jakarta.inject.Inject
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.DropRoller
import org.rsmod.api.drops.DropTables
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.invtx.invAddOrDrop
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.content.skills.farming.Farms
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.type.npc.NpcTypeList

/**
 * What clearing a defeated Hespori gives (wiki: "Clear the Hespori patch to receive its drops"):
 * the Hespori's table (`osrs.toml`: one roll of seeds and one of anima seeds, the bottomless
 * compost bucket), or the Echo's (the same, plus Nature's reprisal), rolled like a monster's drops
 * so that the relics' boosts and the Echo's promised unique apply. The Kourend echo orb comes too,
 * to a player who has none (the cache's rate is 1: every kill). Tangleroot is left to the farming
 * skill's own roll as the patch is cleared. The loot goes into the pack, or under the player when
 * it is full.
 *
 * Teammates who were in the cave at the kill, but whose patch it is not, get the same roll at once
 * ([giveShare]): their own patches are left alone.
 */
class HesporiRewards
@Inject
constructor(
    private val dropTables: DropTables,
    private val dropRoller: DropRoller,
    private val objRepo: ObjRepository,
    private val npcTypes: NpcTypeList,
    private val npcDeath: NpcDeath,
    private val eventBus: EventBus,
    private val farms: Farms,
) {
    /** [player] cleared their dead Hespori. */
    fun give(player: Player) {
        val echo = player.vars[hespori_varps.echo_dead] == 1
        VarPlayerIntMapSetter.set(player, hespori_varps.echo_dead, 0)
        roll(player, echo)
    }

    /** [player] helped a teammate kill their Hespori (the Echo if [echo]): their own roll. */
    fun giveShare(player: Player, echo: Boolean) {
        roll(player, echo)
    }

    private fun roll(player: Player, echo: Boolean) {
        val type = if (echo) hespori_npcs.echo_boss else hespori_npcs.boss
        val table = dropTables[type] ?: return
        // The cleared Hespori stands for the source of the drops (boosts, promises, the tracker).
        val source = Npc(npcTypes[type], player.coords)
        val modify = NpcDropEvents.Modify(source, player)
        eventBus.publish(modify)
        val rolled = modify.variant?.let { dropTables.variantOf(type, it) } ?: table
        val roll =
            dropRoller
                .roll(rolled, modify.multiplier, modify.chanceMultipliers, modify.chanceFloors)
                .map { it.copy(count = modify.countOf(it)) }
                .filter { it.obj.id != hespori_objs.tangleroot.id }
        val drops = ArrayList(roll)
        drops += modify.guaranteed.filter { extra -> roll.none { it.obj.id == extra.obj.id } }
        if (!hasOrb(player)) {
            drops += DropResult(hespori_objs.orb, 1)
        }
        val claim = NpcDropEvents.Claim(source, player, drops.toMutableList())
        eventBus.publish(claim)
        for (drop in claim.drops) {
            if (!player.invAddOrDrop(objRepo, drop.obj, drop.count)) {
                player.mes("Some of the Hespori's loot falls to the ground.")
            }
        }
        npcDeath.sendLootTracker(player, source, drops)
        eventBus.publish(NpcDropEvents.Rolled(source, player, drops))
    }

    /** Whether [player] has a Kourend echo orb in their pack or their bank. */
    private fun hasOrb(player: Player): Boolean =
        hespori_objs.orb in player.inv || hespori_objs.orb in farms.bank(player)
}

/**
 * Hespori seeds from farming (the user's rule for the isle): a slightly uncommon find, one roll in
 * [CHANCE] each time a player finishes harvesting a patch or checks a crop's health, so that
 * training Farming brings them in steadily. An automatic harvest (the Overgrown relic) rolls too,
 * and its seed goes into the bank with the produce.
 */
class HesporiSeeds
@Inject
constructor(
    private val random: GameRandom,
    private val objRepo: ObjRepository,
    private val farms: Farms,
) {
    fun onHarvestOrCheck(player: Player) {
        if (random.of(CHANCE) != 0) {
            return
        }
        player.invAddOrDrop(objRepo, hespori_objs.seed)
        player.mes(FOUND_MESSAGE)
    }

    fun onAutoHarvest(player: Player) {
        if (random.of(CHANCE) != 0) {
            return
        }
        player.invAddOrDrop(objRepo, hespori_objs.seed, inv = farms.bank(player))
        player.mes(FOUND_BANKED_MESSAGE)
    }

    companion object {
        /** One in 25 (a first guess, to tune in play). */
        const val CHANCE = 25

        const val FOUND_MESSAGE = "<col=2c8f00>You find a Hespori seed in the soil!</col>"
        const val FOUND_BANKED_MESSAGE =
            "<col=2c8f00>A Hespori seed turns up in the harvest and goes to your bank.</col>"
    }
}
