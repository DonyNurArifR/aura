# T4: Simulated agent session
Read docs/tasks/_common.md first.
Create ONLY:
- app/src/main/kotlin/com/aura/app/mock/ScenarioSession.kt
- app/src/test/kotlin/com/aura/app/mock/ScenarioSessionTest.kt

`class ScenarioSession(private val scope: CoroutineScope, private val store: MockStore, private val stepDelayMs: Long = 700) : AgentSession`

A scripted stand-in for the agent runtime: match the request text (lowercase keywords) to a scenario, then play it step by step.
No Android imports (tests run on the JVM with kotlinx-coroutines-test).

Behaviour:
- send(): ignored if blank or a task is already active. Appends USER message, creates a task (PLANNING, steps PENDING),
  appends an AGENT message carrying taskId, runs steps in order, then streams a final AGENT answer word by word, COMPLETED.
- No active model (store.state.value.activeModelId == null): agent message "No model selected. Pick one in Models.", no task.
- Before each step call store.policyEngine().decide(ToolCatalog.byName(call.tool)!!). Also, if settings.confirmAllWrites and
  the side effect is not READ, treat ALLOW as ASK. DENY: step DENIED, task FAILED, final message says which permission blocked it
  and that nothing was done. ASK: step AWAITING_APPROVAL, task AWAITING_APPROVAL, set pendingApproval, suspend until approve/deny.
- deny(): step DENIED, remaining steps SKIPPED, task CANCELLED, message says nothing was changed.
- pause(): no new step starts until resume(); status PAUSED. Pausing while awaiting approval must keep the approval pending and
  only continue after both approval and resume. cancel(): stop the job, CANCELLED, remaining steps SKIPPED, clear pendingApproval.
- Results: ToolResult.Success for verified fake operations; phone.dial and messaging.prepare_message MUST return
  ToolResult.HandedOff and the final answer must never claim a message was sent or a call was made.
- Set finishedAtMs and durationMs. Every final answer ends with " (Simulated)".

Scenarios (realistic sample data):
1. "steven" / "free and book": calendar.find_free_slot, contacts.search, messaging.prepare_message (approval); answer says the
   draft is open for the user to send and the meeting is NOT booked until Steven confirms.
2. "schedule" / "meeting": calendar.get_events, calendar.create_event (approval).
3. "call": contacts.search (manager Dana Whitfield), phone.dial (approval).
4. "note": notes.search.
5. "download" / "report" / "file": files.search returns Failure("Downloads folder is not shared with AURA"), task FAILED,
   answer explains how to share the folder.
6. "calendar" / "free" : calendar.get_events (tomorrow: 09:30 stand-up, 13:00 design review).
7. anything else: no tools, explain what the mockup can do.
Check scenarios in this order.

Tests (runTest, StandardTestDispatcher, MockStore(this) or backgroundScope): read scenario completes without approval;
create waits for approval and completes after approve; deny cancels and skips; denied policy fails without running;
prepare_message yields HandedOff; cancel clears pendingApproval; pause blocks progress until resume.
