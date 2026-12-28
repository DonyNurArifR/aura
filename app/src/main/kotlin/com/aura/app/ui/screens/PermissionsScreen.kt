package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.data.Settings
import com.aura.app.ui.components.ChoiceRow
import com.aura.app.ui.components.ConfirmSheet
import com.aura.app.ui.components.Margin
import com.aura.app.ui.components.Page
import com.aura.app.ui.components.QuietButton
import com.aura.app.ui.components.SectionLabel
import com.aura.core.Policy
import com.aura.core.SideEffect
import com.aura.core.ToolCatalog
import com.aura.core.ToolSpec

private class Group(val title: String, val prefixes: List<String>, val isOn: (Settings) -> Boolean, val switchName: String)

private val GROUPS = listOf(
    Group("Notes", listOf("notes."), { it.useNotes }, "Let AURA use your notes"),
    Group("Calendar", listOf("calendar."), { it.useCalendar }, "Let AURA use your calendar"),
    Group("Alarms and timers", listOf("alarm.", "timer."), { it.useClock }, "Let AURA set alarms and timers"),
    Group("Contacts, calls and messages", listOf("contacts.", "phone.", "messaging."), { it.useContacts }, "Let AURA use your contacts"),
    Group("Web", listOf("web."), { it.useWeb }, "Let AURA search the web"),
    Group("Memory and search", listOf("memory.", "knowledge."), { it.memoryEnabled || it.useNotes }, "Use memory"),
)

private const val ALLOW = "allow"
private const val ASK = "ask"
private const val OFF = "off"

/**
 * What each tool may do, one by one. The switches in Settings turn a whole app on or off; this goes finer. Only the
 * tools that exist in this app are listed. Changing, deleting and sending always need a tap on Allow, so they can only be
 * "Ask first" or "Off" here; a tool that only reads can also run without asking.
 */
@Composable
fun PermissionsScreen(store: AppStore, onBack: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    var turningOff by remember { mutableStateOf(false) }
    val has = com.aura.app.ui.components.LocalPlatform.current.hasTool
    val tools = ToolCatalog.all.filter { it.name.substringBefore('.') != "files" && has(it) }

    Page("Permissions", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "Each app is turned on in Settings. Here you decide, tool by tool, what AURA may do on its own. " +
                    "Changing, deleting and sending always ask first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Margin),
            )
            for (group in GROUPS) {
                val groupTools = tools.filter { t -> group.prefixes.any { t.name.startsWith(it) } }
                if (groupTools.isEmpty()) continue
                SectionLabel(group.title)
                if (!group.isOn(s.settings)) {
                    Text(
                        "Off in Settings (\u201C${group.switchName}\u201D). These choices apply once it is on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Margin),
                    )
                }
                for (tool in groupTools) {
                    ChoiceRow(tool.description, optionsFor(tool), choiceOf(tool, s.policies[tool.name])) { key ->
                        store.setPolicy(tool, policyOf(key))
                    }
                }
            }
            QuietButton("Turn every tool off", danger = true, modifier = Modifier.fillMaxWidth().padding(Margin)) { turningOff = true }
        }
    }

    if (turningOff) {
        ConfirmSheet(
            title = "Turn every tool off?",
            body = "AURA can only chat until you allow a tool again here.",
            verb = "Turn off",
            onConfirm = { store.revokeAll(tools) },
            onDismiss = { turningOff = false },
        )
    }
}

/** Only a read that stays on the phone. A request to the network always asks. */
private fun canRunWithoutAsking(tool: ToolSpec) = tool.sideEffect == SideEffect.READ && !tool.network

private fun optionsFor(tool: ToolSpec): List<Pair<String, String>> =
    if (canRunWithoutAsking(tool)) listOf("Allow" to ALLOW, "Ask first" to ASK, "Off" to OFF)
    else listOf("Ask first" to ASK, "Off" to OFF)

/** What to show as selected for the policy stored for [tool] (null means the default). */
internal fun choiceOf(tool: ToolSpec, stored: Policy?): String = when (stored ?: tool.defaultPolicy) {
    Policy.DENIED -> OFF
    Policy.ASK -> ASK
    Policy.READ_ONLY, Policy.AUTONOMOUS -> if (canRunWithoutAsking(tool)) ALLOW else ASK
}

internal fun policyOf(key: String): Policy = when (key) {
    ALLOW -> Policy.AUTONOMOUS
    OFF -> Policy.DENIED
    else -> Policy.ASK
}
