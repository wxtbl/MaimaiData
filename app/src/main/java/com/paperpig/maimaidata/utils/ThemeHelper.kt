package com.paperpig.maimaidata.utils

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.paperpig.maimaidata.widgets.Settings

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
        val options = DynamicColorsOptions.Builder()
            .setPrecondition { _, _ -> Settings.getEnableDynamicColor() }
            .build()
        DynamicColors.applyToActivitiesIfAvailable(application, options)
    }

    fun isDynamicColorAvailable(): Boolean = DynamicColors.isDynamicColorAvailable()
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
