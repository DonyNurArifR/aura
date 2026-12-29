package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.QuietButton
import com.aura.app.ui.components.SectionLabel
import com.aura.app.ui.components.SwitchRow
import com.aura.app.ui.components.ChoiceRow

@Composable
fun SettingsScreen(repository: ChatRepository, store: AppStore, onBack: () -> Unit, version: String = "", appAccess: @Composable () -> Unit = {}, appIcon: @Composable () -> Unit = {}, updates: @Composable () -> Unit = {}, onPersonalize: () -> Unit = {}, onMemory: () -> Unit = {}, onPermissions: () -> Unit = {}, onLicences: () -> Unit = {}) {
    val s by store.state.collectAsStateWithLifecycle()
    val chats by repository.chats.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    val platform = LocalPlatform.current

    Page("Settings", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ListRow(
                "Personalize",
                if (s.settings.callMe.isEmpty() && s.settings.replyStyle.isEmpty()) "Your name and how AURA should reply" else "On",
                onClick = onPersonalize,
            )
            ListRow(
                "Memory",
                if (!s.settings.memoryEnabled) "Off" else if (s.memories.isEmpty()) "Facts AURA keeps about you" else "${s.memories.size} remembered",
                onClick = onMemory,
            )
            if (!platform.simulated) ListRow("Permissions", "What AURA may do, tool by tool", onClick = onPermissions)
            SectionLabel("Appearance")
            ChoiceRow("Theme", listOf("System" to "system", "Light" to "light", "Dark" to "dark"), s.settings.theme) { v ->
                store.updateSettings { it.copy(theme = v) }
            }
            ChoiceRow(
                "Text size",
                listOf("Small" to "small", "Default" to "default", "Large" to "large", "Larger" to "larger"),
                s.settings.textSize,
            ) { v -> store.updateSettings { it.copy(textSize = v) } }
            SectionLabel("Replies")
            if (platform.speak != null) {
                SwitchRow("Speak replies", s.settings.speakReplies, "Uses a voice that works offline") { v ->
                    store.updateSettings { it.copy(speakReplies = v) }
                }
            }
            if (!platform.simulated) {
                SwitchRow("Name chats for me", s.settings.autoTitle, "After the first reply the model writes a short title. It takes a few seconds and only runs when nothing else is.") { v ->
                    store.updateSettings { it.copy(autoTitle = v) }
                }
                SwitchRow("Let AURA use your notes", s.settings.useNotes, "Search, create, change and delete notes. It asks before changing or deleting.") { v ->
                    store.updateSettings { it.copy(useNotes = v) }
                }
            }
            if (!platform.simulated) appAccess()
            SwitchRow("Use GPU", s.settings.useGpu, "Faster where this device supports it") { v ->
                store.updateSettings { it.copy(useGpu = v) }
            }
            appIcon()
            updates()
            if (chats.isNotEmpty() && platform.share != null) {
                QuietButton("Export all chats", Modifier.padding(horizontal = Margin / 2)) {
                    repository.exportAll()?.let { platform.share("AURA chats", it) }
                }
            }
            if (chats.isNotEmpty()) {
                QuietButton("Delete all chats", Modifier.padding(horizontal = Margin / 2, vertical = Margin), danger = true) {
                    confirming = true
                }
            }
            ListRow("Open-source notices", "The work AURA is built on, and its licences", onClick = onLicences)
            Text(
                "Version $version. Chats stay on this device. " +
                    when {
                        s.settings.useWeb && s.settings.checkUpdates -> "Model downloads use the network, and so do the web searches and pages you approve, and the update check."
                        s.settings.useWeb -> "Model downloads use the network, and so do the web searches and pages you approve."
                        s.settings.checkUpdates -> "Model downloads and the update check use the network."
                        else -> "Only model downloads use the network."
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Margin),
            )
        }
    }

    if (confirming) {
        ConfirmSheet(
            title = "Delete all chats?",
            body = "Every saved chat is removed from this device. This cannot be undone.",
            verb = "Delete",
            onConfirm = repository::deleteAll,
            onDismiss = { confirming = false },
        )
    }
}
