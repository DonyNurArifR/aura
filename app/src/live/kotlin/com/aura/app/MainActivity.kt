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
import com.aura.app.data.ChatRepository
import com.aura.app.data.NotesDb
import com.aura.app.live.LiveStore
import com.aura.app.live.knowledgeTool
import com.aura.app.live.meaningNotesSearch
import com.aura.app.tools.calendarTools
import com.aura.app.tools.clockTools
import com.aura.app.tools.commsTools
import com.aura.app.tools.contactsTools
import com.aura.app.tools.noteTools
import com.aura.app.ui.AppNav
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
                contactsTools(this@AuraApp) + commsTools(this@AuraApp, ::isForeground) + store.memoryTool + knowledgeTool(this@AuraApp, store),
            policy = store::runtimePolicy,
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
                CompositionLocalProvider(LocalPlatform provides platform.copy(speak = speak)) { AppNav(app.repository, app.store) }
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

    override fun onDestroy() {
        recognizer?.destroy()
        speechEngine?.shutdown()
        speechEngine = null
        super.onDestroy()
    }
}
