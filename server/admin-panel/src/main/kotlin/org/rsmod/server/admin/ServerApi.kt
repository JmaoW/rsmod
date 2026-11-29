package org.rsmod.server.admin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** A refused or failed panel action; [message] is shown on the page. */
class PanelException(override val message: String, val status: Int = 400) :
    RuntimeException(message)

/**
 * Talks to the control API inside the running server (`AdminApiScript` in the isle-of-souls
 * module): 127.0.0.1 only, with the token the panel gave the server when it started it.
 */
class ServerApi(private val port: Int, private val token: String) {
    private val client =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build()

    fun get(path: String, timeoutSeconds: Long = 20): JsonNode =
        send("GET", path, null, timeoutSeconds)

    fun post(path: String, body: Any? = null, timeoutSeconds: Long = 25): JsonNode =
        send("POST", path, body, timeoutSeconds)

    private fun send(method: String, path: String, body: Any?, timeoutSeconds: Long): JsonNode {
        val json = if (body == null) "" else mapper.writeValueAsString(body)
        val request =
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path"))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("X-Admin-Token", token)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json))
                .build()
        val response =
            try {
                client.send(request, HttpResponse.BodyHandlers.ofString())
            } catch (e: java.net.ConnectException) {
                throw PanelException(
                    "the server's control API is not answering (is the server up?)",
                    503,
                )
            } catch (e: java.net.http.HttpTimeoutException) {
                throw PanelException(
                    "the server did not answer in time (it may be busy or stuck)",
                    504,
                )
            } catch (e: java.io.IOException) {
                throw PanelException("could not reach the server: ${e.message}", 503)
            }
        val node =
            try {
                mapper.readTree(response.body())
            } catch (_: Exception) {
                throw PanelException("the server sent an answer the panel could not read", 502)
            }
        if (node?.get("ok")?.asBoolean() != true) {
            val error = node?.get("error")?.asText() ?: "the server refused the request"
            throw PanelException(error, response.statusCode().takeIf { it >= 400 } ?: 400)
        }
        return node.get("data")
    }

    private companion object {
        val mapper = ObjectMapper()
    }
}
