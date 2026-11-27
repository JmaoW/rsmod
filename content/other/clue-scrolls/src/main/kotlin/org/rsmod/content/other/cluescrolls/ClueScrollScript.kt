package org.rsmod.content.other.cluescrolls

import jakarta.inject.Inject
import org.rsmod.api.config.refs.stats
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.invtx.invAddOrDrop
import org.rsmod.api.player.events.ClueRoll
import org.rsmod.api.player.events.ClueSource
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.player.events.SkillingPet
import org.rsmod.api.player.events.SkillingPetRoll
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.stat
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onIfModalButton
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeld2
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The clue scroll items' options, and where clues come from (see [ClueScrolls] for the flow):
 * - monster drops: the drop tables already name the scroll box (see the drop tables module);
 * - pickpockets and impling jars: the skills publish a [ClueRoll];
 * - mining, woodcutting and fishing: every skilling-pet roll is also a roll for each tier's geode,
 *   nest or bottle (the wiki: the same base chances as the pets, by the formula in [vesselOneIn]).
 */
class ClueScrollScript
@Inject
constructor(
    private val clues: ClueScrolls,
    private val objTypes: ObjTypeList,
    private val random: GameRandom,
    private val objRepo: ObjRepository,
    private val eventBus: EventBus,
) : PluginScript() {
    override fun ScriptContext.startup() {
        for (tier in ClueTierObjs.all) {
            onOpHeld1(tier.box) { clues.openForScroll(player, tier.box, it.slot, tier.tier) }
            onOpHeld1(tier.casket) { clues.openCasket(player, tier.casket, it.slot, tier.tier) }
            for (vessel in tier.vessels) {
                onOpHeld1(vessel) { clues.openForScroll(player, vessel, it.slot, tier.tier) }
            }
        }
        for (scroll in clues.scrolls.values.flatten()) {
            onOpHeld1(scroll) { clues.read(player, scroll, it.slot) }
            onOpHeld2(scroll) { mes(NO_STEPS) }
        }
        onIfModalButton(ClueComponents.reward_close) { ifClose() }

        onEvent<SkillingPetRoll> { rollVessels(this) }
        onEvent<ClueRoll> { roll(this) }
        onEvent<NpcDropEvents.Modify> {
            val floor = clues.modifiers(hero).creatureFloor
            if (floor > 0.0) {
                for (tier in ClueTierObjs.all) {
                    chanceFloors[tier.box.id] = floor
                }
            }
        }
    }

    /** A pickpocket's or an impling jar's chance at a scroll box of the event's tier. */
    fun roll(event: ClueRoll) {
        val floor =
            if (event.source == ClueSource.Impling) clues.modifiers(event.player).creatureFloor
            else 0.0
        val chance = maxOf(1.0 / event.oneIn, floor)
        repeat(event.rolls.coerceAtLeast(1)) {
            if (random.randomDouble() < chance) {
                clues.giveBox(event.player, event.tier)
            }
        }
    }

    /** Each tier's geode, nest or bottle, rolled on its own for a skilling-pet roll of [event]. */
    fun rollVessels(event: SkillingPetRoll) {
        val player = event.player
        val kind = VESSEL_SKILLS[event.pet] ?: return
        if (player.vars[ClueVarBits.vessels_disabled] != 0) {
            return
        }
        val multiplier = clues.modifiers(player).vesselMultiplier
        repeat(event.rolls.coerceAtLeast(1)) {
            for (tier in ClueTierObjs.all) {
                val vessel = kind.vessel(tier) ?: continue
                val oneIn = vesselOneIn(event.baseChance, level(player, event.pet), tier.tier, kind)
                val chance = minOf(1.0, multiplier / oneIn)
                if (random.randomDouble() < chance) {
                    give(player, tier.tier, vessel, event.pet)
                }
            }
        }
    }

    private fun give(player: Player, tier: ClueTier, vessel: ObjType, skill: SkillingPet) {
        player.invAddOrDrop(objRepo, vessel, 1)
        val name = objTypes[vessel].name.lowercase()
        player.mes("<col=ef1020>You find a $name!</col>")
        eventBus.publish(ClueEvents.VesselFound(player, tier, vessel, skill))
    }

    private fun level(player: Player, pet: SkillingPet): Int =
        when (pet) {
            SkillingPet.RockGolem -> player.stat(stats.mining)
            SkillingPet.Beaver -> player.stat(stats.woodcutting)
            else -> player.stat(stats.fishing)
        }

    /** Which item a skill hands out for a tier. */
    enum class VesselKind(val vessel: (ClueTierObjs) -> ObjType?) {
        Geode({ it.geode }),
        Nest({ it.nest }),
        Bottle({ it.bottle }),
    }

    companion object {
        const val NO_STEPS = "This clue has no steps to check: read it to finish the trail."

        val VESSEL_SKILLS =
            mapOf(
                SkillingPet.RockGolem to VesselKind.Geode,
                SkillingPet.Beaver to VesselKind.Nest,
                SkillingPet.Heron to VesselKind.Bottle,
            )

        /** The wiki's clue tier modifiers, applied to the chance's denominator. */
        val TIER_MODIFIERS =
            mapOf(
                ClueTier.Beginner to 0.2,
                ClueTier.Easy to 1.7,
                ClueTier.Medium to 2.0,
                ClueTier.Hard to 3.3,
                ClueTier.Elite to 10.0,
            )

        /**
         * The wiki's "1 in" chance of a [tier] geode, nest or bottle: `floor(floor(base) / (100 +
         * level) * tier)`, where a geode's base is first cut to 70% (Combat Achievements, which
         * would make it 5% more likely, do not exist here). The level is the visible one.
         */
        fun vesselOneIn(baseChance: Int, level: Int, tier: ClueTier, kind: VesselKind): Double {
            val base =
                if (kind == VesselKind.Geode) Math.floor(baseChance * 0.7)
                else baseChance.toDouble()
            val modifier = TIER_MODIFIERS[tier] ?: return Double.POSITIVE_INFINITY
            return maxOf(1.0, Math.floor(base / (100 + level) * modifier))
        }
    }
}
