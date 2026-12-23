package com.aura.app.mock

import com.aura.app.data.AppStore
import com.aura.app.data.IndexedSource
import com.aura.app.data.MemoryItem
import com.aura.app.data.NoteItem
import com.aura.app.data.PastTask
import com.aura.app.data.Settings
import com.aura.app.data.StoreState
import com.aura.core.Capability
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

/** In-memory stand-in for persistence and the model manager. Nothing here is real. */
class MockStore(private val scope: CoroutineScope) : AppStore {
    private val _state = MutableStateFlow(sample())
    override val state: StateFlow<StoreState> = _state
    private val downloads = mutableMapOf<String, Job>()

    override fun policyEngine(): PolicyEngine = PolicyEngine(_state.value.policies)

    override fun setPolicy(spec: ToolSpec, policy: Policy) = _state.update { it.copy(policies = it.policies + (spec.name to policy)) }
    override fun revokeAll(specs: List<ToolSpec>) = _state.update { s -> s.copy(policies = specs.associate { it.name to Policy.DENIED }) }
    override fun updateSettings(change: (Settings) -> Settings) = _state.update { it.copy(settings = change(it.settings)) }

    override fun install(id: String) {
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

    override fun importModel(uri: String) = Unit

    override fun cancelInstall(id: String) {
        downloads.remove(id)?.cancel()
        setInstall(id, InstallState.NotInstalled)
    }

    override fun remove(id: String) {
        setInstall(id, InstallState.NotInstalled)
        _state.update { if (it.activeModelId == id) it.copy(activeModelId = null) else it }
    }

    override fun unload() = _state.update { it.copy(activeModelId = null) }

    override fun select(id: String) {
        _state.update { s ->
            // Same rule as the live store: an embedding model is never the active chat model.
            val chat = s.models.firstOrNull { it.id == id }?.let { Capability.EMBEDDING !in it.capabilities } ?: false
            if (chat && s.installs[id] == InstallState.Installed) s.copy(activeModelId = id) else s
        }
    }

    /** The demo has no model, so it always draws the same sample. It says so on screen. */
    override suspend fun designIcon(description: String): com.aura.core.IconDesign =
        if (description.isBlank()) com.aura.core.IconDesign.Failed("Describe the icon first.")
        else com.aura.core.IconDesign.Ready(com.aura.core.CustomIcon.parse("ring 54 54 24 5\ncircle 54 54 8\narc 54 54 34 200 120 4 faint")!!)

    override fun addMemory(text: String) {
        val fact = com.aura.core.Personalization.clean(text, com.aura.core.Personalization.MAX_FACT)
        if (fact.isNotEmpty()) _state.update { it.copy(memories = it.memories + MemoryItem(java.util.UUID.randomUUID().toString(), fact, "You wrote it", "just now")) }
    }
    override fun deleteMemory(id: String) = _state.update { s -> s.copy(memories = s.memories.filterNot { it.id == id }) }
    override fun clearMemories() = _state.update { it.copy(memories = emptyList()) }
    override fun deleteNote(id: String) = _state.update { s -> s.copy(notes = s.notes.filterNot { it.id == id }) }
    override fun toggleSource(id: String) = _state.update { s ->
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
        )
        return StoreState(
            simulated = true,
            models = models,
            installs = models.associate { it.id to if (it.id == "gemma-small") InstallState.Installed else InstallState.NotInstalled },
            activeModelId = "gemma-small",
            memories = listOf(
                MemoryItem("m1", "Prefers meetings after 10:00", "From a chat", "3 days ago"),
                MemoryItem("m2", "Manager is Dana Whitfield", "From contacts", "last week"),
                MemoryItem("m3", "Goes to the gym on Tuesdays and Thursdays", "From calendar", "2 weeks ago"),
            ),
            notes = listOf(
                NoteItem("n1", "Trip packing", "Passport, charger, the blue jacket."),
                NoteItem("n2", "Project architecture", "Three layers: UI, runtime, tools. Tools never call each other."),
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
