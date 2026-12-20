package com.aura.app.data

import com.aura.core.AgentRuntime
import com.aura.core.Message
import com.aura.core.Role
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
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

data class Chat(val id: Long, val title: String, val updatedAtMs: Long, val messages: List<Message>)

private const val MESSAGE_LIMIT = 200
private const val TITLE_LIMIT = 48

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
) {
    private val _chats = MutableStateFlow(loaded.sortedByDescending { it.updatedAtMs })
    val chats: StateFlow<List<Chat>> = _chats

    /** Null while the chat on screen has nothing saved yet. */
    private val _currentId = MutableStateFlow<Long?>(null)
    val currentId: StateFlow<Long?> = _currentId

    init {
        _chats.value.firstOrNull()?.let {
            _currentId.value = it.id
            session.load(it.messages)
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

    fun newChat() {
        leave()
        _currentId.value = null
        session.load(emptyList())
    }

    fun open(id: Long) {
        if (id == _currentId.value) return
        val chat = _chats.value.firstOrNull { it.id == id } ?: return
        leave()
        _currentId.value = id
        session.load(chat.messages)
    }

    fun delete(id: Long) {
        if (id == _currentId.value) {
            _currentId.value = null
            session.load(emptyList())
        }
        _chats.value = _chats.value.filterNot { it.id == id }
    }

    fun deleteAll() {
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
        val messages = session.state.value.messages
            .filter { !it.streaming && it.text.isNotBlank() }
            .map { it.copy(taskId = null) }
            .takeLast(MESSAGE_LIMIT)
        if (messages.isEmpty()) return
        val id = _currentId.value
        val saved = _chats.value.firstOrNull { it.id == id }
        if (saved?.messages == messages) return
        val now = clock()
        val chat = Chat(
            id = saved?.id ?: maxOf(now, (_chats.value.maxOfOrNull { it.id } ?: 0) + 1),
            title = title(messages),
            updatedAtMs = now,
            messages = messages,
        )
        _currentId.value = chat.id
        _chats.value = listOf(chat) + _chats.value.filterNot { it.id == chat.id }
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
                    JSONObject().put("id", chat.id).put("title", chat.title).put("updated", chat.updatedAtMs).put(
                        "messages",
                        JSONArray(
                            chat.messages.map {
                                JSONObject().put("id", it.id).put("role", it.role.name).put("text", it.text).put("notice", it.notice)
                            },
                        ),
                    )
                },
            )
            val temp = File(file.path + ".tmp")
            temp.writeText(json.toString())
            check(temp.renameTo(file)) { "Could not save chats" }
        }
    }
}
