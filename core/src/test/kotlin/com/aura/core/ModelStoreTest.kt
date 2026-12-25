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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ModelStoreTest {
    private val body = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }
    private val ranges = mutableListOf<String?>()
    private var honourRange = true
    private var status = 200
    private lateinit var server: HttpServer
    private lateinit var dir: File

    @BeforeTest fun start() {
        dir = Files.createTempDirectory("models").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/m") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            ranges += range
            val from = if (honourRange && range != null) range.removePrefix("bytes=").removeSuffix("-").toInt() else 0
            val code = if (status != 200) status else if (from > 0) 206 else 200
            val out = if (status != 200) ByteArray(0) else body.copyOfRange(from, body.size)
            ex.sendResponseHeaders(code, if (out.isEmpty()) -1 else out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        server.start()
    }

    @AfterTest fun stop() {
        server.stop(0)
        dir.deleteRecursively()
    }

    private fun artifact(sha256: String = sha, size: Long = body.size.toLong()) =
        ModelArtifact("http://127.0.0.1:${server.address.port}/m", sha256, size, "a.litertlm")

    private fun install(store: ModelStore, a: ModelArtifact) = runBlocking { store.install(a).toList() }

    @Test fun installsAndVerifies() {
        val store = ModelStore(dir)
        val states = install(store, artifact())
        assertEquals(InstallState.Installed, states.last())
        assertTrue(InstallState.Verifying in states)
        val progress = states.filterIsInstance<InstallState.Downloading>().map { it.progress }
        assertEquals(progress.sorted(), progress)
        assertContentEquals(body, store.file(artifact()).readBytes())
        assertTrue(store.isInstalled(artifact()))
    }

    @Test fun resumesAPartialDownload() {
        File(dir, "a.litertlm.part").writeBytes(body.copyOfRange(0, 100_000))
        assertEquals(InstallState.Installed, install(ModelStore(dir), artifact()).last())
        assertEquals("bytes=100000-", ranges.single())
        assertContentEquals(body, File(dir, "a.litertlm").readBytes())
    }

    @Test fun restartsWhenTheServerIgnoresTheRange() {
        honourRange = false
        File(dir, "a.litertlm.part").writeBytes(ByteArray(100_000))
        assertEquals(InstallState.Installed, install(ModelStore(dir), artifact()).last())
        assertContentEquals(body, File(dir, "a.litertlm").readBytes())
    }

    @Test fun wrongHashIsDeletedAndReported() {
        val store = ModelStore(dir)
        val bad = artifact(sha256 = "0".repeat(64))
        assertIs<InstallState.Failed>(install(store, bad).last())
        assertFalse(store.isInstalled(bad))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun httpErrorKeepsThePartialFileForRetry() {
        status = 503
        File(dir, "a.litertlm.part").writeBytes(body.copyOfRange(0, 1000))
        val failed = assertIs<InstallState.Failed>(install(ModelStore(dir), artifact()).last())
        assertTrue("503" in failed.reason, failed.reason)
        assertEquals(1000, File(dir, "a.litertlm.part").length())
    }

    @Test fun refusesWhenThereIsNotEnoughSpace() {
        val failed = assertIs<InstallState.Failed>(install(ModelStore(dir), artifact(size = Long.MAX_VALUE / 2)).last())
        assertTrue("space" in failed.reason.lowercase(), failed.reason)
        assertTrue(ranges.isEmpty())
    }

    @Test fun removeDeletesBothFiles() {
        val store = ModelStore(dir)
        install(store, artifact())
        File(dir, "a.litertlm.part").writeText("x")
        store.remove(artifact())
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun aServerThatSendsMoreThanPromisedIsStoppedAndTheFileDiscarded() {
        val store = ModelStore(dir)
        val a = artifact(size = 100_000) // the server sends 300,000
        val states = install(store, a)
        assertTrue(states.last() is InstallState.Failed, states.last().toString())
        assertTrue((states.last() as InstallState.Failed).reason.contains("larger"))
        assertTrue(!store.isInstalled(a))
        assertTrue(dir.listFiles().orEmpty().none { it.length() > 100_000 + 64 * 1024 })
    }

    @Test fun catalogIsPinnedByCommitAndHash() {
        for (e in ModelCatalog.entries) {
            assertTrue(Regex("/resolve/[0-9a-f]{40}/").containsMatchIn(e.artifact.url), e.artifact.url)
            assertTrue(e.artifact.url.startsWith("https://"))
            assertEquals(64, e.artifact.sha256.length, e.info.id)
        }
    }

    @Test fun checkTrustsAFileThatIsUnchangedSinceItWasVerified() = runBlocking {
        val store = ModelStore(dir)
        install(store, artifact())
        assertTrue(store.check(artifact()))
    }

    @Test fun checkRejectsAndDeletesAFileChangedToTheSameSize() = runBlocking {
        val store = ModelStore(dir)
        val a = artifact()
        install(store, a)
        val f = store.file(a)
        val tampered = body.copyOf().also { it[1000] = (it[1000] + 1).toByte() }
        f.writeBytes(tampered)
        f.setLastModified(f.lastModified() + 5_000)
        assertTrue(store.isInstalled(a), "the size alone cannot tell")
        assertFalse(store.check(a))
        assertFalse(f.exists())
        assertFalse(store.isInstalled(a))
    }

    @Test fun checkHashesAFileInstalledBeforeMarkersExistAndThenTrustsIt() = runBlocking {
        val store = ModelStore(dir)
        val a = artifact()
        store.file(a).also { dir.mkdirs() }.writeBytes(body)
        assertTrue(store.check(a))
        assertTrue(File(dir, a.fileName + ".ok").isFile)
        assertTrue(store.check(a))
    }

    @Test fun checkRejectsAnOldFileWithWrongContent() = runBlocking {
        val store = ModelStore(dir)
        val a = artifact()
        store.file(a).writeBytes(ByteArray(body.size) { 7 })
        assertFalse(store.check(a))
        assertFalse(store.file(a).exists())
    }

    @Test fun removeAlsoDeletesTheMarker() {
        val store = ModelStore(dir)
        val a = artifact()
        install(store, a)
        store.remove(a)
        assertFalse(File(dir, a.fileName + ".ok").exists())
    }
}
