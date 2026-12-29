package com.aura.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.aura.app.data.Settings
import com.aura.core.DesktopOs
import com.aura.core.UpdateFeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Draws the real Updates rows (the same composable the Settings screen shows) to a picture, one picture per state, without opening a
 * window. This is NOT a click-through of the running app: it draws the rows for each controller state. Off unless run with
 * `-PshotsDir=<folder>`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateScreenRenderTest {
    private class Fake(val files: Map<String, ByteArray>, val offline: Boolean = false) : UpdateNetwork {
        override fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit) {
            if (offline) throw java.net.UnknownHostException("offline")
            out.write(files[url] ?: throw UpdateNetworkException("missing", 404))
        }
    }

    private val tmp = Files.createTempDirectory("aura-render")
    @AfterTest fun clean() { tmp.toFile().deleteRecursively() }

    private val release = """{"tag_name":"v2.1.0","draft":false,"prerelease":false,"html_url":"https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0","body":"Web search and page reading (Android, off by default).\nFixes.","assets":[{"name":"AURA-2.1.0.dmg","browser_download_url":"https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/AURA-2.1.0.dmg","size":1000},{"name":"SHA256SUMS","browser_download_url":"https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/SHA256SUMS","size":100},{"name":"SHA256SUMS.sig","browser_download_url":"https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/SHA256SUMS.sig","size":64}]}"""

    private fun controller(version: String, key: String, files: Map<String, ByteArray>, test: TestScope, offline: Boolean = false): UpdateController {
        val d = StandardTestDispatcher(test.testScheduler)
        return UpdateController(UpdateEngine(Fake(files, offline), version, DesktopOs.MAC, key, tempParent = tmp) { true }, { Settings() }, {}, CoroutineScope(d), d, { 1L }, {})
    }

    private fun draw(name: String, switchOn: Boolean, c: UpdateController) {
        val scene = ImageComposeScene(width = 1000, height = 560, density = Density(1f)) {
            MaterialTheme(colorScheme = darkColorScheme()) {
                androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { UpdateSection(c, switchOn, {}, {}) }
                }
            }
        }
        val png = scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes
        scene.close()
        assertTrue(png.size > 2_000, "$name drew something")
        System.getProperty("aura.shotsDir")?.let { File(it).also(File::mkdirs).resolve("$name.png").writeBytes(png) }
    }

    @Test fun everyStateIsDrawn() {
        assumeTrue(System.getProperty("aura.shotsDir") != null)
        val test = TestScope()
        val live = mapOf(UpdateFeed.ENDPOINT to release.toByteArray())
        // The switch off (the default), nothing asked.
        draw("switch-off", false, controller("2.0.0", "", live, test))
        // The switch on, before any check.
        draw("switch-on", true, controller("2.0.0", "", live, test))
        // A check that finds a newer release, with the product's empty key: only the release page is offered.
        controller("2.0.0", "", live, test).also { it.checkNow(); test.advanceUntilIdle(); draw("check-result-install-gated", true, it) }
        // Up to date.
        controller("2.1.0", "", live, test).also { it.checkNow(); test.advanceUntilIdle(); draw("up-to-date", true, it) }
        // No release.
        controller("2.0.0", "", mapOf(UpdateFeed.ENDPOINT to """{"message":"Not Found"}""".toByteArray()), test).also { it.checkNow(); test.advanceUntilIdle(); draw("no-release", true, it) }
        // Network failure.
        controller("2.0.0", "", emptyMap(), test, offline = true).also { it.checkNow(); test.advanceUntilIdle(); draw("check-failed-offline", true, it) }
        // With a key present (a test key string, only to show the extra button): "Download and install" appears.
        val fake = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { 1 })
        controller("2.0.0", fake, live, test).also { it.checkNow(); test.advanceUntilIdle(); draw("install-offered-with-a-key", true, it) }
    }
}
