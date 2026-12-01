package org.rsmod.api.specials

import jakarta.inject.Inject
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.specials.combat.MagicSpecialAttack
import org.rsmod.api.specials.combat.MeleeSpecialAttack
import org.rsmod.api.specials.combat.RangedSpecialAttack
import org.rsmod.api.specials.instant.InstantSpecialAttack
import org.rsmod.api.specials.shield.ShieldSpecialAttack
import org.rsmod.api.specials.weapon.SpecialAttackWeapons
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.synth.SynthType

/** One sound of a special attack: [delay] is in client cycles (20ms each). */
public class SpecialSound(public val synth: SynthType, public val delay: Int = 0)

public class SpecialAttackRegistry @Inject constructor(private val weapons: SpecialAttackWeapons) {
    private val specials = hashMapOf<Int, SpecialAttack>()

    private val sounds = hashMapOf<Int, List<SpecialSound>>()

    public operator fun get(obj: InvObj): SpecialAttack? = specials[obj.id]

    /** Sets the sounds [playSounds] sends to the player when they make [obj]'s special attack. */
    public fun addSounds(obj: ObjType, list: List<SpecialSound>) {
        sounds[obj.id] = list
    }

    /** Plays the sounds set for [obj]'s special attack to the player who made it. */
    public fun playSounds(access: ProtectedAccess, obj: InvObj) {
        val list = sounds[obj.id] ?: return
        for (sound in list) {
            access.soundSynth(sound.synth, delay = sound.delay)
        }
    }

    public fun add(obj: ObjType, spec: InstantSpecialAttack): Result.Add {
        if (obj.id in specials) {
            return Result.Add.AlreadyAdded
        }
        val energy = weapons.getSpecialEnergy(obj) ?: return Result.Add.SpecialEnergyNotMapped
        val special = SpecialAttack.Instant(energy, spec)
        specials[obj.id] = special
        return Result.Add.Success
    }

    public fun add(obj: ObjType, spec: MeleeSpecialAttack): Result.Add {
        if (obj.id in specials) {
            return Result.Add.AlreadyAdded
        }
        val energy = weapons.getSpecialEnergy(obj) ?: return Result.Add.SpecialEnergyNotMapped
        val special = SpecialAttack.Melee(energy, spec)
        specials[obj.id] = special
        return Result.Add.Success
    }

    public fun add(obj: ObjType, spec: RangedSpecialAttack): Result.Add {
        if (obj.id in specials) {
            return Result.Add.AlreadyAdded
        }
        val energy = weapons.getSpecialEnergy(obj) ?: return Result.Add.SpecialEnergyNotMapped
        val special = SpecialAttack.Ranged(energy, spec)
        specials[obj.id] = special
        return Result.Add.Success
    }

    public fun add(obj: ObjType, spec: MagicSpecialAttack): Result.Add {
        if (obj.id in specials) {
            return Result.Add.AlreadyAdded
        }
        val energy = weapons.getSpecialEnergy(obj) ?: return Result.Add.SpecialEnergyNotMapped
        val special = SpecialAttack.Magic(energy, spec)
        specials[obj.id] = special
        return Result.Add.Success
    }

    public fun add(obj: ObjType, spec: ShieldSpecialAttack): Result.Add {
        if (obj.id in specials) {
            return Result.Add.AlreadyAdded
        }
        weapons.getSpecialEnergy(obj) ?: return Result.Add.SpecialEnergyNotMapped
        specials[obj.id] = SpecialAttack.Shield(spec)
        return Result.Add.Success
    }

    public class Result {
        public sealed class Add {
            public data object Success : Add()

            public sealed class Failure : Add()

            public data object AlreadyAdded : Failure()

            public data object SpecialEnergyNotMapped : Failure()
        }
    }
}
