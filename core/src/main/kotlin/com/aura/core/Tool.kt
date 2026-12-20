package com.aura.core

/** A platform implementation of a catalogued tool. Only the runtime may call execute. */
interface Tool {
    val spec: ToolSpec
    suspend fun execute(args: Map<String, String>): ToolResult
}
