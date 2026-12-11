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
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.android.flexbox.JustifyContent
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
import com.paperpig.maimaidata.repository.RecordRepository
import com.paperpig.maimaidata.repository.SongWithChartRepository
import com.paperpig.maimaidata.utils.SpUtil
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.utils.setupEdgeToEdge

class VersionCheckActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVersionCheckBinding
    private lateinit var versionList: List<Version>
    private var selectedPosition = 0
    private var searchVersionString = ""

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
        getData()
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
                (binding.versionCheckRecycler.adapter as VersionCheckAdapter).apply {
                    setData(songs, records)
                    updateData(searchVersionString)
                }
            }
        }
    }

    private fun initView() {
        // Reversed order: newest version first
        versionList = getVersionList().reversed()
        selectedPosition = SpUtil.getLastQueryVersion().coerceIn(0, versionList.lastIndex)
        updateSelectedVersionUi(selectedPosition, notifyAdapter = false)

        binding.versionPickerCard.setOnClickListener {
            showVersionPickerBottomSheet()
        }

        binding.versionCheckRecycler.apply {
            adapter = VersionCheckAdapter(context)
            layoutManager = FlexboxLayoutManager(context).apply {
                flexDirection = FlexDirection.ROW
                justifyContent = JustifyContent.FLEX_START
            }
        }

        binding.switchBtn.setOnClickListener {
            (binding.versionCheckRecycler.adapter as VersionCheckAdapter).updateDisplay()
        }
    }

    private fun updateSelectedVersionUi(position: Int, notifyAdapter: Boolean) {
        selectedPosition = position
        val version = versionList[position]
        searchVersionString = version.versionName
        SpUtil.saveLastQueryVersion(position)

        Glide.with(this).load(version.res).into(binding.selectedVersionImage)
        binding.selectedVersionName.text = version.versionName

        if (notifyAdapter) {
            (binding.versionCheckRecycler.adapter as? VersionCheckAdapter)?.updateData(
                searchVersionString
            )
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
                        updateSelectedVersionUi(position, notifyAdapter = true)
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
        return mutableListOf(
            Version("maimai", R.drawable.maimai),
            Version("maimai PLUS", R.drawable.maimai_plus),
            Version("maimai GreeN", R.drawable.maimai_green),
            Version("maimai GreeN PLUS", R.drawable.maimai_green_plus),
            Version("maimai ORANGE", R.drawable.maimai_orange),
            Version("maimai ORANGE PLUS", R.drawable.maimai_orange_plus),
            Version("maimai PiNK", R.drawable.maimai_pink),
            Version("maimai PiNK PLUS", R.drawable.maimai_pink_plus),
            Version("maimai MURASAKi", R.drawable.maimai_murasaki),
            Version("maimai MURASAKi PLUS", R.drawable.maimai_murasaki_plus),
            Version("maimai MiLK", R.drawable.maimai_milk),
            Version("maimai MiLK PLUS", R.drawable.maimai_milk_plus),
            Version("maimai FiNALE", R.drawable.maimai_finale),
            Version("舞萌DX", R.drawable.maimaidx_cn),
            Version("舞萌DX 2021", R.drawable.maimaidx_2021),
            Version("舞萌DX 2022", R.drawable.maimaidx_2022),
            Version("舞萌DX 2023", R.drawable.maimaidx_2023),
            Version("舞萌DX 2024", R.drawable.maimaidx_2024),
            Version("舞萌DX 2025", R.drawable.maimaidx_2025),
            Version("舞萌DX 2026", R.drawable.maimaidx_2026),
        )
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
        }
        return true
    }
}
