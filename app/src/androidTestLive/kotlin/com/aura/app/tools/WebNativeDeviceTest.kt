package com.aura.app.tools

import com.aura.core.WebResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The web tools' native code on a real Android runtime: the two libraries load, the JNI bridge answers, and the library's own
 * guards refuse private addresses. Nothing here sends a request to the public internet: every address below is refused before a
 * connection is made, and the page text is a fixture.
 */
class WebNativeDeviceTest {
    @Test fun private_and_local_addresses_are_refused_by_the_library() {
        val refused = listOf(
            "http://127.0.0.1:1/", "http://[::1]/", "http://10.0.0.1/", "http://192.168.1.1/", "http://172.16.0.1/",
            "http://169.254.169.254/latest/meta-data/", "http://localhost/", "http://0.0.0.0/",
        )
        for (url in refused) {
            val out = MaraudersNative.fetch(url, "text/html", 100_000)
            assertEquals("$url: ${out.plan} ${out.detail}", "stop", out.plan)
            assertEquals(url, "ssrf_blocked", out.detail)
            assertEquals(url, null, out.body)
        }
    }

    @Test fun anything_but_http_or_https_is_an_error_and_not_a_request() {
        for (url in listOf("file:///data/data/com.aura.app/files/state.json", "ftp://example.com/", "content://contacts/people", "")) {
            assertEquals(url, "error", MaraudersNative.fetch(url, "text/html", 100_000).plan)
        }
    }

    @Test fun a_page_is_read_as_title_and_paragraphs_without_scripts_or_menus() {
        val html = "<html><head><title>Fixture \u00e9 \uD83D\uDE00</title><script>var s='SCRIPT_TEXT'</script></head><body>" +
            "<nav><ul><li>MENU_ITEM</li></ul></nav><h1>Headline</h1><p>First paragraph.</p><p>Second \u00e9 paragraph.</p></body></html>"
        val json = MaraudersNative.extract("https://example.com/story", html)
        assertNotNull(json)
        val page = MaraudersWebSource.parsePage(json!!, "") as WebResult.Found
        assertEquals("Fixture \u00e9 \uD83D\uDE00", page.value.title)
        assertEquals("Headline\n\nFirst paragraph.\n\nSecond \u00e9 paragraph.", page.value.text)
        assertFalse("SCRIPT_TEXT" in json || "MENU_ITEM" in json)
    }

    @Test fun the_source_returns_a_stop_for_a_private_page_address() = runBlocking {
        val source = MaraudersWebSource({ "https://search.example.org/search?q={query}" })
        val result = source.readPage("http://169.254.169.254/latest/meta-data/")
        assertTrue(result.toString(), result is WebResult.Stopped && result.reason == "ssrf_blocked")
    }
}
