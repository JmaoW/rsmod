package org.rsmod.content.areas.misc.isleofsouls.construction

import com.fasterxml.jackson.databind.ObjectMapper

/** A workbench's list: categories of furniture, each piece with its flatpack. */
class Workbench(
    /** Each workbench's highest furniture level, by its furniture key. */
    val benches: Map<String, Int>,
    val categories: List<Category>,
) {
    class Category(val name: String, val flatpacks: List<Pair<String, Int>>)

    val flatpackOf: Map<String, Int> = categories.flatMap { it.flatpacks }.toMap()

    companion object {
        const val RESOURCE = "workbench.json"

        fun load(): Workbench {
            val stream =
                checkNotNull(Workbench::class.java.getResourceAsStream(RESOURCE)) {
                    "Missing construction resource $RESOURCE"
                }
            val root = stream.use { ObjectMapper().readTree(it) }
            val benches =
                root["benches"].properties().associate { (key, value) -> key to value.intValue() }
            val categories =
                root["categories"].map { node ->
                    Category(
                        node["name"].textValue(),
                        node["flatpacks"].map { it[0].textValue() to it[1].intValue() },
                    )
                }
            return Workbench(benches, categories)
        }
    }
}
