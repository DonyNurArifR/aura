import AuraCore
import SwiftUI
import UIKit

private let starters = ["Explain something to me", "Help me write a short message", "Give me ideas for dinner tonight"]

struct ChatView: View {
    let onMenu: (() -> Void)?
    let onModels: () -> Void

    @Environment(AppModel.self) private var model
    @Environment(Voice.self) private var voice
    @State private var input = ""
    /// The user message being rewritten; the next send replaces it and what followed.
    @State private var editing: AuraCore.Message?
    @State private var atBottom = true

    private var session: ChatSession { model.repository.session }

    private var title: String {
        let repository = model.repository
        if repository.temporary { return "Temporary chat" }
        guard let id = repository.currentID, let chat = repository.chats.first(where: { $0.id == id }), !chat.title.isEmpty else { return "AURA" }
        return chat.title
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                if let onMenu {
                    Button(action: onMenu) { Image(systemName: "line.3.horizontal").frame(width: 44, height: 44) }
                        .accessibilityLabel("Menu")
                }
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).font(.headline).lineLimit(1).accessibilityAddTraits(.isHeader)
                    // Which model answers; one tap opens the list to change it, as in the other chat apps.
                    if let active = model.activeName {
                        Button(action: onModels) { Text(active).font(.footnote).foregroundStyle(Theme.muted).lineLimit(1) }
                            .accessibilityLabel("Model \(active). Change model")
                    }
                }
                .padding(.horizontal, onMenu == nil ? 0 : 4)
                Spacer(minLength: 8)
                // A shortcut for the most common action; hidden while there is nothing to leave.
                if !session.messages.isEmpty && !session.working {
                    Button { model.repository.newChat() } label: { Image(systemName: "square.and.pencil").frame(width: 44, height: 44) }
                        .accessibilityLabel("New chat")
                }
            }
            .padding(.leading, onMenu == nil ? Theme.margin : 8).padding(.trailing, 8)

            if let status = model.status ?? (model.scripted ? "Demo: replies are scripted." : nil) {
                Text(status).font(.footnote).foregroundStyle(Theme.muted)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, Theme.margin)
            }

            if session.messages.isEmpty { welcome } else { conversation }
            if editing != nil {
                HStack {
                    Text("Editing your message. Sending replaces it and the replies after it.")
                        .font(.footnote).foregroundStyle(Theme.muted)
                    Spacer(minLength: 0)
                    Button { editing = nil; input = "" } label: { Image(systemName: "xmark").frame(width: 44, height: 44) }
                        .accessibilityLabel("Cancel editing")
                }
                .padding(.leading, Theme.margin).padding(.trailing, 8)
            }
            composer
        }
        .background(Theme.paper)
        // Leaving a chat drops a half-made edit; it belonged to the other conversation.
        .onChange(of: model.repository.currentID) { _, _ in editing = nil }
        .onChange(of: model.repository.temporary) { _, _ in editing = nil }
        // A temporary or unsaved chat has no id, so also drop an edit whose message is gone.
        .onChange(of: session.messages.count) { _, _ in
            if let e = editing, !session.messages.contains(where: { $0.id == e.id }) { editing = nil; input = "" }
        }
        .onChange(of: session.working) { was, now in
            // Only a reply that finished while this screen was watching is read aloud.
            if was, !now, model.speakReplies, let last = session.messages.last, last.role == .assistant, !last.notice {
                voice.speak(last.text)
            }
        }
    }

    private var welcome: some View {
        VStack(alignment: .leading, spacing: 8) {
            Spacer()
            Text(model.activeID == nil ? "Pick a model first" : model.repository.temporary ? "Temporary chat" : model.callMe.isEmpty ? "What do you need?" : "Hello, \(model.callMe)")
                .font(.title.weight(.semibold))
            Text(model.activeID == nil
                ? "AURA runs on this device. Download a model once, then chat without a connection."
                : model.repository.temporary ? "This chat is not saved. It is gone when you leave it." : "Your chats stay on this device.")
                .foregroundStyle(Theme.muted)
            if model.activeID == nil {
                Button("Choose a model", action: onModels).buttonStyle(Primary()).padding(.top, 8)
            } else {
                ForEach(starters, id: \.self) { text in
                    Button { send(text) } label: {
                        Text(text).foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 18).padding(.vertical, 15)
                            .background(Theme.fill, in: RoundedRectangle(cornerRadius: 16))
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, Theme.margin).padding(.vertical, 12)
    }

    private var conversation: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 16) {
                    ForEach(session.messages) { message in
                        row(message)
                    }
                    // Nothing written yet, or the model is still reasoning.
                    if session.working && session.messages.last?.streaming != true {
                        Text("Thinking\u{2026}").foregroundStyle(Theme.muted)
                    }
                    // Whether this is on screen tells if the newest message is in view.
                    Color.clear.frame(height: 1).id("bottom")
                        .onAppear { atBottom = true }
                        .onDisappear { atBottom = false }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, Theme.margin).padding(.vertical, 12)
            }
            // Keeps a growing reply in view.
            .defaultScrollAnchor(.bottom)
            .scrollDismissesKeyboard(.interactively)
            .overlay(alignment: .bottom) {
                if !atBottom {
                    Button { withAnimation { proxy.scrollTo("bottom", anchor: .bottom) } } label: {
                        Image(systemName: "arrow.down").font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                            .frame(width: 44, height: 44).background(Theme.fill, in: Circle())
                            .overlay(Circle().stroke(Theme.line))
                    }
                    .padding(.bottom, 12)
                    .accessibilityLabel("Scroll to latest")
                }
            }
        }
    }

    /// A quiet icon under a message, like the other chat apps. The label is for VoiceOver.
    private func actionIcon(_ symbol: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol).font(.system(size: 16)).foregroundStyle(Theme.muted)
                .frame(width: 44, height: 44).contentShape(Rectangle())
        }
        .accessibilityLabel(label)
    }

    @ViewBuilder private func row(_ message: AuraCore.Message) -> some View {
        if message.role == .user {
            VStack(alignment: .trailing, spacing: 4) {
                Text(message.text).textSelection(.enabled)
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(Theme.fill, in: RoundedRectangle(cornerRadius: 18))
                HStack(spacing: 0) {
                    actionIcon("doc.on.doc", "Copy") { UIPasteboard.general.string = message.text }
                    if !session.working && model.ready {
                        actionIcon("pencil", "Edit") { editing = message; input = message.text }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
        } else {
            VStack(alignment: .leading, spacing: 8) {
                if message.notice {
                    Text(message.text).foregroundStyle(Theme.muted)
                } else {
                    MarkdownView(text: message.text)
                }
                if !message.streaming {
                    HStack(spacing: 0) {
                        if !message.notice { actionIcon("doc.on.doc", "Copy") { UIPasteboard.general.string = message.text } }
                        if !message.notice { actionIcon("speaker.wave.2", "Read aloud") { voice.speak(message.text) } }
                        if message.id == session.messages.last?.id && !session.working && model.ready {
                            actionIcon("arrow.clockwise", "Regenerate") { session.regenerate() }
                        }
                    }
                    // The icon is 44 pt wide; pull it back so it lines up with the reply text.
                    .padding(.leading, -12)
                }
            }
        }
    }

    private var composer: some View {
        HStack(alignment: .bottom, spacing: 8) {
            TextField("Ask AURA", text: $input, axis: .vertical)
                .lineLimit(1...6).padding(.vertical, 9)
                .accessibilityIdentifier("chat_input")
            if voice.canListen && !session.working {
                Button { voice.toggle { input = $0 } } label: {
                    Image(systemName: voice.listening ? "mic.fill" : "mic").frame(width: 40, height: 40)
                }
                .accessibilityLabel("Voice input")
            }
            if session.working {
                roundButton("stop.fill", "Stop", enabled: true) { session.cancel() }
            } else {
                roundButton("arrow.up", "Send", enabled: canSend) { send(input) }
            }
        }
        .padding(.leading, 20).padding(.trailing, 4).padding(.vertical, 4)
        .overlay(RoundedRectangle(cornerRadius: 26).stroke(Theme.line))
        .padding(.horizontal, 12).padding(.top, 8).padding(.bottom, 12)
    }

    private var canSend: Bool { model.ready && !input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    private func roundButton(_ symbol: String, _ label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol).font(.body.weight(.semibold))
                .foregroundStyle(enabled ? Theme.paper : Theme.muted)
                .frame(width: 40, height: 40)
                .background(enabled ? Theme.ink : Theme.fill, in: Circle())
        }
        .disabled(!enabled)
        .accessibilityLabel(label)
    }

    private func send(_ text: String) {
        guard model.ready, !session.working else { return }
        voice.stop()
        if let rewriting = editing { session.edit(rewriting.id, to: text) } else { session.send(text) }
        editing = nil
        input = ""
        // Put the keyboard away so the whole reply is visible as it arrives.
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}

/// A quiet outlined button, the same look as Android's secondary buttons.
struct Pill: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.body.weight(.medium)).foregroundStyle(Theme.ink)
            .padding(.horizontal, 18).frame(minHeight: 44)
            .overlay(Capsule().stroke(Theme.line, lineWidth: 1))
            .contentShape(Capsule())
            .opacity(enabled ? (configuration.isPressed ? 0.6 : 1) : 0.4)
    }
}

struct Primary: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.body.weight(.medium)).foregroundStyle(Theme.paper)
            .padding(.horizontal, 22).padding(.vertical, 13)
            .background(Theme.ink.opacity(configuration.isPressed ? 0.7 : 1), in: Capsule())
    }
}
