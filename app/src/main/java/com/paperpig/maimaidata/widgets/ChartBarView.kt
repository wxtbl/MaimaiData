package com.paperpig.maimaidata.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.utils.toDp
import kotlin.math.max

class ChartBarView(
    context: Context, attrs: AttributeSet
) : View(context, attrs) {

    private val labels = listOf("Total", "Tap", "Hold", "Slide", "Touch", "Break")
    private val values = mutableListOf(0, 0, 0, 0, 0, 0)
    private val maxValues = mutableListOf(100, 100, 100, 100, 100, 100)

    private val padding = 10.toDp()
    private val barHeight = 16.toDp()
    private var noteWidth = 0f
    private var valueWidth = 0f
    private var maxBarWidth = 0f

    private val cornerRadius = 8.toDp()
    private val minBarWidth = 14.toDp()

    private val bgRect = RectF()
    private val barRect = RectF()

    private val noteTypePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            13f,
            resources.displayMetrics
        )
        textAlign = Paint.Align.RIGHT
    }

    private val noteValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getThemeColor(com.google.android.material.R.attr.colorOnSurface)
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            13f,
            resources.displayMetrics
        )
        textAlign = Paint.Align.LEFT
    }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getThemeColor(androidx.appcompat.R.attr.colorPrimary)
    }

    private val barBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getThemeColor(com.google.android.material.R.attr.colorSurfaceContainerHighest)
    }

    init {
        noteWidth = noteTypePaint.measureText("Break")
        valueWidth = noteValuePaint.measureText("1400")
    }

    fun setMaxValues(maxList: List<Int>) {
        for (i in maxValues.indices) {
            maxValues[i] = max(1, maxList.getOrNull(i) ?: 100)
        }
        requestLayout()
        invalidate()
    }

    fun setValues(newValues: List<Int>) {
        for (i in values.indices) {
            values[i] = max(0, newValues.getOrNull(i) ?: 0)
        }
        invalidate()
    }

    fun setBarColor(@ColorRes colorRes: Int) {
        barPaint.color = ContextCompat.getColor(context, colorRes)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredHeight = (barHeight + padding) * labels.size + padding
        val height = resolveSize(desiredHeight.toInt(), heightMeasureSpec)
        setMeasuredDimension(widthMeasureSpec, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        maxBarWidth = (width - noteWidth - paddingLeft - paddingRight - valueWidth - padding * 2)
            .coerceAtLeast(minBarWidth)

        val textOffset = (noteTypePaint.descent() + noteTypePaint.ascent()) / 2

        for (i in labels.indices) {
            val centerY = padding + (barHeight + padding) * i + barHeight / 2
            canvas.drawText(labels[i], paddingLeft + noteWidth, centerY - textOffset, noteTypePaint)

            val barWidth =
                if (maxValues[i] > 0) (values[i].toFloat() / maxValues[i] * maxBarWidth) else 0f
            val adjustedBarWidth = barWidth.coerceIn(minBarWidth, maxBarWidth)
            val barTop = centerY - barHeight / 2
            val barBottom = centerY + barHeight / 2
            val barStartX = paddingLeft + noteWidth + padding
            val barEndX = barStartX + adjustedBarWidth

            bgRect.set(barStartX, barTop, barStartX + maxBarWidth, barBottom)
            canvas.drawRoundRect(bgRect, cornerRadius, cornerRadius, barBackgroundPaint)

            if (values[i] != 0) {
                barRect.set(barStartX, barTop, barEndX, barBottom)
                canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barPaint)
            }

            canvas.drawText(
                values[i].toString(),
                barStartX + maxBarWidth + padding,
                centerY - textOffset,
                noteValuePaint
            )
        }
    }
}
