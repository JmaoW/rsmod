package org.rsmod.content.areas.misc.isleofsouls.admin

/**
 * Whether, and where, the control API listens. The admin panel starts the server with both
 * environment variables set (a new random token for every launch); without them, for example when
 * the server is started from IntelliJ or `gradlew run`, the API stays off.
 */
data class AdminApiConfig(val port: Int, val token: String) {
    override fun toString(): String = "AdminApiConfig(port=$port, token=<hidden>)"

    companion object {
        const val PORT_ENV = "ISLE_ADMIN_API_PORT"
        const val TOKEN_ENV = "ISLE_ADMIN_API_TOKEN"

        /**
         * The shortest token accepted, so a typo cannot leave the API guarded by a guessable one.
         */
        const val MIN_TOKEN_LENGTH = 32

        /**
         * Reads the config from [env], or returns `null` (API off) when it is missing or invalid.
         */
        fun fromEnv(env: Map<String, String> = System.getenv()): AdminApiConfig? {
            val port = env[PORT_ENV]?.trim()?.toIntOrNull() ?: return null
            val token = env[TOKEN_ENV]?.trim() ?: return null
            if (port !in 1..65535 || token.length < MIN_TOKEN_LENGTH) {
                return null
            }
            return AdminApiConfig(port, token)
        }
    }
}
