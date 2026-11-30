package org.rsmod.content.areas.misc.isleofsouls.gauntlet

import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences

/**
 * The Corrupted Hunllef (Echo)'s looks and numbers (wiki, Raging Echoes revision 14841218). It is
 * the normal Corrupted Hunllef shown with the Echo's own model, one npc at a time (the client's
 * per-npc "body customisation"), as it is sent to every form it takes.
 */
object EchoHunllefLook {
    const val NAME = "Corrupted Hunllef (Echo)"
    const val COMBAT_LEVEL = 1117
    const val HITPOINTS = 1100

    /**
     * The Echo's own model from Raging Echoes (55535), still in the cache though no npc uses it
     * (found with `tools/echo/echo_models.py`): the Hunllef (38595) in navy slate with magenta
     * crystals, rigged for its animations. The cache has a cyan copy too (55536), whose use is not
     * known.
     */
    val MODELS: List<Int> = listOf(55535)

    /**
     * Its death pose from Raging Echoes (55538), unused in the cache: the Corrupted death form's
     * model (38585), rigged the same, in the Echo's navy and magenta. 55539 is a cyan copy.
     */
    val DEATH_MODELS: List<Int> = listOf(55538)
}

typealias echo_hunllef_objs = EchoHunllefObjs

typealias echo_hunllef_varps = EchoHunllefVarps

object EchoHunllefObjs : ObjReferences() {
    /** The Tirannwn echo orb: in every Corrupted chest, for a player who has none. */
    val orb = find("bestial_echoing_orb")

    /** The Echo's unique, 1 in 15 and always on the 30th kill. */
    val blessing = find("crystal_blessing")

    /** Crystal dagger (perfected), only in the echo run: its special drops the triple prayer. */
    val dagger = find("echo_gauntlet_crystal_dagger_t3")

    /** Egniol potion (4): the echo run's kit has two. */
    val egniol_4 = find("gauntlet_potion_4")
}

object EchoHunllefNpcs : NpcReferences() {
    /**
     * The Echo's own tornadoes, which its summon makes and which chase a player (tsps's recordings;
     * already coloured in the cache). The ones that walk the route round the arena are the normal
     * `crystal_hunllef_crystals` ([GauntletNpcs.tornado]).
     */
    val tornado = find("crystal_hunllef_crystals_echo_crystals")
}

/**
 * Raging Echoes' own graphics for the Echo (`league_5_`, models from the league's 55512-55710
 * range): its two shots, the magic impact, the prayer inversion and the hit of its own tornadoes.
 * The prayer-disabling shot keeps the Corrupted one, as the later league's recordings show.
 */
object EchoHunllefSpotanims : SpotanimReferences() {
    val ranged = find("league_5_crystal_hunleff_range_travel")
    val magic = find("league_5_crystal_hunleff_magic_travel")
    val magic_impact = find("league_5_crystal_hunleff_magic_impact")
    val inversion = find("league_5_hunleff_antiprayer_travel")
    val inversion_impact = find("league_5_hunleff_antiprayer_impact")
    val tornado_hit = find("league_5_crystal_hunleff_crystals_hit")

    /** The crystal dagger's special breaking its prayer: lightning on it. */
    val severance = find("fx_khopesh_lightning_special")
}

object EchoHunllefSeqs : SeqReferences() {
    /** As it appears, and as it prays against all three again at a mark. */
    val spawn = find("hunllef_spawn")

    /** Its change of style, to the style it changes to. */
    val to_magic = find("hunllef_attack_transition_magic_lowprio")
    val to_ranged = find("hunllef_attack_transition_ranged_lowprio")
}

object EchoHunllefVarps : VarpReferences() {
    /** The player's Corrupted Hunllef (Echo) kills. */
    val kills = find("isle_echo_hunllef_kills")

    /** Whether they have had the crystal blessing from it (1). */
    val blessing = find("isle_echo_hunllef_blessing")
}

/** Saved with the player. Needs `packCache`. */
internal object EchoHunllefVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_hunllef_kills") { permanent = true }
        build("isle_echo_hunllef_blessing") { permanent = true }
    }
}
