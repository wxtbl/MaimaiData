package com.paperpig.maimaidata.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils

/**
 * Material You style 3-tone circular color swatch with centered checkmark when selected.
 */
class ThemeSwatchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    @ColorInt
    private var primaryColor: Int = 0xFF195BB6.toInt()

    @ColorInt
    private var secondaryColor: Int = 0xFFD8E2FF.toInt()

    @ColorInt
    private var tertiaryColor: Int = 0xFFFBD7FC.toInt()

    @ColorInt
    private var checkBgColor: Int = 0xFF195BB6.toInt()

    private var swatchSelected: Boolean = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.resources.displayMetrics.density * 1f
        color = ColorUtils.setAlphaComponent(Color.BLACK, 28)
    }

    private val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = context.resources.displayMetrics.density * 2.2f
    }

    private val circleRect = RectF()
    private val checkPath = Path()

    fun setColors(
        @ColorInt primary: Int,
        @ColorInt secondary: Int,
        @ColorInt tertiary: Int,
        @ColorInt checkBadgeBg: Int = primary
    ) {
        primaryColor = primary
        secondaryColor = secondary
        tertiaryColor = tertiary
        checkBgColor = checkBadgeBg
        invalidate()
    }

    fun setSwatchSelected(selected: Boolean) {
        if (swatchSelected != selected) {
            swatchSelected = selected
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)
        if (size <= 0) return

        val strokeInset = borderPaint.strokeWidth / 2f
        val left = paddingLeft + (width - paddingLeft - paddingRight - size) / 2f + strokeInset
        val top = paddingTop + (height - paddingTop - paddingBottom - size) / 2f + strokeInset
        val diameter = size - borderPaint.strokeWidth
        circleRect.set(left, top, left + diameter, top + diameter)

        val cx = circleRect.centerX()
        val cy = circleRect.centerY()
        val radius = diameter / 2f

        // Top half: Primary
        fillPaint.color = primaryColor
        canvas.drawArc(circleRect, 180f, 180f, true, fillPaint)

        // Bottom-left quarter: Secondary
        fillPaint.color = secondaryColor
        canvas.drawArc(circleRect, 90f, 90f, true, fillPaint)

        // Bottom-right quarter: Tertiary
        fillPaint.color = tertiaryColor
        canvas.drawArc(circleRect, 0f, 90f, true, fillPaint)

        // Subtle ring border
        canvas.drawCircle(cx, cy, radius, borderPaint)

        // Selected checkmark badge in center
        if (swatchSelected) {
            val badgeRadius = radius * 0.46f
            fillPaint.color = checkBgColor
            canvas.drawCircle(cx, cy, badgeRadius, fillPaint)

            val luminance = ColorUtils.calculateLuminance(checkBgColor)
            checkPaint.color = if (luminance > 0.55) Color.BLACK else Color.WHITE

            checkPath.reset()
            checkPath.moveTo(cx - badgeRadius * 0.44f, cy + badgeRadius * 0.02f)
            checkPath.lineTo(cx - badgeRadius * 0.12f, cy + badgeRadius * 0.34f)
            checkPath.lineTo(cx + badgeRadius * 0.46f, cy - badgeRadius * 0.30f)
            canvas.drawPath(checkPath, checkPaint)
        }
    }
}
