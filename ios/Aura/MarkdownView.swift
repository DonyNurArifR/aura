import AuraCore
import SwiftUI
import UIKit

struct MarkdownView: View {
    let text: String

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(parseMarkdown(text).enumerated()), id: \.offset) { _, block in
                view(block)
            }
        }
        .textSelection(.enabled)
    }

    @ViewBuilder private func view(_ block: Block) -> some View {
        switch block {
        case .paragraph(let text):
            inline(text)
        case .heading(let text):
            inline(text).font(.headline)
        case .item(let marker, let depth, let text):
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                Text(marker)
                inline(text)
            }
            .padding(.leading, CGFloat(depth) * 20)
        case .code(let code):
            VStack(alignment: .trailing, spacing: 4) {
                ScrollView(.horizontal) {
                    Text(code).font(.system(.footnote, design: .monospaced)).frame(alignment: .leading)
                }
                Button("Copy code") { UIPasteboard.general.string = code }.font(.footnote.weight(.medium))
            }
            .padding(12)
            .frame(maxWidth: .infinity)
            .background(Theme.fill, in: RoundedRectangle(cornerRadius: 12))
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
