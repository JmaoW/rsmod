package org.rsmod.content.areas.misc.isleofsouls.construction

/**
 * A piece of furniture that leads to another floor: staircases, the dungeon entrance, ladders and
 * trapdoors (tsps `Stairs.Construction.js`). [pair] is what has to stand at the other end, `null`
 * for any staircase going the other way.
 */
class Stairs(
    val key: String,
    val up: Boolean,
    val down: Boolean,
    val pair: String?,
    val ladder: Boolean = false,
    val entrance: Boolean = false,
) {
    enum class Direction {
        Up,
        Down,
        Either,
    }

    companion object {
        val ALL: Map<String, Stairs> =
            listOf(
                    Stairs(
                        "OAK_STAIRCASE_UP",
                        up = true,
                        down = false,
                        pair = "OAK_STAIRCASE_DOWN",
                    ),
                    Stairs(
                        "OAK_STAIRCASE_DOWN",
                        up = false,
                        down = true,
                        pair = "OAK_STAIRCASE_UP",
                    ),
                    Stairs(
                        "TEAK_STAIRCASE_UP",
                        up = true,
                        down = false,
                        pair = "TEAK_STAIRCASE_DOWN",
                    ),
                    Stairs(
                        "TEAK_STAIRCASE_DOWN",
                        up = false,
                        down = true,
                        pair = "TEAK_STAIRCASE_UP",
                    ),
                    Stairs(
                        "MARBLE_STAIRCASE_UP",
                        up = true,
                        down = false,
                        pair = "MARBLE_STAIRCASE_DOWN",
                    ),
                    Stairs(
                        "MARBLE_STAIRCASE_DOWN",
                        up = false,
                        down = true,
                        pair = "MARBLE_STAIRCASE_UP",
                    ),
                    Stairs("SPIRAL_STAIRCASE", up = true, down = true, pair = "SPIRAL_STAIRCASE"),
                    Stairs(
                        "MARBLE_SPIRAL_STAIRCASE",
                        up = true,
                        down = true,
                        pair = "MARBLE_SPIRAL_STAIRCASE",
                    ),
                    Stairs(
                        "DUNGEON_ENTRANCE",
                        up = false,
                        down = true,
                        pair = null,
                        entrance = true,
                    ),
                    Stairs(
                        "OAK_TRAPDOOR",
                        up = false,
                        down = true,
                        pair = "OAK_LADDER",
                        ladder = true,
                    ),
                    Stairs(
                        "TEAK_TRAPDOOR",
                        up = false,
                        down = true,
                        pair = "TEAK_LADDER",
                        ladder = true,
                    ),
                    Stairs(
                        "MAHOGANY_TRAPDOOR",
                        up = false,
                        down = true,
                        pair = "MAHOGANY_LADDER",
                        ladder = true,
                    ),
                    Stairs(
                        "OAK_LADDER",
                        up = true,
                        down = false,
                        pair = "OAK_TRAPDOOR",
                        ladder = true,
                    ),
                    Stairs(
                        "TEAK_LADDER",
                        up = true,
                        down = false,
                        pair = "TEAK_TRAPDOOR",
                        ladder = true,
                    ),
                    Stairs(
                        "MAHOGANY_LADDER",
                        up = true,
                        down = false,
                        pair = "MAHOGANY_TRAPDOOR",
                        ladder = true,
                    ),
                )
                .associateBy { it.key }

        /** Built at the bottom of a dungeon entrance: any staircase going up, cheapest first. */
        val DUNGEON_STAIRCASES =
            listOf(
                "OAK_STAIRCASE_UP",
                "TEAK_STAIRCASE_UP",
                "SPIRAL_STAIRCASE",
                "MARBLE_STAIRCASE_UP",
                "MARBLE_SPIRAL_STAIRCASE",
            )

        /** The room that goes above a room with stairs going up (tsps `ROOM_ABOVE`). */
        val ROOM_ABOVE =
            mapOf(
                "SKILL_HALL_UP" to "SKILL_HALL_DOWN",
                "QUEST_HALL_UP" to "QUEST_HALL_DOWN",
                "DUNGEON_STAIRS" to "SKILL_HALL_DOWN",
                "OUBLIETTE" to "THRONE_ROOM",
            )

        /** The room that goes below a room with stairs going down (tsps `ROOM_BELOW`). */
        val ROOM_BELOW =
            mapOf(
                "SKILL_HALL_DOWN" to "SKILL_HALL_UP",
                "QUEST_HALL_DOWN" to "QUEST_HALL_UP",
                "SKILL_HALL_UP" to "DUNGEON_STAIRS",
                "QUEST_HALL_UP" to "DUNGEON_STAIRS",
                "GARDEN" to "DUNGEON_STAIRS",
                "THRONE_ROOM" to "OUBLIETTE",
            )

        /** The stairs [room] has, and their furniture key, if any. */
        fun inRoom(room: PlacedRoom): Pair<String, Stairs>? =
            room.furniture.values.firstNotNullOfOrNull { key -> ALL[key]?.let { key to it } }
    }
}
