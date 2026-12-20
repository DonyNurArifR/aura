package com.aura.app.llm

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.core.ModelChat
import com.aura.core.ModelOutput
import com.aura.core.ProposedCall
import com.aura.core.ToolCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Real inference. Skipped unless a model file has been pushed to the device:
 * adb push gemma-4-E2B-it.litertlm /data/local/tmp/aura/model.litertlm
 */
class ModelToolCallTest {
    private val model = File("/data/local/tmp/aura/model.litertlm")

    private fun run(flow: Flow<ModelOutput>): Pair<String, List<ProposedCall>> = runBlocking {
        val out = flow.toList()
        val text = out.filterIsInstance<ModelOutput.Text>().joinToString("") { it.chunk }
        val calls = out.filterIsInstance<ModelOutput.ToolRequest>().flatMap { it.calls }
        Log.i("AuraSpike", "text=$text calls=$calls")
        text to calls
    }

    @Test fun modelProposesAToolAndUsesItsResult() {
        assumeTrue("no model on device", model.canRead())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = LiteRtEngine(context.cacheDir.path)
        var t = System.currentTimeMillis()
        runBlocking { engine.load(model.path) }
        Log.i("AuraSpike", "load ms=${System.currentTimeMillis() - t}")

        val tools = listOf("calendar.get_events", "contacts.search", "notes.search").map { ToolCatalog.byName(it)!! }
        val chat: ModelChat = engine.startChat(
            "You are AURA, an assistant on the user's phone. Today is Sunday 2026-12-20. Use the tools to answer.",
            tools,
            temperature = 0.1f,
        )
        t = System.currentTimeMillis()
        val (_, calls) = run(chat.send("What is on my calendar tomorrow?"))
        Log.i("AuraSpike", "first turn ms=${System.currentTimeMillis() - t}")
        assertEquals("calendar.get_events", calls.single().tool)
        assertTrue(calls.single().args.getValue("from").contains("2026-12-21"))

        val (answer, _) = run(chat.sendToolResults(listOf("calendar.get_events" to "09:30 stand-up; 13:00 design review")))
        assertTrue(answer, answer.contains("stand-up", ignoreCase = true))
        chat.close()
        engine.close()
    }
}
