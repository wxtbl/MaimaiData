package com.paperpig.maimaidata.ui.songdetail

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.SharedElementCallback
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.chip.Chip
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivitySongDetailBinding
import com.paperpig.maimaidata.db.AppDataBase
import com.paperpig.maimaidata.db.entity.RecordEntity
import com.paperpig.maimaidata.db.entity.SongWithChartsEntity
import com.paperpig.maimaidata.network.MaimaiDataClient
import com.paperpig.maimaidata.repository.AliasRepository
import com.paperpig.maimaidata.repository.RecordRepository
import com.paperpig.maimaidata.utils.Constants
import com.paperpig.maimaidata.utils.SpUtil
import com.paperpig.maimaidata.utils.TtsManager
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.utils.setCopyOnLongClick
import com.paperpig.maimaidata.utils.setShrinkOnTouch
import com.paperpig.maimaidata.utils.setupEdgeToEdge
import com.paperpig.maimaidata.utils.toDp
import com.paperpig.maimaidata.widgets.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SongDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySongDetailBinding
    private lateinit var data: SongWithChartsEntity
    private var isReturningFromCoverPreview = false
    private val restoreCoverOverlaysRunnable = Runnable {
        if (!isFinishing && !isDestroyed && ::binding.isInitialized) {
            if (binding.songType.alpha < 1f) {
                binding.songType.animate().alpha(1f).setDuration(140L).start()
            }
            if (binding.ttsPlayButton.alpha < 1f) {
                binding.ttsPlayButton.animate().alpha(1f).setDuration(140L).start()
            }
        }
    }

    // 异步准备曲名语音，统一处理解码或播放失败
    private val mediaPlayer = MediaPlayer().apply {
        setOnPreparedListener {
            it.start()
            updateTtsState(TtsState.PLAYING)
        }
        setOnCompletionListener { updateTtsState(TtsState.IDLE) }
        setOnErrorListener { player, what, extra ->
            Log.e("TTS", "Audio playback failed: $what, $extra")
            player.reset()
            showTtsError()
            true
        }
    }
    private var ttsJob: Job? = null
    private var ttsAnimator: ObjectAnimator? = null
    private var ttsState = TtsState.IDLE
    private var ttsReadingPopup: PopupWindow? = null

    private enum class TtsState { IDLE, LOADING, PLAYING }

    companion object {
        const val EXTRA_DATA_KEY = "data"

        fun actionStart(context: Context, songWithChartsEntity: SongWithChartsEntity) {
            val intent = Intent(context, SongDetailActivity::class.java).apply {
                putExtra(EXTRA_DATA_KEY, songWithChartsEntity)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        window.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS)
        super.onCreate(savedInstanceState)
        binding = ActivitySongDetailBinding.inflate(layoutInflater)

        setExitSharedElementCallback(object : SharedElementCallback() {
            override fun onSharedElementEnd(
                sharedElementNames: MutableList<String>?,
                sharedElements: MutableList<View>?,
                sharedElementSnapshots: MutableList<View>?
            ) {
                super.onSharedElementEnd(sharedElementNames, sharedElements, sharedElementSnapshots)
                if (isReturningFromCoverPreview) {
                    isReturningFromCoverPreview = false
                    binding.songType.removeCallbacks(restoreCoverOverlaysRunnable)
                    binding.songType.animate().cancel()
                    binding.ttsPlayButton.animate().cancel()
                    binding.songType.animate().alpha(1f).setDuration(140L).start()
                    binding.ttsPlayButton.animate().alpha(1f).setDuration(140L).start()
                }
            }
        })

        with(binding) {
            setContentView(root)
            setupEdgeToEdge(topInsetView = appbarLayout, bottomInsetView = viewPager)

            setSupportActionBar(toolbar)
            supportActionBar?.apply {
                setDisplayHomeAsUpEnabled(true)
                setDisplayShowHomeEnabled(true)
                setDisplayShowTitleEnabled(false)
            }

            data = intent.getParcelableExtra<SongWithChartsEntity>(EXTRA_DATA_KEY)!!
            val songData = data.songData
            val genreColor = ContextCompat.getColor(this@SongDetailActivity, songData.bgColor)

            // Genre accent bar & badge pill
            genreAccentBar.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999.toDp()
                setColor(genreColor)
            }
            songGenre.apply {
                text = songData.genre
                setTextColor(genreColor)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999.toDp()
                    setColor(ColorUtils.setAlphaComponent(genreColor, 36))
                }
            }

            val unselectedTabColor = getThemeColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant
            )
            tabLayout.apply {
                setSelectedTabIndicatorColor(genreColor)
                setTabTextColors(unselectedTabColor, genreColor)
                tabRippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(genreColor, 36))
            }

            Glide.with(this@SongDetailActivity)
                .load(MaimaiDataClient.IMAGE_BASE_URL + songData.imageUrl)
                .placeholder(R.drawable.mmd_song_jacket_placeholder)
                .into(songJacket)

            // Song metadata
            songTitle.apply {
                text = songData.title
                setShrinkOnTouch()
                setCopyOnLongClick(songData.title)
            }

            songIdText.apply {
                text = songData.id.toString()
                setShrinkOnTouch()
                setCopyOnLongClick(songData.id.toString())
            }

            songArtist.text = songData.artist
            songBpm.text = songData.bpm.toString()
            Glide.with(this@SongDetailActivity).apply {
                if (songData.type == Constants.CHART_TYPE_DX) {
                    load(R.drawable.ic_deluxe).into(binding.songType)
                } else {
                    load(R.drawable.ic_standard).into(binding.songType)
                }
            }
            setVersionImage(songAddVersion, songData.version)
            setCnVersionImage(songAddCnVersion, songData.from)

            // 曲名朗读按钮：优先使用数据源精校的 reading 读音，空白时回退到标题
            ttsPlayButton.setOnClickListener {
                if (ttsState == TtsState.IDLE) {
                    playTTS(songData.reading.ifBlank { songData.title })
                } else {
                    stopTts()
                }
            }

            // Favorite toggle button (MD3 IconButton)
            fun updateFavoriteUi(isFavor: Boolean) {
                favButton.setIconResource(
                    if (isFavor) R.drawable.ic_md3_favorite_24
                    else R.drawable.ic_md3_favorite_border_24
                )
                val tintColor = if (isFavor) {
                    ContextCompat.getColor(this@SongDetailActivity, R.color.maimai)
                } else {
                    getThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
                }
                favButton.iconTint = ColorStateList.valueOf(tintColor)
            }

            updateFavoriteUi(SpUtil.isFavorite(songData.id.toString()))
            favButton.setOnClickListener {
                val next = !SpUtil.isFavorite(songData.id.toString())
                SpUtil.setFavorite(songData.id.toString(), next)
                updateFavoriteUi(next)
            }

            // Song alias chips
            if (Settings.getEnableShowAlias()) {
                AliasRepository.getInstance(AppDataBase.getInstance().aliasDao())
                    .getAliasListBySongId(songData.id).observe(this@SongDetailActivity) { aliases ->
                        songAliasChipGroup.removeAllViews()
                        if (aliases.isNotEmpty()) {
                            aliasContainer.visibility = View.VISIBLE
                            val surfaceHigh = getThemeColor(
                                com.google.android.material.R.attr.colorSurfaceContainerHigh
                            )
                            val onSurface = getThemeColor(
                                com.google.android.material.R.attr.colorOnSurface
                            )
                            aliases.forEach { item ->
                                val chip = Chip(this@SongDetailActivity).apply {
                                    text = item.alias
                                    isCheckable = false
                                    isClickable = true
                                    chipMinHeight = 30.toDp()
                                    setEnsureMinTouchTargetSize(false)
                                    chipCornerRadius = 10.toDp()
                                    chipStrokeWidth = 0f
                                    chipBackgroundColor = ColorStateList.valueOf(surfaceHigh)
                                    setTextColor(onSurface)
                                    textSize = 12f
                                    setShrinkOnTouch()
                                    setCopyOnLongClick(item.alias)
                                }
                                songAliasChipGroup.addView(chip)
                            }
                        } else {
                            aliasContainer.visibility = View.GONE
                        }
                    }
            } else {
                aliasContainer.visibility = View.GONE
            }

            // Full-screen jacket preview
            songJacket.setOnClickListener {
                dismissTtsReadingPopup()
                isReturningFromCoverPreview = false
                binding.songType.removeCallbacks(restoreCoverOverlaysRunnable)
                binding.songType.animate().cancel()
                binding.ttsPlayButton.animate().cancel()
                binding.songType.alpha = 0f
                binding.ttsPlayButton.alpha = 0f

                val options: ActivityOptions = ActivityOptions
                    .makeSceneTransitionAnimation(
                        this@SongDetailActivity,
                        binding.songJacket,
                        "shared_image"
                    )
                PinchImageActivity.actionStart(
                    this@SongDetailActivity,
                    MaimaiDataClient.IMAGE_BASE_URL + songData.imageUrl,
                    songData.id.toString(),
                    options.toBundle()
                )
            }

            // Load personal play records
            RecordRepository.getInstance(AppDataBase.getInstance().recordDao())
                .getRecordsBySongId(songData.id).observe(this@SongDetailActivity) {
                    setupFragments(it)
                }
        }
    }

    private fun setupFragments(recordList: List<RecordEntity>) {
        val list = ArrayList<Fragment>()

        (1..data.charts.size).forEach { i ->
            val position = data.charts.size - i
            list.add(SongLevelFragment.newInstance(data, position, recordList.find {
                it.songId == data.songData.id && it.levelIndex == position
            }))
        }

        binding.viewPager.adapter = LevelDataFragmentAdapter(
            supportFragmentManager,
            FragmentPagerAdapter.BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT,
            list
        )
        binding.tabLayout.setupWithViewPager(binding.viewPager)
    }

    class LevelDataFragmentAdapter(
        fragmentManager: FragmentManager,
        behavior: Int,
        private val list: List<Fragment>
    ) : FragmentPagerAdapter(fragmentManager, behavior) {

        override fun getItem(position: Int): Fragment = list[position]

        override fun getCount(): Int = list.size

        override fun getPageTitle(position: Int): CharSequence {
            return when (count) {
                1 -> arrayOf("宴会場")[position]
                2 -> arrayOf("1p", "2p")[position]
                4 -> arrayOf("MAS", "EXP", "ADV", "BAS")[position]
                else -> arrayOf("Re:MAS", "MAS", "EXP", "ADV", "BAS")[position]
            }
        }
    }

    override fun onActivityReenter(resultCode: Int, data: Intent?) {
        super.onActivityReenter(resultCode, data)
        isReturningFromCoverPreview = true
        if (::binding.isInitialized) {
            binding.songType.removeCallbacks(restoreCoverOverlaysRunnable)
            binding.songType.animate().cancel()
            binding.ttsPlayButton.animate().cancel()
            binding.songType.alpha = 0f
            binding.ttsPlayButton.alpha = 0f
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized && (binding.songType.alpha < 1f || binding.ttsPlayButton.alpha < 1f)) {
            binding.songType.removeCallbacks(restoreCoverOverlaysRunnable)
            if (isReturningFromCoverPreview) {
                binding.songType.postDelayed(restoreCoverOverlaysRunnable, 360L)
            } else {
                binding.songType.animate().alpha(1f).setDuration(120L).start()
                binding.ttsPlayButton.animate().alpha(1f).setDuration(120L).start()
            }
        }
    }

    private fun playTTS(content: String) {
        if (content.isBlank()) return
        showTtsReadingPopup(content)
        ttsJob?.cancel()
        mediaPlayer.reset()
        updateTtsState(TtsState.LOADING)
        ttsJob = lifecycleScope.launch {
            try {
                val transTTSFilePath = TtsManager.transTTS(content)
                mediaPlayer.setDataSource(transTTSFilePath)
                mediaPlayer.prepareAsync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TTS", "Failed to play song title", e)
                mediaPlayer.reset()
                showTtsError()
            }
        }
    }

    private fun showTtsError() {
        updateTtsState(TtsState.IDLE)
        Toast.makeText(this, R.string.tts_play_failed, Toast.LENGTH_SHORT).show()
    }

    private fun updateTtsState(state: TtsState) {
        ttsState = state
        ttsAnimator?.cancel()
        ttsAnimator = null
        (binding.ttsPlayButton.drawable as? Animatable)?.stop()
        binding.ttsPlayButton.apply {
            val icon = when (state) {
                TtsState.IDLE -> R.drawable.mmd_ic_tts_play
                TtsState.LOADING -> R.drawable.mmd_ic_tts_loading
                TtsState.PLAYING -> R.drawable.mmd_ic_tts_playing
            }
            setImageResource(icon)
            contentDescription = getString(
                when (state) {
                    TtsState.IDLE -> R.string.play_title
                    TtsState.LOADING -> R.string.tts_loading
                    TtsState.PLAYING -> R.string.tts_stop
                }
            )
            ttsAnimator = when (state) {
                TtsState.IDLE -> null
                TtsState.LOADING -> ObjectAnimator.ofInt(drawable, "level", 0, 10000).apply {
                    duration = 1000
                    interpolator = LinearInterpolator()
                    repeatCount = ValueAnimator.INFINITE
                }
                TtsState.PLAYING -> null
            }
            ttsAnimator?.start()
            (drawable as? Animatable)?.start()
        }
    }

    private fun showTtsReadingPopup(content: String) {
        dismissTtsReadingPopup()
        val popupView = layoutInflater.inflate(R.layout.popup_tts_reading, null) as TextView
        popupView.text = getString(R.string.tts_reading_content, content)
        popupView.setCopyOnLongClick(content)

        val popup = PopupWindow(
            popupView,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 6.toDp()
            setOnDismissListener {
                if (ttsReadingPopup === this) {
                    ttsReadingPopup = null
                }
            }
        }
        popupView.setOnClickListener { popup.dismiss() }
        ttsReadingPopup = popup

        binding.songJacket.post {
            if (!isFinishing && !isDestroyed && binding.songJacket.isAttachedToWindow && ttsReadingPopup === popup) {
                popup.showAsDropDown(binding.songJacket, 0, 6.toDp().toInt())
            }
        }
    }

    private fun dismissTtsReadingPopup() {
        ttsReadingPopup?.dismiss()
        ttsReadingPopup = null
    }

    private fun stopTts() {
        ttsJob?.cancel()
        mediaPlayer.reset()
        dismissTtsReadingPopup()
        if (::binding.isInitialized) {
            updateTtsState(TtsState.IDLE)
        } else {
            ttsState = TtsState.IDLE
        }
    }

    override fun onStop() {
        stopTts()
        super.onStop()
    }

    override fun onDestroy() {
        dismissTtsReadingPopup()
        ttsAnimator?.cancel()
        ttsJob?.cancel()
        mediaPlayer.release()
        if (::binding.isInitialized) {
            binding.songType.removeCallbacks(restoreCoverOverlaysRunnable)
        }
        super.onDestroy()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
        }
        return true
    }

    private fun setVersionImage(view: ImageView, addVersion: String) {
        @DrawableRes var versionDrawable = 0
        with(addVersion) {
            when {
                startsWith("100") -> versionDrawable = R.drawable.maimai
                startsWith("110") -> versionDrawable = R.drawable.maimai_plus
                startsWith("120") -> versionDrawable = R.drawable.maimai_green
                startsWith("130") -> versionDrawable = R.drawable.maimai_green_plus
                startsWith("140") -> versionDrawable = R.drawable.maimai_orange
                startsWith("150") -> versionDrawable = R.drawable.maimai_orange_plus
                startsWith("160") -> versionDrawable = R.drawable.maimai_pink
                startsWith("170") -> versionDrawable = R.drawable.maimai_pink_plus
                startsWith("180") -> versionDrawable = R.drawable.maimai_murasaki
                startsWith("185") -> versionDrawable = R.drawable.maimai_murasaki_plus
                startsWith("190") -> versionDrawable = R.drawable.maimai_milk
                startsWith("195") -> versionDrawable = R.drawable.maimai_milk_plus
                startsWith("199") -> versionDrawable = R.drawable.maimai_finale
                startsWith("200") -> versionDrawable = R.drawable.maimaidx
                startsWith("205") -> versionDrawable = R.drawable.maimaidx_plus
                startsWith("210") -> versionDrawable = R.drawable.maimaidx_splash
                startsWith("215") -> versionDrawable = R.drawable.maimaidx_splash_plus
                startsWith("220") -> versionDrawable = R.drawable.maimaidx_universe
                startsWith("225") -> versionDrawable = R.drawable.maimaidx_universe_plus
                startsWith("230") -> versionDrawable = R.drawable.maimaidx_festival
                startsWith("235") -> versionDrawable = R.drawable.maimaidx_festival_plus
                startsWith("240") -> versionDrawable = R.drawable.maimaidx_buddies
                startsWith("245") -> versionDrawable = R.drawable.maimaidx_buddies_plus
                startsWith("250") -> versionDrawable = R.drawable.maimaidx_prism
                startsWith("255") -> versionDrawable = R.drawable.maimaidx_prism_plus
                startsWith("260") -> versionDrawable = R.drawable.maimaidx_circle
                startsWith("265") -> versionDrawable = R.drawable.maimaidx_circle_plus
                startsWith("270") -> versionDrawable = R.drawable.maimaidx_magical
            }
        }
        Glide.with(view.context)
            .load(versionDrawable)
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(view)
    }

    private fun setCnVersionImage(view: ImageView, addVersion: String) {
        @DrawableRes var versionDrawable = 0
        with(addVersion) {
            when {
                equals("舞萌DX") -> versionDrawable = R.drawable.maimaidx_cn
                equals("舞萌DX 2021") -> versionDrawable = R.drawable.maimaidx_2021
                equals("舞萌DX 2022") -> versionDrawable = R.drawable.maimaidx_2022
                equals("舞萌DX 2023") -> versionDrawable = R.drawable.maimaidx_2023
                equals("舞萌DX 2024") -> versionDrawable = R.drawable.maimaidx_2024
                equals("舞萌DX 2025") -> versionDrawable = R.drawable.maimaidx_2025
                equals("舞萌DX 2026") -> versionDrawable = R.drawable.maimaidx_2026
                equals("舞萌DX 2027") -> versionDrawable = R.drawable.maimaidx_2027
            }
        }
        Glide.with(view.context)
            .load(versionDrawable)
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(view)
    }
}
