package com.aura.core

import java.net.URI

/**
 * The rules for the desktop update check, with no network and no screen. The desktop app fetches the bytes; everything that decides
 * what to believe about them is here, so it can be tested without a network.
 *
 * What the check trusts: one answer from api.github.com that is under [UpdateFeed.MAX_BODY], whose release is a published, final
 * release with a version for a tag. What it never does with the answer: render it as markup, follow a link in it, or run anything
 * it names. The release notes are text for the user to read.
 */

/** A version such as 2.1.1. A tag may start with "v". A pre-release suffix (2.1.1-rc1) parses, but [preRelease] says so. */
data class Version(val major: Int, val minor: Int, val patch: Int, val preRelease: Boolean = false) : Comparable<Version> {
    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let { c ->
            // 2.1.1-rc1 comes before 2.1.1.
            if (c != 0) c else (if (preRelease) 0 else 1).compareTo(if (other.preRelease) 0 else 1)
        }

    override fun toString() = "$major.$minor.$patch" + if (preRelease) "-pre" else ""

    companion object {
        private val SHAPE = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})(-[0-9A-Za-z.-]{1,40})?(\+[0-9A-Za-z.-]{1,40})?""")

        /** The version in a tag or version string, or null when it is not a semantic version. */
        fun parse(text: String): Version? {
            val m = SHAPE.matchEntire(text.trim()) ?: return null
            val (a, b, c) = m.destructured
            return Version(a.toInt(), b.toInt(), c.toInt(), preRelease = m.groupValues[4].isNotEmpty())
        }
    }
}

/** One file attached to a release. [url] has been checked: https, on github.com. */
data class UpdateAsset(val name: String, val url: String, val size: Long)

/** A published release that is newer than the running app. */
data class UpdateInfo(
    val version: Version,
    val tag: String,
    /** The release page, https on github.com, for the user to open in a browser. */
    val pageUrl: String,
    /** Plain text, control characters removed, shortened. Never markup. */
    val notes: String,
    val assets: List<UpdateAsset>,
)

sealed interface UpdateResult {
    data class UpToDate(val current: Version) : UpdateResult
    data class Available(val info: UpdateInfo) : UpdateResult

    /** GitHub has no published final release for this repository. */
    data object NoRelease : UpdateResult
    data class Failed(val reason: String) : UpdateResult
}

object UpdateFeed {
    const val REPO = "DonyNurArifR/aura"
    const val ENDPOINT = "https://api.github.com/repos/$REPO/releases/latest"
    const val API_HOST = "api.github.com"

    /** A release answer is a few KB. Anything near this size is not one. */
    const val MAX_BODY = 256 * 1024
    const val MAX_NOTES = 2_000

    /** The only User-Agent sent: GitHub requires one. It carries the version and nothing about the user. */
    fun userAgent(version: String) = "AURA-Desktop/$version"

    /** True for the one address the check may ask. */
    fun isEndpoint(url: String): Boolean = url == ENDPOINT

    /**
     * Reads the answer. [body] is the response text, [bodyBytes] its size in bytes (so a caller that already read a capped stream can
     * say what it saw), [current] the running version.
     */
    fun parse(body: String, current: String, bodyBytes: Int = body.toByteArray().size): UpdateResult {
        val now = Version.parse(current) ?: return UpdateResult.Failed("This app's version ($current) is not a version number.")
        if (bodyBytes > MAX_BODY) return UpdateResult.Failed("The answer was too large to trust.")
        val json = try {
            MiniJson.parse(body)
        } catch (e: IllegalArgumentException) {
            return UpdateResult.Failed("The answer was not readable.")
        }
        val release = json as? Map<*, *> ?: return UpdateResult.Failed("The answer was not what a release looks like.")
        // GitHub answers an unknown repository, or one with no release, with a message and no tag.
        val tag = release["tag_name"] as? String ?: return UpdateResult.NoRelease
        if (release["draft"] == true || release["prerelease"] == true) return UpdateResult.NoRelease
        val version = Version.parse(tag) ?: return UpdateResult.Failed("The release tag \"${plainText(tag, 40)}\" is not a version number.")
        if (version.preRelease) return UpdateResult.NoRelease
        if (version <= now) return UpdateResult.UpToDate(now)
        val page = release["html_url"] as? String
        if (page == null || !isReleasePage(page)) return UpdateResult.Failed("The release page address was not a GitHub address.")
        val assets = (release["assets"] as? List<*>).orEmpty().mapNotNull { asset(it) }
        return UpdateResult.Available(
            UpdateInfo(version, tag, page, plainText(release["body"] as? String ?: "", MAX_NOTES), assets),
        )
    }

    private fun asset(value: Any?): UpdateAsset? {
        val a = value as? Map<*, *> ?: return null
        val name = a["name"] as? String ?: return null
        val url = a["browser_download_url"] as? String ?: return null
        val size = (a["size"] as? Double)?.takeIf { it >= 0 && it == Math.floor(it) && it < Long.MAX_VALUE }?.toLong() ?: return null
        // A file name is a name: no folders, no hidden or odd characters.
        if (!SAFE_NAME.matches(name) || !isAssetUrl(url)) return null
        return UpdateAsset(name, url, size)
    }

    private val SAFE_NAME = Regex("""[A-Za-z0-9][A-Za-z0-9._+-]{0,100}""")

    /** https, on github.com, with no user name, password or port. */
    private fun githubUri(url: String): URI? {
        if (url.length > 2_000 || url.any { it.isISOControl() || it.isWhitespace() }) return null
        val uri = try { URI(url) } catch (e: Exception) { return null }
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return null
        return uri
    }

    fun isReleasePage(url: String): Boolean {
        val uri = githubUri(url) ?: return false
        return uri.host == "github.com" && uri.path.startsWith("/$REPO/releases")
    }

    /** A release file starts on github.com, under this repository's releases. */
    fun isAssetUrl(url: String): Boolean {
        val uri = githubUri(url) ?: return false
        return uri.host == "github.com" && uri.path.startsWith("/$REPO/releases/download/")
    }

    /**
     * Where a download may be sent on from. GitHub serves release files from its own storage hosts, so the first address must be
     * [isAssetUrl] and each redirect must be https on github.com or a githubusercontent.com host.
     */
    fun isAssetRedirect(url: String): Boolean {
        val uri = githubUri(url) ?: return false
        val host = uri.host ?: return false
        return host == "github.com" || host.endsWith(".githubusercontent.com")
    }

    /** Text for people: control, bidirectional and zero-width characters removed, at most [max] characters. */
    fun plainText(text: String, max: Int): String {
        val clean = StringBuilder()
        for (ch in text) {
            val bad = (ch.isISOControl() && ch != '\n') || ch in '\u200B'..'\u200F' || ch in '\u202A'..'\u202E' || ch in '\u2066'..'\u2069' || ch == '\uFEFF'
            if (!bad) clean.append(if (ch == '\r') ' ' else ch)
        }
        val t = clean.toString().trim()
        return if (t.length <= max) t else t.take(max).trimEnd() + "..."
    }
}

/** When the check may run on its own: only with the switch on, and at most once in 24 hours. */
object UpdateSchedule {
    const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun dueAtLaunch(enabled: Boolean, lastCheckMillis: Long, nowMillis: Long): Boolean =
        enabled && (lastCheckMillis <= 0 || nowMillis - lastCheckMillis >= DAY_MILLIS || nowMillis < lastCheckMillis)
}

/** A small, strict JSON reader for the release answer. Objects, arrays, strings, numbers, true, false, null; nothing else. */
internal object MiniJson {
    private const val MAX_DEPTH = 12

    fun parse(text: String): Any? {
        val r = Reader(text)
        val v = r.value(0)
        r.skip()
        require(r.atEnd()) { "extra text after the value" }
        return v
    }

    private class Reader(val s: String) {
        var i = 0
        fun atEnd() = i >= s.length
        fun skip() { while (i < s.length && s[i] in " \t\r\n") i++ }
        private fun peek(): Char { require(i < s.length) { "unexpected end" }; return s[i] }

        fun value(depth: Int): Any? {
            require(depth <= MAX_DEPTH) { "too deep" }
            skip()
            return when (peek()) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }

        private fun lit(word: String, v: Any?): Any? {
            require(s.startsWith(word, i)) { "bad literal" }
            i += word.length
            return v
        }

        private fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw IllegalArgumentException("bad number")
        }

        private fun str(): String {
            require(peek() == '"')
            i++
            val sb = StringBuilder()
            while (true) {
                require(i < s.length) { "unterminated string" }
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        require(i < s.length) { "bad escape" }
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                require(i + 4 <= s.length) { "bad escape" }
                                sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: throw IllegalArgumentException("bad escape"))
                                i += 4
                            }
                            else -> throw IllegalArgumentException("bad escape")
                        }
                    }
                    c < ' ' -> throw IllegalArgumentException("control character in string")
                    else -> sb.append(c)
                }
            }
        }

        private fun arr(depth: Int): List<Any?> {
            i++
            val out = ArrayList<Any?>()
            skip()
            if (peek() == ']') { i++; return out }
            while (true) {
                out.add(value(depth + 1))
                skip()
                when (peek()) { ',' -> i++; ']' -> { i++; return out }; else -> throw IllegalArgumentException("bad array") }
            }
        }

        private fun obj(depth: Int): Map<String, Any?> {
            i++
            val out = LinkedHashMap<String, Any?>()
            skip()
            if (peek() == '}') { i++; return out }
            while (true) {
                skip()
                val k = str()
                skip()
                require(peek() == ':') { "bad object" }
                i++
                out[k] = value(depth + 1)
                skip()
                when (peek()) { ',' -> i++; '}' -> { i++; return out }; else -> throw IllegalArgumentException("bad object") }
            }
        }
    }
}
