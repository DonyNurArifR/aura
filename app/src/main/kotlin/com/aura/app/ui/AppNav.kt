package com.aura.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aura.app.data.AppStore
import com.aura.app.data.ChatRepository
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Margin
import com.aura.app.ui.screens.ChatScreen
import com.aura.app.ui.screens.ChatsScreen
import com.aura.app.ui.screens.ModelsScreen
import com.aura.app.ui.screens.NotesScreen
import com.aura.app.ui.screens.CustomIconScreen
import com.aura.app.ui.screens.IconScreen
import com.aura.app.ui.screens.SettingsScreen

private const val CHAT = "chat"

/** Widest the content gets; wider windows centre it. */
val ContentMaxWidth = 720.dp

@Composable
fun AppNav(repository: ChatRepository, store: AppStore) {
    val nav = rememberNavController()
    val storeState by store.state.collectAsStateWithLifecycle()
    val platform = LocalPlatform.current.copy(simulated = storeState.simulated)
    val back: () -> Unit = { nav.popBackStack() }
    val toChat: () -> Unit = { nav.popBackStack(CHAT, inclusive = false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPlatform provides platform) {
            // Tablets, foldables and resized windows: keep a readable column, centred, with the page colour behind it.
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            NavHost(nav, startDestination = CHAT, modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxHeight()) {
                composable(CHAT) {
                    ChatScreen(repository, store, onMenu = { nav.navigate("menu") }, onModels = { nav.navigate("models") })
                }
                composable("menu") {
                    Menu(
                        showNotes = storeState.settings.useNotes || storeState.notes.isNotEmpty(),
                        onClose = back,
                        onNewChat = {
                            repository.newChat()
                            toChat()
                        },
                        onOpen = { nav.navigate(it) },
                    )
                }
                composable("chats") {
                    ChatsScreen(repository, onBack = back, onOpen = {
                        repository.open(it)
                        toChat()
                    })
                }
                composable("models") { ModelsScreen(store, onBack = back) }
                composable("notes") { NotesScreen(store, onBack = back) }
                composable("icon") { IconScreen(onBack = back, onCustom = { nav.navigate("customicon") }) }
                composable("customicon") { CustomIconScreen(store, onBack = back) }
                composable("settings") { SettingsScreen(repository, store, onBack = back, onIcon = { nav.navigate("icon") }) }
            }
            }
        }
    }
}

@Composable
private fun Menu(showNotes: Boolean, onClose: () -> Unit, onNewChat: () -> Unit, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.End).padding(end = 8.dp, top = 8.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Close menu")
        }
        Spacer(Modifier.padding(top = 16.dp))
        MenuItem("New chat", onNewChat)
        MenuItem("Chats") { onOpen("chats") }
        MenuItem("Models") { onOpen("models") }
        if (showNotes) MenuItem("Notes") { onOpen("notes") }
        MenuItem("Settings") { onOpen("settings") }
        Spacer(Modifier.weight(1f))
        Text(
            "Your intelligence. Your device. Your rules.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(Margin),
        )
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Margin, vertical = 14.dp),
    )
}
