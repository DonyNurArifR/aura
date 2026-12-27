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
import com.aura.core.WebSearchAddress

/** The search address web.search sends words to. Written by the user, kept on this device. There is no built-in search engine. */
@Composable
fun WebSearchScreen(store: AppStore, onBack: () -> Unit) {
    val saved by store.state.collectAsStateWithLifecycle()
    val current = saved.settings.searchAddress
    var address by rememberSaveable { mutableStateOf(current) }
    val problem = WebSearchAddress.problem(address)
    val changed = address.trim() != current

    Page("Search address", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Margin),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "AURA has no search engine of its own. Give it the address of a SearXNG-compatible search that answers in JSON, " +
                    "with {query} where the words go. When AURA searches, the words go to this address and nowhere else, " +
                    "and only after you allow it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(512) },
                singleLine = true,
                isError = problem != null,
                label = { Text("Search address") },
                placeholder = { Text("https://search.example.org/search?q={query}&format=json") },
                supportingText = { Text(problem ?: "It must start with https://. A search at a private or local address is refused.") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save", Modifier, changed && problem == null) {
                    store.updateSettings { it.copy(searchAddress = address.trim()) }
                }
                if (current.isNotEmpty()) {
                    QuietButton("Clear", danger = true) {
                        address = ""
                        store.updateSettings { it.copy(searchAddress = "") }
                    }
                }
            }
        }
    }
}
