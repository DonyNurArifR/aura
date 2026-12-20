package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.components.StatusChip
import com.aura.app.ui.theme.LocalStatusColors
import com.aura.app.ui.theme.Space
import com.aura.core.AgentSession
import com.aura.core.AgentTask
import com.aura.core.ApprovalRequest
import com.aura.core.Message
import com.aura.core.Role
import com.aura.core.SessionState
import com.aura.core.SideEffect
import com.aura.core.Step
import com.aura.core.StepStatus
import com.aura.core.TaskStatus

private val suggestions = listOf(
    "Check my calendar tomorrow",
    "Schedule a meeting Friday at 3 PM",
    "Find my project architecture note",
    "Ask Steven if he's free and book it",
    "Call my manager",
    "Find the report I downloaded",
)

@Composable
fun AssistantScreen(session: AgentSession, store: AppStore, onOpenTask: (String) -> Unit) {
    val s by session.state.collectAsStateWithLifecycle()
    val st by store.state.collectAsStateWithLifecycle()
    val model = st.models.firstOrNull { it.id == st.activeModelId }
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var voiceNote by remember { mutableStateOf(false) }
    val platform = LocalPlatform.current
    // Messages already finished when this screen first appears are not read aloud; only later ones are.
    val spoken = remember { s.messages.filter { !it.streaming }.map { it.id }.toMutableSet() }

    LaunchedEffect(s.messages.size, s.messages.lastOrNull()?.text) {
        if (s.messages.isNotEmpty()) listState.animateScrollToItem(s.messages.lastIndex)
    }

    LaunchedEffect(s.messages) {
        for (message in s.messages) {
            if (message.role != Role.AGENT || message.streaming || message.text.isBlank()) continue
            if (!spoken.add(message.id)) continue
            if (st.settings.speakReplies) platform.speak?.invoke(message.text)
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        session.send(text)
        input = ""
        voiceNote = false
    }

    AuraScreen(title = "AURA") { modifier ->
        Column(modifier.fillMaxSize()) {
            // Header line: active model, on-device claim (simulated in this mockup).
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Text(
                    model?.displayName ?: "No model selected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusChip("On device", LocalStatusColors.current.success)
                SimulatedBadge()
            }
            st.modelStatus?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalStatusColors.current.warning,
                    modifier = Modifier.padding(horizontal = Space.l),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                if (s.messages.isEmpty()) {
                    item { EmptyIntro(onPick = { session.send(it) }) }
                } else {
                    items(s.messages, key = { it.id }) { message ->
                        MessageItem(message, s, st.settings.showTrace, onOpenTask)
                    }
                }
            }

            s.pendingApproval?.let { approval ->
                ApprovalCard(
                    approval,
                    session,
                    Modifier
                        .padding(horizontal = Space.l, vertical = Space.xs)
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            s.activeTask?.let { task ->
                TaskControls(session, task.status, Modifier.padding(horizontal = Space.l))
            }

            Column(
                Modifier.fillMaxWidth().padding(Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                if (voiceNote) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Text(
                            "Voice input is simulated",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SimulatedBadge()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f).testTag("chat_input"),
                        placeholder = { Text("Ask AURA") },
                        maxLines = 4,
                    )
                    if (platform.simulated || platform.listen != null) {
                        IconButton(onClick = {
                            val listen = platform.listen
                            if (listen != null) {
                                listen { input = it }
                            } else {
                                input = "Check my calendar tomorrow"
                                voiceNote = true
                            }
                        }) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Voice input")
                        }
                    }
                    IconButton(
                        onClick = { send() },
                        enabled = input.isNotBlank(),
                        modifier = Modifier.testTag("send_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyIntro(onPick: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text("Your intelligence. Your device. Your rules.", style = MaterialTheme.typography.titleMedium)
        Text(
            "Ask AURA to check, find or prepare something. Actions that change things wait for your approval.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        suggestions.forEach { text ->
            AssistChip(
                onClick = { onPick(text) },
                label = { Text(text) },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            )
        }
    }
}

@Composable
private fun MessageItem(message: Message, state: SessionState, showTrace: Boolean, onOpenTask: (String) -> Unit) {
    val isUser = message.role == Role.USER
    val task = message.taskId?.let { state.task(it) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        if (message.text.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(max = 320.dp),
            ) {
                Text(
                    text = if (message.streaming) message.text + " \u258D" else message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = Space.l, vertical = Space.m),
                )
            }
        }
        if (task != null) TaskCard(task, showTrace, onOpenTask)
    }
}

@Composable
private fun TaskCard(task: AgentTask, showTrace: Boolean, onOpenTask: (String) -> Unit) {
    AuraCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(
                task.request,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            StatusChip(taskStatusLabel(task.status), taskStatusColor(task.status))
        }
        if (showTrace) task.steps.forEach { step -> StepLine(step) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { onOpenTask(task.id) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Details")
            }
        }
    }
}

@Composable
private fun StepLine(step: Step) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Icon(
            stepIcon(step.status),
            contentDescription = stepLabel(step.status),
            tint = stepColor(step.status),
            modifier = Modifier.size(18.dp),
        )
        Text(step.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

/** Approval card. Shared with ExecutionScreen. */
@Composable
internal fun ApprovalCard(approval: ApprovalRequest, session: AgentSession, modifier: Modifier = Modifier) {
    AuraCard(modifier = modifier) {
        Text(
            "Approval needed",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(approval.call.tool, style = MaterialTheme.typography.titleMedium)
        Text(approval.explanation, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            StatusChip(sideEffectLabel(approval.sideEffect), sideEffectColor(approval.sideEffect))
            SimulatedBadge()
        }
        if (approval.call.args.isEmpty()) {
            Text("No arguments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        approval.call.args.forEach { (key, value) ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    key,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 96.dp),
                )
                Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End)) {
            OutlinedButton(
                onClick = { session.deny() },
                modifier = Modifier.testTag("deny_button").defaultMinSize(minHeight = 48.dp),
            ) { Text("Deny") }
            Button(
                onClick = { session.approve() },
                modifier = Modifier.testTag("approve_button").defaultMinSize(minHeight = 48.dp),
            ) { Text("Approve") }
        }
    }
}

/** Pause or Resume, and Stop. Shared with ExecutionScreen. */
@Composable
internal fun TaskControls(session: AgentSession, status: TaskStatus, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        if (status == TaskStatus.PAUSED) {
            OutlinedButton(onClick = { session.resume() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Resume")
            }
        } else {
            OutlinedButton(onClick = { session.pause() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Pause")
            }
        }
        OutlinedButton(onClick = { session.cancel() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Stop")
        }
    }
}

internal val TaskStatus.isTerminal: Boolean
    get() = this == TaskStatus.COMPLETED || this == TaskStatus.FAILED || this == TaskStatus.CANCELLED

internal fun taskStatusLabel(status: TaskStatus): String = when (status) {
    TaskStatus.PLANNING -> "Planning"
    TaskStatus.RUNNING -> "Running"
    TaskStatus.AWAITING_APPROVAL -> "Needs approval"
    TaskStatus.PAUSED -> "Paused"
    TaskStatus.COMPLETED -> "Completed"
    TaskStatus.FAILED -> "Failed"
    TaskStatus.CANCELLED -> "Stopped"
}

@Composable
internal fun taskStatusColor(status: TaskStatus): Color {
    val colors = LocalStatusColors.current
    return when (status) {
        TaskStatus.COMPLETED -> colors.success
        TaskStatus.FAILED -> MaterialTheme.colorScheme.error
        TaskStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        TaskStatus.AWAITING_APPROVAL, TaskStatus.PAUSED -> colors.warning
        TaskStatus.PLANNING, TaskStatus.RUNNING -> MaterialTheme.colorScheme.primary
    }
}

internal fun stepLabel(status: StepStatus): String = when (status) {
    StepStatus.PENDING -> "Pending"
    StepStatus.ACTIVE -> "Running"
    StepStatus.AWAITING_APPROVAL -> "Needs approval"
    StepStatus.DONE -> "Done"
    StepStatus.DENIED -> "Denied"
    StepStatus.FAILED -> "Failed"
    StepStatus.SKIPPED -> "Skipped"
}

internal fun stepIcon(status: StepStatus): ImageVector = when (status) {
    StepStatus.PENDING -> Icons.Outlined.RadioButtonUnchecked
    StepStatus.ACTIVE -> Icons.Outlined.Sync
    StepStatus.AWAITING_APPROVAL -> Icons.Outlined.Lock
    StepStatus.DONE -> Icons.Outlined.CheckCircle
    StepStatus.DENIED -> Icons.Outlined.Block
    StepStatus.FAILED -> Icons.Outlined.ErrorOutline
    StepStatus.SKIPPED -> Icons.Outlined.RemoveCircleOutline
}

@Composable
internal fun stepColor(status: StepStatus): Color {
    val colors = LocalStatusColors.current
    return when (status) {
        StepStatus.DONE -> colors.success
        StepStatus.FAILED, StepStatus.DENIED -> MaterialTheme.colorScheme.error
        StepStatus.AWAITING_APPROVAL -> colors.warning
        StepStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        StepStatus.PENDING, StepStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun sideEffectLabel(effect: SideEffect): String = when (effect) {
    SideEffect.READ -> "Reads data"
    SideEffect.WRITE -> "Changes data"
    SideEffect.DELETE -> "Deletes data"
    SideEffect.COMMUNICATE -> "Sends or opens a message"
}

@Composable
private fun sideEffectColor(effect: SideEffect): Color = when (effect) {
    SideEffect.READ -> LocalStatusColors.current.success
    SideEffect.DELETE -> MaterialTheme.colorScheme.error
    SideEffect.WRITE, SideEffect.COMMUNICATE -> LocalStatusColors.current.warning
}
