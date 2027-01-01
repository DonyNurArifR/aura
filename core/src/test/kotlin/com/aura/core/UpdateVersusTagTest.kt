package com.aura.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** What the desktop app shows for an installed version against the latest release tag. Pins the release-time question. */
class UpdateVersusTagTest {
    private fun latest(tag: String) =
        """{"tag_name":"$tag","draft":false,"prerelease":false,"html_url":"https://github.com/DonyNurArifR/aura/releases/tag/$tag","body":"","assets":[]}"""

    private fun shows(installed: String, tag: String): String = when (val r = UpdateFeed.parse(latest(tag), installed)) {
        is UpdateResult.Available -> "update ${r.info.version}"
        is UpdateResult.UpToDate -> "up to date"
        is UpdateResult.NoRelease -> "no release"
        is UpdateResult.Failed -> "failed"
    }

    @Test fun installedOlderThanTheTagOffersTheUpdate() {
        assertEquals("update 2.1.1", shows("2.0.0", "v2.1.1"))
        assertEquals("update 2.1.1", shows("2.1.0", "v2.1.1"))
        assertEquals("update 2.1.1", shows("2.1.0", "2.1.1"))
    }

    @Test fun installedEqualToTheTagIsUpToDateWhateverThePrefix() {
        assertEquals("up to date", shows("2.1.1", "v2.1.1"))
        assertEquals("up to date", shows("2.1.1", "2.1.1"))
        assertEquals("up to date", shows("v2.1.1", "v2.1.1"))
        assertEquals("up to date", shows("v2.1.1", "2.1.1"))
        assertEquals("up to date", shows("2.1.1", "v2.1.1+build5"))
    }

    @Test fun installedNewerThanTheTagIsUpToDate() {
        assertEquals("up to date", shows("2.2.0", "v2.1.1"))
        assertEquals("up to date", shows("2.10.0", "v2.9.9"))
    }

    @Test fun aDesktopBuiltAsItsOwnOlderVersionInsideANewerTagKeepsOfferingTheUpdate() {
        // Not a comparison bug: the release is newer than the app. The owner must give the desktop build the same version as its tag.
        val r = UpdateFeed.parse(latest("v2.1.1"), "2.0.0")
        assertIs<UpdateResult.Available>(r)
    }
}
