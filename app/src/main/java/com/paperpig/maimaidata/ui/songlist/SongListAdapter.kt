package com.paperpig.maimaidata.ui.songlist

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ItemNormalSongBinding
import com.paperpig.maimaidata.databinding.ItemUtageSongBinding
import com.paperpig.maimaidata.db.entity.SongWithChartsEntity
import com.paperpig.maimaidata.network.MaimaiDataClient
import com.paperpig.maimaidata.ui.songdetail.SongDetailActivity
import com.paperpig.maimaidata.utils.Constants
import com.paperpig.maimaidata.utils.toDp

class SongListAdapter : RecyclerView.Adapter<ViewHolder>() {
    companion object {
        const val TYPE_NORMAL = 0
        const val TYPE_UTAGE = 1
    }

    private var list = listOf<SongWithChartsEntity>()

    inner class NormalViewHolder(binding: ItemNormalSongBinding) :
        ViewHolder(binding.root) {
        val cardContainer: View = binding.cardContainer
        val genreIndicator: View = binding.genreIndicator
        val songJacket: ImageView = binding.songJacket
        val songTitle: TextView = binding.songTitle
        val songArtist: TextView = binding.songArtist
        val songGenre: TextView = binding.songGenre
        val songNewBadge: TextView = binding.songNewBadge
        val difficultyBasic: TextView = binding.levelBasic
        val difficultyAdvanced: TextView = binding.levelAdvanced
        val difficultyExpert: TextView = binding.levelExpert
        val difficultyMaster: TextView = binding.levelMaster
        val difficultyRemaster: TextView = binding.levelRemaster
        val songType: ImageView = binding.songType
    }

    inner class UtageViewHolder(binding: ItemUtageSongBinding) :
        ViewHolder(binding.root) {
        val cardContainer: View = binding.cardContainer
        val genreIndicator: View = binding.genreIndicator
        val songJacket: ImageView = binding.songJacket
        val songTitle: TextView = binding.songTitle
        val songArtist: TextView = binding.songArtist
        val songGenre: TextView = binding.songGenre
        val songNewBadge: TextView = binding.songNewBadge
        val songUtageKanji: TextView = binding.songUtageKanji
        val songLevelUtage: TextView = binding.songLevelUtage
        val songComment: TextView = binding.songComment
        val songUtagePartyMark: ImageView = binding.songUtagePartyMark
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return if (viewType == TYPE_NORMAL) {
            NormalViewHolder(
                ItemNormalSongBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )
        } else {
            UtageViewHolder(
                ItemUtageSongBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )
        }
    }

    override fun getItemCount(): Int = list.size

    override fun getItemViewType(position: Int): Int {
        return if (list[position].songData.genre == Constants.GENRE_UTAGE) TYPE_UTAGE else TYPE_NORMAL
    }

    private fun applyGenreBadgeStyle(textView: TextView, colorInt: Int) {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999.toDp()
            setColor(ColorUtils.setAlphaComponent(colorInt, 36))
        }
        textView.background = bg
        textView.setTextColor(colorInt)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val songData = list[position].songData
        val charts = list[position].charts
        val context = holder.itemView.context
        val genreColor = ContextCompat.getColor(context, songData.bgColor)

        val clickTarget = when (holder) {
            is NormalViewHolder -> holder.cardContainer
            is UtageViewHolder -> holder.cardContainer
            else -> holder.itemView
        }
        clickTarget.setOnClickListener {
            SongDetailActivity.actionStart(context, list[position])
        }
        clickTarget.setOnLongClickListener {
            val mClipData = ClipData.newPlainText("copyText", songData.title)
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(
                mClipData
            )
            Toast.makeText(context, R.string.copy_song_name_success, Toast.LENGTH_SHORT).show()
            true
        }

        if (holder is NormalViewHolder) {
            holder.genreIndicator.setBackgroundColor(genreColor)
            holder.songGenre.text = songData.genre
            applyGenreBadgeStyle(holder.songGenre, genreColor)
            holder.songNewBadge.visibility =
                if (songData.isLatestUpdate) View.VISIBLE else View.GONE

            Glide.with(context)
                .load(MaimaiDataClient.IMAGE_BASE_URL + songData.imageUrl)
                .placeholder(R.drawable.mmd_song_jacket_placeholder)
                .transition(DrawableTransitionOptions.withCrossFade())
                .into(holder.songJacket)

            holder.songTitle.text = songData.title
            holder.songArtist.text = songData.artist
            holder.difficultyBasic.text = charts.getOrNull(0)?.ds?.toString() ?: ""
            holder.difficultyAdvanced.text = charts.getOrNull(1)?.ds?.toString() ?: ""
            holder.difficultyExpert.text = charts.getOrNull(2)?.ds?.toString() ?: ""
            holder.difficultyMaster.text = charts.getOrNull(3)?.ds?.toString() ?: ""
            if (charts.size >= 5) {
                holder.difficultyRemaster.visibility = View.VISIBLE
                holder.difficultyRemaster.text = charts[4].ds.toString()
            } else {
                holder.difficultyRemaster.visibility = View.INVISIBLE
                holder.difficultyRemaster.text = ""
            }

            if (songData.type == Constants.CHART_TYPE_DX) {
                holder.songType.setImageResource(R.drawable.ic_deluxe)
            } else {
                holder.songType.setImageResource(R.drawable.ic_standard)
            }
        } else if (holder is UtageViewHolder) {
            holder.genreIndicator.setBackgroundColor(genreColor)
            holder.songGenre.text = songData.genre
            applyGenreBadgeStyle(holder.songGenre, genreColor)
            holder.songNewBadge.visibility =
                if (songData.isLatestUpdate) View.VISIBLE else View.GONE

            Glide.with(context)
                .load(MaimaiDataClient.IMAGE_BASE_URL + songData.imageUrl)
                .placeholder(R.drawable.mmd_song_jacket_placeholder)
                .transition(DrawableTransitionOptions.withCrossFade())
                .into(holder.songJacket)

            holder.songTitle.text = songData.title
            holder.songArtist.text = songData.artist
            holder.songLevelUtage.text = charts.getOrNull(0)?.level ?: ""
            holder.songUtageKanji.text = songData.kanji ?: ""
            holder.songComment.text = songData.comment ?: ""
            holder.songUtagePartyMark.visibility =
                if (songData.buddy != null) View.VISIBLE else View.GONE
        }
    }

    fun setData(list: List<SongWithChartsEntity>) {
        this.list = list
        notifyDataSetChanged()
    }
}
