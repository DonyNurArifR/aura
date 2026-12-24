package com.aura.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class DataDirTest {
    private fun find(os: String, env: Map<String, String> = emptyMap(), override: String? = null) =
        DataDir.find(os, "/home/me", env::get, override)

    @Test
    fun macKeepsDataInApplicationSupport() =
        assertEquals(File("/home/me/Library/Application Support/AURA"), find("Mac OS X"))

    @Test
    fun windowsUsesTheRoamingFolder() {
        assertEquals(File("C:\\Users\\me\\AppData\\Roaming", "AURA"), find("Windows 11", mapOf("APPDATA" to "C:\\Users\\me\\AppData\\Roaming")))
        assertEquals(File("/home/me/AppData/Roaming", "AURA"), find("Windows 11"))
    }

    @Test
    fun linuxFollowsXdgAndFallsBackToTheHomeFolder() {
        assertEquals(File("/data/share", "aura"), find("Linux", mapOf("XDG_DATA_HOME" to "/data/share")))
        assertEquals(File("/home/me/.local/share", "aura"), find("Linux"))
        assertEquals(File("/home/me/.local/share", "aura"), find("Linux", mapOf("XDG_DATA_HOME" to " ")))
    }

    @Test
    fun anExplicitFolderWins() = assertEquals(File("/tmp/x"), find("Linux", override = "/tmp/x"))
}
