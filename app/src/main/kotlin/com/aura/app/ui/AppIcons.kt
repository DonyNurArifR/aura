package com.aura.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** One launcher icon. Each has a matching `<activity-alias>` named `.IconNN` in the manifest. */
internal data class AppIcon(val id: Int, val name: String, val drawable: Int) {
    fun alias(context: Context) = ComponentName(context.packageName, "com.aura.app.Icon%02d".format(id))
}

/** The icon that is on until the user picks another: the memory orb. The manifest enables the same alias. */
internal const val DEFAULT_ICON_ID = 15

/** The icon the launcher shows now. [DEFAULT_ICON_ID] is on by default; the setting overrides that. */
internal fun currentAppIcon(context: Context): AppIcon {
    val packages = context.packageManager
    return appIconList.firstOrNull { icon ->
        when (packages.getComponentEnabledSetting(icon.alias(context))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.id == DEFAULT_ICON_ID
            else -> false
        }
    } ?: appIconList.first { it.id == DEFAULT_ICON_ID }
}

/** Turns [icon] on before the others off, so there is always one launcher entry. The app keeps running. */
internal fun chooseAppIcon(context: Context, icon: AppIcon) {
    val packages = context.packageManager
    packages.setComponentEnabledSetting(icon.alias(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    appIconList.filter { it.id != icon.id }.forEach {
        packages.setComponentEnabledSetting(it.alias(context), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}
