package com.aura.desktop

import com.aura.app.data.Settings
import com.aura.core.DesktopOs
import com.aura.core.UpdateFeed
import com.aura.core.UpdateResult
import com.aura.core.UpdateVerify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Keys here are made by the tests, in memory. The product holds no key and the repository no private key. */
class UpdateEngineTest {
    private class Keys {
        private val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val publicBase64: String = Base64.getEncoder().encodeToString(pair.public.encoded.takeLast(32).toByteArray())
        fun sign(data: ByteArray): ByteArray = Signature.getInstance("Ed25519").run { initSign(pair.private); update(data); sign() }
    }

    /** Serves what it was given, by address, and remembers every address it was asked for. Applies the same address rules as the real one. */
    private class FakeNetwork(val files: MutableMap<String, ByteArray> = mutableMapOf(), val status: MutableMap<String, Int> = mutableMapOf()) : UpdateNetwork {
        val asked = mutableListOf<String>()
        override fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit) {
            if (!firstOk(url)) throw UpdateNetworkException("That address is not allowed.")
            asked += url
            status[url]?.let { throw UpdateNetworkException("status", it) }
            val bytes = files[url] ?: throw UpdateNetworkException("not found", 404)
            out.write(bytes)
            progress(bytes.size.toLong())
        }
    }

    private class FakeCommands : CommandRunner {
        val ran = mutableListOf<List<String>>()
        override fun run(command: List<String>): Boolean { ran += command; return true }
    }

    private val keys = Keys()
    private val tmp: Path = Files.createTempDirectory("aura-update-test")
    private val base = "https://github.com/DonyNurArifR/aura/releases/download/v2.1.0"
    private val installerBytes = "pretend installer".toByteArray()
    private val installerName = "AURA-2.1.0.dmg"
    private val sumsBytes = "${UpdateVerify.sha256Hex(installerBytes)}  $installerName\n".toByteArray()

    private fun releaseJson(vararg assets: Triple<String, String, Long>, tag: String = "v2.1.0") =
        """{"tag_name":"$tag","draft":false,"prerelease":false,"html_url":"https://github.com/DonyNurArifR/aura/releases/tag/$tag","body":"notes","assets":[""" +
            assets.joinToString(",") { (n, u, s) -> """{"name":"$n","browser_download_url":"$u","size":$s}""" } + "]}"

    private fun goodAssets(installerSize: Long = installerBytes.size.toLong()) = arrayOf(
        Triple(installerName, "$base/$installerName", installerSize),
        Triple("SHA256SUMS", "$base/SHA256SUMS", sumsBytes.size.toLong()),
        Triple("SHA256SUMS.sig", "$base/SHA256SUMS.sig", 64L),
    )

    private fun network(sig: ByteArray = keys.sign(sumsBytes), installer: ByteArray = installerBytes, assets: Array<Triple<String, String, Long>> = goodAssets()) =
        FakeNetwork(mutableMapOf(
            UpdateFeed.ENDPOINT to releaseJson(*assets).toByteArray(),
            "$base/$installerName" to installer, "$base/SHA256SUMS" to sumsBytes, "$base/SHA256SUMS.sig" to sig,
        ))

    private fun engine(net: UpdateNetwork, key: String = keys.publicBase64, os: DesktopOs? = DesktopOs.MAC, runner: CommandRunner = FakeCommands(), enabled: Boolean = true) =
        UpdateEngine(net, "2.0.0", os, key, runner, tmp) { enabled }

    private fun available(e: UpdateEngine) = assertIs<UpdateResult.Available>(e.check()).info

    @AfterTest fun clean() { tmp.toFile().deleteRecursively() }

    // ---- the check

    @Test fun theCheckAsksTheOneAddressOnce() {
        val net = network()
        assertIs<UpdateResult.Available>(engine(net).check())
        assertEquals(listOf(UpdateFeed.ENDPOINT), net.asked)
    }

    @Test fun noReleaseRateLimitAndOutageAreMessagesNotCrashes() {
        val net = network().also { it.status[UpdateFeed.ENDPOINT] = 404 }
        assertEquals(UpdateResult.NoRelease, engine(net).check())
        net.status[UpdateFeed.ENDPOINT] = 403
        assertIs<UpdateResult.Failed>(engine(net).check())
        val broken = object : UpdateNetwork {
            override fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit) =
                throw java.net.UnknownHostException("offline")
        }
        assertIs<UpdateResult.Failed>(engine(broken).check())
    }

    @Test fun anOversizedAnswerIsRefusedNotRead() {
        val net = FakeNetwork(mutableMapOf(UpdateFeed.ENDPOINT to ByteArray(UpdateFeed.MAX_BODY + 10) { 'x'.code.toByte() }))
        assertIs<UpdateResult.Failed>(engine(net).check())
    }

    // ---- the gate

    @Test fun withNoKeyInstallIsOffAndSaysWhy() {
        val e = engine(network(), key = "")
        assertEquals("Install isn't available yet: no signing key is configured.", e.installGate())
        assertFailsWith<UpdateRefused> { e.prepare(available(e)) }
    }

    @Test fun theProductAsShippedCannotInstall() {
        val e = UpdateEngine(network(), "2.0.0", DesktopOs.MAC)
        assertEquals("Install isn't available yet: no signing key is configured.", e.installGate())
    }

    @Test fun windowsAndLinuxStayOffUntilTheyHaveBeenRun() {
        assertFalse(UpdatePlatforms.WINDOWS)
        assertFalse(UpdatePlatforms.LINUX)
        assertTrue(UpdatePlatforms.MAC)
        assertTrue(engine(network(), os = DesktopOs.WINDOWS, enabled = false).installGate()!!.contains("isn't available on this system"))
        assertTrue(UpdateEngine(network(), "2.0.0", DesktopOs.LINUX, keys.publicBase64, tempParent = tmp).installGate() != null)
    }

    // ---- download and verify

    @Test fun aGoodReleaseIsDownloadedVerifiedAndKeptPrivate() {
        val e = engine(network())
        val p = e.prepare(available(e))
        assertTrue(Files.isRegularFile(p.file))
        assertEquals(installerName, p.file.fileName.toString())
        assertEquals(installerBytes.toList(), Files.readAllBytes(p.file).toList())
        if (java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(p.file)))
            assertFalse(Files.isExecutable(p.file))
        }
        p.discard()
        assertFalse(Files.exists(p.file))
        assertFalse(Files.exists(p.folder))
    }

    private fun assertRefusedAndNothingLeft(e: UpdateEngine, net: FakeNetwork) {
        assertFailsWith<UpdateRefused> { e.prepare(available(e)) }
        assertTrue(Files.list(tmp).use { it.count() } == 0L, "the download was not deleted")
    }

    @Test fun aTamperedInstallerIsRefusedAndDeleted() {
        val net = network(installer = "tampered installer".toByteArray(), assets = goodAssets("tampered installer".length.toLong()))
        assertRefusedAndNothingLeft(engine(net), net)
    }

    @Test fun aSignatureFromTheWrongKeyIsRefused() {
        val net = network(sig = Keys().sign(sumsBytes))
        assertRefusedAndNothingLeft(engine(net), net)
        val ok = network()
        assertRefusedAndNothingLeft(engine(ok, key = Keys().publicBase64), ok)
    }

    @Test fun aMissingSignatureOrListIsRefused() {
        val noSig = network(assets = goodAssets().filter { it.first != "SHA256SUMS.sig" }.toTypedArray())
        assertRefusedAndNothingLeft(engine(noSig), noSig)
        val noSums = network(assets = goodAssets().filter { it.first != "SHA256SUMS" }.toTypedArray())
        assertRefusedAndNothingLeft(engine(noSums), noSums)
        // Present in the release but not served.
        val gone = network().also { it.files.remove("$base/SHA256SUMS.sig") }
        assertRefusedAndNothingLeft(engine(gone), gone)
    }

    @Test fun aHashThatIsNotOnTheSignedListIsRefused() {
        val otherSums = "${"d".repeat(64)}  $installerName\n".toByteArray()
        val net = network(sig = keys.sign(otherSums)).also { it.files["$base/SHA256SUMS"] = otherSums }
        assertRefusedAndNothingLeft(engine(net), net)
    }

    @Test fun aNonHttpsOrForeignAddressIsRefusedBeforeAnyDownload() {
        for (bad in listOf("http://github.com/DonyNurArifR/aura/releases/download/v2.1.0/$installerName", "https://evil.example/DonyNurArifR/aura/releases/download/v2.1.0/$installerName")) {
            val assets = arrayOf(Triple(installerName, bad, installerBytes.size.toLong())) + goodAssets().drop(1)
            val net = network(assets = assets)
            val e = engine(net)
            // The release reader drops the file, so there is no installer to offer.
            assertFailsWith<UpdateRefused> { e.prepare(available(e)) }
            assertEquals(listOf(UpdateFeed.ENDPOINT), net.asked, "nothing else may be fetched")
        }
    }

    @Test fun anInstallerLargerThanTheReleaseSaysIsRefusedAndDeleted() {
        val big = ByteArray(installerBytes.size + 500) { 1 }
        val net = network(installer = big)   // the release still says the smaller size
        assertRefusedAndNothingLeft(engine(net), net)
    }

    @Test fun anInstallerShorterThanTheReleaseSaysIsRefused() {
        val net = network(assets = goodAssets(installerBytes.size + 100L))
        assertRefusedAndNothingLeft(engine(net), net)
    }

    @Test fun anAbsurdSizeIsRefused() {
        val net = network(assets = goodAssets(5_000_000_000L))
        assertRefusedAndNothingLeft(engine(net), net)
    }

    // ---- installing

    @Test fun nothingRunsUntilInstallIsCalledAndItRunsTheSystemInstallerOnTheVerifiedFile() {
        val runner = FakeCommands()
        val e = engine(network(), runner = runner)
        val p = e.prepare(available(e))
        assertTrue(runner.ran.isEmpty(), "preparing must not run anything")
        assertTrue(e.install(p))
        assertEquals(listOf(listOf("/usr/bin/open", p.file.toAbsolutePath().toString())), runner.ran)
        p.discard()
    }

    @Test fun installIsRefusedWhenTheGateIsClosed() {
        val runner = FakeCommands()
        val open = engine(network(), runner = runner)
        val p = open.prepare(available(open))
        val closed = engine(network(), key = "", runner = runner)
        assertFalse(closed.install(p))
        assertTrue(runner.ran.isEmpty())
        p.discard()
    }

    @Test fun theOtherSystemsHaveTheirOwnCommandsWrittenAndOff() {
        val f = Path.of("/tmp/x.msi")
        assertEquals(listOf("msiexec", "/i", f.toAbsolutePath().toString(), "/passive", "/norestart"), UpdatePlatforms.command(DesktopOs.WINDOWS, f))
        assertEquals(listOf("xdg-open", Path.of("/tmp/x.deb").toAbsolutePath().toString()), UpdatePlatforms.command(DesktopOs.LINUX, Path.of("/tmp/x.deb")))
    }

    // ---- the controller

    @OptIn(ExperimentalCoroutinesApi::class)
    private class Rig(val net: FakeNetwork, var settings: Settings, engine: UpdateEngine, var clock: Long = 100L * UpdateScheduleDay) {
        val test = TestScope()
        val dispatcher = StandardTestDispatcher(test.testScheduler)
        val controller = UpdateController(
            engine, { settings }, { change -> settings = change(settings) }, CoroutineScope(dispatcher), dispatcher, { clock }, {},
        )
        suspend fun settle() = test.advanceUntilIdle()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun withTheSwitchOffNoCallIsEverMadeAtLaunch() = runTest {
        val net = network()
        val rig = Rig(net, Settings(checkUpdates = false), engine(net))
        rig.controller.checkAtLaunch()
        rig.test.testScheduler.advanceUntilIdle()
        assertTrue(net.asked.isEmpty())
        assertEquals(UpdateUi.Idle, rig.controller.state.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun withTheSwitchOnItAsksOnceAtLaunchAndNotAgainWithinADay() = runTest {
        val net = network()
        val rig = Rig(net, Settings(checkUpdates = true), engine(net))
        rig.controller.checkAtLaunch()
        rig.test.testScheduler.advanceUntilIdle()
        assertEquals(1, net.asked.size)
        assertIs<UpdateUi.Available>(rig.controller.state.value)
        assertEquals(rig.clock, rig.settings.lastUpdateCheck)
        rig.clock += 60_000
        rig.controller.checkAtLaunch()
        rig.test.testScheduler.advanceUntilIdle()
        assertEquals(1, net.asked.size, "a second launch within a day must not ask")
        rig.clock += UpdateScheduleDay
        rig.controller.checkAtLaunch()
        rig.test.testScheduler.advanceUntilIdle()
        assertEquals(2, net.asked.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun theButtonAsksEvenWithTheSwitchOff() = runTest {
        val net = network()
        val rig = Rig(net, Settings(checkUpdates = false), engine(net))
        rig.controller.checkNow()
        rig.test.testScheduler.advanceUntilIdle()
        assertEquals(1, net.asked.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun nothingIsInstalledWithoutTheUsersYes() = runTest {
        val net = network()
        val runner = FakeCommands()
        val rig = Rig(net, Settings(), engine(net, runner = runner))
        rig.controller.checkNow(); rig.test.testScheduler.advanceUntilIdle()
        rig.controller.downloadAndVerify(); rig.test.testScheduler.advanceUntilIdle()
        val ask = assertIs<UpdateUi.AskToInstall>(rig.controller.state.value)
        assertTrue(runner.ran.isEmpty(), "verified, but not yet approved: nothing may run")
        rig.controller.cancelInstall()
        assertFalse(Files.exists(ask.prepared.file), "no means the file is deleted")
        assertTrue(runner.ran.isEmpty())
        assertIs<UpdateUi.Available>(rig.controller.state.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun yesStartsTheInstallerThenQuits() = runTest {
        val net = network()
        val runner = FakeCommands()
        val rig = Rig(net, Settings(), engine(net, runner = runner))
        rig.controller.checkNow(); rig.test.testScheduler.advanceUntilIdle()
        rig.controller.downloadAndVerify(); rig.test.testScheduler.advanceUntilIdle()
        var quit = false
        rig.controller.approveInstall { quit = true }
        rig.test.testScheduler.advanceUntilIdle()
        assertEquals(1, runner.ran.size)
        assertTrue(quit)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun withNoKeyTheButtonIsNotOfferedAndDownloadDoesNothing() = runTest {
        val net = network()
        val rig = Rig(net, Settings(), engine(net, key = ""))
        rig.controller.checkNow(); rig.test.testScheduler.advanceUntilIdle()
        val s = assertIs<UpdateUi.Available>(rig.controller.state.value)
        assertEquals("Install isn't available yet: no signing key is configured.", s.installNote)
        rig.controller.downloadAndVerify(); rig.test.testScheduler.advanceUntilIdle()
        assertEquals(listOf(UpdateFeed.ENDPOINT), net.asked)
    }
}

private const val UpdateScheduleDay = 24L * 60 * 60 * 1000
