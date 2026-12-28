package com.aura.app.tools

import com.aura.core.ToolResult
import com.aura.core.WebReadPageTool
import com.aura.core.WebResult
import com.aura.core.WebSearchTool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A bridge that never reaches the library or a network: it answers from a table and records what it was asked. */
private class FakeNative(private val answers: (String) -> NativeFetch, private val extracted: String? = null) : WebNative {
    val fetched = mutableListOf<Triple<String, String, Long>>()
    override fun fetch(url: String, accept: String, maxBodyBytes: Long): NativeFetch { fetched += Triple(url, accept, maxBodyBytes); return answers(url) }
    override fun extract(url: String, html: String): String? = extracted
}

private fun ok(body: String, status: Int = 200, finalUrl: String = "") = NativeFetch("use_http", "", status, finalUrl, body)
private fun stop(reason: String) = NativeFetch("stop", reason, 0, "", null)

private const val ADDRESS = "https://search.example.org/search?q={query}&format=json"
private const val RESULTS = """{"results":[
  {"title":"First","url":"https://a.example.com/one","content":"About one"},
  {"title":"No address","content":"dropped"},
  {"title":"Second","url":"https://b.example.org/two","content":"About two"}]}"""

class MaraudersWebSourceTest {
    private fun source(native: WebNative, address: String = ADDRESS, now: () -> Long = System::nanoTime, wait: suspend (Long) -> Unit = {}) =
        MaraudersWebSource({ address }, native, now, wait)

    @Test fun searchSendsTheEncodedQueryToTheConfiguredAddressOnlyAndAsksForJson() = runBlocking {
        val native = FakeNative({ ok(RESULTS) })
        val found = source(native).search("cats & dogs") as WebResult.Found
        assertEquals(
            listOf(Triple("https://search.example.org/search?q=cats%20%26%20dogs&format=json", "application/json", 1L shl 20)),
            native.fetched,
        )
        assertEquals(listOf("First", "Second"), found.value.map { it.title })
        assertEquals("https://b.example.org/two", found.value[1].url)
    }

    @Test fun withoutAUsableAddressNothingIsFetched() = runBlocking {
        for (address in listOf("", "http://search.example.org/?q={query}", "https://search.example.org/")) {
            val native = FakeNative({ ok(RESULTS) })
            assertTrue(source(native, address).search("x") is WebResult.Failed)
            assertNull(source(native, address).searchHost())
            assertTrue(native.fetched.isEmpty())
        }
    }

    @Test fun aStopIsPassedOnAsAStopWithItsReason() = runBlocking {
        for (reason in listOf("robots_disallowed", "login_wall", "forbidden", "challenge", "ssrf_blocked", "rate_limited")) {
            val native = FakeNative({ stop(reason) })
            assertEquals(WebResult.Stopped(reason), source(native).readPage("https://a.example.com/one"))
            assertEquals("a stop is not retried another way", 1, native.fetched.size)
        }
        assertEquals(WebResult.Stopped("needs_browser"), source(FakeNative({ NativeFetch("needs_browser", "", 200, "", "<html>") })).readPage("https://a.example.com/"))
    }

    @Test fun errorsAndBadStatusesAreFailuresNotSuccesses() = runBlocking {
        assertTrue(source(FakeNative({ NativeFetch("error", "connection refused", 0, "", null) })).readPage("https://a.example.com/") is WebResult.Failed)
        assertTrue(source(FakeNative({ ok("<p>x</p>", status = 404) })).readPage("https://a.example.com/") is WebResult.Failed)
        assertTrue(source(FakeNative({ ok("not json") })).search("x") is WebResult.Failed)
        assertTrue(source(FakeNative({ NativeFetch("skip", "", 200, "", null) })).search("x") is WebResult.Failed)
    }

    @Test fun aPageIsReadAsTitleAndBlocksAndNeverFetchedTwiceForTheText() = runBlocking {
        val json = """{"url":"https://a.example.com/one","fields":{"title":"Story","blocks":["Headline","First.","","Second."]}}"""
        val native = FakeNative({ ok("<html>", finalUrl = "https://a.example.com/one") }, json)
        val page = (source(native).readPage("https://a.example.com/one") as WebResult.Found).value
        assertEquals("Story", page.title)
        assertEquals("Headline\n\nFirst.\n\nSecond.", page.text)
        assertEquals(1, native.fetched.size)
        assertEquals(2L shl 20, native.fetched.single().third)
        assertEquals("", page.finalUrl)
    }

    @Test fun aRedirectIsReportedWithItsFinalAddress() = runBlocking {
        val json = """{"fields":{"title":"T","blocks":["Text."]}}"""
        val native = FakeNative({ ok("<html>", finalUrl = "https://other.example.net/moved") }, json)
        val page = (source(native).readPage("https://a.example.com/one") as WebResult.Found).value
        assertEquals("https://other.example.net/moved", page.finalUrl)
    }

    @Test fun aPageWithNoTextIsAFailure() = runBlocking {
        val native = FakeNative({ ok("<html>") }, """{"fields":{"title":"T","blocks":[]}}""")
        assertTrue(source(native).readPage("https://a.example.com/") is WebResult.Failed)
        assertTrue(source(FakeNative({ ok("<html>") }, null)).readPage("https://a.example.com/") is WebResult.Failed)
    }

    @Test fun requestsToOneHostAreSpacedAndOtherHostsAreNot() = runBlocking {
        var clock = 0L
        val waits = mutableListOf<Long>()
        val s = source(FakeNative({ ok(RESULTS) }), now = { clock }, wait = { waits += it; clock += it * 1_000_000 })
        s.search("one"); clock += 100_000_000   // 100 ms later, same host
        s.search("two")
        assertEquals(listOf(900L), waits)
        waits.clear()
        s.readPage("https://elsewhere.example.com/x")  // another host: no wait
        assertTrue(waits.isEmpty())
    }

    @Test fun theToolsReportSuccessOnlyForAFoundResultAndSayWhenAStopHappened() = runBlocking {
        val good = source(FakeNative({ ok(RESULTS) }))
        val searched = WebSearchTool(good).execute(mapOf("query" to "cats")) as ToolResult.Success
        assertTrue("url: https://a.example.com/one" in searched.summary)
        val blocked = WebReadPageTool(source(FakeNative({ stop("robots_disallowed") }))).execute(mapOf("url" to "https://a.example.com/one"))
        assertTrue(blocked is ToolResult.Failure && "robots_disallowed" in blocked.message)
    }

    @Test fun parseHitsRejectsWhatIsNotSearxngJson() {
        assertNull(MaraudersWebSource.parseHits("<html>"))
        assertNull(MaraudersWebSource.parseHits("""{"nope":[]}"""))
        assertEquals(0, MaraudersWebSource.parseHits("""{"results":[]}""")!!.size)
    }
}
