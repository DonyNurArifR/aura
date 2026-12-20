package com.aura.core

enum class Capability { TEXT, TOOL_CALLING, VISION, AUDIO, THINKING, EMBEDDING }

data class ModelInfo(
    val id: String,
    val displayName: String,
    val family: String,
    val sizeBytes: Long,
    val minRamGb: Int,
    val contextTokens: Int,
    val capabilities: Set<Capability>,
    val license: String,
    val description: String,
)

sealed interface InstallState {
    data object NotInstalled : InstallState
    data class Downloading(val progress: Float) : InstallState
    data object Verifying : InstallState
    data object Installed : InstallState
    data class Failed(val reason: String) : InstallState
}
