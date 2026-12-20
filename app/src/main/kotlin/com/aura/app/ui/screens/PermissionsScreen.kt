package com.aura.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.app.data.AppStore
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.AuraCard
import com.aura.app.ui.components.AuraScreen
import com.aura.app.ui.components.EmptyState
import com.aura.app.ui.components.SectionHeader
import com.aura.app.ui.components.SimulatedBadge
import com.aura.app.ui.components.StatusChip
import com.aura.app.ui.theme.LocalStatusColors
import com.aura.app.ui.theme.Space
import com.aura.core.Policy
import com.aura.core.SideEffect
import com.aura.core.ToolCatalog
import com.aura.core.ToolSpec

@Composable
fun PermissionsScreen(store: AppStore, onBack: () -> Unit) {
    val s by store.state.collectAsStateWithLifecycle()
    val engine = remember(s.policies) { store.policyEngine() }
    var confirmRevoke by remember { mutableStateOf(false) }
    val allowAndroid = LocalPlatform.current.allowAndroidPermissions
    val groups = ToolCatalog.all.groupBy { it.name.substringBefore('.') }

    AuraScreen(title = "Permissions", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item { SimulatedBadge() }
            if (allowAndroid != null) {
                item {
                    OutlinedButton(onClick = allowAndroid, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow calendar and contacts in Android")
                    }
                }
            }
            item {
                OutlinedButton(onClick = { confirmRevoke = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Revoke all")
                }
            }
            if (ToolCatalog.all.isEmpty()) {
                item { EmptyState(title = "No tools", body = "AURA has no tools registered.") }
            }
            groups.forEach { (prefix, specs) ->
                item { SectionHeader(prefix) }
                val changing = specs.filter { it.sideEffect != SideEffect.READ }
                if (changing.isNotEmpty()) {
                    item {
                        ReadOnlyRow(
                            area = prefix,
                            checked = changing.all { engine.policyFor(it) == Policy.READ_ONLY },
                            onChange = { on -> changing.forEach { store.setPolicy(it, if (on) Policy.READ_ONLY else it.defaultPolicy) } },
                        )
                    }
                }
                items(specs, key = { it.name }) { spec ->
                    ToolCard(
                        spec = spec,
                        current = engine.policyFor(spec),
                        onPolicy = { p -> store.setPolicy(spec, p) },
                    )
                }
            }
        }

        if (confirmRevoke) {
            AlertDialog(
                onDismissRequest = { confirmRevoke = false },
                title = { Text("Revoke all permissions?") },
                text = { Text("Every tool is set to Denied until you change it again.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.revokeAll(ToolCatalog.all)
                        confirmRevoke = false
                    }) { Text("Revoke") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun ReadOnlyRow(area: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    AuraCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Read only", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                modifier = Modifier.semantics { contentDescription = "Read only for $area" },
            )
        }
        Text("Blocks every change in this area", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ToolCard(spec: ToolSpec, current: Policy, onPolicy: (Policy) -> Unit) {
    val colors = LocalStatusColors.current
    val alwaysAsks = spec.sideEffect == SideEffect.COMMUNICATE || spec.sideEffect == SideEffect.DELETE
    val effectColor = when (spec.sideEffect) {
        SideEffect.READ -> colors.success
        SideEffect.WRITE, SideEffect.COMMUNICATE -> colors.warning
        SideEffect.DELETE -> MaterialTheme.colorScheme.error
    }
    // Read only is set per area, above. Sending and deleting can never be autonomous.
    val offered = listOfNotNull(Policy.DENIED, Policy.ASK, Policy.AUTONOMOUS.takeUnless { alwaysAsks })

    AuraCard {
        Text(spec.name, style = MaterialTheme.typography.titleMedium)
        Text(
            spec.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusChip(spec.sideEffect.label(), effectColor)
        }
        if (alwaysAsks) {
            Text("Always asks before running", style = MaterialTheme.typography.bodyMedium, color = colors.warning)
        }
        if (current == Policy.READ_ONLY) {
            Text("Blocked while this area is read only", style = MaterialTheme.typography.bodyMedium, color = colors.warning)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            offered.forEach { p ->
                FilterChip(
                    selected = p == current,
                    onClick = { onPolicy(p) },
                    label = { Text(p.label()) },
                )
            }
        }
        if (spec.platformPermissions.isNotEmpty()) {
            Text(
                spec.platformPermissions.joinToString("\n"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Policy.label(): String = when (this) {
    Policy.DENIED -> "Denied"
    Policy.READ_ONLY -> "Read only"
    Policy.ASK -> "Ask first"
    Policy.AUTONOMOUS -> "Autonomous"
}

private fun SideEffect.label(): String = when (this) {
    SideEffect.READ -> "Reads"
    SideEffect.WRITE -> "Writes"
    SideEffect.DELETE -> "Deletes"
    SideEffect.COMMUNICATE -> "Communicates"
}
