package com.aura.app.live

import com.aura.core.Message
import com.aura.core.Role
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val SAVED_LIMIT = 100

/** The last finished messages of the conversation, in one JSON file replaced atomically. Private to the app. */
class SavedChat(private val file: File) {
    /** Empty when there is no file or it cannot be read. Restored messages are shown only, never sent to the model. */
    fun load(): List<Message> = try {
        val array = JSONArray(file.readText())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Message(o.getString("id"), Role.valueOf(o.getString("role")), o.getString("text"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    /** Keeps the last [SAVED_LIMIT] finished messages that have text. Task-card anchors are not saved. */
    @Synchronized
    fun save(messages: List<Message>) {
        val finished = messages.filter { !it.streaming && it.text.isNotBlank() }.takeLast(SAVED_LIMIT)
        val json = JSONArray(
            finished.map { JSONObject().put("id", it.id).put("role", it.role.name).put("text", it.text) },
        )
        val temp = File(file.path + ".tmp")
        temp.writeText(json.toString())
        check(temp.renameTo(file)) { "Could not save chat" }
    }
}
