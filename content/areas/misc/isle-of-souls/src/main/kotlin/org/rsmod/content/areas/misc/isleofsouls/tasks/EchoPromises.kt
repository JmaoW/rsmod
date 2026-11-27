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
 * one from it yet. [kills] counts their kills, [had] is 1 once they have had one.
 */
class EchoPromise(
    val name: String,
    val npc: () -> NpcType,
    val kills: () -> VarpType,
    val had: () -> VarpType,
    val unique: () -> ObjType,
    val promisedKill: Int,
)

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

    val ALL = listOf(CERBERUS, THERMY)

    fun of(npcId: Int): EchoPromise? = ALL.firstOrNull { it.npc().id == npcId }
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
            EchoPromises.of(npc.type.id)?.let { countKill(hero, it) }
        }
        onEvent<NpcDropEvents.Modify> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            if (isPromised(hero, promise)) {
                guaranteed += DropResult(promise.unique(), 1)
            }
        }
        onEvent<NpcDropEvents.Rolled> {
            val promise = EchoPromises.of(npc.type.id) ?: return@onEvent
            if (drops.any { it.obj.id == promise.unique().id }) {
                VarPlayerIntMapSetter.set(hero, promise.had(), 1)
            }
        }
    }

    private fun countKill(player: Player, promise: EchoPromise) {
        val kills = player.vars[promise.kills()] + 1
        VarPlayerIntMapSetter.set(player, promise.kills(), kills)
        player.mes("Your ${promise.name} kill count is: <col=ff0000>$kills</col>.")
    }

    private fun isPromised(player: Player, promise: EchoPromise): Boolean =
        player.vars[promise.kills()] == promise.promisedKill && player.vars[promise.had()] == 0
}
