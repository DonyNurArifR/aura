package com.aura.core

/** Turns a reply written in Markdown into plain words for a voice to read. */
object SpeechText {
    private val FENCE = Regex("```[\\s\\S]*?(```|$)")
    private val LINK = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
    private val URL = Regex("https?://\\S+")
    private val MARKS = Regex("[*_`#>~|]+")
    private val BULLET = Regex("(?m)^\\s*(?:[-+]|\\d+[.)])\\s+")
    private val SPACES = Regex("[ \\t]+")
    private val BLANKS = Regex("\\n{2,}")

    fun forSpeech(markdown: String): String =
        markdown
            .replace(FENCE, " (code not read aloud) ")
            .replace(LINK, "$1")
            .replace(URL, "a link")
            .replace(BULLET, "")
            .replace(MARKS, "")
            .replace(SPACES, " ")
            .lines().joinToString("\n") { it.trim() }
            .replace(BLANKS, ". ")
            .replace('\n', ' ')
            .trim()
}

/**
 * Decides when someone has finished talking, from the loudness of 30 ms frames. Speech starts when a frame is clearly above
 * the room's noise; it ends after [silenceSeconds] of quiet, or at [maxSeconds]. If nobody speaks within [startTimeoutSeconds]
 * it gives up. Nothing is kept beyond the audio of one request, and only in memory.
 */
class Endpointer(
    private val sampleRate: Int,
    private val maxSeconds: Float = 30f,
    private val startTimeoutSeconds: Float = 8f,
    private val silenceSeconds: Float = 1.2f,
) {
    enum class State { WAITING, SPEAKING, DONE_SPOKE, DONE_SILENT, DONE_LIMIT }

    private val chunks = ArrayList<FloatArray>()
    private var total = 0
    private var noise = 0.005f
    private var calibrated = 0
    private var quietRun = 0
    private var heardSpeech = false
    var state: State = State.WAITING
        private set

    val finished: Boolean get() = state >= State.DONE_SPOKE

    /** Everything heard so far, as one array. */
    fun audio(): FloatArray {
        val out = FloatArray(total)
        var at = 0
        for (c in chunks) { c.copyInto(out, at); at += c.size }
        return out
    }

    /** Takes the next [frame] and returns the new state. Frames after the end are ignored. */
    fun accept(frame: FloatArray): State {
        if (finished || frame.isEmpty()) return state
        chunks += frame; total += frame.size
        val rms = Math.sqrt(frame.fold(0.0) { a, v -> a + v * v } / frame.size).toFloat()
        val seconds = total.toFloat() / sampleRate
        // The first few frames set what "quiet" means in this room.
        if (calibrated < CALIBRATION_FRAMES && !heardSpeech) {
            noise = maxOf(noise, rms.coerceAtMost(0.05f))
            calibrated++
        }
        val loud = rms > maxOf(MIN_SPEECH, noise * 3f)
        if (loud) { heardSpeech = true; quietRun = 0; state = State.SPEAKING }
        else if (heardSpeech) quietRun += frame.size
        state = when {
            seconds >= maxSeconds -> State.DONE_LIMIT
            heardSpeech && quietRun.toFloat() / sampleRate >= silenceSeconds -> State.DONE_SPOKE
            !heardSpeech && seconds >= startTimeoutSeconds -> State.DONE_SILENT
            heardSpeech -> State.SPEAKING
            else -> State.WAITING
        }
        return state
    }

    companion object {
        private const val MIN_SPEECH = 0.02f
        private const val CALIBRATION_FRAMES = 5
    }
}
