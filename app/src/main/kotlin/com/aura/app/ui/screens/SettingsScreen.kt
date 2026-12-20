package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.SectionHeader
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.theme.Space
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(store: AppStore, onOpenPermissions: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var confirmChat by remember { mutableStateOf(false) }
    val clearChat = LocalPlatform.current.clearChat
    val settings = s.settings

    AuraScreen(title = "Settings") { modifier ->
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item { SimulatedBadge() }

            item { SectionHeader("Agent behaviour") }
            item {
                AuraCard {
                    SwitchRow("Show execution trace", settings.showTrace) { v ->
                        store.updateSettings { it.copy(showTrace = v) }
                    }
                    SwitchRow("Confirm every write", settings.confirmAllWrites) { v ->
                        store.updateSettings { it.copy(confirmAllWrites = v) }
                    }
                    if (LocalPlatform.current.speak != null) {
                        SwitchRow("Speak replies", settings.speakReplies) { v ->
                            store.updateSettings { it.copy(speakReplies = v) }
                        }
                    }
                    Text("Max tool steps ${settings.maxToolSteps}", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = settings.maxToolSteps.toFloat(),
                        onValueChange = { v -> store.updateSettings { it.copy(maxToolSteps = v.roundToInt()) } },
                        valueRange = 1f..16f,
                        steps = 14,
                    )
                }
            }

            item { SectionHeader("Privacy") }
            item {
                AuraCard {
                    SwitchRow("Memory enabled", settings.memoryEnabled) { v ->
                        store.updateSettings { it.copy(memoryEnabled = v) }
                    }
                    Text(
                        if (LocalPlatform.current.simulated) "Nothing leaves this device in this build" else "Only model downloads use the network",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { SectionHeader("Permissions") }
            item {
                AuraCard(onClick = onOpenPermissions) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tool permissions", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Choose what AURA may run",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
            }

            item { SectionHeader("Data") }
            item {
                AuraCard {
                    Text(
                        "Clear memory removes all ${s.memories.size} saved items.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { confirmClear = true }) { Text("Clear memory") }
                }
            }

            if (clearChat != null) {
                item {
                    AuraCard {
                        Text(
                            "Clearing the conversation removes the saved chat history. Memory is kept.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = { confirmChat = true }) { Text("Clear conversation") }
                    }
                }
            }

            item { SectionHeader("About") }
            item {
                AuraCard {
                    Text(if (LocalPlatform.current.simulated) "Version 0.1.0 demo" else "Version 0.1.0", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (LocalPlatform.current.simulated) "Mockup: all actions are simulated" else "Models and tools run on this device",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (confirmChat) {
            AlertDialog(
                onDismissRequest = { confirmChat = false },
                title = { Text("Clear conversation?") },
                text = { Text("The saved chat history will be removed. Memory and notes are kept. This cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        clearChat?.invoke()
                        confirmChat = false
                    }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmChat = false }) { Text("Cancel") }
                },
            )
        }

        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("Clear all memory?") },
                text = { Text("This removes every saved memory item. It cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.clearMemories()
                        confirmClear = false
                    }) { Text("Clear") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
