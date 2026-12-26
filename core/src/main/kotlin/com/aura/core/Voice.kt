package com.aura.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Which way a voice model works: turning speech into text, or text into speech. */
enum class VoiceKind { LISTEN, SPEAK }

/** One file of a voice model, named by the part it plays (for example "encoder" or "tokens"). */
data class VoiceFile(val role: String, val artifact: ModelArtifact)

/** A speech model. Every file is pinned by size and SHA-256, so only the exact files that were checked can ever be loaded. */
data class VoiceModel(
    val id: String,
    val displayName: String,
    val kind: VoiceKind,
    val languages: String,
    val license: String,
    val description: String,
    val files: List<VoiceFile>,
) {
    val sizeBytes: Long get() = files.sumOf { it.artifact.sizeBytes }
    fun artifact(role: String): ModelArtifact = files.first { it.role == role }.artifact
}

/** Speech turned into text, on the device. */
interface Transcriber {
    val modelId: String
    /** Text for mono [samples] (floats from -1 to 1), or null when nothing was understood. */
    suspend fun transcribe(samples: FloatArray, sampleRate: Int): String?
    fun close()
}

/** Audio the device can play. */
class SpokenAudio(val samples: FloatArray, val sampleRate: Int)

/** Text turned into speech, on the device. */
interface Speaker {
    val modelId: String
    suspend fun synthesize(text: String): SpokenAudio?
    fun close()
}

/**
 * Installs and removes voice models using one [ModelStore] for all of their files.
 * A model counts as installed only when every one of its files is.
 */
class VoiceStore(private val store: ModelStore) {
    fun isInstalled(model: VoiceModel): Boolean = model.files.all { store.isInstalled(it.artifact) }

    /** Checks every file of the model against its pinned SHA-256 before it is loaded; a file that does not match is deleted. */
    suspend fun check(model: VoiceModel): Boolean = model.files.all { store.check(it.artifact) }

    fun path(model: VoiceModel, role: String): String = store.file(model.artifact(role)).absolutePath

    fun remove(model: VoiceModel) = model.files.forEach { store.remove(it.artifact) }

    /** Downloads the missing files one after the other. Progress counts the bytes of the whole model. */
    fun install(model: VoiceModel): Flow<InstallState> = flow {
        val total = model.sizeBytes.coerceAtLeast(1).toFloat()
        var done = 0L
        for (file in model.files) {
            val size = file.artifact.sizeBytes
            var last: InstallState = InstallState.NotInstalled
            store.install(file.artifact).collect { state ->
                last = state
                when (state) {
                    is InstallState.Downloading -> emit(InstallState.Downloading((done + size * state.progress) / total))
                    InstallState.Verifying -> emit(InstallState.Verifying)
                    else -> Unit
                }
            }
            if (last !is InstallState.Installed) {
                emit(last)
                return@flow
            }
            done += size
        }
        emit(InstallState.Installed)
    }
}
