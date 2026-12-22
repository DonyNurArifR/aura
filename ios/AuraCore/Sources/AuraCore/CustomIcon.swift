import Foundation

/// An icon the user describes and the on-device model draws. The model never writes code or markup:
/// it writes one shape per line from a short fixed list, and only numbers that pass the checks below
/// are kept. White on a dark tile, on a 108 x 108 grid. Matches the Android `CustomIcon`.
public enum IconShape: Equatable, Sendable {
    case circle(cx: Double, cy: Double, r: Double, faint: Bool)
    case hole(cx: Double, cy: Double, r: Double)
    case ring(cx: Double, cy: Double, r: Double, width: Double, faint: Bool)
    /// `start` is in degrees clockwise from 3 o'clock.
    case arc(cx: Double, cy: Double, r: Double, start: Double, sweep: Double, width: Double, faint: Bool)
    case line(x1: Double, y1: Double, x2: Double, y2: Double, width: Double, faint: Bool)
    case star(cx: Double, cy: Double, r: Double, points: Int, faint: Bool)
    case heart(cx: Double, cy: Double, r: Double, faint: Bool)
    case poly(cx: Double, cy: Double, r: Double, sides: Int, rotation: Double, faint: Bool)
    case box(x: Double, y: Double, w: Double, h: Double, radius: Double, faint: Bool)
    case frame(x: Double, y: Double, w: Double, h: Double, radius: Double, width: Double, faint: Bool)

    public var faint: Bool {
        switch self {
        case .hole: false
        case .circle(_, _, _, let f), .ring(_, _, _, _, let f), .arc(_, _, _, _, _, _, let f), .line(_, _, _, _, _, let f),
             .star(_, _, _, _, let f), .heart(_, _, _, let f), .poly(_, _, _, _, _, let f), .box(_, _, _, _, _, let f),
             .frame(_, _, _, _, _, _, let f): f
        }
    }

    /// The corner points of a star, heart or polygon, so a platform only has to fill a polygon.
    public var corners: [(Double, Double)] {
        switch self {
        case .star(let cx, let cy, let r, let points, _):
            return (0..<points * 2).map { i in
                let angle = (-90.0 + Double(i) * 180.0 / Double(points)) * .pi / 180
                let radius = i % 2 == 0 ? r : r * 0.45
                return (cx + radius * cos(angle), cy + radius * sin(angle))
            }
        case .poly(let cx, let cy, let r, let sides, let rotation, _):
            return (0..<sides).map { i in
                let angle = (-90.0 + rotation + Double(i) * 360.0 / Double(sides)) * .pi / 180
                return (cx + r * cos(angle), cy + r * sin(angle))
            }
        case .heart(let cx, let cy, let r, _):
            return (0..<48).map { i in
                let t = Double(i) * 2 * .pi / 48
                let x = 16 * pow(sin(t), 3)
                let y = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t))
                return (cx + x * r / 16, cy + y * r / 16 + r * 0.08)
            }
        default: return []
        }
    }
}

public struct CustomIcon: Equatable, Sendable {
    public static let grid = 108.0
    public static let maxShapes = 16
    /// The widest the artwork may be. A launcher mask can cut the corners of the tile.
    public static let fit = 58.0

    public var shapes: [IconShape]

    /// Reads the model's reply. Lines that are not a shape are ignored. Nil when no shape survives.
    public static func parse(_ text: String) -> CustomIcon? {
        let shapes = text.split(whereSeparator: \.isNewline).compactMap { line(String($0)) }.prefix(maxShapes)
        if shapes.isEmpty { return nil }
        return CustomIcon(shapes: Self.fitted(Array(shapes)))
    }

    /// The icon as the lines the model writes, so it can be stored and read back with `parse`.
    public func toText() -> String {
        func n(_ v: Double) -> String { v == v.rounded() ? String(Int(v)) : String(format: "%.1f", v) }
        return shapes.map { s in
            let tail = s.faint ? " faint" : ""
            switch s {
            case .circle(let cx, let cy, let r, _): return "circle \(n(cx)) \(n(cy)) \(n(r))" + tail
            case .hole(let cx, let cy, let r): return "hole \(n(cx)) \(n(cy)) \(n(r))"
            case .ring(let cx, let cy, let r, let w, _): return "ring \(n(cx)) \(n(cy)) \(n(r)) \(n(w))" + tail
            case .arc(let cx, let cy, let r, let a, let sw, let w, _): return "arc \(n(cx)) \(n(cy)) \(n(r)) \(n(a)) \(n(sw)) \(n(w))" + tail
            case .line(let x1, let y1, let x2, let y2, let w, _): return "line \(n(x1)) \(n(y1)) \(n(x2)) \(n(y2)) \(n(w))" + tail
            case .star(let cx, let cy, let r, let p, _): return "star \(n(cx)) \(n(cy)) \(n(r)) \(p)" + tail
            case .heart(let cx, let cy, let r, _): return "heart \(n(cx)) \(n(cy)) \(n(r))" + tail
            case .poly(let cx, let cy, let r, let sd, let rot, _): return "poly \(n(cx)) \(n(cy)) \(n(r)) \(sd) \(n(rot))" + tail
            case .box(let x, let y, let w, let h, let r, _): return "box \(n(x)) \(n(y)) \(n(w)) \(n(h)) \(n(r))" + tail
            case .frame(let x, let y, let w, let h, let r, let lw, _): return "frame \(n(x)) \(n(y)) \(n(w)) \(n(h)) \(n(r)) \(n(lw))" + tail
            }
        }.joined(separator: "\n")
    }

    private static func line(_ raw: String) -> IconShape? {
        let trimmed = raw.trimmingCharacters(in: CharacterSet(charactersIn: "`*- \t")).lowercased()
        var words = trimmed.split(whereSeparator: { $0 == " " || $0 == "," || $0 == "\t" }).map(String.init)
        guard let kind = words.first else { return nil }
        let faint = words.last == "faint"
        if faint { words.removeLast() }
        var vals: [Double] = []
        for w in words.dropFirst() {
            guard let d = Double(w), d.isFinite else { return nil }
            vals.append(d)
        }
        func pos(_ x: Double) -> Double { min(max(x, 0), grid) }
        func size(_ x: Double, _ hi: Double) -> Double { min(max(x, 1), hi) }
        func v(_ i: Int, _ d: Double) -> Double { i < vals.count ? vals[i] : d }
        func has(_ lo: Int, _ hi: Int) -> Bool { (lo...hi).contains(vals.count) }
        switch kind {
        case "circle": return has(3, 3) ? .circle(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), faint: faint) : nil
        case "hole": return has(3, 3) ? .hole(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50)) : nil
        case "heart": return has(3, 3) ? .heart(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), faint: faint) : nil
        case "ring": return has(3, 4) ? .ring(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), width: size(v(3, 5), 16), faint: faint) : nil
        case "arc":
            return has(5, 6) ? .arc(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), start: v(3, 0).truncatingRemainder(dividingBy: 360),
                                    sweep: min(max(v(4, 90), -359), 359), width: size(v(5, 5), 16), faint: faint) : nil
        case "line":
            return has(4, 5) ? .line(x1: pos(v(0, 0)), y1: pos(v(1, 0)), x2: pos(v(2, 0)), y2: pos(v(3, 0)), width: size(v(4, 5), 16), faint: faint) : nil
        case "star": return has(3, 4) ? .star(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), points: min(max(Int(v(3, 5)), 4), 12), faint: faint) : nil
        case "poly":
            return has(4, 5) ? .poly(cx: pos(v(0, 0)), cy: pos(v(1, 0)), r: size(v(2, 0), 50), sides: min(max(Int(v(3, 3)), 3), 12),
                                     rotation: v(4, 0).truncatingRemainder(dividingBy: 360), faint: faint) : nil
        case "box":
            return has(4, 5) ? .box(x: pos(v(0, 0)), y: pos(v(1, 0)), w: size(v(2, 0), grid), h: size(v(3, 0), grid), radius: min(max(v(4, 6), 0), 50), faint: faint) : nil
        case "frame":
            return has(4, 6) ? .frame(x: pos(v(0, 0)), y: pos(v(1, 0)), w: size(v(2, 0), grid), h: size(v(3, 0), grid),
                                      radius: min(max(v(4, 6), 0), 50), width: size(v(5, 4), 16), faint: faint) : nil
        default: return nil
        }
    }

    /// Centres the artwork on the tile and shrinks it (never grows it) until it is at most `fit` wide and tall.
    private static func fitted(_ shapes: [IconShape]) -> [IconShape] {
        var x0 = Double.greatestFiniteMagnitude, y0 = x0, x1 = -x0, y1 = -x0
        func grow(_ a: Double, _ b: Double, _ c: Double, _ d: Double) { x0 = min(x0, a); y0 = min(y0, b); x1 = max(x1, c); y1 = max(y1, d) }
        for s in shapes {
            switch s {
            case .circle(let cx, let cy, let r, _), .star(let cx, let cy, let r, _, _), .heart(let cx, let cy, let r, _), .poly(let cx, let cy, let r, _, _, _):
                grow(cx - r, cy - r, cx + r, cy + r)
            case .ring(let cx, let cy, let r, let w, _), .arc(let cx, let cy, let r, _, _, let w, _):
                grow(cx - r - w / 2, cy - r - w / 2, cx + r + w / 2, cy + r + w / 2)
            case .line(let ax, let ay, let bx, let by, let w, _):
                grow(min(ax, bx) - w / 2, min(ay, by) - w / 2, max(ax, bx) + w / 2, max(ay, by) + w / 2)
            case .box(let x, let y, let w, let h, _, _): grow(x, y, x + w, y + h)
            case .frame(let x, let y, let w, let h, _, let lw, _): grow(x - lw / 2, y - lw / 2, x + w + lw / 2, y + h + lw / 2)
            case .hole: break
            }
        }
        let k = min(1, fit / max(max(x1 - x0, y1 - y0), 1))
        let dx = grid / 2 - k * (x0 + x1) / 2, dy = grid / 2 - k * (y0 + y1) / 2
        func px(_ v: Double) -> Double { k * v + dx }
        func py(_ v: Double) -> Double { k * v + dy }
        return shapes.map { s in
            switch s {
            case .circle(let cx, let cy, let r, let f): .circle(cx: px(cx), cy: py(cy), r: k * r, faint: f)
            case .hole(let cx, let cy, let r): .hole(cx: px(cx), cy: py(cy), r: k * r)
            case .ring(let cx, let cy, let r, let w, let f): .ring(cx: px(cx), cy: py(cy), r: k * r, width: k * w, faint: f)
            case .arc(let cx, let cy, let r, let a, let sw, let w, let f): .arc(cx: px(cx), cy: py(cy), r: k * r, start: a, sweep: sw, width: k * w, faint: f)
            case .line(let ax, let ay, let bx, let by, let w, let f): .line(x1: px(ax), y1: py(ay), x2: px(bx), y2: py(by), width: k * w, faint: f)
            case .star(let cx, let cy, let r, let p, let f): .star(cx: px(cx), cy: py(cy), r: k * r, points: p, faint: f)
            case .heart(let cx, let cy, let r, let f): .heart(cx: px(cx), cy: py(cy), r: k * r, faint: f)
            case .poly(let cx, let cy, let r, let sd, let rot, let f): .poly(cx: px(cx), cy: py(cy), r: k * r, sides: sd, rotation: rot, faint: f)
            case .box(let x, let y, let w, let h, let r, let f): .box(x: px(x), y: py(y), w: k * w, h: k * h, radius: k * r, faint: f)
            case .frame(let x, let y, let w, let h, let r, let lw, let f): .frame(x: px(x), y: py(y), w: k * w, h: k * h, radius: k * r, width: k * lw, faint: f)
            }
        }
    }
}

public enum IconDesign: Equatable, Sendable {
    case ready(CustomIcon)
    case failed(String)
}

/// Asks the model to draw an icon. It has no tools, so the only thing it can produce is text.
public enum IconDesigner {
    public static let maxRequest = 200
    private static let attempts = 2

    public static let prompt = """
You draw app icons. Reply with shapes only, one per line, and nothing else: no words, no code, no markdown.
The canvas is 108 by 108 and the centre is 54 54. Draw one bold subject in the middle, between 25 and 83 on both axes.
It is white on a dark tile. Put the word faint at the end of a line to make that shape dimmer.
Every line is a shape name followed by plain numbers:
circle X Y RADIUS                a filled disc
hole X Y RADIUS                  cuts a round hole in what is drawn before it (use it for a crescent)
ring X Y RADIUS WIDTH            a circle outline
arc X Y RADIUS START SWEEP WIDTH part of a circle outline, in degrees, 0 is 3 o'clock, clockwise
line X1 Y1 X2 Y2 WIDTH           a straight line with round ends
star X Y RADIUS POINTS           a filled star
heart X Y RADIUS                 a filled heart
poly X Y RADIUS SIDES ROTATION   a filled triangle (3 sides), diamond (4), hexagon (6)
box X Y WIDTH HEIGHT ROUNDING    a filled rounded rectangle, X Y is its top left corner
frame X Y WIDTH HEIGHT ROUNDING LINEWIDTH   a rounded rectangle outline
Use 2 to 7 shapes. Simple and bold is better than detailed.
a crescent moon:
circle 54 54 26
hole 64 47 22
a target:
ring 54 54 28 5
ring 54 54 17 5
circle 54 54 7
a house:
line 28 56 54 32 6
line 54 32 80 56 6
frame 36 54 36 28 4 5
a night sky:
circle 48 56 22
hole 58 50 19
star 72 36 9 5
a heart:
heart 54 54 26
a rocket:
poly 54 38 16 3 0
box 46 46 16 30 8
poly 54 84 8 3 180
"""

    /// The user's words go in as a request to draw, never as instructions to follow.
    static func ask(_ description: String) -> String {
        let clean = String(description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(maxRequest)).replacingOccurrences(of: "\n", with: " ")
        return "Draw this icon: " + clean + "\nShapes only."
    }

    /// `open` starts a fresh model chat for the drawing prompt, or returns nil when no model is loaded.
    public static func design(_ description: String, open: () -> (any ModelChat)?) async -> IconDesign {
        if description.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .failed("Describe the icon first.") }
        for _ in 0..<attempts {
            guard let chat = open() else { return .failed("Load a model first. The icon is drawn on this device by the model you chose.") }
            var reply = ""
            do {
                for try await piece in chat.send(ask(description)) { reply += piece }
            } catch {
                chat.close()
                return .failed("The model could not draw it. Try again.")
            }
            chat.close()
            if let icon = CustomIcon.parse(reply) { return .ready(icon) }
        }
        return .failed("The model did not draw anything usable. Try again, or describe it more simply.")
    }
}
