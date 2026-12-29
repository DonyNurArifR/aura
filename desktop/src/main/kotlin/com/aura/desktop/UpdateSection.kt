package com.aura.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aura.app.data.AppStore
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.PrimaryButton
import com.aura.app.ui.components.QuietButton
import com.aura.app.ui.components.SectionLabel
import com.aura.app.ui.components.SwitchRow
import com.aura.core.UpdateFeed

/** The update rows in Settings. Everything shown here is text: release notes are never drawn as markup or followed. */
@Composable
fun UpdateSection(controller: UpdateController, store: AppStore, onQuit: () -> Unit) {
    val ui by controller.state.collectAsState()
    val settings by store.state.collectAsState()
    SectionLabel("Updates")
    SwitchRow(
        "Check for updates",
        settings.settings.checkUpdates,
        "Off by default. When on, AURA asks ${UpdateFeed.ENDPOINT} once when it starts, and no more than once a day. " +
            "The request carries only the name and version (${UpdateFeed.userAgent(AURA_VERSION)}).",
    ) { v -> store.updateSettings { it.copy(checkUpdates = v) } }
    Column(Modifier.padding(horizontal = Margin)) {
        QuietButton("Check now") { controller.checkNow() }
        when (val s = ui) {
            UpdateUi.Idle -> Unit
            UpdateUi.Checking -> Line("Checking...")
            is UpdateUi.UpToDate -> Line("You're on the latest version (${s.version}).")
            UpdateUi.NoRelease -> Line("No release was found.")
            is UpdateUi.Failed -> Line(s.message)
            is UpdateUi.Available -> {
                Line("Version ${s.info.version} is available.")
                if (s.info.notes.isNotEmpty()) Line(s.info.notes)
                s.installNote?.let { Line(it) }
                Row {
                    QuietButton("Open release page") { controller.openReleasePage() }
                    if (s.installNote == null) PrimaryButton("Download and install") { controller.downloadAndVerify() }
                }
            }
            is UpdateUi.Downloading -> Line(
                "Downloading version ${s.info.version}" + if (s.total > 0) " (${s.done * 100 / s.total}%)" else "...",
            )
            is UpdateUi.AskToInstall -> Line("Verified. Waiting for your answer.")
            is UpdateUi.Installing -> Line("Starting the installer...")
        }
    }
    (ui as? UpdateUi.AskToInstall)?.let { ask ->
        val p = ask.prepared
        ConfirmSheet(
            title = "Install version ${p.info.version} now?",
            body = "The app will close.\n\nFile: ${p.asset.name}\nSize: ${p.asset.size / 1_000_000} MB\nFrom: ${p.asset.url}\n\n" +
                "It was checked against AURA's signature and checksum before this question.",
            verb = "Install",
            onConfirm = { controller.approveInstall(onQuit) },
            onDismiss = { controller.cancelInstall() },
        )
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
}
