package org.rsmod.content.areas.misc.isleofsouls.dagannothkings

import org.rsmod.api.config.refs.params
import org.rsmod.api.type.builders.varp.VarpBuilder
import org.rsmod.api.type.editors.npc.NpcEditor
import org.rsmod.api.type.refs.loc.LocReferences
import org.rsmod.api.type.refs.npc.NpcReferences
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.refs.proj.ProjAnimReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varp.VarpReferences
import org.rsmod.content.areas.misc.isleofsouls.instances.TeamInstanceType
import org.rsmod.game.entity.npc.NpcMode
import org.rsmod.game.movement.BlockWalk
import org.rsmod.game.type.npc.NpcType
import org.rsmod.game.type.util.CompactableIntArray

typealias echo_dk_npcs = EchoDkNpcs

typealias echo_dk_objs = EchoDkObjs

typealias echo_dk_locs = EchoDkLocs

typealias echo_dk_spotanims = EchoDkSpotanims

typealias echo_dk_projanims = EchoDkProjAnims

typealias echo_dk_varps = EchoDkVarps

/**
 * The Echo kings' lair as a kind of team instance: the same copy of the lair as the Dagannoth
 * Kings', but a lair of its own, so a team can have both at once. Registered by `DkScript`.
 */
object EchoDkInstance {
    const val NAME = "dagannoth_kings_echo"

    val type =
        TeamInstanceType(
            name = NAME,
            template = DkArena.template,
            entry = DkArena.start,
            exit = DkArena.exit,
        )
}

object EchoDkNpcs : NpcReferences() {
    /**
     * The cache's unused Clan Cup copies of the three kings (the same models, anims, stats and the
     * Dagannoth Slayer task), turned into the Echo kings by [EchoDkNpcEdits]. Each king's drops,
     * the kill counts and the tasks know them by these types.
     */
    val rex = find("clancup_dagcave_melee_boss")
    val prime = find("clancup_dagcave_magic_boss")
    val supreme = find("clancup_dagcave_ranged_boss")

    /**
     * The Echo lair's spinolyps, which the cache still has from Raging Echoes: no "Attack" option
     * (the wiki: "unlike those in the standard and slayer caves, these are not attackable"). They
     * only throw poison.
     */
    val spinolyp = find("dagannoth_water_creature_echo")

    /** A spinolyp under the water, shown until it first spits (then it becomes [spinolyp]). */
    val submerged = find("dagannoth_water_creature_echo_invis")

    /**
     * Holds the Echo kings' own table (the two uniques, `isle.toml`), rolled once a kill for the
     * player who did the most damage to the three, as the Scurrius non-MVP table is held by an
     * unused npc. The Echo's suspicious water: the same type as [submerged], whose spinolyps can
     * never be attacked or die, so the table is never rolled for them.
     */
    val uniques = find("dagannoth_water_creature_echo_invis")
}

object EchoDkObjs : ObjReferences() {
    /** The Fremennik echo orb, a drop of each of the three kings: it leads to the Echo kings. */
    val orb = find("kingly_echoing_orb")

    /** The Echo kings' two uniques: the amulet of the monarchs and the emperor ring. */
    val amulet = find("amulet_of_kings")
    val ring = find("ring_of_kings")
}

object EchoDkLocs : LocReferences() {
    /** A pool of the spinolyps' poison ("Acid pool"), still in the cache from Raging Echoes. */
    val poison = find("echo_boss_dagboss_poison")
}

/** The Echo kings' effects, all still in the cache from Raging Echoes. */
object EchoDkSpotanims : SpotanimReferences() {
    /** Prime's magic, an echo Water Wave: a whirlpool where it hits, a fizzle where it misses. */
    val prime_travel = find("echo_waterwave_travel")
    val prime_hit = find("echo_dagannoth_whirlpool")
    val prime_miss = find("echo_failedspell_impact")

    /** Supreme's spine, and the fizzle where it misses (nothing shows where it hits). */
    val supreme_travel = find("echo_dagannoth_spine_spotanim_travel")
    val supreme_miss = find("failedspell_impact")

    /** The spinolyps' poison in flight, the shadow marking where it will fall, and its landing. */
    val poison_travel = find("echo_dagboss_poison_proj")
    val poison_shadow = find("gargboss_debris_shadow_90_small")
    val poison_splash = find("echo_dagboss_poison_splash")

    /** A submerged spinolyp coming up to spit. */
    val surface = find("watersplash")

    /** The prayer passing from one king to another when the prayers move on. */
    val prayer_sphere = find("gargboss_healing_sphere_large")
}

object EchoDkProjAnims : ProjAnimReferences() {
    /** The poison is lobbed onto a tile, as Vorkath lobs his acid. */
    val poison = find("vorkath_acid")
}

/** What a player has done against the Echo kings. Saved. */
object EchoDkVarps : VarpReferences() {
    /** Their kills of the Echo kings: the 50th gives each unique they have not had. */
    val kills = find("isle_echo_dk_kills")

    /** Whether they have had the amulet of the monarchs (1) and the emperor ring (1) from them. */
    val amulet = find("isle_echo_dk_amulet")
    val ring = find("isle_echo_dk_ring")
}

internal object EchoDkVarpBuilder : VarpBuilder() {
    init {
        build("isle_echo_dk_kills") { permanent = true }
        build("isle_echo_dk_amulet") { permanent = true }
        build("isle_echo_dk_ring") { permanent = true }
    }
}

/**
 * One Echo king as it was in Raging Echoes (wiki, "Dagannoth Kings (Echo)", as the league ended):
 * its name, combat level, levels, defences and its own model, still in the cache though its npc
 * type is not (found with `tools/echo/echo_models.py`: each fits the normal king's skeleton).
 */
enum class EchoDkKing(
    val king: DkKing,
    val title: String,
    val combatLevel: Int,
    val model: Int,
    val attack: Int,
    val strength: Int,
    val defence: Int,
    val magic: Int,
    val ranged: Int,
    val defenceMelee: Int,
    val defenceMagic: Int,
    val defenceRanged: Int,
) {
    Rex(
        DkKing.Rex,
        "Dagannoth Rex (Echo)",
        combatLevel = 454,
        model = 55515,
        attack = 400,
        strength = 400,
        defence = 255,
        magic = 0,
        ranged = 255,
        defenceMelee = 255,
        defenceMagic = 10,
        defenceRanged = 255,
    ),
    Prime(
        DkKing.Prime,
        "Dagannoth Prime (Echo)",
        combatLevel = 454,
        model = 55512,
        attack = 255,
        strength = 255,
        defence = 255,
        magic = 400,
        ranged = 0,
        defenceMelee = 255,
        defenceMagic = 255,
        defenceRanged = 10,
    ),
    Supreme(
        DkKing.Supreme,
        "Dagannoth Supreme (Echo)",
        combatLevel = 681,
        model = 55514,
        attack = 255,
        strength = 128,
        defence = 255,
        magic = 255,
        ranged = 550,
        defenceMelee = 10,
        defenceMagic = 255,
        defenceRanged = 550,
    );

    /** Its npc type (a spare Clan Cup king, see [EchoDkNpcs]). */
    val type: NpcType
        get() =
            when (this) {
                Rex -> echo_dk_npcs.rex
                Prime -> echo_dk_npcs.prime
                Supreme -> echo_dk_npcs.supreme
            }

    companion object {
        fun of(king: DkKing): EchoDkKing = entries.first { it.king == king }

        fun of(npcId: Int): EchoDkKing? = entries.firstOrNull { it.type.id == npcId }
    }
}

/** The Echo kings' shared numbers, for the tests and the docs. */
object EchoDkLook {
    /** The kill as a whole (the kill count message, the tasks). */
    const val NAME = "Dagannoth Kings (Echo)"

    /** The three share one pool of hitpoints (wiki). Each type has the whole pool. */
    const val HITPOINTS = 1800
}

/**
 * Turns the cache's unused Clan Cup kings into the Echo kings (wiki, as Raging Echoes ended):
 * renamed, given the Echo's own models, their combat levels, levels and stab/slash/crush/magic
 * defences, 1,800 hitpoints each (the shared pool, [EchoDagannothKings]) and an attack every 5
 * ticks. The ranged defences, the immunities and the Slayer XP are in `npcs.toml`. The Clan Cup Rex
 * and Prime keep the cache's recolours, but none of their source colours is on the Echo models, so
 * they change nothing. Prime and Supreme shoot across the lair; Rex walks over. Needs `packCache`.
 */
internal object EchoDkNpcEdits : NpcEditor() {
    init {
        for (echo in EchoDkKing.entries) {
            edit(echo.type) {
                name = echo.title
                models = CompactableIntArray(intArrayOf(echo.model))
                vislevel = echo.combatLevel
                hitpoints = EchoDkLook.HITPOINTS
                attack = echo.attack
                strength = echo.strength
                defence = echo.defence
                magic = echo.magic
                ranged = echo.ranged
                param[params.attackrate] = EchoDagannothKings.CYCLE
                param[params.defence_stab] = echo.defenceMelee
                param[params.defence_slash] = echo.defenceMelee
                param[params.defence_crush] = echo.defenceMelee
                param[params.defence_magic] = echo.defenceMagic
                param[params.defence_ranged] = echo.defenceRanged
                defaultMode = NpcMode.None
                maxRange = DkKing.LEASH
                wanderRange = 0
                giveChase = true
                heroCount = DkNpcEdits.HERO_SLOTS
                // The three stand close together and all go for one player: Rex walks through
                // the other two instead of getting stuck behind them.
                blockWalk = BlockWalk.None
                if (echo.king.ranged) {
                    attackRange = DkKing.ATTACK_RANGE
                }
            }
        }
        edit(echo_dk_npcs.spinolyp) {
            defaultMode = NpcMode.None
            wanderRange = 0
        }
        edit(echo_dk_npcs.submerged) {
            defaultMode = NpcMode.None
            wanderRange = 0
        }
    }
}
