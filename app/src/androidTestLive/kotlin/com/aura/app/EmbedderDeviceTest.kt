package com.aura.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.app.llm.LiteRtEmbedder
import com.aura.core.Passage
import com.aura.core.SemanticIndex
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Needs the embedding model pushed to the device; skipped otherwise. Not part of the normal test run. */
@RunWith(AndroidJUnit4::class)
class EmbedderDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val modelFile = File("/data/local/tmp/aura/embed.litertlm")
    private val cacheFile = File(context.cacheDir, "embedder-test-index.txt")
    private var embedder: LiteRtEmbedder? = null

    @Before
    fun setUp() {
        assumeTrue("Embedding model not pushed to /data/local/tmp/aura", modelFile.isFile)
        cacheFile.delete()
    }

    @After
    fun tearDown() {
        embedder?.close()
        embedder = null
        cacheFile.delete()
    }

    @Test
    fun flightQueryRanksFlightAboveRecipe() = runBlocking {
        val loaded = LiteRtEmbedder(modelFile.path, context.cacheDir.path)
        embedder = loaded
        val passages = listOf(
            Passage("recipe", "Recipe", "Simmer the tomatoes with garlic and basil for twenty minutes, then add the pasta."),
            Passage("flight", "Flight", "Your flight BA 117 to Lisbon departs Heathrow at 08:40 from terminal 5."),
        )

        val hits = SemanticIndex(cacheFile, loaded).search("when does my plane leave for the airport", passages, limit = 2)

        assertEquals("flight", hits.first().passage.id)
    }

    @Test
    fun flightQueryRanksFlightAboveRecipeOnCharms() = runBlocking {
        assumeTrue("Charms needs Android 13", android.os.Build.VERSION.SDK_INT >= 33)
        val dir = File(context.cacheDir, "charms-e2e").apply { deleteRecursively() }
        val store = com.aura.app.live.CharmsVectorStore(dir)
        try {
            val loaded = LiteRtEmbedder(modelFile.path, context.cacheDir.path, "embeddinggemma-2-740m")
            embedder = loaded
            val passages = listOf(
                Passage("recipe", "Recipe", "Simmer the tomatoes with garlic and basil for twenty minutes, then add the pasta."),
                Passage("flight", "Flight", "Your flight BA 117 to Lisbon departs Heathrow at 08:40 from terminal 5."),
                Passage("rent", "Home", "The rent of 1,200 euros is due on the first of every month."),
            )
            val index = SemanticIndex(store, loaded)
            assertEquals("flight", index.search("when does my plane leave for the airport", passages, limit = 3).first().passage.id)
            assertEquals("recipe", index.search("how long do I cook the sauce", passages, limit = 3).first().passage.id)
            assertEquals("rent", index.search("how much do I pay for my apartment", passages, limit = 3).first().passage.id)
        } finally {
            store.close()
            dir.deleteRecursively()
        }
    }
}
