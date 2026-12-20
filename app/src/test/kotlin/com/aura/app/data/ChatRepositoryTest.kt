package com.aura.app.data

import com.aura.app.mock.ScriptedChat
import com.aura.core.AgentRuntime
import com.aura.core.PolicyEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private fun TestScope.repository(file: File?): ChatRepository {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val runtime = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { ScriptedChat() }, tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
        )
        return ChatRepository(runtime, file, scope, io = UnconfinedTestDispatcher(testScheduler))
    }

    private fun ChatRepository.firstLines() = session.state.value.messages.map { it.text.lineSequence().first() }

    @Test fun chatsAreKeptApartAndComeBackAfterARestart() = runTest {
        val file = File(folder.root, "chats.json")
        val repository = repository(file)
        repository.session.send("apples"); advanceUntilIdle()
        repository.newChat()
        repository.session.send("pears"); advanceUntilIdle()

        assertEquals(listOf("pears", "apples"), repository.chats.value.map { it.title })
        repository.open(repository.chats.value.last().id)
        assertEquals(listOf("apples", "You said: apples"), repository.firstLines())

        val restarted = repository(file)
        assertEquals(listOf("pears", "apples"), restarted.chats.value.map { it.title })
        // The newest chat is the one on screen.
        assertEquals(listOf("pears", "You said: pears"), restarted.firstLines())
    }

    @Test fun switchingWhileAReplyIsBeingWrittenNeverMixesChats() = runTest {
        val repository = repository(null)
        repository.session.send("first"); advanceUntilIdle()
        repository.newChat()
        repository.session.send("second")
        testScheduler.advanceTimeBy(300)
        repository.open(repository.chats.value.last().id)
        advanceUntilIdle()

        assertEquals(listOf("first", "You said: first"), repository.firstLines())
        val second = repository.chats.value.first { it.title == "second" }
        // What had been written when the chat was left is kept with it.
        assertEquals(listOf("second", "You sa"), second.messages.map { it.text.take(6) }.take(2))
        assertTrue(second.messages.none { "first" in it.text })
    }

    @Test fun deletingTheOpenChatLeavesAnEmptyOne() = runTest {
        val file = File(folder.root, "chats.json")
        val repository = repository(file)
        repository.session.send("apples"); advanceUntilIdle()
        repository.delete(repository.currentId.value!!)
        advanceUntilIdle()

        assertNull(repository.currentId.value)
        assertTrue(repository.session.state.value.messages.isEmpty())
        assertTrue(repository(file).chats.value.isEmpty())
    }

    @Test fun anUnreadableFileIsSetAsideNotOverwritten() {
        val file = File(folder.root, "chats.json").apply { writeText("not json") }
        assertTrue(ChatRepository.read(file).isEmpty())
        assertEquals("not json", File(file.path + ".unreadable").readText())
    }
}
