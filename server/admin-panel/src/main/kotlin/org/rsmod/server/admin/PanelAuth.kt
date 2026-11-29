package org.rsmod.server.admin

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.HexFormat
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The panel's sign-in. One password (PBKDF2, stored in `panel.json`); sessions live in memory and
 * end after [SESSION_MILLIS] without use or when the panel restarts. Every session has its own CSRF
 * token, which the page sends back on every change.
 *
 * Before a password exists, setting one needs the one-time [setupCode] the panel prints in its
 * console, so nothing else on the PC can claim the panel first.
 */
class PanelAuth(initialHash: String?) {
    @Volatile
    var passwordHash: String? = initialHash
        private set

    val setupCode: String =
        HexFormat.of().formatHex(ByteArray(4).also(random::nextBytes)).uppercase()

    private class Session(val csrf: String, @Volatile var lastUsedMillis: Long)

    private val sessions = ConcurrentHashMap<String, Session>()
    private var failures = 0
    private var lockedUntilMillis = 0L

    val setupNeeded: Boolean
        get() = passwordHash == null

    /** Sets the first password. Returns the new hash to save. */
    @Synchronized
    fun setUp(code: String, password: String): String {
        if (!setupNeeded) {
            throw PanelException("the panel already has a password", 409)
        }
        if (
            !MessageDigest.isEqual(code.trim().uppercase().toByteArray(), setupCode.toByteArray())
        ) {
            throw PanelException(
                "that setup code is wrong (it is printed in the panel's console)",
                403,
            )
        }
        return changePassword(password)
    }

    /** Replaces the password (the caller has checked the old one). Returns the new hash to save. */
    @Synchronized
    fun changePassword(password: String): String {
        if (password.length < MIN_PASSWORD) {
            throw PanelException("use at least $MIN_PASSWORD characters")
        }
        val hash = hash(password)
        passwordHash = hash
        sessions.clear()
        return hash
    }

    /** Checks [password]; returns a new session id, or throws after a wrong one. */
    @Synchronized
    fun login(password: String): String {
        val now = System.currentTimeMillis()
        if (now < lockedUntilMillis) {
            throw PanelException(
                "too many wrong passwords; wait ${(lockedUntilMillis - now) / 1000 + 1} seconds",
                429,
            )
        }
        val stored = passwordHash ?: throw PanelException("set a password first", 409)
        if (!verify(stored, password)) {
            failures++
            if (failures >= MAX_FAILURES) {
                failures = 0
                lockedUntilMillis = now + LOCKOUT_MILLIS
            }
            throw PanelException("wrong password", 403)
        }
        failures = 0
        return newSession()
    }

    fun newSession(): String {
        val id = token(32)
        sessions[id] = Session(token(24), System.currentTimeMillis())
        return id
    }

    fun logout(sessionId: String?) {
        sessionId?.let(sessions::remove)
    }

    /**
     * The CSRF token of a live session, refreshing its timeout, or `null` if it is not signed in.
     */
    fun csrfFor(sessionId: String?): String? {
        val session = sessionId?.let(sessions::get) ?: return null
        val now = System.currentTimeMillis()
        if (now - session.lastUsedMillis > SESSION_MILLIS) {
            sessions.remove(sessionId)
            return null
        }
        session.lastUsedMillis = now
        return session.csrf
    }

    fun verifyPassword(password: String): Boolean =
        passwordHash?.let { verify(it, password) } ?: false

    companion object {
        const val MIN_PASSWORD = 8
        const val SESSION_MILLIS = 12 * 60 * 60 * 1000L
        private const val MAX_FAILURES = 5
        private const val LOCKOUT_MILLIS = 30_000L
        private const val ITERATIONS = 210_000
        private val random = SecureRandom()

        fun token(bytes: Int): String =
            Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(ByteArray(bytes).also(random::nextBytes))

        fun hash(
            password: String,
            salt: ByteArray = ByteArray(16).also(random::nextBytes),
            iterations: Int = ITERATIONS,
        ): String {
            val derived = derive(password, salt, iterations)
            val b64 = Base64.getEncoder()
            return "pbkdf2$$iterations$${b64.encodeToString(salt)}$${b64.encodeToString(derived)}"
        }

        fun verify(stored: String, password: String): Boolean {
            val parts = stored.split('$')
            if (parts.size != 4 || parts[0] != "pbkdf2") {
                return false
            }
            val iterations = parts[1].toIntOrNull() ?: return false
            val b64 = Base64.getDecoder()
            val salt = b64.decode(parts[2])
            val expected = b64.decode(parts[3])
            return MessageDigest.isEqual(derive(password, salt, iterations), expected)
        }

        private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .encoded
            } finally {
                spec.clearPassword()
            }
        }
    }
}
