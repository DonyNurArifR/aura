package com.aura.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aura.app.ui.appIconList
import com.aura.app.ui.chooseAppIcon
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.currentAppIcon

@Composable
fun IconScreen(onBack: () -> Unit, onCustom: () -> Unit = {}) {
    val context = LocalContext.current
    var chosen by remember { mutableIntStateOf(currentAppIcon(context).id) }
    val ink = MaterialTheme.colorScheme.onSurface

    Page("App icon", onBack) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 96.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Margin, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(appIconList, key = { it.id }) { icon ->
                val selected = icon.id == chosen
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.RadioButton) {
                            chooseAppIcon(context, icon)
                            chosen = icon.id
                        }
                        .semantics {
                            this.selected = selected
                            contentDescription = icon.name + if (selected) ", in use" else ""
                        },
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF0E0E0E))
                            .border(if (selected) 3.dp else 1.dp, if (selected) ink else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
                    ) {
                        Image(painterResource(icon.drawable), contentDescription = null, modifier = Modifier.fillMaxSize())
                    }
                    Text(
                        icon.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) ink else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            item(key = "custom") {
                val mine = remember { com.aura.app.ui.CustomIconStore.load(context) }
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onCustom)
                        .semantics { contentDescription = if (mine == null) "Make your own icon" else "Your own icon, change it" },
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val shape = RoundedCornerShape(24.dp)
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        if (mine != null) {
                            val bitmap = remember(mine) { com.aura.app.ui.CustomIconStore.render(mine, 256).asImageBitmap() }
                            Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
                        } else {
                            Text("+", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        if (mine == null) "Make your own" else "Your own",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(
                    "The icon changes on your home screen and in the app list. Some launchers take a moment, and a shortcut you added yourself may need to be added again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}
