package com.paperpig.maimaidata.ui.checklist

import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.view.View
import android.widget.Button
import android.widget.ImageView
import androidx.annotation.StringRes
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ItemCheckMetricBinding
import com.paperpig.maimaidata.db.entity.RecordEntity
import com.paperpig.maimaidata.utils.toDp
import kotlin.math.roundToInt

/** 两个进度页按相同顺序切换曲绘上的成绩标记。 */
enum class CheckDisplayMode(@StringRes val label: Int) {
    RANK(R.string.version_song_mark_rank),
    COMBO(R.string.version_song_mark_combo),
    SYNC(R.string.version_song_mark_sync)
}

internal const val PAYLOAD_RECORD_MARK = "record_mark"

/** 恢复当前标记模式，单击时同步更新按钮和曲绘。 */
internal fun Button.setupCheckDisplay(savedMode: String?, updateDisplay: (CheckDisplayMode) -> Unit) {
    val modes = CheckDisplayMode.entries
    var mode = modes.firstOrNull { it.name == savedMode } ?: CheckDisplayMode.RANK

    fun showMode() {
        updateDisplay(mode)
        text = context.getString(R.string.version_song_mark_current, context.getString(mode.label))
    }

    showMode()
    setOnClickListener {
        mode = modes[(mode.ordinal + 1) % modes.size]
        showMode()
    }
}

/** 用相同的计数格式和进度条绘制四项完成情况。 */
internal fun ItemCheckMetricBinding.bindProgress(
    @StringRes targetLabel: Int,
    completed: Int,
    total: Int
) {
    target.setText(targetLabel)
    count.text = root.context.getString(R.string.name_plate_achieved, completed, total)
    progress.max = total.coerceAtLeast(1)
    progress.progress = completed
}

/** 在复用的曲绘格子上加载当前模式的成绩标记。 */
internal fun CheckDisplayMode.bindRecordMark(
    jacket: ImageView,
    mark: ImageView,
    record: RecordEntity?
) {
    val glide = Glide.with(mark.context)
    if (record == null) {
        jacket.colorFilter = null
        glide.clear(mark)
        return
    }

    jacket.colorFilter = PorterDuffColorFilter(
        Color.argb(128, 128, 128, 128), PorterDuff.Mode.SRC_ATOP
    )
    val icon = when (this) {
        CheckDisplayMode.RANK -> record.getRankIcon()
        CheckDisplayMode.COMBO -> record.getFcIcon()
        CheckDisplayMode.SYNC -> record.getFsIcon()
    }
    val targetWidthPercent = if (this == CheckDisplayMode.RANK) 0.72f else 0.42f
    val targetHeightPercent = if (this == CheckDisplayMode.RANK) 0.34f else 0.42f
    (mark.layoutParams as? ConstraintLayout.LayoutParams)?.let { params ->
        if (params.matchConstraintPercentWidth != targetWidthPercent ||
            params.matchConstraintPercentHeight != targetHeightPercent
        ) {
            params.matchConstraintPercentWidth = targetWidthPercent
            params.matchConstraintPercentHeight = targetHeightPercent
            mark.layoutParams = params
        }
    }
    glide.load(icon)
        .fitCenter()
        .into(mark)
}

/** 固定每行 4 列均分宽度，曲绘等比放大铺满整行，并与进度卡左右严丝合缝对齐。 */
internal fun RecyclerView.setupCheckSongGrid(
    checkAdapter: RecyclerView.Adapter<*>,
    songViewType: Int,
    spanCount: Int = 4
) {
    val gap = 6.toDp().roundToInt()
    val grid = GridLayoutManager(context, spanCount).apply {
        spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                return if (checkAdapter.getItemViewType(position) == songViewType) 1 else spanCount
            }
        }
    }

    layoutManager = grid
    adapter = checkAdapter
    addItemDecoration(object : RecyclerView.ItemDecoration() {
        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State
        ) {
            val params = view.layoutParams as? GridLayoutManager.LayoutParams ?: return
            if (params.spanSize != 1 || grid.spanCount <= 1) return

            val column = if (parent.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                grid.spanCount - 1 - params.spanIndex
            } else {
                params.spanIndex
            }
            outRect.left = gap * column / grid.spanCount
            outRect.right = gap - gap * (column + 1) / grid.spanCount
            outRect.bottom = gap
        }
    })
}
