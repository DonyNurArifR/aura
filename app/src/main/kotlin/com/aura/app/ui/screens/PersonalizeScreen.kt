package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.PrimaryButton
import com.aura.app.ui.components.QuietButton
import com.aura.core.Personalization

/** What AURA calls the user and how they want replies written. Typed by the user, kept on this device. */
@Composable
fun PersonalizeScreen(store: AppStore, onBack: () -> Unit) {
    val saved by store.state.collectAsStateWithLifecycle()
    val settings = saved.settings
    var name by rememberSaveable { mutableStateOf(settings.callMe) }
    var style by rememberSaveable { mutableStateOf(settings.replyStyle) }
    val changed = Personalization.clean(name, Personalization.MAX_NAME) != settings.callMe ||
        Personalization.clean(style, Personalization.MAX_STYLE) != settings.replyStyle

    Page("Personalize", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Margin),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Written by you and kept on this device. AURA reads it when a new conversation starts. " +
                    "It changes tone and format only, never what AURA is allowed to do.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Personalization.MAX_NAME) },
                singleLine = true,
                label = { Text("What should AURA call you?") },
                supportingText = { Text("${name.length}/${Personalization.MAX_NAME}") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = style,
                onValueChange = { style = it.take(Personalization.MAX_STYLE) },
                minLines = 4,
                label = { Text("How should AURA reply?") },
                placeholder = { Text("Short answers. No emoji. Explain it as if I am new to it.") },
                supportingText = { Text("${style.length}/${Personalization.MAX_STYLE}") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save", Modifier, changed) {
                    store.updateSettings {
                        it.copy(
                            callMe = Personalization.clean(name, Personalization.MAX_NAME),
                            replyStyle = Personalization.clean(style, Personalization.MAX_STYLE),
                        )
                    }
                }
                if (settings.callMe.isNotEmpty() || settings.replyStyle.isNotEmpty()) {
                    QuietButton("Clear", danger = true) {
                        name = ""
                        style = ""
                        store.updateSettings { it.copy(callMe = "", replyStyle = "") }
                    }
                }
            }
        }
    }
}
