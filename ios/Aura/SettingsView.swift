import SwiftUI

struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @State private var confirming = false

    var body: some View {
        @Bindable var model = model
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
        List {
            NavigationLink(value: Screen.personalize) {
                label("Personalize", model.callMe.isEmpty && model.replyStyle.isEmpty ? "Your name and how AURA should reply" : "On")
            }
            Section("Appearance") {
                Picker("Theme", selection: $model.theme) {
                    Text("System").tag("system"); Text("Light").tag("light"); Text("Dark").tag("dark")
                }.pickerStyle(.segmented)
                Picker("Text size", selection: $model.textSize) {
                    Text("Small").tag("small"); Text("Default").tag("default"); Text("Large").tag("large"); Text("Larger").tag("larger")
                }.pickerStyle(.segmented)
            }
            Section("Replies") {
            Toggle(isOn: $model.speakReplies) { label("Speak replies", "Uses a voice on this device") }
            Toggle(isOn: $model.useGPU) { label("Use GPU", "Faster where this device supports it") }
            NavigationLink(value: Screen.icon) { label("App icon", currentIconName()) }
            }
            if let all = model.repository.exportAll() {
                // The system sheet lets the user pick where it goes; AURA sends nothing itself.
                ShareLink(item: all, subject: Text("AURA chats")) { Text("Export all chats") }
            }
            if !model.repository.chats.isEmpty {
                Button("Delete all chats", role: .destructive) { confirming = true }.foregroundStyle(Theme.danger)
            }
            Text("Version \(version). Chats stay on this device. Only model downloads use the network.")
                .font(.footnote).foregroundStyle(Theme.muted).listRowSeparator(.hidden)
        }
        .listStyle(.plain)
        .tint(.green)
        .navigationTitle("Settings")
        .confirmationDialog("Delete all chats?", isPresented: $confirming, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { model.repository.deleteAll() }
        } message: {
            Text("Every saved chat is removed from this device. This cannot be undone.")
        }
    }

    private func label(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
            Text(detail).font(.footnote).foregroundStyle(Theme.muted)
        }
    }
}
