package com.aura.app.live

import com.aura.app.data.MemoryItem
import com.aura.app.data.PastTask
import com.aura.app.data.Settings
import com.aura.app.data.StoreState
import com.aura.core.Policy
import com.aura.core.ToolCatalog
import com.aura.core.writeTextAtomically
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Saved(
    val activeModelId: String? = null,
    val policies: Map<String, Policy> = emptyMap(),
    val settings: Settings = Settings(),
    val memories: List<MemoryItem> = emptyList(),
    val history: List<PastTask> = emptyList(),
)

private const val HISTORY_LIMIT = 200

private fun <T> JSONArray?.objects(read: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).map { read(getJSONObject(it)) }

private fun PastTask.json() = JSONObject().put("id", id).put("request", request).put("outcome", outcome)
    .put("ok", succeeded).put("when", whenLabel).put("duration", durationLabel).put("trace", JSONArray(trace))

/** One small JSON file, replaced atomically. Private to the app; backup is disabled in the manifest. */
class Persisted(private val file: File) {
    /** History as on disk, newest first. It runs ahead of what this process shows on screen. */
    private var history: List<PastTask> = emptyList()

    fun load(): Saved = try {
        val j = JSONObject(file.readText())
        val s = j.getJSONObject("settings")
        val p = j.getJSONObject("policies")
        history = j.optJSONArray("history").objects { h ->
            val trace = h.getJSONArray("trace")
            PastTask(
                h.getString("id"), h.getString("request"), h.getString("outcome"), h.getBoolean("ok"),
                h.getString("when"), h.getString("duration"), (0 until trace.length()).map { trace.getString(it) },
            )
        }
        Saved(
            activeModelId = j.optString("model").ifEmpty { null },
            // An unreadable policy value means the tool is denied, never allowed.
            policies = p.keys().asSequence().associateWith { name ->
                Policy.entries.firstOrNull { it.name == p.getString(name) } ?: Policy.DENIED
            },
            settings = Settings(
                memoryEnabled = s.getBoolean("memory"), showTrace = s.getBoolean("trace"),
                confirmAllWrites = s.getBoolean("confirm"), temperature = s.getDouble("temperature").toFloat(),
                maxToolSteps = s.getInt("steps"), useGpu = s.getBoolean("gpu"),
                speakReplies = s.optBoolean("speak", false), listenModel = s.optString("listenModel", ""), speakModel = s.optString("speakModel", ""), autoTitle = s.optBoolean("autotitle", true), useNotes = s.optBoolean("notes", false), useCalendar = s.optBoolean("calendar", false),
                useClock = s.optBoolean("clock", false), useContacts = s.optBoolean("contacts", false),
                callMe = s.optString("callMe", ""), replyStyle = s.optString("replyStyle", ""),
                theme = s.optString("theme", "system"), textSize = s.optString("textSize", "default"),
            ),
            memories = j.optJSONArray("memories").objects { m ->
                MemoryItem(m.getString("id"), m.getString("text"), m.getString("source"), m.getString("added"))
            },
            history = history,
        )
    } catch (e: Exception) {
        // No file is a fresh install. A file that cannot be read may have held refusals, so allow nothing.
        val policies = if (file.exists()) ToolCatalog.all.associate { it.name to Policy.DENIED } else emptyMap()
        // Keep the unreadable file: the next save would otherwise overwrite memories and settings that could still be recovered.
        if (file.exists()) runCatching { java.nio.file.Files.move(file.toPath(), File(file.path + ".unreadable").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        Saved(policies = policies, settings = Settings(useGpu = false))
    }

    fun appendHistory(task: PastTask, current: StoreState) {
        history = (listOf(task) + history).take(HISTORY_LIMIT)
        save(current)
    }

    @Synchronized
    fun save(state: StoreState) {
        val s = state.settings
        val json = JSONObject()
            .put("model", state.activeModelId ?: "")
            .put("policies", JSONObject(state.policies.mapValues { it.value.name }))
            .put(
                "settings",
                JSONObject().put("memory", s.memoryEnabled).put("trace", s.showTrace).put("confirm", s.confirmAllWrites)
                    .put("temperature", s.temperature.toDouble()).put("steps", s.maxToolSteps).put("gpu", s.useGpu)
                    .put("speak", s.speakReplies).put("listenModel", s.listenModel).put("speakModel", s.speakModel).put("autotitle", s.autoTitle).put("notes", s.useNotes).put("calendar", s.useCalendar).put("clock", s.useClock).put("contacts", s.useContacts)
                    .put("callMe", s.callMe).put("replyStyle", s.replyStyle)
                    .put("theme", s.theme).put("textSize", s.textSize),
            )
            .put(
                "memories",
                JSONArray(state.memories.map {
                    JSONObject().put("id", it.id).put("text", it.text).put("source", it.source).put("added", it.addedLabel)
                }),
            )
            .put("history", JSONArray(history.map { it.json() }))
        file.writeTextAtomically(json.toString())
    }
}
