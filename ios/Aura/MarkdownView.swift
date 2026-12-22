import AuraCore
import SwiftUI
import UIKit

struct MarkdownView: View {
    let text: String

    var body: some View {
        let blocks = parseMarkdown(text)
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { index, block in
                view(block).padding(.top, index == 0 ? 0 : gap(blocks[index - 1], block))
            }
        }
        .textSelection(.enabled)
    }

    /// Space above a block: tight inside a list, roomy between paragraphs, extra before a heading.
    private func gap(_ previous: Block, _ block: Block) -> CGFloat {
        func isItem(_ b: Block) -> Bool { if case .item = b { return true } else { return false } }
        func isHeading(_ b: Block) -> Bool { if case .heading = b { return true } else { return false } }
        if isHeading(block) { return isHeading(previous) ? 12 : 28 }
        if isHeading(previous) { return 8 }
        if isItem(previous) && isItem(block) { return 8 }
        if isItem(previous) || isItem(block) { return 14 }
        return 18
    }

    @ViewBuilder private func view(_ block: Block) -> some View {
        switch block {
        case .paragraph(let text):
            inline(text).lineSpacing(6)
        case .heading(let level, let text):
            inline(text)
                .font(level == 1 ? .title2.weight(.semibold) : level == 2 ? .title3.weight(.semibold) : .headline)
                .lineSpacing(4)
        case .item(let marker, let depth, let text):
            HStack(alignment: .firstTextBaseline, spacing: 0) {
                Text(marker).foregroundStyle(Theme.muted).frame(minWidth: marker == "\u{2022}" ? 22 : 28, alignment: .leading)
                inline(text).lineSpacing(6).frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.leading, CGFloat(min(depth, 3)) * 20)
        case .quote(let text):
            HStack(spacing: 14) {
                RoundedRectangle(cornerRadius: 2).fill(Theme.line).frame(width: 3)
                inline(text).lineSpacing(6).foregroundStyle(Theme.muted).frame(maxWidth: .infinity, alignment: .leading)
            }
            .fixedSize(horizontal: false, vertical: true)
        case .rule:
            Divider()
        case .table(let header, let rows):
            table(header: header, rows: rows)
        case .code(let code, let language):
            VStack(alignment: .leading, spacing: 0) {
                HStack {
                    Text(language.isEmpty ? "code" : language).font(.footnote).foregroundStyle(Theme.muted)
                    Spacer()
                    Button("Copy code") { UIPasteboard.general.string = code }
                        .font(.footnote.weight(.medium)).frame(minHeight: 44)
                }
                .padding(.leading, 16).padding(.trailing, 8)
                ScrollView(.horizontal, showsIndicators: false) {
                    Text(code).font(.system(.footnote, design: .monospaced)).lineSpacing(3)
                        .padding(.horizontal, 16).padding(.bottom, 16)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Theme.fill, in: RoundedRectangle(cornerRadius: 12))
        }
    }

    /// A table that fits fills the width; a wider one scrolls sideways inside its border.
    private func table(header: [String], rows: [[String]]) -> some View {
        let all = [header] + rows
        let grid = Grid(horizontalSpacing: 0, verticalSpacing: 0) {
            ForEach(Array(all.enumerated()), id: \.offset) { r, row in
                if r > 0 { Divider().gridCellUnsizedAxes(.horizontal) }
                GridRow {
                    ForEach(0..<header.count, id: \.self) { c in
                        inline(c < row.count ? row[c] : "")
                            .font(.subheadline.weight(r == 0 ? .semibold : .regular))
                            .padding(.horizontal, 12).padding(.vertical, 9)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(r == 0 ? Theme.fill : Color.clear)
                    }
                }
            }
        }
        return ViewThatFits(in: .horizontal) {
            grid.fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity)
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(Theme.line, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 10))
            ScrollView(.horizontal, showsIndicators: false) {
                grid.fixedSize()
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Theme.line, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 10))
            }
        }
    }

    /// Bold, italics and code within a line. Links are shown as their text and cannot be opened.
    private func inline(_ text: String) -> Text {
        let options = AttributedString.MarkdownParsingOptions(interpretedSyntax: .inlineOnlyPreservingWhitespace)
        guard var styled = try? AttributedString(markdown: text, options: options) else { return Text(verbatim: text) }
        for run in styled.runs where run.link != nil { styled[run.range].link = nil }
        return Text(styled)
    }
}
