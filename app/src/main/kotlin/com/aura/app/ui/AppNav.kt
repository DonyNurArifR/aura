package com.aura.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.compose.currentBackStackEntryAsState
import kotlinx.coroutines.launch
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
import com.aura.app.ui.screens.LicencesScreen
import com.aura.app.ui.screens.MemoryScreen
import com.aura.app.ui.screens.ModelsScreen
import com.aura.app.ui.screens.NotesScreen
import com.aura.app.ui.screens.PermissionsScreen
import com.aura.app.ui.screens.PersonalizeScreen
import com.aura.app.ui.screens.SettingsScreen

private const val CHAT = "chat"

/** What only one platform has: the version it shows, the settings rows and the extra screens that belong to it. */
class HostExtras(
    val version: String = "",
    /** Settings rows for the phone's own apps (calendar, clock, contacts) and the web. The function is given the way to navigate. */
    val appAccess: @Composable ((String) -> Unit) -> Unit = {},
    /** Settings row that opens the app-icon screens. The function is given the way to navigate. */
    val appIcon: @Composable ((String) -> Unit) -> Unit = {},
    /** Settings rows for the update check. Only the desktop app has them. */
    val updates: @Composable () -> Unit = {},
    /** Extra screens. Given the way back. */
    val routes: androidx.navigation.NavGraphBuilder.(back: () -> Unit, go: (String) -> Unit) -> Unit = { _, _ -> },
)

/** Widest the content gets; wider windows centre it. */
val ContentMaxWidth = 720.dp

/** From this width the chat list stays open beside the conversation instead of sliding in. */
private val WideWindow = 840.dp
private val DrawerWidth = 320.dp

@Composable
fun AppNav(repository: ChatRepository, store: AppStore, host: HostExtras = HostExtras()) {
    val nav = rememberNavController()
    val storeState by store.state.collectAsStateWithLifecycle()
    val platform = LocalPlatform.current.copy(simulated = storeState.simulated)
    val back: () -> Unit = { nav.popBackStack() }
    val route by nav.currentBackStackEntryAsState()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val showNotes = storeState.settings.useNotes || storeState.notes.isNotEmpty()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPlatform provides platform) {
            // Read from the window and the density, both of which recompose this when they change.
            // BoxWithConstraints would miss a change of display size that leaves the pixel width alone.
            Box(Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val wide = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } >= WideWindow
                fun closeDrawer() { scope.launch { drawer.close() } }
                val onNewChat = { repository.newChat(); nav.popBackStack(CHAT, inclusive = false); closeDrawer() }
                val onTemporary = { repository.startTemporary(); nav.popBackStack(CHAT, inclusive = false); closeDrawer() }
                val onOpenChat = { id: Long -> repository.open(id); nav.popBackStack(CHAT, inclusive = false); closeDrawer() }
                val onGo = { to: String ->
                    nav.navigate(to) { popUpTo(CHAT); launchSingleTop = true }
                    closeDrawer()
                }

                // Tablets, foldables and resized windows: keep a readable column, centred, with the page colour behind it.
                val content: @Composable (Modifier) -> Unit = { modifier ->
                    Box(modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                        NavHost(nav, startDestination = CHAT, modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxHeight()) {
                            composable(CHAT) {
                                ChatScreen(
                                    repository, store,
                                    onMenu = if (wide) null else ({ scope.launch { drawer.open() } }),
                                    onModels = { nav.navigate("models") },
                                )
                            }
                            composable("models") { ModelsScreen(store, onBack = back) }
                            composable("notes") { NotesScreen(store, onBack = back) }
                            host.routes(this, back) { nav.navigate(it) }
                            composable("personalize") { PersonalizeScreen(store, onBack = back) }
                            composable("memory") { MemoryScreen(store, onBack = back) }
                            composable("permissions") { PermissionsScreen(store, onBack = back) }
                            composable("licences") { LicencesScreen(onBack = back) }
                            composable("settings") {
                                SettingsScreen(repository, store, onBack = back, version = host.version, appAccess = { host.appAccess { route -> nav.navigate(route) } }, appIcon = { host.appIcon { nav.navigate(it) } }, updates = { host.updates() }, onPersonalize = { nav.navigate("personalize") }, onMemory = { nav.navigate("memory") }, onPermissions = { nav.navigate("permissions") }, onLicences = { nav.navigate("licences") })
                            }
                        }
                    }
                }
                val list: @Composable (Modifier) -> Unit = { modifier ->
                    ChatDrawer(repository, showNotes, onNewChat, onTemporary, onOpenChat, onGo, modifier)
                }

                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        list(Modifier.width(DrawerWidth).fillMaxHeight().safeDrawingPadding())
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        content(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawer,
                        // Swiping from the edge belongs to going back on the other screens.
                        gesturesEnabled = route?.destination?.route == CHAT || drawer.isOpen,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = MaterialTheme.colorScheme.background,
                                modifier = Modifier.widthIn(max = DrawerWidth),
                            ) { list(Modifier) }
                        },
                    ) { content(Modifier.fillMaxSize()) }
                }
            }
        }
    }
}
