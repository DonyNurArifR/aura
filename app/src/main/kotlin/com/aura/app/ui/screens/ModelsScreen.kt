package com.aura.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.Settings
import com.aura.app.data.StoreState
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.EmptyState
import com.aura.app.ui.components.SectionHeader
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.components.StatusChip
import com.aura.app.ui.theme.LocalStatusColors
import com.aura.app.ui.theme.Space
import com.aura.core.Capability
import com.aura.core.InstallState
import com.aura.core.ModelInfo
import kotlin.math.roundToInt

@Composable
fun ModelsScreen(store: AppStore) {
    val s by store.state.collectAsStateWithLifecycle()
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeTarget by remember { mutableStateOf<ModelInfo?>(null) }
    val installed = s.models.filter { s.installs[it.id] == InstallState.Installed }
    val available = s.models.filter { s.installs[it.id] != InstallState.Installed }

    AuraScreen(title = "Models") { modifier ->
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    SimulatedBadge()
                    Text(
                        if (LocalPlatform.current.simulated) "Downloads are simulated" else "Downloaded from Hugging Face. Checked before use.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.models.isEmpty()) {
                item { EmptyState(title = "No models", body = "The model catalogue is empty.") }
            }
            item { SectionHeader("Installed") }
            if (installed.isEmpty()) {
                item { Text("No models installed.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(installed, key = { it.id }) { model ->
                ModelCard(
                    model = model,
                    s = s,
                    store = store,
                    expanded = expandedId == model.id,
                    onToggle = { expandedId = if (expandedId == model.id) null else model.id },
                    onRemove = { removeTarget = model },
                )
            }
            item { SectionHeader("Available") }
            if (available.isEmpty()) {
                item { Text("All models are installed.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(available, key = { it.id }) { model ->
                ModelCard(
                    model = model,
                    s = s,
                    store = store,
                    expanded = expandedId == model.id,
                    onToggle = { expandedId = if (expandedId == model.id) null else model.id },
                    onRemove = { removeTarget = model },
                )
            }
        }

        removeTarget?.let { model ->
            AlertDialog(
                onDismissRequest = { removeTarget = null },
                title = { Text("Remove ${model.displayName}?") },
                text = { Text("The model is deleted from this device.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.remove(model.id)
                        removeTarget = null
                    }) { Text("Remove") }
                },
                dismissButton = {
                    TextButton(onClick = { removeTarget = null }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun ModelCard(
    model: ModelInfo,
    s: StoreState,
    store: AppStore,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val install = s.installs[model.id] ?: InstallState.NotInstalled
    val active = s.activeModelId == model.id
    val colors = LocalStatusColors.current

    AuraCard(onClick = onToggle) {
        Text(model.displayName, style = MaterialTheme.typography.titleMedium)
        Text(
            "${gb(model.sizeBytes)} GB · needs ${model.minRamGb} GB RAM",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            model.capabilities.sortedBy { it.ordinal }.forEach { cap ->
                StatusChip(cap.label(), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (Capability.TOOL_CALLING !in model.capabilities) {
                StatusChip("Cannot run tools", colors.warning)
            }
        }

        InstallControls(model = model, install = install, active = active, store = store, onRemove = onRemove)

        if (expanded) {
            Text(model.description, style = MaterialTheme.typography.bodyMedium)
            Text("Licence: ${model.license}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Context window: ${"%,d".format(model.contextTokens)} tokens",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (Capability.TOOL_CALLING !in model.capabilities) {
                Text("Cannot run tools: this model has no tool calling.", color = colors.warning)
            }
            if (active) {
                RuntimeConfig(settings = s.settings, store = store)
            } else {
                Text(
                    "Use this model to change its runtime settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun InstallControls(
    model: ModelInfo,
    install: InstallState,
    active: Boolean,
    store: AppStore,
    onRemove: () -> Unit,
) {
    val colors = LocalStatusColors.current
    when (install) {
        InstallState.NotInstalled -> Button(onClick = { store.install(model.id) }) { Text("Download") }

        is InstallState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            LinearProgressIndicator(progress = { install.progress }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Downloading ${(install.progress * 100).toInt()}%", modifier = Modifier.weight(1f))
                TextButton(onClick = { store.cancelInstall(model.id) }) { Text("Cancel") }
            }
        }

        InstallState.Verifying -> Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text("Verifying", style = MaterialTheme.typography.labelSmall)
        }

        InstallState.Installed -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            when {
                // An embedding model cannot chat, so it has no "Use" action.
                Capability.EMBEDDING in model.capabilities -> StatusChip("Installed", colors.success)
                active -> StatusChip("Active", colors.success)
                else -> OutlinedButton(onClick = { store.select(model.id) }) { Text("Use") }
            }
            TextButton(onClick = onRemove) { Text("Remove") }
        }

        is InstallState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(install.reason, color = MaterialTheme.colorScheme.error)
            Button(onClick = { store.install(model.id) }) { Text("Retry") }
        }
    }
}

@Composable
private fun RuntimeConfig(settings: Settings, store: AppStore) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionHeader("Runtime for active model")
        Text("Temperature ${"%.2f".format(settings.temperature)}", style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = settings.temperature,
            onValueChange = { v -> store.updateSettings { it.copy(temperature = v) } },
            valueRange = 0f..1f,
        )
        Text("Max tool steps ${settings.maxToolSteps}", style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = settings.maxToolSteps.toFloat(),
            onValueChange = { v -> store.updateSettings { it.copy(maxToolSteps = v.roundToInt()) } },
            valueRange = 1f..16f,
            steps = 14,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Use GPU", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = settings.useGpu,
                onCheckedChange = { v -> store.updateSettings { it.copy(useGpu = v) } },
            )
        }
    }
}

private fun gb(bytes: Long): String = "%.1f".format(bytes / 1_000_000_000.0)

private fun Capability.label(): String = when (this) {
    Capability.TEXT -> "Text"
    Capability.TOOL_CALLING -> "Tools"
    Capability.VISION -> "Vision"
    Capability.AUDIO -> "Audio"
    Capability.THINKING -> "Thinking"
    Capability.EMBEDDING -> "Search"
}
