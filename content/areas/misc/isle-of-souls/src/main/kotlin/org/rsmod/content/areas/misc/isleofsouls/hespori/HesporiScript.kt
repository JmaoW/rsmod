package org.rsmod.content.areas.misc.isleofsouls.hespori

import jakarta.inject.Inject
import org.rsmod.api.config.refs.queues
import org.rsmod.api.config.refs.stats
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.dungeons.Dungeon
import org.rsmod.content.areas.misc.isleofsouls.dungeons.DungeonEntered
import org.rsmod.content.areas.misc.isleofsouls.dungeons.DungeonLocs
import org.rsmod.content.areas.misc.isleofsouls.instances.EnterResult
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.content.skills.farming.FarmingEvents
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The Hespori's cave: the farm's entrance takes a player into their team's cave (65 Farming,
 * boostable, wiki). When the team has no cave going and they carry the Kourend echo orb, it asks
 * first whether to face the Echo; a teammate who follows joins whatever the cave holds, Echo
 * included, with no orb. The cave's exit takes them back. Digging at a grown Hespori wakes it,
 * clearing the dead one gives its owner the drops (the teammates who helped get theirs as it dies),
 * and farming finds Hespori seeds. The fight is [HesporiFights].
 */
class HesporiScript
@Inject
constructor(
    private val fights: HesporiFights,
    private val rewards: HesporiRewards,
    private val seeds: HesporiSeeds,
    private val npcDeath: NpcDeath,
    private val eventBus: EventBus,
    private val killCounts: CollectionKillCounts,
) : PluginScript() {
    override fun ScriptContext.startup() {
        fights.register(Dungeon.HESPORI_CAVE.front)

        onOpLoc1(DungeonLocs.hespori_entrance) { enterCave() }
        onOpLoc1(DungeonLocs.hespori_exit) { leaveCave() }

        onPlayerSoftTimer(hespori_timers.tick) {
            if (!fights.tick(player)) {
                player.clearSoftTimer(hespori_timers.tick)
            }
        }
        onPlayerLogout { fights.sweep(except = player) }

        onEvent<FarmingEvents.HesporiWake> {
            if (fights.wake(player)) {
                woken = true
            }
        }
        onEvent<FarmingEvents.HesporiCleared> { rewards.give(player) }

        // Hespori seeds turn up while farming.
        onEvent<FarmingEvents.HarvestDone> { seeds.onHarvestOrCheck(player) }
        onEvent<FarmingEvents.Checked> { seeds.onHarvestOrCheck(player) }
        onEvent<FarmingEvents.Replanted> {
            if (!crop.needsCheck) {
                seeds.onAutoHarvest(player)
            }
        }

        // The Hespori and the Echo fight by themselves (HesporiFights): they only need their death.
        for (boss in listOf(hespori_npcs.boss, hespori_npcs.echo_boss)) {
            onNpcQueue(boss, queues.com_retaliate_player) {}
            onNpcQueue(boss, queues.death) { die() }
        }
        // A flower that is killed closes, and lives on. Death queues are looked up by the type
        // a npc shows, so the open forms (transmogs) need theirs too.
        for (flower in
            listOf(
                hespori_npcs.flower_closed,
                hespori_npcs.flower_open,
                hespori_npcs.echo_flower_closed,
                hespori_npcs.echo_flower_open,
            )) {
            onNpcQueue(flower, queues.com_retaliate_player) {}
            onNpcQueue(flower, queues.death) { fights.flowerKilled(npc) }
        }
        onEvent<NpcHitEvents.ModifyAny> { fights.hitting(npc, hit, source) }
        onEvent<NpcHitEvents.Landing> { damage = fights.landing(npc, damage) }
    }

    private suspend fun ProtectedAccess.enterCave() {
        arriveDelay()
        if (stat(stats.farming) < FARMING_LEVEL) {
            mes(LEVEL_MESSAGE)
            return
        }
        var echo = false
        // A teammate's cave is joined as it is: the orb only chooses for a new one.
        val teamInside = fights.teamInside(player)
        if (hespori_objs.orb in player.inv && teamInside) {
            mes(TEAM_INSIDE_MESSAGE)
        } else if (hespori_objs.orb in player.inv) {
            startDialogue {
                echo =
                    choice2(
                        "Hespori.",
                        false,
                        "${EchoHesporiLook.NAME}: your patch is emptied.",
                        true,
                        title = "The echo orb hums. What will you face?",
                    )
            }
        }
        when (fights.enterCave(player, echo)) {
            EnterResult.Entered -> eventBus.publish(DungeonEntered(player, Dungeon.HESPORI_CAVE))
            EnterResult.AlreadyInside -> mes("You are already in the cave.")
            EnterResult.NoSpace -> mes("There is no room for another cave right now. Try again.")
            EnterResult.InvalidEntry -> mes("The way into the cave is blocked.")
        }
    }

    private suspend fun ProtectedAccess.leaveCave() {
        arriveDelay()
        if (fights.runOf(player) != null) {
            fights.leave(player)
        } else {
            telejump(Dungeon.HESPORI_CAVE.front)
        }
    }

    /**
     * The Hespori dies: its kill counts, and its owner's patch shows the dead plant to clear. The
     * kill and its tasks are the owner's (the team's tasks count it once); every teammate who
     * helped gets their own kill count and roll now.
     */
    private suspend fun StandardNpcAccess.die() {
        val hero = fights.heroOf(npc)
        val helpers = fights.helpersOf(npc).filter { it !== hero }
        val echo = npc.type.id == hespori_npcs.echo_boss.id
        fights.bossDied(npc)
        eventBus.publish(NpcDeathEvents.Killed(npc, hero))
        for (helper in helpers) {
            killCounts.addKill(helper, npc.visType.name)
            if (echo) {
                EchoPromises.countKill(helper, EchoPromises.HESPORI)
            }
            rewards.giveShare(helper, echo)
        }
        val dying: Npc = npc
        npcDeath.deathNoDrops(this)
        fights.afterDeath(dying)
    }

    companion object {
        const val TEAM_INSIDE_MESSAGE =
            "The echo orb stays quiet: your team is already in the cave. You join them."

        /** The Farming Guild's cave needs 65 Farming (wiki; boosts count). */
        const val FARMING_LEVEL = 65

        const val LEVEL_MESSAGE = "You need a Farming level of $FARMING_LEVEL to enter this cave."
    }
}
