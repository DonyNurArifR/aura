package com.aura.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * Stores model files in [dir]. Downloads go to `<fileName>.part` and are renamed only after
 * the length and SHA-256 match the [ModelArtifact]. Pure JDK; no platform code.
 */
class ModelStore(private val dir: File) {

    fun file(a: ModelArtifact): File = File(dir, a.fileName)

    private fun partFile(a: ModelArtifact): File = File(dir, a.fileName + ".part")

    /** Written after the SHA-256 matched: the file's length and modification time at that moment. */
    private fun markerFile(a: ModelArtifact): File = File(dir, a.fileName + ".ok")

    private fun stamp(f: File) = "${f.length()} ${f.lastModified()}"

    fun isInstalled(a: ModelArtifact): Boolean = file(a).let { it.isFile && it.length() == a.sizeBytes }

    /** Cold flow. Cancelling the collector stops the download and keeps the `.part` file for resume. */
    fun install(a: ModelArtifact): Flow<InstallState> = flow {
        if (isInstalled(a)) {
            emit(InstallState.Installed)
            return@flow
        }
        val reason = try {
            dir.mkdirs()
            download(a, partFile(a), this)
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.io.IOException) {
            "Network error. Check your connection and retry."
        } catch (e: Exception) {
            "Download failed. Retry to resume."
        }
        emit(if (reason == null) InstallState.Installed else InstallState.Failed(reason))
    }.flowOn(Dispatchers.IO)

    fun remove(a: ModelArtifact) {
        file(a).delete()
        partFile(a).delete()
        markerFile(a).delete()
    }

    /**
     * Whether the installed file is still the file that was verified. [isInstalled] only compares the size, so a file that was
     * corrupted or swapped for one of the same length would pass it. Call this before loading a model into the engine.
     * A file whose length and modification time still match the marker written at install time is trusted without reading it
     * again; any other file (changed, or installed by an older version) is hashed in full, and one that does not match is
     * deleted so it cannot be loaded and the model shows as not installed.
     */
    suspend fun check(a: ModelArtifact): Boolean = withContext(Dispatchers.IO) {
        val f = file(a)
        if (!isInstalled(a)) return@withContext false
        val marker = markerFile(a)
        if (marker.isFile && marker.readText().trim() == stamp(f)) return@withContext true
        marker.delete()
        if (!sha256Of(f).equals(a.sha256, ignoreCase = true)) {
            f.delete()
            return@withContext false
        }
        marker.writeText(stamp(f))
        true
    }

    private suspend fun sha256Of(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(f.inputStream(), digest).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                if (input.read(buf) < 0) break
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Returns null on success (file is installed), or a short user-readable failure reason. */
    private suspend fun download(a: ModelArtifact, part: File, collector: FlowCollector<InstallState>): String? {
        var offset = if (part.isFile) part.length() else 0L
        if (offset > a.sizeBytes) {
            part.delete()
            offset = 0L
        }
        if (offset < a.sizeBytes) {
            val remaining = a.sizeBytes - offset
            if (dir.usableSpace < remaining) {
                return "Not enough free space: ${remaining shr 20} MB needed."
            }
            val received = fetch(a, part, offset, collector)
            if (received != null) return received
        }
        return verify(a, part, collector)
    }

    /** Streams the remaining bytes into [part]. Returns null when the file is complete, else a failure reason. */
    private suspend fun fetch(
        a: ModelArtifact,
        part: File,
        offset: Long,
        collector: FlowCollector<InstallState>,
    ): String? {
        val conn = URL(a.url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
            val code = conn.responseCode
            when {
                code == 416 -> {
                    part.delete()
                    return "Server rejected the resume request. Retry to start again."
                }
                code == 206 || code == 200 -> Unit
                else -> return "Download failed: HTTP $code. Retry later."
            }
            // 200 to a Range request means the server ignored it: start over.
            val append = code == 206 && offset > 0
            var received = if (append) offset else 0L
            val total = a.sizeBytes
            var lastPercent = -1
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        received += n
                        // A server that keeps sending past the promised size must not fill the disk.
                        if (received > total) break
                        val percent = (received * 100 / total).toInt()
                        if (percent > lastPercent) {
                            lastPercent = percent
                            collector.emit(InstallState.Downloading(received.toFloat() / total))
                        }
                    }
                }
            }
            return when {
                part.length() == a.sizeBytes -> null
                part.length() > a.sizeBytes -> {
                    part.delete()
                    "Downloaded file is larger than expected. Retry to start again."
                }
                else -> "Download incomplete. Retry to resume."
            }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun verify(a: ModelArtifact, part: File, collector: FlowCollector<InstallState>): String? {
        if (!part.isFile) return "Download missing. Retry."
        collector.emit(InstallState.Verifying)
        val actual = sha256Of(part)
        if (!actual.equals(a.sha256, ignoreCase = true)) {
            part.delete()
            return "Checksum mismatch. The file was discarded. Retry."
        }
        markerFile(a).delete()
        Files.move(part.toPath(), file(a).toPath(), StandardCopyOption.REPLACE_EXISTING)
        markerFile(a).writeText(stamp(file(a)))
        return null
    }
}
