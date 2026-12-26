package com.aura.desktop

import com.aura.core.InstallState
import com.aura.core.ToolResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Downloads the search model and finds a note by meaning on this computer's own engine. Slow and needs the network, so it only
 * runs with `-Pintegration=<folder>`. The folder is where the model goes; delete it afterwards.
 */
class SearchIntegrationTest {
    @Test
    fun aNoteIsFoundByMeaningNotWords() = runBlocking {
        val folder = System.getProperty("aura.integration")
        assumeTrue(folder != null, "Run with -Pintegration=<folder> to download the search model.")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val aura = assemble(File(folder), scope)
        val store = aura.store

        store.install("embeddinggemma-2-740m")
        withTimeout(900_000) { while (store.state.value.installs["embeddinggemma-2-740m"] != InstallState.Installed) delay(500) }

        store.notes.create("Trip", "My flight to Tokyo leaves at 9am on Friday.")
        store.notes.create("Groceries", "Buy oat milk, eggs and bread.")
        store.notes.create("Rent", "The rent is due on the first of every month.")

        val tool = knowledgeTool(store)
        val found = tool.execute(mapOf("query" to "when do I fly"))
        println("Search said: " + (found as ToolResult.Success).summary)
        assertTrue(!found.summary.startsWith("(word match)"), "should have used the embedding model")
        assertTrue(found.summary.lines().first().contains("Tokyo"), found.summary)

        val unrelated = tool.execute(mapOf("query" to "quantum chromodynamics lecture"))
        println("Unrelated said: " + (unrelated as ToolResult.Success).summary)
        assertEquals("No matching notes or saved facts.", unrelated.summary)
        store.close()
    }
}
