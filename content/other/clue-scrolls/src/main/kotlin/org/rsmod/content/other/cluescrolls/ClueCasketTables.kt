package org.rsmod.content.other.cluescrolls

import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.rsmod.api.player.events.ClueTier
import org.rsmod.api.random.GameRandom
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * The reward casket tables of every clue tier, read from `casket_loot.tsv`. Each row is one item a
 * single roll can give, with its chance on that roll; a tier's rows add up to one, so every roll
 * gives something (as in the game). Rows naming an item this cache has not got are left out.
 *
 * A casket is opened with several rolls (see [rollCount]); a roll is [roll].
 */
@Singleton
class ClueCasketTables @Inject constructor(private val objTypes: ObjTypeList) {
    /**
     * One line of a table: [count] between [min] and [max] of [obj] (already the note if noted).
     */
    class Row(
        val obj: UnpackedObjType,
        val weight: Double,
        val min: Int,
        val max: Int,
        /** The item as the collection log knows it (the unnoted item). */
        val base: UnpackedObjType,
    )

    /** What one roll gave. */
    class Reward(
        val obj: UnpackedObjType,
        val count: Int,
        val base: UnpackedObjType,
        val weight: Double,
    )

    private val tables: Map<ClueTier, List<Row>> by lazy { load() }

    /** The rows of [tier]'s table. */
    fun rows(tier: ClueTier): List<Row> = tables[tier].orEmpty()

    /** One roll on [tier]'s table. */
    fun roll(tier: ClueTier, random: GameRandom): Reward? {
        val table = tables[tier] ?: return null
        if (table.isEmpty()) {
            return null
        }
        val total = table.sumOf { it.weight }
        var draw = random.randomDouble() * total
        var pick = table.last()
        for (row in table) {
            draw -= row.weight
            if (draw < 0) {
                pick = row
                break
            }
        }
        val count = if (pick.max > pick.min) random.of(pick.min, pick.max) else pick.min
        return Reward(pick.obj, count, pick.base, pick.weight)
    }

    private fun load(): Map<ClueTier, List<Row>> {
        val byName =
            objTypes.values.filter { it.internalName != null }.associateBy { it.internalName }
        val notes = objTypes.values.filter { it.isCert }.associateBy { it.certlink }
        val stream =
            javaClass.getResourceAsStream(FILE) ?: error("Missing clue casket tables: $FILE")
        val tables = LinkedHashMap<ClueTier, MutableList<Row>>()
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue
                }
                val parts = line.trimEnd().split('\t')
                val tier = ClueTier.entries.first { it.name.equals(parts[0], ignoreCase = true) }
                val base = byName[parts[1]] ?: continue
                val noted = parts[5] == "1"
                val obj = if (noted) notes[base.id] ?: base else base
                tables.getOrPut(tier) { ArrayList() } +=
                    Row(obj, parts[2].toDouble(), parts[3].toInt(), parts[4].toInt(), base)
            }
        }
        return tables
    }

    companion object {
        const val FILE = "/org/rsmod/content/other/cluescrolls/casket_loot.tsv"

        /** The wiki's number of rolls a casket of [tier] makes: from the first to the last. */
        fun rollCount(tier: ClueTier): IntRange =
            when (tier) {
                ClueTier.Beginner -> 1..3
                ClueTier.Easy -> 2..4
                ClueTier.Medium -> 3..5
                ClueTier.Hard -> 4..6
                ClueTier.Elite -> 4..6
                ClueTier.Master -> 5..7
            }
    }
}
