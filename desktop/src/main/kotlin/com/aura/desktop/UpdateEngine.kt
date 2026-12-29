package com.aura.desktop

import com.aura.core.DesktopOs
import com.aura.core.UpdateAsset
import com.aura.core.UpdateFeed
import com.aura.core.UpdateInfo
import com.aura.core.UpdateKey
import com.aura.core.UpdatePlanner
import com.aura.core.UpdateResult
import com.aura.core.UpdateVerify
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest

/** The network, behind a door, so the rules in [UpdateEngine] can be tested without one. */
interface UpdateNetwork {
    /**
     * Reads [url] into [out], never more than [maxBytes]. The first address must pass [firstOk] and every redirect [redirectOk].
     * Throws [UpdateNetworkException] for anything that is not a complete, allowed answer.
     */
    fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit = {})
}

class UpdateNetworkException(message: String, val status: Int = 0) : IOException(message)

/** The real thing: HTTPS through the JDK, one redirect hop at a time, each checked. */
class HttpsNetwork(private val userAgent: String) : UpdateNetwork {
    override fun fetch(url: String, maxBytes: Long, firstOk: (String) -> Boolean, redirectOk: (String) -> Boolean, out: OutputStream, progress: (Long) -> Unit) {
        if (!firstOk(url)) throw UpdateNetworkException("That address is not allowed.")
        var current = url
        val started = System.nanoTime()
        repeat(MAX_HOPS + 1) { hop ->
            val conn = URI(current).toURL().openConnection() as HttpURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", userAgent)
                val code = conn.responseCode
                if (code in REDIRECTS) {
                    if (hop == MAX_HOPS) throw UpdateNetworkException("Too many redirects.")
                    val next = conn.getHeaderField("Location")?.let { runCatching { URI(current).resolve(it).toString() }.getOrNull() }
                        ?: throw UpdateNetworkException("A redirect had no address.")
                    if (!redirectOk(next)) throw UpdateNetworkException("A redirect went to an address that is not allowed.")
                    current = next
                    return@repeat
                }
                if (code != 200) throw UpdateNetworkException("GitHub answered with code $code.", code)
                val length = conn.contentLengthLong
                if (length > maxBytes) throw UpdateNetworkException("The answer is larger than expected.")
                var total = 0L
                val buffer = ByteArray(64 * 1024)
                conn.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw UpdateNetworkException("The answer is larger than expected.")
                        if (System.nanoTime() - started > DEADLINE_NANOS) throw UpdateNetworkException("The download took too long.")
                        out.write(buffer, 0, n)
                        progress(total)
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
    }

    private companion object {
        const val MAX_HOPS = 5
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
        const val DEADLINE_NANOS = 45L * 60 * 1_000_000_000
    }
}

/** A stream that refuses to take more than [limit] bytes. */
class CappedOutput(private val inner: OutputStream, private val limit: Long) : OutputStream() {
    var written = 0L
        private set

    override fun write(b: Int) { count(1); inner.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) { count(len.toLong()); inner.write(b, off, len) }
    private fun count(n: Long) {
        written += n
        if (written > limit) throw UpdateNetworkException("The answer is larger than expected.")
    }
    override fun flush() = inner.flush()
    override fun close() = inner.close()
}

/** A verified installer waiting for the user's yes. [file] sits alone in a folder only this user can read. */
class Prepared(val info: UpdateInfo, val asset: UpdateAsset, val file: Path) {
    val folder: Path get() = file.parent
    fun discard() { runCatching { Files.deleteIfExists(file) }; runCatching { Files.deleteIfExists(folder) } }
}

/** Why an update was not prepared. The text is for the user. */
class UpdateRefused(message: String) : Exception(message)

fun interface CommandRunner {
    /** Starts the command and returns true if it started and finished successfully within a short time. */
    fun run(command: List<String>): Boolean
}

class SystemCommands : CommandRunner {
    override fun run(command: List<String>): Boolean = try {
        val p = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0
    } catch (e: IOException) {
        false
    }
}

/** Which systems may install. A path that has not been run on that system stays false. */
object UpdatePlatforms {
    /** macOS: compiled and unit tested with a fake runner; see docs/DESKTOP_UPDATE_REPORT.md for what was run for real. */
    const val MAC = true
    /** Windows and Linux: written, compiled, not run. Off until someone tries them on those systems. */
    const val WINDOWS = false
    const val LINUX = false

    fun enabled(os: DesktopOs?): Boolean = when (os) {
        DesktopOs.MAC -> MAC
        DesktopOs.WINDOWS -> WINDOWS
        DesktopOs.LINUX -> LINUX
        null -> false
    }

    /** The system's own installer, started on the file. Never AURA itself writing over AURA. */
    fun command(os: DesktopOs, file: Path): List<String> {
        val path = file.toAbsolutePath().toString()
        return when (os) {
            // Opens the disk image in Finder, or a .pkg in the system Installer. The user finishes it there.
            DesktopOs.MAC -> listOf("/usr/bin/open", path)
            // The standard installer service with its own progress window. AURA asks for no admin rights; Windows asks, if it needs them.
            DesktopOs.WINDOWS -> listOf("msiexec", "/i", path, "/passive", "/norestart")
            // The system's package installer opens the .deb.
            DesktopOs.LINUX -> listOf("xdg-open", path)
        }
    }
}

/**
 * Checks for a release, fetches and verifies an installer, and starts the system's installer. It never runs on its own: the caller
 * decides when, and nothing is started before the caller has the user's yes.
 */
class UpdateEngine(
    private val network: UpdateNetwork,
    private val currentVersion: String,
    private val os: DesktopOs?,
    private val publicKeyBase64: String = UpdateKey.PUBLIC_KEY_BASE64,
    private val commands: CommandRunner = SystemCommands(),
    private val tempParent: Path? = null,
    private val installEnabled: (DesktopOs?) -> Boolean = UpdatePlatforms::enabled,
) {
    /** Whether "Download and install" may be offered, and if not, why. */
    fun installGate(): String? = when {
        UpdateVerify.parsePublicKey(publicKeyBase64) == null -> "Install isn't available yet: no signing key is configured."
        os == null || !installEnabled(os) -> "Install isn't available on this system yet. Open the release page to get the installer."
        else -> null
    }

    /** One GET to the one address. No redirects are followed. */
    fun check(): UpdateResult = try {
        val buffer = ByteArrayOutputStream()
        network.fetch(
            UpdateFeed.ENDPOINT, UpdateFeed.MAX_BODY.toLong(), UpdateFeed::isEndpoint, { false },
            CappedOutput(buffer, UpdateFeed.MAX_BODY.toLong()),
        )
        UpdateFeed.parse(buffer.toString(Charsets.UTF_8), currentVersion, buffer.size())
    } catch (e: UpdateNetworkException) {
        when (e.status) {
            404 -> UpdateResult.NoRelease
            403, 429 -> UpdateResult.Failed("GitHub is limiting requests right now. Try again later.")
            else -> UpdateResult.Failed(e.message ?: "The check failed.")
        }
    } catch (e: IOException) {
        UpdateResult.Failed("Could not reach GitHub. Check the connection.")
    }

    /**
     * Downloads the installer and the signed checksum list, and verifies. Returns the file only if every check passed; on any failure
     * everything fetched is deleted and [UpdateRefused] says why.
     */
    fun prepare(info: UpdateInfo, progress: (done: Long, total: Long) -> Unit = { _, _ -> }): Prepared {
        installGate()?.let { throw UpdateRefused(it) }
        val (plan, why) = UpdatePlanner.plan(os!!, info.assets)
        if (plan == null) throw UpdateRefused(why)
        // Every address was checked when the release was read; checked again here because this is where it matters.
        for (a in listOf(plan.installer, plan.sums, plan.signature)) {
            if (!UpdateFeed.isAssetUrl(a.url)) throw UpdateRefused("A file address was not a GitHub release address.")
        }
        val sums = small(plan.sums)
        val signature = small(plan.signature)
        val folder = privateFolder()
        val file = folder.resolve(plan.installer.name)
        val prepared = Prepared(info, plan.installer, file)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            createPrivateFile(file)
            val capped = CappedOutput(Files.newOutputStream(file), plan.installer.size)
            capped.use { out ->
                network.fetch(
                    plan.installer.url, plan.installer.size, UpdateFeed::isAssetUrl, UpdateFeed::isAssetRedirect,
                    object : OutputStream() {
                        override fun write(b: Int) { digest.update(b.toByte()); out.write(b) }
                        override fun write(b: ByteArray, off: Int, len: Int) { digest.update(b, off, len); out.write(b, off, len) }
                    },
                    { done -> progress(done, plan.installer.size) },
                )
            }
            // The size in the release says how big it is. A file that stops short is not the file.
            if (Files.size(file) != plan.installer.size) throw UpdateRefused("The download was not the size the release says.")
            val verdict = UpdateVerify.verify(publicKeyBase64, sums, signature, plan.installer.name, UpdateVerify.hex(digest.digest()))
            if (verdict is UpdateVerify.Verdict.Failed) throw UpdateRefused(verdict.reason)
            return prepared
        } catch (e: UpdateRefused) {
            prepared.discard()
            throw e
        } catch (e: IOException) {
            prepared.discard()
            throw UpdateRefused(if (e is UpdateNetworkException) e.message ?: "The download failed." else "The download failed.")
        }
    }

    private fun small(asset: UpdateAsset): ByteArray {
        val buffer = ByteArrayOutputStream()
        try {
            network.fetch(asset.url, asset.size, UpdateFeed::isAssetUrl, UpdateFeed::isAssetRedirect, CappedOutput(buffer, asset.size))
        } catch (e: IOException) {
            throw UpdateRefused("Could not fetch ${asset.name}.")
        }
        return buffer.toByteArray()
    }

    /** Starts the system's installer on a prepared file. Call only after the user said yes. True when it started. */
    fun install(prepared: Prepared): Boolean {
        installGate()?.let { return false }
        return commands.run(UpdatePlatforms.command(os!!, prepared.file))
    }

    private val posix = java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")

    private fun privateFolder(): Path {
        val perms = if (posix) PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")) else null
        return when {
            tempParent != null && perms != null -> Files.createTempDirectory(tempParent, "aura-update-", perms)
            tempParent != null -> Files.createTempDirectory(tempParent, "aura-update-")
            perms != null -> Files.createTempDirectory("aura-update-", perms)
            else -> Files.createTempDirectory("aura-update-")
        }
    }

    /** Not executable: owner read and write only, where the system has permissions. */
    private fun createPrivateFile(file: Path) {
        val perms = if (posix) PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")) else null
        if (perms != null) Files.createFile(file, perms) else Files.createFile(file)
    }
}
