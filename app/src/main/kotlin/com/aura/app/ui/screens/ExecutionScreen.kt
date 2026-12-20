package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.EmptyState
import com.aura.app.ui.components.SectionHeader
import com.aura.app.ui.components.StatusChip
import com.aura.app.ui.theme.LocalStatusColors
import com.aura.app.ui.theme.Space
import com.aura.core.AgentSession
import com.aura.core.AgentTask
import com.aura.core.Step
import com.aura.core.TaskStatus
import com.aura.core.ToolResult

@Composable
fun ExecutionScreen(session: AgentSession, taskId: String, onBack: () -> Unit) {
    val s by session.state.collectAsStateWithLifecycle()
    AuraScreen(title = "Task", onBack = onBack) { modifier ->
        val task = s.task(taskId)
        LazyColumn(
            modifier.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            if (task == null) {
                item { EmptyState("Task not found", "This task is not in the current session.") }
            } else {
                item { TaskHeader(task) }
                if (!task.status.isTerminal && s.activeTask?.id == task.id) {
                    item { TaskControls(session, task.status) }
                }
                val approval = s.pendingApproval?.takeIf { it.taskId == task.id }
                if (approval != null) {
                    item { ApprovalCard(approval, session) }
                }
                item { SectionHeader("Plan") }
                if (task.steps.isEmpty()) {
                    item {
                        Text(
                            "No plan yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(task.steps, key = { _, step -> step.id }) { index, step ->
                    StepCard(index + 1, step)
                }
            }
        }
    }
}

@Composable
private fun TaskHeader(task: AgentTask) {
    AuraCard {
        Text(task.request, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            StatusChip(taskStatusLabel(task.status), taskStatusColor(task.status))
            task.finishedAtMs?.let { end ->
                Text(
                    "Took ${"%.1f".format((end - task.startedAtMs) / 1000.0)} s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StepCard(number: Int, step: Step) {
    AuraCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(
                "Step $number. ${step.title}",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            StatusChip(stepLabel(step.status), stepColor(step.status), stepIcon(step.status))
        }
        step.call?.let { call ->
            Text(
                "Tool: ${call.tool}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            call.args.forEach { (key, value) ->
                Text("$key: $value", style = MaterialTheme.typography.bodyMedium)
            }
        }
        step.result?.let { ResultLine(it) }
        step.durationMs?.let { ms ->
            Text(
                "Duration: ${"%.1f".format(ms / 1000.0)} s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ResultLine(result: ToolResult) {
    val colors = LocalStatusColors.current
    val (label, detail, color) = when (result) {
        is ToolResult.Success -> Triple("Done", result.summary, colors.success)
        is ToolResult.HandedOff -> Triple("Handed off, not verified", result.summary, colors.warning)
        is ToolResult.Failure -> Triple(
            "Failed",
            if (result.retryable) "${result.message} You can retry." else result.message,
            MaterialTheme.colorScheme.error,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
}
