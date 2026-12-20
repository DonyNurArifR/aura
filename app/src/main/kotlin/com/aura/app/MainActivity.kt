package com.aura.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aura.app.mock.MockStore
import com.aura.app.mock.ScenarioSession
import com.aura.app.ui.AppNav
import com.aura.app.ui.theme.AuraTheme
import kotlinx.coroutines.MainScope

/** Holds mockup state for the life of the process, so rotation does not reset it. */
class AuraApp : Application() {
    private val scope = MainScope()
    val store by lazy { MockStore(scope) }
    val session by lazy { ScenarioSession(scope, store) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AuraApp
        setContent { AuraTheme { AppNav(app.session, app.store) } }
    }
}
