import AuraCore
import SwiftUI
import UniformTypeIdentifiers

struct ModelsView: View {
    @Environment(AppModel.self) private var model
    @State private var removing: ModelEntry?
    @State private var picking = false

    var body: some View {
        let installed = model.models.filter { model.installs[$0.id] == .installed }
        let available = model.models.filter { model.installs[$0.id] != .installed }
        // Only while nothing is installed: the first model in the list that this device can take.
        let recommended = installed.isEmpty ? available.first { model.unavailableReason($0) == nil }?.id : nil
        List {
            if !installed.isEmpty {
                Section("On this device") { ForEach(installed) { row($0) } }
            }
            Section("Available") { ForEach(available) { row($0, recommended: $0.id == recommended) } }
            Section("Your own model") {
                Button { picking = true } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Import model file").foregroundStyle(Theme.ink)
                        Text(model.importStatus ?? "A .litertlm file from your device. It is not checked or tested.")
                            .font(.footnote).foregroundStyle(Theme.muted)
                    }
                }
            }
            Text("Downloaded from Hugging Face and checked before use. Keep AURA open while a model downloads.")
                .font(.footnote).foregroundStyle(Theme.muted).listRowSeparator(.hidden)
        }
        .listStyle(.plain)
        .navigationTitle("Models")
        // Model files have no registered type, so any file may be picked; the content is checked.
        .fileImporter(isPresented: $picking, allowedContentTypes: [.data]) { result in
            if case .success(let url) = result { model.importModel(url) }
        }
        .confirmationDialog("Remove \(removing?.name ?? "")?", isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible, presenting: removing) { entry in
            Button("Remove", role: .destructive) { model.remove(entry) }
        } message: { entry in
            Text(entry.isImported
                ? "The imported file is deleted from this device. Your original is not touched."
                : "The model is deleted from this device. You can download it again.")
        }
    }

    private func row(_ entry: ModelEntry, recommended: Bool = false) -> some View {
        let state = model.installs[entry.id] ?? .notInstalled
        let ram = entry.ramGB > 0 ? "needs \(entry.ramGB) GB RAM" : "not tested"
        let facts = "\(gigabytes(entry.size)) GB \u{00B7} \(ram) \u{00B7} \(entry.license)"
        // Known before the tap: no point offering a download the device cannot take.
        let blocked = state == .notInstalled ? model.unavailableReason(entry) : nil
        return HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(entry.name)
                switch state {
                case .installed:
                    note(model.activeID == entry.id ? "In use \u{00B7} \(facts)" : facts)
                case .notInstalled:
                    note((recommended ? "Recommended for this device\n" : "") + "\(entry.note)\n\(facts)" + (blocked.map { "\n\($0)" } ?? ""))
                case .downloading(let progress):
                    note("Downloading \(Int(progress * 100))%")
                    ProgressView(value: progress)
                case .verifying:
                    note("Verifying")
                case .failed(let why):
                    Text(why).font(.footnote).foregroundStyle(Theme.danger)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            switch state {
            case .installed:
                if model.activeID != entry.id {
                    Button("Use") { model.select(entry.id) }.buttonStyle(Pill()).accessibilityIdentifier("use_\(entry.id)")
                } else if !model.scripted {
                    Button("Unload") { model.unload() }.buttonStyle(Pill()).accessibilityIdentifier("unload_\(entry.id)")
                }
                Button("Remove", role: .destructive) { removing = entry }
                    .foregroundStyle(Theme.danger).accessibilityIdentifier("remove_\(entry.id)")
            case .downloading, .verifying:
                Button("Cancel") { model.cancelDownload(entry.id) }.buttonStyle(Pill())
            default:
                Button(state == .notInstalled ? "Get" : "Retry") { model.download(entry) }
                    .buttonStyle(Pill())
                    .disabled(blocked != nil)
                    .accessibilityIdentifier("get_\(entry.id)")
            }
        }
        .buttonStyle(.borderless)
        .font(.body)
    }

    private func note(_ text: String) -> some View {
        Text(text).font(.footnote).foregroundStyle(Theme.muted)
    }
}
