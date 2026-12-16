package com.paperpig.maimaidata.ui

import android.content.Context
import android.os.Bundle
import android.text.format.Formatter
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentTransaction
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.paperpig.maimaidata.MaimaiDataApplication
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivityMainBinding
import com.paperpig.maimaidata.db.AppDataBase
import com.paperpig.maimaidata.model.AppUpdateModel
import com.paperpig.maimaidata.network.MaimaiDataRequests
import com.paperpig.maimaidata.repository.ChartRepository
import com.paperpig.maimaidata.repository.ChartStatsRepository
import com.paperpig.maimaidata.repository.SongDataRepository
import com.paperpig.maimaidata.repository.SongWithChartRepository
import com.paperpig.maimaidata.ui.rating.RatingFragment
import com.paperpig.maimaidata.ui.songlist.SongListFragment
import com.paperpig.maimaidata.utils.DownloadUtils
import com.paperpig.maimaidata.utils.GitHubUpdateManager
import com.paperpig.maimaidata.utils.JsonConvertToDb
import com.paperpig.maimaidata.utils.SpUtil
import com.paperpig.maimaidata.utils.setupEdgeToEdge
import com.paperpig.maimaidata.widgets.Settings
import io.reactivex.disposables.Disposable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    private lateinit var ratingFragment: RatingFragment
    private lateinit var songListFragment: SongListFragment
    private var updateDisposable: Disposable? = null
    private var appUpdateDisposable: Disposable? = null
    private var checkChartStatusDisposable: Disposable? = null
    private var isUpdateChecked = false
    private var isAppUpdateChecked = false
    private var downloadJob: Job? = null
    private var appliedThemeColor: String = ""
    private var currentTabId: Int = R.id.navDXSongList

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedThemeColor = Settings.getThemeColorScheme()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(
            topInsetView = binding.appBarLayout,
            bottomInsetView = binding.mainBottomNaviView
        )

        setSupportActionBar(binding.toolbarLayout.toolbar)

        checkChartStatus()

        queryMaxNotes()

        if (savedInstanceState != null) {
            currentTabId = savedInstanceState.getInt("CURRENT_TAB_ID", R.id.navDXSongList)
            supportActionBar?.title = savedInstanceState.getString("TOOLBAR_TITLE")

            supportFragmentManager.getFragment(
                savedInstanceState, SongListFragment.TAG
            )?.apply {
                songListFragment = this as SongListFragment
            }

            supportFragmentManager.getFragment(
                savedInstanceState, RatingFragment.TAG
            )?.apply {
                ratingFragment = this as RatingFragment
            }
        } else {
            showFragment(R.id.navDXSongList, animate = false)
        }

        setupBottomNavigation()
    }

    private fun setupBottomNavigation() {
        val navView = binding.mainBottomNaviView
        navView.setOnItemSelectedListener { item ->
            if (item.itemId == currentTabId) {
                return@setOnItemSelectedListener true
            }
            navView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            hideCurrentKeyboard()
            animateNavIcon(item.itemId)
            when (item.itemId) {
                R.id.navDXSongList -> {
                    showFragment(R.id.navDXSongList, animate = true)
                    true
                }

                R.id.navDxTarget -> {
                    showFragment(R.id.navDxTarget, animate = true)
                    true
                }

                else -> {
                    true
                }
            }
        }

        navView.setOnItemReselectedListener { item ->
            navView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            animateNavIcon(item.itemId)
        }
    }

    private fun animateNavIcon(itemId: Int) {
        val itemView = binding.mainBottomNaviView.findViewById<View>(itemId) ?: return
        val iconView =
            itemView.findViewById<View>(com.google.android.material.R.id.navigation_bar_item_icon_view)
                ?: itemView
        iconView.animate().cancel()
        iconView.scaleX = 0.86f
        iconView.scaleY = 0.86f
        iconView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .setInterpolator(OvershootInterpolator(2.0f))
            .start()
    }

    private fun hideCurrentKeyboard() {
        val focusView = currentFocus ?: binding.root
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(focusView.windowToken, 0)
        currentFocus?.clearFocus()
    }


    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("CURRENT_TAB_ID", currentTabId)
        outState.putString("TOOLBAR_TITLE", supportActionBar?.title.toString())
        if (::songListFragment.isInitialized) supportFragmentManager.putFragment(
            outState, SongListFragment.TAG, songListFragment
        )
        if (::ratingFragment.isInitialized) supportFragmentManager.putFragment(
            outState, RatingFragment.TAG, ratingFragment
        )
    }

    override fun onResume() {
        super.onResume()
        if (appliedThemeColor != Settings.getThemeColorScheme()) {
            recreate()
            return
        }
        if (!isUpdateChecked) {
            updateDisposable?.dispose()
            checkUpdate()
        }
        if (!isAppUpdateChecked && Settings.getAutoCheckUpdate()) {
            appUpdateDisposable?.dispose()
            checkAppUpdate()
        }
    }

    override fun onDestroy() {
        updateDisposable?.dispose()
        appUpdateDisposable?.dispose()
        checkChartStatusDisposable?.dispose()
        downloadJob?.cancel()
        super.onDestroy()
    }

    /**
     * check app release update from GitHub
     */
    private fun checkAppUpdate() {
        isAppUpdateChecked = true
        appUpdateDisposable = GitHubUpdateManager.checkUpdate(
            activity = this,
            manual = false
        )
    }

    /**
     * check song database update (2027 channel: data_version_5 / data_url_5)
     */
    private fun checkUpdate() {
        updateDisposable = MaimaiDataRequests.fetchUpdateInfo().subscribe({
            isUpdateChecked = true
            val remoteDataVersion = it.dataVersion5
            val remoteDataUrl = it.dataUrl5
            val needMigrateChannel = SpUtil.getDataSourceChannel() < 5
            if (!remoteDataVersion.isNullOrBlank()
                && !remoteDataUrl.isNullOrBlank()
                && (needMigrateChannel || SpUtil.getDataVersion() < remoteDataVersion)
            ) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(this@MainActivity.getString(R.string.maimai_data_data_update_title))
                    .setMessage(
                        String.format(
                            this@MainActivity.getString(R.string.maimai_data_data_update_info),
                            SpUtil.getDataVersion(),
                            remoteDataVersion
                        )
                    )
                    .setPositiveButton(R.string.maimai_data_update_download) { _, _ ->
                        startDataDownload(it)
                    }
                    .setNegativeButton(R.string.common_cancel, null)
                    .setCancelable(true)
                    .show()
            }
        }, {
            it.printStackTrace()
        })
    }

    /**
     * 查询最大notes数量
     */
    private fun queryMaxNotes() {
        ChartRepository.getInstance(AppDataBase.getInstance().chartDao()).getMaxNotes()
            .observe(this) {
                MaimaiDataApplication.instance.maxNotesStats = it
            }
    }

    /**
     * 检查水鱼谱面数据
     */
    private fun checkChartStatus() {
        //每五天更新数据
        val lastUpdateTime = SpUtil.getLastUpdateChartStats()
        val currentTime = System.currentTimeMillis()
        val fiveDaysMillis = 5 * 24 * 60 * 60 * 1000L
        if ((currentTime - lastUpdateTime) >= fiveDaysMillis) {
            checkChartStatusDisposable = MaimaiDataRequests.getChartStatus().subscribe(
                { t ->
                    lifecycleScope.launch {
                        val convertChatStats = JsonConvertToDb.convertChatStats(t)
                        val result = ChartStatsRepository.getInstance(
                            AppDataBase.getInstance().chartStatsDao()
                        ).replaceAllChartStats(convertChatStats)
                        if (result) {
                            SpUtil.saveLastUpdateChartStats(currentTime)
                        }
                    }
                }, {
                    it.printStackTrace()
                    Toast.makeText(this, "谱面状态数据下载失败", Toast.LENGTH_LONG).show()
                })
        }
    }

    private fun startDataDownload(appUpdateModel: AppUpdateModel) {
        val dataUrl = appUpdateModel.dataUrl5?.takeIf { it.isNotBlank() } ?: return
        val dataVersion = appUpdateModel.dataVersion5?.takeIf { it.isNotBlank() } ?: return
        val updateDialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.maimai_data_download_title))
            .setMessage(getString(R.string.maimai_data_start_download))
            .setCancelable(false)
            .create()

        downloadJob?.cancel()
        downloadJob = DownloadUtils.download(
            scope = lifecycleScope,
            url = dataUrl,
            targetFile = File(filesDir, "songdata.json"),
            callback = object : DownloadUtils.DownloadCallback {
                override fun onStart() = updateDialog.show()

                override fun onProgress(downloaded: Long, total: Long, progress: Int) {
                    val downloadedText = Formatter.formatShortFileSize(this@MainActivity, downloaded)
                    val text = if (total > 0L && progress >= 0) {
                        val totalText = Formatter.formatShortFileSize(this@MainActivity, total)
                        "$downloadedText / $totalText ($progress%)"
                    } else {
                        downloadedText
                    }
                    updateDialog.setMessage(text)
                }

                override suspend fun onSuccess(file: File) {
                    updateDialog.dismiss()
                    val data = SongDataRepository().getData(this@MainActivity)
                    check(data.isNotEmpty()) { "Parsed song data is empty" }
                    val updated = SongWithChartRepository.getInstance(
                        AppDataBase.getInstance().songWithChartDao()
                    ).updateDatabase(data)
                    check(updated) { "Failed to update local database" }
                    SpUtil.setDataVersion(dataVersion)
                    SpUtil.setDataSourceChannel(5)
                }

                override fun onCancel() {
                    if (!isFinishing && !isDestroyed) {
                        updateDialog.dismiss()
                    }
                }

                override fun onError(e: Exception) {
                    if (!isFinishing && !isDestroyed) {
                        updateDialog.dismiss()
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.maimai_data_download_error),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    private fun showFragment(tabId: Int, animate: Boolean = true) {
        currentTabId = tabId
        invalidateMenu()
        val ft = supportFragmentManager.beginTransaction()
        if (animate) {
            ft.setCustomAnimations(R.anim.nav_fade_in, R.anim.nav_fade_out)
        }
        hideAllFragment(ft)
        when (tabId) {

            R.id.navDxTarget -> {
                supportActionBar?.setTitle(R.string.dx_rating_correlation)
                if (!::ratingFragment.isInitialized) {
                    ratingFragment = RatingFragment.newInstance()
                    ft.add(R.id.fragment_content, ratingFragment, RatingFragment.TAG)
                } else {
                    ft.show(ratingFragment)
                }
            }

            R.id.navDXSongList -> {
                supportActionBar?.setTitle(R.string.dx_song_list)
                if (!::songListFragment.isInitialized) {
                    songListFragment = SongListFragment.newInstance()
                    ft.add(R.id.fragment_content, songListFragment, SongListFragment.TAG)
                } else {
                    ft.show(songListFragment)
                }

            }
        }
        ft.commit()
    }

    private fun hideAllFragment(ft: FragmentTransaction) {
        ft.apply {
            if (::ratingFragment.isInitialized) {
                hide(ratingFragment)
            }
            if (::songListFragment.isInitialized) {
                hide(songListFragment)
            }
        }
    }
}