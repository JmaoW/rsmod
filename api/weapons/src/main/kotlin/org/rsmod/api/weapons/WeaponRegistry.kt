package org.rsmod.api.weapons

import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType

/**
 * The weapons with attacks of their own, by obj. An obj may have one weapon of each kind (melee,
 * ranged and magic), for weapons that fight in more than one style (Nature's reprisal).
 */
public class WeaponRegistry {
    private val melee = hashMapOf<Int, MeleeWeapon>()
    private val ranged = hashMapOf<Int, RangedWeapon>()
    private val magic = hashMapOf<Int, MagicWeapon>()

    public fun getMelee(obj: InvObj?): MeleeWeapon? = obj?.let { melee[it.id] }

    public fun getRanged(obj: InvObj): RangedWeapon? = ranged[obj.id]

    public fun getMagic(obj: InvObj): MagicWeapon? = magic[obj.id]

    public fun add(obj: ObjType, weapon: Weapon<*>): Result.Add {
        val map: MutableMap<Int, Weapon<*>> =
            @Suppress("UNCHECKED_CAST")
            when (weapon) {
                is MeleeWeapon -> melee as MutableMap<Int, Weapon<*>>
                is RangedWeapon -> ranged as MutableMap<Int, Weapon<*>>
                is MagicWeapon -> magic as MutableMap<Int, Weapon<*>>
                else -> error("Unknown kind of weapon: $weapon")
            }
        if (obj.id in map) {
            return Result.Add.AlreadyAdded
        }
        map[obj.id] = weapon
        return Result.Add.Success
    }

    public fun remove(obj: ObjType) {
        melee.remove(obj.id)
        ranged.remove(obj.id)
        magic.remove(obj.id)
    }

    public class Result {
        public sealed class Add {
            public data object Success : Add()

            public sealed class Failure : Add()

            public data object AlreadyAdded : Failure()
        }
    }
}
