package com.aura.desktop

import com.aura.app.data.Settings
import com.aura.core.DesktopOs
import com.aura.core.UpdateFeed
import com.aura.core.UpdateKey
import com.aura.core.UpdateVerify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The whole update flow through the controller, with fake HTTP answers and a key pair made by the test (in memory, never written to
 * a file). Covers the install gate with the product's own empty key, and every way a download can fail.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateFlowTest {
    private class Keys {
        private val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val publicBase64: String = Base64.getEncoder().encodeToString(pair.public.encoded.takeLast(32).toByteArray())
        fun sign(data: ByteArray): ByteArray = Signature.getInstance("Ed25519").run { initSign(pair.private); update(data); sign() }
    }

    private class Fake(val files: MutableMap<String, ByteArray>) : UpdateNetwork {
        val asked = mutableListOf<String>()
        override fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit) {
            if (!firstOk(url)) throw UpdateNetworkException("not allowed")
            asked += url
            out.write(files[url] ?: throw UpdateNetworkException("missing", 404))
        }
    }

    private class Runner : CommandRunner {
        val ran = mutableListOf<List<String>>()
        override fun run(command: List<String>): Boolean { ran += command; return true }
    }

    private val keys = Keys()
    private val tmp: Path = Files.createTempDirectory("aura-flow-test")
    private val base = "https://github.com/DonyNurArifR/aura/releases/download/v2.1.0"
    private val installer = "pretend installer".toByteArray()
    private val name = "AURA-2.1.0.dmg"
    private val sums = "${UpdateVerify.sha256Hex(installer)}  $name\n".toByteArray()
    private val day = 24L * 60 * 60 * 1000

    private fun release(size: Long = installer.size.toLong(), withSig: Boolean = true) =
        """{"tag_name":"v2.1.0","draft":false,"prerelease":false,"html_url":"https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0","body":"n","assets":[""" +
            listOfNotNull(
                """{"name":"$name","browser_download_url":"$base/$name","size":$size}""",
                """{"name":"SHA256SUMS","browser_download_url":"$base/SHA256SUMS","size":${sums.size}}""",
                if (withSig) """{"name":"SHA256SUMS.sig","browser_download_url":"$base/SHA256SUMS.sig","size":64}""" else null,
            ).joinToString(",") + "]}"

    private fun net(sig: ByteArray = keys.sign(sums), file: ByteArray = installer, size: Long = installer.size.toLong(), withSig: Boolean = true, list: ByteArray = sums) =
        Fake(mutableMapOf(UpdateFeed.ENDPOINT to release(size, withSig).toByteArray(), "$base/$name" to file, "$base/SHA256SUMS" to list, "$base/SHA256SUMS.sig" to sig))

    private class Rig(net: Fake, key: String, val tmp: Path, val runner: Runner, startSettings: Settings = Settings()) {
        val test = TestScope()
        val dispatcher = StandardTestDispatcher(test.testScheduler)
        var settings = startSettings
        val controller = UpdateController(
            UpdateEngine(net, "2.0.0", DesktopOs.MAC, key, runner, tmp) { true },
            { settings }, { c -> settings = c(settings) }, CoroutineScope(dispatcher), dispatcher, { 100L * 24 * 60 * 60 * 1000 }, {},
        )
        fun settle() = test.advanceUntilIdle()
    }

    @AfterTest fun clean() { tmp.toFile().deleteRecursively() }

    // ---- 1. the install gate, with the product's own key

    @Test fun theProductKeyIsStillEmpty() {
        assertEquals("", UpdateKey.PUBLIC_KEY_BASE64)
        assertFalse(UpdateKey.configured)
    }

    @Test fun withTheProductKeyInstallIsUnavailableAndOnlyTheReleasePageIsOffered() {
        val runner = Runner()
        val n = net()
        val rig = Rig(n, UpdateKey.PUBLIC_KEY_BASE64, tmp, runner)
        rig.controller.checkNow(); rig.settle()
        val available = assertIs<UpdateUi.Available>(rig.controller.state.value)
        assertEquals("Install isn't available yet: no signing key is configured.", available.installNote)
        // The screen offers "Download and install" only when this note is null, so here only the release page is offered.
        rig.controller.downloadAndVerify(); rig.settle()
        assertEquals(listOf(UpdateFeed.ENDPOINT), n.asked, "no installer or checksum file may be fetched")
        assertIs<UpdateUi.Available>(rig.controller.state.value)
        assertTrue(runner.ran.isEmpty())
        assertEquals(0L, Files.list(tmp).use { it.count() })
    }

    // ---- 2. the whole flow with a test key

    @Test fun checkFindsNewerThenDownloadIsVerifiedThenApprovalThenInstall() {
        val runner = Runner()
        val rig = Rig(net(), keys.publicBase64, tmp, runner)
        rig.controller.checkNow(); rig.settle()
        assertEquals(null, assertIs<UpdateUi.Available>(rig.controller.state.value).installNote)
        rig.controller.downloadAndVerify(); rig.settle()
        val ask = assertIs<UpdateUi.AskToInstall>(rig.controller.state.value)
        assertEquals(name, ask.prepared.asset.name)
        assertTrue(runner.ran.isEmpty(), "the approval prompt is showing; nothing may have run")
        var quit = false
        rig.controller.approveInstall { quit = true }; rig.settle()
        assertEquals(1, runner.ran.size)
        assertTrue(quit)
    }

    private fun assertFailsSafely(label: String, n: Fake, key: String = keys.publicBase64) {
        val runner = Runner()
        val before = Settings()
        val rig = Rig(n, key, tmp, runner, before)
        rig.controller.checkNow(); rig.settle()
        rig.controller.downloadAndVerify(); rig.settle()
        val state = rig.controller.state.value
        assertIs<UpdateUi.Failed>(state, "$label: expected a refusal, got $state")
        assertTrue(state.message.startsWith("Not installed:"), "$label: $state")
        assertTrue(runner.ran.isEmpty(), "$label: nothing may run")
        assertEquals(0L, Files.list(tmp).use { it.count() }, "$label: the download must be deleted")
        assertEquals(before.copy(lastUpdateCheck = rig.settings.lastUpdateCheck), rig.settings, "$label: nothing but the check time may change")
    }

    @Test fun aTamperedInstallerIsRefusedAndDeleted() {
        val bad = "tampered installer".toByteArray()
        assertFailsSafely("tampered installer", net(file = bad, size = bad.size.toLong()))
    }

    @Test fun aSignatureFromTheWrongKeyIsRefusedAndDeleted() {
        assertFailsSafely("wrong signing key", net(sig = Keys().sign(sums)))
        assertFailsSafely("wrong public key", net(), key = Keys().publicBase64)
    }

    @Test fun aMissingSignatureIsRefusedAndDeleted() {
        assertFailsSafely("signature not in the release", net(withSig = false))
        assertFailsSafely("signature listed but not served", net().also { it.files.remove("$base/SHA256SUMS.sig") })
    }

    @Test fun aHashMismatchIsRefusedAndDeleted() {
        val other = "${"e".repeat(64)}  $name\n".toByteArray()
        assertFailsSafely("hash not matching the signed list", net(sig = keys.sign(other), list = other))
    }

    @Test fun anOversizedDownloadIsRefusedAndDeleted() {
        assertFailsSafely("served larger than the release says", net(file = ByteArray(installer.size + 400) { 7 }))
    }

    @Test fun aCancelledApprovalDeletesTheFileAndRunsNothing() {
        val runner = Runner()
        val rig = Rig(net(), keys.publicBase64, tmp, runner)
        rig.controller.checkNow(); rig.settle()
        rig.controller.downloadAndVerify(); rig.settle()
        val ask = assertIs<UpdateUi.AskToInstall>(rig.controller.state.value)
        rig.controller.cancelInstall()
        assertFalse(Files.exists(ask.prepared.file))
        assertEquals(0L, Files.list(tmp).use { it.count() })
        assertTrue(runner.ran.isEmpty())
        assertIs<UpdateUi.Available>(rig.controller.state.value)
    }
}
