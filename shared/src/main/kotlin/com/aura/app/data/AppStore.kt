package com.aura.app.data

import com.aura.core.InstallState
import com.aura.core.ModelInfo
import com.aura.core.Policy
import com.aura.core.PolicyEngine
import com.aura.core.ToolSpec
import kotlinx.coroutines.flow.StateFlow

data class MemoryItem(val id: String, val text: String, val source: String, val addedLabel: String)
data class NoteItem(val id: String, val title: String, val body: String)
data class IndexedSource(val id: String, val name: String, val kind: String, val items: Int, val enabled: Boolean)
data class Settings(
    val memoryEnabled: Boolean = true,
    val showTrace: Boolean = true,
    val confirmAllWrites: Boolean = true,
    val temperature: Float = 0.4f,
    val maxToolSteps: Int = 8,
    val useGpu: Boolean = true,
    val speakReplies: Boolean = false,
    /** Id of the voice model used to listen and to speak. Empty means the phone's own recogniser or voice. */
    val listenModel: String = "",
    val speakModel: String = "",
    /** After the first reply, the model writes a short title for the chat. Uses the model for a few seconds, only while nothing else is running. */
    val autoTitle: Boolean = true,
    /** V2: lets the model search, create, change and delete notes. Off until the user turns it on. */
    val useNotes: Boolean = false,
    /** V2: lets the model read, create, change and delete calendar events. Off until the user turns it on, and needs the Android calendar permission. */
    val useCalendar: Boolean = false,
    /** V2: lets the model open the clock app with an alarm or timer ready. The user saves it there. Off until the user turns it on. */
    val useClock: Boolean = false,
    /** V2: lets the model look up contacts and open the dialer or a message draft. The user presses call or send. Needs the Android contacts permission. */
    val useContacts: Boolean = false,
    /**
     * V2: lets the model search the web and read pages found that way. Off until the user turns it on. Every request asks first and
     * shows the words or address. This is the only setting that lets AURA use the network beyond model downloads.
     */
    val useWeb: Boolean = false,
    /** A SearXNG-compatible JSON address with {query} in it, set by the user. Empty means web search is not configured. */
    val searchAddress: String = "",
    /**
     * Desktop only: ask GitHub once at launch (at most once a day) whether a newer release exists. Off until the user turns it on.
     * Nothing about the user is sent. [lastUpdateCheck] is when it last asked, in milliseconds since 1970, 0 for never.
     */
    val checkUpdates: Boolean = false,
    val lastUpdateCheck: Long = 0,
    /** What AURA calls the user, and how they want replies written. Both written by the user, on this device. */
    val callMe: String = "",
    val replyStyle: String = "",
    /** "system", "light" or "dark". */
    val theme: String = "system",
    /** "small", "default", "large" or "larger". */
    val textSize: String = "default",
)

data class StoreState(
    val models: List<ModelInfo>,
    val installs: Map<String, InstallState>,
    val activeModelId: String?,
    val policies: Map<String, Policy> = emptyMap(),
    val settings: Settings = Settings(),
    val memories: List<MemoryItem>,
    val sources: List<IndexedSource>,
    val notes: List<NoteItem> = emptyList(),
    /** True when nothing behind the UI is real. Drives the SIMULATED badges. */
    val simulated: Boolean = false,
    /** Why the active model cannot answer yet, or null when it can. */
    val modelStatus: String? = null,
    /** What the last model file import is doing or why it failed. */
    val importStatus: String? = null,
    /** Install state of each voice model. Empty when this build has no voice. */
    val voiceInstalls: Map<String, InstallState> = emptyMap(),
)

/** Everything the screens read and change, apart from the conversation itself. */
interface AppStore {
    val state: StateFlow<StoreState>
    fun policyEngine(): PolicyEngine
    fun setPolicy(spec: ToolSpec, policy: Policy)
    fun revokeAll(specs: List<ToolSpec>)
    fun updateSettings(change: (Settings) -> Settings)
    fun install(id: String)
    /** Copies in a model file the user picked; [uri] is a content address. */
    fun importModel(uri: String)
    fun cancelInstall(id: String)
    fun remove(id: String)
    fun select(id: String)
    /** Frees the loaded model's memory but keeps its file; "Use" loads it again. */
    fun unload()
    /** Remembers a fact the user typed. Ignored when empty. */
    fun addMemory(text: String)
    fun deleteMemory(id: String)
    fun clearMemories()
    fun toggleSource(id: String)
    fun deleteNote(id: String)
    /** Re-reads the notes from storage. */
    fun refreshNotes() = Unit
    fun installVoice(id: String) = Unit
    fun cancelVoice(id: String) = Unit
    fun removeVoice(id: String) = Unit
    /** Makes an installed voice model the one used for its kind (listening or speaking). */
    fun useVoice(id: String) = Unit
    /** Text for recorded speech, or null when no listening model is ready or nothing was understood. */
    suspend fun hear(samples: FloatArray, sampleRate: Int): String? = null
    /** Audio for [text], or null when no speaking model is ready. */
    suspend fun say(text: String): com.aura.core.SpokenAudio? = null
    /** Why this model cannot be installed on this device (too little memory or storage), or null. */
    fun unavailableReason(id: String): String? = null
    /** Has the chosen model draw an icon from the user's words. Nothing leaves the device. */
    suspend fun designIcon(description: String): com.aura.core.IconDesign =
        com.aura.core.IconDesign.Failed("Drawing icons needs a model on this device.")
}
