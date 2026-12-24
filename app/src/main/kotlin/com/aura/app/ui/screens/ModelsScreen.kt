package com.aura.app.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.StoreState
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.QuietButton
import com.aura.app.ui.components.SecondaryButton
import com.aura.app.ui.components.SectionLabel
import com.aura.core.Capability
import com.aura.core.InstallState
import com.aura.core.ModelInfo
import com.aura.core.VoiceCatalog
import com.aura.core.VoiceKind
import com.aura.core.VoiceModel
import java.util.Locale

@Composable
fun ModelsScreen(store: AppStore, onBack: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    val platform = LocalPlatform.current
    var removing by remember { mutableStateOf<ModelInfo?>(null) }
    var removingVoice by remember { mutableStateOf<VoiceModel?>(null) }
    // An embedding model cannot chat: it only lets search match meaning, so it has its own section and no Use button.
    val chatModels = s.models.filter { Capability.EMBEDDING !in it.capabilities }
    val searchModels = s.models.filter { Capability.EMBEDDING in it.capabilities }
    val (installed, available) = chatModels.partition { s.installs[it.id] == InstallState.Installed }
    // Only while nothing is installed: the first model in the list that this device can take.
    val recommended = if (installed.isEmpty()) available.firstOrNull { store.unavailableReason(it.id) == null }?.id else null

    Page("Models", onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (installed.isNotEmpty()) item { SectionLabel("On this device") }
            items(installed, key = { it.id }) { ModelRows(it, s, store) { removing = it } }
            if (available.isNotEmpty()) item { SectionLabel("Available") }
            items(available, key = { it.id }) { ModelRows(it, s, store, recommended = it.id == recommended) { removing = it } }
            if (searchModels.isNotEmpty()) item { SectionLabel("Search") }
            items(searchModels, key = { it.id }) { ModelRows(it, s, store, searchModel = true) { removing = it } }
            if (s.voiceInstalls.isNotEmpty()) {
                item { SectionLabel("Voice") }
                items(VoiceCatalog.entries, key = { "voice-${it.id}" }) { VoiceRows(it, s, store) { removingVoice = it } }
            }
            platform.pickModelFile?.let { pick ->
                item {
                    SectionLabel("Your own model")
                    ListRow(
                        "Import model file",
                        s.importStatus ?: "A .litertlm file from your device. It is not checked or tested.",
                        onClick = pick,
                    )
                }
            }
            item {
                Text(
                    if (platform.simulated) {
                        "Demo: downloads are simulated."
                    } else {
                        "Downloaded from Hugging Face and checked before use."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Margin),
                )
            }
        }
    }

    removingVoice?.let { voice ->
        ConfirmSheet(
            title = "Remove ${voice.displayName}?",
            body = "The voice model is deleted from this device. You can download it again.",
            verb = "Remove",
            onConfirm = { store.removeVoice(voice.id) },
            onDismiss = { removingVoice = null },
        )
    }

    removing?.let { model ->
        ConfirmSheet(
            title = "Remove ${model.displayName}?",
            body = if (model.family == "Imported") {
                "The imported file is deleted from this device. Your original is not touched."
            } else {
                "The model is deleted from this device. You can download it again."
            },
            verb = "Remove",
            onConfirm = { store.remove(model.id) },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun ModelRows(
    model: ModelInfo,
    s: StoreState,
    store: AppStore,
    recommended: Boolean = false,
    searchModel: Boolean = false,
    onRemove: () -> Unit,
) {
    val install = s.installs[model.id] ?: InstallState.NotInstalled
    val platform = LocalPlatform.current
    val download = {
        platform.beforeDownload()
        store.install(model.id)
    }
    val ram = if (model.minRamGb > 0) "needs ${model.minRamGb} GB RAM" else "not tested"
    val facts = "${gb(model.sizeBytes)} GB \u00B7 $ram \u00B7 ${model.license}"
    // Known before the tap: no point offering a download the device cannot take.
    val blocked = if (install == InstallState.NotInstalled) store.unavailableReason(model.id) else null
    val note = when (install) {
        is InstallState.Downloading -> "Downloading ${(install.progress * 100).toInt()}%"
        InstallState.Verifying -> "Checking the file"
        is InstallState.Failed -> install.reason
        InstallState.Installed -> if (!searchModel && s.activeModelId == model.id) "In use \u00B7 $facts" else if (searchModel) "Installed \u00B7 $facts" else facts
        InstallState.NotInstalled -> (if (recommended) "Recommended for this device\n" else "") + "${model.description}\n$facts" + (blocked?.let { "\n$it" } ?: "")
    }
    ListRow(model.displayName, note) {
        when (install) {
            InstallState.NotInstalled -> SecondaryButton("Get", enabled = blocked == null, onClick = download)
            is InstallState.Failed -> SecondaryButton("Retry", onClick = download)
            is InstallState.Downloading -> QuietButton("Cancel") { store.cancelInstall(model.id) }
            InstallState.Verifying -> Unit
            InstallState.Installed -> {
                if (searchModel) Unit
                else if (s.activeModelId != model.id) SecondaryButton("Use") { store.select(model.id) }
                else QuietButton("Unload") { store.unload() }
                QuietButton("Remove", danger = true, onClick = onRemove)
            }
        }
    }
    if (install is InstallState.Downloading) {
        LinearProgressIndicator(
            progress = { install.progress },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 2.dp),
            drawStopIndicator = {},
        )
    } else if (install == InstallState.Verifying) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 2.dp))
    }
}

/** One voice model: what it does, its size and licence, and Get, Use or Remove. Everything it needs is checked after download. */
@Composable
private fun VoiceRows(model: VoiceModel, s: StoreState, store: AppStore, onRemove: () -> Unit) {
    val install = s.voiceInstalls[model.id] ?: InstallState.NotInstalled
    val platform = LocalPlatform.current
    val download = {
        platform.beforeDownload()
        store.installVoice(model.id)
    }
    val role = if (model.kind == VoiceKind.LISTEN) "Listens" else "Speaks"
    val inUse = (if (model.kind == VoiceKind.LISTEN) s.settings.listenModel else s.settings.speakModel) == model.id
    val facts = "$role \u00B7 ${model.languages} \u00B7 ${mb(model.sizeBytes)} MB \u00B7 ${model.license}"
    val note = when (install) {
        is InstallState.Downloading -> "Downloading ${(install.progress * 100).toInt()}%"
        InstallState.Verifying -> "Checking the file"
        is InstallState.Failed -> install.reason
        InstallState.Installed -> if (inUse) "In use \u00B7 $facts" else facts
        InstallState.NotInstalled -> "${model.description}\n$facts"
    }
    ListRow(model.displayName, note) {
        when (install) {
            InstallState.NotInstalled -> SecondaryButton("Get", onClick = download)
            is InstallState.Failed -> SecondaryButton("Retry", onClick = download)
            is InstallState.Downloading -> QuietButton("Cancel") { store.cancelVoice(model.id) }
            InstallState.Verifying -> Unit
            InstallState.Installed -> {
                if (!inUse) SecondaryButton("Use") { store.useVoice(model.id) }
                QuietButton("Remove", danger = true, onClick = onRemove)
            }
        }
    }
    if (install is InstallState.Downloading) {
        LinearProgressIndicator(
            progress = { install.progress },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 2.dp),
            drawStopIndicator = {},
        )
    } else if (install == InstallState.Verifying) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 2.dp))
    }
}

private fun mb(bytes: Long): String = (bytes / 1_000_000).toString()

private fun gb(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / 1_000_000_000.0)
