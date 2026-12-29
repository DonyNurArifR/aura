package com.aura.desktop

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The real network code against a throwaway server on this computer. The product only ever accepts https addresses on GitHub; here the
 * address rules are passed in so the redirect, size and header behaviour can be seen without the internet.
 */
class HttpsNetworkTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val seenHeaders = mutableListOf<Map<String, List<String>>>()
    private val base get() = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/ok") { ex -> seenHeaders += ex.requestHeaders.toMap(); ex.sendResponseHeaders(200, 5); ex.responseBody.use { it.write("hello".toByteArray()) } }
        server.createContext("/big") { ex -> ex.sendResponseHeaders(200, 1000); ex.responseBody.use { it.write(ByteArray(1000)) } }
        server.createContext("/chunked") { ex -> ex.sendResponseHeaders(200, 0); ex.responseBody.use { it.write(ByteArray(1000)) } }
        server.createContext("/to-ok") { ex -> ex.responseHeaders.add("Location", "/ok"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/to-evil") { ex -> ex.responseHeaders.add("Location", "http://evil.example/x"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/loop") { ex -> ex.responseHeaders.add("Location", "/loop"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/missing") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
        server.start()
    }

    @AfterTest fun stop() = server.stop(0)

    private val net = HttpsNetwork("AURA-Desktop/test")
    private fun get(path: String, max: Long = 100, redirectOk: (String) -> Boolean = { it.startsWith("http://127.0.0.1") }): String {
        val out = ByteArrayOutputStream()
        net.fetch(base + path, max, { it.startsWith("http://127.0.0.1") }, redirectOk, out)
        return out.toString()
    }

    @Test fun itSendsTheUserAgentAndNothingElseOfOurs() {
        assertEquals("hello", get("/ok"))
        val h = seenHeaders.single().mapKeys { it.key.lowercase() }
        assertEquals(listOf("AURA-Desktop/test"), h["user-agent"])
        for (name in listOf("cookie", "authorization", "x-aura-id", "referer", "origin")) assertFalse(name in h, "no $name header")
    }

    @Test fun anAllowedRedirectIsFollowedAndAForeignOneIsNot() {
        assertEquals("hello", get("/to-ok"))
        assertFailsWith<UpdateNetworkException> { get("/to-evil") }
    }

    @Test fun aRedirectLoopStops() {
        assertFailsWith<UpdateNetworkException> { get("/loop") }
    }

    @Test fun anAnswerLargerThanAllowedIsRefusedWhetherItAnnouncesItsSizeOrNot() {
        assertFailsWith<UpdateNetworkException> { get("/big") }
        assertFailsWith<UpdateNetworkException> { get("/chunked") }
    }

    @Test fun anAddressThatFailsTheRuleIsNeverRequested() {
        assertFailsWith<UpdateNetworkException> { net.fetch("http://example.com/x", 100, { false }, { false }, ByteArrayOutputStream()) }
    }

    @Test fun aMissingFileIsAStatusNotACrash() {
        val e = assertFailsWith<UpdateNetworkException> { get("/missing") }
        assertEquals(404, e.status)
        assertTrue(e.message!!.contains("404"))
    }
}
