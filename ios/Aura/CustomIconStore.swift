import AuraCore
import SwiftUI
import UIKit

/// The one icon the user makes themselves, kept as the drawing text in a private file.
enum CustomIconStore {
    private static var file: URL {
        let scripted = ProcessInfo.processInfo.arguments.contains("-scripted")
        let dir = URL.applicationSupportDirectory.appendingPathComponent(scripted ? "Scripted" : "Aura")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("custom_icon.txt")
    }

    static func load() -> CustomIcon? {
        (try? String(contentsOf: file, encoding: .utf8)).flatMap(CustomIcon.parse)
    }

    static func save(_ icon: CustomIcon) {
        try? icon.toText().write(to: file, atomically: true, encoding: .utf8)
    }

    /// Draws the icon on the dark tile. The grid is 108 units wide.
    static func render(_ icon: CustomIcon, size: CGFloat = 1024) -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        return UIGraphicsImageRenderer(size: CGSize(width: size, height: size), format: format).image { context in
            let c = context.cgContext
            let k = size / CustomIcon.grid
            let tile = UIColor(red: 14 / 255, green: 14 / 255, blue: 14 / 255, alpha: 1)
            tile.setFill()
            c.fill(CGRect(x: 0, y: 0, width: size, height: size))
            func ink(_ faint: Bool) { UIColor.white.withAlphaComponent(faint ? 0.35 : 1).setFill(); UIColor.white.withAlphaComponent(faint ? 0.35 : 1).setStroke() }
            func disc(_ cx: Double, _ cy: Double, _ r: Double) -> CGRect { CGRect(x: (cx - r) * k, y: (cy - r) * k, width: 2 * r * k, height: 2 * r * k) }
            func polygon(_ shape: IconShape) {
                let points = shape.corners.map { CGPoint(x: $0.0 * k, y: $0.1 * k) }
                guard let first = points.first else { return }
                c.move(to: first)
                points.dropFirst().forEach { c.addLine(to: $0) }
                c.closePath()
                c.fillPath()
            }
            for s in icon.shapes {
                ink(s.faint)
                switch s {
                case .circle(let cx, let cy, let r, _): c.fillEllipse(in: disc(cx, cy, r))
                case .hole(let cx, let cy, let r): tile.setFill(); c.fillEllipse(in: disc(cx, cy, r))
                case .ring(let cx, let cy, let r, let w, _): c.setLineWidth(w * k); c.strokeEllipse(in: disc(cx, cy, r))
                case .arc(let cx, let cy, let r, let start, let sweep, let w, _):
                    c.setLineWidth(w * k); c.setLineCap(.round)
                    let a0 = start * .pi / 180, a1 = (start + sweep) * .pi / 180
                    c.addArc(center: CGPoint(x: cx * k, y: cy * k), radius: r * k, startAngle: a0, endAngle: a1, clockwise: sweep < 0)
                    c.strokePath()
                case .line(let x1, let y1, let x2, let y2, let w, _):
                    c.setLineWidth(w * k); c.setLineCap(.round)
                    c.move(to: CGPoint(x: x1 * k, y: y1 * k)); c.addLine(to: CGPoint(x: x2 * k, y: y2 * k)); c.strokePath()
                case .star, .heart, .poly: polygon(s)
                case .box(let x, let y, let w, let h, let r, _):
                    let rect = CGRect(x: x * k, y: y * k, width: w * k, height: h * k)
                    let rr = min(r * k, rect.width / 2, rect.height / 2)
                    c.addPath(UIBezierPath(roundedRect: rect, cornerRadius: rr).cgPath); c.fillPath()
                case .frame(let x, let y, let w, let h, let r, let lw, _):
                    let rect = CGRect(x: x * k, y: y * k, width: w * k, height: h * k)
                    let rr = min(r * k, rect.width / 2, rect.height / 2)
                    c.setLineWidth(lw * k)
                    c.addPath(UIBezierPath(roundedRect: rect, cornerRadius: rr).cgPath); c.strokePath()
                }
            }
        }
    }

    /// A PNG in the temporary folder to hand to the share sheet.
    static func exportFile(_ icon: CustomIcon) -> URL? {
        guard let data = render(icon).pngData() else { return nil }
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("AURA icon.png")
        return (try? data.write(to: url)) == nil ? nil : url
    }
}
