package com.trop.android.ui

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SettingsStore
import com.trop.android.playback.EqualizerController

class EqualizerActivity : AppCompatActivity() {

    private lateinit var bandsContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        if (TropApp.instance.settings.themeMode == SettingsStore.THEME_LIGHT) {
            setTheme(R.style.Theme_Trop_Light)
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_equalizer)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        bandsContainer = findViewById(R.id.bandsContainer)

        val settings = TropApp.instance.settings
        val switchEq = findViewById<Switch>(R.id.switchEq)
        val spinnerPreset = findViewById<Spinner>(R.id.spinnerPreset)

        switchEq.isChecked = settings.equalizerEnabled
        switchEq.setOnCheckedChangeListener { _, isChecked ->
            settings.equalizerEnabled = isChecked
            EqualizerController.applySavedSettings()
        }

        val presetNames = EqualizerController.presets.map { it.name }
        spinnerPreset.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, presetNames)
        val initialIdx = EqualizerController.presets
            .indexOfFirst { it.id == settings.equalizerPresetId }
            .coerceAtLeast(0)
        spinnerPreset.setSelection(initialIdx)

        spinnerPreset.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selected = EqualizerController.presets[position]
                settings.equalizerPresetId = selected.id
                EqualizerController.applySavedSettings()
                renderBandSliders()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        renderBandSliders()
    }

    private fun renderBandSliders() {
        bandsContainer.removeAllViews()
        val count = EqualizerController.getBandCount()
        val (minMb, maxMb) = EqualizerController.getBandLevelRange()
        val span = (maxMb - minMb).coerceAtLeast(1)

        for (i in 0 until count) {
            val freqHz = EqualizerController.getCenterFrequencyHz(i)
            val currentMb = EqualizerController.getBandLevelMb(i)
            val label = TextView(this).apply {
                text = if (freqHz >= 1000) "${freqHz / 1000} kHz (${currentMb / 100} dB)"
                else "$freqHz Hz (${currentMb / 100} dB)"
                setTextColor(ContextCompat.getColor(this@EqualizerActivity, R.color.trop_text_primary))
                setPadding(0, 16, 0, 4)
            }
            val seek = SeekBar(this).apply {
                max = span
                progress = (currentMb - minMb).coerceIn(0, span)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        val levelMb = minMb + progress
                        EqualizerController.setBandLevelMb(i, levelMb)
                        label.text = if (freqHz >= 1000) "${freqHz / 1000} kHz (${levelMb / 100} dB)"
                        else "$freqHz Hz (${levelMb / 100} dB)"
                    }

                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        val bands = IntArray(count) { idx -> EqualizerController.getBandLevelMb(idx) }
                        TropApp.instance.settings.equalizerPresetId = "custom"
                        TropApp.instance.settings.setCustomEqBands(bands)
                    }
                })
            }
            bandsContainer.addView(label)
            bandsContainer.addView(seek)
        }
    }
}
