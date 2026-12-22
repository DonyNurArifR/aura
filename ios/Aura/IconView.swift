import SwiftUI

struct AppIconChoice: Identifiable {
    let id: Int
    let name: String
    /// Image in the asset catalog used for the preview.
    let asset: String
    /// Name of the alternate icon set. Nil for the icon the app ships with.
    let icon: String?
}

struct IconView: View {
    @State private var current = UIApplication.shared.alternateIconName
    @State private var failed = false
    private let columns = [GridItem(.adaptive(minimum: 96), spacing: 16)]

    var body: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: 20) {
                ForEach(appIconChoices) { choice in
                    let selected = choice.icon == current
                    Button { pick(choice) } label: {
                        VStack(spacing: 8) {
                            Image(choice.asset)
                                .resizable().aspectRatio(1, contentMode: .fit)
                                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous)
                                    .strokeBorder(selected ? Theme.ink : Theme.line, lineWidth: selected ? 3 : 1))
                            Text(choice.name).font(.footnote)
                                .foregroundStyle(selected ? Theme.ink : Theme.muted)
                                .multilineTextAlignment(.center)
                        }
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(choice.name + (selected ? ", in use" : ""))
                    .accessibilityAddTraits(selected ? [.isSelected] : [])
                }
            }
            .padding(.horizontal, 20).padding(.top, 8)
            NavigationLink(value: Screen.customIcon) {
                HStack(spacing: 14) {
                    Group {
                        if let mine = CustomIconStore.load() {
                            Image(uiImage: CustomIconStore.render(mine, size: 256)).resizable().scaledToFit()
                        } else {
                            Text("+").font(.largeTitle).foregroundStyle(Theme.muted)
                        }
                    }
                    .frame(width: 56, height: 56)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.line, lineWidth: 1))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(CustomIconStore.load() == nil ? "Make your own" : "Your own").foregroundStyle(Theme.ink)
                        Text("The model on this device draws it from your words").font(.footnote).foregroundStyle(Theme.muted)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(Theme.muted)
                }
                .padding(.horizontal, 20).padding(.top, 20)
            }
            .buttonStyle(.plain)
            Text("The icon changes on your home screen. iOS shows a short notice when it does.")
                .font(.footnote).foregroundStyle(Theme.muted)
                .padding(20).frame(maxWidth: .infinity, alignment: .leading)
        }
        .navigationTitle("App icon")
        .navigationBarTitleDisplayMode(.large)
        .alert("Could not change the icon", isPresented: $failed) { Button("OK", role: .cancel) {} }
    }

    private func pick(_ choice: AppIconChoice) {
        guard choice.icon != current else { return }
        UIApplication.shared.setAlternateIconName(choice.icon) { error in
            DispatchQueue.main.async {
                if error == nil { current = choice.icon } else { failed = true }
            }
        }
    }
}

/// Name of the icon in use, for the Settings row.
func currentIconName() -> String {
    let icon = UIApplication.shared.alternateIconName
    return appIconChoices.first { $0.icon == icon }?.name ?? appIconChoices[0].name
}
