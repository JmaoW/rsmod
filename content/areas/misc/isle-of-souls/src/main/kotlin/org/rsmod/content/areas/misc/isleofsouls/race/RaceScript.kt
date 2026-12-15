package org.rsmod.content.areas.misc.isleofsouls.race

import jakarta.inject.Inject
import org.rsmod.api.config.refs.modlevels
import org.rsmod.api.death.PlayerDeathEvents
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.player.output.mes
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onCommand
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueStandings
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoBossKilled
import org.rsmod.content.areas.misc.isleofsouls.tasks.EchoPromises
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskCompleted
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.TeamMessages
import org.rsmod.content.interfaces.collectionlog.CollectionKillCountAdded
import org.rsmod.content.interfaces.collectionlog.CollectionLogSlotFilled
import org.rsmod.content.other.cluescrolls.ClueEvents
import org.rsmod.content.skills.slayer.scripts.SlayerEvents
import org.rsmod.content.skills.thieving.scripts.Pickpocketing
import org.rsmod.game.entity.Player
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Connects the game to the race: claims from the events [RaceTriggers] listens for, the end-of-tick
 * flush that announces them (and holds back other broadcasts), `::teamtasks`, and the admin
 * commands.
 *
 * Level ups reach the race from `LeagueEventScript` (only one default advance-stat script can be
 * bound) and mastery unlocks from `LeagueMasteryScript`.
 */
class RaceScript
@Inject
constructor(
    private val race: RaceTracker,
    private val triggers: RaceTriggers,
    private val announcer: LeagueAnnouncer,
    private val standings: LeagueStandings,
    private val teams: LeagueTeams,
    private val admin: RaceAdmin,
) : PluginScript() {
    private var tick = 0

    override fun ScriptContext.startup() {
        onEvent<GameLifecycle.StartCycle> {
            tick++
            race.newCycle()
        }

        onEvent<GameLifecycle.EndCycle> {
            announcer.flush(race.takeClaimed(), tick)
            announcer.adminClaimed(race.takeAdminClaimed())
            standings.takeLeadChange()?.let(announcer::leadTaken)
        }

        onEvent<CollectionKillCountAdded> {
            triggers.killCount(player, counter.internalName ?: return@onEvent, amount)
        }
        onEvent<EchoBossKilled> { triggers.echo(hero, key) }
        onEvent<CollectionLogSlotFilled> { triggers.slotFilled(player, obj) }
        onEvent<Pickpocketing.Pickpocketed> {
            for (item in loot) {
                triggers.item(player, item.obj.id)
            }
        }
        onEvent<NpcDropEvents.Rolled> {
            if (drops.any { EchoPromises.isUnique(npc.type.id, it.obj) }) {
                triggers.echoUnique(hero)
            }
        }
        onEvent<ClueEvents.CasketOpened> { triggers.casket(player, tier.name) }
        onEvent<SlayerEvents.Completed> { triggers.slayerTask(player, master?.key) }
        onEvent<SlayerEvents.SuperiorKilled> { triggers.superior(player) }
        onEvent<PlayerDeathEvents.Died> { triggers.playerDied(player) }
        onEvent<LeagueTaskCompleted> { team?.let { triggers.leaguePoints(player, it) } }
        onWearposChange { triggers.worn(player) }

        onCommand("teamtasks") {
            desc = "Show your team's points and latest completed team tasks"
            cheat {
                if (!race.open) {
                    player.mes(RaceMessages.CLOSED)
                }
                val team = teams.teamOf(player)
                if (team == null) {
                    player.mes(TeamMessages.NOT_ON_TEAM)
                } else {
                    val ranked = standings.official()
                    val standing = ranked.firstOrNull { it.teamId == team.id }
                    player.mes(
                        TeamMessages.raceSummary(
                            points = standing?.points ?: 0,
                            claims = standing?.claims ?: 0,
                            rank = standing?.rank,
                            teams = ranked.size,
                        )
                    )
                    val latest =
                        race.claims
                            .filter { team.id in it.teamIds }
                            .sortedByDescending { it.at }
                            .take(RECENT_CLAIMS)
                    if (latest.isNotEmpty()) {
                        player.mes(RaceMessages.recentHeader())
                    }
                    for (claim in latest) {
                        val task = RaceTasks.byId[claim.taskId] ?: continue
                        player.mes(RaceMessages.recent(task, claim.claimants.map { it.name }))
                    }
                }
                val claimed = race.claims.count { it.taskId in RaceTasks.byId }
                player.mes(RaceMessages.progress(claimed, RaceTasks.all.size))
                player.mes(RaceMessages.WIKI)
            }
        }

        onCommand("teamtaskcomplete") {
            modLevel = modlevels.admin
            desc = "Mark a team task completed by a team (optionally name the player and a reason)"
            invalidArgs =
                TeamMessages.usage(
                    "::teamtaskcomplete task team-id [player] [- reason]",
                    "::teamtaskcomplete B07 2 alice - trigger missed",
                )
            cheat {
                val (words, reason) = splitReason(args)
                val teamId = words[1].toInt()
                val username = words.drop(2).joinToString(" ").ifBlank { null }
                player.mes(admin.complete(words[0], teamId, username, by(player), reason).message)
            }
        }

        onCommand("teamtaskaddteam") {
            modLevel = modlevels.admin
            desc = "Add another team to a completed team task, keeping its time"
            invalidArgs =
                TeamMessages.usage(
                    "::teamtaskaddteam task team-id [player] [- reason]",
                    "::teamtaskaddteam C03 4 carl - was in the raid",
                )
            cheat {
                val (words, reason) = splitReason(args)
                val teamId = words[1].toInt()
                val username = words.drop(2).joinToString(" ").ifBlank { null }
                player.mes(admin.addTeam(words[0], teamId, username, by(player), reason).message)
            }
        }

        onCommand("teamtaskreopen") {
            modLevel = modlevels.admin
            desc = "Reopen a team task, taking it back off whoever completed it"
            invalidArgs =
                TeamMessages.usage("::teamtaskreopen task [- reason]", "::teamtaskreopen B07")
            cheat {
                val (words, reason) = splitReason(args)
                player.mes(admin.reopen(words[0], by(player), reason).message)
            }
        }

        onCommand("teamtaskrestore") {
            modLevel = modlevels.admin
            desc = "Put back the completion a team task's latest reopen took away"
            invalidArgs =
                TeamMessages.usage("::teamtaskrestore task [- reason]", "::teamtaskrestore B07")
            cheat {
                val (words, reason) = splitReason(args)
                player.mes(admin.restore(words[0], null, by(player), reason).message)
            }
        }

        onCommand("teamtaskhistory") {
            modLevel = modlevels.admin
            desc = "Show the latest team task changes (all, or one task's)"
            invalidArgs =
                TeamMessages.usage("::teamtaskhistory [task]", "::teamtaskhistory B07")
            cheat {
                val taskId = args.firstOrNull()?.uppercase()
                val entries = race.history.recent(HISTORY_LINES, taskId)
                if (entries.isEmpty()) {
                    player.mes(RaceMessages.HISTORY_EMPTY)
                    return@cheat
                }
                player.mes(RaceMessages.historyHeader(taskId))
                for (entry in entries) {
                    player.mes(admin.historyLine(entry))
                }
            }
        }
    }

    /** The admin's login, as the history records who made a change. */
    private fun by(player: Player): String = player.username.lowercase()

    internal companion object {
        const val RECENT_CLAIMS = 5
        const val HISTORY_LINES = 5

        /**
         * Splits a command's words at a lone `-`: the words before it, and the reason after it
         * (`null` when there is none).
         */
        fun splitReason(args: List<String>): Pair<List<String>, String?> {
            val dash = args.indexOf("-")
            if (dash < 0) {
                return args to null
            }
            val reason = args.drop(dash + 1).joinToString(" ").trim().ifEmpty { null }
            return args.take(dash) to reason
        }
    }
}
