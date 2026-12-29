package com.aura.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** What the running build can do. Screens read this instead of knowing which flavour they are in. */
data class Platform(
    val simulated: Boolean = true,
    /** Listens once and returns the text, or null when this device has no on-device recogniser. */
    val listen: (((String) -> Unit) -> Unit)? = null,
    /** Reads text aloud with a voice that works offline, or null when this device has none. */
    val speak: ((String) -> Unit)? = null,
    /**
     * For conversation mode, which needs both voices on the device: listens once and returns what was heard (null when nothing was),
     * and reads text aloud and returns when it has finished. Null when either voice model is missing or this build has no voice.
     */
    val hearOnce: (suspend () -> String?)? = null,
    val speakAndWait: (suspend (String) -> Unit)? = null,
    /** Called when a download is about to start, to ask for what its progress notice needs. */
    val beforeDownload: () -> Unit = {},
    /** Opens the file picker for a model file, or null when this build cannot import one. */
    val pickModelFile: (() -> Unit)? = null,
    /** Opens the system share sheet with a title and some text, or null when this build cannot. */
    val share: ((title: String, text: String) -> Unit)? = null,
    /** Asks for Android permissions and reports whether all were granted, or null when this build cannot ask. */
    val requestPermissions: ((permissions: List<String>, onResult: (Boolean) -> Unit) -> Unit)? = null,
    /** Whether this build has the tool. The permissions screen lists only the ones it has. */
    val hasTool: (com.aura.core.ToolSpec) -> Boolean = { true },
    /** The version shown to the user, put in a report of a reply. */
    val appVersion: String = "",
)

val LocalPlatform = staticCompositionLocalOf { Platform() }

/** Side margin of every page. */
val Margin = 20.dp

/** An inner page: a back button, then a large title. */
@Composable
fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
        }
        Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = Margin, vertical = 8.dp))
        content()
    }
}

/** The one list element: a title, an optional note, one control, and a hairline below. */
@Composable
fun ListRow(
    title: String,
    note: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = Margin, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (note != null) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            trailing()
        }
        HorizontalDivider(Modifier.padding(horizontal = Margin), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    ListRow(title, note, onClick = { onChange(!checked) }) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = Margin, end = Margin, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = PrimaryButton(text, modifier, true, onClick)

@Composable
fun PrimaryButton(text: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, modifier.height(44.dp), enabled = enabled) { Text(text) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, modifier.height(44.dp), enabled = enabled, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Text(text) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick,
        modifier,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        ),
    ) { Text(text) }
}

/** Asks before something is destroyed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(title: String, body: String, verb: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().padding(Margin), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Cancel", Modifier.weight(1f), onClick = onDismiss)
                PrimaryButton(verb, Modifier.weight(1f).heightIn(min = 44.dp)) {
                    onDismiss()
                    onConfirm()
                }
            }
        }
    }
}

/** Asks for a new name for something. Nothing changes until the user confirms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenameSheet(title: String, current: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().padding(Margin), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(80) },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Cancel", Modifier.weight(1f), onClick = onDismiss)
                PrimaryButton("Save", Modifier.weight(1f), enabled = text.isNotBlank()) {
                    onDismiss()
                    onConfirm(text)
                }
            }
        }
    }
}

/** A title and a few exclusive choices side by side. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceRow(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (label, key) ->
                SegmentedButton(
                    selected = key == selected,
                    onClick = { onSelect(key) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    label = { Text(label, maxLines = 1) },
                )
            }
        }
    }
}
