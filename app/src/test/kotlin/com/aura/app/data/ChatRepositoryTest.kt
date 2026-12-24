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

    private fun TestScope.repository(
        file: File?,
        titler: (suspend (String, String) -> String?)? = null,
        auto: Boolean = true,
    ): ChatRepository {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val runtime = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { ScriptedChat() }, tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
        )
        return ChatRepository(runtime, file, scope, io = UnconfinedTestDispatcher(testScheduler), titler = titler, autoTitle = { auto })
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

    @Test fun notesAboutAnOldPartOfAChatAreKeptAndComeBack() = runTest {
        val file = File(folder.root, "chats.json")
        val repository = repository(file)
        repository.session.send("apples"); advanceUntilIdle()
        val first = repository.session.state.value.messages.first { it.role == com.aura.core.Role.AGENT }
        repository.session.load(repository.session.state.value.messages, "The user talked about apples.", first.id)
        repository.session.send("pears"); advanceUntilIdle()
        assertEquals("The user talked about apples.", repository.chats.value.single().summary)

        val restarted = repository(file)
        assertEquals("The user talked about apples.", restarted.session.summary())
        assertEquals(first.id, restarted.chats.value.single().summaryThrough)
    }

    @Test fun theModelNamesAChatAfterItsFirstReplyOnceAndTheNameSurvivesARestart() = runTest {
        val file = File(folder.root, "chats.json")
        var asked = mutableListOf<Pair<String, String>>()
        val titler: suspend (String, String) -> String? = { u, r -> asked += u to r; "Apple talk" }
        val repository = repository(file, titler)
        repository.session.send("apples please"); advanceUntilIdle()
        assertEquals("Apple talk", repository.chats.value.single().title)
        assertEquals("apples please", asked.single().first)
        assertTrue(asked.single().second.startsWith("You said: apples please"))
        // Later messages neither rename the chat nor ask again.
        repository.session.send("and pears"); advanceUntilIdle()
        assertEquals("Apple talk", repository.chats.value.single().title)
        assertEquals(1, asked.size)
        val restarted = repository(file, titler)
        assertEquals("Apple talk", restarted.chats.value.single().title)
        restarted.session.send("more"); advanceUntilIdle()
        assertEquals(1, asked.size)
    }

    @Test fun aTitleTheUserTypedIsNeverReplaced() = runTest {
        val repository = repository(File(folder.root, "chats.json"), { _, _ -> "Model title" })
        repository.session.send("apples"); advanceUntilIdle()
        repository.rename(repository.chats.value.single().id, "My own")
        repository.session.send("pears"); advanceUntilIdle()
        assertEquals("My own", repository.chats.value.single().title)
    }

    @Test fun noTitleIsAskedForWhenTheSwitchIsOffOrTheModelHasNothing() = runTest {
        var asked = 0
        val off = repository(File(folder.root, "a.json"), { _, _ -> asked++; "x" }, auto = false)
        off.session.send("apples"); advanceUntilIdle()
        assertEquals(0, asked)
        assertEquals("apples", off.chats.value.single().title)
        val none = repository(File(folder.root, "b.json"), { _, _ -> null })
        none.session.send("pears"); advanceUntilIdle()
        assertEquals("pears", none.chats.value.single().title) // keeps the first words
    }

    @Test fun aNewMessageCancelsATitleStillBeingWritten() = runTest {
        var started = 0
        var cancelled = false
        val repository = repository(File(folder.root, "chats.json"), { _, _ ->
            started++
            try { kotlinx.coroutines.awaitCancellation() } finally { cancelled = true }
        })
        repository.session.send("apples"); advanceUntilIdle()
        assertEquals(1, started) // the model is busy naming the chat
        repository.session.send("pears"); advanceUntilIdle() // the user did not wait: their message comes first
        assertTrue(cancelled)
        assertEquals("apples", repository.chats.value.single().title)
    }

    @Test fun aChatFileWithoutNotesStillLoads() = runTest {
        val file = File(folder.root, "chats.json")
        file.writeText("""[{"id":1,"title":"old","updated":5,"messages":[{"id":"m1","role":"USER","text":"hi"},{"id":"m2","role":"AGENT","text":"hello"}]}]""")
        val repository = repository(file)
        assertEquals("", repository.chats.value.single().summary)
        assertEquals("", repository.session.summary())
        assertEquals(2, repository.session.state.value.messages.size)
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

    @Test fun renamePinAndExportSurviveNewMessagesAndARestart() = runTest {
        val file = File(folder.root, "chats.json")
        val repository = repository(file)
        repository.session.send("apples"); advanceUntilIdle()
        val id = repository.currentId.value!!
        repository.rename(id, "  Fruit \n plans ")
        repository.pin(id, true)
        repository.session.send("more"); advanceUntilIdle()

        val chat = repository.chats.value.single()
        assertEquals("Fruit plans", chat.title)
        assertTrue(chat.pinned)
        val restarted = repository(file).chats.value.single()
        assertEquals("Fruit plans", restarted.title)
        assertTrue(restarted.pinned && restarted.renamed)

        repository.rename(id, "   ")
        assertEquals("Fruit plans", repository.chats.value.single().title)
        val text = repository.export(id)!!
        assertTrue(text.startsWith("Fruit plans\n\nYou:\napples\n\nAURA:\nYou said: apples"))
        assertNull(repository.export(id + 1))
    }

    @Test fun anOldFileWithoutTheNewFieldsStillLoads() {
        val file = File(folder.root, "chats.json").apply {
            writeText("""[{"id":1,"title":"old","updated":5,"messages":[{"id":"m1","role":"USER","text":"hi","notice":false}]}]""")
        }
        val chat = ChatRepository.read(file).single()
        assertEquals("old", chat.title)
        assertTrue(!chat.pinned && !chat.renamed)
    }

    @Test fun aTemporaryChatIsNeverSavedAndIsGoneWhenLeft() = runTest {
        val file = File(folder.root, "chats.json")
        val repository = repository(file)
        repository.session.send("kept"); advanceUntilIdle()
        repository.startTemporary()
        assertTrue(repository.temporary.value)
        assertTrue(repository.session.state.value.messages.isEmpty())
        repository.session.send("secret"); advanceUntilIdle()
        assertEquals(listOf("kept"), repository.chats.value.map { it.title })
        assertEquals(listOf("kept"), repository(file).chats.value.map { it.title })

        repository.newChat()
        assertTrue(!repository.temporary.value)
        assertTrue(repository.session.state.value.messages.isEmpty())
        repository.open(repository.chats.value.single().id)
        assertEquals(listOf("kept", "You said: kept"), repository.firstLines())
        assertTrue(repository.chats.value.none { chat -> chat.messages.any { "secret" in it.text } })
    }

    @Test fun exportAllJoinsEveryChat() = runTest {
        val repository = repository(null)
        assertNull(repository.exportAll())
        repository.session.send("apples"); advanceUntilIdle()
        repository.newChat()
        repository.session.send("pears"); advanceUntilIdle()
        val all = repository.exportAll()!!
        assertTrue(all.startsWith("pears") && "\n\n---\n\n" in all && "apples" in all)
    }
}
