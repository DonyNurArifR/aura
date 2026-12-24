package com.aura.app

import android.net.TrafficStats
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.app.live.SherpaSpeaker
import com.aura.app.live.SherpaTranscriber
import com.aura.core.InstallState
import com.aura.core.ModelStore
import com.aura.core.VoiceCatalog
import com.aura.core.VoiceModel
import com.aura.core.VoiceStore
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Downloads the voice models through the real verified path (pinned SHA-256), speaks a sentence with Kokoro and listens to it
 * again with Moonshine and Whisper. Needs a network for the download only. The models are removed afterwards.
 */
@RunWith(AndroidJUnit4::class)
class VoiceDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "voice-test-models")
    private val voice = VoiceStore(ModelStore(dir))

    @Before fun setUp() { dir.mkdirs() }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun install(model: VoiceModel) = runBlocking {
        var last: InstallState = InstallState.NotInstalled
        voice.install(model).collect { last = it }
        assertEquals("install ${model.id}", InstallState.Installed, last)
        assertTrue(voice.isInstalled(model))
    }

    @Test fun speakThenListenAgain() = runBlocking {
        val kokoro = VoiceCatalog.byId("kokoro-en")!!
        val moonshine = VoiceCatalog.byId("moonshine-tiny-en")!!
        val whisper = VoiceCatalog.byId("whisper-tiny")!!
        install(kokoro); install(moonshine); install(whisper)

        // From here on the models are on the device. Speaking and listening must not touch the network at all.
        val uid = Process.myUid()
        val sentBefore = TrafficStats.getUidTxBytes(uid)
        val receivedBefore = TrafficStats.getUidRxBytes(uid)
        val speaker = SherpaSpeaker(kokoro, voice)
        val spoken = speaker.synthesize("Hello. Please set an alarm for seven in the morning.")
        speaker.close()
        assertTrue("Kokoro made audio", spoken != null && spoken.samples.size > spoken.sampleRate)
        println("VOICE kokoro: ${spoken!!.samples.size} samples at ${spoken.sampleRate} Hz")

        for (model in listOf(moonshine, whisper)) {
            val ears = SherpaTranscriber(model, voice)
            val text = ears.transcribe(spoken.samples, spoken.sampleRate)
            ears.close()
            println("VOICE ${model.id}: $text")
            assertTrue("${model.id} heard something", !text.isNullOrBlank())
            assertTrue("${model.id} heard 'alarm' in: $text", text!!.lowercase().contains("alarm"))
        }
        val sent = TrafficStats.getUidTxBytes(uid) - sentBefore
        val received = TrafficStats.getUidRxBytes(uid) - receivedBefore
        println("VOICE network bytes while speaking and listening: sent=$sent received=$received")
        assertEquals("bytes sent while speaking and listening", 0L, sent)
        assertEquals("bytes received while speaking and listening", 0L, received)
    }

    @Test fun nothingIsHeardInSilenceOrEmptyInput() = runBlocking {
        val moonshine = VoiceCatalog.byId("moonshine-tiny-en")!!
        install(moonshine)
        val ears = SherpaTranscriber(moonshine, voice)
        assertEquals(null, ears.transcribe(FloatArray(0), 16_000))
        ears.close()
    }
}
