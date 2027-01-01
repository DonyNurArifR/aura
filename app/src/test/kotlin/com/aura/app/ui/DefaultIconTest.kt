package com.aura.app.ui

import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** The launcher icon a new install shows is the memory orb (icon 15), and exactly one launcher alias is on. */
class DefaultIconTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    private fun aliases() = Regex("""<activity-alias android:name="\.Icon(\d\d)"[^>]*?android:enabled="(true|false)"""", RegexOption.DOT_MATCHES_ALL)
        .findAll(manifest).map { it.groupValues[1].toInt() to it.groupValues[2].toBoolean() }.toList()

    @Test fun theDefaultIsTheMemoryOrb() {
        assertEquals(15, DEFAULT_ICON_ID)
        assertTrue(appIconList.any { it.id == DEFAULT_ICON_ID && it.name == "Memory orb" })
    }

    @Test fun onlyTheDefaultAliasIsEnabledInTheManifest() {
        val on = aliases().filter { it.second }.map { it.first }
        assertEquals(listOf(DEFAULT_ICON_ID), on)
        assertEquals(15, aliases().size)
    }

    @Test fun theApplicationIconIsTheDefaultToo() {
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher_15"
        android:supportsRtl"""))
    }
}
