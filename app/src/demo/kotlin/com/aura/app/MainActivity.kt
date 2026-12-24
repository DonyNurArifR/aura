package com.aura.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aura.app.data.ChatRepository
import com.aura.app.mock.MockStore
import com.aura.app.mock.ScriptedChat
import com.aura.app.ui.AppNav
import com.aura.app.ui.rememberAndroidHost
import com.aura.app.ui.theme.AuraThemed
import com.aura.core.AgentRuntime
import kotlinx.coroutines.MainScope

/** The demo keeps chats in memory and answers from a script. */
class AuraApp : Application() {
    private val scope = MainScope()
    val store by lazy { MockStore(scope) }
    val repository by lazy {
        val runtime = AgentRuntime(scope, openChat = { ScriptedChat() }, tools = emptyList(), policy = store::policyEngine)
        ChatRepository(runtime, file = null, scope = scope)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AuraApp
        setContent { AuraThemed(this, app.store) { AppNav(app.repository, app.store, rememberAndroidHost(app.store)) } }
    }
}
