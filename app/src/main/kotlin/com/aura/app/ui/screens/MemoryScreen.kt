package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.MemoryItem
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.SecondaryButton
import com.aura.app.ui.components.SwitchRow
import com.aura.core.Personalization

/** Facts AURA keeps about the user. Written by the user, or saved by AURA after the user said yes. All on this device. */
@Composable
fun MemoryScreen(store: AppStore, onBack: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<MemoryItem?>(null) }
    var clearing by remember { mutableStateOf(false) }

    Page("Memory", onBack) {
        Column(Modifier.fillMaxSize()) {
            SwitchRow(
                "Use memory", s.settings.memoryEnabled,
                "New conversations start with these facts. AURA asks before it saves one.",
            ) { v -> store.updateSettings { it.copy(memoryEnabled = v) } }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(Personalization.MAX_FACT) },
                    singleLine = true,
                    label = { Text("Something to remember") },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton("Add", enabled = text.isNotBlank()) {
                    store.addMemory(text)
                    text = ""
                }
            }
            if (s.memories.isEmpty()) {
                Text(
                    "Nothing remembered yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Margin),
                )
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(s.memories, key = { it.id }) { fact ->
                    ListRow(fact.text, "${fact.source} \u00B7 ${fact.addedLabel}") {
                        IconButton(onClick = { deleting = fact }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Forget: ${fact.text}")
                        }
                    }
                }
            }
            if (s.memories.isNotEmpty()) {
                SecondaryButton("Forget everything", Modifier.padding(Margin)) { clearing = true }
            }
        }
    }

    deleting?.let { fact ->
        ConfirmSheet(
            title = "Forget this?",
            body = "\"${fact.text}\" is removed from this device.",
            verb = "Forget",
            onConfirm = { store.deleteMemory(fact.id) },
            onDismiss = { deleting = null },
        )
    }
    if (clearing) {
        ConfirmSheet(
            title = "Forget everything?",
            body = "All ${s.memories.size} remembered facts are removed from this device. This cannot be undone.",
            verb = "Forget all",
            onConfirm = { store.clearMemories() },
            onDismiss = { clearing = false },
        )
    }
}
