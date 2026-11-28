package org.rsmod.content.areas.misc.isleofsouls.configs

import org.rsmod.api.type.builders.struct.StructBuilder
import org.rsmod.game.type.util.ParamMap

/**
 * League task structs the vanilla cache does not have, for tasks the isle adds itself. A task
 * struct is read by the client's Leagues scripts from these params (decoded from the Raging Echoes
 * task structs, for example "Obtain 20 Golden Nuggets"):
 * - `873`: the task id (the completion bit index, `LeagueTask.id`)
 * - `874`, `875`: the name and the description
 * - `1850`, `1851`, `1852`, `2044`: the difficulty (1 easy, 2 medium, 3 hard, 4 elite)
 * - `1016`: the category (`1` for every task seen), `1017`: the area (`3` is Asgarnia) and `1018`:
 *   the skill (`13` is Mining)
 *
 * Each struct name needs a line in `.data/symbols/struct.sym` giving it the id used in the task
 * enum, and the cache has to be repacked.
 *
 * _Not yet verified against a real client._
 */
internal object IsleOfSoulsTaskStructs : StructBuilder() {
    /**
     * The id `isle_task_enter_mining_guild` has in `struct.sym`. The vanilla cache ends at 6244.
     */
    const val ENTER_MINING_GUILD_STRUCT = 6245

    /** Task ids 0..1983 have a completion bit, and the vanilla ones end at 1844. */
    const val ENTER_MINING_GUILD_TASK = 1845

    /**
     * "Defeat Cerberus Before She Summons Souls": the task id after the magic tasks
     * ([IsleOfSoulsMagicTasks] end at 1871), and the struct after theirs (6271).
     */
    const val CERBERUS_BEFORE_SOULS_TASK = 1872
    const val CERBERUS_BEFORE_SOULS_STRUCT = 6272

    /**
     * "Defeat the Thermonuclear Smoke Devil 50 / 150 / 300 times", the isle's own counts after
     * Cerberus' (the cache's Leagues has none for it): task ids after Cerberus' 1872, structs
     * after 6272.
     */
    const val THERMY_KILLS_50_TASK = 1873
    const val THERMY_KILLS_150_TASK = 1874
    const val THERMY_KILLS_300_TASK = 1875
    const val THERMY_KILLS_50_STRUCT = 6273
    const val THERMY_KILLS_150_STRUCT = 6274
    const val THERMY_KILLS_300_STRUCT = 6275

    /**
     * The Hespori and its Echo (the cache's Leagues has no task for either): task ids after the
     * Thermonuclear smoke devil's 1875, structs after 6275.
     */
    const val HESPORI_KILL_TASK = 1876
    const val HESPORI_BUCKET_TASK = 1877
    const val HESPORI_TANGLEROOT_TASK = 1878
    const val HESPORI_ECHO_KILL_TASK = 1879
    const val HESPORI_REPRISAL_TASK = 1880
    const val HESPORI_KILL_STRUCT = 6276
    const val HESPORI_BUCKET_STRUCT = 6277
    const val HESPORI_TANGLEROOT_STRUCT = 6278
    const val HESPORI_ECHO_KILL_STRUCT = 6279
    const val HESPORI_REPRISAL_STRUCT = 6280

    private const val DIFFICULTY_ELITE = 4
    private const val DIFFICULTY_HARD = 3
    private const val AREA_KANDARIN = 4
    private const val NO_SKILL = 0

    private const val DIFFICULTY_MEDIUM = 2
    private const val SKILL_MAGIC = 4
    private const val CATEGORY_COMBAT = 2
    private const val AREA_GLOBAL = 0
    private const val AREA_ASGARNIA = 3
    private const val SKILL_MINING = 13
    private const val CATEGORY_GENERAL = 1
    private const val AREA_KOUREND = 10
    private const val SKILL_FARMING = 21

    init {
        build("isle_task_enter_mining_guild") {
            paramMap =
                task(
                    id = ENTER_MINING_GUILD_TASK,
                    name = "Enter the Mining Guild",
                    description = "Enter the Mining Guild beneath Falador",
                    difficulty = DIFFICULTY_MEDIUM,
                    area = AREA_ASGARNIA,
                    skill = SKILL_MINING,
                )
        }

        for (task in IsleOfSoulsMagicTasks.all) {
            build(IsleOfSoulsMagicTasks.structName(task)) {
                paramMap =
                    task(
                        id = IsleOfSoulsMagicTasks.taskId(task.key),
                        name = task.name,
                        description = task.description,
                        difficulty = task.tier.difficulty,
                        area = AREA_GLOBAL,
                        skill = SKILL_MAGIC,
                        category = if (task.combat) CATEGORY_COMBAT else CATEGORY_GENERAL,
                    )
            }
        }
        buildCerberusTask()
        buildThermyTask(50, THERMY_KILLS_50_TASK, DIFFICULTY_HARD)
        buildThermyTask(150, THERMY_KILLS_150_TASK, DIFFICULTY_HARD)
        buildThermyTask(300, THERMY_KILLS_300_TASK, DIFFICULTY_ELITE)
        buildHesporiTasks()
    }

    private fun buildHesporiTasks() {
        hesporiTask(
            "kill",
            HESPORI_KILL_TASK,
            "Defeat the Hespori",
            "Defeat the Hespori in its cave",
            DIFFICULTY_HARD,
            NO_SKILL,
            CATEGORY_COMBAT,
        )
        hesporiTask(
            "bucket",
            HESPORI_BUCKET_TASK,
            "Obtain a Bottomless Compost Bucket",
            "Obtain a Bottomless Compost Bucket from the Hespori",
            DIFFICULTY_HARD,
            SKILL_FARMING,
            CATEGORY_GENERAL,
        )
        hesporiTask(
            "tangleroot",
            HESPORI_TANGLEROOT_TASK,
            "Obtain the Tangleroot Pet",
            "Obtain the Tangleroot pet",
            DIFFICULTY_ELITE,
            SKILL_FARMING,
            CATEGORY_GENERAL,
        )
        hesporiTask(
            "echo_kill",
            HESPORI_ECHO_KILL_TASK,
            "Defeat the Hespori (Echo)",
            "Defeat the Hespori (Echo) in its cave",
            DIFFICULTY_ELITE,
            NO_SKILL,
            CATEGORY_COMBAT,
        )
        hesporiTask(
            "reprisal",
            HESPORI_REPRISAL_TASK,
            "Obtain Nature's Reprisal",
            "Obtain Nature's reprisal from the Hespori (Echo)",
            DIFFICULTY_ELITE,
            NO_SKILL,
            CATEGORY_COMBAT,
        )
    }

    private fun hesporiTask(
        key: String,
        id: Int,
        name: String,
        description: String,
        difficulty: Int,
        skill: Int,
        category: Int,
    ) {
        build("isle_task_hespori_$key") {
            paramMap =
                task(
                    id = id,
                    name = name,
                    description = description,
                    difficulty = difficulty,
                    area = AREA_KOUREND,
                    skill = skill,
                    category = category,
                )
        }
    }

    private fun buildThermyTask(count: Int, id: Int, difficulty: Int) {
        val name = "Defeat the Thermonuclear Smoke Devil $count times"
        build("isle_task_thermy_kills_$count") {
            paramMap =
                task(
                    id = id,
                    name = name,
                    description = name,
                    difficulty = difficulty,
                    area = AREA_KANDARIN,
                    skill = NO_SKILL,
                    category = CATEGORY_COMBAT,
                )
        }
    }

    private fun buildCerberusTask() {
        build("isle_task_cerberus_before_souls") {
            paramMap =
                task(
                    id = CERBERUS_BEFORE_SOULS_TASK,
                    name = "Defeat Cerberus Before She Summons Souls",
                    description = "Defeat Cerberus before she summons her souls",
                    difficulty = DIFFICULTY_ELITE,
                    area = AREA_ASGARNIA,
                    skill = NO_SKILL,
                    category = CATEGORY_COMBAT,
                )
        }
    }

    private fun task(
        id: Int,
        name: String,
        description: String,
        difficulty: Int,
        area: Int,
        skill: Int,
        category: Int = CATEGORY_GENERAL,
    ): ParamMap {
        val params =
            mapOf<Int, Any>(
                873 to id,
                874 to name,
                875 to description,
                1850 to difficulty,
                1851 to difficulty,
                1852 to difficulty,
                2044 to difficulty,
                1016 to category,
                1017 to area,
                1018 to skill,
            )
        return ParamMap(params, params)
    }
}
