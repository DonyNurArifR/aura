package com.aura.app

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.app.live.CharmsVectorStore
import com.aura.core.Embedder
import com.aura.core.Passage
import com.aura.core.SemanticIndex
import com.aura.core.VectorStoreChecks
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs the shared vector store checks against the real Charms library on a device (Android 13 or newer). */
@RunWith(AndroidJUnit4::class)
class CharmsVectorStoreTest {
    private val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "charms-test")
    private val opened = mutableListOf<CharmsVectorStore>()

    @Before fun setUp() {
        assumeTrue("Charms needs Android 13", Build.VERSION.SDK_INT >= 33)
        root.deleteRecursively()
    }

    @After fun tearDown() {
        opened.forEach { it.close() }
        root.deleteRecursively()
    }

    private fun open(name: String) = CharmsVectorStore(File(root, name)).also { opened += it }

    @Test fun passesTheSharedStoreChecks() {
        val failures = mutableListOf<String>()
        for (check in VectorStoreChecks.all) {
            runCatching { runBlocking { check.run(::open) } }.onFailure { failures += "${check.name}: $it" }
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
    }

    /** Eight dimensions: how much the text is about flying, food, money; the rest is a small constant. */
    private class Topics(override val modelId: String = "topics-1") : Embedder {
        var calls = 0
        override suspend fun embed(text: String, query: Boolean): FloatArray {
            calls++
            val v = FloatArray(8) { 0.05f }
            if ("flight" in text || "plane" in text) v[0] = 1f
            if ("rice" in text) v[1] = 1f
            if ("rent" in text) v[2] = 1f
            val n = kotlin.math.sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
            return FloatArray(8) { v[it] / n }
        }
    }

    private val docs = listOf(
        Passage("note:1", "Dinner", "buy rice and beans"),
        Passage("note:2", "Trip", "flight at 06:40"),
        Passage("note:3", "Home", "rent is due on the 1st"),
    )

    @Test fun semanticIndexWorksOnCharmsFromSyncToRemovalAndModelChange() = runBlocking {
        val store = open("index")
        val embedder = Topics()
        val index = SemanticIndex(store, embedder)
        check(index.search("when does the plane leave", docs, 1).single().passage.id == "note:2") { "flight should win" }
        check(index.search("how much rent", docs, 1).single().passage.id == "note:3") { "rent should win" }
        val calls = embedder.calls
        index.search("plane", docs, 1)
        check(embedder.calls == calls + 1) { "unchanged passages were embedded again" }
        // A removed passage can no longer be returned.
        check(index.search("plane", docs.filter { it.id != "note:2" }, 3).none { it.passage.id == "note:2" }) { "removed passage came back" }
        // The folder holds no passage text.
        val raw = root.walkTopDown().filter { it.isFile }.joinToString("") { runCatching { String(it.readBytes(), Charsets.ISO_8859_1) }.getOrDefault("") }
        check("flight" !in raw && "rice" !in raw && "rent is due" !in raw) { "passage text found on disk" }
        // A different embedding model empties the index.
        val other = Topics("topics-2")
        SemanticIndex(store, other).search("plane", docs, 1)
        check(other.calls == docs.size + 1) { "index was not rebuilt for the new model: ${other.calls}" }
    }
}
