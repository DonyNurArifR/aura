import AuraCore
import SwiftUI

/// The single icon slot the user designs. It can be redrawn as often as they like.
struct CustomIconView: View {
    @Environment(AppModel.self) private var model
    @State private var saved = CustomIconStore.load()
    @State private var draft: CustomIcon?
    @State private var request = ""
    @State private var working = false
    @State private var message: String?
    @FocusState private var typing: Bool

    private var shown: CustomIcon? { draft ?? saved }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Describe an icon and the model on this device draws it. There is one slot, and you can change it as often as you like.")
                    .foregroundStyle(Theme.muted)
                preview.frame(maxWidth: .infinity)
                TextField("What should it look like?", text: $request, axis: .vertical)
                    .lineLimit(2...4)
                    .focused($typing)
                    .padding(14)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Theme.line, lineWidth: 1))
                    .disabled(working)
                    .onChange(of: request) { _, new in if new.count > IconDesigner.maxRequest { request = String(new.prefix(IconDesigner.maxRequest)) } }
                Button(working ? "Drawing…" : (shown == nil ? "Draw it" : "Draw again")) { draw() }
                    .buttonStyle(Primary()).frame(maxWidth: .infinity)
                    .disabled(working || request.trimmingCharacters(in: .whitespaces).isEmpty)
                if let draft {
                    Button("Use this icon") { CustomIconStore.save(draft); saved = draft; self.draft = nil; message = "Saved." }
                        .buttonStyle(Primary()).frame(maxWidth: .infinity)
                } else if let saved, let file = CustomIconStore.exportFile(saved) {
                    ShareLink(item: file) { Text("Save as image") }.buttonStyle(Pill()).frame(maxWidth: .infinity)
                }
                if let message { Text(message) }
                Text("""
                iPhone and iPad only let an app switch between icons that were built into it, so your drawing cannot replace the AURA icon on the home screen. \
                To put it there, tap Save as image, then in the Shortcuts app make a shortcut that opens AURA, choose Add to Home Screen and use this picture as its icon. \
                Your words and the drawing stay on this device.
                """)
                .font(.footnote).foregroundStyle(Theme.muted)
            }
            .padding(.horizontal, 20).padding(.bottom, 24)
        }
        .scrollDismissesKeyboard(.interactively)
        .navigationTitle("Your own icon")
        .navigationBarTitleDisplayMode(.large)
    }

    @ViewBuilder private var preview: some View {
        let shape = RoundedRectangle(cornerRadius: 40, style: .continuous)
        Group {
            if let shown {
                Image(uiImage: CustomIconStore.render(shown, size: 512)).resizable().scaledToFit()
                    .accessibilityLabel(draft != nil ? "Your new icon, not saved yet" : "Your saved icon")
            } else {
                Text("Nothing yet").foregroundStyle(Theme.muted)
            }
        }
        .frame(width: 168, height: 168)
        .clipShape(shape)
        .overlay(shape.stroke(Theme.line, lineWidth: 1))
    }

    private func draw() {
        guard !working else { return }
        typing = false
        working = true
        message = nil
        let text = request
        Task {
            switch await model.designIcon(text) {
            case .ready(let icon): draft = icon
            case .failed(let reason): message = reason
            }
            working = false
        }
    }
}
