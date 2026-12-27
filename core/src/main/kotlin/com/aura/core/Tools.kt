package com.aura.core

/** What running a tool can change. Drives the default permission policy. */
enum class SideEffect { READ, WRITE, DELETE, COMMUNICATE }

/** User-configurable policy per tool. */
enum class Policy { DENIED, READ_ONLY, ASK, AUTONOMOUS }

data class ParamSpec(
    val name: String,
    val description: String,
    val required: Boolean = true,
    /** The value must be copied from the user's words or a tool result, never composed by the model. */
    val grounded: Boolean = false,
)

data class ToolSpec(
    val name: String,
    val description: String,
    val sideEffect: SideEffect,
    val params: List<ParamSpec> = emptyList(),
    /** Platform permission ids (e.g. android.permission.READ_CALENDAR). Empty if none. */
    val platformPermissions: List<String> = emptyList(),
    /** True when running it sends something over the network (a web search, a page request). Such a tool always asks first. */
    val network: Boolean = false,
) {
    val defaultPolicy: Policy
        get() = if (sideEffect == SideEffect.READ && !network) Policy.AUTONOMOUS else Policy.ASK
}

data class ToolCall(val id: String, val tool: String, val args: Map<String, String>)

sealed interface ToolResult {
    /** The tool verified that the operation happened. */
    data class Success(val summary: String) : ToolResult
    /** Control was passed to another app; completion cannot be verified. */
    data class HandedOff(val summary: String) : ToolResult
    data class Failure(val message: String, val retryable: Boolean = false) : ToolResult
}
