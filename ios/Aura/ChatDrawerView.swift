import AuraCore
import SwiftUI

/// The chat list that sits beside the conversation: new chat, search, chats grouped by when they were
/// used, and the other screens at the bottom. A side drawer on iPhone, always visible on wide windows.
struct ChatDrawerView: View {
    let onNewChat: () -> Void
    let onTemporary: () -> Void
    let onOpenChat: (UUID) -> Void
    let onGo: (Screen) -> Void

    @Environment(AppModel.self) private var model
    @State private var query = ""
    @State private var renaming: Chat?
    @State private var renameText = ""
    @State private var deleting: Chat?

    private var repository: ChatRepository { model.repository }
    private var groups: [ChatGroup] { ChatList.group(ChatList.search(repository.chats, query)) }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("AURA").font(.headline)
                .padding(.horizontal, Theme.margin).padding(.top, 20).padding(.bottom, 8)
            row("New chat", symbol: "square.and.pencil", action: onNewChat)
            row("Temporary chat", symbol: "eye.slash", action: onTemporary)
            search
            list
            Divider().padding(.horizontal, Theme.margin).padding(.vertical, 4)
            row("Models", action: { onGo(.models) })
            row("Settings", action: { onGo(.settings) })
                .padding(.bottom, 8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Theme.paper)
        .alert("Rename chat", isPresented: Binding(get: { renaming != nil }, set: { if !$0 { renaming = nil } })) {
            TextField("Name", text: $renameText)
            Button("Save") { if let chat = renaming { repository.rename(chat.id, to: renameText) } }
            Button("Cancel", role: .cancel) {}
        }
        .confirmationDialog("Delete this chat?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible, presenting: deleting) { chat in
            Button("Delete", role: .destructive) { repository.delete(chat.id) }
        } message: { chat in
            Text("\"\(chat.title)\" is removed from this device. This cannot be undone.")
        }
    }

    private var search: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Theme.muted).accessibilityHidden(true)
            TextField("Search chats", text: $query).submitLabel(.search)
                .autocorrectionDisabled().textInputAutocapitalization(.never)
            if !query.isEmpty {
                Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.muted).frame(width: 44, height: 44) }
                    .accessibilityLabel("Clear search")
            }
        }
        .padding(.leading, 14).padding(.trailing, query.isEmpty ? 14 : 0).frame(minHeight: 44)
        .overlay(Capsule().stroke(Theme.line))
        .padding(.horizontal, 12).padding(.vertical, 8)
    }

    private var list: some View {
        List {
            if groups.isEmpty {
                Text(query.isEmpty ? "No chats yet." : "No chats match.").foregroundStyle(Theme.muted)
                    .listRowSeparator(.hidden).listRowBackground(Color.clear)
            }
            ForEach(groups, id: \.label) { group in
                Section {
                    ForEach(group.chats) { chat in chatRow(chat) }
                } header: {
                    Text(group.label).font(.footnote).foregroundStyle(Theme.muted).textCase(nil)
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
    }

    private func chatRow(_ chat: Chat) -> some View {
        HStack(spacing: 4) {
            if chat.pinned {
                Image(systemName: "pin.fill").font(.caption).foregroundStyle(Theme.muted).accessibilityLabel("Pinned")
            }
            Button { onOpenChat(chat.id) } label: {
                Text(chat.title.isEmpty ? "Untitled" : chat.title).foregroundStyle(Theme.ink).lineLimit(2).multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).contentShape(Rectangle())
            }
            Menu { actions(chat) } label: {
                Image(systemName: "ellipsis").foregroundStyle(Theme.ink).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .accessibilityLabel("More options for \(chat.title)")
        }
        .buttonStyle(.borderless)
        .listRowBackground(chat.id == repository.currentID ? Theme.fill : Color.clear)
        .listRowSeparator(.hidden)
        .listRowInsets(EdgeInsets(top: 0, leading: 16, bottom: 0, trailing: 4))
        .contextMenu { actions(chat) }
        .swipeActions(edge: .trailing) {
            Button(role: .destructive) { deleting = chat } label: { Label("Delete", systemImage: "trash") }
        }
        .swipeActions(edge: .leading) {
            Button { repository.pin(chat.id, !chat.pinned) } label: { Label(chat.pinned ? "Unpin" : "Pin", systemImage: "pin") }.tint(Theme.muted)
        }
    }

    @ViewBuilder private func actions(_ chat: Chat) -> some View {
        Button { renameText = chat.title; renaming = chat } label: { Label("Rename", systemImage: "pencil") }
        Button { repository.pin(chat.id, !chat.pinned) } label: { Label(chat.pinned ? "Unpin" : "Pin", systemImage: chat.pinned ? "pin.slash" : "pin") }
        // The system sheet lets the user pick where it goes; AURA sends nothing itself.
        ShareLink(item: repository.export(chat.id) ?? chat.title, subject: Text(chat.title)) { Label("Share", systemImage: "square.and.arrow.up") }
        Button(role: .destructive) { deleting = chat } label: { Label("Delete", systemImage: "trash") }
    }

    private func row(_ label: String, symbol: String? = nil, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                if let symbol { Image(systemName: symbol).frame(width: 22).accessibilityHidden(true) }
                Text(label).font(.body)
                Spacer(minLength: 0)
            }
            .foregroundStyle(Theme.ink)
            .padding(.horizontal, Theme.margin).frame(minHeight: 48).contentShape(Rectangle())
        }
    }
}
