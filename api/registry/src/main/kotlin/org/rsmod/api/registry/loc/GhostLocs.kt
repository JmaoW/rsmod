package org.rsmod.api.registry.loc

import jakarta.inject.Singleton
import org.rsmod.game.loc.LocInfo

/**
 * Spawned locs that were added without collision (`collision = false` on [LocRegistry.add]). Their
 * tiles stay walkable while they stand, and taking them away (deleting them, or another loc
 * replacing them in their slot) leaves the tile's collision alone, so it can never clear flags that
 * belong to something else.
 */
@Singleton
public class GhostLocs {
    private val locs = HashSet<LocInfo>()

    public fun mark(loc: LocInfo) {
        locs += loc
    }

    public fun unmark(loc: LocInfo) {
        locs -= loc
    }

    public operator fun contains(loc: LocInfo): Boolean = loc in locs
}
