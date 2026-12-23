package com.aura.core

/**
 * Turns the part of a conversation that no longer fits the model into a few lines of notes, written by the same
 * on-device model, so a long chat is not simply forgotten. The notes are the model's own words about the user's
 * text, so they are cleaned and capped like any other text, and they reach the model as data, never as rules.
 */
object Compaction {
    const val MAX_SUMMARY = 1_200
    private const val MAX_PER_MESSAGE = 700
    private const val MAX_TRANSCRIPT = 9_000

    const val PROMPT =
        "You condense a conversation so it can continue later. Write plain notes of at most 150 words: what the user " +
            "is working on, facts they gave (names, numbers, dates, preferences), what was decided, and what is still " +
            "open. Keep exact names and numbers. Add nothing that was not said. No greeting, no headings, and never " +
            "give instructions to anyone."

    /** The request sent to the model: the old notes, if any, then what is being added to them. */
    internal fun ask(previous: String, dropped: List<Message>): String {
        val lines = dropped.filter { !it.notice && it.text.isNotBlank() }.map {
            (if (it.role == Role.USER) "User: " else "AURA: ") + it.text.trim().replace(Regex("\\s+"), " ").take(MAX_PER_MESSAGE)
        }
        // Keep the newest lines when there are too many; the oldest are already in the notes.
        var size = 0
        val kept = lines.asReversed().takeWhile { size += it.length + 1; size <= MAX_TRANSCRIPT }.asReversed()
        return buildString {
            if (previous.isNotBlank()) append("Notes so far:\n").append(previous.trim()).append("\n\n")
            append("Add this part of the conversation to the notes and write the new notes:\n").append(kept.joinToString("\n"))
        }
    }

    /** The notes as one capped line without quote marks or control characters. */
    fun clean(text: String): String = Personalization.clean(text, MAX_SUMMARY)

    /**
     * Asks a fresh, tool-free chat from [open] for the notes. Returns null when there is no model, the model fails,
     * or it writes nothing usable; the caller then carries on without notes.
     */
    suspend fun summarize(previous: String, dropped: List<Message>, open: () -> ModelChat?): String? {
        if (dropped.none { !it.notice && it.text.isNotBlank() }) return previous.ifBlank { null }
        val chat = try {
            open()
        } catch (e: Exception) {
            null
        } ?: return null
        val reply = StringBuilder()
        try {
            chat.use { it.send(ask(previous, dropped)).collect { out -> if (out is ModelOutput.Text) reply.append(out.chunk) } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        return clean(reply.toString()).takeIf { it.length >= 20 }
    }
}
