package com.aura.app.ui.screens

import com.aura.core.VoiceCatalog
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicencesTest {
    @Test fun everyDownloadableVoiceModelIsListedWithItsRealLicence() {
        for (voice in VoiceCatalog.entries) {
            val notice = MODEL_NOTICES.firstOrNull { it.name.equals(voice.displayName, ignoreCase = true) || voice.displayName.contains(it.name, ignoreCase = true) }
            assertTrue(notice != null, "${voice.displayName} has no notice")
            assertEquals(voice.license, notice.licence, "${voice.displayName} licence differs from the catalog")
        }
    }

    @Test fun noNoticeIsBlank() {
        (CODE_NOTICES + MODEL_NOTICES).forEach {
            assertTrue(it.name.isNotBlank() && it.licence.isNotBlank() && it.use.isNotBlank())
        }
    }
}
