package com.trop.android.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SettingsStore
import com.trop.android.data.Song
import com.trop.android.download.TropDownloadManager
import com.trop.android.network.InnerTubeClient
import com.trop.android.playback.PlaybackQueue
import com.trop.android.playback.TropPlaybackService
import kotlinx.coroutines.launch

class DetailActivity : AppCompatActivity() {

    private var playbackService: TropPlaybackService? = null
    private var serviceBound = false
    private var songs: List<Song> = emptyList()
    private lateinit var adapter: SongAdapter

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            playbackService = (service as? TropPlaybackService.LocalBinder)?.service
            serviceBound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            serviceBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (TropApp.instance.settings.themeMode == SettingsStore.THEME_LIGHT) {
            setTheme(R.style.Theme_Trop_Light)
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)

        val browseId = intent.getStringExtra(EXTRA_BROWSE_ID) ?: run {
            finish()
            return
        }
        val titleText = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val subtitleText = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        val thumbUrl = intent.getStringExtra(EXTRA_THUMB)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.detailHeaderTitle).text = titleText
        val titleView = findViewById<TextView>(R.id.detailTitle).apply { text = titleText }
        val subtitleView = findViewById<TextView>(R.id.detailSubtitle).apply { text = subtitleText }
        val artView = findViewById<ImageView>(R.id.detailArt)
        val progress = findViewById<ProgressBar>(R.id.detailProgress)
        val recycler = findViewById<RecyclerView>(R.id.recyclerTracks)

        Glide.with(this).load(thumbUrl).placeholder(R.drawable.ic_music_note).into(artView)

        adapter = SongAdapter(
            onClick = { _, index -> playTrackList(index) },
            onMoreClick = { song, anchor -> showSongMenu(song, anchor) }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnPlayAll).setOnClickListener {
            if (songs.isNotEmpty()) playTrackList(0)
        }

        lifecycleScope.launch {
            val detail = InnerTubeClient.getCollectionDetail(browseId)
            progress.visibility = View.GONE
            if (detail != null) {
                titleView.text = detail.title
                subtitleView.text = detail.subtitle
                songs = detail.songs
                adapter.submitList(songs)
                if (!detail.thumbnailUrl.isNullOrBlank()) {
                    Glide.with(this@DetailActivity).load(detail.thumbnailUrl).into(artView)
                }
            } else {
                Toast.makeText(
                    this@DetailActivity,
                    getString(R.string.error_load, browseId),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, TropPlaybackService::class.java)
        startService(intent)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        if (serviceBound) {
            unbindService(connection)
            serviceBound = false
        }
    }

    private fun playTrackList(startIndex: Int) {
        playbackService?.playQueue(songs, startIndex)
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun showSongMenu(song: Song, anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add(0, 1, 0, getString(R.string.queue))
        menu.menu.add(0, 2, 1, getString(R.string.download))
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    PlaybackQueue.enqueue(song)
                    Toast.makeText(this, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                }
                2 -> {
                    Toast.makeText(this, R.string.downloading, Toast.LENGTH_SHORT).show()
                    lifecycleScope.launch {
                        val ok = TropDownloadManager.downloadSong(this@DetailActivity, song)
                        Toast.makeText(
                            this@DetailActivity,
                            if (ok) R.string.downloaded else R.string.empty_library,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            true
        }
        menu.show()
    }

    companion object {
        const val EXTRA_BROWSE_ID = "browse_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SUBTITLE = "subtitle"
        const val EXTRA_THUMB = "thumb"
    }
}
