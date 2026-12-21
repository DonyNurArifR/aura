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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.NoteItem
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page

/** The notes AURA keeps for you. You can delete them here whether or not AURA may use them. */
@Composable
fun NotesScreen(store: AppStore, onBack: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<NoteItem?>(null) }
    LaunchedEffect(Unit) { store.refreshNotes() }

    Page("Notes", onBack) {
        if (s.notes.isEmpty()) {
            Text(
                "No notes yet. Turn on \"Let AURA use your notes\" in Settings, then ask it to write one down.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Margin),
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(s.notes, key = { it.id }) { note ->
                ListRow(note.title.ifBlank { "Untitled" }, note.body.take(160)) {
                    IconButton(onClick = { deleting = note }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete ${note.title}")
                    }
                }
            }
        }
    }

    deleting?.let { note ->
        ConfirmSheet(
            title = "Delete this note?",
            body = "\"${note.title.ifBlank { "Untitled" }}\" is removed from this device. This cannot be undone.",
            verb = "Delete",
            onConfirm = { store.deleteNote(note.id) },
            onDismiss = { deleting = null },
        )
    }
}
