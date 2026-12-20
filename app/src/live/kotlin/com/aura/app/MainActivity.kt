package com.aura.app

import android.Manifest
import android.app.Activity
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
import com.aura.app.data.NotesDb
import com.aura.app.live.History
import com.aura.app.live.SavedChat
import com.aura.app.live.LiveStore
import com.aura.app.live.knowledgeTool
import com.aura.app.tools.calendarTools
import com.aura.app.tools.commsTools
import com.aura.app.tools.contactsTools
import com.aura.app.tools.fileTools
import com.aura.app.tools.noteTools
import com.aura.app.ui.AppNav
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Platform
import com.aura.app.ui.theme.AuraTheme
import com.aura.core.AgentRuntime
import com.aura.core.Tool
import com.aura.core.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

class AuraApp : Application(), Application.ActivityLifecycleCallbacks {
    private val scope = MainScope()
    private var visibleActivities = 0

    val store by lazy { LiveStore(this, scope, NotesDb(this)) }

    private val savedChat by lazy { SavedChat(File(filesDir, "chat.json")) }

    val session by lazy {
        val history = History(store, File(filesDir, "journal.json"))
        history.recoverInterrupted()
        val tools = calendarTools(this) + contactsTools(this) + refreshingNotes(noteTools(store.notes)) + fileTools(this) +
            commsTools(this) { visibleActivities > 0 } + store.memoryTool + knowledgeTool(this, store)
        AgentRuntime(
            scope = scope,
            openChat = store::openChat,
            tools = tools,
            policy = store::runtimePolicy,
            maxSteps = { store.state.value.settings.maxToolSteps },
            journal = history::observe,
            initialMessages = savedChat.load(),
        ).also { runtime ->
            store.beforeModelChange = runtime::reset
            scope.launch { runtime.state.collect { history.observe(it) } }
            scope.launch(Dispatchers.IO) {
                runtime.state.map { s -> s.messages.filter { !it.streaming } }
                    .distinctUntilChanged()
                    .collect { messages -> runCatching { savedChat.save(messages) } }
            }
        }
    }

    /** Stops any task, forgets the model chat and empties the conversation. The saved file follows on its next write. */
    fun clearChat() = session.clear()

    /** Notes tools change the database, so the notes screen is refreshed after each one runs. */
    private fun refreshingNotes(tools: List<Tool>): List<Tool> = tools.map { tool ->
        object : Tool by tool {
            override suspend fun execute(args: Map<String, String>): ToolResult =
                tool.execute(args).also { store.refreshNotes() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) { visibleActivities++ }
    override fun onActivityStopped(activity: Activity) { visibleActivities-- }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

class MainActivity : ComponentActivity() {
    private val app get() = application as AuraApp
    private var pendingListen: ((String) -> Unit)? = null
    private var recognizer: SpeechRecognizer? = null

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private lateinit var platform: Platform
    private var speechEngine: TextToSpeech? = null

    /** Set once the text-to-speech engine has an offline voice; null means no spoken replies. */
    private var speak by mutableStateOf<((String) -> Unit)?>(null)

    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val onText = pendingListen
        pendingListen = null
        if (granted && onText != null) listen(onText)
    }

    private val folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            app.store.refreshSources()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        platform = Platform(
            simulated = false,
            // Only the on-device recogniser: audio must not leave the phone.
            listen = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) ::listen else null,
            shareFolder = { folder.launch(null) },
            clearChat = { app.clearChat() },
            allowAndroidPermissions = {
                permissions.launch(
                    arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR, Manifest.permission.READ_CONTACTS),
                )
            },
        )
        // Model downloads run in a foreground service, which needs this on Android 13+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        speechEngine = TextToSpeech(this) { status -> if (status == TextToSpeech.SUCCESS) setUpSpeech() }
        setContent {
            AuraTheme {
                CompositionLocalProvider(LocalPlatform provides platform.copy(speak = speak)) { AppNav(app.session, app.store) }
            }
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
