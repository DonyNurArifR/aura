package com.aura.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import com.aura.app.data.AppStore
import com.aura.app.ui.components.ListRow
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.SwitchRow
import com.aura.app.ui.screens.CustomIconScreen
import com.aura.app.ui.screens.IconScreen

/** What is only on the phone: the version from the package, calendar, clock and contacts access, and the app-icon screens. */
@Composable
fun rememberAndroidHost(store: AppStore): HostExtras {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    return HostExtras(
        version = version,
        appAccess = { go -> PhoneAppRows(store, go) },
        appIcon = { go -> ListRow("App icon", currentAppIcon(context).name, onClick = { go("icon") }) },
        routes = { back, go ->
            composable("icon") { IconScreen(onBack = back, onCustom = { go("customicon") }) }
            composable("customicon") { CustomIconScreen(store, onBack = back) }
            composable("websearch") { com.aura.app.ui.screens.WebSearchScreen(store, onBack = back) }
        },
    )
}

@Composable
private fun PhoneAppRows(store: AppStore, go: (String) -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    if (LocalPlatform.current.requestPermissions == null) return
    AppAccessRow(
        "Let AURA use your calendar", "Read events and find free time. It asks before creating, changing or deleting.",
        "calendar", listOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR), s.settings.useCalendar,
    ) { v -> store.updateSettings { it.copy(useCalendar = v) } }
    AppAccessRow(
        "Let AURA set alarms and timers", "Opens your clock app with the alarm or timer filled in. It asks first.",
        "", emptyList(), s.settings.useClock,
    ) { v -> store.updateSettings { it.copy(useClock = v) } }
    AppAccessRow(
        "Let AURA use your contacts", "Find a contact, then open the dialer or a message draft. You press call or send. It asks first.",
        "contacts", listOf(android.Manifest.permission.READ_CONTACTS), s.settings.useContacts,
    ) { v -> store.updateSettings { it.copy(useContacts = v) } }
    // The web is the one thing here that leaves the phone, so the note says where requests go.
    val host = com.aura.core.WebSearchAddress.host(s.settings.searchAddress)
    SwitchRow(
        "Let AURA search the web",
        s.settings.useWeb,
        "Off by default. When on, AURA can search and read public pages, but it asks every time and shows the words or the address first. " +
            "Searches go to the search address you set; pages go to their own websites.",
    ) { v -> store.updateSettings { it.copy(useWeb = v) } }
    if (s.settings.useWeb) ListRow("Search address", host ?: "Not set. Searching needs one.", onClick = { go("websearch") })
}

/** A switch that lets AURA use one app. Turning it on first asks Android for [permissions], if any; a refusal leaves it off and says why. */
@Composable
private fun AppAccessRow(title: String, idleNote: String, what: String, permissions: List<String>, on: Boolean, set: (Boolean) -> Unit) {
    val context = LocalContext.current
    val platform = LocalPlatform.current
    var refused by remember { mutableStateOf(false) }
    var granted by remember { mutableStateOf(permissions.all { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) }
    val note = when {
        refused -> "Android did not give AURA $what access. Allow it in Android Settings, Apps, AURA, Permissions."
        on && !granted -> "$what access is off in Android Settings, so AURA cannot use it.".replaceFirstChar { it.uppercase() }
        else -> idleNote
    }
    SwitchRow(title, on && granted, note) { v ->
        refused = false
        when {
            !v -> set(false)
            granted -> set(true)
            else -> platform.requestPermissions?.invoke(permissions) { ok ->
                granted = ok
                refused = !ok
                if (ok) set(true)
            }
        }
    }
}
