package org.rsmod.content.areas.misc.isleofsouls.race

import org.rsmod.content.areas.misc.isleofsouls.teams.teamJson

/** One player named on a claim: their team, login name, and the name shown when they claimed. */
data class RaceClaimant(val teamId: Int, val username: String, val name: String)

/**
 * A claimed race task: when it was first claimed, and everyone named on it. Normally one player;
 * more when several players did it in the same game tick (a raid party, both teammates at a boss).
 * Every team named here earns the task's points.
 */
data class RaceClaim(val taskId: String, val at: Long, val claimants: List<RaceClaimant>) {
    val teamIds: List<Int>
        get() = claimants.map(RaceClaimant::teamId).distinct()
}

/**
 * The saved race: every claim, plus the counters some tasks need (a team's boss kills, a player's
 * Slayer tasks), all counted only while the race is open. Plain data with no game dependencies.
 */
class RaceClaimStore {
    private val claims = linkedMapOf<String, RaceClaim>()
    private val teamCounters = linkedMapOf<Int, LinkedHashMap<String, Int>>()
    private val playerCounters = linkedMapOf<String, LinkedHashMap<String, Int>>()

    val all: Collection<RaceClaim>
        get() = claims.values

    operator fun get(taskId: String): RaceClaim? = claims[taskId]

    fun put(claim: RaceClaim) {
        claims[claim.taskId] = claim
    }

    fun remove(taskId: String): RaceClaim? = claims.remove(taskId)

    fun teamCounter(teamId: Int, key: String): Int = teamCounters[teamId]?.get(key) ?: 0

    fun addTeamCounter(teamId: Int, key: String, amount: Int): Int {
        val map = teamCounters.getOrPut(teamId, ::LinkedHashMap)
        val next = (map[key] ?: 0) + amount
        map[key] = next
        return next
    }

    fun playerCounter(username: String, key: String): Int = playerCounters[username]?.get(key) ?: 0

    fun addPlayerCounter(username: String, key: String, amount: Int): Int {
        val map = playerCounters.getOrPut(username, ::LinkedHashMap)
        val next = (map[key] ?: 0) + amount
        map[key] = next
        return next
    }

    /** Forgets every claim and counter. Returns how many claims that removed. */
    fun clear(): Int {
        val count = claims.size
        claims.clear()
        teamCounters.clear()
        playerCounters.clear()
        return count
    }

    fun toJson(): String {
        val root = teamJson.createObjectNode()
        val claimsNode = root.putObject("claims")
        for (claim in claims.values) {
            val node = claimsNode.putObject(claim.taskId)
            node.put("at", claim.at)
            val array = node.putArray("claimants")
            for (claimant in claim.claimants) {
                val entry = array.addObject()
                entry.put("team", claimant.teamId)
                entry.put("player", claimant.username)
                entry.put("name", claimant.name)
            }
        }
        val teams = root.putObject("teamCounters")
        for ((teamId, counters) in teamCounters) {
            val node = teams.putObject(teamId.toString())
            for ((key, value) in counters) {
                node.put(key, value)
            }
        }
        val players = root.putObject("playerCounters")
        for ((username, counters) in playerCounters) {
            val node = players.putObject(username)
            for ((key, value) in counters) {
                node.put(key, value)
            }
        }
        return teamJson.writerWithDefaultPrettyPrinter().writeValueAsString(root)
    }

    companion object {
        /** Parses `race-claims.json`, throwing [IllegalArgumentException] with a reason. */
        fun parse(json: String): RaceClaimStore {
            val root = teamJson.readTree(json)
            require(root != null && root.isObject) { "The file needs to be a JSON object." }
            val store = RaceClaimStore()
            for ((taskId, node) in root.get("claims")?.properties().orEmpty()) {
                val at = node.get("at")
                require(at != null && at.isIntegralNumber) { "Claim $taskId has no time." }
                val claimants =
                    node.get("claimants")?.map { entry ->
                        val team = entry.get("team")
                        val player = entry.get("player")
                        require(team != null && team.isInt && player != null && player.isTextual) {
                            "Claim $taskId has a claimant without a team or player."
                        }
                        RaceClaimant(
                            teamId = team.intValue(),
                            username = player.asText(),
                            name = entry.get("name")?.asText() ?: player.asText(),
                        )
                    }
                require(!claimants.isNullOrEmpty()) { "Claim $taskId names nobody." }
                store.claims[taskId] = RaceClaim(taskId, at.longValue(), claimants)
            }
            for ((key, node) in root.get("teamCounters")?.properties().orEmpty()) {
                val teamId = requireNotNull(key.toIntOrNull()) { "\"$key\" is not a team id." }
                for ((name, value) in node.properties()) {
                    require(value.isInt) { "Counter $name (team $teamId) is not a number." }
                    store.teamCounters.getOrPut(teamId, ::LinkedHashMap)[name] = value.intValue()
                }
            }
            for ((username, node) in root.get("playerCounters")?.properties().orEmpty()) {
                for ((name, value) in node.properties()) {
                    require(value.isInt) { "Counter $name ($username) is not a number." }
                    store.playerCounters.getOrPut(username, ::LinkedHashMap)[name] =
                        value.intValue()
                }
            }
            return store
        }
    }
}
