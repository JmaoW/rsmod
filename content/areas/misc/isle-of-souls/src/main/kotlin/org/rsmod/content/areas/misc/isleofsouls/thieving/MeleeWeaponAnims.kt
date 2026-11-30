package org.rsmod.content.areas.misc.isleofsouls.thieving

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.seq.SeqType

/**
 * The armed pickpocket targets swing their weapon instead of punching: none of them has an attack
 * anim in the cache, so the standard melee fight fell back to the unarmed one. Weapons were read
 * from each type's models:
 * - `fai_falador_guard1` and its two variants: sword (model 519) and square shield;
 * - `fai_falador_guard3`: battleaxe (model 550);
 * - Knights of Ardougne, paladins and heroes: longsword (model 518), most with a square shield. The
 *   female forms' weapon models match no item, but they carry the same outfit, so they get the
 *   longsword swing too.
 *
 * The female Falador guards are left as they are (no weapon could be told). The anims are the
 * player sword slash and axe hack, a guess to check in a client. Needs `packCache`.
 */
object MeleeWeaponAnims {
    private val n = MeleeWeaponNpcs
    private val s = MeleeWeaponSeqs

    val swings: List<Pair<NpcType, SeqType>> =
        listOf(
            n.sword_guard to s.sword,
            n.sword_guard_variant01 to s.sword,
            n.sword_guard_variant02 to s.sword,
            n.battleaxe_guard to s.battleaxe,
            n.knight_of_ardougne to s.sword,
            n.knight_of_ardougne_f to s.sword,
            n.paladin to s.sword,
            n.paladin2 to s.sword,
            n.paladin_variant01 to s.sword,
            n.paladin_variant02 to s.sword,
            n.paladin_f to s.sword,
            n.paladin_f_variant01 to s.sword,
            n.hero to s.sword,
            n.hero_variant01 to s.sword,
            n.hero_f to s.sword,
        )
}

object MeleeWeaponNpcs : NpcReferences() {
    val sword_guard = find("fai_falador_guard1")
    val sword_guard_variant01 = find("fai_falador_guard1_variant01")
    val sword_guard_variant02 = find("fai_falador_guard1_variant02")
    val battleaxe_guard = find("fai_falador_guard3")

    val knight_of_ardougne = find("knight_of_ardougne")
    val knight_of_ardougne_f = find("knight_of_ardougne_f")

    val paladin = find("paladin")
    val paladin2 = find("paladin2")
    val paladin_variant01 = find("paladin_variant01")
    val paladin_variant02 = find("paladin_variant02")
    val paladin_f = find("paladin_f")
    val paladin_f_variant01 = find("paladin_f_variant01")

    val hero = find("hero")
    val hero_variant01 = find("hero_variant01")
    val hero_f = find("hero_f")
}

object MeleeWeaponSeqs : SeqReferences() {
    val sword = find("human_sword_slash")
    val battleaxe = find("human_axe_hack")
}

internal object MeleeWeaponNpcEdits : NpcEditor() {
    init {
        for ((type, anim) in MeleeWeaponAnims.swings) {
            edit(type) { param[params.attack_anim] = anim }
        }
    }
}
