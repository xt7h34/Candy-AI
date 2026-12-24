package com.candyai

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The app icon. The manifest has one launcher alias per icon, and exactly one of them is enabled; switching turns the new one on first and the others off,
 * without restarting the app. The launcher can take a few seconds to show the new icon, and on some phones it closes the app once.
 */
object IconSwitcher {
    /** [alias] is the manifest alias, [fg] the picture, [bg] the colour behind it (the same as the adaptive icon uses). */
    class Opt(val alias: String, val fg: Int, val bg: Long)

    val options: List<Opt> = listOf(
        Opt("IconDefault", R.drawable.ic_launcher_foreground, 0xFFFCA4CD),
        Opt("Icon1", R.drawable.ic_fg_1, 0xFFFDBCD5),
        Opt("Icon2", R.drawable.ic_fg_2, 0xFFFD75AD),
        Opt("Icon3", R.drawable.ic_fg_3, 0xFFFD97B7),
        Opt("Icon4", R.drawable.ic_fg_4, 0xFFFD8AB5),
        Opt("Icon5", R.drawable.ic_fg_5, 0xFFFD9BB1),
        Opt("Icon6", R.drawable.ic_fg_6, 0xFFFDA5CD),
        Opt("Icon7", R.drawable.ic_fg_7, 0xFFFEB9D7),
        Opt("Icon8", R.drawable.ic_fg_8, 0xFFFA93BE),
        Opt("Icon9", R.drawable.ic_fg_9, 0xFFFFFFFF),
        Opt("Icon10", R.drawable.ic_fg_10, 0xFFF39A6B),
    )

    private fun component(ctx: Context, alias: String) = ComponentName(ctx.packageName, "com.candyai.$alias")

    /** The alias that is on now (the original if none is, which should not happen). */
    fun current(ctx: Context): String {
        val pm = ctx.packageManager
        return options.firstOrNull {
            try {
                when (pm.getComponentEnabledSetting(component(ctx, it.alias))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> it.alias == "IconDefault"   // the default state follows the manifest: only the original is on
                    else -> false
                }
            } catch (_: Exception) { false }
        }?.alias ?: "IconDefault"
    }

    /** Turns [alias] on and every other icon off. Returns false if something failed. */
    fun apply(ctx: Context, alias: String): Boolean {
        if (options.none { it.alias == alias }) return false
        val pm = ctx.packageManager
        return try {
            pm.setComponentEnabledSetting(component(ctx, alias), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (o in options) if (o.alias != alias) {
                pm.setComponentEnabledSetting(component(ctx, o.alias), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
            true
        } catch (_: Exception) { false }
    }
}
