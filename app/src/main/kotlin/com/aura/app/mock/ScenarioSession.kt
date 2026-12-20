package com.aura.app.mock

import com.aura.core.AgentSession
import com.aura.core.AgentTask
import com.aura.core.ApprovalRequest
import com.aura.core.Decision
import com.aura.core.Message
import com.aura.core.Role
import com.aura.core.SessionState
import com.aura.core.SideEffect
import com.aura.core.Step
import com.aura.core.StepStatus
import com.aura.core.TaskStatus
import com.aura.core.ToolCall
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SIMULATED_SUFFIX = " (Simulated)"

private class PlannedStep(val title: String, val call: ToolCall, val result: ToolResult)

private class Scenario(
    val steps: List<PlannedStep>,
    val answer: String,
    /** Final answer used when a step returns Failure. */
    val failedAnswer: String? = null,
)

private fun toolCall(tool: String, vararg args: Pair<String, String>) = ToolCall(tool, tool, mapOf(*args))

private val stevenScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Find free time tomorrow",
            toolCall("calendar.find_free_slot", "from" to "tomorrow 09:00", "to" to "tomorrow 17:00", "minutes" to "30"),
            ToolResult.Success("Free at 10:00 and 15:30"),
        ),
        PlannedStep(
            "Look up Steven",
            toolCall("contacts.search", "query" to "Steven"),
            ToolResult.Success("Steven: mobile number on file"),
        ),
        PlannedStep(
            "Draft a message to Steven",
            toolCall(
                "messaging.prepare_message",
                "recipient" to "Steven",
                "body" to "Can we meet tomorrow at 10:00 for 30 minutes?",
                "app" to "Messages",
            ),
            ToolResult.HandedOff("Draft opened in Messages"),
        ),
    ),
    answer = "Steven is free tomorrow at 10:00. I prepared a draft in Messages for you to send. " +
        "The meeting is NOT booked until Steven confirms.",
)

private val scheduleScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Check Friday's events",
            toolCall("calendar.get_events", "from" to "Friday 00:00", "to" to "Friday 23:59"),
            ToolResult.Success("11:00 planning, nothing after 14:00"),
        ),
        PlannedStep(
            "Add Design sync at 15:00",
            toolCall("calendar.create_event", "title" to "Design sync", "start" to "Friday 15:00", "end" to "Friday 15:30"),
            ToolResult.Success("Event created: Design sync, Friday 15:00-15:30"),
        ),
    ),
    answer = "I added Design sync on Friday, 15:00 to 15:30, after you approved it.",
)

private val callScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Find your manager",
            toolCall("contacts.search", "query" to "Dana Whitfield"),
            ToolResult.Success("Dana Whitfield, mobile +1 555 0142"),
        ),
        PlannedStep(
            "Open the dialer",
            toolCall("phone.dial", "number" to "+1 555 0142"),
            ToolResult.HandedOff("Dialer opened"),
        ),
    ),
    answer = "I found your manager, Dana Whitfield, and opened the dialer with their number. " +
        "Press call in the dialer to start the call. No call has been placed.",
)

private val noteScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Search your notes",
            toolCall("notes.search", "query" to "architecture"),
            ToolResult.Success("1 note: Project architecture"),
        ),
    ),
    answer = "I found your note 'Project architecture': two modules, a portable agent core and the Android app.",
)

private val fileScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Search Downloads",
            toolCall("files.search", "query" to "report"),
            ToolResult.Failure("Downloads folder is not shared with AURA"),
        ),
    ),
    answer = "",
    failedAnswer = "I could not search Downloads: the folder is not shared with AURA. " +
        "To share it, open Memory and turn on Downloads under Indexed sources. Nothing was read.",
)

private val calendarScenario = Scenario(
    steps = listOf(
        PlannedStep(
            "Read tomorrow's calendar",
            toolCall("calendar.get_events", "from" to "tomorrow 00:00", "to" to "tomorrow 23:59"),
            ToolResult.Success("09:30 stand-up, 13:00 design review"),
        ),
    ),
    answer = "Tomorrow you have a stand-up at 09:30 and a design review at 13:00.",
)

private val noToolsScenario = Scenario(
    steps = emptyList(),
    answer = "I am the AURA mockup. Ask about your calendar, a free slot, a call to your manager, " +
        "a note, or a file in Downloads. Tool steps and approvals are scripted, and no real action is taken.",
)

private fun matchScenario(request: String): Scenario {
    val text = request.lowercase()
    return when {
        "steven" in text || "free and book" in text -> stevenScenario
        "schedule" in text || "meeting" in text -> scheduleScenario
        "call" in text -> callScenario
        "note" in text -> noteScenario
        "download" in text || "report" in text || "file" in text -> fileScenario
        "calendar" in text || "free" in text -> calendarScenario
        else -> noToolsScenario
    }
}

/**
 * Scripted stand-in for the agent runtime. Matches the request to a scenario and plays it step by step.
 * Nothing here touches a device, a model or a network. Every final answer is marked as simulated.
 */
class ScenarioSession(
    private val scope: CoroutineScope,
    private val store: MockStore,
    private val stepDelayMs: Long = 700,
) : AgentSession {
    private val _state = MutableStateFlow(SessionState())
    override val state: StateFlow<SessionState> = _state

    /** False while paused. Steps and answer words wait on this. */
    private val running = MutableStateFlow(true)
    private val wordDelayMs = (stepDelayMs / 5).coerceAtLeast(1L)
    private var job: Job? = null
    /** Pending approval decision: true = approved, false = denied. */
    private var gate: CompletableDeferred<Boolean>? = null
    private var seq = 0

    override fun send(text: String) {
        val request = text.trim()
        if (request.isBlank() || _state.value.activeTask != null) return

        append(Message(nextId("m"), Role.USER, request))
        if (store.state.value.activeModelId == null) {
            append(Message(nextId("m"), Role.AGENT, "No model selected. Pick one in Models."))
            return
        }

        val scenario = matchScenario(request)
        val taskId = nextId("t")
        val steps = scenario.steps.mapIndexed { i, planned ->
            Step(id = "$taskId-s$i", title = planned.title, call = planned.call)
        }
        _state.update { s ->
            s.copy(
                messages = s.messages + Message(nextId("m"), Role.AGENT, "On it. Here is my plan.", taskId = taskId),
                tasks = s.tasks + AgentTask(taskId, request, TaskStatus.PLANNING, steps, startedAtMs = now()),
            )
        }
        running.value = true
        job = scope.launch { execute(taskId, scenario) }
    }

    override fun approve() {
        val decision = gate ?: return
        _state.update { it.copy(pendingApproval = null) }
        decision.complete(true)
    }

    override fun deny() {
        gate?.complete(false)
    }

    override fun pause() {
        val task = _state.value.activeTask ?: return
        if (task.status == TaskStatus.PAUSED) return
        running.value = false
        setTaskStatus(task.id, TaskStatus.PAUSED)
    }

    override fun resume() {
        val task = _state.value.activeTask ?: return
        if (task.status != TaskStatus.PAUSED) return
        running.value = true
        // A pending approval keeps the task waiting for the user, even after resume.
        setTaskStatus(
            task.id,
            if (_state.value.pendingApproval != null) TaskStatus.AWAITING_APPROVAL else TaskStatus.RUNNING,
        )
    }

    override fun cancel() {
        val task = _state.value.activeTask ?: return
        job?.cancel()
        job = null
        gate = null
        running.value = true
        val cancelledNote = Message(nextId("m"), Role.AGENT, "Cancelled. Nothing else was run$SIMULATED_SUFFIX")
        _state.update { s ->
            s.copy(
                pendingApproval = null,
                tasks = s.tasks.map { t ->
                    if (t.id == task.id) {
                        t.copy(
                            status = TaskStatus.CANCELLED,
                            finishedAtMs = now(),
                            steps = t.steps.map { it.skipIfOpen() },
                        )
                    } else {
                        t
                    }
                },
                messages = s.messages.map { it.copy(streaming = false) } + cancelledNote,
            )
        }
    }

    private suspend fun execute(taskId: String, scenario: Scenario) {
        awaitRunning()
        setTaskStatus(taskId, TaskStatus.RUNNING)

        for ((index, planned) in scenario.steps.withIndex()) {
            awaitRunning()
            val stepId = "$taskId-s$index"
            val spec = ToolCatalog.byName(planned.call.tool)!!

            when (decisionFor(spec)) {
                Decision.DENY -> {
                    stop(
                        taskId, stepId, StepStatus.DENIED, TaskStatus.FAILED,
                        "Blocked by your policy for ${spec.name}. Nothing was done.",
                    )
                    return
                }
                Decision.ASK -> {
                    if (!requestApproval(taskId, stepId, spec, planned.call)) {
                        stop(
                            taskId, stepId, StepStatus.DENIED, TaskStatus.CANCELLED,
                            "You denied this step. Nothing was changed.",
                        )
                        return
                    }
                    awaitRunning()
                    setTaskStatus(taskId, TaskStatus.RUNNING)
                }
                Decision.ALLOW -> Unit
            }

            setStep(taskId, stepId) { it.copy(status = StepStatus.ACTIVE) }
            val started = now()
            delay(stepDelayMs)
            val result = planned.result
            val failed = result is ToolResult.Failure
            setStep(taskId, stepId) {
                it.copy(
                    status = if (failed) StepStatus.FAILED else StepStatus.DONE,
                    result = result,
                    durationMs = now() - started,
                )
            }
            if (failed) {
                stop(taskId, stepId, StepStatus.FAILED, TaskStatus.FAILED, scenario.failedAnswer.orEmpty())
                return
            }
        }

        streamAnswer(scenario.answer)
        finishTask(taskId, TaskStatus.COMPLETED)
    }

    /** Ends the task early: sets the stopping step, skips open steps, streams the final answer, then sets the status. */
    private suspend fun stop(taskId: String, stepId: String, stepStatus: StepStatus, status: TaskStatus, answer: String) {
        updateTask(taskId) { t ->
            t.copy(steps = t.steps.map { if (it.id == stepId) it.copy(status = stepStatus) else it.skipIfOpen() })
        }
        _state.update { it.copy(pendingApproval = null) }
        streamAnswer(answer)
        finishTask(taskId, status)
    }

    private suspend fun requestApproval(taskId: String, stepId: String, spec: ToolSpec, call: ToolCall): Boolean {
        val decision = CompletableDeferred<Boolean>()
        gate = decision
        setStep(taskId, stepId) { it.copy(status = StepStatus.AWAITING_APPROVAL) }
        setTaskStatus(taskId, TaskStatus.AWAITING_APPROVAL)
        _state.update {
            it.copy(
                pendingApproval = ApprovalRequest(taskId, stepId, call, spec.sideEffect, explain(spec, call)),
            )
        }
        val approved = decision.await()
        gate = null
        _state.update { it.copy(pendingApproval = null) }
        return approved
    }

    /** Policy decision for a tool. Writes need confirmation when the setting asks for it. */
    private fun decisionFor(spec: ToolSpec): Decision {
        val decision = store.policyEngine().decide(spec)
        val confirmWrites = store.state.value.settings.confirmAllWrites
        return if (decision == Decision.ALLOW && confirmWrites && spec.sideEffect != SideEffect.READ) {
            Decision.ASK
        } else {
            decision
        }
    }

    private fun explain(spec: ToolSpec, call: ToolCall): String =
        spec.description + ": " + call.args.entries.joinToString(", ") { "${it.key} ${it.value}" }

    private suspend fun streamAnswer(text: String) {
        val id = nextId("m")
        append(Message(id, Role.AGENT, "", streaming = true))
        val words = (text + SIMULATED_SUFFIX).split(" ")
        var shown = ""
        for ((i, word) in words.withIndex()) {
            awaitRunning()
            delay(wordDelayMs)
            shown = if (i == 0) word else "$shown $word"
            setMessage(id) { it.copy(text = shown) }
        }
        setMessage(id) { it.copy(streaming = false) }
    }

    private fun finishTask(taskId: String, status: TaskStatus) =
        updateTask(taskId) { it.copy(status = status, finishedAtMs = now()) }

    private fun setTaskStatus(taskId: String, status: TaskStatus) =
        updateTask(taskId) { it.copy(status = status) }

    private fun setStep(taskId: String, stepId: String, transform: (Step) -> Step) =
        updateTask(taskId) { t -> t.copy(steps = t.steps.map { if (it.id == stepId) transform(it) else it }) }

    private fun updateTask(taskId: String, transform: (AgentTask) -> AgentTask) =
        _state.update { s -> s.copy(tasks = s.tasks.map { if (it.id == taskId) transform(it) else it }) }

    private fun setMessage(id: String, transform: (Message) -> Message) =
        _state.update { s -> s.copy(messages = s.messages.map { if (it.id == id) transform(it) else it }) }

    private fun append(message: Message) = _state.update { it.copy(messages = it.messages + message) }

    private suspend fun awaitRunning() {
        running.first { it }
    }

    private fun Step.skipIfOpen(): Step =
        if (status == StepStatus.PENDING || status == StepStatus.ACTIVE || status == StepStatus.AWAITING_APPROVAL) {
            copy(status = StepStatus.SKIPPED)
        } else {
            this
        }

    private fun nextId(prefix: String): String = "$prefix${++seq}"

    private fun now(): Long = System.currentTimeMillis()
}
