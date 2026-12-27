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
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SettingsStore
import com.trop.android.data.Song
import com.trop.android.playback.TropPlaybackService

class MainActivity : AppCompatActivity(), TropPlaybackService.PlaybackListener {

    private var playbackService: TropPlaybackService? = null
    private var serviceBound = false

    private lateinit var miniPlayer: LinearLayout
    private lateinit var miniArt: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlayPause: ImageButton
    private lateinit var toolbarTitle: TextView

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? TropPlaybackService.LocalBinder ?: return
            playbackService = binder.service
            serviceBound = true
            playbackService?.addListener(this@MainActivity)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            serviceBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyConfiguredTheme()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        toolbarTitle = findViewById(R.id.toolbarTitle)
        miniPlayer = findViewById(R.id.miniPlayer)
        miniArt = findViewById(R.id.miniArt)
        miniTitle = findViewById(R.id.miniTitle)
        miniArtist = findViewById(R.id.miniArtist)
        miniPlayPause = findViewById(R.id.miniPlayPause)

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        miniPlayer.setOnClickListener {
            startActivity(Intent(this, PlayerActivity::class.java))
        }

        miniPlayPause.setOnClickListener {
            playbackService?.let { svc ->
                if (svc.isPlaying()) svc.pause() else svc.resume()
            }
        }

        findViewById<ImageButton>(R.id.miniNext).setOnClickListener {
            playbackService?.skipNext()
        }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNav)
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    toolbarTitle.setText(R.string.app_name)
                    showFragment(HomeFragment())
                    true
                }
                R.id.nav_search -> {
                    toolbarTitle.setText(R.string.nav_search)
                    showFragment(SearchFragment())
                    true
                }
                R.id.nav_library -> {
                    toolbarTitle.setText(R.string.nav_library)
                    showFragment(LibraryFragment())
                    true
                }
                else -> false
            }
        }

        if (savedInstanceState == null) {
            showFragment(HomeFragment())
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
            playbackService?.removeListener(this)
            unbindService(connection)
            serviceBound = false
        }
    }

    fun playSong(song: Song, queue: List<Song> = listOf(song), index: Int = 0) {
        playbackService?.playQueue(queue, index)
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    fun enqueueSong(song: Song) {
        com.trop.android.playback.PlaybackQueue.enqueue(song)
    }

    override fun onPlaybackStateChanged(
        song: Song?,
        isPlaying: Boolean,
        positionMs: Int,
        durationMs: Int,
        isLoading: Boolean
    ) {
        if (song == null) {
            miniPlayer.visibility = View.GONE
            return
        }
        miniPlayer.visibility = View.VISIBLE
        miniTitle.text = song.title
        miniArtist.text = song.artist
        miniPlayPause.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        Glide.with(this)
            .load(song.thumbnailUrl)
            .placeholder(R.drawable.ic_music_note)
            .into(miniArt)
    }

    private fun showFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun applyConfiguredTheme() {
        if (TropApp.instance.settings.themeMode == SettingsStore.THEME_LIGHT) {
            setTheme(R.style.Theme_Trop_Light)
        } else {
            setTheme(R.style.Theme_Trop)
        }
    }
}
