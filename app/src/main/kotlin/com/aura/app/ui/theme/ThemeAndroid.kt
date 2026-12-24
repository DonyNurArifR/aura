package com.aura.app.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.aura.app.data.AppStore

/** The chosen theme, with the status and navigation bars drawn to match it. */
@Composable
fun AuraThemed(activity: ComponentActivity, store: AppStore, content: @Composable () -> Unit) {
    AuraThemed(store, onDark = { dark ->
        val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        activity.enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
    }, content)
}
