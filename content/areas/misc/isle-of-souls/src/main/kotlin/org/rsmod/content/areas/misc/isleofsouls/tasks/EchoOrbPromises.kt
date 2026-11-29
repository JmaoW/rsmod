package org.rsmod.content.areas.misc.isleofsouls.tasks

import jakarta.inject.Inject
import org.rsmod.api.config.refs.invs
import org.rsmod.api.drops.DropResult
import org.rsmod.api.drops.NpcDropEvents
import org.rsmod.api.script.onEvent
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_npcs
import org.rsmod.content.areas.misc.isleofsouls.cerberus.cerberus_objs
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.dk_npcs
import org.rsmod.content.areas.misc.isleofsouls.dagannothkings.echo_dk_objs
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_npcs
import org.rsmod.content.areas.misc.isleofsouls.grotesque.guardian_objs
import org.rsmod.content.areas.misc.isleofsouls.kalphite.echo_kalphite_objs
import org.rsmod.content.areas.misc.isleofsouls.kalphite.kalphite_npcs
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.echo_kbd_objs
import org.rsmod.content.areas.misc.isleofsouls.kingblackdragon.kbd_npcs
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.EchoThermyObjs
import org.rsmod.content.areas.misc.isleofsouls.smokedevil.thermy_npcs
import org.rsmod.content.interfaces.collectionlog.CollectionKillCounts
import org.rsmod.game.entity.Player
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The echo orbs the normal bosses drop (`isle.toml`, 1 in 10 each, the event's rate): [orb] is
 * promised on a player's [EchoOrbPromises.PROMISED_KILL]th kill of [npc], and on every kill after
 * it, while they have none in their pack or bank. The orb is never used up, so a player who has one
 * is promised nothing.
 */
class EchoOrbPromise(val npc: () -> NpcType, val orb: () -> ObjType)

object EchoOrbPromises {
    /** The kill (by the collection log's count of the boss) from which the orb is promised. */
    const val PROMISED_KILL = 10

    /**
     * The npcs whose tables have an orb. Each Dagannoth King has his own (and his own count); the
     * Kalphite Queen and the Grotesque Guardians by the form that dies with the drops.
     */
    val ALL =
        listOf(
            EchoOrbPromise({ cerberus_npcs.boss }, { cerberus_objs.echo_orb }),
            EchoOrbPromise({ thermy_npcs.boss }, { EchoThermyObjs.orb }),
            EchoOrbPromise({ kalphite_npcs.queen }, { echo_kalphite_objs.orb }),
            EchoOrbPromise({ kbd_npcs.boss }, { echo_kbd_objs.orb }),
            EchoOrbPromise({ dk_npcs.rex }, { echo_dk_objs.orb }),
            EchoOrbPromise({ dk_npcs.prime }, { echo_dk_objs.orb }),
            EchoOrbPromise({ dk_npcs.supreme }, { echo_dk_objs.orb }),
            EchoOrbPromise({ guardian_npcs.dusk_enraged }, { guardian_objs.orb }),
        )

    fun of(npcId: Int): EchoOrbPromise? = ALL.firstOrNull { it.npc().id == npcId }
}

/**
 * Gives a normal boss's echo orb on the promised kill ([EchoOrbPromises]). The kill count is the
 * collection log's, which goes up as the boss dies, before the drops are rolled, so the 10th kill's
 * roll counts it. The orb goes on top of the roll, and not twice if the roll gave one too.
 */
class EchoOrbPromiseScript
@Inject
constructor(private val kills: CollectionKillCounts, private val invTypes: InvTypeList) :
    PluginScript() {
    override fun ScriptContext.startup() {
        onEvent<NpcDropEvents.Modify> {
            val promise = EchoOrbPromises.of(npc.type.id) ?: return@onEvent
            if (kills.killsOf(hero, npc.visType.name) < EchoOrbPromises.PROMISED_KILL) {
                return@onEvent
            }
            val orb = promise.orb()
            if (!owns(hero, orb)) {
                guaranteed += DropResult(orb, 1)
            }
        }
    }

    private fun owns(player: Player, orb: ObjType): Boolean =
        orb in player.inv || orb in player.invMap.getOrPut(invTypes[invs.bank])
}
