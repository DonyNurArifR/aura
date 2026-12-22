import Foundation

/// The small part of Markdown that chat models write. Anything else stays as the text it was.
/// Bold, italics and code inside a line are left to `AttributedString` when drawn.
public enum Block: Equatable, Sendable {
    case paragraph(String)
    /// `level` is 1 for `#` up to 6.
    case heading(level: Int, text: String)
    /// A `>` quote; consecutive lines are one block.
    case quote(String)
    /// A line of `---`.
    case rule
    /// A pipe table: a header row and the body rows.
    case table(header: [String], rows: [[String]])
    /// `marker` is the bullet or number shown before the item. `depth` is 0 at the top level.
    case item(marker: String, depth: Int, text: String)
    /// `language` is whatever followed the opening fence, or empty.
    case code(String, language: String = "")
}

private func cells(_ line: String) -> [String] {
    var trimmed = line.trimmingCharacters(in: .whitespaces)
    if trimmed.hasPrefix("|") { trimmed.removeFirst() }
    if trimmed.hasSuffix("|") { trimmed.removeLast() }
    return trimmed.split(separator: "|", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespaces) }
}

private func isTableSeparator(_ line: String) -> Bool {
    line.contains("-") && line.wholeMatch(of: #/\s*\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*/#) != nil
}

public func parseMarkdown(_ text: String) -> [Block] {
    var blocks: [Block] = []
    var paragraph: [String] = []
    var quote: [String] = []
    var code: [String]?
    var language = ""

    func flush() {
        if !paragraph.isEmpty { blocks.append(.paragraph(paragraph.joined(separator: "\n"))) }
        paragraph = []
        if !quote.isEmpty { blocks.append(.quote(quote.joined(separator: "\n"))) }
        quote = []
    }

    let lines = text.split(separator: "\n", omittingEmptySubsequences: false).map(String.init)
    var i = 0
    while i < lines.count {
        let line = lines[i]
        i += 1
        let trimmed = line.trimmingCharacters(in: .whitespaces)
        if trimmed.hasPrefix("```") {
            if let open = code {
                blocks.append(.code(open.joined(separator: "\n"), language: language))
                code = nil
            } else {
                flush()
                code = []
                language = String(trimmed.dropFirst(3)).trimmingCharacters(in: .whitespaces).split(separator: " ").first.map(String.init) ?? ""
            }
            continue
        }
        if code != nil {
            code?.append(line)
        } else if trimmed.isEmpty {
            flush()
        } else if line.wholeMatch(of: #/\s*([-*_])(\s*\1){2,}\s*/#) != nil {
            flush()
            blocks.append(.rule)
        } else if let match = line.wholeMatch(of: #/(#{1,6})\s+(.*)/#) {
            flush()
            blocks.append(.heading(level: match.1.count, text: String(match.2)))
        } else if let match = line.wholeMatch(of: #/\s*>\s?(.*)/#) {
            if !paragraph.isEmpty { flush() }
            quote.append(String(match.1))
        } else if line.contains("|"), i < lines.count, isTableSeparator(lines[i]) {
            flush()
            let header = cells(line)
            i += 1
            var rows: [[String]] = []
            while i < lines.count, !lines[i].trimmingCharacters(in: .whitespaces).isEmpty, lines[i].contains("|") {
                rows.append(cells(lines[i]))
                i += 1
            }
            blocks.append(.table(header: header, rows: rows))
        } else if let match = line.wholeMatch(of: #/(\s*)[-*+]\s+(.*)/#) {
            flush()
            blocks.append(.item(marker: "\u{2022}", depth: match.1.count / 2, text: String(match.2)))
        } else if let match = line.wholeMatch(of: #/(\s*)(\d{1,3})[.)]\s+(.*)/#) {
            flush()
            blocks.append(.item(marker: "\(match.2).", depth: match.1.count / 2, text: String(match.3)))
        } else {
            if !quote.isEmpty { flush() }
            paragraph.append(line)
        }
    }
    // A reply still streaming has an unclosed fence: show what there is as code.
    if let open = code { blocks.append(.code(open.joined(separator: "\n"), language: language)) }
    flush()
    return blocks
}
