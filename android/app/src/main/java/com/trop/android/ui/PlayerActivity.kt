package com.trop.android.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.LyricLine
import com.trop.android.data.RepeatMode
import com.trop.android.data.SettingsStore
import com.trop.android.data.SleepTimerMode
import com.trop.android.data.Song
import com.trop.android.download.TropDownloadManager
import com.trop.android.network.InnerTubeClient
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

    private lateinit var playerRoot: LinearLayout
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
    private lateinit var btnSpeed: TextView
    private lateinit var btnPlayPause: ImageButton
    private lateinit var btnLike: ImageButton
    private lateinit var btnDownload: ImageButton
    private lateinit var btnShuffle: ImageButton
    private lateinit var btnRepeat: ImageButton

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

        playerRoot = findViewById(R.id.playerRoot)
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
        btnSpeed = findViewById(R.id.btnSpeed)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnLike = findViewById(R.id.btnLike)
        btnDownload = findViewById(R.id.btnDownload)
        btnShuffle = findViewById(R.id.btnShuffle)
        btnRepeat = findViewById(R.id.btnRepeat)

        titleView.isSelected = true
        btnSpeed.text = "${TropApp.instance.settings.playbackSpeed}x"
        updateTransportTints()

        recyclerLyrics.layoutManager = LinearLayoutManager(this)
        recyclerLyrics.adapter = lyricsAdapter
        recyclerQueue.layoutManager = LinearLayoutManager(this)
        recyclerQueue.adapter = queueAdapter

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.btnSleepTimer).setOnClickListener { showSleepTimerDialog() }
        findViewById<ImageButton>(R.id.btnComments).setOnClickListener {
            val song = playbackService?.getCurrentSong() ?: return@setOnClickListener
            CommentsSheet.show(this, lifecycleScope, song.id)
        }
        findViewById<ImageButton>(R.id.btnVideo).setOnClickListener {
            val song = playbackService?.getCurrentSong() ?: return@setOnClickListener
            startActivity(
                Intent(this, VideoPlayerActivity::class.java)
                    .putExtra(VideoPlayerActivity.EXTRA_VIDEO_ID, song.id)
            )
        }

        btnPlayPause.setOnClickListener {
            playbackService?.let { if (it.isPlaying()) it.pause() else it.resume() }
        }
        findViewById<ImageButton>(R.id.btnNext).setOnClickListener { playbackService?.skipNext() }
        findViewById<ImageButton>(R.id.btnPrev).setOnClickListener { playbackService?.skipPrevious() }

        btnShuffle.setOnClickListener {
            PlaybackQueue.toggleShuffle()
            updateTransportTints()
        }
        btnRepeat.setOnClickListener {
            PlaybackQueue.cycleRepeatMode()
            updateTransportTints()
        }
        btnSpeed.setOnClickListener { showSpeedDialog() }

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
            lifecycleScope.launch { InnerTubeClient.syncLikeStatus(song.id, nextLiked) }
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

    override fun onAccentColorChanged(color: Int) {
        if (!TropApp.instance.settings.dynamicAccentEnabled) return
        val base = ContextCompat.getColor(this, R.color.trop_bg_dark)
        val top = Color.rgb(
            (Color.red(color) * 0.45 + Color.red(base) * 0.55).toInt(),
            (Color.green(color) * 0.45 + Color.green(base) * 0.55).toInt(),
            (Color.blue(color) * 0.45 + Color.blue(base) * 0.55).toInt()
        )
        playerRoot.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(top, base)
        )
    }

    private fun updateTransportTints() {
        val activeColor = ContextCompat.getColor(this, R.color.trop_accent)
        val idleColor = ContextCompat.getColor(this, R.color.trop_text_secondary)
        btnShuffle.setColorFilter(if (PlaybackQueue.shuffleEnabled) activeColor else idleColor)
        btnRepeat.setColorFilter(
            if (PlaybackQueue.repeatMode != RepeatMode.OFF) activeColor else idleColor
        )
        btnRepeat.alpha = if (PlaybackQueue.repeatMode == RepeatMode.ONE) 0.75f else 1.0f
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

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.playback_speed)
            .setItems(labels) { _, which ->
                val speed = speeds[which]
                TropApp.instance.settings.playbackSpeed = speed
                playbackService?.applyPlaybackSpeed(speed)
                btnSpeed.text = "${speed}x"
            }
            .show()
    }

    private fun showSleepTimerDialog() {
        val options = arrayOf(
            getString(R.string.sleep_timer_off),
            getString(R.string.sleep_timer_end_of_track),
            getString(R.string.sleep_timer_minutes, 15) + " (" + getString(R.string.sleep_timer_fade_out) + ")",
            getString(R.string.sleep_timer_minutes, 30) + " (" + getString(R.string.sleep_timer_fade_out) + ")",
            getString(R.string.sleep_timer_minutes, 45) + " (" + getString(R.string.sleep_timer_finish_song) + ")",
            getString(R.string.sleep_timer_minutes, 60) + " (" + getString(R.string.sleep_timer_fade_out) + ")"
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.sleep_timer)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> playbackService?.setSleepTimer(SleepTimerMode.OFF)
                    1 -> playbackService?.setSleepTimer(SleepTimerMode.END_OF_TRACK, fadeOut = false)
                    2 -> playbackService?.setSleepTimer(SleepTimerMode.DURATION, 15, fadeOut = true)
                    3 -> playbackService?.setSleepTimer(SleepTimerMode.DURATION, 30, fadeOut = true)
                    4 -> playbackService?.setSleepTimer(SleepTimerMode.DURATION, 45, fadeOut = true, finishCurrentSong = true)
                    5 -> playbackService?.setSleepTimer(SleepTimerMode.DURATION, 60, fadeOut = true)
                }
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
