package com.aura.core

enum class DesktopOs {
    MAC, WINDOWS, LINUX;

    companion object {
        fun of(osName: String): DesktopOs? = when {
            osName.startsWith("Mac", ignoreCase = true) -> MAC
            osName.startsWith("Windows", ignoreCase = true) -> WINDOWS
            osName.contains("linux", ignoreCase = true) -> LINUX
            else -> null
        }
    }
}

/** What to fetch for one update: the installer for this system and the two files that vouch for it. */
data class UpdatePlan(val installer: UpdateAsset, val sums: UpdateAsset, val signature: UpdateAsset)

object UpdatePlanner {
    /** No installer is this big. A release that says so is not believed. */
    const val MAX_INSTALLER_BYTES = 1_500_000_000L

    /**
     * Which installer to offer. The release builds a .dmg, a .msi and a .deb. Exactly one file with the right ending must be there:
     * none or several means no plan, so nothing is guessed. The two checksum files must be there too, with sizes that fit.
     */
    fun plan(os: DesktopOs, assets: List<UpdateAsset>): Pair<UpdatePlan?, String> {
        val ending = when (os) { DesktopOs.MAC -> ".dmg"; DesktopOs.WINDOWS -> ".msi"; DesktopOs.LINUX -> ".deb" }
        val installers = assets.filter { it.name.endsWith(ending) }
        val installer = installers.singleOrNull() ?: return null to
            if (installers.isEmpty()) "This release has no installer for this computer." else "This release has more than one installer for this computer."
        if (installer.size <= 0 || installer.size > MAX_INSTALLER_BYTES) return null to "The installer's size is not believable."
        val sums = assets.singleOrNull { it.name == UpdateVerify.SUMS_NAME } ?: return null to "This release has no signed checksum list."
        val sig = assets.singleOrNull { it.name == UpdateVerify.SIG_NAME } ?: return null to "This release has no signature."
        if (sums.size <= 0 || sums.size > UpdateVerify.SUMS_MAX_BYTES) return null to "The checksum list's size is not believable."
        if (sig.size != UpdateVerify.SIG_BYTES.toLong()) return null to "The signature's size is not a signature's."
        return UpdatePlan(installer, sums, sig) to ""
    }
}
