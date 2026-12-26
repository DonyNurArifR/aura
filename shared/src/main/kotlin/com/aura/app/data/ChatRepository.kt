package com.aura.app.data

import com.aura.core.AgentRuntime
import com.aura.core.Message
import com.aura.core.Role
import com.aura.core.writeTextAtomically
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Chat(
    val id: Long,
    val title: String,
    val updatedAtMs: Long,
    val messages: List<Message>,
    val pinned: Boolean = false,
    /** True once the user typed the title, so new messages no longer replace it. */
    val renamed: Boolean = false,
    /** Notes about the earlier part of a long chat, written by the model, and the id of the last message they cover. */
    val summary: String = "",
    val summaryThrough: String = "",
    /** True once the model has named this chat (or tried and failed), so it is not asked again. */
    val autoTitled: Boolean = false,
)

private const val MESSAGE_LIMIT = 200
private const val TITLE_LIMIT = 48
private const val IDLE_MS = 1_500L

/**
 * Every saved chat, newest first, and which one the runtime holds. One private JSON file replaced
 * atomically; a null [file] keeps chats in memory only. Call from the main thread.
 */
class ChatRepository(
    val session: AgentRuntime,
    private val file: File?,
    scope: CoroutineScope,
    loaded: List<Chat> = read(file),
    private val clock: () -> Long = System::currentTimeMillis,
    io: CoroutineDispatcher = Dispatchers.IO,
    /** Writes a title from the first question and reply, or returns null. Null means chats keep the first words of the question. */
    private val titler: (suspend (String, String) -> String?)? = null,
    private val autoTitle: () -> Boolean = { false },
) {
    private val scope = scope
    private var titleJob: Job? = null

    private val _chats = MutableStateFlow(loaded.sortedByDescending { it.updatedAtMs })
    val chats: StateFlow<List<Chat>> = _chats

    /** Null while the chat on screen has nothing saved yet. */
    private val _currentId = MutableStateFlow<Long?>(null)
    val currentId: StateFlow<Long?> = _currentId

    /** True while the chat on screen is a temporary one: nothing of it is saved. */
    private val _temporary = MutableStateFlow(false)
    val temporary: StateFlow<Boolean> = _temporary

    init {
        _chats.value.firstOrNull()?.let {
            _currentId.value = it.id
            session.load(it.messages, it.summary, it.summaryThrough)
        }
        // The current state is read again in sync(), so a late emission can never land in another chat.
        scope.launch { session.state.collect { sync() } }
        if (file != null) {
            scope.launch {
                _chats.drop(1).conflate().collect { chats ->
                    withContext(io) { runCatching { write(file, chats) } }
                }
            }
        }
    }

    /** Starts a chat that is never saved. It is gone once the user leaves it. */
    fun startTemporary() {
        leave()
        _temporary.value = true
        _currentId.value = null
        session.load(emptyList())
    }

    fun newChat() {
        leave()
        _temporary.value = false
        _currentId.value = null
        session.load(emptyList())
    }

    fun open(id: Long) {
        if (id == _currentId.value) return
        val chat = _chats.value.firstOrNull { it.id == id } ?: return
        leave()
        _temporary.value = false
        _currentId.value = id
        session.load(chat.messages, chat.summary, chat.summaryThrough)
    }

    fun delete(id: Long) {
        if (id == _currentId.value) {
            _currentId.value = null
            session.load(emptyList())
        }
        _chats.value = _chats.value.filterNot { it.id == id }
    }

    /** Gives a saved chat the user's own title. A blank title is ignored. */
    fun rename(id: Long, title: String) {
        val clean = title.trim().replace(Regex("\\s+"), " ").take(TITLE_LIMIT * 2)
        if (clean.isEmpty()) return
        change(id) { it.copy(title = clean, renamed = true) }
    }

    /** Pinned chats are listed first. Pinning does not change when a chat was last used. */
    fun pin(id: Long, pinned: Boolean) = change(id) { it.copy(pinned = pinned) }

    /** The chat as plain text to share or keep, or null when there is no such chat. */
    fun export(id: Long): String? {
        val chat = _chats.value.firstOrNull { it.id == id } ?: return null
        return buildString {
            append(chat.title).append("\n\n")
            chat.messages.filter { !it.notice }.forEach { m ->
                append(if (m.role == Role.USER) "You:\n" else "AURA:\n").append(m.text.trim()).append("\n\n")
            }
            append("Exported from AURA. Written on this device.")
        }
    }

    /** Every chat as plain text, newest first, or null when there are none. */
    fun exportAll(): String? =
        _chats.value.mapNotNull { export(it.id) }.takeIf { it.isNotEmpty() }?.joinToString("\n\n---\n\n")

    private fun change(id: Long, edit: (Chat) -> Chat) {
        if (_chats.value.none { it.id == id }) return
        _chats.value = _chats.value.map { if (it.id == id) edit(it) else it }
    }

    fun deleteAll() {
        _temporary.value = false
        _currentId.value = null
        session.load(emptyList())
        _chats.value = emptyList()
        // A file set aside as unreadable may hold chats too.
        file?.let { File(it.path + ".unreadable").delete() }
    }

    /** Stops a reply in progress, so what was written so far stays with the chat being left. */
    private fun leave() {
        session.cancel()
        sync()
    }

    /** Copies the finished messages on screen into their chat, creating it on the first one. */
    private fun sync() {
        // Whatever the user is waiting for comes before a title: the model is never asked for two things at once.
        val state = session.state.value
        if (state.activeTask != null || state.messages.lastOrNull()?.role == Role.USER) titleJob?.cancel()
        if (_temporary.value) return
        // A reply being written is not saved (it is filtered out below), so skip the copy and compare for every streamed chunk.
        if (state.messages.lastOrNull()?.streaming == true) return
        val messages = session.state.value.messages
            .filter { !it.streaming && it.text.isNotBlank() }
            .map { it.copy(taskId = null) }
            .takeLast(MESSAGE_LIMIT)
        if (messages.isEmpty()) return
        val id = _currentId.value
        val saved = _chats.value.firstOrNull { it.id == id }
        // The notes count only while the message they end at is still saved with the chat.
        val notes = if (messages.any { it.id == state.summaryThrough }) state.summary else ""
        val through = if (notes.isEmpty()) "" else state.summaryThrough
        if (saved?.messages == messages && saved.summary == notes && saved.summaryThrough == through) return
        val now = clock()
        val chat = Chat(
            id = saved?.id ?: maxOf(now, (_chats.value.maxOfOrNull { it.id } ?: 0) + 1),
            title = if (saved?.renamed == true || saved?.autoTitled == true) saved.title else title(messages),
            updatedAtMs = now,
            messages = messages,
            pinned = saved?.pinned == true,
            renamed = saved?.renamed == true,
            autoTitled = saved?.autoTitled == true,
            summary = notes,
            summaryThrough = through,
        )
        _currentId.value = chat.id
        _chats.value = listOf(chat) + _chats.value.filterNot { it.id == chat.id }
        titleWhenIdle(chat)
    }

    /**
     * Once the first reply is in and nothing is running, asks the model for a title. A new message cancels it: the model
     * is never asked for two things at once, and what the user is waiting for comes first.
     */
    private fun titleWhenIdle(chat: Chat) {
        val ask = titler ?: return
        if (session.state.value.activeTask != null || chat.messages.lastOrNull()?.role == Role.USER) return
        if (chat.renamed || chat.autoTitled || !autoTitle() || titleJob?.isActive == true) return
        val user = chat.messages.firstOrNull { it.role == Role.USER }?.text ?: return
        val reply = chat.messages.firstOrNull { it.role == Role.AGENT && !it.notice }?.text ?: return
        titleJob = scope.launch {
            delay(IDLE_MS)
            if (session.state.value.activeTask != null || _currentId.value != chat.id) return@launch
            val named = ask(user, reply)
            change(chat.id) { c ->
                if (c.renamed) c else c.copy(title = named ?: c.title, autoTitled = true)
            }
        }
    }

    private fun title(messages: List<Message>): String {
        val first = messages.firstOrNull { it.role == Role.USER }?.text.orEmpty()
        val line = first.trim().replace(Regex("\\s+"), " ")
        return if (line.length <= TITLE_LIMIT) line else line.take(TITLE_LIMIT).trimEnd() + "\u2026"
    }

    companion object {
        /** A file that cannot be read is set aside, so the next save does not destroy it. */
        fun read(file: File?): List<Chat> {
            if (file == null || !file.exists()) return emptyList()
            return try {
                val chats = JSONArray(file.readText())
                List(chats.length()) { i ->
                    val c = chats.getJSONObject(i)
                    val messages = c.getJSONArray("messages")
                    Chat(
                        c.getLong("id"), c.getString("title"), c.getLong("updated"),
                        List(messages.length()) { j ->
                            val m = messages.getJSONObject(j)
                            Message(
                                m.getString("id"), Role.valueOf(m.getString("role")), m.getString("text"),
                                notice = m.optBoolean("notice"),
                            )
                        },
                        pinned = c.optBoolean("pinned"),
                        renamed = c.optBoolean("renamed"),
                        autoTitled = c.optBoolean("autoTitled"),
                        summary = c.optString("summary", ""),
                        summaryThrough = c.optString("summaryThrough", ""),
                    )
                }
            } catch (e: Exception) {
                file.renameTo(File(file.path + ".unreadable"))
                emptyList()
            }
        }

        private fun write(file: File, chats: List<Chat>) {
            val json = JSONArray(
                chats.map { chat ->
                    JSONObject().put("id", chat.id).put("title", chat.title).put("updated", chat.updatedAtMs)
                        .put("pinned", chat.pinned).put("renamed", chat.renamed).put("autoTitled", chat.autoTitled)
                        .put("summary", chat.summary).put("summaryThrough", chat.summaryThrough).put(
                        "messages",
                        JSONArray(
                            chat.messages.map {
                                JSONObject().put("id", it.id).put("role", it.role.name).put("text", it.text).put("notice", it.notice)
                            },
                        ),
                    )
                },
            )
            file.writeTextAtomically(json.toString())
        }
    }
}
