# T3: Memory and History screens
Read docs/tasks/_common.md first.
Create in app/src/main/kotlin/com/aura/app/ui/screens/:
- MemoryScreen.kt: `@Composable fun MemoryScreen(store: MockStore)`
- HistoryScreen.kt: `@Composable fun HistoryScreen(session: AgentSession, store: MockStore)`

Memory: switch for memory on/off (store.updateSettings memoryEnabled). "What AURA remembers": each MemoryItem with source,
added label and a delete button; "Delete all" with confirm dialog. "Indexed sources": each with item count and an enable switch
(store.toggleSource) and a "Rebuild index" button that shows a simulated progress bar for ~2s using local state.
EmptyState when no memories. SimulatedBadge in the header area.

History: tasks from this session (session.state.tasks, finished ones: COMPLETED/FAILED/CANCELLED, newest first) followed by
store.state.history. Each row: request, outcome, success/failure chip, when, duration. Tap expands the trace: for session tasks
one line per step (tool, status, result, duration, and whether it was denied); for past tasks their trace strings.
Filter chips: All / Succeeded / Failed. EmptyState per filter.
