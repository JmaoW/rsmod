package org.rsmod.content.skills.prayer.configs

import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.game.type.obj.ObjType

internal object PrayerAshObjs : ObjReferences() {
    val fiendish = find("fiendish_ashes")
    val vile = find("vile_ashes")
    val malicious = find("malicious_ashes")
    val abyssal = find("abyssal_ashes")
    val infernal = find("infernal_ashes")
}

/** A demonic ash that can be scattered, and the Prayer experience it gives when scattered. */
class PrayerAsh(val obj: ObjType, val xp: Double)

object PrayerAshes {
    /**
     * Every ash that can be scattered, with the scatter experience from the wiki. The generic
     * `Ashes` item has no scatter option, so it is not listed.
     */
    val all: List<PrayerAsh> =
        listOf(
            PrayerAsh(PrayerAshObjs.fiendish, 10.0),
            PrayerAsh(PrayerAshObjs.vile, 25.0),
            PrayerAsh(PrayerAshObjs.malicious, 65.0),
            PrayerAsh(PrayerAshObjs.abyssal, 85.0),
            PrayerAsh(PrayerAshObjs.infernal, 110.0),
        )
}
