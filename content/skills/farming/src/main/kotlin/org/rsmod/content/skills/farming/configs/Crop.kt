package org.rsmod.content.skills.farming.configs

/** The kinds of patch the isle has. [noun] is how messages name the patch. */
enum class PatchKind(val noun: String) {
    Allotment("allotment"),
    Flower("flower patch"),
    Herb("herb patch"),
    Bush("bush patch"),
    Tree("tree patch"),
    FruitTree("fruit tree patch"),
    Cactus("cactus patch"),
    Celastrus("celastrus patch"),
    Hespori("hespori patch");

    /** Whether this kind is planted from a sapling grown in a plant pot. */
    val fromSapling: Boolean
        get() = this == Tree || this == FruitTree || this == Celastrus

    /** Whether a watering can helps this kind (it halves the chance of disease). */
    val waterable: Boolean
        get() = this == Allotment || this == Flower

    /** Whether a diseased plant of this kind is pruned with secateurs rather than cured. */
    val pruned: Boolean
        get() = this == Tree || this == FruitTree || this == Celastrus

    /** Whether a harvest of this kind can save a life (the Wiki's variable crop yield). */
    val variableYield: Boolean
        get() =
            this == Allotment || this == Herb || this == Celastrus || this == Bush || this == Cactus

    /** Whether compost adds lives to this kind (three plus the compost tier). */
    val compostAddsLives: Boolean
        get() = this == Allotment || this == Herb || this == Celastrus
}

/**
 * One crop: what is planted, what it grows into and how long it takes. The generated table is in
 * [FARMING_CROPS]; item names are the cache's internal names.
 *
 * [growing] holds the transmit varbit value of each growth stage (index 0 is the seed just planted,
 * and for crops that are checked for health, index [stages] is the grown plant waiting for its
 * check). [harvestable], [watered], [diseased] and [dead] are the other pictures, indexed the same
 * way (-1 where the stage has none). [stump] is the value of a chopped tree's stump.
 */
class Crop(
    val key: String,
    val name: String,
    val kind: PatchKind,
    val seed: String,
    /** What goes in the patch: the seed itself, or for trees the sapling. */
    val plantItem: String,
    /** The seed in a plant pot, and the same watered (trees only). */
    val seedling: String?,
    val wateredSeedling: String?,
    val produce: String?,
    val level: Int,
    val plantXp: Double,
    val harvestXp: Double,
    val checkXp: Double,
    val seedsNeeded: Int,
    val minutes: Int,
    val stages: Int,
    val regrowMinutes: Int,
    val lives: Int,
    /** What a gardener takes to look after the crop, as internal names and counts. */
    val payment: List<Pair<String, Int>>,
    /** The chance of disease each growth cycle, out of 128. */
    val diseaseChance: Int,
    /** The chance to save a harvest life at level 1 and at 99, out of 256. */
    val saveLow: Int,
    val saveHigh: Int,
    /** Tangleroot's base chance (one in this many); 0 for none. */
    val petChance: Int,
    val growing: IntArray,
    val harvestable: IntArray,
    val watered: IntArray,
    val diseased: IntArray,
    val dead: IntArray,
    val stump: Int,
) {
    /** Whether the grown crop has its health checked before it can be harvested. */
    val needsCheck: Boolean
        get() = checkXp > 0.0

    /** Whether picked produce grows back (bushes, fruit trees, cacti). */
    val regrows: Boolean
        get() = regrowMinutes > 0

    override fun toString(): String = "Crop($key)"
}
