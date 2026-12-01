package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.config.refs.jingles
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.synths
import org.rsmod.api.player.midiJingle
import org.rsmod.api.player.output.soundSynth
import org.rsmod.game.entity.Player
import org.rsmod.game.type.jingle.JingleType
import org.rsmod.game.type.stat.StatType

/**
 * The sounds of a level-up, as tsps captured them on live (`SkillLevelUp.plugin.js`): two sounds
 * (the second 25 client cycles after the first), then the skill's "advance" jingle.
 *
 * Live plays a skill's second jingle when the level unlocks something (we have no unlock data, so
 * the plain one plays) and picks by level for a few skills: Hitpoints and Strength use the second
 * from level 50, Construction on every 10th level, Hunter on odd levels. Agility has only one.
 */
object LevelUpFx {
    private const val SECOND_SOUND_DELAY = 25

    private class Jingles(val plain: JingleType, val second: JingleType = plain)

    private val skillJingles: Map<Int, Jingles> by lazy {
        mapOf(
                stats.attack to Jingles(jingles.advance_attack, jingles.advance_attack2),
                stats.defence to Jingles(jingles.advance_defence, jingles.advance_defence2),
                stats.ranged to Jingles(jingles.advance_ranged, jingles.advance_ranged2),
                stats.prayer to Jingles(jingles.advance_prayer, jingles.advance_prayer2),
                stats.magic to Jingles(jingles.advance_magic, jingles.advance_magic2),
                stats.runecrafting to
                    Jingles(jingles.advance_runecraft, jingles.advance_runecraft2),
                stats.crafting to Jingles(jingles.advance_crafting, jingles.advance_crafting2),
                stats.mining to Jingles(jingles.advance_mining, jingles.advance_mining2),
                stats.smithing to Jingles(jingles.advance_smithing, jingles.advance_smithing2),
                stats.fishing to Jingles(jingles.advance_fishing, jingles.advance_fishing2),
                stats.cooking to Jingles(jingles.advance_cooking, jingles.advance_cooking2),
                stats.firemaking to
                    Jingles(jingles.advance_firemaking, jingles.advance_firemaking2),
                stats.woodcutting to
                    Jingles(jingles.advance_woodcutting, jingles.advance_woodcutting2),
                stats.herblore to Jingles(jingles.advance_herblore, jingles.advance_herblore2),
                stats.thieving to Jingles(jingles.advance_thieving, jingles.advance_thieving2),
                stats.fletching to Jingles(jingles.advance_fletching, jingles.advance_fletching2),
                stats.slayer to Jingles(jingles.advance_slayer, jingles.advance_slayer2),
                stats.farming to Jingles(jingles.advance_farming, jingles.advance_farming2),
                stats.hitpoints to Jingles(jingles.advance_hitpoints, jingles.advance_hitpoints2),
                stats.strength to Jingles(jingles.advance_strength, jingles.advance_strength2),
                stats.construction to
                    Jingles(jingles.advance_construction, jingles.advance_construction2),
                stats.hunter to Jingles(jingles.advance_hunter, jingles.advance_hunter2),
                stats.agility to Jingles(jingles.advance_agility),
            )
            .mapKeys { it.key.id }
    }

    fun play(player: Player, stat: StatType, level: Int) {
        player.soundSynth(synths.levelup_chime)
        player.soundSynth(synths.levelup_sparkle, delay = SECOND_SOUND_DELAY)

        val pair = skillJingles[stat.id] ?: return
        val useSecond =
            when (stat.id) {
                stats.hitpoints.id,
                stats.strength.id -> level >= 50
                stats.construction.id -> level % 10 == 0
                stats.hunter.id -> level % 2 == 1
                else -> false
            }
        player.midiJingle(if (useSecond) pair.second else pair.plain)
    }
}
