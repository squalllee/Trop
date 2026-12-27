package com.trop.android.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.trop.android.R
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.launch

/**
 * Mirrors iOS Trop/Audio/VideoPlayerView.swift using Android VideoView (API 22+ compatible).
 */
class VideoPlayerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video)

        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID) ?: run {
            finish()
            return
        }
        val videoView = findViewById<VideoView>(R.id.videoView)
        val progress = findViewById<ProgressBar>(R.id.videoProgress)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        val controller = MediaController(this)
        controller.setAnchorView(videoView)
        videoView.setMediaController(controller)
        videoView.setOnPreparedListener {
            progress.visibility = View.GONE
            it.start()
        }
        videoView.setOnErrorListener { _, _, _ ->
            progress.visibility = View.GONE
            Toast.makeText(this, R.string.no_video, Toast.LENGTH_SHORT).show()
            true
        }

        lifecycleScope.launch {
            val streamUrl = InnerTubeClient.getVideoStreamUrl(videoId)
            if (streamUrl.isNullOrBlank()) {
                progress.visibility = View.GONE
                Toast.makeText(this@VideoPlayerActivity, R.string.no_video, Toast.LENGTH_SHORT).show()
                return@launch
            }
            videoView.setVideoURI(Uri.parse(streamUrl))
        }
    }

    companion object {
        const val EXTRA_VIDEO_ID = "video_id"
    }
}
