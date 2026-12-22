package com.aura.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One heading in the chat list and the chats under it. */
data class ChatGroup(val label: String, val chats: List<Chat>)

object ChatList {
    const val PINNED = "Pinned"
    const val TODAY = "Today"
    const val YESTERDAY = "Yesterday"
    const val WEEK = "Previous 7 days"
    const val OLDER = "Older"

    /** Chats whose title or any message contains every word typed, ignoring case. A blank query keeps all. */
    fun search(chats: List<Chat>, query: String): List<Chat> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return chats
        return chats.filter { chat ->
            val text = (chat.title + "\n" + chat.messages.joinToString("\n") { it.text }).lowercase()
            words.all { it in text }
        }
    }

    /**
     * Pinned chats first, then the rest by how long ago they were used. Empty groups are left out and
     * every chat stays newest first inside its group.
     */
    fun group(chats: List<Chat>, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): List<ChatGroup> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        fun label(chat: Chat): String {
            val day: LocalDate = Instant.ofEpochMilli(chat.updatedAtMs).atZone(zone).toLocalDate()
            val ago = today.toEpochDay() - day.toEpochDay()
            return when {
                ago <= 0 -> TODAY
                ago == 1L -> YESTERDAY
                ago <= 7 -> WEEK
                else -> OLDER
            }
        }
        val sorted = chats.sortedByDescending { it.updatedAtMs }
        val groups = mutableListOf<ChatGroup>()
        sorted.filter { it.pinned }.takeIf { it.isNotEmpty() }?.let { groups += ChatGroup(PINNED, it) }
        sorted.filter { !it.pinned }.groupBy(::label).let { byLabel ->
            listOf(TODAY, YESTERDAY, WEEK, OLDER).forEach { name -> byLabel[name]?.let { groups += ChatGroup(name, it) } }
        }
        return groups
    }
}
