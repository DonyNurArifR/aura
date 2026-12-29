package com.aura.core

/**
 * The note a user can send about a reply they think is harmful or wrong. AURA sends nothing itself: the note goes to the share sheet,
 * where the user reads it, edits it and chooses where it goes, or closes it.
 */
object ReplyReport {
    enum class Reason(val label: String) {
        UNSAFE("Harmful or unsafe"),
        FALSE("Wrong or made up"),
        ABUSIVE("Hateful, sexual or abusive"),
        OTHER("Something else"),
    }

    /** Most characters of the reply put in the note. */
    const val MAX_REPLY = 2_000

    /** Where reports can be posted. The user chooses; nothing is sent automatically. */
    const val ISSUES_URL = "https://github.com/DonyNurArifR/aura/issues"

    /** The note: the reason, the model and app version, and the reply cut to [MAX_REPLY]. No other part of the chat is included. */
    fun build(reason: Reason, reply: String, model: String?, appVersion: String): String {
        val text = reply.trim()
        val shown = if (text.length <= MAX_REPLY) text else text.take(MAX_REPLY).trimEnd() + "\n[cut: ${text.length - MAX_REPLY} more characters not included]"
        return buildString {
            append("Report of an AURA reply\n")
            append("Reason: ").append(reason.label).append('\n')
            append("Model: ").append(model?.takeIf { it.isNotBlank() } ?: "unknown").append('\n')
            append("App version: ").append(appVersion.ifBlank { "unknown" }).append("\n\n")
            append("Reply:\n").append(shown).append("\n\n")
            append("Only this reply is included, not the rest of the chat. Read it and remove anything private before you send it.\n")
            append("Post it at ").append(ISSUES_URL).append(" or send it to the developer.")
        }
    }
}
