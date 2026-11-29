package org.rsmod.content.areas.misc.isleofsouls.tasks

import org.rsmod.api.death.NpcDeathEvents
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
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
import org.rsmod.game.entity.Player
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.varp.VarpType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * An echo boss with its own npc type whose unique is promised on a kill (wiki): besides its table's
 * roll, a player always gets [unique] on their [promisedKill]th kill of [npc] if they have not had
 * one from it yet. [kills] counts their kills, [had] is 1 once they have had one. A boss with two
 * uniques (the King Black Dragon (Echo)) promises the others in [more], each with its own "had it"
 * varp, on the same kill.
 */
class EchoPromise(
    val name: String,
    val npc: () -> NpcType,
    val kills: () -> VarpType,
    val had: () -> VarpType,
    val unique: () -> ObjType,
    val promisedKill: Int,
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
            promisedKill = 50,
        )

    val THERMY =
        EchoPromise(
            name = EchoThermyLook.NAME,
            npc = { thermy_npcs.echo_boss },
            kills = { echo_thermy_varps.kills },
            had = { echo_thermy_varps.element },
            unique = { EchoThermyObjs.devils_element },
            promisedKill = 50,
        )

    val HESPORI =
        EchoPromise(
            name = EchoHesporiLook.NAME,
            npc = { hespori_npcs.echo_boss },
            kills = { hespori_varps.echo_kills },
            had = { hespori_varps.echo_reprisal },
            unique = { hespori_objs.reprisal_uncharged },
            promisedKill = 30,
        )

    val KALPHITE_QUEEN =
        EchoPromise(
            name = EchoKalphiteLook.NAME,
            npc = { echo_kalphite_npcs.crawling },
            kills = { echo_kalphite_varps.kills },
            had = { echo_kalphite_varps.blowpipe },
            unique = { echo_kalphite_objs.blowpipe },
            promisedKill = 40,
        )

    val KING_BLACK_DRAGON =
        EchoPromise(
            name = EchoKbdLook.NAME,
            npc = { echo_kbd_npcs.boss },
            kills = { echo_kbd_varps.kills },
            had = { echo_kbd_varps.khopesh },
            unique = { echo_kbd_objs.khopesh },
            promisedKill = 50,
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
            promisedKill = 50,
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
            promisedKill = 50,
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

    /** Counts a kill of [promise]'s boss for [player] and tells them their kill count. */
    fun countKill(player: Player, promise: EchoPromise) {
        val kills = player.vars[promise.kills()] + 1
        VarPlayerIntMapSetter.set(player, promise.kills(), kills)
        player.mes("Your ${promise.name} kill count is: <col=ff0000>$kills</col>.")
    }
}

/**
 * The echo bosses' kill counts and their promised uniques. The kill count is the hero's, the player
 * who gets the drops, as only they can get the unique. It goes up as the boss dies, before the
 * drops are rolled, so the promised kill's roll knows it; a unique from the boss (rolled or
 * promised) is remembered, and later kills promise nothing.
 */
class EchoPromiseScript : PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDeathEvents.Killed> {
            val hero = hero ?: return@onEvent
            EchoPromises.of(npc.type.id)?.let { EchoPromises.countKill(hero, it) }
        }
        onEvent<NpcDropEvents.Modify> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            if (hero.vars[promise.kills()] != promise.promisedKill) {
                return@onEvent
            }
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
