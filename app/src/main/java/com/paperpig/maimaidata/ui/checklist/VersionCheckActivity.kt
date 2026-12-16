package com.paperpig.maimaidata.ui.checklist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MediatorLiveData
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivityVersionCheckBinding
import com.paperpig.maimaidata.databinding.DialogVersionPickerMd3Binding
import com.paperpig.maimaidata.databinding.ItemVersionPickerMd3Binding
import com.paperpig.maimaidata.db.AppDataBase
import com.paperpig.maimaidata.db.entity.RecordEntity
import com.paperpig.maimaidata.db.entity.SongWithChartsEntity
import com.paperpig.maimaidata.model.Version
import com.paperpig.maimaidata.model.Version.Plate
import com.paperpig.maimaidata.repository.RecordRepository
import com.paperpig.maimaidata.repository.SongWithChartRepository
import com.paperpig.maimaidata.utils.SpUtil
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.utils.setupEdgeToEdge

private const val STATE_DISPLAY_MODE = "version_song_display_mode"

class VersionCheckActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVersionCheckBinding
    private lateinit var versionList: List<Version>
    private val versionCheckAdapter = VersionCheckAdapter()
    private var selectedPosition = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityVersionCheckBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(
            topInsetView = binding.appBarLayout,
            bottomInsetView = binding.versionCheckRecycler
        )

        setSupportActionBar(binding.toolbarLayout.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }
        supportActionBar?.title = getString(R.string.version_query)

        initView()
        binding.switchBtn.setupCheckDisplay(
            savedInstanceState?.getString(STATE_DISPLAY_MODE),
            versionCheckAdapter::updateDisplay
        )
        getData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DISPLAY_MODE, versionCheckAdapter.displayMode.name)
    }

    private fun getData() {
        var songs: List<SongWithChartsEntity>? = null
        var records: List<RecordEntity>? = null
        val allSongs = SongWithChartRepository.getInstance(
            AppDataBase.getInstance().songWithChartDao(),
        ).getAllSongWithCharts()
        val allRecords =
            RecordRepository.getInstance(AppDataBase.getInstance().recordDao())
                .getRecordsByDifficultyIndex(3)
        MediatorLiveData<Pair<List<SongWithChartsEntity>, List<RecordEntity>>>().apply {
            addSource(allSongs) { newSongs ->
                songs = newSongs
                if (songs != null && records != null) {
                    value = Pair(songs!!, records!!)
                }
            }
            addSource(allRecords) { newRecords ->
                records = newRecords
                if (songs != null && records != null) {
                    value = Pair(songs!!, records!!)
                }
            }
            observe(this@VersionCheckActivity) { (songs, records) ->
                versionCheckAdapter.setData(songs, records)
            }
        }
    }

    private fun initView() {
        // 保留 MD3 倒序排列：最新版本排在最前面
        versionList = getVersionList().reversed()
        selectedPosition = SpUtil.getLastQueryVersion().coerceIn(0, versionList.lastIndex)

        binding.versionCheckRecycler.setupCheckSongGrid(
            versionCheckAdapter,
            VersionCheckAdapter.TYPE_NORMAL,
            spanCount = 4
        )

        // 先恢复版本与对应版本牌，曲库与成绩异步加载后再填充统计
        updateSelectedVersionUi(selectedPosition, scrollToTop = false)

        binding.versionPickerCard.setOnClickListener {
            showVersionPickerBottomSheet()
        }
    }

    private fun updateSelectedVersionUi(position: Int, scrollToTop: Boolean) {
        selectedPosition = position
        val version = versionList[position]
        SpUtil.saveLastQueryVersion(position)

        Glide.with(this).load(version.res).into(binding.selectedVersionImage)
        binding.selectedVersionName.text = version.versionName

        versionCheckAdapter.updateData(version)
        if (scrollToTop) {
            binding.versionCheckRecycler.scrollToPosition(0)
        }
    }

    private fun showVersionPickerBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogVersionPickerMd3Binding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        val selectedBg = getThemeColor(com.google.android.material.R.attr.colorSecondaryContainer)
        val normalBg = getThemeColor(com.google.android.material.R.attr.colorSurfaceContainerLow)
        val selectedText = getThemeColor(com.google.android.material.R.attr.colorOnSecondaryContainer)
        val normalText = getThemeColor(com.google.android.material.R.attr.colorOnSurface)

        val maxRecyclerHeight = (resources.displayMetrics.heightPixels * 0.52f).toInt()
        sheetBinding.versionPickerRecycler.apply {
            layoutParams = layoutParams.apply {
                height = maxRecyclerHeight
            }
            layoutManager = LinearLayoutManager(this@VersionCheckActivity)
            adapter = object : RecyclerView.Adapter<VersionPickerViewHolder>() {
                override fun onCreateViewHolder(
                    parent: ViewGroup,
                    viewType: Int
                ): VersionPickerViewHolder {
                    return VersionPickerViewHolder(
                        ItemVersionPickerMd3Binding.inflate(
                            LayoutInflater.from(parent.context), parent, false
                        )
                    )
                }

                override fun getItemCount(): Int = versionList.size

                override fun onBindViewHolder(holder: VersionPickerViewHolder, position: Int) {
                    val item = versionList[position]
                    val isSelected = position == selectedPosition
                    Glide.with(holder.itemView.context)
                        .load(item.res)
                        .into(holder.binding.versionImage)
                    holder.binding.versionName.text = item.versionName
                    holder.binding.versionName.setTextColor(if (isSelected) selectedText else normalText)
                    holder.binding.versionItemCard.setCardBackgroundColor(
                        if (isSelected) selectedBg else normalBg
                    )
                    holder.binding.selectedCheck.visibility =
                        if (isSelected) View.VISIBLE else View.GONE

                    holder.binding.versionItemCard.setOnClickListener {
                        updateSelectedVersionUi(position, scrollToTop = true)
                        dialog.dismiss()
                    }
                }
            }
        }

        dialog.behavior.apply {
            isFitToContents = true
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }

        dialog.show()
    }

    private class VersionPickerViewHolder(val binding: ItemVersionPickerMd3Binding) :
        RecyclerView.ViewHolder(binding.root)

    private fun getVersionList(): MutableList<Version> {
        // 按国服曲库版本分组，两组牌面共用页面上该年度的 MASTER 统计
        return mutableListOf(
            Version("maimai", R.drawable.maimai, listOf(Plate("真", "maimai_plus", hasSss = false))),
            Version("maimai PLUS", R.drawable.maimai_plus, listOf(Plate("真", "maimai_plus", hasSss = false))),
            Version("maimai GreeN", R.drawable.maimai_green, listOf(Plate("超", "maimai_green"))),
            Version("maimai GreeN PLUS", R.drawable.maimai_green_plus, listOf(Plate("檄", "maimai_green_plus"))),
            Version("maimai ORANGE", R.drawable.maimai_orange, listOf(Plate("橙", "maimai_orange"))),
            Version("maimai ORANGE PLUS", R.drawable.maimai_orange_plus, listOf(Plate("暁", "maimai_orange_plus"))),
            Version("maimai PiNK", R.drawable.maimai_pink, listOf(Plate("桃", "maimai_pink"))),
            Version("maimai PiNK PLUS", R.drawable.maimai_pink_plus, listOf(Plate("櫻", "maimai_pink_plus"))),
            Version("maimai MURASAKi", R.drawable.maimai_murasaki, listOf(Plate("紫", "maimai_murasaki"))),
            Version("maimai MURASAKi PLUS", R.drawable.maimai_murasaki_plus, listOf(Plate("菫", "maimai_murasaki_plus"))),
            Version("maimai MiLK", R.drawable.maimai_milk, listOf(Plate("白", "maimai_milk"))),
            Version("maimai MiLK PLUS", R.drawable.maimai_milk_plus, listOf(Plate("雪", "maimai_milk_plus"))),
            Version("maimai FiNALE", R.drawable.maimai_finale, listOf(Plate("輝", "maimai_finale"))),
            Version("舞萌DX", R.drawable.maimaidx_cn, listOf(Plate("熊", "maimaidx"), Plate("華", "maimaidx_plus"))),
            Version("舞萌DX 2021", R.drawable.maimaidx_2021, listOf(Plate("爽", "maimaidx_splash"), Plate("煌", "maimaidx_splash_plus"))),
            Version("舞萌DX 2022", R.drawable.maimaidx_2022, listOf(Plate("宙", "maimaidx_universe"), Plate("星", "maimaidx_universe_plus"))),
            Version("舞萌DX 2023", R.drawable.maimaidx_2023, listOf(Plate("祭", "maimaidx_festival"), Plate("祝", "maimaidx_festival_plus"))),
            Version("舞萌DX 2024", R.drawable.maimaidx_2024, listOf(Plate("双", "maimaidx_buddies"), Plate("宴", "maimaidx_buddies_plus"))),
            Version("舞萌DX 2025", R.drawable.maimaidx_2025, listOf(Plate("鏡", "maimaidx_prism"))),
            Version(
                "舞萌DX 2026",
                R.drawable.maimaidx_2026,
                listOf(Plate("彩", "maimaidx_prism_plus")),
                plateReleaseConfirmed = false
            ),
            Version(
                "舞萌DX 2027",
                R.drawable.maimaidx_2027,
                emptyList(),
                plateReleaseConfirmed = true
            ),
        )
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
        }
        return true
    }
}
