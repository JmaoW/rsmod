package org.rsmod.content.areas.misc.isleofsouls

import org.rsmod.api.account.character.CharacterDataStage
import org.rsmod.api.combat.mastery.CombatMasteryProvider
import org.rsmod.api.game.process.npc.hunt.HuntTolerance
import org.rsmod.api.game.process.player.RunDrainMod
import org.rsmod.api.shops.ShopNoting
import org.rsmod.api.specials.SpecialAttackMap
import org.rsmod.api.stats.xpmod.XpMod
import org.rsmod.api.weapons.WeaponMap
import org.rsmod.content.areas.misc.isleofsouls.barrows.Barrows
import org.rsmod.content.areas.misc.isleofsouls.barrows.BarrowsGear
import org.rsmod.content.areas.misc.isleofsouls.cerberus.Cerberus
import org.rsmod.content.areas.misc.isleofsouls.cerberus.EchoCerberus
import org.rsmod.content.areas.misc.isleofsouls.colosseum.Colosseum
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumWeapons
import org.rsmod.content.areas.misc.isleofsouls.construction.HouseBuilding
import org.rsmod.content.areas.misc.isleofsouls.construction.HouseLoadingScreen
import org.rsmod.content.areas.misc.isleofsouls.construction.HouseViewer
import org.rsmod.content.areas.misc.isleofsouls.construction.TeamHouses
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.DagannothKings
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.EchoDagannothKings
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueEvent
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueScoreboard
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueStandings
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaves
import org.rsmod.content.areas.misc.isleofsouls.gauntlet.Gauntlet
import org.rsmod.content.areas.misc.isleofsouls.gauntlet.GauntletWeapons
import org.rsmod.content.areas.misc.isleofsouls.giants.Bryophyta
import org.rsmod.content.areas.misc.isleofsouls.giants.Obor
import org.rsmod.content.areas.misc.isleofsouls.grotesque.EchoGrotesqueGuardians
import org.rsmod.content.areas.misc.isleofsouls.grotesque.GrotesqueGuardians
import org.rsmod.content.areas.misc.isleofsouls.hespori.HesporiFights
import org.rsmod.content.areas.misc.isleofsouls.hespori.NaturesReprisalWeapons
import org.rsmod.content.areas.misc.isleofsouls.hydra.AlchemicalHydra
import org.rsmod.content.areas.misc.isleofsouls.inferno.Inferno
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceLoginPipeline
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.kalphite.DrygoreBlowpipeWeapons
import org.rsmod.content.areas.misc.isleofsouls.kalphite.EchoKalphiteQueen
import org.rsmod.content.areas.misc.isleofsouls.kalphite.KalphiteQueen
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.EchoKingBlackDragon
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.KingBlackDragon
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.ThunderKhopeshWeapons
import org.rsmod.content.areas.misc.isleofsouls.magic.IsleTeleportProvider
import org.rsmod.content.areas.misc.isleofsouls.magic.LeagueSpellTeams
import org.rsmod.content.areas.misc.isleofsouls.masteries.LeagueMasteryTracker
import org.rsmod.content.areas.misc.isleofsouls.pets.Pets
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTracker
import org.rsmod.content.areas.misc.isleofsouls.race.RaceTriggers
import org.rsmod.content.areas.misc.isleofsouls.race.RaceWikiFeed
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueGoldenGod
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueRunDrainMod
import org.rsmod.content.areas.misc.isleofsouls.relics.LeagueXpMod
import org.rsmod.content.areas.misc.isleofsouls.revenant.RevenantSpecials
import org.rsmod.content.areas.misc.isleofsouls.revenant.RevenantTolerance
import org.rsmod.content.areas.misc.isleofsouls.revenant.RevenantWeapons
import org.rsmod.content.areas.misc.isleofsouls.scurrius.Scurrius
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.EchoThermy
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.Thermy
import org.rsmod.content.areas.misc.isleofsouls.teams.LeagueTeams
import org.rsmod.content.areas.misc.isleofsouls.tob.TobWeapons
import org.rsmod.content.areas.misc.isleofsouls.vorkath.Vorkath
import org.rsmod.content.areas.misc.isleofsouls.wilderness.WildBosses
import org.rsmod.content.areas.misc.isleofsouls.zulrah.Zulrah
import org.rsmod.content.skills.magic.utility.scripts.AlchemyModifiers
import org.rsmod.content.skills.magic.utility.scripts.SpellTeams
import org.rsmod.content.skills.magic.utility.scripts.TeleportDestinations
import org.rsmod.plugin.module.PluginModule

class IsleOfSoulsModule : PluginModule() {
    override fun bind() {
        addSetBinding<XpMod>(LeagueXpMod::class.java)
        addSetBinding<RunDrainMod>(LeagueRunDrainMod::class.java)
        addSetBinding<CombatMasteryProvider>(LeagueMasteryTracker::class.java)
        addSetBinding<WeaponMap>(RevenantWeapons::class.java)
        addSetBinding<SpecialAttackMap>(RevenantSpecials::class.java)
        addSetBinding<WeaponMap>(GauntletWeapons::class.java)
        addSetBinding<WeaponMap>(ColosseumWeapons::class.java)
        addSetBinding<WeaponMap>(TobWeapons::class.java)
        addSetBinding<WeaponMap>(NaturesReprisalWeapons::class.java)
        addSetBinding<WeaponMap>(DrygoreBlowpipeWeapons::class.java)
        addSetBinding<WeaponMap>(ThunderKhopeshWeapons::class.java)
        addSetBinding<HuntTolerance>(RevenantTolerance::class.java)

        // One shared roster, progress store and set of live instances: every script must see the
        // same ones.
        bindInstance<LeagueTeams>()
        bindInstance<TeamInstances>()
        bindInstance<LeagueEvent>()
        bindInstance<Barrows>()
        bindInstance<BarrowsGear>()
        bindInstance<LeagueStandings>()
        bindInstance<LeagueAnnouncer>()
        bindInstance<LeagueScoreboard>()
        bindInstance<RaceTracker>()
        bindInstance<RaceTriggers>()
        bindInstance<RaceWikiFeed>()
        bindInstance<FightCaves>()
        bindInstance<Inferno>()
        bindInstance<Gauntlet>()
        bindInstance<Zulrah>()
        bindInstance<Scurrius>()
        bindInstance<KalphiteQueen>()
        bindInstance<EchoKalphiteQueen>()
        bindInstance<WildBosses>()
        bindInstance<Obor>()
        bindInstance<Bryophyta>()
        bindInstance<DagannothKings>()
        bindInstance<EchoDagannothKings>()
        bindInstance<Vorkath>()
        bindInstance<KingBlackDragon>()
        bindInstance<EchoKingBlackDragon>()
        bindInstance<GrotesqueGuardians>()
        bindInstance<EchoGrotesqueGuardians>()
        bindInstance<Cerberus>()
        bindInstance<EchoCerberus>()
        bindInstance<Thermy>()
        bindInstance<EchoThermy>()
        bindInstance<HesporiFights>()
        bindInstance<Colosseum>()
        bindInstance<AlchemicalHydra>()
        // Every player's follower lives here: one pet system for the whole isle.
        bindInstance<Pets>()
        // Team houses: the saved layouts and their live copies, and building in them.
        bindInstance<TeamHouses>()
        bindInstance<HouseBuilding>()
        bindInstance<HouseLoadingScreen>()
        bindInstance<HouseViewer>()

        // The teleport spells go to places on the isle, not to the cache's real-world towns.
        bindProvider<TeleportDestinations>(IsleTeleportProvider::class.java)

        // The Golden God relic changes alchemy and how shops hand over what is bought.
        bindInstance<LeagueGoldenGod>()
        bindBaseInstance<AlchemyModifiers>(LeagueGoldenGod::class.java)
        bindBaseInstance<ShopNoting>(LeagueGoldenGod::class.java)

        // Group spells and spells on other players reach the caster's league team only.
        bindBaseInstance<SpellTeams>(LeagueSpellTeams::class.java)

        // Moves a player saved inside an instance back out before their login map is built.
        addSetBinding<CharacterDataStage.Pipeline>(TeamInstanceLoginPipeline::class.java)
    }
}
