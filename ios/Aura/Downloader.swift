import AuraCore
import Foundation

/// Streams a file into `part`, continuing where an earlier attempt stopped.
final class Downloader: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private let part: URL
    private let expected: Int64
    private let progress: @Sendable (Double) -> Void
    private var handle: FileHandle?
    private var received: Int64 = 0
    private var reported = -1
    private var failure: Error?
    private var done: CheckedContinuation<Void, Error>?

    private init(part: URL, expected: Int64, progress: @escaping @Sendable (Double) -> Void) {
        self.part = part; self.expected = expected; self.progress = progress
    }

    static func fetch(_ url: URL, to part: URL, expected: Int64, progress: @escaping @Sendable (Double) -> Void) async throws {
        var offset = ModelStore.size(part) ?? 0
        if offset == expected { return }
        if offset > expected {
            try FileManager.default.removeItem(at: part)
            offset = 0
        }
        var request = URLRequest(url: url)
        if offset > 0 { request.setValue("bytes=\(offset)-", forHTTPHeaderField: "Range") }
        let downloader = Downloader(part: part, expected: expected, progress: progress)
        downloader.received = offset
        let session = URLSession(configuration: .ephemeral, delegate: downloader, delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }
        let task = session.dataTask(with: request)
        try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { continuation in
                downloader.done = continuation
                task.resume()
            }
        } onCancel: {
            task.cancel()
        }
    }

    func urlSession(
        _ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        do {
            guard code == 200 || code == 206 else {
                if code == 416 { try? FileManager.default.removeItem(at: part) }
                throw ModelError("Download failed: HTTP \(code). Retry later.")
            }
            // 200 to a Range request means the server ignored it: start over.
            if code == 200 || !FileManager.default.fileExists(atPath: part.path) {
                received = 0
                FileManager.default.createFile(atPath: part.path, contents: nil)
            }
            handle = try FileHandle(forWritingTo: part)
            try handle?.seekToEnd()
            completionHandler(.allow)
        } catch {
            failure = error
            completionHandler(.cancel)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        do {
            try handle?.write(contentsOf: data)
        } catch {
            failure = ModelError("Could not save the file. Check free storage.")
            dataTask.cancel()
            return
        }
        received += Int64(data.count)
        let percent = Int(received * 100 / max(expected, 1))
        if percent > reported {
            reported = percent
            progress(Double(received) / Double(expected))
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        try? handle?.close()
        if let error = failure ?? error { done?.resume(throwing: error) } else { done?.resume() }
        done = nil
    }
}
