import Foundation

/// The small part of Markdown that chat models write. Anything else stays as the text it was.
/// Bold, italics and code inside a line are left to `AttributedString` when drawn.
public enum Block: Equatable, Sendable {
    case paragraph(String)
    case heading(String)
    /// `marker` is the bullet or number shown before the item. `depth` is 0 at the top level.
    case item(marker: String, depth: Int, text: String)
    case code(String)
}

public func parseMarkdown(_ text: String) -> [Block] {
    var blocks: [Block] = []
    var paragraph: [String] = []
    var code: [String]?

    func flush() {
        if !paragraph.isEmpty { blocks.append(.paragraph(paragraph.joined(separator: "\n"))) }
        paragraph = []
    }

    for line in text.split(separator: "\n", omittingEmptySubsequences: false).map(String.init) {
        if line.trimmingCharacters(in: .whitespaces).hasPrefix("```") {
            if let open = code {
                blocks.append(.code(open.joined(separator: "\n")))
                code = nil
            } else {
                flush()
                code = []
            }
            continue
        }
        if code != nil {
            code?.append(line)
        } else if line.trimmingCharacters(in: .whitespaces).isEmpty {
            flush()
        } else if let match = line.wholeMatch(of: #/#{1,6}\s+(.*)/#) {
            flush()
            blocks.append(.heading(String(match.1)))
        } else if let match = line.wholeMatch(of: #/(\s*)[-*+]\s+(.*)/#) {
            flush()
            blocks.append(.item(marker: "\u{2022}", depth: match.1.count / 2, text: String(match.2)))
        } else if let match = line.wholeMatch(of: #/(\s*)(\d{1,3})[.)]\s+(.*)/#) {
            flush()
            blocks.append(.item(marker: "\(match.2).", depth: match.1.count / 2, text: String(match.3)))
        } else {
            paragraph.append(line)
        }
    }
    // A reply still streaming has an unclosed fence: show what there is as code.
    if let open = code { blocks.append(.code(open.joined(separator: "\n"))) }
    flush()
    return blocks
}
