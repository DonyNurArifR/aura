import AuraCore
import SwiftUI

/// What AURA calls the user and how they want replies written. Typed by the user, kept on this device.
struct PersonalizeView: View {
    @Environment(AppModel.self) private var model
    @State private var name = ""
    @State private var style = ""
    @State private var loaded = false

    private var changed: Bool {
        Personalization.clean(name, Personalization.maxName) != model.callMe
            || Personalization.clean(style, Personalization.maxStyle) != model.replyStyle
    }

    var body: some View {
        Form {
            Section {
                Text("Written by you and kept on this device. AURA reads it when a new conversation starts. It changes tone and format only, never what AURA is allowed to do.")
                    .font(.footnote).foregroundStyle(Theme.muted)
            }.listRowBackground(Color.clear)
            Section {
                TextField("What should AURA call you?", text: $name)
                    .onChange(of: name) { _, v in if v.count > Personalization.maxName { name = String(v.prefix(Personalization.maxName)) } }
                    .accessibilityLabel("What should AURA call you?")
            } footer: { Text("\(name.count)/\(Personalization.maxName)") }
            .listRowBackground(Theme.fill)
            Section {
                TextField("Short answers. No emoji. Explain it as if I am new to it.", text: $style, axis: .vertical)
                    .lineLimit(4...10)
                    .onChange(of: style) { _, v in if v.count > Personalization.maxStyle { style = String(v.prefix(Personalization.maxStyle)) } }
                    .accessibilityLabel("How should AURA reply?")
            } header: { Text("How should AURA reply?") } footer: { Text("\(style.count)/\(Personalization.maxStyle)") }
            .listRowBackground(Theme.fill)
            Section {
                Button("Save") { model.savePersonalization(name: name, style: style) }.disabled(!changed)
                if !model.callMe.isEmpty || !model.replyStyle.isEmpty {
                    Button("Clear", role: .destructive) { name = ""; style = ""; model.savePersonalization(name: "", style: "") }
                }
            }.listRowBackground(Theme.fill)
        }
        .scrollContentBackground(.hidden)
        .background(Theme.paper)
        .navigationTitle("Personalize")
        .onAppear {
            if !loaded { name = model.callMe; style = model.replyStyle; loaded = true }
        }
    }
}
