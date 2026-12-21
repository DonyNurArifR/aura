import Foundation

/// Model files the user brought themselves. Only their format header is checked.
public struct ImportedModels: Sendable {
    private static let folder = "imported"
    private static let suffix = ".litertlm"
    private static let magic = Data("LITERTLM".utf8)

    private let directory: URL

    public init(modelsDirectory: URL) { directory = modelsDirectory.appendingPathComponent(Self.folder) }

    public func entries() -> [ModelEntry] {
        let names = (try? FileManager.default.contentsOfDirectory(atPath: directory.path)) ?? []
        return names.filter { $0.hasSuffix(Self.suffix) }.sorted().map(entry)
    }

    /// Copies `source` in under a safe name.
    public func add(_ source: URL) throws -> ModelEntry {
        let fileName = source.lastPathComponent
        guard fileName.lowercased().hasSuffix(Self.suffix) else { throw ModelError("Only \(Self.suffix) model files work.") }
        let allowed = Set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789._ -")
        let name = String(String(fileName.dropLast(Self.suffix.count)).map { allowed.contains($0) ? $0 : "_" }.prefix(80))
            .trimmingCharacters(in: CharacterSet(charactersIn: " ."))
        guard !name.isEmpty else { throw ModelError("The file has no usable name.") }

        let handle = try FileHandle(forReadingFrom: source)
        let head = try handle.read(upToCount: Self.magic.count)
        try handle.close()
        guard head == Self.magic else { throw ModelError("This is not a LiteRT-LM model file.") }

        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let target = directory.appendingPathComponent(name + Self.suffix)
        guard !FileManager.default.fileExists(atPath: target.path) else {
            throw ModelError("A model called \(name) is already imported.")
        }
        let part = directory.appendingPathComponent(name + ".part")
        try? FileManager.default.removeItem(at: part)
        defer { try? FileManager.default.removeItem(at: part) }
        try FileManager.default.copyItem(at: source, to: part)
        try FileManager.default.moveItem(at: part, to: target)
        return entry(name + Self.suffix)
    }

    /// Removes copies that were interrupted.
    public func clearPartial() {
        for name in (try? FileManager.default.contentsOfDirectory(atPath: directory.path)) ?? [] where name.hasSuffix(".part") {
            try? FileManager.default.removeItem(at: directory.appendingPathComponent(name))
        }
    }

    private func entry(_ fileName: String) -> ModelEntry {
        let name = String(fileName.dropLast(Self.suffix.count))
        let size = ModelStore.size(directory.appendingPathComponent(fileName)) ?? 0
        return ModelEntry(
            id: "import:" + name, name: name, family: "Imported", repo: "", commit: "",
            file: Self.folder + "/" + fileName, size: size, sha256: "", ramGB: 0,
            license: "licence unknown", note: "Imported by you. Not tested or verified."
        )
    }
}
