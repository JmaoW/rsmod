package org.rsmod.content.areas.misc.isleofsouls.admin

import com.fasterxml.jackson.databind.ObjectMapper
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.atomic.AtomicLong
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.map.CoordGrid

class AdminApiTest {
    private val token = "t".repeat(40)
    private val mapper = ObjectMapper()

    private fun server(): AdminHttpServer {
        val http = AdminHttpServer(AdminApiConfig(port = 1, token = token))
        http.get("/hello") { mapOf("hi" to true) }
        http.post("/echo") { req -> req.text("name") }
        http.post("/refuse") { throw AdminApiException(409, "not now") }
        http.post("/boom") { error("broken") }
        return http
    }

    @Test
    fun `calls without the right token are refused`() {
        val http = server()
        assertEquals(401, http.dispatch("GET", "/hello", null, null).first)
        assertEquals(401, http.dispatch("GET", "/hello", "wrong", null).first)
        assertEquals(200, http.dispatch("GET", "/hello", token, null).first)
    }

    @Test
    fun `answers are wrapped, and failures carry their reason`() {
        val http = server()
        val (status, body) = http.dispatch("POST", "/echo", token, """{"name":"  bob "}""")
        assertEquals(200, status)
        assertEquals("bob", mapper.readTree(body).get("data").asText())

        val missing = http.dispatch("POST", "/echo", token, "{}")
        assertEquals(400, missing.first)
        assertTrue(mapper.readTree(missing.second).get("error").asText().contains("name"))

        assertEquals(409, http.dispatch("POST", "/refuse", token, null).first)
        assertEquals(500, http.dispatch("POST", "/boom", token, null).first)
        assertEquals(400, http.dispatch("POST", "/echo", token, "{not json").first)
        assertEquals(404, http.dispatch("GET", "/nothing", token, null).first)
        assertEquals(404, http.dispatch("GET", "/echo", token, null).first)
    }

    @Test
    fun `the server listens on loopback and checks the token header`() {
        val port = ServerSocket(0).use { it.localPort }
        val http = AdminHttpServer(AdminApiConfig(port, token))
        http.get("/hello") { "hi" }
        http.start()
        try {
            val client = HttpClient.newHttpClient()
            fun call(withToken: Boolean): HttpResponse<String> {
                val builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/hello"))
                if (withToken) builder.header(AdminHttpServer.TOKEN_HEADER, token)
                return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString())
            }
            assertEquals(401, call(withToken = false).statusCode())
            val ok = call(withToken = true)
            assertEquals(200, ok.statusCode())
            assertEquals("hi", mapper.readTree(ok.body()).get("data").asText())
        } finally {
            http.stop()
        }
    }

    @Test
    fun `queued work runs when the game thread drains, and errors come back`() {
        val queue = GameThreadQueue()
        val future = queue.submit { 1 + 1 }
        val failing = queue.submit<Int> { throw IllegalArgumentException("bad input") }
        assertTrue(!future.isDone)
        queue.drain()
        assertEquals(2, GameThreadQueue.await(future, 100))
        val error =
            assertThrows(AdminApiException::class.java) { GameThreadQueue.await(failing, 100) }
        assertEquals(400, error.status)
        assertEquals("bad input", error.message)
    }

    @Test
    fun `a game thread that never drains times out`() {
        val queue = GameThreadQueue()
        val error =
            assertThrows(AdminApiException::class.java) { queue.call(timeoutMillis = 50) { 1 } }
        assertEquals(503, error.status)
    }

    @Test
    fun `tick stats average the recent cycles and count slow ones`() {
        val clock = AtomicLong(0)
        val stats = ServerStats { clock.get() }
        assertNull(stats.millisSinceLastCycle())
        fun cycle(millis: Long) {
            stats.cycleStarted()
            clock.addAndGet(millis * 1_000_000)
            stats.cycleEnded(players = 3)
        }
        cycle(10)
        cycle(30)
        cycle(700)
        assertEquals(3, stats.cycles)
        assertEquals(1, stats.overruns)
        assertEquals(3, stats.playersOnline)
        assertEquals(246.66, stats.tickTimes().averageMillis, 0.01)
        assertEquals(700.0, stats.tickTimes().maxMillis, 0.001)
        clock.addAndGet(2_000_000_000)
        assertEquals(2000L, stats.millisSinceLastCycle())
    }

    @Test
    fun `the API is off unless the panel set a port and a long enough token`() {
        assertNull(AdminApiConfig.fromEnv(emptyMap()))
        assertNull(AdminApiConfig.fromEnv(mapOf(AdminApiConfig.PORT_ENV to "43610")))
        assertNull(
            AdminApiConfig.fromEnv(
                mapOf(AdminApiConfig.PORT_ENV to "43610", AdminApiConfig.TOKEN_ENV to "short")
            )
        )
        val config =
            AdminApiConfig.fromEnv(
                mapOf(AdminApiConfig.PORT_ENV to "43610", AdminApiConfig.TOKEN_ENV to token)
            )
        assertEquals(43610, config?.port)
        assertTrue("t".repeat(10) !in config.toString())
    }

    @Test
    fun `realm coordinates read and write in the database's format`() {
        val coords = RealmRows.parseCoord("0_50_50_21_18")
        assertEquals(CoordGrid(0, 50, 50, 21, 18), coords)
        assertEquals("0_50_50_21_18", RealmRows.coordText(coords))
        assertThrows(IllegalArgumentException::class.java) { RealmRows.parseCoord("0_50_50") }
    }

    @Test
    fun `broadcast text loses chat tags and countdowns read naturally`() {
        assertEquals("hi col=ff0000there", AdminActions.plain(" hi <col=ff0000>there "))
        assertEquals("5 minutes", AdminActions.describeSeconds(300))
        assertEquals("1 minute", AdminActions.describeSeconds(60))
        assertEquals("30 seconds", AdminActions.describeSeconds(30))
        assertEquals("1m 30s", AdminActions.describeSeconds(90))
    }
}
