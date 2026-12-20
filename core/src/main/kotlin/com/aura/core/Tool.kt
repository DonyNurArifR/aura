package com.aura.core

/** A platform implementation of a catalogued tool. Only the runtime may call execute. */
interface Tool {
    val spec: ToolSpec
    /** What the call would act on, in words, for the approval card. Null when the arguments already say it all. */
    suspend fun describe(args: Map<String, String>): String? = null

    suspend fun execute(args: Map<String, String>): ToolResult
}
