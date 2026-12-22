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

enum Screen: Hashable { case chats, models, settings, icon, customIcon }

struct RootView: View {
    @Environment(AppModel.self) private var model
    @State private var path: [Screen] = RootView.startPath()
    @State private var menu = RootView.startMenu()

    // Debug only: `-screen menu|chats|models|settings` opens that screen at launch for screenshots.
    private static func launchScreen() -> String? {
        #if DEBUG
        let a = ProcessInfo.processInfo.arguments
        if let i = a.firstIndex(of: "-screen"), i + 1 < a.count { return a[i + 1] }
        #endif
        return nil
    }
    private static func startMenu() -> Bool { launchScreen() == "menu" }
    private static func startPath() -> [Screen] {
        switch launchScreen() {
        case "chats": [.chats]
        case "models": [.models]
        case "settings": [.settings]
        case "icon": [.settings, .icon]
        case "customicon": [.settings, .icon, .customIcon]
        default: []
        }
    }

    var body: some View {
        ZStack {
        Theme.paper.ignoresSafeArea()
        NavigationStack(path: $path) {
            ChatView(onMenu: { menu = true }, onModels: { path = [.models] })
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Screen.self) { screen in
                    switch screen {
                    case .chats: ChatsView { path = [] }
                    case .models: ModelsView()
                    case .settings: SettingsView()
                    case .icon: IconView()
                    case .customIcon: CustomIconView()
                    }
                }
        }
        // iPad and wide windows: keep a readable centred column.
        .frame(maxWidth: Theme.contentMaxWidth)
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
        .frame(maxWidth: Theme.contentMaxWidth)
        .frame(maxWidth: .infinity)
        .background(Theme.paper.ignoresSafeArea())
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
