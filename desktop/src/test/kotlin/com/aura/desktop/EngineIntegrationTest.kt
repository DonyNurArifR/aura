package com.aura.desktop

import com.aura.core.InstallState
import com.aura.core.Role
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
 * Downloads the smallest model and chats with it on this computer's own engine. Slow and needs the network, so it only runs
 * with `-Pintegration=<folder>`. The folder is where the model goes; delete it afterwards.
 */
class EngineIntegrationTest {
    @Test
    fun aDownloadedModelLoadsAndAnswersOnThisComputer() = runBlocking {
        val folder = System.getProperty("aura.integration")
        assumeTrue(folder != null, "Run with -Pintegration=<folder> to download a model and chat with it.")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val aura = assemble(File(folder), scope)
        val store = aura.store

        store.install("smollm2-360m")
        withTimeout(900_000) { while (store.state.value.installs["smollm2-360m"] != InstallState.Installed) delay(500) }
        withTimeout(300_000) { while (store.state.value.activeModelId != "smollm2-360m" || store.state.value.modelStatus != null) delay(500) }

        aura.repository.session.send("Say hello in one short sentence.")
        withTimeout(300_000) {
            while (aura.repository.session.state.value.let { it.activeTask != null || it.messages.none { m -> m.role == Role.AGENT } }) delay(500)
        }
        val reply = aura.repository.session.state.value.messages.last { it.role == Role.AGENT }.text
        println("Model said: $reply")
        assertTrue(reply.isNotBlank())
        assertEquals(null, store.state.value.modelStatus)
        store.close()
    }
}
