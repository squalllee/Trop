package com.trop.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.trop.android.data.AuthCookieStore
import com.trop.android.data.SettingsStore
import com.trop.android.data.TropDatabaseHelper
import com.trop.android.network.HttpClientProvider

class TropApp : Application() {

    lateinit var settings: SettingsStore
        private set
    lateinit var authStore: AuthCookieStore
        private set
    lateinit var database: TropDatabaseHelper
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        authStore = AuthCookieStore(this)
        database = TropDatabaseHelper(this)
        HttpClientProvider.init(this)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.playback_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "trop_playback"
        lateinit var instance: TropApp
            private set
    }
}
