package com.trop.android.data

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val thumbnailUrl: String? = null,
    val liked: Boolean = false,
    val localPath: String? = null
) {
    val isDownloaded: Boolean
        get() = !localPath.isNullOrBlank()
}

data class MediaCollection(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val isAlbum: Boolean = false
)

data class HomeSection(
    val title: String,
    val items: List<HomeItem>
)

sealed class HomeItem {
    data class SongItem(val song: Song) : HomeItem()
    data class CollectionItem(val collection: MediaCollection) : HomeItem()
}

data class CollectionDetail(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<Song>
)

data class LyricLine(
    val text: String,
    val startTimeMs: Long?
)

data class LyricsResult(
    val provider: String,
    val lines: List<LyricLine>,
    val synced: Boolean
)

data class EqualizerPreset(
    val id: String,
    val name: String,
    /** Gains in dB for the 10 standard center frequencies matching Trop/Audio/Equalizer.swift. */
    val gainsDb: IntArray
)

data class SponsorSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)
