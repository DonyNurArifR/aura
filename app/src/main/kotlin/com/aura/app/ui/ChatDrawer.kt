package com.aura.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.Chat
import com.aura.app.data.ChatList
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.RenameSheet

/**
 * The chat list that sits beside the conversation: new chat, search, chats grouped by when they were
 * used, and the other screens at the bottom. A side drawer on phones, always visible on wide screens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDrawer(
    repository: ChatRepository,
    showNotes: Boolean,
    onNewChat: () -> Unit,
    onTemporary: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onGo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chats by repository.chats.collectAsStateWithLifecycle()
    val currentId by repository.currentId.collectAsStateWithLifecycle()
    val share = LocalPlatform.current.share
    var query by rememberSaveable { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<Chat?>(null) }
    var deleting by remember { mutableStateOf<Chat?>(null) }

    val shown by remember(chats, query) { derivedStateOf { ChatList.search(chats, query) } }
    val today = java.time.LocalDate.now()
    val groups = remember(shown, today) { ChatList.group(shown, System.currentTimeMillis()) }

    Column(modifier.fillMaxSize()) {
        Text("AURA", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = Margin, top = 20.dp, bottom = 8.dp))
        DrawerRow("New chat", onClick = onNewChat) {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DrawerRow("Temporary chat", onClick = onTemporary) {
            Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        SearchField(query, { query = it })

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
            if (groups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        if (query.isBlank()) "No chats yet." else "No chats match.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Margin, vertical = 16.dp),
                    )
                }
            }
            groups.forEach { group ->
                item(key = "label-" + group.label) {
                    Text(
                        group.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Margin, end = Margin, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(group.chats, key = { it.id }) { chat ->
                    val selected = chat.id == currentId
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .combinedClickable(role = Role.Button, onClick = { onOpenChat(chat.id) }, onLongClick = { menuFor = chat.id })
                            .heightIn(min = 48.dp)
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chat.pinned) {
                            Icon(
                                Icons.Outlined.PushPin, contentDescription = "Pinned",
                                modifier = Modifier.padding(end = 8.dp).size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            chat.title.ifBlank { "Untitled" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Box {
                            IconButton(onClick = { menuFor = chat.id }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "More options for ${chat.title}")
                            }
                            DropdownMenu(expanded = menuFor == chat.id, onDismissRequest = { menuFor = null }) {
                                DropdownMenuItem(text = { Text("Rename") }, onClick = { menuFor = null; renaming = chat })
                                DropdownMenuItem(
                                    text = { Text(if (chat.pinned) "Unpin" else "Pin") },
                                    onClick = { menuFor = null; repository.pin(chat.id, !chat.pinned) },
                                )
                                if (share != null) {
                                    DropdownMenuItem(text = { Text("Share") }, onClick = {
                                        menuFor = null
                                        repository.export(chat.id)?.let { share(chat.title, it) }
                                    })
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuFor = null; deleting = chat },
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = Margin, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DrawerRow("Models", onClick = { onGo("models") })
            if (showNotes) DrawerRow("Notes", onClick = { onGo("notes") })
            DrawerRow("Settings", onClick = { onGo("settings") })
        }
    }

    renaming?.let { chat ->
        RenameSheet("Rename chat", chat.title, onConfirm = { repository.rename(chat.id, it) }, onDismiss = { renaming = null })
    }
    deleting?.let { chat ->
        ConfirmSheet(
            title = "Delete this chat?",
            body = "\"${chat.title}\" is removed from this device. This cannot be undone.",
            verb = "Delete",
            onConfirm = { repository.delete(chat.id) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun DrawerRow(label: String, onClick: () -> Unit, icon: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.invoke()
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    // The box can take focus only after the user touches it, so opening the drawer never raises the keyboard.
    var armed by remember { mutableStateOf(false) }
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(armed) { if (armed) runCatching { requester.requestFocus() } }
    Row(
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                armed = true
            }
        }.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            .heightIn(min = 44.dp).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = { onQuery(it.take(80)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                .focusRequester(requester)
                .focusProperties { canFocus = armed }
                .onFocusChanged { if (!it.isFocused) armed = false },
            decorationBox = { field ->
                if (query.isEmpty()) Text("Search chats", color = MaterialTheme.colorScheme.onSurfaceVariant)
                field()
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
        }
    }
}
