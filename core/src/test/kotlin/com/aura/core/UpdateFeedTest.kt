package com.aura.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateFeedTest {
    private fun release(
        tag: String = "v2.1.0", draft: Boolean = false, pre: Boolean = false,
        page: String = "https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0",
        body: String = "Fixes.", assets: String = "[]",
    ) = """{"tag_name":"$tag","draft":$draft,"prerelease":$pre,"html_url":"$page","body":"$body","assets":$assets}"""

    private fun asset(name: String, url: String = "https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/$name", size: Long = 1000) =
        """{"name":"$name","browser_download_url":"$url","size":$size}"""

    @Test fun aNewerReleaseIsOffered() {
        val r = UpdateFeed.parse(release(tag = "v2.1.0"), "2.0.0")
        val info = assertIs<UpdateResult.Available>(r).info
        assertEquals(Version(2, 1, 0), info.version)
        assertEquals("https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0", info.pageUrl)
    }

    @Test fun theVPrefixIsOptional() {
        assertIs<UpdateResult.Available>(UpdateFeed.parse(release(tag = "2.1.0"), "2.0.0"))
        assertIs<UpdateResult.Available>(UpdateFeed.parse(release(tag = "v2.1.0"), "2.0.0"))
    }

    @Test fun theSameVersionIsUpToDate() {
        assertEquals(UpdateResult.UpToDate(Version(2, 0, 0)), UpdateFeed.parse(release(tag = "v2.0.0"), "2.0.0"))
    }

    @Test fun anOlderReleaseIsNotAnUpdate() {
        assertIs<UpdateResult.UpToDate>(UpdateFeed.parse(release(tag = "v1.6.3"), "2.0.0"))
    }

    @Test fun versionsCompareByNumberNotByText() {
        assertTrue(Version.parse("2.10.0")!! > Version.parse("2.9.9")!!)
        assertTrue(Version.parse("10.0.0")!! > Version.parse("9.99.99")!!)
        assertIs<UpdateResult.Available>(UpdateFeed.parse(release(tag = "v2.10.0"), "2.9.0"))
    }

    @Test fun aPreReleaseIsIgnored() {
        assertEquals(UpdateResult.NoRelease, UpdateFeed.parse(release(tag = "v3.0.0-rc1"), "2.0.0"))
        assertEquals(UpdateResult.NoRelease, UpdateFeed.parse(release(tag = "v3.0.0", pre = true), "2.0.0"))
    }

    @Test fun aDraftIsIgnored() {
        assertEquals(UpdateResult.NoRelease, UpdateFeed.parse(release(tag = "v3.0.0", draft = true), "2.0.0"))
    }

    @Test fun aPreReleaseComesBeforeItsRelease() {
        assertTrue(Version.parse("2.1.0-rc1")!! < Version.parse("2.1.0")!!)
        assertTrue(Version.parse("2.1.0-rc1")!! > Version.parse("2.0.9")!!)
    }

    @Test fun malformedTagsAreRefused() {
        for (tag in listOf("latest", "v2", "2.1", "v2.1.x", "v-1.0.0", "2.1.0.4", "", "v2.1.0 ", "vv2.1.0", "2.1.0/../x", "99999999.0.0")) {
            val r = UpdateFeed.parse(release(tag = tag), "2.0.0")
            // A tag with trailing spaces is trimmed by the parser; everything else must fail, never offer an update.
            if (tag != "v2.1.0 ") assertIs<UpdateResult.Failed>(r, "tag '$tag'") else assertIs<UpdateResult.Available>(r)
        }
        assertNull(Version.parse("2.1"))
        assertNull(Version.parse("a.b.c"))
    }

    @Test fun anUnreadableCurrentVersionFails() {
        assertIs<UpdateResult.Failed>(UpdateFeed.parse(release(), "dev"))
    }

    @Test fun anOversizedBodyIsRefused() {
        val big = release(body = "x".repeat(UpdateFeed.MAX_BODY))
        assertIs<UpdateResult.Failed>(UpdateFeed.parse(big, "2.0.0"))
        assertIs<UpdateResult.Failed>(UpdateFeed.parse(release(), "2.0.0", bodyBytes = UpdateFeed.MAX_BODY + 1))
        assertIs<UpdateResult.Available>(UpdateFeed.parse(release(), "2.0.0", bodyBytes = UpdateFeed.MAX_BODY))
    }

    @Test fun aNonHttpsOrForeignPageAddressIsRefused() {
        for (page in listOf(
            "http://github.com/DonyNurArifR/aura/releases/tag/v2.1.0",
            "https://evil.example/DonyNurArifR/aura/releases/tag/v2.1.0",
            "https://github.com.evil.example/DonyNurArifR/aura/releases/tag/v2.1.0",
            "https://user@github.com/DonyNurArifR/aura/releases/tag/v2.1.0",
            "https://github.com:8443/DonyNurArifR/aura/releases/tag/v2.1.0",
            "https://github.com/someone-else/repo/releases/tag/v2.1.0",
            "javascript:alert(1)", "file:///etc/passwd", "",
        )) {
            assertIs<UpdateResult.Failed>(UpdateFeed.parse(release(page = page), "2.0.0"), "page '$page'")
        }
    }

    @Test fun onlyTheOneEndpointIsAsked() {
        assertTrue(UpdateFeed.isEndpoint("https://api.github.com/repos/DonyNurArifR/aura/releases/latest"))
        assertFalse(UpdateFeed.isEndpoint("http://api.github.com/repos/DonyNurArifR/aura/releases/latest"))
        assertFalse(UpdateFeed.isEndpoint("https://api.github.com/repos/other/aura/releases/latest"))
        assertFalse(UpdateFeed.isEndpoint("https://api.github.com.evil.example/repos/DonyNurArifR/aura/releases/latest"))
    }

    @Test fun noReleaseAnswersAreNotAnUpdate() {
        assertEquals(UpdateResult.NoRelease, UpdateFeed.parse("""{"message":"Not Found","status":"404"}""", "2.0.0"))
    }

    @Test fun garbageIsAFailureNotACrash() {
        for (body in listOf("", "not json", "[]", "null", "{", """{"tag_name":""", "{\"a\":" + "[".repeat(50) + "]".repeat(50) + "}", "\u0000")) {
            val r = UpdateFeed.parse(body, "2.0.0")
            assertTrue(r is UpdateResult.Failed || r is UpdateResult.NoRelease, "body '${body.take(20)}' gave $r")
        }
    }

    @Test fun notesAreTextOnly() {
        val notes = "Hello <b>bold</b> [link](https://evil.example) \u202Eevil\u0000 done"
        val info = assertIs<UpdateResult.Available>(UpdateFeed.parse(release(body = notes.replace("\u0000", "\\u0000").replace("\u202E", "\\u202e")), "2.0.0")).info
        assertFalse(info.notes.contains('\u202E'))
        assertFalse(info.notes.contains('\u0000'))
        // The text is kept as written, tags and links included. The screen shows it as plain text and never acts on it.
        assertTrue(info.notes.contains("<b>bold</b>"))
    }

    @Test fun longNotesAreShortened() {
        val info = assertIs<UpdateResult.Available>(UpdateFeed.parse(release(body = "a".repeat(10_000)), "2.0.0")).info
        assertTrue(info.notes.length <= UpdateFeed.MAX_NOTES + 3)
    }

    @Test fun assetsKeepOnlyGithubReleaseFilesWithPlainNames() {
        val assets = "[" + listOf(
            asset("AURA-2.1.0.dmg"),
            asset("evil.dmg", url = "https://evil.example/DonyNurArifR/aura/releases/download/v2.1.0/evil.dmg"),
            asset("http.dmg", url = "http://github.com/DonyNurArifR/aura/releases/download/v2.1.0/http.dmg"),
            asset("../up.dmg"),
            asset("other.dmg", url = "https://github.com/someone/else/releases/download/v1/other.dmg"),
        ).joinToString(",") + ",{\"name\":\"nosize.dmg\"},3,{\"name\":\"neg.dmg\",\"browser_download_url\":\"https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/neg.dmg\",\"size\":-5}]"
        val info = assertIs<UpdateResult.Available>(UpdateFeed.parse(release(assets = assets), "2.0.0")).info
        assertEquals(listOf("AURA-2.1.0.dmg"), info.assets.map { it.name })
    }

    @Test fun redirectsMayOnlyGoToGithubHosts() {
        assertTrue(UpdateFeed.isAssetRedirect("https://release-assets.githubusercontent.com/x/y"))
        assertTrue(UpdateFeed.isAssetRedirect("https://objects.githubusercontent.com/x"))
        assertTrue(UpdateFeed.isAssetRedirect("https://github.com/DonyNurArifR/aura/releases/download/v1/a"))
        assertFalse(UpdateFeed.isAssetRedirect("http://objects.githubusercontent.com/x"))
        assertFalse(UpdateFeed.isAssetRedirect("https://githubusercontent.com.evil.example/x"))
        assertFalse(UpdateFeed.isAssetRedirect("https://evilgithubusercontent.com/x"))
        assertFalse(UpdateFeed.isAssetRedirect("https://evil.example/x"))
    }

    @Test fun theCheckRunsOnlyWhenSwitchedOnAndNotMoreThanOnceADay() {
        val day = UpdateSchedule.DAY_MILLIS
        assertFalse(UpdateSchedule.dueAtLaunch(false, 0, 10 * day))
        assertTrue(UpdateSchedule.dueAtLaunch(true, 0, 10 * day))
        assertFalse(UpdateSchedule.dueAtLaunch(true, 10 * day, 10 * day + day - 1))
        assertTrue(UpdateSchedule.dueAtLaunch(true, 10 * day, 11 * day))
        // A clock set back is not a reason to wait.
        assertTrue(UpdateSchedule.dueAtLaunch(true, 10 * day, 5 * day))
    }

    @Test fun theUserAgentCarriesOnlyTheVersion() {
        assertEquals("AURA-Desktop/2.0.0", UpdateFeed.userAgent("2.0.0"))
    }
}
