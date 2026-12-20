package com.aura.app.live

import com.aura.app.data.PastTask
import com.aura.core.AgentTask
import com.aura.core.SessionState
import com.aura.core.StepStatus
import com.aura.core.TaskStatus
import com.aura.core.ToolResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun AgentTask.isFinished() =
    status == TaskStatus.COMPLETED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED

/** Traces carry tool names and statuses only, no argument or result content. */
private fun AgentTask.trace(): List<String> = steps.map { step ->
    val outcome = when (step.result) {
        is ToolResult.HandedOff -> "handed off, not verified"
        else -> step.status.name.lowercase().replace('_', ' ')
    }
    "${step.call?.tool}  $outcome" + (step.durationMs?.let { "  $it ms" } ?: "")
}

/** Writes each finished task once, and keeps a journal of the running one so a killed process is noticed. */
class History(private val store: LiveStore, private val journal: File) {
    private val recorded = mutableSetOf<String>()

    /** Call at start-up: a journal left behind means the process died during a task. */
    fun recoverInterrupted() {
        if (!journal.exists()) return
        runCatching {
            val j = JSONObject(journal.readText())
            val trace = j.getJSONArray("trace")
            store.recover(
                PastTask(
                    "i" + System.currentTimeMillis(), j.getString("request"),
                    if (j.optBoolean("ran")) "Interrupted. Check whether the last step happened" else "Interrupted before anything ran",
                    false, j.getString("when"), "",
                    (0 until trace.length()).map { trace.getString(it) },
                ),
            )
        }
        journal.delete()
    }

    /** Called by the runtime before and after every tool, and on every state change. */
    fun observe(state: SessionState) {
        val task = state.tasks.lastOrNull() ?: return
        if (!task.isFinished()) {
            // A task killed while waiting for approval is still worth a record.
            if (task.steps.isNotEmpty()) {
                val ran = task.steps.any { it.status == StepStatus.ACTIVE || it.status == StepStatus.DONE }
                journal.writeText(
                    JSONObject().put("request", task.request).put("when", store.dateLabel())
                        .put("trace", JSONArray(task.trace())).put("ran", ran).toString(),
                )
            }
        } else if (recorded.add(task.id)) {
            val succeeded = task.status == TaskStatus.COMPLETED && task.steps.none { it.status == StepStatus.FAILED }
            val millis = (task.finishedAtMs ?: task.startedAtMs) - task.startedAtMs
            store.remember(
                PastTask(
                    "p${task.startedAtMs}", task.request,
                    if (task.status == TaskStatus.COMPLETED && !succeeded) "Completed with errors"
                    else task.status.name.lowercase().replaceFirstChar { it.uppercase() },
                    succeeded,
                    store.dateLabel(), "%.1f s".format(millis / 1000f), task.trace(),
                ),
            )
            journal.delete()
        }
    }
}
