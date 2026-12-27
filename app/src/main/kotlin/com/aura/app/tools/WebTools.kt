package com.aura.app.tools

import com.aura.core.Tool
import com.aura.core.WebHit
import com.aura.core.WebPage
import com.aura.core.WebResult
import com.aura.core.WebSearchAddress
import com.aura.core.WebSource
import com.aura.core.WebText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** What one native fetch came back with. [plan] is "use_http", "needs_browser", "skip", "stop" or "error". */
class NativeFetch(val plan: String, val detail: String, val status: Int, val finalUrl: String, val body: String?)

/** The native side of the web tools, as the bridge exposes it. A fake stands in for it in unit tests. */
interface WebNative {
    /** One request with every guard on. Never throws: a failure is a [NativeFetch] with plan "error". */
    fun fetch(url: String, accept: String, maxBodyBytes: Long): NativeFetch
    /** The page's JSON {"fields":{"title":..,"blocks":[..]}}, or null when it could not be read. */
    fun extract(url: String, html: String): String?
}

/** libaura_web.so, a thin layer over libmarauders_ffi.so (the Rust core of the marauders-scrape library). */
internal object MaraudersNative : WebNative {
    private val loaded: Boolean by lazy { runCatching { System.loadLibrary("aura_web") }.isSuccess }

    // Strings cross as UTF-8 bytes. fetch: [plan, detail, status, kind, finalUrl, body or null]. extractText: ["1" or "0", json or message].
    private external fun fetch(url: ByteArray, accept: ByteArray, maxBodyBytes: Long): Array<ByteArray?>?
    private external fun extractText(url: ByteArray, html: ByteArray): Array<ByteArray?>?

    private fun ByteArray?.text() = this?.toString(Charsets.UTF_8).orEmpty()

    override fun fetch(url: String, accept: String, maxBodyBytes: Long): NativeFetch {
        if (!loaded) return NativeFetch("error", "The web library is not available in this build.", 0, "", null)
        val out = runCatching { fetch(url.toByteArray(), accept.toByteArray(), maxBodyBytes) }.getOrNull()
            ?: return NativeFetch("error", "The web library did not answer.", 0, "", null)
        return NativeFetch(out[0].text(), out[1].text(), out[2].text().toIntOrNull() ?: 0, out[4].text(), out[5]?.text())
    }

    override fun extract(url: String, html: String): String? {
        if (!loaded) return null
        val out = runCatching { extractText(url.toByteArray(), html.toByteArray()) }.getOrNull() ?: return null
        return if (out[0].text() == "1") out[1].text() else null
    }
}

/**
 * Web search and page reading on the phone, through the marauders C ABI. The search address is the user's own (a SearXNG-compatible
 * JSON endpoint); nothing else is ever contacted unless the user approved a read of a page that search returned. Requests run off the
 * main thread, one at a time, at least [MIN_GAP_MS] apart per host.
 */
class MaraudersWebSource(
    private val searchAddress: () -> String,
    private val native: WebNative = MaraudersNative,
    private val now: () -> Long = System::nanoTime,
    private val wait: suspend (Long) -> Unit = { delay(it) },
) : WebSource {
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val one = Mutex()
    private val lastRequest = HashMap<String, Long>()

    override fun searchHost(): String? = WebSearchAddress.host(searchAddress())

    override suspend fun search(query: String): WebResult<List<WebHit>> {
        val address = searchAddress()
        if (WebSearchAddress.host(address) == null) return WebResult.Failed("Web search is not configured.")
        val url = WebSearchAddress.fill(address, query)
        val fetched = request(url, "application/json", MAX_JSON_BYTES)
        stop(fetched)?.let { return it }
        val body = fetched.body ?: return WebResult.Failed("The search address returned nothing.")
        return parseHits(body)?.let { WebResult.Found(it) } ?: WebResult.Failed("The search address did not answer with the expected JSON.")
    }

    override suspend fun readPage(url: String): WebResult<WebPage> {
        val fetched = request(url, "text/html,application/xhtml+xml;q=0.9", MAX_PAGE_BYTES)
        stop(fetched)?.let { return it }
        val html = fetched.body ?: return WebResult.Failed("The page returned nothing.")
        val json = native.extract(fetched.finalUrl.ifEmpty { url }, html) ?: return WebResult.Failed("The page could not be read.")
        return parsePage(json, fetched.finalUrl.takeIf { it != url }.orEmpty()) ?: WebResult.Failed("The page had no readable text.")
    }

    /** A stop, a skip, an error or a bad status as the result to hand back, or null when [fetched] has a usable body. */
    private fun stop(fetched: NativeFetch): WebResult<Nothing>? = when {
        fetched.plan == "stop" -> WebResult.Stopped(fetched.detail.ifEmpty { "unknown" })
        fetched.plan == "needs_browser" -> WebResult.Stopped("needs_browser")
        fetched.plan == "skip" -> WebResult.Failed("That address does not hold text AURA can read.")
        fetched.plan == "error" -> WebResult.Failed(WebText.line(fetched.detail.ifEmpty { "The request failed." }, 200))
        fetched.status !in 200..299 -> WebResult.Failed("The site answered with status ${fetched.status}.")
        else -> null
    }

    /** One request off the main thread. Cancelling the caller stops the wait; a request already in flight ends by its own timeout. */
    private suspend fun request(url: String, accept: String, maxBytes: Long): NativeFetch {
        val host = WebText.hostOf(url).orEmpty()
        val pending = io.async {
            one.withLock {
                val gap = lastRequest[host]?.let { MIN_GAP_MS - (now() - it) / 1_000_000 } ?: 0
                if (gap > 0) wait(gap)
                try {
                    native.fetch(url, accept, maxBytes)
                } finally {
                    lastRequest[host] = now()
                }
            }
        }
        return pending.await()
    }

    companion object {
        /** The library spaces requests to one host by a second too; this keeps the promise even if a call is made on a fresh config. */
        const val MIN_GAP_MS = 1_000L
        private const val MAX_JSON_BYTES = 1L shl 20
        private const val MAX_PAGE_BYTES = 2L shl 20
        private const val MAX_HITS = 20

        /** SearXNG's format: {"results":[{"title":..,"url":..,"content":..}]}. Null when [body] is not that. */
        internal fun parseHits(body: String): List<WebHit>? = runCatching {
            val results = JSONObject(body).optJSONArray("results") ?: return null
            (0 until minOf(results.length(), MAX_HITS)).mapNotNull { i ->
                val hit = results.optJSONObject(i) ?: return@mapNotNull null
                val url = hit.optString("url", "")
                if (url.isEmpty()) null else WebHit(hit.optString("title", ""), url, hit.optString("content", ""))
            }
        }.getOrNull()

        /** The title and readable blocks the bridge extracted. Null when there is no text. */
        internal fun parsePage(json: String, finalUrl: String): WebResult<WebPage>? = runCatching {
            val fields = JSONObject(json).optJSONObject("fields") ?: return null
            val blocks: JSONArray = fields.optJSONArray("blocks") ?: JSONArray()
            val text = (0 until blocks.length()).map { blocks.optString(it, "") }.filter { it.isNotBlank() }.joinToString("\n\n")
            if (text.isBlank()) null else WebResult.Found(WebPage(fields.optString("title", ""), text, finalUrl))
        }.getOrNull()
    }
}

/** The web tools for the live build, reading the search address from settings each time. */
fun liveWebTools(searchAddress: () -> String): List<Tool> = com.aura.core.webTools(MaraudersWebSource(searchAddress))
