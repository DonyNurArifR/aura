package com.aura.app.mock

import com.aura.core.Capability.TEXT
import com.aura.core.Capability.TOOL_CALLING
import com.aura.core.Capability.VISION
import com.aura.core.Capability.AUDIO
import com.aura.core.InstallState
import com.aura.core.ModelInfo
import com.aura.core.Policy
import com.aura.core.PolicyEngine
import com.aura.core.ToolSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemoryItem(val id: String, val text: String, val source: String, val addedLabel: String)
data class IndexedSource(val id: String, val name: String, val kind: String, val items: Int, val enabled: Boolean)
data class PastTask(
    val id: String, val request: String, val outcome: String, val succeeded: Boolean,
    val whenLabel: String, val durationLabel: String, val trace: List<String>,
)

data class Settings(
    val memoryEnabled: Boolean = true,
    val showTrace: Boolean = true,
    val confirmAllWrites: Boolean = true,
    val temperature: Float = 0.4f,
    val maxToolSteps: Int = 8,
    val useGpu: Boolean = true,
)

data class StoreState(
    val models: List<ModelInfo>,
    val installs: Map<String, InstallState>,
    val activeModelId: String?,
    val policies: Map<String, Policy> = emptyMap(),
    val settings: Settings = Settings(),
    val memories: List<MemoryItem>,
    val sources: List<IndexedSource>,
    val history: List<PastTask>,
)

/** In-memory stand-in for persistence and the model manager. Nothing here is real. */
class MockStore(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(sample())
    val state: StateFlow<StoreState> = _state
    private val downloads = mutableMapOf<String, Job>()

    fun policyEngine(): PolicyEngine = PolicyEngine(_state.value.policies)

    fun setPolicy(spec: ToolSpec, policy: Policy) = _state.update { it.copy(policies = it.policies + (spec.name to policy)) }
    fun revokeAll(specs: List<ToolSpec>) = _state.update { s -> s.copy(policies = specs.associate { it.name to Policy.DENIED }) }
    fun updateSettings(change: (Settings) -> Settings) = _state.update { it.copy(settings = change(it.settings)) }

    fun install(id: String) {
        if (downloads[id]?.isActive == true) return
        downloads[id] = scope.launch {
            for (i in 0..20) {
                setInstall(id, InstallState.Downloading(i / 20f))
                delay(150)
            }
            setInstall(id, InstallState.Verifying)
            delay(600)
            setInstall(id, InstallState.Installed)
        }
    }

    fun cancelInstall(id: String) {
        downloads.remove(id)?.cancel()
        setInstall(id, InstallState.NotInstalled)
    }

    fun remove(id: String) {
        setInstall(id, InstallState.NotInstalled)
        _state.update { if (it.activeModelId == id) it.copy(activeModelId = null) else it }
    }

    fun select(id: String) {
        _state.update { if (it.installs[id] == InstallState.Installed) it.copy(activeModelId = id) else it }
    }

    fun deleteMemory(id: String) = _state.update { s -> s.copy(memories = s.memories.filterNot { it.id == id }) }
    fun clearMemories() = _state.update { it.copy(memories = emptyList()) }
    fun toggleSource(id: String) = _state.update { s ->
        s.copy(sources = s.sources.map { if (it.id == id) it.copy(enabled = !it.enabled) else it })
    }

    private fun setInstall(id: String, state: InstallState) = _state.update { it.copy(installs = it.installs + (id to state)) }

    private fun sample(): StoreState {
        // Placeholder figures for the mockup; the real catalogue replaces them.
        val models = listOf(
            ModelInfo("gemma-small", "Gemma 4 E2B (sample)", "Gemma", 2_600_000_000, 8, 32_000,
                setOf(TEXT, TOOL_CALLING, VISION, AUDIO), "Apache-2.0", "Balanced default for phone agents."),
            ModelInfo("gemma-large", "Gemma 4 E4B (sample)", "Gemma", 3_700_000_000, 12, 32_000,
                setOf(TEXT, TOOL_CALLING, VISION, AUDIO), "Apache-2.0", "Stronger planning, needs more memory."),
            ModelInfo("qwen-small", "Qwen 0.6B (sample)", "Qwen", 610_000_000, 6, 4_096,
                setOf(TEXT), "Apache-2.0", "Small and fast. Chat only, not suited to tools."),
        )
        return StoreState(
            models = models,
            installs = models.associate { it.id to if (it.id == "gemma-small") InstallState.Installed else InstallState.NotInstalled },
            activeModelId = "gemma-small",
            memories = listOf(
                MemoryItem("m1", "Prefers meetings after 10:00", "From a chat", "3 days ago"),
                MemoryItem("m2", "Manager is Dana Whitfield", "From contacts", "last week"),
                MemoryItem("m3", "Goes to the gym on Tuesdays and Thursdays", "From calendar", "2 weeks ago"),
            ),
            sources = listOf(
                IndexedSource("notes", "AURA notes", "Notes", 42, true),
                IndexedSource("docs", "Documents/Work", "Folder", 17, true),
                IndexedSource("downloads", "Downloads", "Folder", 0, false),
            ),
            history = listOf(
                PastTask("h1", "Summarize my notes from last month", "Summarised 12 notes", true, "Yesterday", "8.4 s",
                    listOf("plan  2 steps", "notes.search  12 results", "model  summary generated")),
                PastTask("h2", "Text Steven that I'm running late", "You denied the message", false, "Mon", "3.1 s",
                    listOf("plan  2 steps", "contacts.search  1 result", "approval  denied by user")),
                PastTask("h3", "Find the PDF I downloaded last week", "Folder not shared with AURA", false, "Sun", "1.2 s",
                    listOf("plan  1 step", "files.search  failed: no access to Downloads")),
            ),
        )
    }
}
