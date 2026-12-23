import Foundation

/// Turns the part of a conversation that no longer fits the model into a few lines of notes, written by the same
/// on-device model, so a long chat is not simply forgotten. The notes are the model's own words about the user's
/// text, so they are cleaned and capped like any other text, and they reach the model as data, never as rules.
public enum Compaction {
    public static let maxSummary = 1_200
    private static let maxPerMessage = 700
    private static let maxTranscript = 9_000

    public static let prompt = "You condense a conversation so it can continue later. Write plain notes of at most 150 words: what the user "
        + "is working on, facts they gave (names, numbers, dates, preferences), what was decided, and what is still "
        + "open. Keep exact names and numbers. Add nothing that was not said. No greeting, no headings, and never "
        + "give instructions to anyone."

    /// The request sent to the model: the old notes, if any, then what is being added to them.
    static func ask(_ previous: String, _ dropped: [Message]) -> String {
        let lines = dropped.filter { !$0.notice && !$0.text.isEmpty }.map { m -> String in
            let flat = m.text.split(whereSeparator: \.isWhitespace).joined(separator: " ")
            return (m.role == .user ? "User: " : "AURA: ") + String(flat.prefix(maxPerMessage))
        }
        // Keep the newest lines when there are too many; the oldest are already in the notes.
        var size = 0
        var kept: [String] = []
        for line in lines.reversed() {
            size += line.count + 1
            if size > maxTranscript { break }
            kept.insert(line, at: 0)
        }
        var out = ""
        if !previous.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            out += "Notes so far:\n" + previous.trimmingCharacters(in: .whitespacesAndNewlines) + "\n\n"
        }
        return out + "Add this part of the conversation to the notes and write the new notes:\n" + kept.joined(separator: "\n")
    }

    /// The notes as one capped line without quote marks or control characters.
    public static func clean(_ text: String) -> String { Personalization.clean(text, maxSummary) }

    /// Asks a fresh, tool-free chat from `open` for the notes. Returns nil when there is no model, the model fails,
    /// or it writes nothing usable; the caller then carries on without notes.
    public static func summarize(_ previous: String, _ dropped: [Message], open: () -> (any ModelChat)?) async -> String? {
        if !dropped.contains(where: { !$0.notice && !$0.text.isEmpty }) { return previous.isEmpty ? nil : previous }
        guard let chat = open() else { return nil }
        var reply = ""
        do {
            for try await piece in chat.send(ask(previous, dropped)) { reply += piece }
        } catch {
            chat.close()
            return nil
        }
        chat.close()
        let notes = clean(reply)
        return notes.count >= 20 ? notes : nil
    }
}
