package com.aura.core

import kotlinx.coroutines.flow.StateFlow

enum class TaskStatus { PLANNING, RUNNING, AWAITING_APPROVAL, PAUSED, COMPLETED, FAILED, CANCELLED }

enum class StepStatus { PENDING, ACTIVE, AWAITING_APPROVAL, DONE, DENIED, FAILED, SKIPPED }

data class Step(
    val id: String,
    val title: String,
    val status: StepStatus = StepStatus.PENDING,
    val call: ToolCall? = null,
    val result: ToolResult? = null,
    val durationMs: Long? = null,
)

data class AgentTask(
    val id: String,
    val request: String,
    val status: TaskStatus,
    val steps: List<Step> = emptyList(),
    val startedAtMs: Long = 0,
    val finishedAtMs: Long? = null,
)

enum class Role { USER, AGENT }

data class Message(
    val id: String,
    val role: Role,
    val text: String,
    val streaming: Boolean = false,
    /** Set when this message belongs to a task; UI renders the task card with it. */
    val taskId: String? = null,
    /** Written by the app, not the model: an error or a stop. Never shown to the model as its own words. */
    val notice: Boolean = false,
)

data class ApprovalRequest(
    val taskId: String,
    val stepId: String,
    val call: ToolCall,
    val sideEffect: SideEffect,
    val explanation: String,
)

data class SessionState(
    val messages: List<Message> = emptyList(),
    /** All tasks of this session, oldest first. */
    val tasks: List<AgentTask> = emptyList(),
    val pendingApproval: ApprovalRequest? = null,
    /** Notes about the part of this chat that no longer fits the model. Empty when there are none. */
    val summary: String = "",
    /** Id of the last message the notes cover. The notes count only while that message is still in the chat. */
    val summaryThrough: String = "",
) {
    val activeTask: AgentTask?
        get() = tasks.lastOrNull {
            it.status != TaskStatus.COMPLETED && it.status != TaskStatus.FAILED && it.status != TaskStatus.CANCELLED
        }

    fun task(id: String): AgentTask? = tasks.firstOrNull { it.id == id }
}

/** What the UI talks to. The mockup and the real runtime both implement it. */
interface AgentSession {
    val state: StateFlow<SessionState>
    fun send(text: String)
    fun approve()
    fun deny()
    fun pause()
    fun resume()
    fun cancel()
}
