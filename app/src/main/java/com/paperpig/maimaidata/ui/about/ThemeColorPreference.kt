package com.paperpig.maimaidata.ui.about

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.card.MaterialCardView
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.utils.ThemeColorScheme
import com.paperpig.maimaidata.utils.ThemeHelper
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.widgets.Settings
import com.paperpig.maimaidata.widgets.ThemeSwatchView

class ThemeColorPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.preferenceStyle
) : Preference(context, attrs, defStyleAttr) {

    var onSchemeSelected: ((ThemeColorScheme) -> Unit)? = null

    init {
        layoutResource = R.layout.preference_theme_color_md3
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.background = null

        val currentBadge = holder.findViewById(R.id.theme_color_current_badge) as? TextView
        val summaryView = holder.findViewById(R.id.theme_color_summary) as? TextView
        val rowsContainer = holder.findViewById(R.id.theme_swatch_rows_container) as? LinearLayout
            ?: return

        val effectiveScheme = ThemeHelper.getEffectiveScheme()
        val dynamicAvailable = ThemeHelper.isDynamicColorAvailable()
        val wallpaperColors = ThemeHelper.resolveWallpaperPreviewColors(context)

        currentBadge?.text = context.getString(effectiveScheme.labelRes)
        summaryView?.setText(
            if (effectiveScheme == ThemeColorScheme.DYNAMIC) {
                R.string.settings_theme_color_summary_dynamic
            } else {
                R.string.settings_theme_color_summary_seed
            }
        )

        val selectedCardBg = context.getThemeColor(
            com.google.android.material.R.attr.colorSecondaryContainer
        )
        val unselectedCardBg = context.getThemeColor(
            com.google.android.material.R.attr.colorSurfaceContainerHigh
        )
        val selectedStrokeColor = context.getThemeColor(
            com.google.android.material.R.attr.colorPrimary
        )
        val selectedTextColor = context.getThemeColor(
            com.google.android.material.R.attr.colorOnSecondaryContainer
        )
        val unselectedTextColor = context.getThemeColor(
            com.google.android.material.R.attr.colorOnSurfaceVariant
        )
        val strokeWidthPx = (context.resources.displayMetrics.density * 1.5f).toInt().coerceAtLeast(2)

        rowsContainer.removeAllViews()
        val inflater = LayoutInflater.from(context)
        val schemes = ThemeColorScheme.entries
        val columns = 4

        schemes.chunked(columns).forEach { rowSchemes ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            rowSchemes.forEach { scheme ->
                val itemView = inflater.inflate(R.layout.item_theme_color_swatch, rowLayout, false)
                val card = itemView.findViewById<MaterialCardView>(R.id.swatch_card)
                val swatchView = itemView.findViewById<ThemeSwatchView>(R.id.swatch_view)
                val labelView = itemView.findViewById<TextView>(R.id.swatch_label)

                val isSelected = scheme == effectiveScheme
                val isItemAvailable = scheme != ThemeColorScheme.DYNAMIC || dynamicAvailable

                val (primary, secondary, tertiary) = if (
                    scheme == ThemeColorScheme.DYNAMIC && wallpaperColors != null
                ) {
                    wallpaperColors
                } else {
                    Triple(scheme.previewPrimary, scheme.previewSecondary, scheme.previewTertiary)
                }

                swatchView.setColors(
                    primary = primary,
                    secondary = secondary,
                    tertiary = tertiary,
                    checkBadgeBg = if (isSelected) selectedStrokeColor else primary
                )
                swatchView.setSwatchSelected(isSelected)

                labelView.setText(scheme.labelRes)
                labelView.setTextColor(if (isSelected) selectedTextColor else unselectedTextColor)
                labelView.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)

                card.setCardBackgroundColor(if (isSelected) selectedCardBg else unselectedCardBg)
                card.strokeColor = selectedStrokeColor
                card.strokeWidth = if (isSelected) strokeWidthPx else 0
                card.alpha = if (isItemAvailable) 1f else 0.42f

                card.setOnClickListener {
                    if (!isItemAvailable) {
                        Toast.makeText(
                            context,
                            R.string.settings_dynamic_color_unavailable,
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    if (scheme != effectiveScheme) {
                        Settings.setThemeColorScheme(scheme.key)
                        onSchemeSelected?.invoke(scheme)
                    }
                }

                rowLayout.addView(itemView)
            }

            rowsContainer.addView(rowLayout)
        }
    }
}
