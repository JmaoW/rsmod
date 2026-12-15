package org.rsmod.server.admin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.NullNode
import com.github.michaelbull.logging.InlineLogger
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.Executors

/** One page request: its JSON body and query values. */
class PanelRequest(val body: JsonNode, val query: Map<String, String>, val sessionId: String?) {
    fun text(key: String): String =
        body.get(key)?.takeIf(JsonNode::isTextual)?.asText()?.trim()?.ifEmpty { null }
            ?: throw PanelException("\"$key\" is missing")

    fun textOrNull(key: String): String? =
        body.get(key)?.takeIf(JsonNode::isTextual)?.asText()?.trim()?.ifEmpty { null }

    /** A text value kept exactly as sent (passwords, file contents). */
    fun raw(key: String): String =
        body.get(key)?.takeIf(JsonNode::isTextual)?.asText()
            ?: throw PanelException("\"$key\" is missing")

    fun int(key: String): Int =
        body.get(key)?.takeIf(JsonNode::canConvertToInt)?.asInt()
            ?: throw PanelException("\"$key\" must be a whole number")

    fun intOrNull(key: String): Int? = body.get(key)?.takeIf(JsonNode::canConvertToInt)?.asInt()

    fun longOrNull(key: String): Long? {
        val node = body.get(key)
        if (node == null || node.isNull) {
            return null
        }
        if (!node.canConvertToLong()) {
            throw PanelException("\"$key\" must be a whole number")
        }
        return node.asLong()
    }

    fun flag(key: String): Boolean = body.get(key)?.asBoolean() == true
}

typealias PanelHandler = (PanelRequest) -> Any?

/**
 * The panel's web server: the page itself (from the `panel/` resources) and its JSON calls under
 * `/api/`. Listens on 127.0.0.1 only.
 *
 * Every call except the sign-in ones needs a session cookie, and every change also needs the
 * session's CSRF token in `X-CSRF-Token`. The Host header must name this panel (so another site
 * cannot reach it through DNS rebinding), and a cross-site Origin is refused.
 */
class PanelHttp(private val port: Int, private val auth: PanelAuth) {
    private val logger = InlineLogger()
    private val routes = hashMapOf<String, Route>()
    private lateinit var server: HttpServer

    private class Route(val handler: PanelHandler, val public: Boolean)

    fun get(path: String, public: Boolean = false, handler: PanelHandler) {
        routes["GET $path"] = Route(handler, public)
    }

    fun post(path: String, public: Boolean = false, handler: PanelHandler) {
        routes["POST $path"] = Route(handler, public)
    }

    fun start() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 32)
        server.executor =
            Executors.newFixedThreadPool(8) { r ->
                Thread(r, "panel-http").apply { isDaemon = true }
            }
        server.createContext("/") { exchange ->
            try {
                handle(exchange)
            } catch (t: Throwable) {
                logger.error(t) { "Panel request failed: ${exchange.requestURI}" }
            } finally {
                exchange.close()
            }
        }
        server.start()
    }

    private val allowedHosts = setOf("127.0.0.1:$port", "localhost:$port")
    private val allowedOrigins = allowedHosts.map { "http://$it" }.toSet()

    private fun handle(exchange: HttpExchange) {
        securityHeaders(exchange)
        val host = exchange.requestHeaders.getFirst("Host")?.lowercase()
        if (host !in allowedHosts) {
            send(
                exchange,
                421,
                "text/plain",
                "Open the panel at http://127.0.0.1:$port/".toByteArray(),
            )
            return
        }
        val method = exchange.requestMethod.uppercase()
        val path = exchange.requestURI.path
        if (!path.startsWith("/api/")) {
            serveStatic(exchange, method, path)
            return
        }
        val origin = exchange.requestHeaders.getFirst("Origin")
        if (method != "GET" && origin != null && origin !in allowedOrigins) {
            json(exchange, 403, error("cross-site request refused"))
            return
        }
        val route = routes["$method $path"]
        if (route == null) {
            json(exchange, 404, error("no such call: $method $path"))
            return
        }
        val sessionId = cookie(exchange, SESSION_COOKIE)
        if (!route.public) {
            val csrf = auth.csrfFor(sessionId)
            if (csrf == null) {
                json(exchange, 401, error("sign in first"))
                return
            }
            if (method != "GET" && exchange.requestHeaders.getFirst("X-CSRF-Token") != csrf) {
                json(exchange, 403, error("the page is out of date; reload it"))
                return
            }
        }
        val body =
            exchange.requestBody.use { input ->
                val bytes = input.readNBytes(MAX_BODY + 1)
                if (bytes.size > MAX_BODY) {
                    json(exchange, 413, error("the request is too large"))
                    return
                }
                String(bytes, Charsets.UTF_8)
            }
        val query =
            exchange.requestURI.rawQuery
                ?.split('&')
                ?.mapNotNull {
                    val parts = it.split('=', limit = 2)
                    if (parts.size == 2) {
                        URLDecoder.decode(parts[0], Charsets.UTF_8) to
                            URLDecoder.decode(parts[1], Charsets.UTF_8)
                    } else {
                        null
                    }
                }
                ?.toMap()
                .orEmpty()
        try {
            val node = if (body.isBlank()) NullNode.instance else mapper.readTree(body)
            val result = route.handler(PanelRequest(node, query, sessionId))
            if (result is SetCookie) {
                exchange.responseHeaders.add("Set-Cookie", result.header)
                json(
                    exchange,
                    200,
                    mapper.writeValueAsString(mapOf("ok" to true, "data" to result.data)),
                )
            } else {
                json(
                    exchange,
                    200,
                    mapper.writeValueAsString(mapOf("ok" to true, "data" to result)),
                )
            }
        } catch (e: PanelException) {
            json(exchange, e.status, error(e.message))
        } catch (e: com.fasterxml.jackson.core.JsonProcessingException) {
            json(exchange, 400, error("the request is not valid JSON"))
        } catch (e: Exception) {
            logger.error(e) { "Panel call failed: $method $path" }
            json(exchange, 500, error(e.message ?: e.toString()))
        }
    }

    /** A handler result that also sets (or clears) the session cookie. */
    class SetCookie(val header: String, val data: Any?)

    fun sessionCookie(id: String): String =
        "$SESSION_COOKIE=$id; Path=/; HttpOnly; SameSite=Strict; Max-Age=${PanelAuth.SESSION_MILLIS / 1000}"

    fun clearedCookie(): String = "$SESSION_COOKIE=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0"

    private fun serveStatic(exchange: HttpExchange, method: String, path: String) {
        if (method != "GET") {
            send(exchange, 405, "text/plain", "method not allowed".toByteArray())
            return
        }
        val name = if (path == "/") "index.html" else path.removePrefix("/")
        if (name !in STATIC) {
            send(exchange, 404, "text/plain", "not found".toByteArray())
            return
        }
        val bytes = javaClass.getResourceAsStream("/panel/$name")?.use { it.readBytes() }
        if (bytes == null) {
            send(exchange, 404, "text/plain", "not found".toByteArray())
            return
        }
        send(exchange, 200, STATIC.getValue(name), bytes)
    }

    private fun securityHeaders(exchange: HttpExchange) {
        val headers = exchange.responseHeaders
        headers.set(
            "Content-Security-Policy",
            "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; " +
                "connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'",
        )
        headers.set("X-Frame-Options", "DENY")
        headers.set("X-Content-Type-Options", "nosniff")
        headers.set("Referrer-Policy", "no-referrer")
        headers.set("Cache-Control", "no-store")
    }

    private fun cookie(exchange: HttpExchange, name: String): String? =
        exchange.requestHeaders["Cookie"]
            ?.flatMap { it.split(';') }
            ?.map(String::trim)
            ?.firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.ifEmpty { null }

    private fun json(exchange: HttpExchange, status: Int, body: String) {
        send(exchange, status, "application/json; charset=utf-8", body.toByteArray(Charsets.UTF_8))
    }

    private fun send(exchange: HttpExchange, status: Int, type: String, bytes: ByteArray) {
        exchange.responseHeaders.set("Content-Type", type)
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) {
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private fun error(message: String): String =
        mapper.writeValueAsString(mapOf("ok" to false, "error" to message))

    companion object {
        const val SESSION_COOKIE = "panel_session"
        private const val MAX_BODY = 2 shl 20
        val mapper = ObjectMapper()

        private val STATIC =
            mapOf(
                "index.html" to "text/html; charset=utf-8",
                "panel.css" to "text/css; charset=utf-8",
                "panel.js" to "text/javascript; charset=utf-8",
            )
    }
}
