package com.paperpig.maimaidata.utils

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.widgets.Settings

enum class ThemeColorScheme(
    val key: String,
    @StringRes val labelRes: Int,
    @ColorInt val seedColor: Int?,
    @ColorInt val previewPrimary: Int,
    @ColorInt val previewSecondary: Int,
    @ColorInt val previewTertiary: Int,
    @StyleRes val fallbackOverlayRes: Int = 0
) {
    DYNAMIC(
        key = "dynamic",
        labelRes = R.string.theme_color_dynamic,
        seedColor = null,
        previewPrimary = 0xFF6750A4.toInt(),
        previewSecondary = 0xFFB4EEF0.toInt(),
        previewTertiary = 0xFFFFD8E4.toInt()
    ),
    MAIMAI_BLUE(
        key = "maimai_blue",
        labelRes = R.string.theme_color_maimai_blue,
        seedColor = null,
        previewPrimary = 0xFF195BB6.toInt(),
        previewSecondary = 0xFFD8E2FF.toInt(),
        previewTertiary = 0xFFFBD7FC.toInt()
    ),
    PRISM_PURPLE(
        key = "prism_purple",
        labelRes = R.string.theme_color_prism_purple,
        seedColor = 0xFF6750A4.toInt(),
        previewPrimary = 0xFF6750A4.toInt(),
        previewSecondary = 0xFFEADDFF.toInt(),
        previewTertiary = 0xFFB4EEF0.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_PrismPurple
    ),
    MINT_TEAL(
        key = "mint_teal",
        labelRes = R.string.theme_color_mint_teal,
        seedColor = 0xFF00796B.toInt(),
        previewPrimary = 0xFF00796B.toInt(),
        previewSecondary = 0xFFB2DFDB.toInt(),
        previewTertiary = 0xFFCCE5FF.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_MintTeal
    ),
    SAKURA_PINK(
        key = "sakura_pink",
        labelRes = R.string.theme_color_sakura_pink,
        seedColor = 0xFFC2185B.toInt(),
        previewPrimary = 0xFFC2185B.toInt(),
        previewSecondary = 0xFFFFD9E2.toInt(),
        previewTertiary = 0xFFFFE0B2.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_SakuraPink
    ),
    EMERALD_GREEN(
        key = "emerald_green",
        labelRes = R.string.theme_color_emerald_green,
        seedColor = 0xFF2E7D32.toInt(),
        previewPrimary = 0xFF2E7D32.toInt(),
        previewSecondary = 0xFFC8E6C9.toInt(),
        previewTertiary = 0xFFB2EBF2.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_EmeraldGreen
    ),
    SUNSET_ORANGE(
        key = "sunset_orange",
        labelRes = R.string.theme_color_sunset_orange,
        seedColor = 0xFFD85A1A.toInt(),
        previewPrimary = 0xFFD85A1A.toInt(),
        previewSecondary = 0xFFFFDBCC.toInt(),
        previewTertiary = 0xFFFFF0B3.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_SunsetOrange
    ),
    CRIMSON_RED(
        key = "crimson_red",
        labelRes = R.string.theme_color_crimson_red,
        seedColor = 0xFFBA1A1A.toInt(),
        previewPrimary = 0xFFBA1A1A.toInt(),
        previewSecondary = 0xFFFFDAD6.toInt(),
        previewTertiary = 0xFFFFE0B2.toInt(),
        fallbackOverlayRes = R.style.ThemeOverlay_MaimaiData_CrimsonRed
    );

    companion object {
        fun fromKey(key: String?): ThemeColorScheme {
            return entries.firstOrNull { it.key == key }
                ?: if (ThemeHelper.isDynamicColorAvailable()) DYNAMIC else MAIMAI_BLUE
        }
    }
}

object ThemeHelper {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"

    fun applyThemeMode(mode: String = Settings.getThemeMode()) {
        val nightMode = when (mode) {
            MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    fun applyDynamicColors(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                applyColorSchemeToActivity(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    applyColorSchemeToActivity(activity)
                }
            }

            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    fun applyColorSchemeToActivity(activity: Activity) {
        val scheme = getEffectiveScheme()
        when {
            scheme == ThemeColorScheme.DYNAMIC -> {
                if (isDynamicColorAvailable()) {
                    DynamicColors.applyToActivityIfAvailable(activity)
                }
            }

            scheme.seedColor != null -> {
                if (isDynamicColorAvailable()) {
                    val options = DynamicColorsOptions.Builder()
                        .setContentBasedSource(scheme.seedColor)
                        .build()
                    DynamicColors.applyToActivityIfAvailable(activity, options)
                } else if (scheme.fallbackOverlayRes != 0) {
                    activity.theme.applyStyle(scheme.fallbackOverlayRes, true)
                }
            }

            else -> {
                // MAIMAI_BLUE uses the default static AppTheme palette directly.
            }
        }
    }

    fun getEffectiveScheme(): ThemeColorScheme {
        val selected = ThemeColorScheme.fromKey(Settings.getThemeColorScheme())
        return if (selected == ThemeColorScheme.DYNAMIC && !isDynamicColorAvailable()) {
            ThemeColorScheme.MAIMAI_BLUE
        } else {
            selected
        }
    }

    fun isDynamicColorAvailable(): Boolean = DynamicColors.isDynamicColorAvailable()

    /**
     * Resolve live wallpaper-based Material You colors for previewing the "Dynamic" swatch.
     */
    fun resolveWallpaperPreviewColors(context: Context): Triple<Int, Int, Int>? {
        if (!isDynamicColorAvailable()) return null
        return try {
            val wrapped = DynamicColors.wrapContextIfAvailable(context)
            val primary = wrapped.getThemeColor(
                com.google.android.material.R.attr.colorPrimary,
                ThemeColorScheme.DYNAMIC.previewPrimary
            )
            val secondary = wrapped.getThemeColor(
                com.google.android.material.R.attr.colorSecondaryContainer,
                ThemeColorScheme.DYNAMIC.previewSecondary
            )
            val tertiary = wrapped.getThemeColor(
                com.google.android.material.R.attr.colorTertiaryContainer,
                ThemeColorScheme.DYNAMIC.previewTertiary
            )
            Triple(primary, secondary, tertiary)
        } catch (_: Exception) {
            null
        }
    }
}

@ColorInt
fun Context.getThemeColor(@AttrRes attrRes: Int, @ColorInt fallback: Int = Color.GRAY): Int {
    val typedValue = TypedValue()
    return if (theme.resolveAttribute(attrRes, typedValue, true)) {
        if (typedValue.resourceId != 0) {
            getColor(typedValue.resourceId)
        } else {
            typedValue.data
        }
    } else {
        fallback
    }
}

fun ComponentActivity.setupEdgeToEdge(
    topInsetView: View? = null,
    bottomInsetView: View? = null,
    includeImeBottom: Boolean = false
) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
    )
    topInsetView?.let { target ->
        val initialTop = target.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(target) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            v.updatePadding(top = initialTop + bars.top)
            insets
        }
    }
    bottomInsetView?.let { target ->
        val initialBottom = target.paddingBottom
        val mask = if (includeImeBottom) {
            WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
        } else {
            WindowInsetsCompat.Type.navigationBars()
        }
        ViewCompat.setOnApplyWindowInsetsListener(target) { v, insets ->
            val bars = insets.getInsets(mask)
            v.updatePadding(bottom = initialBottom + bars.bottom)
            insets
        }
    }
}
