import CryptoKit
import Foundation

public enum InstallState: Equatable, Sendable {
    case notInstalled
    case downloading(Double)
    case verifying
    case installed
    case failed(String)
}

public struct ModelError: LocalizedError, Equatable {
    public let message: String
    public init(_ message: String) { self.message = message }
    public var errorDescription: String? { message }
}

/// Model files in `directory`. A download goes to `<file>.part` and is renamed only after
/// its length and SHA-256 match.
public struct ModelStore: Sendable {
    public let directory: URL

    public init(directory: URL) { self.directory = directory }

    public func url(_ entry: ModelEntry) -> URL { directory.appendingPathComponent(entry.file) }
    public func partURL(_ entry: ModelEntry) -> URL { directory.appendingPathComponent(entry.file + ".part") }

    private func markerURL(_ entry: ModelEntry) -> URL { directory.appendingPathComponent(entry.file + ".ok") }

    /// "length modification-time" of the file, to tell a file that was verified from one that was changed since.
    private func stamp(_ file: URL) -> String? {
        guard let attributes = try? FileManager.default.attributesOfItem(atPath: file.path),
              let size = (attributes[.size] as? NSNumber)?.int64Value,
              let modified = attributes[.modificationDate] as? Date else { return nil }
        return "\(size) \(Int64(modified.timeIntervalSince1970 * 1000))"
    }

    /// Before a model is loaded: true when the file is the verified one. A marker written at install makes this cheap;
    /// without a matching marker the whole file is hashed, and a file that does not match is deleted. A model the user
    /// imported has no known hash and is not checked. This reads gigabytes the first time, so call it off the main thread.
    public func check(_ entry: ModelEntry) -> Bool {
        guard isInstalled(entry) else { return false }
        if entry.sha256.isEmpty { return true }
        let file = url(entry)
        let current = stamp(file)
        if let current, let saved = try? String(contentsOf: markerURL(entry), encoding: .utf8), saved == current { return true }
        try? FileManager.default.removeItem(at: markerURL(entry))
        guard (try? Self.sha256(file)) == entry.sha256 else {
            try? FileManager.default.removeItem(at: file)
            return false
        }
        if let current { try? current.write(to: markerURL(entry), atomically: true, encoding: .utf8) }
        return true
    }

    public func isInstalled(_ entry: ModelEntry) -> Bool { Self.size(url(entry)) == entry.size }

    public func remove(_ entry: ModelEntry) {
        try? FileManager.default.removeItem(at: url(entry))
        try? FileManager.default.removeItem(at: partURL(entry))
        try? FileManager.default.removeItem(at: markerURL(entry))
    }

    /// Checks a finished `.part` file and moves it into place. A wrong file is deleted.
    public func finish(_ entry: ModelEntry) throws {
        let part = partURL(entry)
        let length = Self.size(part) ?? 0
        if length < entry.size { throw ModelError("Download incomplete. Retry to resume.") }
        if length > entry.size || (try? Self.sha256(part)) != entry.sha256 {
            try? FileManager.default.removeItem(at: part)
            throw ModelError("Checksum mismatch. The file was discarded. Retry.")
        }
        try? FileManager.default.removeItem(at: url(entry))
        try FileManager.default.moveItem(at: part, to: url(entry))
        if let current = stamp(url(entry)) { try? current.write(to: markerURL(entry), atomically: true, encoding: .utf8) }
    }

    public static func size(_ url: URL) -> Int64? {
        (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?.int64Value
    }

    static func sha256(_ url: URL) throws -> String {
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        var hash = SHA256()
        while true {
            try Task.checkCancellation()
            // Each chunk is released before the next is read; model files are gigabytes.
            let more = try autoreleasepool { () -> Bool in
                guard let chunk = try handle.read(upToCount: 1 << 20), !chunk.isEmpty else { return false }
                hash.update(data: chunk)
                return true
            }
            if !more { break }
        }
        return hash.finalize().map { String(format: "%02x", $0) }.joined()
    }
}
