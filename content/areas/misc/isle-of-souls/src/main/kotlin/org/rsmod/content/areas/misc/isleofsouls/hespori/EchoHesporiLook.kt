package org.rsmod.content.areas.misc.isleofsouls.hespori

/**
 * The Hespori (Echo)'s name, level, hitpoints and models, set on its types by `HesporiNpcEdits`
 * (wiki, "Hespori (Echo)", revision 14844610: combat 426, 900 hitpoints).
 */
object EchoHesporiLook {
    const val NAME = "Hespori (Echo)"
    const val COMBAT_LEVEL = 426
    const val HITPOINTS = 900

    /**
     * The Echo's own models from Raging Echoes, still in the cache though its npc types are not:
     * the Hespori (36173) and its flower (36463) in lavender slate, cyan and magenta, rigged for
     * their animations (found with `tools/echo/echo_models.py`). The cache has a second flower,
     * 55676, whose use is not known.
     */
    const val MODEL = 55530
    const val FLOWER_MODEL = 55675
}
