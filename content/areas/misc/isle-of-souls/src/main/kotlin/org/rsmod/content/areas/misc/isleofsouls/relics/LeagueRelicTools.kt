package org.rsmod.content.areas.misc.isleofsouls.relics

import jakarta.inject.Inject
import org.rsmod.api.config.refs.objs
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.content.areas.misc.isleofsouls.bank.TeamBanks
import org.rsmod.content.areas.misc.isleofsouls.chat.LeagueChat
import org.rsmod.content.areas.misc.isleofsouls.configs.isle_objs
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.teams.Team
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList

/**
 * Relics that hand out an item. Their effects only work while the [item] is in the inventory or
 * equipped, and the item is given back if it goes missing.
 */
enum class RelicItem(val tier: Int, val option: Int, val item: ObjType) {
    PowerMiner(0, 1, objs.league_trailblazer_pickaxe),
    Lumberjack(0, 2, objs.league_trailblazer_axe),
    AnimalWrangler(0, 3, objs.league_trailblazer_harpoon),
    CornerCutter(1, 1, isle_objs.sages_greaves),
    FriendlyForager(1, 2, isle_objs.foragers_pouch),
    ClueCompass(2, 1, isle_objs.clue_compass),
    BankHeist(2, 2, isle_objs.bankers_briefcase),
    FairysFlight(2, 3, isle_objs.fairy_mushroom),
    TotalRecall(5, 1, isle_objs.crystal_of_echoes),
    BankersNote(5, 2, isle_objs.bankers_note),
    PocketWorkshop(6, 1, isle_objs.pocket_workshop),
    Grimoire(6, 2, isle_objs.arcane_grimoire),
    Guardian(7, 2, isle_objs.guardian_horn),
}

/** Hands out the relic items and tells the relic effects whether they are active. */
class LeagueRelicTools
@Inject
constructor(
    private val relics: LeagueRelicTracker,
    private val objTypes: ObjTypeList,
    private val teams: LeagueTeams,
    private val teamBanks: TeamBanks,
) {
    /** Whether [relic] is the chosen relic of its tier and its item is carried or equipped. */
    fun isActive(player: Player, relic: RelicItem): Boolean =
        isChosen(player, relic) && holds(player, relic.item)

    /**
     * Gives the player the item of every chosen relic they do not have anywhere. It goes to the
     * bank when the inventory is full.
     *
     * On a team the bank is shared, so a copy in it may be a teammate's. There the bank only covers
     * the player if it holds a copy for every member owed one (see [TeamBanks.claim]) who is not
     * carrying their own. Offline members are counted as owed, since their copy may be the banked
     * one; at worst that hands out a spare.
     */
    fun ProtectedAccess.grantMissing() {
        val team = teams.teamOf(player)
        for (relic in RelicItem.entries) {
            val chosen = isChosen(player, relic)
            team?.let { teamBanks.claim(it, player, relic.item.id, owed = chosen) }
            if (!chosen || holds(player, relic.item) || bankCovers(bank, team, relic)) {
                continue
            }
            val added = invAdd(inv, relic.item).success || invAdd(bank, relic.item).success
            if (added) {
                mes("You receive the ${LeagueChat.blue(objTypes[relic.item].name)}.")
            }
        }
    }

    /** Whether the copies of [relic]'s item in [bank] leave one for its player. */
    private fun bankCovers(bank: Inventory, team: Team?, relic: RelicItem): Boolean {
        if (team == null) {
            return relic.item in bank
        }
        val owed =
            teamBanks.claimants(team, relic.item.id).count { name ->
                val member = teams.onlinePlayer(name) ?: return@count true
                isChosen(member, relic) && !holds(member, relic.item)
            }
        return bank.count(objTypes[relic.item]) >= owed
    }

    /** Whether [relic] is the chosen relic of its tier, whether or not its item is carried. */
    fun isChosen(player: Player, relic: RelicItem): Boolean =
        relics.has(player, relic.tier, relic.option)

    private fun holds(player: Player, item: ObjType): Boolean =
        item in player.inv || item in player.worn
}
