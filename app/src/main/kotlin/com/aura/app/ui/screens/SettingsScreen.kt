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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.currentAppIcon
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.QuietButton
import com.aura.app.ui.components.SectionLabel
import com.aura.app.ui.components.SwitchRow
import com.aura.app.ui.components.ChoiceRow

@Composable
fun SettingsScreen(repository: ChatRepository, store: AppStore, onBack: () -> Unit, onIcon: () -> Unit = {}, onPersonalize: () -> Unit = {}) {
    val s by store.state.collectAsStateWithLifecycle()
    val chats by repository.chats.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    val platform = LocalPlatform.current
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }

    Page("Settings", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ListRow(
                "Personalize",
                if (s.settings.callMe.isEmpty() && s.settings.replyStyle.isEmpty()) "Your name and how AURA should reply" else "On",
                onClick = onPersonalize,
            )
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
                SwitchRow("Let AURA use your notes", s.settings.useNotes, "Search, create, change and delete notes. It asks before changing or deleting.") { v ->
                    store.updateSettings { it.copy(useNotes = v) }
                }
            }
            if (!platform.simulated && platform.requestPermissions != null) {
                val calendarPermissions = listOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)
                var refused by remember { mutableStateOf(false) }
                var granted by remember { mutableStateOf(calendarPermissions.all { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) }
                val note = when {
                    refused -> "Android did not give AURA calendar access. Allow it in Android Settings, Apps, AURA, Permissions."
                    s.settings.useCalendar && !granted -> "Calendar access is off in Android Settings, so AURA cannot use it."
                    else -> "Read events and find free time. It asks before creating, changing or deleting."
                }
                SwitchRow("Let AURA use your calendar", s.settings.useCalendar && granted, note) { v ->
                    refused = false
                    if (!v) {
                        store.updateSettings { it.copy(useCalendar = false) }
                    } else if (granted) {
                        store.updateSettings { it.copy(useCalendar = true) }
                    } else {
                        platform.requestPermissions(calendarPermissions) { ok ->
                            granted = ok
                            refused = !ok
                            if (ok) store.updateSettings { it.copy(useCalendar = true) }
                        }
                    }
                }
            }
            SwitchRow("Use GPU", s.settings.useGpu, "Faster where this device supports it") { v ->
                store.updateSettings { it.copy(useGpu = v) }
            }
            ListRow("App icon", currentAppIcon(context).name, onClick = onIcon)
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
            Text(
                "Version $version. Chats stay on this device. Only model downloads use the network.",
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
