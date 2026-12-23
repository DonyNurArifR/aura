package com.aura.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.aura.app.data.AppStore
import com.aura.app.ui.CustomIconStore
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.PrimaryButton
import com.aura.app.ui.components.SecondaryButton
import com.aura.core.CustomIcon
import com.aura.core.IconDesign
import com.aura.core.IconDesigner
import kotlinx.coroutines.launch

/** The single icon slot the user designs. It can be redrawn as often as they like. */
@Composable
fun CustomIconScreen(store: AppStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(CustomIconStore.load(context)) }
    var draft by remember { mutableStateOf<CustomIcon?>(null) }
    var request by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val shown = draft ?: saved

    fun draw() {
        if (working || request.isBlank()) return
        working = true
        message = null
        scope.launch {
            when (val result = store.designIcon(request)) {
                is IconDesign.Ready -> draft = result.icon
                is IconDesign.Failed -> message = result.reason
            }
            working = false
        }
    }

    Page("Your own icon", onBack) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Margin),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Describe an icon and the model on this device draws it. There is one slot, and you can change it as often as you like.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val outline = MaterialTheme.colorScheme.outlineVariant
                if (shown != null) {
                    val bitmap = remember(shown) { CustomIconStore.render(shown, 512).asImageBitmap() }
                    Image(
                        bitmap, contentDescription = if (draft != null) "Your new icon, not saved yet" else "Your saved icon",
                        modifier = Modifier.size(168.dp).clip(RoundedCornerShape(40.dp)).border(1.dp, outline, RoundedCornerShape(40.dp)),
                    )
                } else {
                    Box(
                        Modifier.size(168.dp).clip(RoundedCornerShape(40.dp)).border(1.dp, outline, RoundedCornerShape(40.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text("Nothing yet", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            OutlinedTextField(
                value = request,
                onValueChange = { request = it.take(IconDesigner.MAX_REQUEST) },
                label = { Text("What should it look like?") },
                placeholder = { Text("A crescent moon with a star") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                minLines = 2,
                enabled = !working,
            )
            PrimaryButton(
                if (working) "Drawing…" else if (shown == null) "Draw it" else "Draw again",
                Modifier.fillMaxWidth(),
                enabled = !working && request.isNotBlank(),
            ) { draw() }
            if (draft != null) {
                PrimaryButton("Use this icon", Modifier.fillMaxWidth(), enabled = !working) {
                    val icon = draft ?: return@PrimaryButton
                    if (!CustomIconStore.save(context, icon)) {
                        message = "Could not save the icon. Nothing was changed."
                        return@PrimaryButton
                    }
                    saved = icon
                    draft = null
                    message = when {
                        CustomIconStore.isPinned(context) -> if (CustomIconStore.pin(context, icon)) "Saved. Your home screen icon was updated." else "Saved, but the home screen icon could not be updated."
                        CustomIconStore.pin(context, icon) -> "Saved. Confirm in the box your launcher shows to add it to the home screen."
                        else -> "Saved. This launcher cannot add shortcuts, so the icon is only kept in AURA."
                    }
                }
            } else if (saved != null) {
                SecondaryButton("Add to home screen", Modifier.fillMaxWidth()) {
                    val icon = saved ?: return@SecondaryButton
                    message = if (CustomIconStore.pin(context, icon)) {
                        if (CustomIconStore.isPinned(context)) "Your home screen icon was updated." else "Confirm in the box your launcher shows."
                    } else "This launcher cannot add shortcuts."
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "It is added next to the AURA icon as a home screen shortcut, because Android cannot change the app's own icon to a new picture. You can remove the other AURA icon from the home screen if you only want yours. Your words and the drawing stay on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}
