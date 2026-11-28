package org.rsmod.content.areas.misc.isleofsouls.supplies

import jakarta.inject.Inject
import org.rsmod.content.areas.misc.isleofsouls.colosseum.ColosseumInstance
import org.rsmod.content.areas.misc.isleofsouls.cox.CoxRaids
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveInstance
import org.rsmod.content.areas.misc.isleofsouls.gauntlet.Gauntlet
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoInstance
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstances
import org.rsmod.content.areas.misc.isleofsouls.toa.ToaRaids
import org.rsmod.content.areas.misc.isleofsouls.tob.TobRaids
import org.rsmod.game.entity.Player

/**
 * Where the global supplies never drop: the raids (Tombs of Amascut, Theatre of Blood, Chambers of
 * Xeric), the Gauntlet, the Fight Caves, the Inferno and the Fortis Colosseum. Their monsters have
 * no ordinary drops (some have wiki tables all the same, such as the Tombs' bosses), so a player
 * standing in one of them gets nothing.
 */
class SupplyExclusions
@Inject
constructor(
    private val instances: TeamInstances,
    private val toa: ToaRaids,
    private val tob: TobRaids,
    private val cox: CoxRaids,
    private val gauntlet: Gauntlet,
) {
    fun isExcluded(player: Player): Boolean =
        toa.raidOf(player) != null ||
            tob.raidOf(player) != null ||
            cox.raidOf(player) != null ||
            gauntlet.runOf(player) != null ||
            instances.instanceOf(player)?.type?.name in EXCLUDED_INSTANCES

    companion object {
        val EXCLUDED_INSTANCES =
            setOf(FightCaveInstance.NAME, InfernoInstance.NAME, ColosseumInstance.NAME)
    }
}
