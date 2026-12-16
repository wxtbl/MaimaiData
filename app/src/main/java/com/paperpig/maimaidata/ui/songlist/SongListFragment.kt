package com.paperpig.maimaidata.ui.songlist

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.recyclerview.widget.LinearLayoutManager
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.FragmentSongListBinding
import com.paperpig.maimaidata.db.AppDataBase
import com.paperpig.maimaidata.db.entity.SongWithChartsEntity
import com.paperpig.maimaidata.repository.SongWithChartRepository
import com.paperpig.maimaidata.ui.BaseFragment
import com.paperpig.maimaidata.utils.Constants
import com.paperpig.maimaidata.utils.SpUtil
import com.paperpig.maimaidata.utils.toDp
import com.paperpig.maimaidata.widgets.SearchLayout
import com.paperpig.maimaidata.widgets.Settings
import me.zhanghai.android.fastscroll.FastScrollerBuilder

class SongListFragment : BaseFragment<FragmentSongListBinding>() {
    private lateinit var binding: FragmentSongListBinding
    private lateinit var songAdapter: SongListAdapter

    private var isShowingSearchLayout = false
    private val decelerateInterpolator = DecelerateInterpolator()

    private var isPrioritizeNewSongs: Boolean? = null
    private var lastToggleTime = 0L
    private var baseSongList: List<SongWithChartsEntity> = emptyList()
    private var activeSearchLiveData: LiveData<List<SongWithChartsEntity>>? = null
    private var activeSearchObserver: Observer<List<SongWithChartsEntity>>? = null

    private val searchBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            val panel = binding.searchLayout
            panel.animate().cancel()
            panel.pivotX = if (backEvent.swipeEdge == BackEventCompat.EDGE_LEFT) {
                panel.width * 0.85f
            } else {
                panel.width * 0.15f
            }
            panel.pivotY = panel.height * 0.5f
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            val panel = binding.searchLayout
            val eased = decelerateInterpolator.getInterpolation(backEvent.progress.coerceIn(0f, 1f))
            val scale = 1f - 0.08f * eased
            panel.scaleX = scale
            panel.scaleY = scale
            panel.alpha = 1f - 0.35f * eased
            val shiftX = 24.toDp() * eased
            panel.translationX =
                if (backEvent.swipeEdge == BackEventCompat.EDGE_LEFT) shiftX else -shiftX
            panel.translationY = 12.toDp() * eased
        }

        override fun handleOnBackCancelled() {
            binding.searchLayout.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(200)
                .setInterpolator(decelerateInterpolator)
                .start()
        }

        override fun handleOnBackPressed() {
            if (isShowingSearchLayout) {
                showOrHideSearchBar()
            }
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = SongListFragment()

        const val TAG = "SongListFragment"
    }

    override fun getViewBinding(container: ViewGroup?): FragmentSongListBinding {
        binding = FragmentSongListBinding.inflate(layoutInflater, container, false)
        return binding
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        isShowingSearchLayout = binding.searchLayout.isVisible
        syncBackCallbackState()

        FastScrollerBuilder(binding.songListRecyclerView).build()
        binding.songListRecyclerView.apply {
            songAdapter = SongListAdapter()
            adapter = songAdapter
            layoutManager = LinearLayoutManager(context)
        }

        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onPrepareMenu(menu: Menu) {
                val visible = !isHidden
                menu.findItem(R.id.prioritize_new_songs)?.apply {
                    isVisible = visible && !isShowingSearchLayout
                    if (isPrioritizeNewSongsEnabled()) {
                        setIcon(R.drawable.ic_new_songs_priority_on)
                        setTitle(R.string.prioritize_new_songs_on)
                    } else {
                        setIcon(R.drawable.ic_new_songs_priority_off)
                        setTitle(R.string.prioritize_new_songs_off)
                    }
                }
                menu.findItem(R.id.search)?.apply {
                    isVisible = visible
                    setIcon(
                        if (isShowingSearchLayout) R.drawable.ic_md3_close_24 else R.drawable.ic_md3_search_24
                    )
                }
            }

            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.main_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                when (menuItem.itemId) {
                    R.id.prioritize_new_songs -> {
                        togglePrioritizeNewSongs()
                        return true
                    }

                    R.id.search -> {
                        showOrHideSearchBar()
                        hideKeyboard(view)
                        return true
                    }
                }
                return false
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, searchBackCallback)
        loadData()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        syncBackCallbackState()
    }

    private fun syncBackCallbackState() {
        searchBackCallback.isEnabled = !isHidden && isShowingSearchLayout
    }

    private fun isPrioritizeNewSongsEnabled(): Boolean {
        return isPrioritizeNewSongs
            ?: SpUtil.isPrioritizeNewSongs().also { isPrioritizeNewSongs = it }
    }

    private fun togglePrioritizeNewSongs() {
        val now = System.currentTimeMillis()
        if (now - lastToggleTime < 250L) return
        lastToggleTime = now

        binding.songListRecyclerView.stopScroll()
        binding.root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        val nextState = !isPrioritizeNewSongsEnabled()
        isPrioritizeNewSongs = nextState
        SpUtil.setPrioritizeNewSongs(nextState)

        fadeRefreshSongList(scrollToTop = true)
        requireActivity().invalidateMenu()
        animateToolbarItem(R.id.prioritize_new_songs)
        Toast.makeText(
            requireContext(),
            if (nextState) R.string.prioritize_new_songs_on else R.string.prioritize_new_songs_off,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun animateToolbarItem(itemId: Int) {
        binding.root.postOnAnimation {
            activity?.findViewById<View>(itemId)?.apply {
                animate().cancel()
                alpha = 0.35f
                animate()
                    .alpha(1f)
                    .setDuration(180L)
                    .start()
            }
        }
    }

    private fun fadeRefreshSongList(scrollToTop: Boolean) {
        val recyclerView = binding.songListRecyclerView
        recyclerView.animate().cancel()
        recyclerView.animate()
            .alpha(0f)
            .setDuration(120L)
            .withEndAction {
                if (!isAdded || !recyclerView.isAttachedToWindow) {
                    recyclerView.alpha = 1f
                    return@withEndAction
                }
                applySongList(scrollToTop = scrollToTop)
                recyclerView.animate()
                    .alpha(1f)
                    .setDuration(160L)
                    .start()
            }
            .start()
    }

    private fun updateSongList(
        songs: List<SongWithChartsEntity>,
        scrollToTop: Boolean = false
    ) {
        baseSongList = songs
        applySongList(scrollToTop = scrollToTop)
    }

    private fun applySongList(scrollToTop: Boolean = false) {
        val displayList = if (isPrioritizeNewSongsEnabled()) {
            // 优先展示本次国服最新更新曲目，其次为现行国服新曲，再保持原降序排列
            baseSongList.sortedWith(
                compareByDescending<SongWithChartsEntity> { it.songData.isLatestUpdate }
                    .thenByDescending { it.songData.isNew }
            )
        } else {
            baseSongList
        }
        songAdapter.setData(displayList)
        if (scrollToTop && displayList.isNotEmpty()) {
            binding.songListRecyclerView.scrollToPosition(0)
        }
    }

    fun loadData() {
        SongWithChartRepository.getInstance(AppDataBase.getInstance().songWithChartDao())
            .getAllSongWithCharts().observe(viewLifecycleOwner) { allSongs ->
                if (activeSearchLiveData == null) {
                    updateSongList(
                        allSongs.filterNot { it.songData.genre == Constants.GENRE_UTAGE }
                    )
                }

                binding.searchLayout.setOnSearchResultListener(allSongs, object :
                    SearchLayout.OnSearchListener {
                    override fun onSearch(
                        searchText: String,
                        genreList: List<String>,
                        versionList: List<String>,
                        selectLevel: String?,
                        sequencing: String?,
                        ds: Double?,
                        isFavor: Boolean
                    ) {
                        val repository = SongWithChartRepository.getInstance(
                            AppDataBase.getInstance().songWithChartDao()
                        )
                        activeSearchObserver?.let { observer ->
                            activeSearchLiveData?.removeObserver(observer)
                        }
                        val query = repository.searchSongsWithCharts(
                            searchText,
                            genreList,
                            versionList,
                            selectLevel,
                            sequencing,
                            ds,
                            isFavor,
                            Settings.getEnableAliasSearch(),
                            Settings.getEnableCharterSearch(),
                            true
                        )
                        val observer = Observer<List<SongWithChartsEntity>> { results ->
                            updateSongList(results, scrollToTop = true)
                            if (isShowingSearchLayout) {
                                showOrHideSearchBar()
                            }
                            hideKeyboard(view)
                        }
                        activeSearchLiveData = query
                        activeSearchObserver = observer
                        query.observe(viewLifecycleOwner, observer)
                    }
                })
            }
    }

    private fun showOrHideSearchBar() {
        binding.root.requestFocus()
        val panel = binding.searchLayout
        panel.animate().cancel()
        if (!isShowingSearchLayout) {
            panel.visibility = View.VISIBLE
            panel.scaleX = 1f
            panel.scaleY = 1f
            panel.translationX = 0f
            panel.alpha = 0f
            panel.translationY = -36f
            panel.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220)
                .setInterpolator(decelerateInterpolator)
                .start()
        } else {
            panel.animate()
                .alpha(0f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .translationY(-20f)
                .setDuration(180)
                .setInterpolator(decelerateInterpolator)
                .withEndAction {
                    panel.visibility = View.GONE
                    panel.scaleX = 1f
                    panel.scaleY = 1f
                    panel.translationX = 0f
                    panel.translationY = 0f
                    panel.alpha = 1f
                }
                .start()
        }
        isShowingSearchLayout = !isShowingSearchLayout
        syncBackCallbackState()
        requireActivity().invalidateMenu()
    }
}
