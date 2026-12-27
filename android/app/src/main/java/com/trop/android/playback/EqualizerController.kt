package com.trop.android.playback

import android.media.audiofx.Equalizer
import com.trop.android.TropApp
import com.trop.android.data.EqualizerPreset

/**
 * Mirrors presets from Trop/Audio/Equalizer.swift and applies them to the native
 * Android 5.1+ AudioFX Equalizer attached to MediaPlayer's audioSessionId.
 */
object EqualizerController {

    val presets: List<EqualizerPreset> = listOf(
        EqualizerPreset("flat", "Flat", intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        EqualizerPreset("bassBoost", "Bass Boost", intArrayOf(7, 6, 4, 2, 1, 0, 0, 0, 0, 0)),
        EqualizerPreset("bassReducer", "Bass Reducer", intArrayOf(-7, -6, -4, -2, -1, 0, 0, 0, 0, 0)),
        EqualizerPreset("trebleBoost", "Treble Boost", intArrayOf(0, 0, 0, 0, 0, 1, 2, 4, 6, 7)),
        EqualizerPreset("vShape", "V-Shape", intArrayOf(6, 5, 3, 1, 0, 0, 1, 3, 5, 6)),
        EqualizerPreset("rock", "Rock", intArrayOf(5, 4, 2, 0, -1, -1, 0, 2, 4, 5)),
        EqualizerPreset("pop", "Pop", intArrayOf(-1, 0, 1, 3, 3, 2, 1, 0, -1, -1)),
        EqualizerPreset("hiphop", "Hip-Hop", intArrayOf(6, 5, 3, 1, 0, 0, 1, 2, 3, 4)),
        EqualizerPreset("electronic", "Electronic", intArrayOf(5, 4, 3, 1, 0, 1, 2, 3, 4, 5)),
        EqualizerPreset("jazz", "Jazz", intArrayOf(3, 2, 1, 2, 1, 0, 1, 2, 3, 4)),
        EqualizerPreset("classical", "Classical", intArrayOf(4, 3, 2, 1, 0, 0, 1, 2, 3, 4)),
        EqualizerPreset("vocal", "Vocal", intArrayOf(-2, -1, 0, 1, 3, 4, 3, 1, 0, -2))
    )

    private var equalizer: Equalizer? = null

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return
        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                applySavedSettings(this)
            }
        } catch (_: Exception) {
            equalizer = null
        }
    }

    fun applySavedSettings(eq: Equalizer? = equalizer) {
        val target = eq ?: return
        val settings = TropApp.instance.settings
        try {
            target.enabled = settings.equalizerEnabled
            val range = target.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val bandCount = target.numberOfBands.toInt()
            val custom = settings.getCustomEqBands()
            if (settings.equalizerPresetId == "custom" && custom != null) {
                for (i in 0 until bandCount) {
                    val mb = custom.getOrElse(i) { 0 }.coerceIn(minMb, maxMb)
                    target.setBandLevel(i.toShort(), mb.toShort())
                }
            } else {
                val preset = presets.firstOrNull { it.id == settings.equalizerPresetId } ?: presets.first()
                for (i in 0 until bandCount) {
                    val srcIndex = if (bandCount <= 1) 0 else (i * (preset.gainsDb.size - 1)) / (bandCount - 1)
                    val mb = (preset.gainsDb[srcIndex] * 100).coerceIn(minMb, maxMb)
                    target.setBandLevel(i.toShort(), mb.toShort())
                }
            }
        } catch (_: Exception) {
        }
    }

    fun getBandCount(): Int = equalizer?.numberOfBands?.toInt() ?: 5

    fun getBandLevelRange(): Pair<Int, Int> {
        val range = equalizer?.bandLevelRange ?: return -1500 to 1500
        return range[0].toInt() to range[1].toInt()
    }

    fun getCenterFrequencyHz(bandIndex: Int): Int =
        ((equalizer?.getCenterFreq(bandIndex.toShort()) ?: 100_000) / 1000)

    fun getBandLevelMb(bandIndex: Int): Int =
        equalizer?.getBandLevel(bandIndex.toShort())?.toInt() ?: 0

    fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
        try {
            equalizer?.setBandLevel(bandIndex.toShort(), levelMb.toShort())
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        equalizer = null
    }
}
