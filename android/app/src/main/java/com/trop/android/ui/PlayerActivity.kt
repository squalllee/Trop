package com.trop.android.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.LyricLine
import com.trop.android.data.SettingsStore
import com.trop.android.data.Song
import com.trop.android.download.TropDownloadManager
import com.trop.android.network.LyricsRepository
import com.trop.android.playback.PlaybackQueue
import com.trop.android.playback.TropPlaybackService
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity(), TropPlaybackService.PlaybackListener {

    private enum class Panel { ARTWORK, LYRICS, QUEUE }

    private var playbackService: TropPlaybackService? = null
    private var serviceBound = false
    private var isSeeking = false
    private var activePanel = Panel.ARTWORK
    private var loadedLyricsSongId: String? = null
    private var currentLyricLines: List<LyricLine> = emptyList()

    private lateinit var artwork: ImageView
    private lateinit var lyricsContainer: LinearLayout
    private lateinit var lyricsProviderLabel: TextView
    private lateinit var recyclerLyrics: RecyclerView
    private lateinit var recyclerQueue: RecyclerView
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var textCurrentTime: TextView
    private lateinit var textTotalTime: TextView
    private lateinit var btnPlayPause: ImageButton
    private lateinit var btnLike: ImageButton
    private lateinit var btnDownload: ImageButton

    private val lyricsAdapter = LyricsAdapter()
    private val queueAdapter = SongAdapter(
        onClick = { _, index ->
            PlaybackQueue.selectIndex(index)?.let { playbackService?.playSong(it) }
        }
    )

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            playbackService = (service as? TropPlaybackService.LocalBinder)?.service
            serviceBound = true
            playbackService?.addListener(this@PlayerActivity)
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
        setContentView(R.layout.activity_player)

        artwork = findViewById(R.id.playerArtwork)
        lyricsContainer = findViewById(R.id.lyricsContainer)
        lyricsProviderLabel = findViewById(R.id.lyricsProviderLabel)
        recyclerLyrics = findViewById(R.id.recyclerLyrics)
        recyclerQueue = findViewById(R.id.recyclerQueue)
        titleView = findViewById(R.id.playerTitle)
        artistView = findViewById(R.id.playerArtist)
        seekBar = findViewById(R.id.playerSeekBar)
        textCurrentTime = findViewById(R.id.textCurrentTime)
        textTotalTime = findViewById(R.id.textTotalTime)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnLike = findViewById(R.id.btnLike)
        btnDownload = findViewById(R.id.btnDownload)

        recyclerLyrics.layoutManager = LinearLayoutManager(this)
        recyclerLyrics.adapter = lyricsAdapter

        recyclerQueue.layoutManager = LinearLayoutManager(this)
        recyclerQueue.adapter = queueAdapter

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.btnSleepTimer).setOnClickListener { showSleepTimerDialog() }

        btnPlayPause.setOnClickListener {
            playbackService?.let { if (it.isPlaying()) it.pause() else it.resume() }
        }
        findViewById<ImageButton>(R.id.btnNext).setOnClickListener { playbackService?.skipNext() }
        findViewById<ImageButton>(R.id.btnPrev).setOnClickListener { playbackService?.skipPrevious() }

        btnLike.setOnClickListener {
            val song = playbackService?.getCurrentSong() ?: return@setOnClickListener
            val nextLiked = !TropApp.instance.database.isLiked(song.id)
            TropApp.instance.database.setLiked(song, nextLiked)
            btnLike.setImageResource(if (nextLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
            Toast.makeText(
                this,
                if (nextLiked) R.string.saved_like else R.string.removed_like,
                Toast.LENGTH_SHORT
            ).show()
        }

        btnDownload.setOnClickListener {
            val song = playbackService?.getCurrentSong() ?: return@setOnClickListener
            Toast.makeText(this, R.string.downloading, Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val ok = TropDownloadManager.downloadSong(this@PlayerActivity, song)
                Toast.makeText(
                    this@PlayerActivity,
                    if (ok) R.string.downloaded else R.string.empty_library,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<ImageButton>(R.id.btnToggleLyrics).setOnClickListener {
            activePanel = if (activePanel == Panel.LYRICS) Panel.ARTWORK else Panel.LYRICS
            updatePanelVisibility()
            playbackService?.getCurrentSong()?.let { ensureLyricsLoaded(it) }
        }

        findViewById<ImageButton>(R.id.btnToggleQueue).setOnClickListener {
            activePanel = if (activePanel == Panel.QUEUE) Panel.ARTWORK else Panel.QUEUE
            queueAdapter.submitList(PlaybackQueue.all)
            updatePanelVisibility()
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) textCurrentTime.text = formatTime(progress)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                isSeeking = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                isSeeking = false
                sb?.let { playbackService?.seekTo(it.progress) }
            }
        })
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
            playbackService?.removeListener(this)
            unbindService(connection)
            serviceBound = false
        }
    }

    override fun onPlaybackStateChanged(
        song: Song?,
        isPlaying: Boolean,
        positionMs: Int,
        durationMs: Int,
        isLoading: Boolean
    ) {
        if (song == null) return
        titleView.text = song.title
        artistView.text = song.artist
        btnPlayPause.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        btnLike.setImageResource(
            if (TropApp.instance.database.isLiked(song.id)) R.drawable.ic_heart_filled
            else R.drawable.ic_heart
        )

        Glide.with(this)
            .load(song.thumbnailUrl)
            .placeholder(R.drawable.ic_music_note)
            .into(artwork)

        if (!isSeeking && durationMs > 0) {
            seekBar.max = durationMs
            seekBar.progress = positionMs.coerceIn(0, durationMs)
            textCurrentTime.text = formatTime(positionMs)
            textTotalTime.text = formatTime(durationMs)
        }

        if (activePanel == Panel.LYRICS && loadedLyricsSongId != song.id) {
            ensureLyricsLoaded(song)
        }
        if (activePanel == Panel.LYRICS && currentLyricLines.isNotEmpty()) {
            val activeIdx = currentLyricLines.indexOfLast {
                val t = it.startTimeMs
                t != null && t <= positionMs.toLong()
            }
            if (activeIdx >= 0) {
                lyricsAdapter.setActiveIndex(activeIdx)
                recyclerLyrics.smoothScrollToPosition(activeIdx)
            }
        }
    }

    private fun updatePanelVisibility() {
        artwork.visibility = if (activePanel == Panel.ARTWORK) View.VISIBLE else View.GONE
        lyricsContainer.visibility = if (activePanel == Panel.LYRICS) View.VISIBLE else View.GONE
        recyclerQueue.visibility = if (activePanel == Panel.QUEUE) View.VISIBLE else View.GONE
    }

    private fun ensureLyricsLoaded(song: Song) {
        if (loadedLyricsSongId == song.id) return
        loadedLyricsSongId = song.id
        lyricsProviderLabel.text = ""
        currentLyricLines = emptyList()
        lyricsAdapter.submitList(emptyList())

        lifecycleScope.launch {
            val result = LyricsRepository.fetchLyrics(song)
            if (loadedLyricsSongId != song.id) return@launch
            if (result != null && result.lines.isNotEmpty()) {
                currentLyricLines = result.lines
                lyricsProviderLabel.text = getString(R.string.lyrics_from, result.provider)
                lyricsAdapter.submitList(result.lines)
            } else {
                lyricsProviderLabel.setText(R.string.no_lyrics)
            }
        }
    }

    private fun showSleepTimerDialog() {
        val options = arrayOf(
            getString(R.string.sleep_timer_off),
            getString(R.string.sleep_timer_minutes, 15),
            getString(R.string.sleep_timer_minutes, 30),
            getString(R.string.sleep_timer_minutes, 45),
            getString(R.string.sleep_timer_minutes, 60)
        )
        val minutes = intArrayOf(0, 15, 30, 45, 60)
        AlertDialog.Builder(this)
            .setTitle(R.string.sleep_timer)
            .setItems(options) { _, which ->
                playbackService?.setSleepTimerMinutes(minutes[which])
                Toast.makeText(this, options[which], Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun formatTime(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%d:%02d".format(min, sec)
    }
}
