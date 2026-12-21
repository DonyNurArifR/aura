package com.aura.app.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.Chat
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import java.text.DateFormat
import java.util.Date

@Composable
fun ChatsScreen(repository: ChatRepository, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val chats by repository.chats.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Chat?>(null) }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Page("Chats", onBack) {
        if (chats.isEmpty()) {
            Text("No chats yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Margin))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(chats, key = { it.id }) { chat ->
                ListRow(chat.title, format.format(Date(chat.updatedAtMs)), onClick = { onOpen(chat.id) }) {
                    IconButton(onClick = { deleting = chat }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete ${chat.title}")
                    }
                }
            }
        }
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
