package com.aura.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.ui.components.LocalPlatform
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aura.app.data.AppStore
import com.aura.app.ui.screens.AssistantScreen
import com.aura.app.ui.screens.ExecutionScreen
import com.aura.app.ui.screens.HistoryScreen
import com.aura.app.ui.screens.MemoryScreen
import com.aura.app.ui.screens.NotesScreen
import com.aura.app.ui.screens.ModelsScreen
import com.aura.app.ui.screens.PermissionsScreen
import com.aura.app.ui.screens.SettingsScreen
import com.aura.core.AgentSession

private enum class Tab(val route: String, val label: String) {
    ASSISTANT("assistant", "Assistant"),
    HISTORY("history", "History"),
    MEMORY("memory", "Memory"),
    MODELS("models", "Models"),
    SETTINGS("settings", "Settings"),
}

@Composable
fun AppNav(session: AgentSession, store: AppStore) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val storeState by store.state.collectAsStateWithLifecycle()
    val platform = LocalPlatform.current.copy(simulated = storeState.simulated)
    CompositionLocalProvider(LocalPlatform provides platform) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                when (tab) {
                                    Tab.ASSISTANT -> Icons.Outlined.AutoAwesome
                                    Tab.HISTORY -> Icons.Outlined.History
                                    Tab.MEMORY -> Icons.Outlined.Psychology
                                    Tab.MODELS -> Icons.Outlined.Memory
                                    Tab.SETTINGS -> Icons.Outlined.Settings
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            nav,
            startDestination = Tab.ASSISTANT.route,
            modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())
                
                .consumeWindowInsets(PaddingValues(bottom = padding.calculateBottomPadding())).imePadding(),
        ) {
            composable(Tab.ASSISTANT.route) {
                AssistantScreen(session, store, onOpenTask = { nav.navigate("execution/$it") })
            }
            composable("execution/{taskId}") { back ->
                ExecutionScreen(session, taskId = back.arguments?.getString("taskId").orEmpty(), onBack = { nav.popBackStack() })
            }
            composable(Tab.HISTORY.route) { HistoryScreen(session, store) }
            composable(Tab.MEMORY.route) { MemoryScreen(store, onOpenNotes = { nav.navigate("notes") }) }
            composable("notes") { NotesScreen(store, onBack = { nav.popBackStack() }) }
            composable(Tab.MODELS.route) { ModelsScreen(store) }
            composable(Tab.SETTINGS.route) { SettingsScreen(store, onOpenPermissions = { nav.navigate("permissions") }) }
            composable("permissions") { PermissionsScreen(store, onBack = { nav.popBackStack() }) }
        }
    }
    }
}
