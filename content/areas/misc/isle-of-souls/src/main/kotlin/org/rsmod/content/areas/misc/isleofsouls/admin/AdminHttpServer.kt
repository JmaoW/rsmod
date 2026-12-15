package org.rsmod.content.areas.misc.isleofsouls.admin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.NullNode
import com.github.michaelbull.logging.InlineLogger
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** One control API request: its JSON body (a [NullNode] when there is none) and query values. */
class AdminRequest(val body: JsonNode, val query: Map<String, String>) {
    fun text(key: String): String =
        body.get(key)?.takeIf(JsonNode::isTextual)?.asText()?.trim()?.ifEmpty { null }
            ?: throw AdminApiException(400, "\"$key\" is missing")

    fun textOrNull(key: String): String? =
        body.get(key)?.takeIf(JsonNode::isTextual)?.asText()?.trim()?.ifEmpty { null }

    fun int(key: String): Int =
        body.get(key)?.takeIf(JsonNode::canConvertToInt)?.asInt()
            ?: throw AdminApiException(400, "\"$key\" must be a whole number")

    fun intOrNull(key: String): Int? = body.get(key)?.takeIf(JsonNode::canConvertToInt)?.asInt()

    fun longOrNull(key: String): Long? {
        val node = body.get(key)
        if (node == null || node.isNull) {
            return null
        }
        if (!node.canConvertToLong()) {
            throw AdminApiException(400, "\"$key\" must be a whole number")
        }
        return node.asLong()
    }
}

typealias AdminHandler = (AdminRequest) -> Any?

/**
 * The control API's HTTP side: a JDK [HttpServer] on the loopback address only, which refuses any
 * request without the launch token and answers JSON. Handlers run on its own small thread pool and
 * hand game work to the game thread through [GameThreadQueue].
 *
 * Responses are `{"ok":true,"data":...}` or `{"ok":false,"error":"..."}`.
 */
class AdminHttpServer(private val config: AdminApiConfig) {
    private val logger = InlineLogger()
    private val routes = hashMapOf<String, AdminHandler>()
    private var server: HttpServer? = null
    private var executor: ExecutorService? = null
    private val tokenBytes = config.token.toByteArray(Charsets.UTF_8)

    fun get(path: String, handler: AdminHandler) {
        routes["GET $path"] = handler
    }

    fun post(path: String, handler: AdminHandler) {
        routes["POST $path"] = handler
    }

    fun start() {
        val http =
            HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), config.port), 16)
        val pool =
            Executors.newFixedThreadPool(THREADS) { runnable ->
                Thread(runnable, "admin-api").apply { isDaemon = true }
            }
        http.executor = pool
        http.createContext("/") { exchange ->
            try {
                handle(exchange)
            } catch (t: Throwable) {
                logger.error(t) { "Control API request failed: ${exchange.requestURI}" }
            } finally {
                exchange.close()
            }
        }
        http.start()
        server = http
        executor = pool
        logger.info { "Control API listening on 127.0.0.1:${config.port}." }
    }

    fun stop() {
        server?.stop(0)
        executor?.shutdownNow()
        server = null
        executor = null
    }

    /** Runs a request without HTTP: used by [handle] and by tests. Returns (status, json body). */
    fun dispatch(
        method: String,
        path: String,
        token: String?,
        body: String?,
        query: Map<String, String> = emptyMap(),
    ): Pair<Int, String> {
        if (!tokenMatches(token)) {
            return 401 to error("missing or wrong token")
        }
        val handler = routes["$method $path"] ?: return 404 to error("no such call: $method $path")
        return try {
            val json = if (body.isNullOrBlank()) NullNode.instance else mapper.readTree(body)
            val result = handler(AdminRequest(json, query))
            200 to mapper.writeValueAsString(mapOf("ok" to true, "data" to result))
        } catch (e: AdminApiException) {
            e.status to error(e.message)
        } catch (e: com.fasterxml.jackson.core.JsonProcessingException) {
            400 to error("the request body is not valid JSON")
        } catch (e: Exception) {
            logger.error(e) { "Control API call failed: $method $path" }
            500 to error(e.message ?: e.toString())
        }
    }

    private fun handle(exchange: HttpExchange) {
        val method = exchange.requestMethod.uppercase()
        val path = exchange.requestURI.path
        val query =
            exchange.requestURI.rawQuery
                ?.split('&')
                ?.mapNotNull {
                    val parts = it.split('=', limit = 2)
                    if (parts.size == 2) {
                        java.net.URLDecoder.decode(parts[0], Charsets.UTF_8) to
                            java.net.URLDecoder.decode(parts[1], Charsets.UTF_8)
                    } else {
                        null
                    }
                }
                ?.toMap()
                .orEmpty()
        val token = exchange.requestHeaders.getFirst(TOKEN_HEADER)
        val body =
            exchange.requestBody.use { input ->
                val bytes = input.readNBytes(MAX_BODY_BYTES + 1)
                if (bytes.size > MAX_BODY_BYTES) {
                    respond(exchange, 413, error("the request is too large"))
                    return
                }
                String(bytes, Charsets.UTF_8)
            }
        val (status, json) = dispatch(method, path, token, body, query)
        respond(exchange, status, json)
    }

    private fun respond(exchange: HttpExchange, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun tokenMatches(token: String?): Boolean =
        token != null && MessageDigest.isEqual(token.toByteArray(Charsets.UTF_8), tokenBytes)

    private fun error(message: String): String =
        mapper.writeValueAsString(mapOf("ok" to false, "error" to message))

    companion object {
        const val TOKEN_HEADER = "X-Admin-Token"
        private const val THREADS = 4
        private const val MAX_BODY_BYTES = 1 shl 20
        val mapper = ObjectMapper()
    }
}
