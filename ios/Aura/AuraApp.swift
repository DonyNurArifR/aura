import SwiftUI

@main
struct AuraApp: App {
    @State private var model = AppModel()
    @State private var voice = Voice()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .preferredColorScheme(model.theme == "dark" ? .dark : model.theme == "light" ? .light : nil)
                .modifier(TextSize(choice: model.textSize))
                .environment(voice)
                .tint(Theme.ink)
        }
    }
}

/// Scales text relative to the system setting only when the user asked for a size.
private struct TextSize: ViewModifier {
    let choice: String
    @ViewBuilder func body(content: Content) -> some View {
        switch choice {
        case "small": content.dynamicTypeSize(.small)
        case "large": content.dynamicTypeSize(.xxLarge)
        case "larger": content.dynamicTypeSize(.xxxLarge)
        default: content
        }
    }
}

enum Screen: Hashable { case models, settings, icon, customIcon, personalize }

/// From this width the chat list stays open beside the conversation instead of sliding in.
private let wideWindow: CGFloat = 840
private let drawerWidth: CGFloat = 320

struct RootView: View {
    @Environment(AppModel.self) private var model
    @State private var path: [Screen] = RootView.startPath()
    @State private var drawerOpen = RootView.startDrawer()

    // Debug only: `-screen menu|chats|models|settings` opens that screen at launch for screenshots.
    private static func launchScreen() -> String? {
        #if DEBUG
        let a = ProcessInfo.processInfo.arguments
        if let i = a.firstIndex(of: "-screen"), i + 1 < a.count { return a[i + 1] }
        #endif
        return nil
    }
    private static func startDrawer() -> Bool { launchScreen() == "menu" || launchScreen() == "chats" }
    private static func startPath() -> [Screen] {
        switch launchScreen() {
        case "models": [.models]
        case "settings": [.settings]
        case "personalize": [.settings, .personalize]
        case "icon": [.settings, .icon]
        case "customicon": [.settings, .icon, .customIcon]
        default: []
        }
    }

    var body: some View {
        GeometryReader { geo in
            let wide = geo.size.width >= wideWindow
            ZStack(alignment: .leading) {
                Theme.paper.ignoresSafeArea()
                if wide {
                    HStack(spacing: 0) {
                        drawer.frame(width: drawerWidth)
                        Divider()
                        content(wide: true).frame(maxWidth: .infinity)
                    }
                } else {
                    content(wide: false).frame(maxWidth: .infinity)
                    if drawerOpen {
                        Color.black.opacity(0.35).ignoresSafeArea()
                            .onTapGesture { drawerOpen = false }
                            .accessibilityElement().accessibilityLabel("Close menu").accessibilityAddTraits(.isButton)
                            .transition(.opacity)
                        drawer.frame(width: min(drawerWidth, geo.size.width * 0.86))
                            .shadow(color: .black.opacity(0.15), radius: 12)
                            .accessibilityAddTraits(.isModal)
                            .transition(.move(edge: .leading))
                    }
                }
            }
            .animation(.easeOut(duration: 0.22), value: drawerOpen)
            // Swipe in from the left edge to open, or back to close. Other screens keep the back swipe.
            .simultaneousGesture(
                DragGesture(minimumDistance: 16).onEnded { drag in
                    guard !wide, path.isEmpty else { return }
                    if !drawerOpen, drag.startLocation.x < 28, drag.translation.width > 60 { drawerOpen = true }
                    if drawerOpen, drag.translation.width < -60, abs(drag.translation.height) < 80 { drawerOpen = false }
                }
            )
            .onChange(of: wide) { _, nowWide in if nowWide { drawerOpen = false } }
        }
    }

    private func content(wide: Bool) -> some View {
        NavigationStack(path: $path) {
            ChatView(onMenu: wide ? nil : { drawerOpen = true }, onModels: { path = [.models] })
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Screen.self) { screen in
                    switch screen {
                    case .models: ModelsView()
                    case .settings: SettingsView()
                    case .icon: IconView()
                    case .customIcon: CustomIconView()
                    case .personalize: PersonalizeView()
                    }
                }
        }
        // iPad and wide windows: keep a readable centred column.
        .frame(maxWidth: Theme.contentMaxWidth)
        .frame(maxWidth: .infinity)
    }

    private var drawer: some View {
        ChatDrawerView(
            onNewChat: { model.repository.newChat(); path = []; drawerOpen = false },
            onTemporary: { model.repository.startTemporary(); path = []; drawerOpen = false },
            onOpenChat: { model.repository.open($0); path = []; drawerOpen = false },
            onGo: { path = [$0]; drawerOpen = false }
        )
    }
}
