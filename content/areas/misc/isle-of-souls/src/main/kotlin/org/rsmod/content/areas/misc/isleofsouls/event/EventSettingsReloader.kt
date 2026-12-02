package org.rsmod.content.areas.misc.isleofsouls.event

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import java.nio.file.Files
import java.nio.file.Path
import org.rsmod.api.game.process.player.AutosaveSettings
import org.rsmod.api.repo.RespawnSpeed
import org.rsmod.content.areas.misc.isleofsouls.colosseum.Colosseum
import org.rsmod.content.areas.misc.isleofsouls.dungeons.GodWarsCrossingItems
import org.rsmod.content.areas.misc.isleofsouls.dungeons.GodWarsSettings
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveSettings
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaves
import org.rsmod.content.areas.misc.isleofsouls.inferno.Inferno
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoSettings
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueFiles
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.TeamMembership
import org.rsmod.game.entity.PlayerList

/** What a live reload of `event-settings.json` did. */
data class EventReloadResult(
    /** Why the file was rejected, or `null` if it was applied. A rejected file changes nothing. */
    val error: String?,
    val changes: List<SettingChange> = emptyList(),
    val unknownKeys: List<String> = emptyList(),
    /** What the reload did beyond swapping the numbers, in plain words. */
    val notes: List<String> = emptyList(),
    /** The lines broadcast to everyone online about the changes ([SettingBroadcasts]). */
    val broadcasts: List<String> = emptyList(),
) {
    val applied: Boolean
        get() = error == null
}

/**
 * Re-reads `event-settings.json` while the server runs and applies it (always on the game thread).
 *
 * Most settings are read from [EventSettings.current] whenever content needs them, so swapping it
 * is enough. The rest are copied somewhere at startup and are pushed again here: the Fight Cave,
 * Inferno and Colosseum modes (a run copies its mode when it starts, so only new runs change), the
 * respawn speed, the God Wars crossing items and the base XP rate (set on everyone online).
 *
 * Team points are worked out from completed tasks and the tier points, so a change to the task
 * points, relic thresholds or mastery points refreshes every online team member's league varps and
 * the standings, leader and scoreboard files.
 *
 * The whole file is parsed before anything changes, so a bad file leaves the running settings as
 * they were. Changes players notice are broadcast to everyone online ([SettingBroadcasts]), unless
 * there was no earlier file to compare with.
 */
class EventSettingsReloader
@Inject
constructor(
    private val autosave: AutosaveSettings,
    private val caves: FightCaves,
    private val inferno: Inferno,
    private val colosseum: Colosseum,
    private val respawnSpeed: RespawnSpeed,
    private val players: PlayerList,
    private val teams: LeagueTeams,
    private val membership: TeamMembership,
    private val standings: LeagueStandings,
    private val scoreboard: LeagueScoreboard,
    private val announcer: LeagueAnnouncer,
) {
    private val logger = InlineLogger()

    fun reload(dir: Path = LeagueFiles.DATA_DIR): EventReloadResult {
        val file = dir.resolve(FightCaveSettings.FILE)
        val text =
            try {
                if (Files.exists(file)) Files.readString(file) else "{}"
            } catch (e: Exception) {
                return EventReloadResult(error = "the file could not be read: ${e.message}")
            }
        val parsed =
            try {
                Parsed(
                    tree = EventSettingsKeys.parseTree(text),
                    event = EventSettings.parse(text),
                    caves = FightCaveSettings.parse(text),
                    inferno = InfernoSettings.parse(text),
                    respawn = RespawnSettings.parse(text),
                    godWars = GodWarsSettings.parse(text),
                )
            } catch (e: Exception) {
                val reason = e.message?.lineSequence()?.first()?.trim()?.ifEmpty { null }
                return EventReloadResult(error = reason ?: "the file could not be parsed")
            }

        val baseline = EventSettings.appliedTree
        val changes = EventSettingsKeys.diff(baseline, parsed.tree)
        val notes = apply(parsed, changes)
        EventSettings.appliedTree = parsed.tree
        // With no baseline every key looks new, which would announce the whole file.
        val broadcasts = if (baseline == null) emptyList() else SettingBroadcasts.lines(changes)
        broadcasts.forEach(announcer::broadcast)
        logger.info {
            "Reloaded event-settings.json: ${changes.size} change(s)" +
                changes.joinToString(prefix = if (changes.isEmpty()) "" else ": ") {
                    "${it.path} ${it.old ?: "(default)"} -> ${it.new ?: "(default)"}"
                }
        }
        return EventReloadResult(
            error = null,
            changes = changes,
            unknownKeys = parsed.event.unknownKeys,
            notes = notes,
            broadcasts = broadcasts,
        )
    }

    private fun apply(parsed: Parsed, changes: List<SettingChange>): List<String> {
        val notes = mutableListOf<String>()
        val settings = parsed.event
        EventSettingsScript.push(settings, autosave)
        caves.settings = parsed.caves
        inferno.settings = parsed.inferno
        colosseum.settings = settings.colosseum
        respawnSpeed.speed = parsed.respawn.speed
        GodWarsCrossingItems.required = parsed.godWars.crossingItems

        val xpRate = settings.baseXpRate
        if (xpRate != null && changes.any { it.path == "baseXpRate" }) {
            var count = 0
            for (player in players) {
                player.xpRate = xpRate
                count++
            }
            notes += "Base XP rate ${xpRate}x set on $count player(s) online."
        } else if (xpRate == null && changes.any { it.path == "baseXpRate" }) {
            notes += "Base XP rate removed: characters keep the rate they have now."
        }

        if (EventSettingsKeys.rescales(changes)) {
            var refreshed = 0
            for (team in teams.teams) {
                for (member in teams.onlineMembers(team)) {
                    membership.refresh(member)
                    refreshed++
                }
            }
            standings.syncLeader()
            scoreboard.refresh()
            notes +=
                "Team points recalculated; $refreshed team member(s) online were refreshed. " +
                    "Client screens may still print the cache's numbers."
        }

        if (changes.any { it.timing == SettingTiming.NewRuns }) {
            notes += "Fight Cave, Inferno and Colosseum changes apply to runs started from now on."
        }
        if (changes.any { it.timing == SettingTiming.NextRaid }) {
            notes += "Raid changes apply to the next party or raid."
        }
        return notes
    }

    private class Parsed(
        val tree: com.fasterxml.jackson.databind.JsonNode,
        val event: EventSettings,
        val caves: FightCaveSettings,
        val inferno: InfernoSettings,
        val respawn: RespawnSettings,
        val godWars: GodWarsSettings,
    )
}
