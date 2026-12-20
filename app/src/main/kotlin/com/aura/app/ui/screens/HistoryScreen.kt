package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.mock.MockStore
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.EmptyState
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.components.StatusChip
import com.aura.app.ui.theme.LocalStatusColors
import com.aura.app.ui.theme.Space
import com.aura.core.AgentSession
import com.aura.core.AgentTask
import com.aura.core.Step
import com.aura.core.StepStatus
import com.aura.core.TaskStatus
import com.aura.core.ToolResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Filter(val label: String) { ALL("All"), SUCCEEDED("Succeeded"), FAILED("Failed") }

private enum class Tone { SUCCESS, FAILURE, NEUTRAL }

private data class HistoryRow(
    val key: String,
    val request: String,
    val outcome: String,
    val tone: Tone,
    val whenLabel: String,
    val durationLabel: String,
    val trace: List<String>,
)

@Composable
fun HistoryScreen(session: AgentSession, store: MockStore) {
    val sessionState by session.state.collectAsStateWithLifecycle()
    val storeState by store.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }

    val rows = remember(sessionState.tasks, storeState.history) {
        sessionRows(sessionState.tasks) + storeState.history.map { past ->
            HistoryRow(
                key = "h:${past.id}",
                request = past.request,
                outcome = past.outcome,
                tone = if (past.succeeded) Tone.SUCCESS else Tone.FAILURE,
                whenLabel = past.whenLabel,
                durationLabel = past.durationLabel,
                trace = past.trace,
            )
        }
    }
    val visible = rows.filter {
        when (filter) {
            Filter.ALL -> true
            Filter.SUCCEEDED -> it.tone == Tone.SUCCESS
            Filter.FAILED -> it.tone == Tone.FAILURE
        }
    }

    AuraScreen(title = "History", actions = { SimulatedBadge() }) { mod ->
        LazyColumn(
            mod.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Filter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                        )
                    }
                }
            }

            if (visible.isEmpty()) {
                item {
                    EmptyState(
                        title = when (filter) {
                            Filter.ALL -> "No finished tasks"
                            Filter.SUCCEEDED -> "No successful tasks yet"
                            Filter.FAILED -> "No failed tasks"
                        },
                        body = "Tasks appear here once AURA has finished them.",
                    )
                }
            } else {
                items(visible, key = { it.key }) { row ->
                    HistoryRowCard(
                        row = row,
                        expanded = expandedKey == row.key,
                        onToggle = { expandedKey = if (expandedKey == row.key) null else row.key },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRowCard(row: HistoryRow, expanded: Boolean, onToggle: () -> Unit) {
    val color = when (row.tone) {
        Tone.SUCCESS -> LocalStatusColors.current.success
        Tone.FAILURE -> MaterialTheme.colorScheme.error
        Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val meta = listOf(row.whenLabel, row.durationLabel).filter { it.isNotBlank() }.joinToString(" · ")
    AuraCard(onClick = onToggle) {
        Text(row.request, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            StatusChip(row.outcome, color)
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (expanded) "Hide trace" else "Show trace",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (row.trace.isEmpty()) {
                    Text("No steps recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                row.trace.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

/** Finished tasks from this session, newest first. */
private fun sessionRows(tasks: List<AgentTask>): List<HistoryRow> = tasks.asReversed().mapNotNull { task ->
    val (outcome, tone) = when (task.status) {
        TaskStatus.COMPLETED -> "Completed" to Tone.SUCCESS
        TaskStatus.FAILED -> "Failed" to Tone.FAILURE
        TaskStatus.CANCELLED -> "Cancelled" to Tone.NEUTRAL
        else -> return@mapNotNull null
    }
    HistoryRow(
        key = "s:${task.id}",
        request = task.request,
        outcome = outcome,
        tone = tone,
        whenLabel = formatWhen(task.startedAtMs),
        durationLabel = task.finishedAtMs?.let { formatDuration(it - task.startedAtMs) }.orEmpty(),
        trace = task.steps.map(::stepLine),
    )
}

private fun stepLine(step: Step): String {
    val tool = step.call?.tool ?: step.title
    val status = when (step.status) {
        StepStatus.PENDING -> "pending"
        StepStatus.ACTIVE -> "running"
        StepStatus.AWAITING_APPROVAL -> "waiting for approval"
        StepStatus.DONE -> "done"
        StepStatus.DENIED -> "denied by you"
        StepStatus.FAILED -> "failed"
        StepStatus.SKIPPED -> "skipped"
    }
    val result = when (val r = step.result) {
        null -> null
        is ToolResult.Success -> r.summary
        is ToolResult.HandedOff -> r.summary
        is ToolResult.Failure -> r.message
    }
    val duration = step.durationMs?.let { " · $it ms" }.orEmpty()
    return listOfNotNull(tool, status, result).joinToString(" · ") + duration
}

private fun formatWhen(ms: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))

private fun formatDuration(ms: Long): String =
    if (ms < 1000) "$ms ms" else "%.1f s".format(ms / 1000f)
