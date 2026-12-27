package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.SectionLabel

/** One piece of other people's work that AURA uses. Keep in step with `docs/THIRD_PARTY.md`. */
internal class Notice(val name: String, val licence: String, val use: String)

internal val CODE_NOTICES = listOf(
    Notice("LiteRT-LM", "Apache-2.0", "Runs the chat model on this device."),
    Notice("Compose Multiplatform and Jetpack Compose", "Apache-2.0", "Draws the screens."),
    Notice("Charms", "Apache-2.0", "The on-device vector database used for search by meaning (phone)."),
    Notice("sherpa-onnx", "Apache-2.0", "Speech engine for listening and speaking (phone)."),
    Notice("ONNX Runtime", "MIT", "Runs the speech models. Built from source with telemetry turned off (phone)."),
    Notice("marauders-scrape", "MIT or Apache-2.0", "Reads web pages when you turn the web on and allow a request (phone). Its Rust libraries and the Public Suffix List (MPL-2.0) have their own notices in the source repository."),
    Notice("org.json", "JSON licence", "Reads and writes the saved data files."),
)

internal val MODEL_NOTICES = listOf(
    Notice("Moonshine tiny", "MIT", "Listening, English. Downloaded in the app and checked against a fixed hash."),
    Notice("Whisper tiny", "MIT", "Listening, many languages. Downloaded in the app and checked against a fixed hash."),
    Notice("Kokoro", "Apache-2.0", "Speaking, English. Downloaded in the app and checked against a fixed hash."),
)

/**
 * The open-source work AURA is built on and the models it can download. The licence texts are in each project; the exact
 * files and hashes are in the repository (`docs/THIRD_PARTY.md`). Chat models show their own licence in Models.
 */
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    Page("Open-source notices", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "AURA is built on the work below. Nothing here sends data anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Margin),
            )
            SectionLabel("Code")
            CODE_NOTICES.forEach { ListRow(it.name, "${it.licence}. ${it.use}") }
            SectionLabel("Speech models")
            MODEL_NOTICES.forEach { ListRow(it.name, "${it.licence}. ${it.use}") }
            SectionLabel("Chat models")
            Text(
                "Gemma, Qwen, Phi, SmolLM, Granite and DeepSeek each have their own licence. It is shown on the model in Models before you download it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Margin),
            )
        }
    }
}
