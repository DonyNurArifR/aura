package com.aura.app.data

import com.aura.core.Policy
import com.aura.core.PolicyEngine
import com.aura.core.SideEffect
import com.aura.core.ToolCatalog

/** Whether the app a tool belongs to (the part of its name before the dot) is switched on in [s]. Anything unknown is off. */
fun appSwitchedOn(s: Settings, app: String, available: Set<String>): Boolean = app in available && when (app) {
    "notes" -> s.useNotes
    "calendar" -> s.useCalendar
    "alarm", "timer" -> s.useClock
    "contacts", "phone", "messaging" -> s.useContacts
    "web" -> s.useWeb
    "memory" -> s.memoryEnabled
    // Searches only the sources the user switched on; the tool itself skips the ones whose switch is off.
    "knowledge" -> s.useNotes || s.memoryEnabled
    else -> false
}

/**
 * What the runtime enforces: the stored policy, with every tool of a switched-off app denied, and, when "confirm every write" is on,
 * every tool that changes something and was stored as autonomous tightened to ask. [available] lists the apps this build has tools for.
 */
fun runtimePolicyFor(state: StoreState, available: Set<String>): PolicyEngine {
    val s = state.settings
    val off = ToolCatalog.all.filter { !appSwitchedOn(s, it.name.substringBefore('.'), available) }.associate { it.name to Policy.DENIED }
    if (!s.confirmAllWrites) return PolicyEngine(state.policies + off)
    val stored = PolicyEngine(state.policies)
    val tightened = ToolCatalog.all
        .filter { it.sideEffect != SideEffect.READ && stored.policyFor(it) == Policy.AUTONOMOUS }
        .associate { it.name to Policy.ASK }
    return PolicyEngine(state.policies + tightened + off)
}
