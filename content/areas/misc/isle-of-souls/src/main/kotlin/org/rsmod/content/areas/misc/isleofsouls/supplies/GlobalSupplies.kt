package org.rsmod.content.areas.misc.isleofsouls.supplies

import jakarta.inject.Inject
import kotlin.math.ceil
import org.rsmod.api.config.constants
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.stat.cookingLvl
import org.rsmod.api.player.stat.herbloreLvl
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.echo_dk_npcs
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueRelicTools
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicItem
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.queue.WorldQueueList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The event's global supplies table: food and potions on top of a monster's own drops, so a one-day
 * event is spent fighting rather than gathering. Rules (numbers from [SupplySettings]):
 * - **Which kills.** Only a monster with a proper drop table rolls it (the roll hangs on
 *   [NpcDropEvents.Rolled], which a kill without a table never sends), and never inside the raids,
 *   the Gauntlet, the Fight Caves, the Inferno or the Colosseum ([SupplyExclusions]). Monsters
 *   below combat level 50 give nothing.
 * - **Who.** Every player who did at least 10% of the monster's hitpoints in damage gets a roll of
 *   their own. A kill rolled from a stand-in npc with no damage record (Hespori, the Echo kings)
 *   rolls for the player the kill's loot went to.
 * - **Sustain layer** (unnoted). Each roll is 1-3 cooked food (by combat level: lobster or
 *   swordfish, monkfish or shark, shark or karambwan at 200+) and a 25% chance of a prayer potion
 *   or super restore. A kill rolls hitpoints / 150 times: capped at once (so a chance below 150
 *   hitpoints) and at twice for a boss.
 * - **Stockpile layer** (noted), with the same chance as one roll: hitpoints / 125 raw fish and
 *   hitpoints / 500 potion kits (a grimy herb and its secondary: prayer, super restore or Saradomin
 *   brew). Fish and kits step down to ones the player can cook or make. Animal Wrangler gets the
 *   fish cooked, 1.5 times as many and whatever their Cooking level; Friendly Forager gets
 *   unfinished potions in place of the grimy herbs.
 * - **Bosses** ([GlobalSupplyTables.bosses]) add their bonus potions and count towards a supply
 *   crate every 10 boss kills (any bosses).
 *
 * The drops land under the player they are for, visible only to them at first, and join that kill
 * in the loot tracker. The relics' drop boost never applies, and nothing is announced.
 */
class GlobalSupplies
@Inject
constructor(
    private val roller: GlobalSupplyRoller,
    private val exclusions: SupplyExclusions,
    private val relics: LeagueRelicTools,
    private val players: PlayerList,
    private val objRepo: ObjRepository,
    private val objTypes: ObjTypeList,
    private val npcDeath: NpcDeath,
    private val worldQueues: WorldQueueList,
    private val mapClock: MapClock,
) : PluginScript() {
    /** A death being handed out: who earned a roll and who has had theirs. */
    private class Death(val cycle: Int, val qualified: List<Player>) {
        val done = HashSet<Player>()
    }

    private val deaths = HashMap<Npc, Death>()

    override fun ScriptContext.startup() {
        onEvent<NpcDropEvents.Rolled> { onRolled(npc, hero, drops) }
    }

    /** [hero] got [drops] from [npc]'s table (once per player the kill's loot went to). */
    fun onRolled(npc: Npc, hero: Player, drops: List<DropResult>) {
        val settings = EventSettings.current.supplies
        if (!settings.enabled) {
            return
        }
        val target = targetOf(npc)
        if (target.hitpoints <= 0) {
            return
        }
        val heroes = npc.heroPoints.toMutableList().filter { it.points > 0 }
        if (heroes.isEmpty()) {
            give(hero, npc, target, settings, sameKill = drops.isNotEmpty())
            return
        }

        val cycle = mapClock.cycle
        var death = deaths[npc]?.takeIf { it.cycle == cycle }
        if (death == null) {
            val need = ceil(target.hitpoints * settings.minDamageShare).toInt().coerceAtLeast(1)
            val qualified =
                heroes
                    .filter { it.points >= need }
                    .mapNotNull { hero -> players.firstOrNull { it.uuid == hero.uuid } }
            val created = Death(cycle, qualified)
            deaths[npc] = created
            death = created
            // Whoever earned a roll but was not given loot of the kill (most kills give it to the
            // top damager only) gets theirs once every loot roll of this tick has been sent.
            worldQueues.add(1) {
                for (player in created.qualified) {
                    if (created.done.add(player)) {
                        give(player, npc, target, EventSettings.current.supplies, sameKill = false)
                    }
                }
                if (deaths[npc] === created) {
                    deaths.remove(npc)
                }
            }
        }
        if (hero in death.qualified && death.done.add(hero)) {
            give(hero, npc, target, settings, sameKill = drops.isNotEmpty())
        }
    }

    /** What the table knows of [npc]: its hitpoints, combat level and boss entry. */
    fun targetOf(npc: Npc): SupplyTarget {
        val type = npc.type
        if (type.id == echo_dk_npcs.uniques.id) {
            val boss = GlobalSupplyTables.boss("dagannoth kings")
            return SupplyTarget(GlobalSupplyTables.ECHO_DK_HITPOINTS, type.vislevel, boss)
        }
        val boss = GlobalSupplyTables.boss(type.name)
        return SupplyTarget(boss?.hitpoints ?: type.hitpoints, type.vislevel, boss)
    }

    private fun give(
        player: Player,
        npc: Npc,
        target: SupplyTarget,
        settings: SupplySettings,
        sameKill: Boolean,
    ) {
        if (exclusions.isExcluded(player)) {
            return
        }
        val recipient =
            SupplyRecipient(
                cookingLevel = player.cookingLvl,
                herbloreLevel = player.herbloreLvl,
                wrangler = relics.isChosen(player, RelicItem.AnimalWrangler),
                forager = relics.isChosen(player, RelicItem.FriendlyForager),
            )
        val drops = roller.roll(target, recipient, settings).toMutableList()
        if (target.boss != null && settings.crateEvery > 0) {
            val kills = player.vars[supply_varps.boss_kills] + 1
            VarPlayerIntMapSetter.set(player, supply_varps.boss_kills, kills)
            if (kills % settings.crateEvery == 0) {
                for ((obj, count) in GlobalSupplyTables.crate) {
                    drops += DropResult(objTypes.cert(objTypes[obj]), count)
                }
                player.mes("You find a supply crate among the loot.")
            }
        }
        if (drops.isEmpty()) {
            return
        }
        val duration = player.lootDropDuration ?: constants.lootdrop_duration
        for (drop in drops) {
            objRepo.add(drop.obj, player.coords, duration, player, count = drop.count)
        }
        npcDeath.sendLootTracker(player, npc, drops, sameKill)
    }
}
