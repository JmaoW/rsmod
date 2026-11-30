package org.rsmod.content.areas.misc.isleofsouls.inferno

import jakarta.inject.Inject
import org.rsmod.api.invtx.invDel
import org.rsmod.api.player.vars.VarPlayerIntMapSetter
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.cave_objs
import org.rsmod.content.areas.misc.isleofsouls.pets.Pets
import org.rsmod.game.entity.Player

/**
 * Who may enter the Inferno. The first fire cape a player gives up to TzHaar-Ket-Keh in Mor Ul
 * Rek's inner city unlocks it for good; after that they jump in whenever they like (as in the real
 * game). The saved record is [inferno_vars.unlocked]; the cache's own varbit, which makes the pit
 * show "Jump-in", and the cache's Zuk kill count, which gives Ket-Keh his "Exchange" option, are
 * set from the saved values by [syncClient].
 */
class InfernoUnlock
@Inject
constructor(
    private val completions: InfernoCompletions,
    private val rewards: InfernoRewards,
    private val pets: Pets,
) {
    fun isUnlocked(player: Player): Boolean = player.vars[inferno_vars.unlocked] != 0

    /** Whether [player] holds a fire cape, in their pack or on their back. */
    fun hasFireCape(player: Player): Boolean =
        cave_objs.fire_cape in player.inv || cave_objs.fire_cape in player.worn

    /**
     * Takes one fire cape from [player] (the pack first) and unlocks the Inferno. Returns `false`
     * if they had no cape to give.
     */
    fun sacrifice(player: Player): Boolean {
        val fromPack = cave_objs.fire_cape in player.inv
        val inv = if (fromPack) player.inv else player.worn
        if (!hasFireCape(player) || !player.invDel(inv, cave_objs.fire_cape, 1).success) {
            return false
        }
        VarPlayerIntMapSetter.set(player, inferno_vars.unlocked, 1)
        syncClient(player)
        completions.sacrificed(player)
        return true
    }

    /**
     * Sets the cache variables the client draws the pit and Ket-Keh from, out of what is saved.
     * Called at login (they are not saved) and whenever the saved values change.
     */
    fun syncClient(player: Player) {
        val pit = if (isUnlocked(player)) PIT_OPEN else 0
        VarPlayerIntMapSetter.set(player, inferno_varbits.sacrificed_firecape, pit)
        VarPlayerIntMapSetter.set(player, inferno_vars.total_zuk_kills, zukKills(player))
    }

    /** Counted by [InfernoRewards.win]. */
    fun zukKills(player: Player): Int = player.vars[inferno_vars.zuk_kills]

    /**
     * Takes an infernal cape from [player]'s pack for another chance at the pet. Returns `null` if
     * they had none to hand in, or already own the pet (wiki: it cannot be gambled for again until
     * it is lost), otherwise whether the pet came.
     */
    fun tradeInCape(player: Player): Boolean? {
        if (inferno_objs.infernal_cape !in player.inv) {
            return null
        }
        if (ownsPet(player)) {
            return null
        }
        if (!player.invDel(player.inv, inferno_objs.infernal_cape, 1).success) {
            return null
        }
        return rewards.petRoll(player)
    }

    fun ownsPet(player: Player): Boolean = pets.owns(player, pets.pet("jal_nib_rek"))

    companion object {
        /** The lowest [inferno_varbits.sacrificed_firecape] value the pit shows "Jump-in" for. */
        const val PIT_OPEN = 2
    }
}
