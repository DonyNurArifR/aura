package com.aura.app.data

import com.aura.core.Message
import com.aura.core.Role
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals

class ChatListTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 23, 15, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun chat(id: Long, title: String, daysAgo: Long, hour: Int = 9, pinned: Boolean = false, text: String = "hello") =
        Chat(
            id, title,
            ZonedDateTime.of(2026, 12, 23, hour, 0, 0, 0, zone).minusDays(daysAgo).toInstant().toEpochMilli(),
            listOf(Message("m$id", Role.USER, text)), pinned = pinned,
        )

    @Test fun groupsByHowLongAgoWithPinnedFirstAndNoEmptyGroups() {
        val chats = listOf(
            chat(1, "old", 30), chat(2, "week", 7), chat(3, "yesterday", 1), chat(4, "today early", 0, hour = 8),
            chat(5, "today late", 0, hour = 14), chat(6, "pinned old", 90, pinned = true),
        )
        val groups = ChatList.group(chats, now, zone)
        assertEquals(listOf("Pinned", "Today", "Yesterday", "Previous 7 days", "Older"), groups.map { it.label })
        assertEquals(listOf("today late", "today early"), groups[1].chats.map { it.title })
        assertEquals(listOf("week"), groups[3].chats.map { it.title })
        assertEquals(listOf("old"), groups[4].chats.map { it.title })
        assertEquals(listOf("Today"), ChatList.group(listOf(chat(1, "a", 0)), now, zone).map { it.label })
        assertEquals(0, ChatList.group(emptyList(), now, zone).size)
    }

    @Test fun searchMatchesTitleOrMessagesAndEveryWord() {
        val chats = listOf(chat(1, "Dinner ideas", 0, text = "pasta with garlic"), chat(2, "Taxes", 0, text = "form 1040"))
        assertEquals(listOf(1L), ChatList.search(chats, "GARLIC").map { it.id })
        assertEquals(listOf(2L), ChatList.search(chats, "tax 1040").map { it.id })
        assertEquals(0, ChatList.search(chats, "garlic 1040").size)
        assertEquals(2, ChatList.search(chats, "   ").size)
    }
}
