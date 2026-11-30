package org.rsmod.content.areas.misc.isleofsouls.kalphite

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.api.type.script.dsl.NpcPluginBuilder
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.type.util.CompactableIntArray

typealias echo_kalphite_npcs = EchoKalphiteNpcs

typealias echo_kalphite_spotanims = EchoKalphiteSpotanims

typealias echo_kalphite_seqs = EchoKalphiteSeqs

typealias echo_kalphite_locs = EchoKalphiteLocs

typealias echo_kalphite_objs = EchoKalphiteObjs

typealias echo_kalphite_varps = EchoKalphiteVarps

/**
 * The Echo's chamber as a kind of team instance: the same copy of the chamber as the Kalphite
 * Queen's, but a chamber of its own, so a team can have both at once. Registered by
 * `KalphiteScript`.
 */
object EchoKalphiteInstance {
    const val NAME = "kalphite_queen_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = KalphiteArena.template,
            entry = KalphiteArena.start,
            exit = KalphiteArena.exit,
        )
}

object EchoKalphiteNpcs : NpcReferences() {
    /**
     * The cache's unused Clan Cup copies of the Kalphite Queen's two forms (the same models and
     * params), turned into the Echo by [EchoKalphiteNpcEdits]. The crawling form is the type her
     * drops, kill count and tasks know her by; the airborne form is shown by transmog.
     */
    val crawling = find("clancup_kalphite_queen")
    val airborne = find("clancup_kalphite_flyingqueen")
}

/**
 * The Echo's animations, as the Raging Echoes recordings show them (rsprox 227/95 and 227/96, read
 * in tsps `docs/echo-kalphite-queen.md`). Her melee jaws, spine and piercing spine are the normal
 * queen's ([kalphite_seqs]).
 */
object EchoKalphiteSeqs : SeqReferences() {
    /** Her second melee animation, half as common as the jaws. */
    val claws = find("kalphite_attack_claws")

    /** Her magic cast, crawling and airborne. */
    val crawling_magic = find("kalphite_lightning")
    val airborne_magic = find("kalphite_queen_lightning")

    /** Each cast of her special, crawling and airborne. */
    val crawling_special = find("kalphite_lightning_dupe")
    val airborne_special = find("kalphite_queen_ranged_attack_dupe")

    /** The crawling form falling, before the molt. */
    val crawling_death = find("kalphite_update_queen_death")
}

/**
 * The Echo's effects, as the cache keeps them from Raging Echoes: a cyan cast glow, a lightning
 * projectile, spines, and the lightning of her special (named after the Hallowed Sepulchre statues'
 * strike).
 */
object EchoKalphiteSpotanims : SpotanimReferences() {
    /** The glow on her crawling form as she casts her magic or a strike of her special. */
    val crawling_glow = find("echo_kalphite_glow")

    /** The glow on her airborne form as she casts her magic (the normal queen's). */
    val airborne_magic_glow = find("kalphite_queen_glow")

    /** The glow on her airborne form as she casts a line of her special. */
    val airborne_special_glow = find("echo_kalphite_queen_glow")

    /** The shadow on each tile of an airborne line, two ticks before it is struck. */
    val line_shadow = find("gargboss_debris_shadow_60_small")

    val magic_travel = find("echo_kalphite_glow_travel")
    val magic_impact = find("echo_kalphite_glow_impact")

    /** Her ranged spine (airborne form). */
    val spine = find("echo_kalphite_queen_spine")

    /** The piercing spine she punishes distance with. */
    val punish = find("kalphite_queen_echo_ranged")

    /** One tile of her special's lightning. */
    val lightning = find("echo_akkha_lightning")

    /** The shell cracking as the second form comes out. */
    val emerge = find("kalphite_update_flying_queen_emerge_echo_spotanim")
}

object EchoKalphiteLocs : LocReferences() {
    /** The crawling form's shed legs, left on her tile for a few ticks of the molt. */
    val legs = find("kalphite_update_queen_emerging_legs_echo")
}

object EchoKalphiteObjs : ObjReferences() {
    /** The Desert echo orb, a drop of the Kalphite Queen's: it leads to the Echo. */
    val orb = find("queenly_echoing_orb")

    /** The Drygore blowpipe (empty), the Echo's unique drop. */
    val blowpipe = find("drygore_blowpipe")
}

/** What a player has done against the Echo. Saved. */
object EchoKalphiteVarps : VarpReferences() {
    /** Their kills of it: the 40th gives the blowpipe to a player who has not had one. */
    val kills = find("isle_echo_kq_kills")

    /** Whether they have had the Drygore blowpipe from it (1). */
    val blowpipe = find("isle_echo_kq_blowpipe")
}

internal object EchoKalphiteVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_kq_kills") { permanent = true }
        build("isle_echo_kq_blowpipe") { permanent = true }
    }
}

/** The Echo's name, levels, stats and models, set on its types by [EchoKalphiteNpcEdits]. */
object EchoKalphiteLook {
    const val NAME = "Kalphite Queen (Echo)"
    const val CRAWLING_LEVEL = 499
    const val AIRBORNE_LEVEL = 748

    /** Each form has its own 561 (wiki). */
    const val HITPOINTS = 561

    /**
     * The Echo's own models from Raging Echoes, still in the cache though its npc types are not:
     * the crawling form (55542) and the airborne form (55544), each one model in navy, cyan and
     * magenta, rigged for the Kalphite Queen's animations (found with `tools/echo/echo_models.py`).
     */
    const val CRAWLING_MODEL = 55542
    const val AIRBORNE_MODEL = 55544
}

/**
 * Turns the cache's unused Clan Cup Kalphite Queens into the Echo, as it was in Raging Echoes
 * (wiki, "Kalphite Queen (Echo)", as the league ended): renamed, given the Echo's models, combat
 * level 499 crawling and 748 airborne, 561 hitpoints a form, 375 Attack and Strength, 300 Defence,
 * 165 Magic, 1 Ranged. Her stab, slash, crush and magic defences are the Kalphite Queen's, which
 * the copies already have (50/50/10/100 crawling, 100/100/100/10 airborne); ranged defence, Slayer
 * xp and immunities are in `npcs.toml`. She is moved and aimed by [EchoKalphiteQueen], never by the
 * engine. Needs `packCache`.
 */
internal object EchoKalphiteNpcEdits : NpcEditor() {
    init {
        edit(echo_kalphite_npcs.crawling) {
            name = EchoKalphiteLook.NAME
            models = CompactableIntArray(intArrayOf(EchoKalphiteLook.CRAWLING_MODEL))
            vislevel = EchoKalphiteLook.CRAWLING_LEVEL
            stats()
        }
        edit(echo_kalphite_npcs.airborne) {
            name = EchoKalphiteLook.NAME
            models = CompactableIntArray(intArrayOf(EchoKalphiteLook.AIRBORNE_MODEL))
            vislevel = EchoKalphiteLook.AIRBORNE_LEVEL
            stats()
        }
    }

    private fun NpcPluginBuilder.stats() {
        hitpoints = EchoKalphiteLook.HITPOINTS
        attack = 375
        strength = 375
        defence = 300
        magic = 165
        ranged = 1
        param[params.attackrate] = KalphiteQueen.ATTACK_RATE
        defaultMode = NpcMode.None
    }
}
