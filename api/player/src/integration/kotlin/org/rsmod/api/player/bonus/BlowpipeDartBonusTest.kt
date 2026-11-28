package org.rsmod.api.player.bonus

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.player.quiver
import org.rsmod.api.player.righthand
import org.rsmod.api.testing.GameTestState
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType

class BlowpipeDartBonusTest {
    @Test
    fun GameTestState.`loaded blowpipes add their darts' ranged strength to their own`() =
        runBasicGameTest {
            withPlayerInit {
                val bonuses = WornBonuses(cacheTypes.objs)
                fun strength(blowpipe: ObjType, dart: ObjType?, count: Int): Int {
                    righthand = InvObj(blowpipe, 1, BlowpipeDarts.vars(0, dart, count))
                    return bonuses.rangedStrengthBonus(this)
                }
                fun dartStrength(dart: ObjType): Int =
                    cacheTypes.objs[dart].param(params.ranged_strength)

                val blowpipes =
                    listOf(
                        objs.toxic_blowpipe_loaded,
                        objs.toxic_blowpipe_loaded_ornament,
                        objs.drygore_blowpipe_loaded,
                    )
                for (blowpipe in blowpipes) {
                    val own = cacheTypes.objs[blowpipe].param(params.ranged_strength)
                    assertTrue(own > 0, "${cacheTypes.objs[blowpipe].name} has its own strength")
                    assertEquals(own, strength(blowpipe, null, 0), "no darts, its own only")
                    for (dart in BlowpipeDarts.DARTS) {
                        assertTrue(dartStrength(dart) > 0)
                        assertEquals(
                            own + dartStrength(dart),
                            strength(blowpipe, dart, 100),
                            "${cacheTypes.objs[blowpipe].name} with ${cacheTypes.objs[dart].name}",
                        )
                    }
                    // A dart kind with a count of 0 adds nothing.
                    righthand = InvObj(blowpipe, 1, BlowpipeDarts.vars(0, objs.rune_dart, 1))
                    val emptied =
                        righthand!!.copy(
                            vars = BlowpipeDarts.vars(righthand!!.vars, objs.rune_dart, 0)
                        )
                    righthand = emptied
                    assertEquals(own, bonuses.rangedStrengthBonus(this))

                    // It fires from itself: darts in the quiver add nothing.
                    quiver = InvObj(objs.dragon_dart, 100)
                    assertEquals(own, strength(blowpipe, null, 0))
                    assertEquals(
                        own + dartStrength(objs.rune_dart),
                        strength(blowpipe, objs.rune_dart, 10),
                    )
                    quiver = null
                }
            }
        }

    @Test
    fun GameTestState.`the dart bits keep the toxic blowpipe's scales`() = runBasicGameTest {
        val scales = 1234 shl 18
        val vars = BlowpipeDarts.vars(scales, objs.adamant_dart, 500)
        val obj = InvObj(objs.toxic_blowpipe_loaded, 1, vars)
        assertEquals(500, BlowpipeDarts.darts(obj))
        assertEquals(objs.adamant_dart.id, BlowpipeDarts.dartType(obj)?.id)
        assertEquals(scales, vars and (0x3FFF shl 18))
    }
}
