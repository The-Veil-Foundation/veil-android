package dev.local.veil.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.local.veil.core.AppIconStyle

internal object AndroidAppIconManager {
    private fun aliasClass(style: AppIconStyle): String = when (style) {
        AppIconStyle.CLASSIC -> "dev.local.veil.LauncherClassic"
        AppIconStyle.DARK -> "dev.local.veil.LauncherDark"
        AppIconStyle.LIGHT -> "dev.local.veil.LauncherLight"
        AppIconStyle.MONOCHROME -> "dev.local.veil.LauncherMonochrome"
    }

    fun apply(context: Context, style: AppIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        val target = ComponentName(pkg, aliasClass(style))
        runCatching {
            pm.setComponentEnabledSetting(
                target,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            for (candidate in AppIconStyle.entries) {
                if (candidate == style) continue
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, aliasClass(candidate)),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
