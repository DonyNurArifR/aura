import SwiftUI
import UIKit

/// Ink on paper, in both themes. Red is only for failure and deletion.
enum Theme {
    static let margin: CGFloat = 20
    /// Widest the content gets; wider windows centre it.
    static let contentMaxWidth: CGFloat = 720
    static let ink = color(0x111111, 0xF2F2F2)
    static let paper = color(0xFFFFFF, 0x0B0B0C)
    static let muted = color(0x6B6B6B, 0x9A9A9A)
    static let line = color(0xEBEBEB, 0x333336)
    static let fill = color(0xF5F5F5, 0x1A1A1A)
    static let danger = color(0xB42318, 0xFF8A80)

    private static func color(_ light: UInt32, _ dark: UInt32) -> Color {
        Color(UIColor { traits in
            let v = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat(v >> 16 & 0xFF) / 255, green: CGFloat(v >> 8 & 0xFF) / 255, blue: CGFloat(v & 0xFF) / 255, alpha: 1)
        })
    }
}
