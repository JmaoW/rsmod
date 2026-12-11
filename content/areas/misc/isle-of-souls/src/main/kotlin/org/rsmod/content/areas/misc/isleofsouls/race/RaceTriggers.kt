package org.rsmod.content.areas.misc.isleofsouls.race

import jakarta.inject.Inject
import org.rsmod.api.combat.mastery.MasteryStyle
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.stat.PlayerSkillXP
import org.rsmod.api.player.stat.statBase
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.event.LeaguePets
import org.rsmod.content.areas.misc.isleofsouls.pvp.PvpFights
import org.rsmod.content.areas.misc.isleofsouls.pvp.PvpZones
import org.rsmod.content.areas.misc.isleofsouls.relics.RelicData
import org.rsmod.content.areas.misc.isleofsouls.tasks.LeagueTaskTracker
import org.rsmod.content.areas.misc.isleofsouls.tasks.leagueStats
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.Team
import org.rsmod.content.interfaces.collectionlog.CollectionLog
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.stat.StatType

/**
 * Turns things that happen in the game into race claims. Each function is called by [RaceScript]
 * (or another script) when its kind of thing happens, and tries the tasks whose trigger it matches.
 * Nothing is checked at login and nothing is looked back on: a task is claimed by doing the thing
 * while the race is open (see `docs/isle_of_souls_race_tasks.md`, rule 2).
 */
class RaceTriggers
@Inject
constructor(
    private val race: RaceTracker,
    private val teams: LeagueTeams,
    private val tasks: LeagueTaskTracker,
    private val players: PlayerList,
    private val objTypes: ObjTypeList,
    private val collectionLog: CollectionLog,
    private val fights: PvpFights,
) {
    /** The team boss kills already counted this tick, so a duo's kill counts once for the team. */
    private val countedKills = hashMapOf<Pair<Int, String>, Int>()

    /** [player]'s [stat] has just gone up a level. */
    fun levelUp(player: Player, stat: StatType) {
        if (race.claimingTeam(player) == null) {
            return
        }
        val name = stat.internalName
        val level = player.statBase(stat)
        val combat = PlayerSkillXP.calculateCombatLevel(player)
        val total = leagueStats.sumOf { player.statBase(it) }
        val maxed = maxedStats.all { player.statBase(it) >= MAX_LEVEL }
        race.trigger(player) {
            when (it) {
                is RaceTrigger.Level -> it.stat == name && level >= it.level
                is RaceTrigger.Combat -> combat >= it.level
                is RaceTrigger.Total -> total >= it.level
                RaceTrigger.Maxed -> maxed
                else -> false
            }
        }
        teamLevels(player)
    }

    /**
     * The team tasks: both members at 99 in the same skill, both at 126 combat. Every member has to
     * be online, so it is tried again at the next level up of any of them.
     */
    private fun teamLevels(player: Player) {
        val team = race.claimingTeam(player) ?: return
        val members = teams.onlineMembers(team)
        if (members.size < team.members.size || members.size < 2) {
            return
        }
        val same99 = maxedStats.any { stat -> members.all { it.statBase(stat) >= MAX_LEVEL } }
        val all126 = members.all { PlayerSkillXP.calculateCombatLevel(it) >= MAX_COMBAT }
        race.trigger(player) {
            when (it) {
                RaceTrigger.TeamSame99 -> same99
                RaceTrigger.Team126 -> all126
                else -> false
            }
        }
    }

    /**
     * A collection log kill count of [player] went up by [amount]. Counts towards the team's boss
     * kills (once per team per counter per tick) when it is one of the race's boss counters.
     */
    fun killCount(player: Player, counter: String, amount: Int) {
        val team = race.claimingTeam(player) ?: return
        val name = counter.removePrefix(RaceTrigger.KC_PREFIX)
        race.trigger(player) { it is RaceTrigger.KillCount && name in it.counters }
        if (name !in RaceTasks.bossCounters) {
            return
        }
        val key = team.id to name
        if (countedKills[key] == race.cycle) {
            return
        }
        if (countedKills.size > PRUNE_AT) {
            countedKills.values.removeIf { it != race.cycle }
        }
        countedKills[key] = race.cycle
        val kills = race.addTeamCounter(team, BOSS_KILLS, amount)
        race.trigger(player) { it is RaceTrigger.KillTotal && kills >= it.kills }
    }

    /** [player] helped kill the echo boss [key] (an `EchoBosses` key). */
    fun echo(player: Player, key: String) {
        race.trigger(player) { it is RaceTrigger.Echo && it.key == key }
    }

    /** [player] was given [obj]: a new collection log slot, or pickpocket loot. */
    fun item(player: Player, obj: Int) {
        if (race.claimingTeam(player) == null) {
            return
        }
        val name = objTypes[obj]?.name ?: return
        val pet = LeaguePets.isPet(name) || LeaguePets.isPetObj(obj)
        race.trigger(player) {
            when (it) {
                is RaceTrigger.Item -> it.matches(name)
                RaceTrigger.Pet -> pet
                else -> false
            }
        }
    }

    /** [player] filled a new collection log slot. */
    fun slotFilled(player: Player, obj: Int) {
        if (race.claimingTeam(player) == null) {
            return
        }
        item(player, obj)
        val slots = collectionLog.slotCounts(player).sum()
        race.trigger(player) { it is RaceTrigger.ClogSlots && slots >= it.slots }
    }

    /** [player] got an echo boss unique from a drop. */
    fun echoUnique(player: Player) {
        race.trigger(player) { it == RaceTrigger.EchoUnique }
    }

    /** [player] changed what they wear. */
    fun worn(player: Player) {
        if (race.claimingTeam(player) == null) {
            return
        }
        val names = player.worn.mapNotNull { obj -> obj?.let { objTypes[it.id]?.name } }
        race.trigger(player) { trigger ->
            if (trigger !is RaceTrigger.Equip) {
                return@trigger false
            }
            fun wearing(prefix: String) = names.any { it.startsWith(prefix, ignoreCase = true) }
            if (trigger.all) trigger.names.all(::wearing) else trigger.names.any(::wearing)
        }
    }

    /** [player] opened a reward casket of [tier] (a `ClueTier` name). */
    fun casket(player: Player, tier: String) {
        race.trigger(player) { it is RaceTrigger.Clue && it.tier.equals(tier, ignoreCase = true) }
    }

    /** [player] finished a Slayer task, from [master] (`null` for none). */
    fun slayerTask(player: Player, master: String?) {
        if (race.claimingTeam(player) == null) {
            return
        }
        val done = race.addPlayerCounter(player, SLAYER_TASKS)
        race.trigger(player) {
            when (it) {
                is RaceTrigger.SlayerMaster -> it.key.equals(master, ignoreCase = true)
                is RaceTrigger.SlayerTasks -> done >= it.tasks
                else -> false
            }
        }
    }

    /** [player] killed a superior Slayer monster. */
    fun superior(player: Player) {
        race.trigger(player) { it == RaceTrigger.Superior }
    }

    /** [player] unlocked tier [tier] of the [style] combat mastery. */
    fun mastery(player: Player, style: MasteryStyle, tier: Int) {
        race.trigger(player) { it is RaceTrigger.Mastery && it.style == style && tier >= it.tier }
    }

    /** [player]'s team completed a league task, so its League Points may reach a relic tier. */
    fun leaguePoints(player: Player, team: Team) {
        val points = tasks.points(team)
        val thresholds = RelicData.thresholds
        race.trigger(player) {
            it is RaceTrigger.RelicTier &&
                it.tier in 1..thresholds.size &&
                points >= thresholds[it.tier - 1]
        }
    }

    /**
     * [victim] died. The player who did the most damage claims the PvP kill when they are on a
     * different team, fought the victim in the last minute, and the victim died in an open zone.
     */
    fun playerDied(victim: Player) {
        val victimTeam = teams.teamOf(victim) ?: return
        if (PvpZones.open(victim.coords, EventSettings.current.pvp) == null) {
            return
        }
        val killer = victim.findHero(players) ?: return
        val killerTeam = race.claimingTeam(killer) ?: return
        if (killerTeam.id == victimTeam.id || !fights.recentlyFought(killer, victim)) {
            return
        }
        race.trigger(killer) { it == RaceTrigger.PvpKill }
    }

    companion object {
        const val BOSS_KILLS = "bossKills"
        const val SLAYER_TASKS = "slayerTasks"

        private const val MAX_LEVEL = 99
        private const val MAX_COMBAT = 126
        private const val PRUNE_AT = 256

        /** "Maxed" and the team 99: every league skill but Construction, which is not trained. */
        private val maxedStats: List<StatType> by lazy { leagueStats - stats.construction }
    }
}
