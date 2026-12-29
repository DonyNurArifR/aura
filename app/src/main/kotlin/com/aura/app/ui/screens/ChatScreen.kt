package com.aura.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.MarkdownText
import com.aura.app.ui.components.PrimaryButton
import com.aura.app.ui.components.QuietButton
import com.aura.core.Message
import com.aura.app.ui.components.SecondaryButton
import com.aura.core.ToolResult
import com.aura.core.StepStatus
import com.aura.core.ApprovalRequest
import com.aura.core.AgentTask
import com.aura.core.Conversation
import com.aura.core.Role
import com.aura.core.askAndRead
import kotlinx.coroutines.launch

private val starters = listOf(
    "Explain something to me",
    "Help me write a short message",
    "Give me ideas for dinner tonight",
)

@Composable
fun ChatScreen(repository: ChatRepository, store: AppStore, onMenu: (() -> Unit)?, onModels: () -> Unit) {
    val session = repository.session
    val s by session.state.collectAsStateWithLifecycle()
    val st by store.state.collectAsStateWithLifecycle()
    val chatId by repository.currentId.collectAsStateWithLifecycle()
    val chats by repository.chats.collectAsStateWithLifecycle()
    val temporary by repository.temporary.collectAsStateWithLifecycle()
    val title = if (temporary) "Temporary chat" else chats.firstOrNull { it.id == chatId }?.title?.ifBlank { null } ?: "AURA"
    val platform = LocalPlatform.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    /** The user message being rewritten; the next send replaces it and what followed. */
    var editing by remember { mutableStateOf<Message?>(null) }
    /** The reply the user is reporting. */
    var reporting by remember { mutableStateOf<Message?>(null) }
    val listState = rememberLazyListState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    val working = s.activeTask != null
    val ready = st.activeModelId != null && st.modelStatus == null
    val copy: (String) -> Unit = { text -> scope.launch { clipboard.setClipEntry(clipEntryOf(text)) } }

    // Newest first: the list is laid out from the bottom, so a growing reply stays in view.
    val messages = remember(s.messages) { s.messages.filter { it.text.isNotEmpty() || it.taskId != null }.asReversed() }
    LaunchedEffect(messages.size, chatId) { listState.scrollToItem(0) }
    // Leaving a chat drops a half-made edit; it belonged to the other conversation.
    LaunchedEffect(chatId, temporary) { editing = null }
    // A temporary or unsaved chat has no id, so also drop an edit whose message is no longer in this conversation.
    LaunchedEffect(s.messages) {
        val e = editing
        if (e != null && s.messages.none { it.id == e.id }) { editing = null; input = "" }
    }
    val awayFromBottom by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 300 } }

    // Conversation mode: listen, answer, read the answer aloud, listen again. The person starts it and can stop it; it also ends by
    // itself (see Conversation), and leaving this screen cancels it, so the microphone is never open without this screen showing it.
    var talking by remember { mutableStateOf(false) }
    var talkPhase by remember { mutableStateOf("") }
    val hearOnce = platform.hearOnce
    val speakAndWait = platform.speakAndWait
    LaunchedEffect(talking) {
        if (!talking || hearOnce == null || speakAndWait == null) return@LaunchedEffect
        try {
            Conversation(
                active = { true },
                hear = { talkPhase = "Listening"; hearOnce() },
                ask = { text -> talkPhase = "Thinking"; session.askAndRead(text) },
                speak = { reply -> talkPhase = "Speaking"; speakAndWait(reply) },
            ).run()
        } finally {
            talking = false
            talkPhase = ""
        }
    }

    // Only a reply that finished while this screen was watching is read aloud, never an opened chat.
    var answering by remember { mutableStateOf(false) }
    LaunchedEffect(working) {
        val last = s.messages.lastOrNull()
        // In a conversation the loop below reads each reply itself.
        if (answering && !working && !talking && last?.role == Role.AGENT && !last.notice && st.settings.speakReplies) {
            platform.speak?.invoke(last.text)
        }
        answering = working
    }

    fun send(text: String) {
        if (text.isBlank() || working || !ready) return
        val rewriting = editing
        if (rewriting != null) session.edit(rewriting.id, text) else session.send(text)
        editing = null
        input = ""
        // Put the keyboard away so the whole reply is visible as it arrives.
        focus.clearFocus()
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = if (onMenu != null) 8.dp else Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, contentDescription = "Menu") }
            Column(Modifier.weight(1f).padding(horizontal = if (onMenu != null) 4.dp else 0.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                // Which model answers; one tap opens the list to change it, as in the other chat apps.
                st.models.firstOrNull { it.id == st.activeModelId }?.let { active ->
                    Text(
                        active.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClickLabel = "Change model", onClick = onModels).heightIn(min = 24.dp),
                    )
                }
            }
            // A shortcut for the most common action; hidden while there is nothing to leave.
            if (messages.isNotEmpty() && !working) {
                IconButton(onClick = { repository.newChat() }) { Icon(Icons.Outlined.Edit, contentDescription = "New chat") }
            }
        }
        val status = st.modelStatus ?: if (platform.simulated) "Demo: replies are scripted." else null
        status?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Margin),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Welcome(
                    needsModel = st.activeModelId == null,
                    temporary = temporary,
                    name = st.settings.callMe,
                    onModels = onModels,
                    onPick = { send(it) },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Margin, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Top),
                ) {
                    // Nothing written yet, or the model is still reasoning.
                    if (working && s.pendingApproval == null && s.messages.lastOrNull()?.streaming != true) {
                        item(key = "thinking") { Text("Thinking\u2026", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    itemsIndexed(messages, key = { _, m -> m.id }) { index, message ->
                        MessageItem(
                            message,
                            task = message.taskId?.let { s.task(it) },
                            onCopy = copy,
                            onRegenerate = if (index == 0 && !working && ready) session::regenerate else null,
                            onEdit = if (!working && ready) ({ editing = message; input = message.text }) else null,
                            onReport = if (LocalPlatform.current.share != null && !message.notice) ({ reporting = message }) else null,
                        )
                    }
                }
                if (awayFromBottom) {
                    SmallFloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) { Icon(Icons.Outlined.ArrowDownward, contentDescription = "Scroll to latest") }
                }
            }
        }

        s.pendingApproval?.let { request ->
            ApprovalCard(request, onAllow = session::approve, onDeny = session::deny)
        }

        editing?.let {
            Row(Modifier.fillMaxWidth().padding(start = Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Editing your message. Sending replaces it and the replies after it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { editing = null; input = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Cancel editing") }
            }
        }
        if (talking) {
            Row(Modifier.fillMaxWidth().padding(start = Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Conversation on${if (talkPhase.isNotEmpty()) ": $talkPhase" else ""}. It stops when you tap Stop, when you go quiet, or when AURA needs you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                QuietButton("Stop") { talking = false }
            }
        }
        reporting?.let { reply ->
            ReportSheet(
                onShare = { reason ->
                    val model = st.models.firstOrNull { it.id == st.activeModelId }?.displayName
                    platform.share?.invoke("Report of an AURA reply", com.aura.core.ReplyReport.build(reason, reply.text, model, platform.appVersion))
                    reporting = null
                },
                onDismiss = { reporting = null },
            )
        }
        Composer(
            input = input,
            onInput = { input = it },
            working = working,
            canSend = ready && input.isNotBlank(),
            onSend = { send(input) },
            onStop = session::cancel,
            onListen = platform.listen?.let { listen -> { listen { heard -> input = heard } } },
            onTalk = if (hearOnce != null && speakAndWait != null && ready && !talking && !working) ({ talking = true }) else null,
        )
    }
}

/** Asks why a reply is being reported, then hands a note to the share sheet. Nothing is sent by AURA. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReportSheet(onShare: (com.aura.core.ReplyReport.Reason) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf(com.aura.core.ReplyReport.Reason.UNSAFE) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().padding(Margin), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Report this reply", style = MaterialTheme.typography.titleLarge)
            Text(
                "AURA sends nothing. This opens your share sheet with a note that holds only this reply. " +
                    "You read it, remove anything private, and choose where it goes, or close it.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (option in com.aura.core.ReplyReport.Reason.entries) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = reason == option, onClick = { reason = option }, role = androidx.compose.ui.semantics.Role.RadioButton),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.RadioButton(selected = reason == option, onClick = null)
                    Text(option.label, Modifier.padding(start = 12.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Cancel", Modifier.weight(1f), onClick = onDismiss)
                PrimaryButton("Share note", Modifier.weight(1f).heightIn(min = 44.dp)) { onShare(reason) }
            }
        }
    }
}

@Composable
private fun Welcome(needsModel: Boolean, temporary: Boolean, name: String, onModels: () -> Unit, onPick: (String) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (needsModel) "Pick a model first" else if (temporary) "Temporary chat" else if (name.isNotBlank()) "Hello, $name" else "What do you need?",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            if (needsModel) {
                "AURA runs on this device. Download a model once, then chat without a connection."
            } else if (temporary) {
                "This chat is not saved. It is gone when you leave it."
            } else {
                "Your chats stay on this device."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (needsModel) {
            PrimaryButton("Choose a model", Modifier.padding(top = 8.dp), onModels)
        } else {
            starters.forEach { text ->
                Text(
                    text,
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                        .clickable { onPick(text) }
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                )
            }
        }
    }
}



/** A quiet icon under a message, like the other chat apps. The label is for screen readers and tests. */
@Composable
private fun ActionIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MessageItem(message: Message, task: AgentTask?, onCopy: (String) -> Unit, onRegenerate: (() -> Unit)?, onEdit: (() -> Unit)?, onReport: (() -> Unit)? = null) {
    if (message.role == Role.USER) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            SelectionContainer(
                Modifier.widthIn(max = 480.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Text(message.text) }
            Row(Modifier.offset(x = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionIcon(Icons.Outlined.ContentCopy, "Copy") { onCopy(message.text) }
                if (onEdit != null) ActionIcon(Icons.Outlined.Edit, "Edit", onEdit)
            }
        }
        return
    }
    // A task card: what the tools did, in order. It has no text of its own.
    if (message.taskId != null && message.text.isEmpty()) {
        TaskLines(task)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        if (message.notice) {
            Text(message.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            MarkdownText(message.text, onCopyCode = onCopy)
        }
        if (!message.streaming) {
            // Icon buttons carry 12 dp of inner padding; pull them back so the first icon lines up with the reply.
            Row(Modifier.offset(x = (-12).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!message.notice) ActionIcon(Icons.Outlined.ContentCopy, "Copy") { onCopy(message.text) }
                val speak = LocalPlatform.current.speak
                if (!message.notice && speak != null) ActionIcon(Icons.AutoMirrored.Outlined.VolumeUp, "Read aloud") { speak(message.text) }
                if (onRegenerate != null) ActionIcon(Icons.Outlined.Refresh, "Regenerate", onRegenerate)
                if (onReport != null) ActionIcon(Icons.Outlined.Flag, "Report this reply", onReport)
            }
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    working: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onListen: (() -> Unit)?,
    onTalk: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
            .padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            value = input,
            onValueChange = onInput,
            maxLines = 6,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.weight(1f).align(Alignment.CenterVertically).testTag("chat_input"),
            decorationBox = { field ->
                if (input.isEmpty()) Text("Ask AURA", color = MaterialTheme.colorScheme.onSurfaceVariant)
                field()
            },
        )
        if (onListen != null && !working) {
            IconButton(onClick = onListen) { Icon(Icons.Outlined.Mic, contentDescription = "Voice input") }
        }
        if (onTalk != null && !working) {
            IconButton(onClick = onTalk) { Icon(Icons.Outlined.RecordVoiceOver, contentDescription = "Start a conversation") }
        }
        if (working) {
            FilledIconButton(onClick = onStop, modifier = Modifier.testTag("stop_button")) {
                Icon(Icons.Outlined.Stop, contentDescription = "Stop")
            }
        } else {
            FilledIconButton(onClick = onSend, enabled = canSend, modifier = Modifier.testTag("send_button")) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Send")
            }
        }
    }
}

private fun toolLabel(tool: String) = when (tool) {
    "notes.search" -> "Search notes"
    "notes.create" -> "Create a note"
    "notes.update" -> "Change a note"
    "notes.delete" -> "Delete a note"
    else -> com.aura.core.ToolCatalog.byName(tool)?.description ?: tool
}

@Composable
private fun TaskLines(task: AgentTask?) {
    if (task == null || task.steps.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (step in task.steps) {
            val outcome = when (step.status) {
                StepStatus.DONE -> (step.result as? ToolResult.Success)?.summary ?: "Done"
                StepStatus.FAILED -> "Failed: " + ((step.result as? ToolResult.Failure)?.message ?: "unknown error")
                StepStatus.DENIED -> "Not done: you or your settings said no"
                StepStatus.AWAITING_APPROVAL -> "Waiting for you"
                StepStatus.ACTIVE -> "Working\u2026"
                else -> "Waiting"
            }
            Text(
                toolLabel(step.title) + " \u00B7 " + outcome,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ApprovalCard(request: ApprovalRequest, onAllow: () -> Unit, onDeny: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("AURA wants to", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(request.explanation)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Allow", onClick = onAllow)
            SecondaryButton("Don't allow", onClick = onDeny)
        }
    }
}
