package com.aura.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.aura.core.Endpointer
import com.aura.core.InstallState
import com.aura.core.SpokenAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aura.app.data.ChatRepository
import com.aura.app.data.NotesDb
import com.aura.app.live.LiveStore
import com.aura.app.live.knowledgeTool
import com.aura.app.tools.meaningNotesSearch
import com.aura.app.tools.calendarTools
import com.aura.app.tools.clockTools
import com.aura.app.tools.commsTools
import com.aura.app.tools.contactsTools
import com.aura.app.tools.noteTools
import com.aura.app.ui.AppNav
import com.aura.app.ui.rememberAndroidHost
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Platform
import com.aura.app.ui.theme.AuraThemed
import com.aura.core.AgentRuntime
import kotlinx.coroutines.MainScope
import java.io.File

class AuraApp : Application() {
    private val scope = MainScope()

    private var started = 0

    /** True while one of AURA's screens is visible; opening another app from the background is not allowed. */
    fun isForeground() = started > 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) { started++ }
            override fun onActivityStopped(activity: android.app.Activity) { started-- }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: android.app.Activity) = Unit
            override fun onActivityPaused(activity: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: android.app.Activity) = Unit
        })
    }

    val store by lazy { LiveStore(this, scope, NotesDb(this)) }

    /** The chat runtime. Only the notes and calendar tools exist, and only while the user has turned them on. */
    val repository by lazy {
        lateinit var runtime: AgentRuntime
        runtime = AgentRuntime(
            scope = scope,
            openChat = { store.openChat(it, runtime.history(), runtime.summary()) },
            summarize = store::summarize,
            tools = noteTools(store.notes).map { if (it.spec.name == "notes.search") meaningNotesSearch(it, store) else it } + calendarTools(this@AuraApp) + clockTools(this@AuraApp, ::isForeground) +
                contactsTools(this@AuraApp) + commsTools(this@AuraApp, ::isForeground) + store.memoryTool + knowledgeTool(this@AuraApp, store) +
                com.aura.app.tools.liveWebTools { store.state.value.settings.searchAddress },
            policy = store::runtimePolicy,
            maxSteps = { store.state.value.settings.maxToolSteps },
        )
        store.beforeModelChange = runtime::reset
        ChatRepository(
            runtime, File(filesDir, "chats.json"), scope,
            titler = store::title, autoTitle = { store.state.value.settings.autoTitle },
        )
    }
}

class MainActivity : ComponentActivity() {
    private val app get() = application as AuraApp
    private var pendingListen: ((String) -> Unit)? = null
    private var recognizer: SpeechRecognizer? = null

    private var pendingPermissions: ((Boolean) -> Unit)? = null
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val done = pendingPermissions
        pendingPermissions = null
        done?.invoke(result.isNotEmpty() && result.values.all { it })
    }

    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Model files have no registered type, so any file may be picked; the content is checked on import.
    private val modelFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) app.store.importModel(uri.toString())
    }

    private lateinit var platform: Platform
    private var speechEngine: TextToSpeech? = null

    /** Set once the text-to-speech engine has an offline voice; null means no spoken replies. */
    private var speak by mutableStateOf<((String) -> Unit)?>(null)

    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val onText = pendingListen
        pendingListen = null
        if (granted && onText != null) listen(onText)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        platform = Platform(
            simulated = false,
            appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
            // Only the on-device recogniser: audio must not leave the phone.
            listen = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) ::listen else null,
            beforeDownload = ::askForNotifications,
            pickModelFile = { modelFile.launch(arrayOf("*/*")) },
            requestPermissions = { wanted, onResult ->
                pendingPermissions = onResult
                permissions.launch(wanted.toTypedArray())
            },
            share = { title, text ->
                // The system sheet lets the user pick where it goes; AURA sends nothing itself.
                startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text),
                        title,
                    ),
                )
            },
        )
        speechEngine = TextToSpeech(this) { status -> if (status == TextToSpeech.SUCCESS) setUpSpeech() }
        setContent {
            AuraThemed(this, app.store) {
                val st by app.store.state.collectAsStateWithLifecycle()
                fun ready(id: String) = id.isNotEmpty() && st.voiceInstalls[id] == InstallState.Installed
                val shown = platform.copy(
                    // The phone's own recogniser or voice stays as the fallback until a voice model is installed.
                    listen = if (ready(st.settings.listenModel) || platform.listen != null) ::listen else null,
                    speak = if (ready(st.settings.speakModel)) ::speakLocal else speak,
                    // Conversation mode needs both voices on the device; the phone's own recogniser and voice are not used for it.
                    hearOnce = if (ready(st.settings.listenModel) && ready(st.settings.speakModel)) ::hearOnce else null,
                    speakAndWait = if (ready(st.settings.listenModel) && ready(st.settings.speakModel)) ::speakAndWait else null,
                )
                CompositionLocalProvider(LocalPlatform provides shown) { AppNav(app.repository, app.store, rememberAndroidHost(app.store)) }
            }
        }
    }

    /** The download notice needs this on Android 13 and later. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Uses only voices that work without a network connection. Leaves [speak] null when there is none. */
    private fun setUpSpeech() {
        val engine = speechEngine ?: return
        val voice = engine.voices?.firstOrNull {
            !it.isNetworkConnectionRequired && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        } ?: return
        engine.setVoice(voice)
        speak = { text -> engine.speak(text, TextToSpeech.QUEUE_ADD, null, null) }
    }

    private fun listen(onText: (String) -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = onText
            microphone.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val st = app.store.state.value
        val id = st.settings.listenModel
        if (id.isNotEmpty() && st.voiceInstalls[id] == InstallState.Installed) {
            listenLocal(onText)
            return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) return
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onText)
                }
                override fun onError(error: Int) {
                    Toast.makeText(this@MainActivity, "Could not hear that", Toast.LENGTH_SHORT).show()
                }
                override fun onReadyForSpeech(params: Bundle?) {
                    Toast.makeText(this@MainActivity, "Listening", Toast.LENGTH_SHORT).show()
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
            )
        }
    }

    private var listenJob: Job? = null
    private var stopListening = false

    /**
     * Records from the microphone only between a tap and the end of the sentence (or a second tap, or leaving the app), keeps the
     * audio in memory, and hands it to the on-device model. Nothing is written to disk or sent anywhere.
     */
    private fun listenLocal(onText: (String) -> Unit) {
        if (listenJob?.isActive == true) {
            stopListening = true // a second tap ends the recording
            return
        }
        stopListening = false
        listenJob = lifecycleScope.launch { hearLocal()?.let(onText) }
    }

    /**
     * One sentence for conversation mode, with the same microphone rules as [listenLocal]: it listens only while this screen is in
     * front, ends on silence and returns null when nothing was heard. Cancelling the caller stops the recording.
     */
    private suspend fun hearOnce(): String? {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
            return null
        }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return null
        stopListening = false
        return hearLocal()
    }

    /** Records from the microphone until the end of the sentence, then returns what the on-device model heard, or null. */
    private suspend fun hearLocal(): String? {
        val rate = 16_000
        val frame = rate * 30 / 1000
        val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return null
        val mic = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, frame * 4))
        } catch (e: SecurityException) {
            return null
        }
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); return null }
        val endpoint = Endpointer(rate)
        Toast.makeText(this@MainActivity, "Listening", Toast.LENGTH_SHORT).show()
        withContext(Dispatchers.IO) {
            try {
                mic.startRecording()
                val pcm = ShortArray(frame)
                while (isActive && !endpoint.finished && !stopListening) {
                    var read = 0
                    while (read < frame) {
                        val n = mic.read(pcm, read, frame - read)
                        if (n <= 0) return@withContext
                        read += n
                    }
                    endpoint.accept(FloatArray(frame) { pcm[it] / 32768f })
                }
            } finally {
                mic.stop(); mic.release()
            }
        }
        val audio = endpoint.audio()
        if (endpoint.state == Endpointer.State.DONE_SILENT || audio.size < rate / 4) {
            Toast.makeText(this@MainActivity, "Could not hear that", Toast.LENGTH_SHORT).show()
            return null
        }
        Toast.makeText(this@MainActivity, "Understanding\u2026", Toast.LENGTH_SHORT).show()
        val text = app.store.hear(audio, rate)
        if (text.isNullOrBlank()) Toast.makeText(this@MainActivity, "Could not hear that", Toast.LENGTH_SHORT).show()
        return text?.takeIf { it.isNotBlank() }
    }

    private val speechQueue = Channel<String>(Channel.UNLIMITED)
    private var speechPlayer: Job? = null

    /** Reads [text] aloud with the downloaded voice, one reply after another. One player takes replies from the queue for as long as the screen lives. */
    private fun speakLocal(text: String) {
        speechQueue.trySend(text)
        if (speechPlayer?.isActive == true) return
        speechPlayer = lifecycleScope.launch {
            for (next in speechQueue) {
                val audio = app.store.say(next) ?: continue
                play(audio)
            }
        }
    }

    /** Reads [text] aloud and returns when it has finished, for conversation mode. Cancelling the caller stops the sound. */
    private suspend fun speakAndWait(text: String) {
        val audio = app.store.say(text) ?: return
        play(audio)
    }

    private suspend fun play(audio: SpokenAudio) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(audio.sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(audio.samples.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(audio.samples, 0, audio.samples.size, AudioTrack.WRITE_BLOCKING)
            track.play()
            while (track.playState == AudioTrack.PLAYSTATE_PLAYING && track.playbackHeadPosition < audio.samples.size) delay(100)
        } finally {
            track.release()
        }
    }

    override fun onStop() {
        // The microphone never stays on in the background.
        stopListening = true
        super.onStop()
    }

    override fun onDestroy() {
        listenJob?.cancel()
        speechPlayer?.cancel()
        recognizer?.destroy()
        speechEngine?.shutdown()
        speechEngine = null
        super.onDestroy()
    }
}
