package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.config.constants
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
import org.rsmod.content.areas.misc.isleofsouls.event.LeagueAnnouncer
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_objs
import org.rsmod.content.areas.misc.isleofsouls.cerberus.echo_cerberus_varps
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.EchoDkLook
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.echo_dk_npcs
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.echo_dk_objs
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.echo_dk_varps
import org.rsmod.content.areas.misc.isleofsouls.grotesque.EchoGuardianLook
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_npcs
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_objs
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_varps
import org.rsmod.content.areas.misc.isleofsouls.hespori.EchoHesporiLook
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_npcs
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_objs
import org.rsmod.content.areas.misc.isleofsouls.hespori.hespori_varps
import org.rsmod.content.areas.misc.isleofsouls.kalphite.EchoKalphiteLook
import org.rsmod.content.areas.misc.isleofsouls.kalphite.echo_kalphite_npcs
import org.rsmod.content.areas.misc.isleofsouls.kalphite.echo_kalphite_objs
import org.rsmod.content.areas.misc.isleofsouls.kalphite.echo_kalphite_varps
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.EchoKbdLook
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.echo_kbd_npcs
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.echo_kbd_objs
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.echo_kbd_varps
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.EchoThermyLook
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.EchoThermyObjs
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.echo_thermy_varps
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.thermy_npcs
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.varp.VarpType
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * An echo boss whose uniques are guaranteed to everyone who takes part in its kill, every kill, as
 * long as they have not had one from it yet: besides its table's roll, a player always gets
 * [unique] if they have not had one ([had] is 1 once they have had one). [kills] counts the hero's
 * kills. A boss with two uniques (the King Black Dragon (Echo)) gives the others in [more], each
 * with its own "had it" varp.
 */
class EchoPromise(
    val name: String,
    val npc: () -> NpcType,
    val kills: () -> VarpType,
    val had: () -> VarpType,
    val unique: () -> ObjType,
    val more: List<Pair<() -> ObjType, () -> VarpType>> = emptyList(),
) {
    /** Every unique it promises, with the varp that says the player has had it. */
    val uniques: List<Pair<() -> ObjType, () -> VarpType>>
        get() = listOf(unique to had) + more
}

/** Every echo boss whose drop table is rolled on its death. (Sol Heredit's is his chest.) */
object EchoPromises {
    val CERBERUS =
        EchoPromise(
            name = "Cerberus (Echo)",
            npc = { cerberus_npcs.echo_boss },
            kills = { echo_cerberus_varps.kills },
            had = { echo_cerberus_varps.dogsword },
            unique = { cerberus_objs.dogsword },
        )

    val THERMY =
        EchoPromise(
            name = EchoThermyLook.NAME,
            npc = { thermy_npcs.echo_boss },
            kills = { echo_thermy_varps.kills },
            had = { echo_thermy_varps.element },
            unique = { EchoThermyObjs.devils_element },
        )

    val HESPORI =
        EchoPromise(
            name = EchoHesporiLook.NAME,
            npc = { hespori_npcs.echo_boss },
            kills = { hespori_varps.echo_kills },
            had = { hespori_varps.echo_reprisal },
            unique = { hespori_objs.reprisal_uncharged },
        )

    val KALPHITE_QUEEN =
        EchoPromise(
            name = EchoKalphiteLook.NAME,
            npc = { echo_kalphite_npcs.crawling },
            kills = { echo_kalphite_varps.kills },
            had = { echo_kalphite_varps.blowpipe },
            unique = { echo_kalphite_objs.blowpipe },
        )

    val KING_BLACK_DRAGON =
        EchoPromise(
            name = EchoKbdLook.NAME,
            npc = { echo_kbd_npcs.boss },
            kills = { echo_kbd_varps.kills },
            had = { echo_kbd_varps.khopesh },
            unique = { echo_kbd_objs.khopesh },
            more = listOf({ echo_kbd_objs.ward } to { echo_kbd_varps.ward }),
        )

    /**
     * The Dagannoth Kings (Echo): three npcs and one kill. [EchoPromise.npc] is the unused npc that
     * holds their uniques' table, which `EchoDkRewards` rolls once a kill for the player who did
     * the most damage to the three; it never dies, so the kill is counted by that code too
     * ([EchoPromises.countKill]).
     */
    val DAGANNOTH_KINGS =
        EchoPromise(
            name = EchoDkLook.NAME,
            npc = { echo_dk_npcs.uniques },
            kills = { echo_dk_varps.kills },
            had = { echo_dk_varps.amulet },
            unique = { echo_dk_objs.amulet },
            more = listOf({ echo_dk_objs.ring } to { echo_dk_varps.ring }),
        )

    /**
     * The Grotesque Guardians (Echo): their npcs share the Guardians' types, so [EchoPromise.npc]
     * is the unused statue npc that holds the Echo's table, which `EchoGuardianRewards` rolls for
     * the player who did the most damage to Dusk (Echo); it counts the kill too ([countKill]).
     */
    val GROTESQUE_GUARDIANS =
        EchoPromise(
            name = EchoGuardianLook.NAME,
            npc = { guardian_npcs.dawn_spawn },
            kills = { guardian_varps.echo_kills },
            had = { guardian_varps.echo_gloves },
            unique = { guardian_objs.damned_gloves },
        )

    val ALL =
        listOf(
            CERBERUS,
            THERMY,
            HESPORI,
            KALPHITE_QUEEN,
            KING_BLACK_DRAGON,
            DAGANNOTH_KINGS,
            GROTESQUE_GUARDIANS,
        )

    fun of(npcId: Int): EchoPromise? = ALL.firstOrNull { it.npc().id == npcId }

    /** Whether [obj] is one of the uniques [npcId]'s echo boss promises. */
    fun isUnique(npcId: Int, obj: ObjType): Boolean {
        val promise = of(npcId) ?: return false
        return promise.uniques.any { (unique, _) -> unique().id == obj.id }
    }

    /** Counts a kill of [promise]'s boss for [player] and tells them their kill count. */
    fun countKill(player: Player, promise: EchoPromise) {
        val kills = player.vars[promise.kills()] + 1
        VarPlayerIntMapSetter.set(player, promise.kills(), kills)
        player.mes("Your ${promise.name} kill count is: <col=ff0000>$kills</col>.")
    }
}

/**
 * Gives an echo's uniques to a player who took part in its kill and is not rolling for it (every
 * participant but the hero, whose roll is guaranteed by [EchoPromiseScript]). Each unique they have
 * not had from the echo yet goes straight into their pack (or on the ground at their feet), and its
 * "had it" varp is set, so it is never given twice.
 */
class EchoParticipantRewards
@Inject
constructor(
    private val objRepo: ObjRepository,
    private val npcDeath: NpcDeath,
    private val announcer: LeagueAnnouncer,
) {
    fun giveMissing(player: Player, promise: EchoPromise, died: Npc, dropAt: CoordGrid) {
        val drops = ArrayList<DropResult>()
        for ((unique, had) in promise.uniques) {
            if (player.vars[had()] == 0) {
                drops += DropResult(unique(), 1)
                VarPlayerIntMapSetter.set(player, had(), 1)
            }
        }
        val duration = player.lootDropDuration ?: constants.lootdrop_duration
        for (drop in drops) {
            objRepo.add(drop.obj, dropAt, duration, player, count = drop.count)
            announcer.drop(player, drop.obj, drop.count, echoUnique = true)
        }
        npcDeath.sendLootTracker(player, died, drops)
    }
}

/**
 * The echo bosses' kill counts and their uniques. The kill count is the hero's, the player who gets
 * the roll. A unique is guaranteed on every kill to each player who has not had one from the echo
 * yet: the hero through the roll ([NpcDropEvents.Modify]), and everyone else who took part in the
 * kill through [EchoParticipantRewards] when the echo dies. A unique that comes out of a roll is
 * remembered (its "had it" varp), so it is never promised again.
 */
class EchoPromiseScript
@Inject
constructor(private val players: PlayerList, private val participants: EchoParticipantRewards) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDeathEvents.Killed> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            val hero = hero ?: return@onEvent
            EchoPromises.countKill(hero, promise)
            val others =
                npc.heroPoints.toMutableList().mapNotNull { entry ->
                    players.firstOrNull { it.uuid == entry.uuid }
                }
            for (player in others) {
                if (player !== hero) {
                    participants.giveMissing(player, promise, npc, npc.coords)
                }
            }
        }
        onEvent<NpcDropEvents.Modify> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            for ((unique, had) in promise.uniques) {
                if (hero.vars[had()] == 0) {
                    guaranteed += DropResult(unique(), 1)
                }
            }
        }
        onEvent<NpcDropEvents.Rolled> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            for ((unique, had) in promise.uniques) {
                if (drops.any { it.obj.id == unique().id }) {
                    VarPlayerIntMapSetter.set(hero, had(), 1)
                }
            }
        }
    }
}
