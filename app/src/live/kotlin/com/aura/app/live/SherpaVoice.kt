package com.aura.app.live

import com.aura.core.SpokenAudio
import com.aura.core.Speaker
import com.aura.core.Transcriber
import com.aura.core.VoiceModel
import com.aura.core.VoiceStore
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Longest recording and longest text handed to a model, so one request cannot hold the phone busy for minutes. */
internal const val MAX_LISTEN_SECONDS = 60
internal const val MAX_SPEAK_CHARS = 2_000

/**
 * Speech to text with sherpa-onnx, fully on the device. The model files come only from [VoiceStore], which holds only files
 * that matched their pinned SHA-256. The native library has no network code and the app holds no network permission for it.
 */
class SherpaTranscriber(private val model: VoiceModel, private val voice: VoiceStore) : Transcriber {
    override val modelId: String get() = model.id
    private val lock = Mutex()
    private var recognizer: OfflineRecognizer? = null

    private fun open(): OfflineRecognizer {
        val config = OfflineRecognizerConfig()
        config.modelConfig.numThreads = 2
        config.modelConfig.provider = "cpu"
        config.modelConfig.tokens = voice.path(model, "tokens")
        when (model.id) {
            "moonshine-tiny-en" -> {
                config.modelConfig.moonshine.encoder = voice.path(model, "encoder")
                config.modelConfig.moonshine.mergedDecoder = voice.path(model, "decoder")
            }
            "whisper-tiny" -> {
                config.modelConfig.whisper.encoder = voice.path(model, "encoder")
                config.modelConfig.whisper.decoder = voice.path(model, "decoder")
                // Empty means the model works out the language itself.
                config.modelConfig.whisper.language = ""
            }
            else -> error("Not a listening model AURA knows: ${model.id}")
        }
        return OfflineRecognizer(null, config)
    }

    override suspend fun transcribe(samples: FloatArray, sampleRate: Int): String? = withContext(Dispatchers.Default) {
        if (samples.isEmpty() || sampleRate <= 0) return@withContext null
        val clipped = if (samples.size > sampleRate * MAX_LISTEN_SECONDS) samples.copyOf(sampleRate * MAX_LISTEN_SECONDS) else samples
        lock.withLock {
            val engine = recognizer ?: open().also { recognizer = it }
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(clipped, sampleRate)
                engine.decode(stream)
                engine.getResult(stream).text.trim().ifEmpty { null }
            } finally {
                stream.release()
            }
        }
    }

    override fun close() {
        recognizer?.release()
        recognizer = null
    }
}

/** Text to speech with sherpa-onnx (Kokoro), fully on the device. */
class SherpaSpeaker(private val model: VoiceModel, private val voice: VoiceStore) : Speaker {
    override val modelId: String get() = model.id
    private val lock = Mutex()
    private var tts: OfflineTts? = null

    private fun open(): OfflineTts {
        val config = OfflineTtsConfig()
        config.model.numThreads = 2
        config.model.provider = "cpu"
        when (model.id) {
            "kokoro-en" -> {
                config.model.kokoro.model = voice.path(model, "model")
                config.model.kokoro.voices = voice.path(model, "voices")
                config.model.kokoro.tokens = voice.path(model, "tokens")
                config.model.kokoro.lexicon = voice.path(model, "lexicon")
                config.model.kokoro.lang = "en-us"
            }
            else -> error("Not a speaking model AURA knows: ${model.id}")
        }
        return OfflineTts(null, config)
    }

    override suspend fun synthesize(text: String): SpokenAudio? = withContext(Dispatchers.Default) {
        val clean = text.trim().take(MAX_SPEAK_CHARS)
        if (clean.isEmpty()) return@withContext null
        lock.withLock {
            val engine = tts ?: open().also { tts = it }
            val audio = engine.generate(clean, sid = 0, speed = 1.0f)
            if (audio.samples.isEmpty()) null else SpokenAudio(audio.samples, audio.sampleRate)
        }
    }

    override fun close() {
        tts?.release()
        tts = null
    }
}
