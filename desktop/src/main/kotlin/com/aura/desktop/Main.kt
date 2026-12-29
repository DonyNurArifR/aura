package com.aura.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.aura.app.data.ChatRepository
import com.aura.app.data.NotesDb
import com.aura.app.tools.meaningNotesSearch
import com.aura.app.tools.noteTools
import com.aura.app.ui.AppNav
import com.aura.app.ui.HostExtras
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Platform
import com.aura.app.ui.theme.AuraThemed
import com.aura.core.AgentRuntime
import com.aura.core.DesktopOs
import com.aura.core.UpdateFeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.RandomAccessFile
import java.net.URI
import kotlin.system.exitProcess

fun main() {
    val dir = DataDir.find().also { it.mkdirs() }
    // Two copies would write the same files. The lock goes when this process ends, even if it is killed.
    val lock = runCatching { RandomAccessFile(File(dir, "lock"), "rw").channel.tryLock() }.getOrNull()
    if (lock == null) {
        System.err.println("AURA is already running.")
        exitProcess(1)
    }

    // One thread at a time: AgentRuntime and the stores keep plain fields that are not safe to touch from several threads at once.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    val aura = assemble(dir, scope)
    val store = aura.store
    val repository = aura.repository

    // The update check talks to the network only when the user turned it on or presses the button.
    val updates = UpdateController(
        engine = UpdateEngine(HttpsNetwork(UpdateFeed.userAgent(AURA_VERSION)), AURA_VERSION, DesktopOs.of(System.getProperty("os.name").orEmpty())),
        settings = { store.state.value.settings },
        changeSettings = store::updateSettings,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
        io = Dispatchers.IO,
        openInBrowser = { url -> runCatching { java.awt.Desktop.getDesktop().browse(URI(url)) } },
    )

    application {
        LaunchedEffect(Unit) { updates.checkAtLaunch() }
        val windowState = rememberWindowState(size = DpSize(1100.dp, 760.dp))
        Window(
            onCloseRequest = {
                store.close()
                exitApplication()
            },
            state = windowState,
            title = "AURA",
        ) {
            window.minimumSize = java.awt.Dimension(480, 480)
            val platform = Platform(
                simulated = false,
                pickModelFile = { pickModelFile(window)?.let(store::importModel) },
                hasTool = ::hasDesktopTool,
            )
            AuraThemed(store) {
                CompositionLocalProvider(LocalPlatform provides platform) {
                    AppNav(
                        repository, store,
                        HostExtras(
                            version = AURA_VERSION,
                            updates = {
                                val saved by store.state.collectAsState()
                                UpdateSection(
                                    updates, saved.settings.checkUpdates,
                                    onCheckEnabled = { on -> store.updateSettings { it.copy(checkUpdates = on) } },
                                    onQuit = {
                                        store.close()
                                        exitApplication()
                                    },
                                )
                            },
                        ),
                    )
                }
            }
        }
    }
}

/** The system's own file chooser. Returns the path of a .litertlm file, or null if the user cancelled. */
private fun pickModelFile(parent: Frame): String? {
    val dialog = FileDialog(parent, "Import a model file", FileDialog.LOAD)
    dialog.isVisible = true
    val file = dialog.file ?: return null
    return File(dialog.directory, file).path
}

/** The store, the agent runtime and the saved chats, wired together the way the window uses them. */
class Aura(val store: DesktopStore, val repository: ChatRepository)

fun assemble(dir: File, scope: CoroutineScope): Aura {
    val store = DesktopStore(dir, scope, NotesDb(File(dir, "notes.json")))
    lateinit var runtime: AgentRuntime
    runtime = AgentRuntime(
        scope = scope,
        openChat = { store.openChat(it, runtime.history(), runtime.summary()) },
        summarize = store::summarize,
        tools = noteTools(store.notes).map { if (it.spec.name == "notes.search") meaningNotesSearch(it, store) else it } + store.memoryTool + knowledgeTool(store),
        policy = store::runtimePolicy,
        maxSteps = { store.state.value.settings.maxToolSteps },
    )
    store.beforeModelChange = runtime::reset
    val repository = ChatRepository(
        runtime, File(dir, "chats.json"), scope,
        titler = store::title, autoTitle = { store.state.value.settings.autoTitle },
    )
    return Aura(store, repository)
}
