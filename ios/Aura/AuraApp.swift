import SwiftUI

@main
struct AuraApp: App {
    @State private var model = AppModel()
    @State private var voice = Voice()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .environment(voice)
                .tint(Theme.ink)
        }
    }
}

enum Screen: Hashable { case chats, models, settings }

struct RootView: View {
    @Environment(AppModel.self) private var model
    @State private var path: [Screen] = []
    @State private var menu = false

    var body: some View {
        NavigationStack(path: $path) {
            ChatView(onMenu: { menu = true }, onModels: { path = [.models] })
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Screen.self) { screen in
                    switch screen {
                    case .chats: ChatsView { path = [] }
                    case .models: ModelsView()
                    case .settings: SettingsView()
                    }
                }
        }
        .fullScreenCover(isPresented: $menu) {
            MenuView(
                onNewChat: { model.repository.newChat(); path = []; menu = false },
                onOpen: { path = [$0]; menu = false },
                onClose: { menu = false }
            )
        }
    }
}

struct MenuView: View {
    let onNewChat: () -> Void
    let onOpen: (Screen) -> Void
    let onClose: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Spacer()
                Button(action: onClose) { Image(systemName: "xmark").frame(width: 44, height: 44) }
                    .accessibilityLabel("Close menu")
            }
            .padding(.horizontal, 8)
            item("New chat", onNewChat)
            item("Chats") { onOpen(.chats) }
            item("Models") { onOpen(.models) }
            item("Settings") { onOpen(.settings) }
            Spacer()
            Text("Your intelligence. Your device. Your rules.")
                .font(.footnote).foregroundStyle(Theme.muted).padding(Theme.margin)
        }
        .background(Theme.paper)
    }

    private func item(_ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.title2.weight(.medium)).foregroundStyle(Theme.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, Theme.margin).padding(.vertical, 14)
                .contentShape(Rectangle())
        }
    }
}
