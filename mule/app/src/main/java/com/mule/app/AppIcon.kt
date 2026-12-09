package com.mule.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The launcher icon you chose. Each choice is an activity-alias in the manifest; the
 * chosen one is switched on and the others off.
 */
enum class AppIcon(val alias: String, val label: String, val description: String, val foreground: Int) {
    BOOK(".IconBook", "Gildroid", "An open book, like the other Gildroid apps", R.drawable.ic_launcher_foreground),
    PICK(".IconPick", "Horseshoe pick", "A guitar pick with a horseshoe through it", R.drawable.ic_pick_foreground),
    ;

    private fun component(context: Context) = ComponentName(context.packageName, "com.mule.app" + alias)

    companion object {
        val DEFAULT = BOOK

        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull { icon ->
                when (pm.getComponentEnabledSetting(icon.component(context))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == DEFAULT
                    else -> false
                }
            } ?: DEFAULT
        }

        /** Switches the launcher icon. The home screen may take a moment to show it. */
        fun set(context: Context, choice: AppIcon) {
            val pm = context.packageManager
            // Switch the new one on first, so there's never a moment with no icon at all.
            pm.setComponentEnabledSetting(
                choice.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != choice }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
