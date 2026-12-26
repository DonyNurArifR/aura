package com.aura.core

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VoiceStoreTest {
    private val bodies = mapOf("a" to ByteArray(100_000) { 1 }, "b" to ByteArray(50_000) { 2 })
    private lateinit var server: HttpServer
    private lateinit var dir: File

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @BeforeTest fun start() {
        dir = Files.createTempDirectory("voice").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        for ((name, body) in bodies) server.createContext("/$name") { ex ->
            ex.sendResponseHeaders(200, body.size.toLong()); ex.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @AfterTest fun stop() { server.stop(0); dir.deleteRecursively() }

    private fun model(badSecondHash: Boolean = false): VoiceModel {
        val base = "http://127.0.0.1:${server.address.port}"
        return VoiceModel(
            "t", "Test", VoiceKind.LISTEN, "en", "MIT", "",
            listOf(
                VoiceFile("one", ModelArtifact("$base/a", sha(bodies.getValue("a")), 100_000, "t-a")),
                VoiceFile("two", ModelArtifact("$base/b", if (badSecondHash) "0".repeat(64) else sha(bodies.getValue("b")), 50_000, "t-b")),
            ),
        )
    }

    @Test fun installsEveryFileAndReportsProgressOverTheWholeModel() {
        val voice = VoiceStore(ModelStore(dir)); val m = model()
        val states = runBlocking { voice.install(m).toList() }
        assertEquals(InstallState.Installed, states.last())
        assertTrue(voice.isInstalled(m))
        val progress = states.filterIsInstance<InstallState.Downloading>().map { it.progress }
        assertEquals(progress.sorted(), progress)
        assertTrue(progress.all { it in 0f..1f })
        assertTrue(File(voice.path(m, "two")).isFile)
    }

    @Test fun aSwappedFileFailsTheCheckAndIsRemovedBeforeLoading() {
        val voice = VoiceStore(ModelStore(dir)); val m = model()
        runBlocking { voice.install(m).toList() }
        assertTrue(runBlocking { voice.check(m) })
        // Same size, different content, as an attacker with write access to the folder would leave it.
        File(voice.path(m, "one")).writeBytes(ByteArray(100_000) { 9 })
        assertFalse(runBlocking { voice.check(m) })
        assertFalse(voice.isInstalled(m))
    }

    @Test fun aWrongFileStopsTheInstallAndTheModelCountsAsNotInstalled() {
        val voice = VoiceStore(ModelStore(dir)); val m = model(badSecondHash = true)
        val states = runBlocking { voice.install(m).toList() }
        assertIs<InstallState.Failed>(states.last())
        assertFalse(voice.isInstalled(m))
        assertFalse(File(voice.path(m, "two")).exists())
    }

    @Test fun removingTakesAwayEveryFile() {
        val voice = VoiceStore(ModelStore(dir)); val m = model()
        runBlocking { voice.install(m).toList() }
        voice.remove(m)
        assertFalse(voice.isInstalled(m))
        assertEquals(0, dir.listFiles().orEmpty().size)
    }

    @Test fun theCatalogOnlyListsPinnedHttpsFilesWithOpenLicences() {
        for (m in VoiceCatalog.entries) {
            assertTrue(m.license in setOf("MIT", "Apache-2.0"), m.id)
            for (f in m.files) {
                assertTrue(f.artifact.url.startsWith("https://huggingface.co/"), f.artifact.url)
                assertTrue(Regex("[0-9a-f]{40}").containsMatchIn(f.artifact.url), "pinned to a commit: ${f.artifact.url}")
                assertEquals(64, f.artifact.sha256.length)
                assertTrue(f.artifact.fileName.startsWith("voice-"))
            }
            assertEquals(m.files.size, m.files.map { it.artifact.fileName }.toSet().size, m.id)
        }
        assertEquals(VoiceCatalog.entries.size, VoiceCatalog.entries.map { it.id }.toSet().size)
        assertTrue(VoiceCatalog.of(VoiceKind.LISTEN).isNotEmpty() && VoiceCatalog.of(VoiceKind.SPEAK).isNotEmpty())
    }
}
