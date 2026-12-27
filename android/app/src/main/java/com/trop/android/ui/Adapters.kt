package com.trop.android.ui

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.trop.android.R
import com.trop.android.data.HomeItem
import com.trop.android.data.HomeSection
import com.trop.android.data.LyricLine
import com.trop.android.data.Song

class SongAdapter(
    private val onClick: (Song, Int) -> Unit,
    private val onMoreClick: ((Song, View) -> Unit)? = null
) : RecyclerView.Adapter<SongAdapter.Holder>() {

    private val items = mutableListOf<Song>()

    fun submitList(newItems: List<Song>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = items[position]
        holder.title.text = song.title
        val downloadedMark = if (song.isDownloaded) " • ↓" else ""
        holder.subtitle.text = "${song.artist}$downloadedMark"
        Glide.with(holder.art.context)
            .load(song.thumbnailUrl)
            .placeholder(R.drawable.ic_music_note)
            .error(R.drawable.ic_music_note)
            .into(holder.art)

        holder.itemView.setOnClickListener { onClick(song, position) }
        if (onMoreClick != null) {
            holder.more.visibility = View.VISIBLE
            holder.more.setOnClickListener { onMoreClick.invoke(song, holder.more) }
        } else {
            holder.more.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val art: ImageView = view.findViewById(R.id.songArt)
        val title: TextView = view.findViewById(R.id.songTitle)
        val subtitle: TextView = view.findViewById(R.id.songSubtitle)
        val more: ImageButton = view.findViewById(R.id.btnMore)
    }
}

class HomeItemAdapter(
    private val onItemClick: (HomeItem) -> Unit
) : RecyclerView.Adapter<HomeItemAdapter.Holder>() {

    private val items = mutableListOf<HomeItem>()

    fun submitList(newItems: List<HomeItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        when (item) {
            is HomeItem.SongItem -> {
                holder.title.text = item.song.title
                holder.subtitle.text = item.song.artist
                Glide.with(holder.art.context)
                    .load(item.song.thumbnailUrl)
                    .placeholder(R.drawable.ic_music_note)
                    .into(holder.art)
            }
            is HomeItem.CollectionItem -> {
                holder.title.text = item.collection.title
                holder.subtitle.text = item.collection.subtitle
                Glide.with(holder.art.context)
                    .load(item.collection.thumbnailUrl)
                    .placeholder(R.drawable.ic_music_note)
                    .into(holder.art)
            }
        }
        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val art: ImageView = view.findViewById(R.id.cardArt)
        val title: TextView = view.findViewById(R.id.cardTitle)
        val subtitle: TextView = view.findViewById(R.id.cardSubtitle)
    }
}

class HomeSectionAdapter(
    private val onItemClick: (HomeItem) -> Unit
) : RecyclerView.Adapter<HomeSectionAdapter.Holder>() {

    private val sections = mutableListOf<HomeSection>()

    fun submitList(newSections: List<HomeSection>) {
        sections.clear()
        sections.addAll(newSections)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_section, parent, false)
        return Holder(view, onItemClick)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val section = sections[position]
        holder.title.text = section.title
        holder.cardAdapter.submitList(section.items)
    }

    override fun getItemCount(): Int = sections.size

    class Holder(view: View, onItemClick: (HomeItem) -> Unit) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.sectionTitle)
        val horizontalList: RecyclerView = view.findViewById(R.id.recyclerHorizontal)
        val cardAdapter = HomeItemAdapter(onItemClick)

        init {
            horizontalList.layoutManager =
                LinearLayoutManager(view.context, LinearLayoutManager.HORIZONTAL, false)
            horizontalList.adapter = cardAdapter
        }
    }
}

class LyricsAdapter : RecyclerView.Adapter<LyricsAdapter.Holder>() {

    private val lines = mutableListOf<LyricLine>()
    private var activeIndex: Int = -1

    fun submitList(newLines: List<LyricLine>) {
        lines.clear()
        lines.addAll(newLines)
        activeIndex = -1
        notifyDataSetChanged()
    }

    fun setActiveIndex(index: Int) {
        if (index == activeIndex) return
        val old = activeIndex
        activeIndex = index
        if (old in lines.indices) notifyItemChanged(old)
        if (activeIndex in lines.indices) notifyItemChanged(activeIndex)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_lyric, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val line = lines[position]
        holder.text.text = line.text
        val isActive = position == activeIndex
        val colorRes = if (isActive) R.color.trop_text_primary else R.color.trop_text_secondary
        holder.text.setTextColor(ContextCompat.getColor(holder.text.context, colorRes))
        holder.text.setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
        holder.text.textSize = if (isActive) 20f else 16f
        if (!line.romanized.isNullOrBlank()) {
            holder.romanized.visibility = View.VISIBLE
            holder.romanized.text = line.romanized
        } else {
            holder.romanized.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = lines.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.lyricText)
        val romanized: TextView = view.findViewById(R.id.lyricRomanized)
    }
}

class CommentAdapter : RecyclerView.Adapter<CommentAdapter.Holder>() {
    private val items = mutableListOf<com.trop.android.data.CommentItem>()

    fun submitList(newItems: List<com.trop.android.data.CommentItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_comment, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.author.text = item.author
        val meta = buildString {
            if (item.publishedTime.isNotBlank()) append(item.publishedTime)
            if (item.likeCount.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append("♥ ${item.likeCount}")
            }
        }
        holder.meta.text = meta
        holder.body.text = item.text
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val author: TextView = view.findViewById(R.id.commentAuthor)
        val meta: TextView = view.findViewById(R.id.commentMeta)
        val body: TextView = view.findViewById(R.id.commentBody)
    }
}

class MixedListAdapter(
    private val onSongClick: (Song) -> Unit,
    private val onCollectionClick: (HomeItem.CollectionItem) -> Unit
) : RecyclerView.Adapter<MixedListAdapter.Holder>() {

    private val items = mutableListOf<HomeItem>()

    fun submitList(newItems: List<HomeItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.more.visibility = View.GONE
        when (item) {
            is HomeItem.SongItem -> {
                holder.title.text = item.song.title
                holder.subtitle.text = item.song.artist
                Glide.with(holder.art.context)
                    .load(item.song.thumbnailUrl)
                    .placeholder(R.drawable.ic_music_note)
                    .into(holder.art)
                holder.itemView.setOnClickListener { onSongClick(item.song) }
            }
            is HomeItem.CollectionItem -> {
                holder.title.text = item.collection.title
                holder.subtitle.text = item.collection.subtitle
                Glide.with(holder.art.context)
                    .load(item.collection.thumbnailUrl)
                    .placeholder(R.drawable.ic_music_note)
                    .into(holder.art)
                holder.itemView.setOnClickListener { onCollectionClick(item) }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val art: ImageView = view.findViewById(R.id.songArt)
        val title: TextView = view.findViewById(R.id.songTitle)
        val subtitle: TextView = view.findViewById(R.id.songSubtitle)
        val more: ImageButton = view.findViewById(R.id.btnMore)
    }
}
