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

    public func isInstalled(_ entry: ModelEntry) -> Bool { Self.size(url(entry)) == entry.size }

    public func remove(_ entry: ModelEntry) {
        try? FileManager.default.removeItem(at: url(entry))
        try? FileManager.default.removeItem(at: partURL(entry))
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
