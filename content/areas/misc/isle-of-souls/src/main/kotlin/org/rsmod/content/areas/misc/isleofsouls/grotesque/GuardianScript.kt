package org.rsmod.content.areas.misc.isleofsouls.grotesque

import jakarta.inject.Inject
import org.rsmod.api.combat.NpcMeleeBlocks
import org.rsmod.api.config.refs.queues
import org.rsmod.api.death.NpcDeath
import org.rsmod.api.npc.access.StandardNpcAccess
import org.rsmod.api.npc.events.NpcHitEvents
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onNpcQueue
import org.rsmod.api.script.onOpLoc1
import org.rsmod.api.script.onOpLoc2
import org.rsmod.api.script.onPlayerLogout
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.skills.slayer.scripts.SlayerFinishing
import org.rsmod.game.entity.Npc
import org.rsmod.game.hit.HitType
import org.rsmod.game.type.npc.NpcType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * The roof: the bell that starts a fight, the Roof Exit, the energy spheres, the timer that runs
 * both kinds of roof, the guardians' deaths and what can hurt them. The fight itself is
 * [GrotesqueGuardians]; the Echo's is [EchoGrotesqueGuardians], on a roof of its own.
 */
class GuardianScript
@Inject
constructor(
    private val guardians: GrotesqueGuardians,
    private val echo: EchoGrotesqueGuardians,
    private val instances: TeamInstances,
    private val npcDeath: NpcDeath,
    private val meleeBlocks: NpcMeleeBlocks,
) : PluginScript() {
    override fun ScriptContext.startup() {
        instances.register(GuardianInstance.type)
        instances.register(EchoGuardianInstance.type)

        onOpLoc1(guardian_locs.bell) { ring(quick = false) }
        onOpLoc1(guardian_locs.bell_quickstart) { ring(quick = false) }
        onOpLoc2(guardian_locs.bell_quickstart) { ring(quick = true) }
        onOpLoc1(guardian_locs.roof_exit) { leave() }
        onOpLoc2(guardian_locs.roof_exit) { leave() }
        for (sphere in SPHERES) {
            onOpLoc1(sphere) { absorb(it.loc.coords) }
        }

        // One timer runs both kinds of roof: each director only knows its own.
        onPlayerSoftTimer(guardian_timers.tick) {
            if (!guardians.tick(player) && !echo.tick(player)) {
                player.clearSoftTimer(guardian_timers.tick)
            }
        }
        onPlayerLogout {
            guardians.sweep(except = player)
            echo.sweep(except = player)
        }

        for (type in DUSKS) {
            onNpcQueue(type, queues.death) { duskDies() }
            // The fight moves them: a hit never makes them turn on, or walk to, a player.
            onNpcQueue(type, queues.com_retaliate_player) {}
        }
        for (type in DAWNS) {
            onNpcQueue(type, queues.death) { dawnDies() }
            onNpcQueue(type, queues.com_retaliate_player) {}
            // She flies: melee cannot reach her (a halberd still can).
            meleeBlocks.block(type, DAWN_REACH_MESSAGE, reachable = true)
        }

        // Out in the open, Dusk is hurt by melee only; behind his wing, by nothing.
        onEvent<NpcHitEvents.ModifyAny> {
            if (!isGuardian(npc)) {
                return@onEvent
            }
            val ranged = hit.type == HitType.Ranged || hit.type == HitType.Magic
            if (ranged && guardians.meleeOnly(npc)) {
                hit.damage = 0
                source?.mes(GrotesqueGuardians.IMMUNE_MESSAGE)
            }
        }
        onEvent<NpcHitEvents.Landing> {
            if (!isGuardian(npc)) {
                return@onEvent
            }
            damage =
                if (echo.runOf(npc) != null) echo.landing(npc, damage)
                else guardians.landing(npc, damage)
        }

        // The Echo's guardians need no rock hammer.
        SlayerFinishing.exempt = { npc -> isGuardian(npc) && echo.runOf(npc) != null }
    }

    private fun isGuardian(npc: Npc): Boolean {
        val id = npc.visType.id
        return DUSKS.any { it.id == id } || DAWNS.any { it.id == id }
    }

    private fun ProtectedAccess.ring(quick: Boolean) {
        val director = if (echo.runOf(player) != null) echo else guardians
        val refusal = director.ring(player, quick)
        if (refusal != null) {
            mes(refusal)
        }
    }

    private fun ProtectedAccess.leave() {
        guardians.showStatues(player, true)
        if (echo.runOf(player) != null) {
            echo.leave(player)
        } else {
            guardians.leave(player)
        }
    }

    private fun ProtectedAccess.absorb(tile: org.rsmod.map.CoordGrid) {
        if (!guardians.absorb(player, tile)) {
            echo.absorb(player, tile)
        }
    }

    /**
     * Dusk dies where he stands; on a normal roof his drops fall at his middle. On an Echo roof the
     * death is the fight's ([EchoGrotesqueGuardians.echoDied]): its forms, timing and removal.
     */
    private suspend fun StandardNpcAccess.duskDies() {
        if (echo.runOf(npc) != null) {
            echo.echoDied(npc)
            return
        }
        val dropAt = guardians.duskDied(npc)
        if (dropAt != null) {
            npcDeath.deathWithDrops(this, dropAt)
        } else {
            npcDeath.deathNoDrops(this)
        }
    }

    /** Dawn shatters; Dusk takes her essence. She drops nothing (wiki). */
    private suspend fun StandardNpcAccess.dawnDies() {
        if (echo.runOf(npc) != null) {
            echo.echoDied(npc)
            return
        }
        guardians.dawnDied(npc)
        npcDeath.deathNoDrops(this)
    }

    companion object {
        const val DAWN_REACH_MESSAGE = "Dawn is flying too high for you to reach with melee."

        val SPHERES =
            listOf(
                guardian_locs.sphere_small,
                guardian_locs.sphere_medium,
                guardian_locs.sphere_large,
            )

        val DUSKS: List<NpcType> =
            listOf(
                guardian_npcs.dusk_defensive,
                guardian_npcs.dusk_defensive_3,
                guardian_npcs.dusk_attacking,
                guardian_npcs.dusk_flying,
                guardian_npcs.dusk_enraged_spawn,
                guardian_npcs.dusk_enraged,
            )

        val DAWNS: List<NpcType> =
            listOf(guardian_npcs.dawn, guardian_npcs.dawn_3, guardian_npcs.dawn_leaving)
    }
}
