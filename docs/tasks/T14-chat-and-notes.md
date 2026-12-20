# T14: Saved conversation and a notes screen
Read core Session.kt and AgentRuntime.kt, app/src/live (MainActivity.kt, live/*.kt), app/src/main (data/AppStore.kt,
mock/MockStore.kt, data/NotesDb.kt, ui/AppNav.kt, ui/screens/{Assistant,Memory,Settings}Screen.kt).
1. Saved conversation (live only). AgentRuntime gets `initialMessages: List<Message> = emptyList()`: they are shown as history
   (taskId cleared, never streaming) and are NOT sent to the model or executed. New ids must not collide with restored ids.
   Add `fun clear()` (cancels, forgets model chat, empties messages and tasks). Live app saves the last 100 finished messages to
   filesDir/chat.json atomically and restores them at start. Settings gets a "Clear conversation" button, shown only when the
   platform offers it (Platform.clearChat: (() -> Unit)?), with a confirm dialog. Clear memory does not clear chat.
   Add JVM tests in core/src/test for restore and clear (new test file ChatRestoreTest.kt).
2. Notes screen. AppStore gets `fun notes(): List<NoteItem>` style access via state (NoteItem(id, title, body)) and
   `deleteNote(id)`; LiveStore uses NotesDb off the main thread and refreshes after notes tools run; MockStore has two sample
   notes. Memory screen gets a "Notes" row opening a screen that lists notes with delete (confirm dialog). Read only otherwise.
Tests first for core. No new dependencies. Compile check:
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew -q :core:test :app:testDemoDebugUnitTest :app:compileDemoDebugKotlin :app:compileLiveDebugKotlin
No git, no graphify, no device or installs.
