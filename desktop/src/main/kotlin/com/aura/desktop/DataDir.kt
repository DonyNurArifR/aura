package com.aura.desktop

import java.io.File

/** Where AURA keeps everything on this computer: chats, notes, settings and downloaded models. Nothing else is written. */
object DataDir {
    fun find(
        os: String = System.getProperty("os.name").orEmpty(),
        home: String = System.getProperty("user.home").orEmpty(),
        env: (String) -> String? = System::getenv,
        override: String? = System.getProperty("aura.data.dir"),
    ): File {
        // For tests and for people who keep their data elsewhere.
        if (!override.isNullOrBlank()) return File(override)
        val name = os.lowercase()
        return when {
            "mac" in name || "darwin" in name -> File(home, "Library/Application Support/AURA")
            "win" in name -> File(env("APPDATA")?.takeIf { it.isNotBlank() } ?: File(home, "AppData/Roaming").path, "AURA")
            else -> File(env("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: File(home, ".local/share").path, "aura")
        }
    }
}
