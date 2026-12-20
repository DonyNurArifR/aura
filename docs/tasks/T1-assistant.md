# T1: Assistant and Execution screens
Read docs/tasks/_common.md first.
Create in app/src/main/kotlin/com/aura/app/ui/screens/:
- AssistantScreen.kt: `@Composable fun AssistantScreen(session: AgentSession, store: MockStore, onOpenTask: (String) -> Unit)`
- ExecutionScreen.kt: `@Composable fun ExecutionScreen(session: AgentSession, taskId: String, onBack: () -> Unit)`

Assistant: AuraScreen titled "AURA"; header line shows active model name (store) or "No model selected", plus "On device".
Message list (user right-aligned, agent left, streaming messages show a cursor), auto-scrolls to newest.
Under the message that has a taskId, show a task card: status chip, steps with per-status icon, "Details" opening onOpenTask.
When state.pendingApproval != null show a prominent approval card above the input: tool name, explanation, every argument as
key/value, side-effect chip, SimulatedBadge, buttons "Approve" and "Deny" (-> session.approve()/deny()).
Active task controls: Pause or Resume, and Stop (session.pause/resume/cancel).
Input row: text field, mic button (mock: fills the field with "Check my calendar tomorrow" and shows "Voice input is simulated"),
send button, disabled when blank. Empty state: tagline plus tappable suggestion chips that call session.send:
"Check my calendar tomorrow", "Schedule a meeting Friday at 3 PM", "Find my project architecture note",
"Ask Steven if he's free and book it", "Call my manager", "Find the report I downloaded".
Use these testTags: "chat_input", "send_button", "approve_button", "deny_button".

Execution: the task from session.state (EmptyState if unknown). Show request, status, the plan as numbered steps, for each step:
status, tool name, arguments, result text (distinguish Success "Done", HandedOff "Handed off, not verified", Failure "Failed"),
duration if present. Show the pending approval with Approve/Deny if it belongs to this task. Pause/Resume/Stop while active.
