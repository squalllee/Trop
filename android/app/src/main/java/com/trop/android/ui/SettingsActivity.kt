package com.trop.android.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SettingsStore
import com.trop.android.network.DiscordRpcClient

class SettingsActivity : AppCompatActivity() {

    private lateinit var textAuthStatus: TextView
    private lateinit var btnAuthAction: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        if (TropApp.instance.settings.themeMode == SettingsStore.THEME_LIGHT) {
            setTheme(R.style.Theme_Trop_Light)
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val settings = TropApp.instance.settings

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        textAuthStatus = findViewById(R.id.textAuthStatus)
        btnAuthAction = findViewById(R.id.btnAuthAction)

        btnAuthAction.setOnClickListener {
            if (TropApp.instance.authStore.isSignedIn) {
                TropApp.instance.authStore.clear()
                updateAuthUi()
            } else {
                startActivity(Intent(this, LoginActivity::class.java))
            }
        }

        findViewById<Switch>(R.id.switchSponsorBlock).apply {
            isChecked = settings.sponsorBlockEnabled
            setOnCheckedChangeListener { _, isChecked -> settings.sponsorBlockEnabled = isChecked }
        }
        findViewById<Switch>(R.id.switchDynamicAccent).apply {
            isChecked = settings.dynamicAccentEnabled
            setOnCheckedChangeListener { _, isChecked -> settings.dynamicAccentEnabled = isChecked }
        }
        findViewById<Switch>(R.id.switchRomanize).apply {
            isChecked = settings.romanizeLyrics
            setOnCheckedChangeListener { _, isChecked -> settings.romanizeLyrics = isChecked }
        }
        findViewById<Button>(R.id.btnEqualizer).setOnClickListener {
            startActivity(Intent(this, EqualizerActivity::class.java))
        }

        val providers = listOf(
            SettingsStore.PROVIDER_AUTO,
            SettingsStore.PROVIDER_LRCLIB,
            SettingsStore.PROVIDER_SIMPMUSIC,
            SettingsStore.PROVIDER_BETTERLYRICS,
            SettingsStore.PROVIDER_KUGOU,
            SettingsStore.PROVIDER_NETEASE,
            SettingsStore.PROVIDER_LRCRED
        )
        val providerLabels = listOf(
            "Auto (All 6 providers)",
            "LRCLIB",
            "SimpMusic",
            "Better Lyrics (TTML)",
            "KuGou",
            "Netease",
            "lrc.red"
        )
        val spinnerLyrics = findViewById<Spinner>(R.id.spinnerLyricsProvider)
        spinnerLyrics.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, providerLabels)
        spinnerLyrics.setSelection(providers.indexOf(settings.preferredLyricsProvider).coerceAtLeast(0))
        spinnerLyrics.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                settings.preferredLyricsProvider = providers[position]
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val themeValues = listOf(SettingsStore.THEME_DARK, SettingsStore.THEME_LIGHT)
        val themeLabels = listOf(getString(R.string.theme_dark), getString(R.string.theme_light))
        val spinnerTheme = findViewById<Spinner>(R.id.spinnerTheme)
        spinnerTheme.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, themeLabels)
        spinnerTheme.setSelection(themeValues.indexOf(settings.themeMode).coerceAtLeast(0))
        spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = themeValues[position]
                if (settings.themeMode != chosen) {
                    settings.themeMode = chosen
                    recreate()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val switchDiscord = findViewById<Switch>(R.id.switchDiscordRpc)
        val inputToken = findViewById<EditText>(R.id.inputDiscordToken)
        switchDiscord.isChecked = settings.discordRpcEnabled
        inputToken.setText(settings.discordToken)
        switchDiscord.setOnCheckedChangeListener { _, isChecked ->
            settings.discordRpcEnabled = isChecked
            if (!isChecked) DiscordRpcClient.disconnect()
        }
        findViewById<Button>(R.id.btnSaveDiscord).setOnClickListener {
            settings.discordToken = inputToken.text?.toString()?.trim().orEmpty()
            Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show()
        }

        findViewById<Switch>(R.id.switchCanvas).apply {
            isChecked = settings.canvasEnabled
            setOnCheckedChangeListener { _, isChecked -> settings.canvasEnabled = isChecked }
        }

        findViewById<Button>(R.id.btnClearDownloads).setOnClickListener {
            val removed = TropApp.instance.database.clearDownloads()
            Toast.makeText(this, "Cleared $removed downloads", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        updateAuthUi()
    }

    private fun updateAuthUi() {
        val signedIn = TropApp.instance.authStore.isSignedIn
        textAuthStatus.setText(if (signedIn) R.string.signed_in else R.string.not_signed_in)
        btnAuthAction.setText(if (signedIn) R.string.sign_out else R.string.sign_in)
    }
}
