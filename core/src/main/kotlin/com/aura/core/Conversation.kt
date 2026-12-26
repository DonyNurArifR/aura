package com.aura.core

import kotlinx.coroutines.flow.first

/**
 * Hands-free talking: listen, send what was heard, wait for the reply, read it aloud, listen again. The person starts it with a tap
 * and can stop it with a tap; it also ends by itself so the microphone never stays on without a reason:
 *
 * - [End.SILENCE]: nothing was heard, or the recording was stopped. The microphone is not reopened after a silence.
 * - [End.NEEDS_YOU]: there is no spoken reply to read, for example an action is waiting for approval or the model failed. The
 *   person has to look at the screen, so listening stops.
 * - [End.TURN_LIMIT]: [maxTurns] questions were answered. A long chain of turns is never started on one tap.
 * - [End.LEFT]: [active] turned false, for example the app went to the background.
 *
 * Pure Kotlin: the microphone, the voice and the chat are passed in, so the rules are tested without a device.
 */
class Conversation(
    private val active: () -> Boolean,
    /** Listens once. Null or blank when nothing was heard. */
    private val hear: suspend () -> String?,
    /** Sends what was heard and returns the finished reply's text, or null when there is nothing to read aloud. */
    private val ask: suspend (String) -> String?,
    private val speak: suspend (String) -> Unit,
    private val maxTurns: Int = DEFAULT_TURNS,
) {
    enum class End { SILENCE, NEEDS_YOU, TURN_LIMIT, LEFT }

    var turns = 0
        private set

    suspend fun run(): End {
        while (true) {
            if (!active()) return End.LEFT
            if (turns >= maxTurns) return End.TURN_LIMIT
            val heard = hear()?.trim().orEmpty()
            if (heard.isEmpty()) return End.SILENCE
            turns++
            val reply = ask(heard)?.takeIf { it.isNotBlank() } ?: return End.NEEDS_YOU
            speak(reply)
        }
    }

    companion object {
        const val DEFAULT_TURNS = 20
    }
}

/**
 * Sends [text] and waits for the answer to finish. Returns the reply to read aloud, or null when there is none: an action is
 * waiting for approval, the model failed, or no model is loaded. Those need the person at the screen.
 */
suspend fun AgentSession.askAndRead(text: String): String? {
    val before = state.value
    send(text)
    val done = state.first {
        it.pendingApproval != null ||
            (it.tasks.size > before.tasks.size && it.activeTask == null) ||
            // Nothing could start (no model): the app wrote a notice and made no task.
            (it.tasks.size == before.tasks.size && it.messages.size > before.messages.size + 1 && it.messages.last().notice)
    }
    if (done.pendingApproval != null) return null
    return done.messages.lastOrNull()?.takeIf { it.role == Role.AGENT && !it.notice }?.text
}
