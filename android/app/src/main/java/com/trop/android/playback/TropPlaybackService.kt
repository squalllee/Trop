package com.trop.android.playback

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SleepTimerMode
import com.trop.android.data.Song
import com.trop.android.data.SponsorSegment
import com.trop.android.network.DiscordRpcClient
import com.trop.android.network.HttpClientProvider
import com.trop.android.network.InnerTubeClient
import com.trop.android.network.SponsorBlockClient
import com.trop.android.ui.PlayerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

class TropPlaybackService : Service(), MediaPlayer.OnPreparedListener,
    MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener {

    interface PlaybackListener {
        fun onPlaybackStateChanged(
            song: Song?,
            isPlaying: Boolean,
            positionMs: Int,
            durationMs: Int,
            isLoading: Boolean
        )
        fun onAccentColorChanged(color: Int) {}
    }

    inner class LocalBinder : Binder() {
        val service: TropPlaybackService
            get() = this@TropPlaybackService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<PlaybackListener>()

    private var mediaPlayer: MediaPlayer? = null
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private var loadJob: Job? = null

    private var isPrepared = false
    private var isLoading = false
    private var currentSong: Song? = null
    private var currentAccentColor: Int = DEFAULT_ACCENT
    private var sponsorSegments: List<SponsorSegment> = emptyList()
    private val skippedIndices = mutableSetOf<Int>()

    // Sleep timer state mirroring iOS SleepTimerController.swift
    var sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF
        private set
    private var sleepTimerEndMs: Long = 0L
    private var sleepFadeOut: Boolean = true
    private var sleepFinishCurrentSong: Boolean = false
    private var sleepFadeStartMs: Long = 0L

    private val tickRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null && isPrepared) {
                val posMs = mp.currentPosition
                val durMs = mp.duration.coerceAtLeast(0)
                if (mp.isPlaying) {
                    checkSponsorBlock(posMs)
                    checkSleepTimer(posMs, durMs)
                }
                notifyListeners(posMs, durMs)
            }
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSession = MediaSessionCompat(this, "TropMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onSkipToNext() = skipNext()
                override fun onSkipToPrevious() = skipPrevious()
                override fun onSeekTo(pos: Long) = seekTo(pos.toInt())
                override fun onStop() = stopPlayback()
            })
            isActive = true
        }
        handler.post(tickRunnable)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        when (intent?.action) {
            ACTION_TOGGLE -> if (isPlaying()) pause() else resume()
            ACTION_NEXT -> skipNext()
            ACTION_PREV -> skipPrevious()
            ACTION_STOP -> stopPlayback()
        }
        return START_NOT_STICKY
    }

    fun addListener(listener: PlaybackListener) {
        listeners.add(listener)
        listener.onAccentColorChanged(currentAccentColor)
        val mp = mediaPlayer
        val pos = if (mp != null && isPrepared) mp.currentPosition else 0
        val dur = if (mp != null && isPrepared) mp.duration.coerceAtLeast(0) else 0
        listener.onPlaybackStateChanged(currentSong, isPlaying(), pos, dur, isLoading)
    }

    fun removeListener(listener: PlaybackListener) {
        listeners.remove(listener)
    }

    fun getAccentColor(): Int = currentAccentColor

    fun playSong(song: Song) {
        loadJob?.cancel()
        currentSong = song
        isLoading = true
        isPrepared = false
        sponsorSegments = emptyList()
        skippedIndices.clear()
        notifyListeners(0, song.durationSec * 1000)
        updateNotification(null)

        TropApp.instance.database.recordPlay(song)

        loadJob = serviceScope.launch {
            if (TropApp.instance.settings.sponsorBlockEnabled) {
                launch { sponsorSegments = SponsorBlockClient.fetchSegments(song.id) }
            }
            launch { extractAndBroadcastAccent(song.thumbnailUrl) }

            val streamUrl = InnerTubeClient.getAudioStreamUrl(song.id)
            if (streamUrl.isNullOrBlank()) {
                isLoading = false
                notifyListeners(0, 0)
                return@launch
            }
            prepareMediaPlayer(streamUrl)
        }
    }

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        PlaybackQueue.setQueue(songs, startIndex)
        PlaybackQueue.currentSong?.let { playSong(it) }
    }

    fun isPlaying(): Boolean = try {
        isPrepared && mediaPlayer?.isPlaying == true
    } catch (_: Exception) {
        false
    }

    fun getCurrentPositionMs(): Int = try {
        if (isPrepared) mediaPlayer?.currentPosition ?: 0 else 0
    } catch (_: Exception) {
        0
    }

    fun getDurationMs(): Int = try {
        if (isPrepared) mediaPlayer?.duration?.coerceAtLeast(0) ?: 0 else 0
    } catch (_: Exception) {
        0
    }

    fun getCurrentSong(): Song? = currentSong

    fun pause() {
        try {
            if (isPrepared && mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
                restoreVolume()
                updateMediaSessionState(PlaybackStateCompat.STATE_PAUSED)
                updateNotification(null)
                DiscordRpcClient.updatePresence(currentSong, false)
                notifyListeners(getCurrentPositionMs(), getDurationMs())
            }
        } catch (_: Exception) {
        }
    }

    fun resume() {
        try {
            if (isPrepared && mediaPlayer?.isPlaying == false) {
                requestAudioFocus()
                restoreVolume()
                mediaPlayer?.start()
                applyPlaybackSpeed(TropApp.instance.settings.playbackSpeed)
                updateMediaSessionState(PlaybackStateCompat.STATE_PLAYING)
                updateNotification(null)
                DiscordRpcClient.updatePresence(currentSong, true)
                notifyListeners(getCurrentPositionMs(), getDurationMs())
            } else if (!isPrepared && currentSong != null) {
                currentSong?.let { playSong(it) }
            }
        } catch (_: Exception) {
        }
    }

    fun seekTo(positionMs: Int) {
        try {
            if (isPrepared) {
                mediaPlayer?.seekTo(positionMs.coerceAtLeast(0))
                restoreVolume()
                updateMediaSessionState(
                    if (isPlaying()) PlaybackStateCompat.STATE_PLAYING
                    else PlaybackStateCompat.STATE_PAUSED
                )
                notifyListeners(positionMs, getDurationMs())
            }
        } catch (_: Exception) {
        }
    }

    fun applyPlaybackSpeed(speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && isPrepared) {
            try {
                val mp = mediaPlayer ?: return
                mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.0f))
            } catch (_: Exception) {
            }
        }
    }

    fun skipNext() {
        PlaybackQueue.playNext(fromCompletion = false)?.let { playSong(it) }
    }

    fun skipPrevious() {
        if (getCurrentPositionMs() > 3000) {
            seekTo(0)
        } else {
            PlaybackQueue.playPrevious()?.let { playSong(it) }
        }
    }

    fun setSleepTimer(
        mode: SleepTimerMode,
        minutes: Int = 0,
        fadeOut: Boolean = true,
        finishCurrentSong: Boolean = false
    ) {
        restoreVolume()
        sleepTimerMode = mode
        sleepFadeOut = fadeOut
        sleepFinishCurrentSong = finishCurrentSong
        sleepFadeStartMs = 0L
        sleepTimerEndMs = if (mode == SleepTimerMode.DURATION && minutes > 0) {
            System.currentTimeMillis() + minutes * 60_000L
        } else {
            0L
        }
    }

    fun getSleepTimerStatusText(): String {
        return when (sleepTimerMode) {
            SleepTimerMode.OFF -> getString(R.string.sleep_timer_off)
            SleepTimerMode.END_OF_TRACK -> getString(R.string.sleep_timer_end_of_track)
            SleepTimerMode.DURATION -> {
                val remainingMs = (sleepTimerEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val min = ((remainingMs + 59_999L) / 60_000L).toInt()
                getString(R.string.sleep_timer_minutes, min)
            }
        }
    }

    fun stopPlayback() {
        loadJob?.cancel()
        isPrepared = false
        isLoading = false
        restoreVolume()
        EqualizerController.release()
        DiscordRpcClient.disconnect()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        updateMediaSessionState(PlaybackStateCompat.STATE_STOPPED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        notifyListeners(0, 0)
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus() {
        audioManager.requestAudioFocus(
            null,
            AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN
        )
    }

    private fun prepareMediaPlayer(source: String) {
        try {
            EqualizerController.release()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        requestAudioFocus()
        mediaPlayer = MediaPlayer().apply {
            setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                setAudioStreamType(AudioManager.STREAM_MUSIC)
            }
            setOnPreparedListener(this@TropPlaybackService)
            setOnCompletionListener(this@TropPlaybackService)
            setOnErrorListener(this@TropPlaybackService)
            try {
                setDataSource(source)
                prepareAsync()
            } catch (_: Exception) {
                isLoading = false
                notifyListeners(0, 0)
            }
        }
    }

    override fun onPrepared(mp: MediaPlayer) {
        isPrepared = true
        isLoading = false
        EqualizerController.attach(mp.audioSessionId)
        mp.setVolume(1f, 1f)
        mp.start()
        applyPlaybackSpeed(TropApp.instance.settings.playbackSpeed)
        updateMediaMetadata()
        updateMediaSessionState(PlaybackStateCompat.STATE_PLAYING)
        updateNotification(null)
        DiscordRpcClient.updatePresence(currentSong, true)
        notifyListeners(mp.currentPosition, mp.duration.coerceAtLeast(0))
    }

    override fun onCompletion(mp: MediaPlayer) {
        if (sleepTimerMode == SleepTimerMode.END_OF_TRACK ||
            (sleepTimerMode == SleepTimerMode.DURATION && sleepFinishCurrentSong && System.currentTimeMillis() >= sleepTimerEndMs)
        ) {
            sleepTimerMode = SleepTimerMode.OFF
            sleepTimerEndMs = 0L
            restoreVolume()
            updateMediaSessionState(PlaybackStateCompat.STATE_PAUSED)
            updateNotification(null)
            DiscordRpcClient.updatePresence(currentSong, false)
            notifyListeners(0, mp.duration.coerceAtLeast(0))
            return
        }

        val next = PlaybackQueue.playNext(fromCompletion = true)
        if (next != null) {
            playSong(next)
        } else {
            updateMediaSessionState(PlaybackStateCompat.STATE_PAUSED)
            updateNotification(null)
            DiscordRpcClient.updatePresence(currentSong, false)
            notifyListeners(0, mp.duration.coerceAtLeast(0))
        }
    }

    override fun onError(mp: MediaPlayer, what: Int, extra: Int): Boolean {
        isPrepared = false
        isLoading = false
        notifyListeners(0, 0)
        return true
    }

    private fun checkSponsorBlock(positionMs: Int) {
        if (!TropApp.instance.settings.sponsorBlockEnabled) return
        val positionSec = positionMs / 1000.0
        for ((index, seg) in sponsorSegments.withIndex()) {
            if (skippedIndices.contains(index)) continue
            if (positionSec >= seg.startSec && positionSec < seg.endSec - 1.0) {
                skippedIndices.add(index)
                seekTo((seg.endSec * 1000.0).toInt())
                return
            }
        }
    }

    private fun checkSleepTimer(posMs: Int, durMs: Int) {
        val now = System.currentTimeMillis()
        when (sleepTimerMode) {
            SleepTimerMode.DURATION -> {
                if (sleepTimerEndMs <= 0L) return
                val remaining = sleepTimerEndMs - now
                if (sleepFadeOut && !sleepFinishCurrentSong && remaining in 1L..FADE_DURATION_MS) {
                    val fraction = (remaining.toFloat() / FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                    mediaPlayer?.setVolume(fraction, fraction)
                }
                if (remaining <= 0L && !sleepFinishCurrentSong) {
                    sleepTimerMode = SleepTimerMode.OFF
                    sleepTimerEndMs = 0L
                    pause()
                }
            }
            SleepTimerMode.END_OF_TRACK -> {
                if (sleepFadeOut && durMs > 0) {
                    val remaining = durMs - posMs
                    if (remaining in 1..FADE_DURATION_MS.toInt()) {
                        val fraction = (remaining.toFloat() / FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                        mediaPlayer?.setVolume(fraction, fraction)
                    }
                }
            }
            SleepTimerMode.OFF -> Unit
        }
    }

    private fun restoreVolume() {
        try {
            mediaPlayer?.setVolume(1f, 1f)
        } catch (_: Exception) {
        }
    }

    private suspend fun extractAndBroadcastAccent(thumbUrl: String?) {
        if (!TropApp.instance.settings.dynamicAccentEnabled || thumbUrl.isNullOrBlank()) {
            currentAccentColor = DEFAULT_ACCENT
            listeners.toList().forEach { it.onAccentColorChanged(currentAccentColor) }
            return
        }
        val color = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(thumbUrl).build()
                HttpClientProvider.client.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: return@use DEFAULT_ACCENT
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        ?: return@use DEFAULT_ACCENT
                    var r = 0L
                    var g = 0L
                    var b = 0L
                    var count = 0L
                    for (y in 0 until bmp.height step 2) {
                        for (x in 0 until bmp.width step 2) {
                            val px = bmp.getPixel(x, y)
                            r += Color.red(px)
                            g += Color.green(px)
                            b += Color.blue(px)
                            count++
                        }
                    }
                    bmp.recycle()
                    if (count == 0L) DEFAULT_ACCENT
                    else Color.rgb((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
                }
            } catch (_: Exception) {
                DEFAULT_ACCENT
            }
        }
        currentAccentColor = color
        listeners.toList().forEach { it.onAccentColorChanged(color) }
    }

    private fun updateMediaMetadata() {
        val song = currentSong ?: return
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDurationMs().toLong())
            .build()
        mediaSession.setMetadata(metadata)
    }

    private fun updateMediaSessionState(state: Int) {
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        val playbackState = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(
                state,
                getCurrentPositionMs().toLong(),
                if (state == PlaybackStateCompat.STATE_PLAYING) 1f else 0f
            )
            .build()
        mediaSession.setPlaybackState(playbackState)
    }

    private fun updateNotification(largeIcon: Bitmap?) {
        val song = currentSong ?: return
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, PlayerActivity::class.java), flags
        )
        val prevIntent = actionPendingIntent(ACTION_PREV, 1, flags)
        val toggleIntent = actionPendingIntent(ACTION_TOGGLE, 2, flags)
        val nextIntent = actionPendingIntent(ACTION_NEXT, 3, flags)

        val playPauseIcon = if (isPlaying()) R.drawable.ic_pause else R.drawable.ic_play
        val playPauseLabel = if (isPlaying()) "Pause" else "Play"

        val notification = NotificationCompat.Builder(this, TropApp.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setContentIntent(contentIntent)
            .setLargeIcon(largeIcon)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying())
            .addAction(R.drawable.ic_skip_prev, "Previous", prevIntent)
            .addAction(playPauseIcon, playPauseLabel, toggleIntent)
            .addAction(R.drawable.ic_skip_next, "Next", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun actionPendingIntent(action: String, requestCode: Int, flags: Int): PendingIntent {
        val intent = Intent(this, TropPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(this, requestCode, intent, flags)
    }

    private fun notifyListeners(positionMs: Int, durationMs: Int) {
        val song = currentSong
        val playing = isPlaying()
        val loading = isLoading
        for (listener in listeners.toList()) {
            listener.onPlaybackStateChanged(song, playing, positionMs, durationMs, loading)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        stopPlayback()
        mediaSession.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val DEFAULT_ACCENT = 0xFFFF3B5C.toInt()
        private const val FADE_DURATION_MS = 60_000L
        const val ACTION_TOGGLE = "com.trop.android.ACTION_TOGGLE"
        const val ACTION_NEXT = "com.trop.android.ACTION_NEXT"
        const val ACTION_PREV = "com.trop.android.ACTION_PREV"
        const val ACTION_STOP = "com.trop.android.ACTION_STOP"
    }
}
