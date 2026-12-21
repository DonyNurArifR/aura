import AuraCore
import SwiftUI

struct ChatsView: View {
    let onOpen: () -> Void

    @Environment(AppModel.self) private var model
    @State private var deleting: Chat?

    var body: some View {
        List {
            if model.repository.chats.isEmpty {
                Text("No chats yet.").foregroundStyle(Theme.muted)
            }
            ForEach(model.repository.chats) { chat in
                HStack {
                    Button {
                        model.repository.open(chat.id)
                        onOpen()
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(chat.title).foregroundStyle(Theme.ink).lineLimit(2)
                            Text(chat.updated.formatted(date: .abbreviated, time: .shortened))
                                .font(.footnote).foregroundStyle(Theme.muted)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    Button { deleting = chat } label: { Image(systemName: "trash") }
                        .accessibilityLabel("Delete \(chat.title)")
                }
                .buttonStyle(.borderless)
            }
        }
        .listStyle(.plain)
        .navigationTitle("Chats")
        .confirmationDialog("Delete this chat?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), titleVisibility: .visible, presenting: deleting) { chat in
            Button("Delete", role: .destructive) { model.repository.delete(chat.id) }
        } message: { chat in
            Text("\"\(chat.title)\" is removed from this device. This cannot be undone.")
        }
    }
}
