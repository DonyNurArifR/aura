import SwiftUI

struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @State private var confirming = false

    var body: some View {
        @Bindable var model = model
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
        List {
            Toggle(isOn: $model.speakReplies) { label("Speak replies", "Uses a voice on this phone") }
            Toggle(isOn: $model.useGPU) { label("Use GPU", "Faster where the phone supports it") }
            if !model.repository.chats.isEmpty {
                Button("Delete all chats", role: .destructive) { confirming = true }.foregroundStyle(Theme.danger)
            }
            Text("Version \(version). Chats stay on this phone. Only model downloads use the network.")
                .font(.footnote).foregroundStyle(Theme.muted).listRowSeparator(.hidden)
        }
        .listStyle(.plain)
        .tint(.green)
        .navigationTitle("Settings")
        .confirmationDialog("Delete all chats?", isPresented: $confirming, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { model.repository.deleteAll() }
        } message: {
            Text("Every saved chat is removed from this phone. This cannot be undone.")
        }
    }

    private func label(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
            Text(detail).font(.footnote).foregroundStyle(Theme.muted)
        }
    }
}
