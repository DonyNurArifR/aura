package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.EmptyState
import com.aura.app.ui.components.SectionHeader
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.theme.Space
import kotlinx.coroutines.delay

@Composable
fun MemoryScreen(store: AppStore, onOpenNotes: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    val simulated = LocalPlatform.current.simulated
    val shareFolder = LocalPlatform.current.shareFolder
    var confirmClear by remember { mutableStateOf(false) }
    var rebuildingId by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    // Simulated rebuild: 20 ticks over about 2 seconds, no real indexing.
    LaunchedEffect(rebuildingId) {
        if (rebuildingId == null) return@LaunchedEffect
        progress = 0f
        repeat(20) { i ->
            delay(100)
            progress = (i + 1) / 20f
        }
        rebuildingId = null
    }

    AuraScreen(title = "Memory", actions = { SimulatedBadge() }) { mod ->
        LazyColumn(
            mod.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item {
                AuraCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Remember things", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Let AURA keep useful facts from your chats and sources.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = s.settings.memoryEnabled,
                            onCheckedChange = { on -> store.updateSettings { it.copy(memoryEnabled = on) } },
                        )
                    }
                }
            }

            item {
                AuraCard(onClick = onOpenNotes) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Notes", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${s.notes.size} notes saved in AURA",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
            }

            item { SectionHeader("What AURA remembers") }

            if (s.memories.isEmpty()) {
                item {
                    EmptyState(
                        title = "Nothing remembered yet",
                        body = "Facts AURA keeps from your chats and sources will appear here.",
                    )
                }
            } else {
                items(s.memories, key = { it.id }) { m ->
                    AuraCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.text, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${m.source} · ${m.addedLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { store.deleteMemory(m.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete memory")
                            }
                        }
                    }
                }
                item {
                    TextButton(
                        onClick = { confirmClear = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete all memories") }
                }
            }

            item { SectionHeader("Indexed sources") }

            if (shareFolder != null) {
                item { OutlinedButton(onClick = shareFolder) { Text("Share a folder") } }
            }

            if (s.sources.isEmpty()) {
                item {
                    EmptyState(
                        title = "No sources yet",
                        body = "Folders and apps you share with AURA will be listed here.",
                    )
                }
            } else {
                items(s.sources, key = { it.id }) { src ->
                    AuraCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(src.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${src.kind} · ${src.items} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = src.enabled,
                                onCheckedChange = { store.toggleSource(src.id) },
                            )
                        }
                        if (simulated) {
                            OutlinedButton(
                                onClick = { rebuildingId = src.id },
                                enabled = src.enabled && rebuildingId == null,
                            ) { Text("Rebuild index") }
                        }
                        if (rebuildingId == src.id) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all memories?") },
            text = { Text("AURA will forget everything listed here. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    store.clearMemories()
                    confirmClear = false
                }) { Text("Delete all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}
